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
 * The caller's functions of a {@link MediaTypeFormat}: the value function given at {@code readValue}, and the
 * {@link MediaTypeFormat.ReadRefusal} the format is built with. With {@code MediaType::of} and
 * {@link MediaTypeFormat.ReadRefusal#throwing()} a read is {@code readMediaType} exactly, each function receives what
 * the library's exception carries, what the value function returns is the read's result, the exception a refusal
 * answers is what the read throws, and the forms that state a verdict consult no refusal, {@code tryReadValue} the
 * value function alone.
 */
class CallerFunctionsTest {

    private static final MediaTypeFormat JSON_ONLY = jsonOnly().build();

    private static MediaTypeFormat.Builder jsonOnly() {
        return MediaTypeFormat.builder().refuseParameters(true).types("application").suffixes("json");
    }

    /** Builders and not formats, so that each test builds its own refusal into the same options. */
    static Stream<MediaTypeFormat.Builder> builders() {
        return Stream.of(MediaTypeFormat.builder(), MediaTypeFormat.builder().refuseParameters(true),
                MediaTypeFormat.builder().types("Text", "image"), MediaTypeFormat.builder().suffixes("JSON"),
                MediaTypeFormat.builder().refuseParameters(true).types("application").suffixes("json", "xml"));
    }

    /** Never called: a read that calls it fails the test. */
    private static final MediaTypeValue<MediaType> NOT_CALLED_VALUE = (text, from, to, slash, subtypeEnd) -> {
        throw new AssertionError("value function called");
    };
    private static final MediaTypeFormat.ReadRefusal NOT_CALLED_REFUSAL = new MediaTypeFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, MediaTypeFormat format, Reason reason,
                int index) {
            throw new AssertionError("syntax refusal called");
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, MediaTypeFormat format,
                Constraint constraint, long count, long bound) {
            throw new AssertionError("length refusal called");
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, MediaTypeFormat format,
                Constraint constraint, int slash, int subtypeEnd) {
            throw new AssertionError("constraint refusal called");
        }
    };
    private static final MediaTypeFormat.WriteRefusal NOT_CALLED_WRITE = new MediaTypeFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, MediaTypeFormat format, Reason reason, int index) {
            throw new AssertionError("write refusal called");
        }

        @Override
        public RuntimeException length(MediaTypeFormat format, Constraint constraint, long count, long bound) {
            throw new AssertionError("write refusal called");
        }

        @Override
        public RuntimeException constraint(CharSequence text, MediaTypeFormat format, Constraint constraint, int slash,
                int subtypeEnd) {
            throw new AssertionError("write refusal called");
        }
    };

    /** What a read came to, compared whole: the value, or the exception's type, codes, detail and message. */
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
    void withMediaTypeOfAndTheThrowingRefusalItIsTheDefault(MediaTypeFormat.Builder builder) {
        MediaTypeFormat format = builder.build();
        MediaTypeFormat bound = builder.readRefusal(MediaTypeFormat.ReadRefusal.throwing()).build();
        for (String text : TEXTS) {
            String buffer = "{" + text + "}";
            int to = text.length() + 1;
            Outcome expected = outcome(() -> format.readMediaType(text));
            assertEquals(expected, outcome(() -> bound.readValue(text, MediaType::of)), text);
            assertEquals(expected, outcome(() -> bound.readValue(new StringBuilder(text), MediaType::of)), text);
            Outcome ranged = expected.type() != MediaTypeSyntaxException.class || expected.index() < 0 ? expected
                    : new Outcome(null, expected.type(), expected.code(), expected.index() + 1, expected.detail(),
                            "at index " + (expected.index() + 1) + ", the text " + expected.detail());
            assertEquals(ranged, outcome(() -> format.readMediaType(buffer, 1, to)), text);
            assertEquals(ranged, outcome(() -> bound.readValue(buffer, 1, to, MediaType::of)), text);
        }
    }

    /** Whole and ranged, a value goes to the read's value function, and a refusal to the format's refusal. */
    @ParameterizedTest
    @MethodSource("builders")
    void eachFunctionReceivesWhatTheExceptionCarries(MediaTypeFormat.Builder builder) {
        MediaTypeFormat format = builder.build();
        for (String text : TEXTS) {
            String buffer = "{" + text + "}";
            for (int shift : new int[] {0, 1}) {
                CharSequence given = shift == 0 ? text : buffer;
                Recording recording = new Recording();
                MediaTypeFormat recorded = builder.readRefusal(recording).build();
                Object answered;
                try {
                    answered = shift == 0 ? recorded.readValue(text, recording)
                            : recorded.readValue(buffer, 1, text.length() + 1, recording);
                } catch (Marker marker) {
                    answered = marker;
                }
                try {
                    MediaType read = format.readMediaType(text);
                    assertEquals(List.of("value " + read), recording.calls, text);
                    assertSame(Recording.VALUE, answered, text);
                } catch (MediaTypeSyntaxException e) {
                    assertEquals(List.of("syntax " + e.reason() + " " + (e.index() < 0 ? -1 : e.index() + shift)
                            + " " + e.detail()), recording.calls, text);
                    assertSame(Recording.SYNTAX, answered, text);
                } catch (MediaTypeConstraintException e) {
                    assertEquals(List.of("constraint " + e.constraint() + " "
                            + MediaTypeFormat.STANDARD.readMediaType(text)), recording.calls, text);
                    assertSame(Recording.CONSTRAINT, answered, text);
                }
                assertTrue(recording.texts.stream().allMatch(seen -> seen == given), "the caller's own sequence");
            }
        }
    }

    /** Each kind goes to its own method, told which bound, what it is and the range given; no value is made. */
    @Test
    void eachKindGoesToItsOwnMethodWithTheBoundInForce() {
        MediaTypeFormat.ReadRefusal told = new MediaTypeFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, MediaTypeFormat format, Reason reason,
                    int index) {
                return new Told("syntax " + from + " " + to + " " + reason + " " + index);
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, MediaTypeFormat format,
                    Constraint constraint, long count, long bound) {
                return new Told("length " + from + " " + to + " " + constraint + " " + bound);
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, MediaTypeFormat format,
                    Constraint constraint, int slash, int subtypeEnd) {
                return new Told("constraint " + from + " " + to + " " + constraint + " " + slash + " " + subtypeEnd);
            }
        };
        MediaTypeValue<String> read = (text, from, to, slash, subtypeEnd) -> "read";
        MediaTypeFormat bounded = MediaTypeFormat.builder().minLength(4).maxLength(6).readRefusal(told).build();
        String text = "<text/html>";
        assertEquals("length 1 10 MAX_LENGTH 6", told(() -> bounded.readValue(text, 1, 10, read)));
        assertEquals("length 1 4 MIN_LENGTH 4", told(() -> bounded.readValue(text, 1, 4, read)));
        assertEquals("syntax 1 5 NO_SLASH -1", told(() -> bounded.readValue(text, 1, 5, read)));
        assertEquals("read", bounded.readValue(text, 1, 7, read));
        MediaTypeFormat any = MediaTypeFormat.builder().readRefusal(told).build();
        MediaTypeFormat json = jsonOnly().readRefusal(told).build();
        assertEquals("syntax 1 9 NO_SLASH -1", told(() -> any.readMediaType("<texthtml>", 1, 9)));
        assertEquals("syntax 1 7 MEDIA_RANGE 6", told(() -> any.readMediaType("<text/*>", 1, 7)));
        assertEquals("length 0 1025 MAX_LENGTH 1024", told(() -> any.readMediaType("x".repeat(1_025))));
        assertEquals("constraint 1 10 TYPES 5 10", told(() -> json.readMediaType("<text/html>", 1, 10)));
        assertEquals("read", json.readValue("application/json", read));
    }

    @Test
    void theBuilderTakesNoNullRefusalAndAReadNoNullValueFunction() {
        assertEquals("refusal", assertThrows(NullPointerException.class,
                () -> MediaTypeFormat.builder().readRefusal(null)).getMessage());
        assertEquals("refusal", assertThrows(NullPointerException.class,
                () -> MediaTypeFormat.builder().writeRefusal(null)).getMessage());
        for (MediaTypeFormat format : List.of(MediaTypeFormat.STANDARD, JSON_ONLY)) {
            assertEquals("value", assertThrows(NullPointerException.class,
                    () -> format.readValue("application/json", null)).getMessage());
            assertEquals("value", assertThrows(NullPointerException.class,
                    () -> format.tryReadValue("application/json", 0, 16, null)).getMessage());
        }
    }

    @Test
    void aValueFunctionMayReturnAnInstanceItHolds() {
        MediaType json = MediaTypeFormat.STANDARD.readMediaType("application/json");
        MediaTypeValue<MediaType> interned = (text, from, to, slash, subtypeEnd) ->
                subtypeEnd == to && slash - from == 11 && to - slash == 5
                        && text.subSequence(from, to).toString().equalsIgnoreCase("application/json") ? json
                        : MediaType.of(text, from, to, slash, subtypeEnd);
        assertSame(json, MediaTypeFormat.STANDARD.readValue("Application/JSON", interned));
        assertSame(json, JSON_ONLY.readValue("<application/json>", 1, 17, interned));
        assertEquals(MediaTypeFormat.STANDARD.readMediaType("application/ld+json"),
                JSON_ONLY.readValue("application/ld+json", interned));
        MediaTypeValue<String> named = (text, from, to, slash, subtypeEnd) -> text.subSequence(from, slash)
                .toString();
        assertEquals("Text", MediaTypeFormat.STANDARD.readValue("Text/html", named));
        assertEquals("the value function answered null", assertThrows(NullPointerException.class,
                () -> MediaTypeFormat.STANDARD.readValue("Text/html", (text, from, to, slash, end) -> null))
                .getMessage(), "a value function's null is refused, and not answered");
    }

    /** A refusal may keep why and where, and answer one exception it holds: a read then makes none. */
    @Test
    void aRefusalMayKeepTheReasonAndIndexAndAnswerAHeldException() {
        final class Why implements MediaTypeFormat.ReadRefusal {
            static final RuntimeException REFUSED = new RuntimeException("refused", null, false, false) {
            };
            Enum<?> code;
            int index = -1;

            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, MediaTypeFormat format, Reason reason,
                    int index) {
                this.code = reason;
                this.index = index;
                return REFUSED;
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, MediaTypeFormat format,
                    Constraint constraint, long count, long bound) {
                this.code = constraint;
                this.index = -1;
                return REFUSED;
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, MediaTypeFormat format,
                    Constraint constraint, int slash, int subtypeEnd) {
                this.code = constraint;
                this.index = -1;
                return REFUSED;
            }
        }
        Why why = new Why();
        MediaTypeFormat any = MediaTypeFormat.builder().readRefusal(why).build();
        MediaTypeFormat json = jsonOnly().readRefusal(why).build();
        any.readMediaType("Text/HTML; Charset=\"UTF-8\"");
        json.readMediaType("application/ld+json");
        assertNull(why.code, "no refusal was called");
        assertSame(Why.REFUSED, assertThrows(RuntimeException.class, () -> any.readMediaType("<text/*>", 1, 7)));
        assertEquals(Reason.MEDIA_RANGE + " 6", why.code + " " + why.index);
        assertSame(Why.REFUSED, assertThrows(RuntimeException.class, () -> any.readMediaType("text/html;charset")));
        assertEquals(Reason.PARAMETER_NAME + " 17", why.code + " " + why.index);
        assertSame(Why.REFUSED, assertThrows(RuntimeException.class, () -> any.readMediaType("x".repeat(1_025))));
        assertEquals(Constraint.MAX_LENGTH + " -1", why.code + " " + why.index);
        assertSame(Why.REFUSED, assertThrows(RuntimeException.class, () -> json.readMediaType("<text/html>", 1, 10)));
        assertEquals(Constraint.TYPES + " -1", why.code + " " + why.index);
    }

    @Test
    void theValueFunctionIsNotCalledWhereAConstraintRefuses() {
        for (String text : List.of("text/html", "application/xml")) {
            assertThrows(MediaTypeConstraintException.class, () -> JSON_ONLY.readValue(text, NOT_CALLED_VALUE), text);
            assertEquals(Optional.empty(), JSON_ONLY.tryReadValue(text, NOT_CALLED_VALUE), text);
        }
        assertThrows(MediaTypeSyntaxException.class, () -> JSON_ONLY.readValue("application/json;a=b",
                NOT_CALLED_VALUE));
        assertEquals(Optional.empty(), JSON_ONLY.tryReadValue("application/json;a=b", NOT_CALLED_VALUE));
        assertThrows(MediaTypeConstraintException.class,
                () -> JSON_ONLY.readValue("<application/xml>", 1, 16, NOT_CALLED_VALUE));
    }

    @ParameterizedTest
    @MethodSource("builders")
    void theValueFunctionIsNotCalledWhereTheTextIsRefused(MediaTypeFormat.Builder builder) {
        MediaTypeFormat format = builder.build();
        for (SyntaxReasonTest.Refused refused : SyntaxReasonTest.REFUSED) {
            assertThrows(MediaTypeSyntaxException.class, () -> format.readValue(refused.text(), NOT_CALLED_VALUE),
                    refused.text());
            assertEquals(Optional.empty(), format.tryReadValue(refused.text(), NOT_CALLED_VALUE), refused.text());
        }
    }

    /**
     * {@code isValid}, {@code isWritable} and the {@code tryRead} reads never call the format's refusal: they answer as
     * the format of the same options built without it.
     */
    @ParameterizedTest
    @MethodSource("builders")
    void theFormsThatStateAVerdictConsultNoRefusal(MediaTypeFormat.Builder builder) {
        MediaTypeFormat plain = builder.build();
        MediaTypeFormat quiet = builder.readRefusal(NOT_CALLED_REFUSAL).writeRefusal(NOT_CALLED_WRITE).build();
        for (String text : TEXTS) {
            Optional<MediaType> admitted = plain.tryReadMediaType(text);
            assertEquals(admitted, quiet.tryReadMediaType(text), text);
            assertEquals(admitted, quiet.tryReadValue(text, MediaType::of), text);
            assertEquals(admitted.map(MediaType::toString).isPresent(), quiet.tryReadString(text).isPresent(), text);
            assertEquals(admitted.isPresent(), quiet.isValid(text), text);
            if (MediaTypeFormat.STANDARD.isValid(text)) {
                assertEquals(admitted.isPresent(), quiet.isWritable(MediaTypeFormat.STANDARD.readMediaType(text)),
                        text);
            }
        }
    }

    /** {@code tryReadValue} answers a refusal empty itself, and a value is the function's, which is not null. */
    @Test
    void tryReadValueMakesItsValueWithTheFunctionGiven() {
        MediaTypeValue<String> named = (text, from, to, slash, subtypeEnd) -> text.subSequence(from, slash)
                .toString();
        MediaTypeFormat types = jsonOnly().readRefusal(NOT_CALLED_REFUSAL).build();
        assertEquals(Optional.of("Application"), types.tryReadValue("Application/ld+json", named));
        assertEquals(Optional.empty(), types.tryReadValue("application/json;a=b", named));
        assertEquals(Optional.empty(), types.tryReadValue("text/json", named));
        assertEquals(Optional.empty(), types.tryReadValue("text", named));
        assertEquals(Optional.empty(), types.tryReadValue("x".repeat(1_025), named));
        assertEquals("the value function answered null", assertThrows(NullPointerException.class,
                () -> MediaTypeFormat.STANDARD.tryReadValue("text/html", (text, from, to, slash, end) -> (String) null))
                .getMessage());
    }

    /**
     * A value function that answers null is the caller's fault, in every read through it, whole or ranged, over each
     * type of sequence and under a caller's refusal: the same exception and message, and never an answer, so an empty
     * {@code tryReadValue} is a refusal and nothing else.
     */
    @Test
    void aValueFunctionThatAnswersNullFailsEveryReadThroughIt() {
        MediaTypeValue<String> none = (text, from, to, slash, subtypeEnd) -> null;
        MediaTypeFormat callers = jsonOnly().readRefusal(NOT_CALLED_REFUSAL).build();
        for (MediaTypeFormat format : List.of(MediaTypeFormat.STANDARD, callers)) {
            for (CharSequence text : List.<CharSequence>of("<application/json>", new StringBuilder("<application/json>"),
                    java.nio.CharBuffer.wrap("<application/json>"))) {
                CharSequence whole = text.subSequence(1, 17);
                List<Supplier<Object>> reads = List.of(() -> format.readValue(whole, none),
                        () -> format.readValue(text, 1, 17, none), () -> format.tryReadValue(whole, none),
                        () -> format.tryReadValue(text, 1, 17, none));
                for (Supplier<Object> read : reads) {
                    assertEquals("the value function answered null",
                            assertThrows(NullPointerException.class, read::get).getMessage());
                }
            }
        }
        assertEquals(Optional.empty(), callers.tryReadValue("text/json", none), "a refusal is still empty");
        assertEquals(Optional.empty(), callers.tryReadValue("text", none), "a refusal is still empty");
        assertEquals(Optional.empty(), callers.tryReadValue("<text/json>", 1, 10, none), "a refusal is still empty");
    }

    /** A format holds what its builder held when it was built: a builder changed later builds another. */
    @Test
    void aFormatKeepsTheOptionsItWasBuiltWith() {
        MediaTypeFormat.Builder options = MediaTypeFormat.builder().types("application").maxLength(20);
        MediaTypeFormat application = options.build();
        options.types("text").readRefusal(NOT_CALLED_REFUSAL);
        MediaTypeFormat text = options.build();
        assertEquals(Optional.of(List.of("application")), application.types());
        assertEquals(20, application.maxLength());
        assertThrows(MediaTypeConstraintException.class, () -> application.readMediaType("text/html"));
        assertEquals(MediaTypeFormat.STANDARD.readMediaType("text/html"), text.readMediaType("text/html"));
        assertThrows(AssertionError.class, () -> text.readMediaType("application/json"));
    }

    /** {@code MediaType.of} judges the components again, so a caller's arguments never make an invalid value. */
    @Test
    void ofRefusesWhatIsNotAMediaTypesComponents() {
        assertEquals(MediaTypeFormat.STANDARD.readMediaType("text/html;a=\"b\""), MediaType.of("<Text/HTML ; A=\"b\">", 1,
                18, 5, 10));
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
    void aFormatIsImmutableByConstruction() {
        assertTrue(Modifier.isFinal(MediaTypeFormat.class.getModifiers()));
        for (Field field : MediaTypeFormat.class.getDeclaredFields()) {
            assertTrue(Modifier.isFinal(field.getModifiers()) && Modifier.isPrivate(field.getModifiers())
                    || Modifier.isStatic(field.getModifiers()), field::toString);
        }
    }

    @Test
    void aNullTextIsRefusedWhateverTheFormat() {
        MediaTypeFormat refusing = jsonOnly().readRefusal(NOT_CALLED_REFUSAL).build();
        for (MediaTypeFormat format : List.of(MediaTypeFormat.STANDARD, JSON_ONLY, refusing)) {
            assertEquals("text", assertThrows(NullPointerException.class, () -> format.readMediaType(null))
                    .getMessage());
            assertEquals("text", assertThrows(NullPointerException.class, () -> format.readMediaType(null, 0, 0))
                    .getMessage());
            assertEquals("text", assertThrows(NullPointerException.class, () -> format.tryReadMediaType(null))
                    .getMessage());
            assertEquals("text", assertThrows(NullPointerException.class, () -> format.isValid(null)).getMessage());
            assertThrows(IndexOutOfBoundsException.class, () -> format.readMediaType("text/html", 3, 2));
            assertThrows(IndexOutOfBoundsException.class, () -> format.readMediaType("text/html", -1, 9));
        }
    }

    @Test
    void theThrowingRefusalIsOneInstance() {
        assertSame(MediaTypeFormat.ReadRefusal.throwing(), MediaTypeFormat.ReadRefusal.throwing());
        assertSame(MediaTypeFormat.WriteRefusal.throwing(), MediaTypeFormat.WriteRefusal.throwing());
        MediaTypeFormat format = MediaTypeFormat.builder().readRefusal(MediaTypeFormat.ReadRefusal.throwing()).build();
        MediaTypeSyntaxException e = assertThrows(MediaTypeSyntaxException.class,
                () -> format.readValue("<text/*>", 1, 7, (t, f, to, s, end) -> "a"));
        assertEquals(Reason.MEDIA_RANGE + " 6", e.reason() + " " + e.index());
    }

    private static Outcome outcome(Supplier<Object> read) {
        try {
            return new Outcome(read.get(), null, null, 0, null, null);
        } catch (MediaTypeSyntaxException e) {
            return new Outcome(null, e.getClass(), e.reason(), e.index(), e.detail(), e.getMessage());
        } catch (MediaTypeConstraintException e) {
            return new Outcome(null, e.getClass(), e.constraint(), 0, null, e.getMessage());
        }
    }

    private static String told(Runnable read) {
        return assertThrows(Told.class, read::run).getMessage();
    }

    /** What a test's refusal answers: its message is what the refusal was told. */
    private static final class Told extends RuntimeException {
        Told(String message) {
            super(message, null, false, false);
        }
    }

    /** What a {@link Recording} answers, a marker of which method was called. */
    private static final class Marker extends RuntimeException {
        Marker() {
            super(null, null, false, false);
        }
    }

    /**
     * Both functions, recording each call's arguments and answering with a marker of which was called. A syntax
     * refusal is recorded with the detail its arguments word, and a value and a constraint with the media type its
     * components make.
     */
    private static final class Recording implements MediaTypeValue<Object>, MediaTypeFormat.ReadRefusal {

        static final Object VALUE = new Object();
        static final Marker SYNTAX = new Marker();
        static final Marker CONSTRAINT = new Marker();

        final List<String> calls = new ArrayList<>();
        final List<CharSequence> texts = new ArrayList<>();

        @Override
        public Object of(CharSequence text, int from, int to, int slash, int subtypeEnd) {
            texts.add(text);
            calls.add("value " + MediaType.of(text, from, to, slash, subtypeEnd));
            return VALUE;
        }

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, MediaTypeFormat format, Reason reason,
                int index) {
            texts.add(text);
            calls.add("syntax " + reason + " " + index + " "
                    + MediaTypeSyntaxException.detail(text, from, to, reason, index));
            return SYNTAX;
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, MediaTypeFormat format,
                Constraint constraint, long count, long bound) {
            throw new AssertionError("no text of the tables is refused for its length");
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, MediaTypeFormat format,
                Constraint constraint, int slash, int subtypeEnd) {
            texts.add(text);
            calls.add("constraint " + constraint + " " + MediaType.of(text, from, to, slash, subtypeEnd));
            return CONSTRAINT;
        }
    }
}
