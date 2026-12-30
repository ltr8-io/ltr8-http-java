package io.ltr8.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import java.util.Optional;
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
     * Each refused text with the options of the format that refuses it. The texts are of upper-case letters no message
     * spells, so that any three characters of one in a message are a piece of it.
     */
    private static final MediaTypeFormat.Builder ANY = MediaTypeFormat.builder();
    private static final Map<String, MediaTypeFormat.Builder> REFUSED = refused();

    @Test
    void noRefusalHoldsAPieceOfTheTextOrACause() throws Exception {
        Set<Reason> reasons = EnumSet.noneOf(Reason.class);
        Set<Constraint> constraints = EnumSet.noneOf(Constraint.class);
        int refusals = 0;
        for (Map.Entry<String, MediaTypeFormat.Builder> each : REFUSED.entrySet()) {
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
        assertEquals(268, refusals);
    }

    /**
     * Each refused text of {@code Accept} with the options of the format that refuses it, of upper-case letters as
     * above: every reason and both constraints, in a field and in a range alone.
     */
    private static final AcceptFormat.Builder ACCEPT_ANY = AcceptFormat.builder();
    private static final Map<String, AcceptFormat.Builder> ACCEPT_REFUSED = acceptRefused();

    @Test
    void noRefusalOfAcceptHoldsAPieceOfTheTextOrACause() throws Exception {
        Set<AcceptSyntaxException.Reason> reasons = EnumSet.noneOf(AcceptSyntaxException.Reason.class);
        Set<AcceptConstraintException.Constraint> constraints =
                EnumSet.noneOf(AcceptConstraintException.Constraint.class);
        int refusals = 0;
        for (Map.Entry<String, AcceptFormat.Builder> each : ACCEPT_REFUSED.entrySet()) {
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

    /**
     * A write refused by the library's own refusal holds nothing of what it was asked to write: the text of a write of a
     * {@code String} or by parts, and the value of a write of a value, its canonical text included, though the refusal
     * is handed them.
     */
    @Test
    void noWriteRefusalHoldsAPieceOfTheTextOrTheValue() throws Exception {
        MediaTypeFormat wide = MediaTypeFormat.builder().maxLength(8_192).build();
        int texts = 0;
        int values = 0;
        for (Map.Entry<String, MediaTypeFormat.Builder> each : REFUSED.entrySet()) {
            String text = each.getKey();
            MediaTypeFormat format = each.getValue().build();
            StringBuilder sink = new StringBuilder();
            assertWriteHoldsNothing(text, assertThrows(RuntimeException.class, () -> format.write(sink, text)));
            texts++;
            Optional<MediaType> read = wide.tryReadMediaType(text);
            if (read.isPresent()) {
                MediaType value = read.get();
                RuntimeException refused = assertThrows(RuntimeException.class, () -> format.write(sink, value));
                assertWriteHoldsNothing(text, refused);
                assertWriteHoldsNothing(value.toString(), refused);
                int slash = text.indexOf('/');
                String buffer = "xy" + text + "z";
                RuntimeException byParts = assertThrows(RuntimeException.class, () -> format.write(sink, buffer, 2,
                        2 + text.length(), 2 + slash, 2 + MediaType.subtypeEnd(text, slash + 1, text.length())));
                assertWriteHoldsNothing(text, byParts);
                values++;
            }
            assertEquals("", sink.toString());
        }
        AcceptFormat narrow = AcceptFormat.builder().maxLength(5).build();
        for (Map.Entry<String, AcceptFormat.Builder> each : ACCEPT_REFUSED.entrySet()) {
            String text = each.getKey();
            AcceptFormat format = each.getValue().build();
            StringBuilder sink = new StringBuilder();
            assertWriteHoldsNothing(text, assertThrows(RuntimeException.class, () -> format.write(sink, text)));
            texts++;
            Optional<Accept> read = AcceptFormat.builder().maxLength(8_192).build().tryReadAccept(text);
            if (read.isPresent() && !read.get().ranges().isEmpty()) {
                Accept value = read.get();
                RuntimeException refused = assertThrows(RuntimeException.class, () -> narrow.write(sink, value));
                assertWriteHoldsNothing(value.toString(), refused);
                MediaRange range = value.ranges().get(0);
                assertWriteHoldsNothing(range.toString(), assertThrows(RuntimeException.class,
                        () -> narrow.write(sink, range)));
                values++;
            }
            assertEquals("", sink.toString());
        }
        assertTrue(texts > 40 && values > 5, texts + " texts, " + values + " values");
    }

    private static void assertWriteHoldsNothing(String written, RuntimeException refused) throws Exception {
        assertNull(refused.getCause(), refused::getMessage);
        for (String said : said(refused)) {
            assertHoldsNoPiece(written, said);
        }
    }

    /** Every option that builds no parser of {@code Accept} is refused with no cause, naming only the figure given. */
    @Test
    void optionsOfAcceptThatBuildNoParserAreRefusedWithNoCause() {
        for (Executable build : List.<Executable>of(() -> AcceptFormat.builder().maxLength(0).build(),
                () -> AcceptFormat.builder().maxLength(8_193).build(), () -> AcceptFormat.builder().minLength(-1).build(),
                () -> AcceptFormat.builder().minLength(2_000).build())) {
            IllegalArgumentException refused = assertThrows(IllegalArgumentException.class, build);
            assertNull(refused.getCause());
            assertEquals(0, refused.getSuppressed().length);
        }
        assertEquals("the text has 7 code points, more than maxLength, 5",
                message(() -> AcceptFormat.builder().maxLength(5).build().readAccept("QZX/WVK")));
        assertEquals("the text has 7 code points, fewer than minLength, 100",
                message(() -> AcceptFormat.builder().minLength(100).build().readMediaRange("QZX/WVK")));
    }

    /**
     * How many refusals {@link #acceptRefusals} gives over {@link #ACCEPT_REFUSED}: nine paths a text, and four more
     * where no option is set.
     */
    private static final int REFUSALS_OF_ACCEPT = 19 * 13 + 3 * 9;

    /**
     * {@code text} refused by every path of {@code Accept}: a format of the options reading a field whole over a
     * {@code String}, a {@code StringBuilder} and a {@code CharBuffer}, and ranged in a longer buffer over two kinds;
     * reading a range alone whole, and ranged over two kinds; and with no option, {@link AcceptFormat#STANDARD}'s whole
     * reads. A text with a comma is refused as a range alone for that comma.
     */
    private static List<RuntimeException> acceptRefusals(AcceptFormat.Builder options, String text) {
        String buffer = "xy" + text + "z";
        int to = 2 + text.length();
        AcceptFormat parser = options.build();
        List<Executable> parses = new ArrayList<>(List.of(
                () -> parser.readAccept(text),
                () -> parser.readAccept(new StringBuilder(text)),
                () -> parser.readAccept(CharBuffer.wrap(text)),
                () -> parser.readAccept(buffer, 2, to),
                () -> parser.readAccept(CharBuffer.wrap(buffer), 2, to),
                () -> parser.readMediaRange(text),
                () -> parser.readMediaRange(new StringBuilder(text)),
                () -> parser.readMediaRange(buffer, 2, to),
                () -> parser.readMediaRange(new StringBuilder(buffer), 2, to)));
        if (options == ACCEPT_ANY) {
            parses.addAll(List.of(() -> AcceptFormat.STANDARD.readAccept(text), () ->
                    AcceptFormat.STANDARD.readMediaRange(text),
                    () -> AcceptFormat.STANDARD.readAccept(text), () -> AcceptFormat.STANDARD.readMediaRange(text)));
        }
        List<RuntimeException> refused = new ArrayList<>();
        for (Executable parse : parses) {
            refused.add(assertThrows(RuntimeException.class, parse, () -> text + " was not refused"));
        }
        return refused;
    }

    private static Map<String, AcceptFormat.Builder> acceptRefused() {
        AcceptFormat.Builder any = ACCEPT_ANY;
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
                Map.entry("QZX/WVKJ", AcceptFormat.builder().minLength(100)),
                Map.entry("QZX/WVKX", AcceptFormat.builder().maxLength(5)),
                Map.entry("QZX/WVKXJ;QZ=VK", AcceptFormat.builder().maxLength(5)));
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
        assertEquals(Set.of("Constraint constraint", "long bound", "long count"),
                fields(MediaTypeConstraintException.class));
        assertEquals(Set.of("Constraint constraint", "long bound", "long count"), fields(AcceptConstraintException.class));
        assertEquals(Set.of(), fields(MediaTypeParserException.class));
    }

    @Test
    void aMessageStatesTheReasonTheIndexAndTheLengthAlone() {
        assertEquals("the text has no '/', and a media type is a type and a subtype", message(() ->
                MediaTypeFormat.STANDARD.readMediaType(
                "QZXWV")));
        assertEquals("at index 3, the text has a type beginning with a character other than a letter or digit "
                + "(RFC 6838 §4.2)", message(() -> MediaTypeFormat.STANDARD.readMediaType("xyz@QZ/ZXW", 3, 10)));
        assertEquals("at index 0, the text has a type of 128 characters, and a type is 1 to 127 (RFC 6838 §4.2)",
                message(() -> MediaTypeFormat.STANDARD.readMediaType("Q".repeat(128) + "/ZXW")));
        assertEquals("at index 13, the text has a parameter whose name an earlier one has, and parameters are a map",
                message(() -> MediaTypeFormat.STANDARD.readMediaType("QZX/WVK;JQ=V;JQ=K")));
        assertEquals("the text has 7 code points, more than maxLength, 5",
                message(() -> MediaTypeFormat.builder().maxLength(5).build().readMediaType("QZX/WVK")));
        assertEquals("the media type has a type that is not admitted",
                message(() -> MediaTypeFormat.builder().types("text").build().readMediaType("QZX/WVK")));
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
     * {@code CharBuffer}, ranged in a longer buffer, by a format of the options reading a media type and reading the
     * held media types' value, and by the held media types' own parse.
     */
    private static List<RuntimeException> refusals(MediaTypeFormat.Builder options, String text) {
        String buffer = "xy" + text + "z";
        int to = 2 + text.length();
        MediaTypeFormat parser = options.build();
        List<Executable> parses = new ArrayList<>(List.of(
                () -> parser.readMediaType(text),
                () -> parser.readMediaType(new StringBuilder(text)),
                () -> parser.readMediaType(CharBuffer.wrap(text)),
                () -> parser.readMediaType(buffer, 2, to),
                () -> parser.readMediaType(CharBuffer.wrap(buffer), 2, to),
                () -> parser.readValue(text, HeldMediaTypes.COMMON),
                () -> parser.readValue(new StringBuilder(buffer), 2, to, HeldMediaTypes.COMMON),
                () -> parser.readValue(CharBuffer.wrap(buffer), 2, to, HeldMediaTypes.COMMON)));
        if (options == ANY) {
            parses.addAll(List.of(() -> MediaTypeFormat.STANDARD.readMediaType(text),
                    () -> MediaTypeFormat.STANDARD.readMediaType(buffer, 2, to), () -> HeldMediaTypes.COMMON.parse(text),
                    () -> HeldMediaTypes.COMMON.parse(buffer, 2, to)));
        }
        List<RuntimeException> refused = new ArrayList<>();
        for (Executable parse : parses) {
            refused.add(assertThrows(RuntimeException.class, parse, () -> text + " was not refused"));
        }
        return refused;
    }

    private static Map<String, MediaTypeFormat.Builder> refused() {
        MediaTypeFormat.Builder any = ANY;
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
                Map.entry("QZX/WVKJ", MediaTypeFormat.builder().minLength(100)),
                Map.entry("QZX/WVKX", MediaTypeFormat.builder().maxLength(5)),
                Map.entry("QZX/WVK;JQ=V", MediaTypeFormat.builder().refuseParameters(true)),
                Map.entry("QZX/WVK", MediaTypeFormat.builder().types("text")),
                Map.entry("QZX/WVK+XQZ", MediaTypeFormat.builder().suffixes("json")));
    }
}
