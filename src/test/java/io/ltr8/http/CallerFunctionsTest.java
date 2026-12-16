package io.ltr8.http;

import io.ltr8.http.MediaTypeConstraintException.Constraint;
import io.ltr8.http.MediaTypeSyntaxException.Reason;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The parser whose builder binds the value function and the refusal function: with {@code MediaType::of} and
 * {@link MediaTypeRefusal#throwing()} it is the parser built without them exactly, each function receives what the
 * library's exception carries, what a function returns is the parse's result, and the forms that state a verdict
 * consult no caller's function, {@code tryParse} the value function alone.
 */
class CallerFunctionsTest {

    private static final MediaTypeParser.Builder<MediaType> JSON_ONLY_OPTIONS = MediaType.parser()
            .allowParameters(false).types("application").suffixes("json");
    private static final MediaTypeParser<MediaType> JSON_ONLY = JSON_ONLY_OPTIONS.build();

    /** Builders and not parsers, so that each test binds its own functions to the same options. */
    static Stream<MediaTypeParser.Builder<MediaType>> builders() {
        return Stream.of(MediaType.parser(), MediaType.parser().allowParameters(false),
                MediaType.parser().types("Text", "image"), MediaType.parser().suffixes("JSON"),
                MediaType.parser().allowParameters(false).types("application").suffixes("json", "xml"));
    }

    /** Never called: a parse that calls it fails the test. */
    private static final MediaTypeValue<MediaType> NOT_CALLED_VALUE = (text, from, to, slash, subtypeEnd) -> {
        throw new AssertionError("value function called");
    };
    private static final MediaTypeRefusal<MediaType> NOT_CALLED_REFUSAL = new MediaTypeRefusal<>() {
        @Override
        public MediaType syntax(CharSequence text, int from, int to, Reason reason, int index) {
            throw new AssertionError("syntax refusal called");
        }

        @Override
        public MediaType length(CharSequence text, int from, int to, Constraint constraint, int limit) {
            throw new AssertionError("length refusal called");
        }

        @Override
        public MediaType constraint(CharSequence text, int from, int to, Constraint constraint, int slash,
                int subtypeEnd) {
            throw new AssertionError("constraint refusal called");
        }
    };

    /** What a parse came to, compared whole: the value, or the exception's type, codes, detail and message. */
    private record Outcome(Object value, Class<?> type, Object code, int index, String detail, String message) {
    }

    /**
     * The tables' texts, and a fuzz: each with characters changed, inserted or removed. Each test loops over them,
     * so that the fuzz is not counted as hundreds of tests.
     */
    static final List<String> TEXTS = texts();

    private static List<String> texts() {
        List<String> seeds = new ArrayList<>(ConfigurableParserTest.MEDIA_TYPES);
        seeds.addAll(SyntaxReasonTest.ADMITTED);
        SyntaxReasonTest.REFUSED.forEach(refused -> seeds.add(refused.text()));
        seeds.addAll(List.of("a/b;x=1;y=2;z=3;X=4", "Application/LD+YAML", "text/plain; A=b"));
        List<String> texts = new ArrayList<>(seeds);
        Random random = new Random(1268);
        String alphabet = "aZ09/;= \t\"\\*+-.!#\u00e9\u0001xjsontml";
        for (int i = 0; i < 600; i++) {
            StringBuilder text = new StringBuilder(seeds.get(random.nextInt(seeds.size())));
            for (int n = 1 + random.nextInt(3); n > 0; n--) {
                char c = alphabet.charAt(random.nextInt(alphabet.length()));
                int at = text.isEmpty() ? 0 : random.nextInt(text.length());
                switch (random.nextInt(3)) {
                    case 0 -> text.insert(at, c);
                    case 1 -> {
                        if (!text.isEmpty()) {
                            text.setCharAt(at, c);
                        }
                    }
                    default -> {
                        if (!text.isEmpty()) {
                            text.deleteCharAt(at);
                        }
                    }
                }
            }
            texts.add(text.toString());
        }
        return List.copyOf(texts);
    }

    @ParameterizedTest
    @MethodSource("builders")
    void withMediaTypeOfAndTheThrowingRefusalItIsTheDefault(MediaTypeParser.Builder<MediaType> builder) {
        MediaTypeParser<MediaType> parser = builder.build();
        MediaTypeParser<MediaType> bound = builder.reading(MediaType::of, MediaTypeRefusal.throwing()).build();
        for (String text : TEXTS) {
            String buffer = "{" + text + "}";
            int to = text.length() + 1;
            Outcome expected = outcome(() -> parser.parse(text));
            assertEquals(expected, outcome(() -> bound.parse(text)), text);
            assertEquals(expected, outcome(() -> bound.parse(new StringBuilder(text))), text);
            Outcome ranged = expected.type() != MediaTypeSyntaxException.class || expected.index() < 0 ? expected
                    : new Outcome(null, expected.type(), expected.code(), expected.index() + 1, expected.detail(),
                            "at index " + (expected.index() + 1) + ", the text " + expected.detail());
            assertEquals(ranged, outcome(() -> parser.parse(buffer, 1, to)), text);
            assertEquals(ranged, outcome(() -> bound.parse(buffer, 1, to)), text);
        }
    }

    /** Whole and ranged, a value goes to the parser's own value function and a refusal to its own refusal. */
    @ParameterizedTest
    @MethodSource("builders")
    void eachFunctionReceivesWhatTheExceptionCarries(MediaTypeParser.Builder<MediaType> builder) {
        MediaTypeParser<MediaType> parser = builder.build();
        for (String text : TEXTS) {
            String buffer = "{" + text + "}";
            for (int shift : new int[] {0, 1}) {
                CharSequence given = shift == 0 ? text : buffer;
                Recording recording = new Recording();
                MediaTypeParser<Object> recorded = builder.reading(recording, recording).build();
                Object answered = shift == 0 ? recorded.parse(text) : recorded.parse(buffer, 1, text.length() + 1);
                try {
                    MediaType parsed = parser.parse(text);
                    assertEquals(List.of("value " + parsed), recording.calls, text);
                    assertSame(Recording.VALUE, answered, text);
                } catch (MediaTypeSyntaxException e) {
                    assertEquals(List.of("syntax " + e.reason() + " " + (e.index() < 0 ? -1 : e.index() + shift)
                            + " " + e.detail()), recording.calls, text);
                    assertSame(Recording.SYNTAX, answered, text);
                } catch (MediaTypeConstraintException e) {
                    assertEquals(List.of("constraint " + e.constraint() + " " + MediaTypeParser.ANY.parse(text)),
                            recording.calls, text);
                    assertSame(Recording.CONSTRAINT, answered, text);
                }
                assertTrue(recording.texts.stream().allMatch(seen -> seen == given), "the caller's own sequence");
            }
        }
    }

    @Test
    void aConstraintRefusalMayAcceptTheValue() {
        MediaTypeRefusal<MediaType> accepting = MediaTypeRefusal.of(
                (text, from, to, reason, index) -> {
                    throw new AssertionError(reason);
                },
                (text, from, to, constraint, limit) -> {
                    throw new AssertionError(constraint);
                },
                (text, from, to, constraint, slash, subtypeEnd) -> MediaType.of(text, from, to, slash, subtypeEnd));
        MediaTypeParser<MediaType> parser = JSON_ONLY_OPTIONS.reading(MediaType::of, accepting).build();
        assertEquals(MediaType.parse("text/html;q=1"), parser.parse("Text/HTML; Q=1"));
        assertEquals(MediaType.parse("application/xml"), parser.parse("<application/xml>", 1, 16));
    }

    /** The refusal is told which limit, what it is and the range given, and {@code value} is not called. */
    @Test
    void theRefusalReceivesTheLengthsConstraintAndTheLimitInForce() {
        MediaTypeRefusal<String> told = MediaTypeRefusal.of(
                (text, from, to, reason, index) -> text + " " + from + " " + to + " " + reason + " " + index,
                (text, from, to, constraint, limit) -> text + " " + from + " " + to + " " + constraint + " " + limit,
                (text, from, to, constraint, slash, subtypeEnd) -> {
                    throw new AssertionError(constraint);
                });
        MediaTypeValue<String> read = (text, from, to, slash, subtypeEnd) -> "read";
        MediaTypeParser<String> parser = MediaType.parser().minLength(4).maxLength(6).reading(read, told).build();
        String text = "<text/html>";
        assertEquals(text + " 1 10 MAX_LENGTH 6", parser.parse(text, 1, 10));
        assertEquals(text + " 1 4 MIN_LENGTH 4", parser.parse(text, 1, 4));
        assertEquals(text + " 1 5 NO_SLASH -1", parser.parse(text, 1, 5));
        assertEquals("read", parser.parse(text, 1, 7));
        String longer = "x".repeat(1_025);
        assertEquals(longer + " 0 1025 MAX_LENGTH 1024", MediaType.parser().reading(read, told).build().parse(longer));
    }

    /** Each kind goes to its own function, with the arguments a refusal's method receives. */
    @Test
    void ofRoutesEachKindToItsOwnFunction() {
        MediaTypeRefusal<String> refusal = MediaTypeRefusal.of(
                (text, from, to, reason, index) -> "syntax " + from + " " + to + " " + reason + " " + index,
                (text, from, to, constraint, limit) -> "length " + from + " " + to + " " + constraint + " " + limit,
                (text, from, to, constraint, slash, subtypeEnd) -> "constraint " + from + " " + to + " " + constraint
                        + " " + slash + " " + subtypeEnd);
        MediaTypeValue<String> read = (text, from, to, slash, subtypeEnd) -> "read";
        MediaTypeParser<String> any = MediaType.parser().reading(read, refusal).build();
        MediaTypeParser<String> jsonOnly = JSON_ONLY_OPTIONS.reading(read, refusal).build();
        assertEquals("syntax 1 9 NO_SLASH -1", any.parse("<texthtml>", 1, 9));
        assertEquals("syntax 1 7 MEDIA_RANGE 6", any.parse("<text/*>", 1, 7));
        assertEquals("length 0 1025 MAX_LENGTH 1024", any.parse("x".repeat(1_025)));
        assertEquals("length 0 3 MIN_LENGTH 4", MediaType.parser().minLength(4).reading(read, refusal).build()
                .parse("a/b"));
        assertEquals("constraint 1 10 TYPES 5 10", jsonOnly.parse("<text/html>", 1, 10));
        assertEquals("read", jsonOnly.parse("application/json"));
    }

    /** A refusal of lambdas answers a text past the limit, as its caller wrote it, and nothing is thrown. */
    @Test
    void aRefusalOfLambdasNeverThrowsForALongText() {
        MediaTypeRefusal<MediaType> nothing = MediaTypeRefusal.of((text, from, to, reason, index) -> null,
                (text, from, to, constraint, limit) -> null, (text, from, to, constraint, slash, subtypeEnd) -> null);
        MediaTypeParser<MediaType> any = MediaType.parser().reading(NOT_CALLED_VALUE, nothing).build();
        MediaTypeParser<MediaType> jsonOnly = JSON_ONLY_OPTIONS.reading(NOT_CALLED_VALUE, nothing).build();
        for (String text : List.of("x".repeat(1_025), "text/html;a=" + "b".repeat(1 << 20), "\u0007".repeat(5_000))) {
            assertNull(any.parse(text));
            assertNull(jsonOnly.parse(text));
        }
    }

    @Test
    void ofTakesNoNullFunction() {
        assertEquals("syntax", assertThrows(NullPointerException.class, () -> MediaTypeRefusal.of(null,
                (t, f, to, c, l) -> null, (t, f, to, c, s, e) -> null)).getMessage());
        assertEquals("length", assertThrows(NullPointerException.class, () -> MediaTypeRefusal.of(
                (t, f, to, r, i) -> null, null, (t, f, to, c, s, e) -> null)).getMessage());
        assertEquals("constraint", assertThrows(NullPointerException.class, () -> MediaTypeRefusal.of(
                (t, f, to, r, i) -> null, (t, f, to, c, l) -> null, null)).getMessage());
    }

    @Test
    void aRefusalsReturnIsTheResultAndIsNotJudged() {
        MediaType html = MediaType.parse("text/html");
        MediaTypeParser<MediaType> replacing = JSON_ONLY_OPTIONS.reading(MediaType::of, new Sentinel<>(html)).build();
        assertSame(html, replacing.parse("text/html"));
        assertSame(html, replacing.parse("not a media type"));
        assertSame(html, MediaType.parser().reading(MediaType::of, new Sentinel<>(html)).build().parse("text/*"));
        MediaTypeParser<MediaType> nothing = JSON_ONLY_OPTIONS.reading(MediaType::of, new Sentinel<>(null)).build();
        assertNull(nothing.parse("text/html"));
        assertNull(nothing.parse("{text/html}", 1, 10));
        assertEquals(Optional.of(Constraint.TYPES), JSON_ONLY.violation(html), "what was returned was refused");
    }

    @Test
    void aValueFunctionMayReturnAnInstanceItHolds() {
        MediaType json = MediaType.parse("application/json");
        MediaTypeValue<MediaType> interned = (text, from, to, slash, subtypeEnd) ->
                subtypeEnd == to && slash - from == 11 && to - slash == 5
                        && text.subSequence(from, to).toString().equalsIgnoreCase("application/json") ? json
                        : MediaType.of(text, from, to, slash, subtypeEnd);
        MediaTypeRefusal<MediaType> throwing = MediaTypeRefusal.throwing();
        assertSame(json, MediaType.parser().reading(interned, throwing).build().parse("Application/JSON"));
        MediaTypeParser<MediaType> jsonOnly = JSON_ONLY_OPTIONS.reading(interned, throwing).build();
        assertSame(json, jsonOnly.parse("<application/json>", 1, 17));
        assertEquals(MediaType.parse("application/ld+json"), jsonOnly.parse("application/ld+json"));
        MediaTypeValue<String> named = (text, from, to, slash, subtypeEnd) -> text.subSequence(from, slash)
                .toString();
        MediaTypeParser<String> types = MediaType.parser().reading(named, new Sentinel<>("refused")).build();
        assertEquals("Text", types.parse("Text/html"));
        assertSame("refused", types.parse("Text"));
    }

    /** The README's validating parser: it agrees with {@code isValid}, and its refusal is told why and where. */
    @Test
    void aBooleanParserValidatesAndItsRefusalKeepsTheReasonAndIndex() {
        final class Why {
            Enum<?> code;
            int index = -1;
        }
        Why why = new Why();
        MediaTypeRefusal<Boolean> keeping = MediaTypeRefusal.of(
                (t, from, to, reason, index) -> {
                    why.code = reason;
                    why.index = index;
                    return Boolean.FALSE;
                },
                (t, from, to, constraint, limit) -> {
                    why.code = constraint;
                    why.index = -1;
                    return Boolean.FALSE;
                },
                (t, from, to, constraint, slash, subtypeEnd) -> {
                    why.code = constraint;
                    why.index = -1;
                    return Boolean.FALSE;
                });
        MediaTypeValue<Boolean> valid = (t, from, to, slash, subtypeEnd) -> Boolean.TRUE;
        MediaTypeParser<Boolean> any = MediaType.parser().reading(valid, keeping).build();
        MediaTypeParser<Boolean> jsonOnly = JSON_ONLY_OPTIONS.reading(valid, keeping).build();

        assertSame(Boolean.TRUE, any.parse("Text/HTML; Charset=\"UTF-8\""));
        assertSame(Boolean.TRUE, any.parse("<application/json>", 1, 17));
        assertSame(Boolean.TRUE, jsonOnly.parse("application/ld+json"));
        assertNull(why.code, "no refusal was called");

        assertSame(Boolean.FALSE, any.parse("<text/*>", 1, 7));
        assertEquals(Reason.MEDIA_RANGE + " 6", why.code + " " + why.index);
        assertSame(Boolean.FALSE, any.parse("text/html;charset"));
        assertEquals(Reason.PARAMETER_NAME + " 17", why.code + " " + why.index);
        assertSame(Boolean.FALSE, any.parse("x".repeat(1_025)));
        assertEquals(Constraint.MAX_LENGTH + " -1", why.code + " " + why.index);
        assertSame(Boolean.FALSE, any.parse("<text/*>", 1, 7));
        assertEquals(Reason.MEDIA_RANGE + " 6", why.code + " " + why.index);
        assertSame(Boolean.FALSE, jsonOnly.parse("<text/html>", 1, 10));
        assertEquals(Constraint.TYPES + " -1", why.code + " " + why.index);

        for (String text : List.of("text/html", "text/*", "texthtml", "text/html;charset", "x".repeat(1_025))) {
            assertEquals(MediaTypeParser.ANY.isValid(text), any.parse(text), text);
        }
    }

    @Test
    void theValueFunctionIsNotCalledWhereAConstraintRefuses() {
        MediaType html = MediaType.parse("text/html");
        MediaTypeParser<MediaType> sentinel = JSON_ONLY_OPTIONS.reading(NOT_CALLED_VALUE, new Sentinel<>(html)).build();
        assertSame(html, sentinel.parse("text/html"));
        assertSame(html, sentinel.parse("application/json;a=b"));
        assertSame(html, sentinel.parse("<application/xml>", 1, 16));
        assertThrows(MediaTypeConstraintException.class,
                () -> JSON_ONLY_OPTIONS.reading(NOT_CALLED_VALUE, MediaTypeRefusal.throwing()).build()
                        .parse("text/html"));
    }

    @ParameterizedTest
    @MethodSource("builders")
    void theValueFunctionIsNotCalledWhereTheTextIsRefused(MediaTypeParser.Builder<MediaType> builder) {
        MediaType html = MediaType.parse("text/html");
        MediaTypeParser<MediaType> sentinel = builder.reading(NOT_CALLED_VALUE, new Sentinel<>(html)).build();
        for (SyntaxReasonTest.Refused refused : SyntaxReasonTest.REFUSED) {
            assertSame(html, sentinel.parse(refused.text()), refused.text());
        }
    }

    /**
     * {@code isValid} and {@code violation} consult neither of a parser's functions, and {@code tryParse} its value
     * function alone: the three answer as the parser of the same options without them.
     */
    @ParameterizedTest
    @MethodSource("builders")
    void theFormsThatStateAVerdictConsultNoCallersFunction(MediaTypeParser.Builder<MediaType> builder) {
        MediaTypeParser<MediaType> plain = builder.build();
        MediaTypeParser<MediaType> neither = builder.reading(NOT_CALLED_VALUE, NOT_CALLED_REFUSAL).build();
        MediaTypeParser<MediaType> valueAlone = builder.reading(MediaType::of, NOT_CALLED_REFUSAL).build();
        for (String text : TEXTS) {
            Optional<MediaType> admitted = plain.tryParse(text);
            assertEquals(admitted, valueAlone.tryParse(text), text);
            assertEquals(admitted.isPresent(), neither.isValid(text), text);
            if (MediaType.isValid(text)) {
                assertEquals(admitted.isEmpty(), neither.violation(MediaType.parse(text)).isPresent(), text);
            }
        }
    }

    /** {@code tryParse} answers a refusal empty itself, and a value is the bound function's, null answered empty. */
    @Test
    void tryParseMakesItsValueWithTheBoundFunctionAndNeverCallsTheBoundRefusal() {
        MediaTypeValue<String> named = (text, from, to, slash, subtypeEnd) -> text.subSequence(from, slash)
                .toString();
        MediaTypeRefusal<String> notCalled = MediaTypeRefusal.of(
                (text, from, to, reason, index) -> {
                    throw new AssertionError(reason);
                },
                (text, from, to, constraint, limit) -> {
                    throw new AssertionError(constraint);
                },
                (text, from, to, constraint, slash, subtypeEnd) -> {
                    throw new AssertionError(constraint);
                });
        MediaTypeParser<String> types = JSON_ONLY_OPTIONS.reading(named, notCalled).build();
        assertEquals(Optional.of("Application"), types.tryParse("Application/ld+json"));
        assertEquals(Optional.empty(), types.tryParse("application/json;a=b"));
        assertEquals(Optional.empty(), types.tryParse("text/json"));
        assertEquals(Optional.empty(), types.tryParse("text"));
        assertEquals(Optional.empty(), types.tryParse("x".repeat(1_025)));
        MediaTypeParser<String> nulls = MediaType.parser().reading((text, from, to, slash, end) -> (String) null,
                notCalled).build();
        assertEquals(Optional.empty(), nulls.tryParse("text/html"));
    }

    /**
     * {@code reading} copies the options set so far into a builder of its own, and the builder it was called on keeps
     * its functions, so that no reference to a builder builds a parser of another value than its type says.
     */
    @Test
    void readingLeavesTheBuilderItIsCalledOnAsItWas() {
        MediaTypeParser.Builder<MediaType> options = MediaType.parser().types("application").maxLength(20);
        MediaTypeParser.Builder<String> reading = options.reading((text, from, to, slash, end) -> "read",
                new Sentinel<>("refused"));
        options.types("text");
        MediaTypeParser<MediaType> parser = options.build();
        MediaTypeParser<String> read = reading.build();
        assertEquals(MediaType.parse("text/html"), parser.parse("text/html"));
        assertEquals("read", read.parse("application/json"));
        assertEquals("refused", read.parse("text/html"));
        assertEquals(List.of("application") + " " + 20, read.types() + " " + read.maxLength());
        assertThrows(MediaTypeConstraintException.class, () -> parser.parse("application/json"));
    }

    /** {@code MediaType.of} judges the components again, so a caller's arguments never make an invalid value. */
    @Test
    void ofRefusesWhatIsNotAMediaTypesComponents() {
        assertEquals(MediaType.parse("text/html;a=\"b\""), MediaType.of("<Text/HTML ; A=\"b\">", 1, 18, 5, 10));
        for (int[] at : new int[][] {{0, 9, 3, 9}, {0, 9, 4, 8}, {0, 9, 4, 10}, {0, 9, 9, 9}, {0, 4, 4, 9},
                {0, 9, -1, 9}, {0, 9, 4, 4}, {0, 9, 4, 3}, {5, 9, 4, 9}}) {
            assertThrows(IllegalArgumentException.class,
                    () -> MediaType.of("text/html", at[0], at[1], at[2], at[3]), () -> Arrays.toString(at));
        }
        // A valid name on each side of the slash given, which is no '/'.
        assertThrows(IllegalArgumentException.class, () -> MediaType.of("text;html", 0, 9, 4, 9));
        assertThrows(IllegalArgumentException.class, () -> MediaType.of("texthtml", 0, 8, 3, 8));
        // A valid subtype that runs past the range, within the text.
        assertThrows(IllegalArgumentException.class, () -> MediaType.of("text/html", 0, 8, 4, 9));
        for (String text : List.of("*/html", "text/*", "te xt/html", "text/ht ml", "text/html;a", "text/html ",
                "text/html;a=1;A=2")) {
            int slash = text.indexOf('/');
            int end = MediaType.subtypeEnd(text, slash + 1, text.length());
            assertThrows(IllegalArgumentException.class, () -> MediaType.of(text, 0, text.length(), slash, end),
                    text);
        }
        assertThrows(IndexOutOfBoundsException.class, () -> MediaType.of("text/html", 0, 10, 4, 9));
        assertThrows(NullPointerException.class, () -> MediaType.of(null, 0, 0, 0, 0));
    }

    @Test
    void aParserIsImmutableByConstruction() {
        assertTrue(Modifier.isFinal(MediaTypeParser.class.getModifiers()));
        for (Field field : MediaTypeParser.class.getDeclaredFields()) {
            assertTrue(Modifier.isFinal(field.getModifiers()) && Modifier.isPrivate(field.getModifiers())
                    || Modifier.isStatic(field.getModifiers()), field::toString);
        }
    }

    @Test
    void aNullFunctionIsRefusedWhenItIsBoundAndNotAtTheFirstParse() {
        MediaTypeRefusal<MediaType> throwing = MediaTypeRefusal.throwing();
        assertEquals("value", assertThrows(NullPointerException.class,
                () -> JSON_ONLY_OPTIONS.reading(null, throwing)).getMessage());
        assertEquals("refusal", assertThrows(NullPointerException.class,
                () -> JSON_ONLY_OPTIONS.reading(MediaType::of, null)).getMessage());
    }

    @Test
    void aNullTextIsRefusedWhateverTheParser() {
        MediaTypeParser<String> read = JSON_ONLY_OPTIONS.reading((t, f, to, s, end) -> "read",
                new Sentinel<>("refused")).build();
        for (MediaTypeParser<?> parser : List.of(MediaTypeParser.ANY, JSON_ONLY, read)) {
            assertEquals("text", assertThrows(NullPointerException.class, () -> parser.parse(null)).getMessage());
            assertEquals("text", assertThrows(NullPointerException.class, () -> parser.parse(null, 0, 0))
                    .getMessage());
            assertEquals("text", assertThrows(NullPointerException.class, () -> parser.tryParse(null)).getMessage());
            assertEquals("text", assertThrows(NullPointerException.class, () -> parser.isValid(null)).getMessage());
            assertThrows(IndexOutOfBoundsException.class, () -> parser.parse("text/html", 3, 2));
            assertThrows(IndexOutOfBoundsException.class, () -> parser.parse("text/html", -1, 9));
        }
    }

    @Test
    void theThrowingRefusalIsOneInstanceForEveryValue() {
        MediaTypeRefusal<MediaType> mediaTypes = MediaTypeRefusal.throwing();
        MediaTypeRefusal<String> strings = MediaTypeRefusal.throwing();
        assertSame(mediaTypes, strings);
        MediaTypeParser<String> parser = MediaType.parser().reading((t, f, to, s, end) -> "a", strings).build();
        MediaTypeSyntaxException e = assertThrows(MediaTypeSyntaxException.class, () -> parser.parse("<text/*>", 1, 7));
        assertEquals(Reason.MEDIA_RANGE + " 6", e.reason() + " " + e.index());
    }

    private static Outcome outcome(Supplier<Object> parse) {
        try {
            return new Outcome(parse.get(), null, null, 0, null, null);
        } catch (MediaTypeSyntaxException e) {
            return new Outcome(null, e.getClass(), e.reason(), e.index(), e.detail(), e.getMessage());
        } catch (MediaTypeConstraintException e) {
            return new Outcome(null, e.getClass(), e.constraint(), 0, null, e.getMessage());
        }
    }

    /** A refusal that answers every refusal with the one value it holds. */
    private record Sentinel<T>(T answer) implements MediaTypeRefusal<T> {

        @Override
        public T syntax(CharSequence text, int from, int to, Reason reason, int index) {
            return answer;
        }

        @Override
        public T length(CharSequence text, int from, int to, Constraint constraint, int limit) {
            return answer;
        }

        @Override
        public T constraint(CharSequence text, int from, int to, Constraint constraint, int slash, int subtypeEnd) {
            return answer;
        }
    }

    /**
     * Both functions, recording each call's arguments and answering with a marker of which was called. A syntax
     * refusal is recorded with the detail its arguments word, and a value and a constraint with the media type its
     * components make.
     */
    private static final class Recording implements MediaTypeValue<Object>, MediaTypeRefusal<Object> {

        static final Object VALUE = new Object();
        static final Object SYNTAX = new Object();
        static final Object CONSTRAINT = new Object();

        final List<String> calls = new ArrayList<>();
        final List<CharSequence> texts = new ArrayList<>();

        @Override
        public Object of(CharSequence text, int from, int to, int slash, int subtypeEnd) {
            texts.add(text);
            calls.add("value " + MediaType.of(text, from, to, slash, subtypeEnd));
            return VALUE;
        }

        @Override
        public Object syntax(CharSequence text, int from, int to, Reason reason, int index) {
            texts.add(text);
            calls.add("syntax " + reason + " " + index + " "
                    + MediaTypeSyntaxException.detail(text, from, to, reason, index));
            return SYNTAX;
        }

        @Override
        public Object length(CharSequence text, int from, int to, Constraint constraint, int limit) {
            throw new AssertionError("no text of the tables is refused for its length");
        }

        @Override
        public Object constraint(CharSequence text, int from, int to, Constraint constraint, int slash,
                int subtypeEnd) {
            texts.add(text);
            calls.add("constraint " + constraint + " " + MediaType.of(text, from, to, slash, subtypeEnd));
            return CONSTRAINT;
        }
    }
}
