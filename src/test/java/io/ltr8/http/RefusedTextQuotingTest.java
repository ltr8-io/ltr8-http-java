package io.ltr8.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/** {@link Quoting}'s rule, held through the messages of this library's refusals. */
class RefusedTextQuotingTest {

    /**
     * One character of each escaped category -- Cc (U+0007, U+0085), Cf (U+200B, U+E0001), Zl, Zp, and Cs (a lone
     * high and a lone low surrogate) -- then the Hangul fillers, which are Lo, and U+00E9.
     */
    private static final String MIXED = "\u0007\u0085\u200B\uDB40\uDC01\u2028\u2029\uD800\u115F\u3164\uFFA0"
            + "\uDC00\u00E9";

    private static final String QUOTED = "\"\\u0007\\u0085\\u200B\\u{E0001}\\u2028\\u2029\\uD800\u115F\u3164\uFFA0"
            + "\\uDC00\u00E9\"";

    private static final String LONG = "\u0007" + "a".repeat(500);

    @Test
    void aRefusedTextIsQuotedWithEachControlFormatSeparatorAndSurrogateEscaped() {
        for (String message : messages(MIXED)) {
            assertTrue(message.contains(QUOTED), message);
            assertTrue(message.codePoints().noneMatch(RefusedTextQuotingTest::escapedCategory), message);
        }
    }

    @Test
    void aLongRefusedTextIsQuotedToItsBound() {
        for (String message : messages(LONG)) {
            assertTrue(message.contains("\"\\u0007" + "a".repeat(Quoting.BOUND - 1) + "...\""), message);
            assertTrue(message.length() < 400, message);
        }
    }

    @Test
    void theBoundCountsCodePointsAndCutsNoPair() {
        assertEquals("\"" + "a".repeat(40) + "\"", Quoting.quote("a".repeat(40)));
        assertEquals("\"" + "a".repeat(39) + "\uD83D\uDE00...\"", Quoting.quote("a".repeat(39) + "\uD83D\uDE00b"));
        assertEquals("\"" + "\uD83D\uDE00".repeat(40) + "\"", Quoting.quote("\uD83D\uDE00".repeat(40)));
        assertEquals("\"\\u0022\\u005C'\"", Quoting.quote("\"\\'"));
    }

    @Test
    void aCallersMisuseIsQuotedByTheSameRule() {
        assertEquals("types holds \"\\u0007" + "a".repeat(Quoting.BOUND - 1) + "...\", which is not an RFC 6838 name",
                assertThrows(IllegalArgumentException.class, () -> MediaType.parser().types(LONG).build())
                        .getMessage());
    }

    /** Each place a message quotes, by a text that quoting by any other rule would write otherwise. */
    @Test
    void everyPlaceAMessageQuotesIsByTheRule() {
        String a = "a".repeat(50);
        String bounded = "\"" + "a".repeat(Quoting.BOUND) + "...\"";
        assertSyntax("\"text/html \\u0007\" has \"\\u0007\" where ';' or the end belongs", "text/html \u0007");
        assertSyntax("\"\\u0007/html\" has a type beginning with \"\\u0007\", and a type begins with a letter or digit "
                + "(RFC 6838 \u00a74.2)", "\u0007/html");
        assertSyntax("\"text/\\u0007\" has a subtype beginning with \"\\u0007\", and a subtype begins with a letter or "
                + "digit (RFC 6838 \u00a74.2)", "text/\u0007");
        assertSyntax("\"a/b;" + "a".repeat(Quoting.BOUND - 4) + "...\" has the parameter " + bounded + " with no value",
                "a/b;" + a + "=");
        assertSyntax("\"a/b;" + "a".repeat(Quoting.BOUND - 4) + "...\" has the parameter " + bounded
                + " twice, and parameters are a map", "a/b;" + a + "=1;" + a + "=2");

        assertConstraint("\"a/b;a=\\u0022\\u0009\\u0022\" carries parameters, which are not admitted",
                MediaType.parser().allowParameters(false), "a/b;a=\"\t\"");
        assertConstraint(bounded + " has the type " + bounded + ", which is not admitted",
                MediaType.parser().types("text"), a + "/b");
        assertConstraint("\"b/" + "a".repeat(Quoting.BOUND - 2) + "...\" has the subtype " + bounded
                + ", which neither is nor ends with an admitted suffix", MediaType.parser().suffixes("json"), "b/" + a);

        assertConstraint("\"\\u0007" + "a".repeat(Quoting.BOUND - 1) + "...\" is longer than maxLength, 1024 UTF-8 bytes",
                MediaType.parser(), "\u0007" + "a".repeat(1 << 20));
        assertConstraint("\"\\u0007\" is shorter than minLength, 2 UTF-8 bytes", MediaType.parser().minLength(2),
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

    private static boolean escapedCategory(int codePoint) {
        return switch (Character.getType(codePoint)) {
            case Character.CONTROL, Character.FORMAT, Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR,
                    Character.SURROGATE -> true;
            default -> false;
        };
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
