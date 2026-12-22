package io.ltr8.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.ltr8.http.MediaTypeConstraintException.Constraint;
import io.ltr8.http.MediaTypeSyntaxException.Reason;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.CharBuffer;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * A refusal holds nothing of the text, and is safe to log: a media type arrives in a request's header, where a caller
 * cannot say what else it carries. Its message states the reason, the index and a length, and it has no cause, by
 * every path, whole and ranged, over each kind of sequence, syntax and constraint.
 */
class RefusalHoldsNothingOfTheTextTest {

    /**
     * Each refused text with the options of the parser that refuses it. The texts are of upper-case letters no message
     * spells, so that any three characters of one in a message are a piece of it.
     */
    private static final MediaTypeParser.Builder<MediaType> ANY = MediaType.parser();
    private static final Map<String, MediaTypeParser.Builder<MediaType>> REFUSED = refused();

    @Test
    void noRefusalHoldsAPieceOfTheTextOrACause() throws Exception {
        Set<Reason> reasons = EnumSet.noneOf(Reason.class);
        Set<Constraint> constraints = EnumSet.noneOf(Constraint.class);
        int refusals = 0;
        for (Map.Entry<String, MediaTypeParser.Builder<MediaType>> each : REFUSED.entrySet()) {
            String text = each.getKey();
            for (RuntimeException refused : refusals(each.getValue(), text)) {
                assertNull(refused.getCause(), refused::getMessage);
                assertEquals(0, refused.getSuppressed().length, refused::getMessage);
                for (String said : said(refused)) {
                    assertHoldsNoPiece(text, said);
                }
                // No default: this compiles only while the base permits exactly these two kinds, as a caller's would.
                switch (assertInstanceOf(MediaTypeParserException.class, refused, refused::getMessage)) {
                    case MediaTypeSyntaxException syntax -> reasons.add(syntax.reason());
                    case MediaTypeConstraintException constraint -> constraints.add(constraint.constraint());
                }
                refusals++;
            }
        }
        assertEquals(EnumSet.allOf(Reason.class), reasons);
        assertEquals(EnumSet.allOf(Constraint.class), constraints);
        assertEquals(287, refusals);
    }

    /**
     * Each refused text of {@code Accept} with the options of the parser that refuses it, of upper-case letters as
     * above: every reason and both constraints, in a field and in a range alone.
     */
    private static final AcceptParser.Builder ACCEPT_ANY = Accept.parser();
    private static final Map<String, AcceptParser.Builder> ACCEPT_REFUSED = acceptRefused();

    @Test
    void noRefusalOfAcceptHoldsAPieceOfTheTextOrACause() throws Exception {
        Set<AcceptSyntaxException.Reason> reasons = EnumSet.noneOf(AcceptSyntaxException.Reason.class);
        Set<AcceptConstraintException.Constraint> constraints =
                EnumSet.noneOf(AcceptConstraintException.Constraint.class);
        int refusals = 0;
        for (Map.Entry<String, AcceptParser.Builder> each : ACCEPT_REFUSED.entrySet()) {
            String text = each.getKey();
            for (RuntimeException refused : acceptRefusals(each.getValue(), text)) {
                assertNull(refused.getCause(), refused::getMessage);
                assertEquals(0, refused.getSuppressed().length, refused::getMessage);
                for (String said : said(refused)) {
                    assertHoldsNoPiece(text, said);
                }
                // No default: this compiles only while the base permits exactly these two kinds, as a caller's would.
                switch (assertInstanceOf(AcceptParserException.class, refused, refused::getMessage)) {
                    case AcceptSyntaxException syntax -> reasons.add(syntax.reason());
                    case AcceptConstraintException constraint -> constraints.add(constraint.constraint());
                }
                refusals++;
            }
        }
        assertEquals(EnumSet.allOf(AcceptSyntaxException.Reason.class), reasons);
        assertEquals(EnumSet.allOf(AcceptConstraintException.Constraint.class), constraints);
        assertEquals(REFUSALS_OF_ACCEPT, refusals);
    }

