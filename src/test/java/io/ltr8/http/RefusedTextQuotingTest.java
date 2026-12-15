package io.ltr8.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.unicode.units.Quote;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * A message quotes the text by ltr8-unicode-units' quotation, {@link Quote#of}, and holds nothing of the text but its
 * quotations, each 40 code points at most, and the {@code U+} name of one refused character.
 */
class RefusedTextQuotingTest {

    private static final int BOUND = 40;

    /**
     * Controls (U+0007, U+0085), a format character in the Basic Multilingual Plane (U+200B) and beyond it (U+E0001),
     * the separators, a lone high and a lone low surrogate, and the Hangul fillers, which are default ignorable: each
     * escaped. U+00E9 is written as it is.
     */
    private static final String MIXED = "\u0007\u0085\u200B\uDB40\uDC01\u2028\u2029\uD800\u115F\u3164\uFFA0"
            + "\uDC00\u00E9";

    private static final String QUOTED = "\"\\u0007\\u0085\\u200B\\u{E0001}\\u2028\\u2029\\uD800\\u115F\\u3164"
            + "\\uFFA0\\uDC00\u00E9\"";

    private static final String LONG = "\u0007" + "a".repeat(500);

    @Test
    void aRefusedTextIsQuotedByTheUnitsQuotation() {
        assertEquals(QUOTED, Quote.of(MIXED));
        for (String message : messages(MIXED)) {
            assertTrue(message.contains(QUOTED), message);
        }
    }

    @Test
    void aLongRefusedTextIsQuotedToItsBound() {
        for (String message : messages(LONG)) {
            assertTrue(message.contains("\"\\u0007" + "a".repeat(BOUND - 1) + "...\""), message);
            assertTrue(message.length() < 400, message);
        }
    }

    @Test
    void aCallersMisuseIsQuotedByTheSameRule() {
        assertEquals("types holds \"\\u0007" + "a".repeat(BOUND - 1) + "...\", which is not an RFC 6838 name",
                assertThrows(IllegalArgumentException.class, () -> MediaType.parser().types(LONG).build())
                        .getMessage());
    }

    /** Each place a message quotes, by a text that quoting by any other rule would write otherwise. */
    @Test
    void everyPlaceAMessageQuotesIsByTheRule() {
        String a = "a".repeat(50);
        String bounded = "\"" + "a".repeat(BOUND) + "...\"";
        assertSyntax("\"text/html \\u0007\" has \"\\u0007\" where ';' or the end belongs", "text/html \u0007");
        assertSyntax("\"\\u0007/html\" has a type beginning with \"\\u0007\", and a type begins with a letter or digit "
                + "(RFC 6838 \u00a74.2)", "\u0007/html");
        assertSyntax("\"text/\\u0007\" has a subtype beginning with \"\\u0007\", and a subtype begins with a letter or "
                + "digit (RFC 6838 \u00a74.2)", "text/\u0007");
        assertSyntax("\"a/b;" + "a".repeat(BOUND - 4) + "...\" has the parameter " + bounded + " with no value",
                "a/b;" + a + "=");
        assertSyntax("\"a/b;" + "a".repeat(BOUND - 4) + "...\" has the parameter " + bounded
                + " twice, and parameters are a map", "a/b;" + a + "=1;" + a + "=2");

        assertConstraint("\"a/b;a=\\u0022\\u0009\\u0022\" carries parameters, which are not admitted",
                MediaType.parser().allowParameters(false), "a/b;a=\"\t\"");
        assertConstraint(bounded + " has the type " + bounded + ", which is not admitted",
                MediaType.parser().types("text"), a + "/b");
        assertConstraint("\"b/" + "a".repeat(BOUND - 2) + "...\" has the subtype " + bounded
                + ", which neither is nor ends with an admitted suffix", MediaType.parser().suffixes("json"), "b/" + a);

        assertConstraint("\"\\u0007" + "a".repeat(BOUND - 1) + "...\" is longer than maxLength, 1024 code points",
                MediaType.parser(), "\u0007" + "a".repeat(1 << 20));
        assertConstraint("\"\\u0007\" is shorter than minLength, 2 code points", MediaType.parser().minLength(2),
                "\u0007");

        assertArgument("\"\\u0007\" has no type over [0, 0) and subtype over [1, 1)",
                () -> MediaType.of("\u0007", 0, 1, 0, 1));
        assertArgument("the parameters of \"a/b;\\u0007\" are not a media type's: has a parameter that is not a token "
                + "name, '=', and a value", () -> MediaType.of("a/b;\u0007", 0, 5, 1, 3));
        assertArgument("types holds \"\\u0007\", which is not an RFC 6838 name",
                () -> MediaType.parser().types("\u0007").build());
        assertArgument("suffixes holds \"\\u0007\", which is not an RFC 6838 name",
                () -> MediaType.parser().suffixes("\u0007").build());
        assertArgument("suffixes holds \"+\\u0007\", and a suffix is the text after a subtype's last '+'",
                () -> MediaType.parser().suffixes("+\u0007").build());
        MediaType many = MediaType.parse(IntStream.range(0, 65).mapToObj(i -> ";p" + i + "=1")
                .collect(Collectors.joining("", a + "/b", "")));
        assertArgument(bounded + " has more than 64 parameters, the most a held media type may have",
                () -> HeldMediaTypes.holding(many));
    }

    /** A quotation by {@link Quote#of}: in double quotes, every {@code "} and <code>&#92;</code> within escaped. */
    private static final Pattern QUOTATION = Pattern.compile("\"(?:[^\"\\\\]|\\\\.)*\"");