    /** Every option that builds no parser of {@code Accept} is refused with no cause, naming only the figure given. */
    @Test
    void optionsOfAcceptThatBuildNoParserAreRefusedWithNoCause() {
        for (Executable build : List.<Executable>of(() -> Accept.parser().maxLength(0).build(),
                () -> Accept.parser().maxLength(8_193).build(), () -> Accept.parser().minLength(-1).build(),
                () -> Accept.parser().minLength(2_000).build())) {
            IllegalArgumentException refused = assertThrows(IllegalArgumentException.class, build);
            assertNull(refused.getCause());
            assertEquals(0, refused.getSuppressed().length);
        }
        assertEquals("the text is longer than maxLength, 5 code points",
                message(() -> Accept.parser().maxLength(5).build().parse("QZX/WVK")));
        assertEquals("the text is shorter than minLength, 100 code points",
                message(() -> Accept.parser().minLength(100).build().parseRange("QZX/WVK")));
    }

    /**
     * How many refusals {@link #acceptRefusals} gives over {@link #ACCEPT_REFUSED}: nine paths a text, and four more
     * where no option is set.
     */
    private static final int REFUSALS_OF_ACCEPT = 19 * 13 + 3 * 9;

    /**
     * {@code text} refused by every path of {@code Accept}: a parser of the options reading a field whole over a
     * {@code String}, a {@code StringBuilder} and a {@code CharBuffer}, and ranged in a longer buffer over two kinds;
     * reading a range alone whole, and ranged over two kinds; and with no option, {@link Accept#parse} and
     * {@link MediaRange#parse}, and {@link AcceptParser#ANY}'s whole reads. A text with a comma is refused as a range
     * alone for that comma.
     */
    private static List<RuntimeException> acceptRefusals(AcceptParser.Builder options, String text) {
        String buffer = "xy" + text + "z";
        int to = 2 + text.length();
        AcceptParser parser = options.build();
        List<Executable> parses = new ArrayList<>(List.of(
                () -> parser.parse(text),
                () -> parser.parse(new StringBuilder(text)),
                () -> parser.parse(CharBuffer.wrap(text)),
                () -> parser.parse(buffer, 2, to),
                () -> parser.parse(CharBuffer.wrap(buffer), 2, to),
                () -> parser.parseRange(text),
                () -> parser.parseRange(new StringBuilder(text)),
                () -> parser.parseRange(buffer, 2, to),
                () -> parser.parseRange(new StringBuilder(buffer), 2, to)));
        if (options == ACCEPT_ANY) {
            parses.addAll(List.of(() -> Accept.parse(text), () -> MediaRange.parse(text),
                    () -> AcceptParser.ANY.parse(text), () -> AcceptParser.ANY.parseRange(text)));
        }
        List<RuntimeException> refused = new ArrayList<>();
        for (Executable parse : parses) {
            refused.add(assertThrows(RuntimeException.class, parse, () -> text + " was not refused"));
        }
        return refused;
    }

    private static Map<String, AcceptParser.Builder> acceptRefused() {
        AcceptParser.Builder any = ACCEPT_ANY;
        return Map.ofEntries(
                Map.entry("QZXWV", any),
                Map.entry("QZX/WVK, QZXWV", any),
                Map.entry("Q".repeat(128) + "/ZXW", any),
                Map.entry("QZ@X/ZXW", any),
                Map.entry("*/ZXW", any),
                Map.entry("QZX/", any),
                Map.entry("QZX/W@K", any),
                Map.entry("QZX/WVK  ", any),
                Map.entry("QZX/WVK Q", any),
                Map.entry("QZX/WVK;JQ", any),
                Map.entry("QZX/WVK;JQ=\"KZW", any),
                Map.entry("QZX/WVK;JQ=\"KZ\\\u0001\"", any),
                Map.entry("QZX/WVK;JQ=\"KZ\u0001\"", any),
                Map.entry("QZX/WVK;JQ=", any),
                Map.entry("QZX/WVK;JQ=V;JQ=K", any),
                Map.entry("QZX/WVK;Q=0;Q=1", any),
                Map.entry("QZX/WVK;Q=2", any),
                Map.entry("QZX/WVK;Q=\"0\"", any),
                Map.entry("QZX/" + "W".repeat(2_000), any),
                Map.entry("QZX/WVKJ", Accept.parser().minLength(100)),
                Map.entry("QZX/WVKX", Accept.parser().maxLength(5)),
                Map.entry("QZX/WVKXJ;QZ=VK", Accept.parser().maxLength(5)));
    }

    /** A caller's own misuse of {@link MediaType#of} is told by its ranges, and holds nothing of the text either. */
    @Test
    void aValueOfComponentsThatAreNoMediaTypeHoldsNothingOfTheText() {
        for (Executable misuse : List.<Executable>of(() -> MediaType.of("QZX/WVK", 0, 7, 1, 7),
                () -> MediaType.of("QZX/WVK;JQ", 0, 10, 3, 7), () -> MediaType.of("xyQZX/WVK;JQz", 2, 12, 5, 9))) {
            IllegalArgumentException refused = assertThrows(IllegalArgumentException.class, misuse);
            assertNull(refused.getCause());
            assertHoldsNoPiece("QZX/WVK;JQ", refused.getMessage());
        }
        assertEquals("the text over [0, 7) has no type over [0, 1) and subtype over [2, 7)",
                assertThrows(IllegalArgumentException.class, () -> MediaType.of("QZX/WVK", 0, 7, 1, 7)).getMessage());
        assertEquals("at index 12, the parameters of the text over [2, 12) are not a media type's: the text has a "
                + "parameter that is not a token name, '=', and a value",
                assertThrows(IllegalArgumentException.class, () -> MediaType.of("xyQZX/WVK;JQz", 2, 12, 5, 9))
                        .getMessage());
    }

    /**
     * The fields an exception keeps are the reason, the index, the detail, the constraint and the option's bound, none of
     * the text.
     */
    @Test
    void anExceptionKeepsNoFieldOfTheText() {
        assertEquals(Set.of("Reason reason", "int index", "String detail"), fields(MediaTypeSyntaxException.class));
        assertEquals(Set.of("Constraint constraint", "int bound"), fields(MediaTypeConstraintException.class));
        assertEquals(Set.of(), fields(MediaTypeParserException.class));
    }

    @Test
    void aMessageStatesTheReasonTheIndexAndTheLengthAlone() {
        assertEquals("the text has no '/', and a media type is a type and a subtype", message(() -> MediaType.parse(
                "QZXWV")));
        assertEquals("at index 3, the text has a type beginning with a character other than a letter or digit "
                + "(RFC 6838 §4.2)", message(() -> MediaTypeParser.ANY.parse("xyz@QZ/ZXW", 3, 10)));
        assertEquals("at index 0, the text has a type of 128 characters, and a type is 1 to 127 (RFC 6838 §4.2)",
                message(() -> MediaType.parse("Q".repeat(128) + "/ZXW")));
        assertEquals("at index 13, the text has a parameter whose name an earlier one has, and parameters are a map",
                message(() -> MediaType.parse("QZX/WVK;JQ=V;JQ=K")));
        assertEquals("the text is longer than maxLength, 5 code points",
                message(() -> MediaType.parser().maxLength(5).build().parse("QZX/WVK")));
        assertEquals("the media type has a type that is not admitted",
                message(() -> MediaType.parser().types("text").build().parse("QZX/WVK")));
    }

    private static String message(Executable parse) {
        return assertThrows(RuntimeException.class, parse).getMessage();
    }

    private static void assertHoldsNoPiece(String text, String said) {
        for (int i = 0; i + 3 <= text.length(); i++) {
            String piece = text.substring(i, i + 3);
            assertFalse(said.contains(piece), () -> "\"" + said + "\" holds \"" + piece + "\" of the text");
        }
    }