    private static final Pattern ESCAPE = Pattern.compile("\\\\u(?:\\{[0-9A-F]+}|[0-9A-F]{4})");

    /**
     * Each refusal and each misuse, of a text whose character {@code |}, or {@code Z} where a name must hold it, stands
     * past its 40th code point: what the message holds outside its quotations names neither, and each quotation is of
     * 40 code points at most.
     */
    @Test
    void aMessageHoldsNothingOfTheTextButQuotationsOfFortyCodePointsAtMost() {
        String a = "a".repeat(45);
        List<String> messages = new ArrayList<>();
        for (String text : List.of(a + "|", a + "|/*", "a".repeat(130) + "|/b", a + "|/b", a + "/|b",
                "a/" + "b".repeat(130) + "|", "a/" + a + "|", "a/" + a + " |", "a/b;" + a + "|", "a/b;c=\"" + a + "|",
                "a/b;c=\"" + a + "|\\\u0001\"", "a/b;c=\"" + a + "|\u0001\"", "a/b;" + a + "|=",
                "a/b;" + a + "|=1;" + a + "|=2", "a/" + a + "| ")) {
            messages.add(assertThrows(MediaTypeSyntaxException.class, () -> MediaType.parse(text)).getMessage());
        }
        for (Object[] each : new Object[][] {{MediaType.parser().types("x"), a + "Z/b"},
                {MediaType.parser().suffixes("json"), "a/" + a + "Z"},
                {MediaType.parser().allowParameters(false), "a/b;" + a + "|=1"},
                {MediaType.parser(), "a/" + "b".repeat(2_000) + "|"}, {MediaType.parser().minLength(100), "a/" + a + "|"}}) {
            MediaTypeParser parser = ((MediaTypeParser.Builder) each[0]).build();
            messages.add(assertThrows(MediaTypeConstraintException.class, () -> parser.parse((String) each[1]))
                    .getMessage());
        }
        messages.add(assertThrows(IllegalArgumentException.class, () -> MediaType.parser().types(a + "|").build())
                .getMessage());
        messages.add(assertThrows(IllegalArgumentException.class, () -> MediaType.parser().suffixes(a + "|").build())
                .getMessage());
        messages.add(assertThrows(IllegalArgumentException.class, () -> MediaType.of(a + "|", 0, 46, 0, 46))
                .getMessage());
        messages.add(assertThrows(IllegalArgumentException.class, () -> MediaType.of("a/b;" + a + "|", 0, 50, 1, 3))
                .getMessage());
        for (String message : messages) {
            Matcher quotation = QUOTATION.matcher(message);
            StringBuilder outside = new StringBuilder();
            int end = 0;
            while (quotation.find()) {
                outside.append(message, end, quotation.start());
                end = quotation.end();
                String inside = ESCAPE.matcher(message.substring(quotation.start() + 1, quotation.end() - 1))
                        .replaceAll("x");
                inside = inside.endsWith("...") ? inside.substring(0, inside.length() - 3) : inside;
                assertTrue(inside.codePointCount(0, inside.length()) <= BOUND, message);
            }
            outside.append(message.substring(end));
            assertTrue(outside.indexOf("|") < 0 && outside.indexOf("Z") < 0, message);
            assertTrue(end > 0, message);
        }
    }

    /** What follows a range decides nothing of its message: the other half of a pair, or an earlier {@code /}. */
    @Test
    void aMessageAboutARangeStaysWithinIt() {
        assertArgument("the parameters of \"a/b;\\uD83D\" are not a media type's: has a parameter that is not a token "
                + "name, '=', and a value", () -> MediaType.of("a/b;\uD83D\uDE00", 0, 5, 1, 3));
        assertEquals("\"text/a\\uD83D\" has U+D83D in its subtype, and a subtype is letters, digits and "
                + "! # $ & - ^ _ . + (RFC 6838 \u00a74.2)", ranged("text/a\uD83D\uDE00", 0, 7));
        assertEquals("\"text/-html\" has a subtype beginning with \"-\", and a subtype begins with a letter or digit "
                + "(RFC 6838 \u00a74.2)", ranged("a/b, text/-html", 5, 15));
    }

    private static String ranged(String buffer, int from, int to) {
        return assertThrows(MediaTypeSyntaxException.class, () -> MediaTypeParser.ANY.parse(buffer, from, to,
                MediaType::of, MediaTypeRefusal.throwing())).getMessage();
    }

    private static void assertSyntax(String message, String text) {
        assertEquals(message, assertThrows(MediaTypeSyntaxException.class, () -> MediaType.parse(text)).getMessage());
    }

    private static void assertConstraint(String message, MediaTypeParser.Builder options, String text) {
        assertEquals(message, assertThrows(MediaTypeConstraintException.class, () -> options.build().parse(text))
                .getMessage());
    }

    private static void assertArgument(String message, Executable misuse) {
        assertEquals(message, assertThrows(IllegalArgumentException.class, misuse).getMessage());
    }

    private static List<String> messages(String text) {
        return List.of(assertThrows(MediaTypeSyntaxException.class, () -> MediaType.parse(text)).getMessage(),
                assertThrows(IllegalArgumentException.class, () -> MediaType.parser().types(text).build())
                        .getMessage(),
                assertThrows(IllegalArgumentException.class, () -> MediaType.parser().suffixes(text).build())
                        .getMessage(),
                assertThrows(IllegalArgumentException.class, () -> MediaType.of(text, 0, text.length(), 0, 1))
                        .getMessage());
    }
}