    /** The message, the string and what every public accessor of the exception's own returns. */
    private static List<String> said(RuntimeException refused) throws Exception {
        List<String> said = new ArrayList<>(List.of(refused.getMessage(), refused.getLocalizedMessage(),
                refused.toString()));
        for (Method method : refused.getClass().getDeclaredMethods()) {
            if (Modifier.isPublic(method.getModifiers()) && !Modifier.isStatic(method.getModifiers())
                    && method.getParameterCount() == 0) {
                said.add(String.valueOf(method.invoke(refused)));
            }
        }
        return said;
    }

    private static Set<String> fields(Class<?> type) {
        Set<String> fields = new TreeSet<>();
        for (Field field : type.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers())) {
                fields.add(field.getType().getSimpleName() + " " + field.getName());
            }
        }
        return fields;
    }

    /**
     * {@code text} refused by every path: whole over a {@code String}, a {@code StringBuilder} and a
     * {@code CharBuffer}, ranged in a longer buffer, by a parser of the options built without functions and with the
     * held media types' value function, and by the held media types' own parse.
     */
    private static List<RuntimeException> refusals(MediaTypeParser.Builder<MediaType> options, String text) {
        String buffer = "xy" + text + "z";
        int to = 2 + text.length();
        MediaTypeParser<MediaType> parser = options.build();
        MediaTypeParser<MediaType> held = options.reading(HeldMediaTypes.COMMON, MediaTypeRefusal.throwing()).build();
        List<Executable> parses = new ArrayList<>(List.of(
                () -> parser.parse(text),
                () -> parser.parse(new StringBuilder(text)),
                () -> parser.parse(CharBuffer.wrap(text)),
                () -> parser.parse(buffer, 2, to),
                () -> parser.parse(CharBuffer.wrap(buffer), 2, to),
                () -> held.parse(text),
                () -> held.parse(new StringBuilder(buffer), 2, to),
                () -> held.parse(CharBuffer.wrap(buffer), 2, to)));
        if (options == ANY) {
            parses.addAll(List.of(() -> MediaType.parse(text), () -> MediaTypeParser.ANY.parse(text),
                    () -> MediaTypeParser.ANY.parse(buffer, 2, to), () -> HeldMediaTypes.COMMON.parse(text),
                    () -> HeldMediaTypes.COMMON.parse(buffer, 2, to)));
        }
        List<RuntimeException> refused = new ArrayList<>();
        for (Executable parse : parses) {
            refused.add(assertThrows(RuntimeException.class, parse, () -> text + " was not refused"));
        }
        return refused;
    }

    private static Map<String, MediaTypeParser.Builder<MediaType>> refused() {
        MediaTypeParser.Builder<MediaType> any = ANY;
        return Map.ofEntries(
                Map.entry("QZXWV", any),
                Map.entry("QZX/*", any),
                Map.entry("Q".repeat(128) + "/ZXW", any),
                Map.entry("QZ@X/ZXW", any),
                Map.entry("@QZ/ZXW", any),
                Map.entry("QZé/ZXW", any),
                Map.entry("QZX/", any),
                Map.entry("QZX/" + "W".repeat(128), any),
                Map.entry("QZX/W@K", any),
                Map.entry("QZX/-WK", any),
                Map.entry("QZX/WVK  ", any),
                Map.entry("QZX/WVK Q", any),
                Map.entry("QZX/WVK;JQ", any),
                Map.entry("QZX/WVK;JQ=\"KZW", any),
                Map.entry("QZX/WVK;JQ=\"KZ\\\u0001\"", any),
                Map.entry("QZX/WVK;JQ=\"KZ\u0001\"", any),
                Map.entry("QZX/WVK;JQ=", any),
                Map.entry("QZX/WVK;JQ=V;JQ=K", any),
                Map.entry("QZX/" + "W".repeat(2_000), any),
                Map.entry("QZX/WVKJ", MediaType.parser().minLength(100)),
                Map.entry("QZX/WVKX", MediaType.parser().maxLength(5)),
                Map.entry("QZX/WVK;JQ=V", MediaType.parser().allowParameters(false)),
                Map.entry("QZX/WVK", MediaType.parser().types("text")),
                Map.entry("QZX/WVK+XQZ", MediaType.parser().suffixes("json")));
    }
}
