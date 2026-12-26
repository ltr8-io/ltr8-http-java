package io.ltr8.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.http.MediaTypeConstraintException.Constraint;
import io.ltr8.http.MediaTypeSyntaxException.Reason;
import java.nio.CharBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * The formats: a write appends the text the same format's read gives back as the same value, and refuses where that
 * read would refuse, through the write refusal, appending nothing; a read refuses through the read refusal, handed
 * the sequence, the range and why; the quiet reads call neither refusal; a value function is given at the read,
 * called once, after everything is judged, and never for a refused text.
 */
class FormatTest {

    private static final Random RANDOM = new Random(6838);
    private static final String NAME_FIRST = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
    private static final String NAME_REST = NAME_FIRST + "!#$&-^_.+";
    private static final String TOKEN = NAME_FIRST + "!#$%&'*+-.^_`|~";
    /** Every character a quoted value holds, a space, a tab, a quote and a backslash among them. */
    private static final String QUOTED;

    static {
        StringBuilder quoted = new StringBuilder("\t");
        for (char c = ' '; c < 0x7F; c++) {
            quoted.append(c);
        }
        QUOTED = quoted.toString();
    }

    private static final MediaTypeFormat WIDE = MediaTypeFormat.builder().maxLength(8_192).build();

    private static String run(String first, String rest, int least, int most) {
        int length = least + RANDOM.nextInt(most - least + 1);
        StringBuilder run = new StringBuilder();
        for (int i = 0; i < length; i++) {
            String from = i == 0 ? first : rest;
            run.append(from.charAt(RANDOM.nextInt(from.length())));
        }
        return run.toString();
    }

    /** A media type in a spelling of its own: names in any case, whitespace about each {@code ;}, values quoted. */
    private static String spelled() {
        StringBuilder text = new StringBuilder(run(NAME_FIRST, NAME_REST, 1, 12)).append('/')
                .append(run(NAME_FIRST, NAME_REST, 1, 12));
        int parameters = RANDOM.nextInt(4);
        List<String> names = new ArrayList<>();
        for (int i = 0; i < parameters; i++) {
            String name = RANDOM.nextInt(5) == 0 ? "Charset" : run(TOKEN, TOKEN, 1, 6);
            if (names.contains(name.toLowerCase(java.util.Locale.ROOT))) {
                continue;
            }
            names.add(name.toLowerCase(java.util.Locale.ROOT));
            text.append(RANDOM.nextBoolean() ? " ; " : ";").append(name).append('=');
            if (RANDOM.nextBoolean()) {
                text.append(run(TOKEN, TOKEN, 1, 8));
            } else {
                text.append('"');
                for (char c : run(QUOTED, QUOTED, 0, 8).toCharArray()) {
                    text.append(c == '"' || c == '\\' ? "\\" + c : String.valueOf(c));
                }
                text.append('"');
            }
        }
        return text.toString();
    }

    /** Formats of several options, each of which admits {@code mediaType}. */
    private static List<MediaTypeFormat> admitting(MediaType mediaType) {
        List<MediaTypeFormat> formats = new ArrayList<>(List.of(MediaTypeFormat.STANDARD, WIDE,
                MediaTypeFormat.builder().types(mediaType.type().toUpperCase(java.util.Locale.ROOT), "zz").build(),
                MediaTypeFormat.builder().maxLength(mediaType.toString().length()).build(),
                MediaTypeFormat.builder().minLength(mediaType.toString().length()).build()));
        if (mediaType.parameters().isEmpty()) {
            formats.add(MediaTypeFormat.builder().allowParameters(false).build());
        }
        String suffix = mediaType.suffix().filter(MediaType::isRestrictedName).orElse(mediaType.subtype());
        if (suffix.indexOf('+') < 0) {
            formats.add(MediaTypeFormat.builder().suffixes(suffix).build());
        }
        return formats;
    }

    @Test
    void aMediaTypeWrittenReadsBackAnEqualMediaTypeUnderEveryFormatThatAdmitsIt() {
        for (int i = 0; i < 2_000; i++) {
            String text = spelled();
            MediaType mediaType = WIDE.readMediaType(text);
            for (MediaTypeFormat format : admitting(mediaType)) {
                assertEquals(Optional.empty(), format.violation(mediaType), text);
                StringBuilder sink = new StringBuilder("x");
                format.write(sink, mediaType);
                assertEquals("x" + mediaType, sink.toString(), text);
                assertEquals(mediaType, format.readMediaType(sink, 1, sink.length()), text);
                assertTrue(format.isValid(sink, 1, sink.length()), text);
            }
        }
    }

    @Test
    void aWriteRefusesWhereItsReadWouldAndAppendsNothing() {
        MediaType json = MediaTypeFormat.STANDARD.readMediaType("application/json;charset=utf-8");
        Object[][] refusals = {
            {MediaTypeFormat.builder().types("text").build(), Constraint.TYPES},
            {MediaTypeFormat.builder().suffixes("xml").build(), Constraint.SUFFIXES},
            {MediaTypeFormat.builder().allowParameters(false).build(), Constraint.ALLOW_PARAMETERS},
            {MediaTypeFormat.builder().maxLength(29).build(), Constraint.MAX_LENGTH},
            {MediaTypeFormat.builder().minLength(31).build(), Constraint.MIN_LENGTH},
            {MediaTypeFormat.builder().allowParameters(false).types("text").maxLength(10).build(),
                Constraint.MAX_LENGTH},
            {MediaTypeFormat.builder().allowParameters(false).types("text").build(), Constraint.ALLOW_PARAMETERS},
        };
        for (Object[] refusal : refusals) {
            MediaTypeFormat format = (MediaTypeFormat) refusal[0];
            StringBuilder sink = new StringBuilder("x");
            MediaTypeConstraintException written = assertThrows(MediaTypeConstraintException.class,
                    () -> format.write(sink, json));
            assertEquals(refusal[1], written.constraint());
            assertEquals("x", sink.toString(), "a refused write appends nothing");
            assertEquals(Optional.of(refusal[1]), format.violation(json));
            MediaTypeConstraintException read = assertThrows(MediaTypeConstraintException.class,
                    () -> format.readMediaType(json.toString()));
            assertEquals(written.constraint(), read.constraint(), "the write refuses as the read of its text");
            assertEquals(read.bound(), written.bound());
            assertEquals(read.getMessage(), written.getMessage());
        }
        assertEquals(30, json.toString().length());
        StringBuilder sink = new StringBuilder();
        MediaTypeFormat.builder().maxLength(30).minLength(30).build().write(sink, json);
        assertEquals("application/json;charset=utf-8", sink.toString());
    }

    /** A value's text is counted, not made, and is counted as the canonical text is written: quotes and escapes. */
    @Test
    void theLengthAWriteJudgesIsThatOfTheTextItWrites() {
        for (String text : List.of("a/b;x=\"\"", "a/b;x=\"a b\"", "a/b;x=\"\\\"\\\\\"", "a/b;x=y;z=\"\\a\"",
                "A/B ; X = y", "a/b;;;c=d")) {
            MediaType mediaType = WIDE.readMediaType(text.replace(" = ", "="));
            int length = mediaType.toString().length();
            MediaTypeFormat exact = MediaTypeFormat.builder().minLength(length).maxLength(length).build();
            assertEquals(Optional.empty(), exact.violation(mediaType), text);
            assertEquals(Optional.of(Constraint.MAX_LENGTH),
                    MediaTypeFormat.builder().maxLength(length - 1).build().violation(mediaType), text);
            assertEquals(Optional.of(Constraint.MIN_LENGTH),
                    MediaTypeFormat.builder().minLength(length + 1).build().violation(mediaType), text);
        }
    }

    @Test
    void aStringIsReadAndWrittenAsGivenAndJudgedAsAMediaTypeIs() {
        String spelled = "Text/HTML ; Charset=\"UTF-8\"";
        assertEquals(spelled, MediaTypeFormat.STANDARD.readString(spelled));
        assertEquals("ld+json", MediaTypeFormat.STANDARD.readString("x application/ld+json;", 2, 21)
                .substring(12));
        StringBuilder sink = new StringBuilder();
        MediaTypeFormat.STANDARD.write(sink, spelled);
        assertEquals(spelled, sink.toString());
        for (String refused : List.of("text/*", "text/html ", "text/html;charset", "a/b;x=1;X=2", "nothing")) {
            MediaTypeSyntaxException read = assertThrows(MediaTypeSyntaxException.class,
                    () -> MediaTypeFormat.STANDARD.readString(refused));
            StringBuilder untouched = new StringBuilder("x");
            MediaTypeSyntaxException written = assertThrows(MediaTypeSyntaxException.class,
                    () -> MediaTypeFormat.STANDARD.write(untouched, refused));
            assertEquals(read.reason(), written.reason(), refused);
            assertEquals(read.index(), written.index(), refused);
            assertEquals(read.getMessage(), written.getMessage(), refused);
            assertEquals("x", untouched.toString());
        }
        MediaTypeFormat noParameters = MediaTypeFormat.builder().allowParameters(false).build();
        assertEquals(Constraint.ALLOW_PARAMETERS, assertThrows(MediaTypeConstraintException.class,
                () -> noParameters.write(new StringBuilder(), spelled)).constraint());
    }

    /** What a read's refusal is handed: the sequence and range read, and what the library's exception holds. */
    @Test
    void aReadRefusalIsHandedWhatTheParsersIs() {
        List<String> handed = new ArrayList<>();
        MediaTypeFormat format = MediaTypeFormat.builder().types("application").maxLength(40)
                .readRefusal(new MediaTypeFormat.ReadRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, int from, int to, Reason reason, int index) {
                        handed.add("syntax " + text + " " + from + " " + to + " " + reason + " " + index);
                        return new IllegalStateException("syntax");
                    }

                    @Override
                    public RuntimeException length(CharSequence text, int from, int to, Constraint constraint,
                            int bound) {
                        handed.add("length " + from + " " + to + " " + constraint + " " + bound);
                        return new IllegalStateException("length");
                    }

                    @Override
                    public RuntimeException constraint(CharSequence text, int from, int to, Constraint constraint,
                            int slash, int subtypeEnd) {
                        handed.add("constraint " + text + " " + from + " " + to + " " + constraint + " " + slash + " "
                                + subtypeEnd);
                        return new IllegalStateException("constraint");
                    }
                }).build();
        assertEquals("syntax", assertThrows(IllegalStateException.class,
                () -> format.readMediaType("[a/*]", 1, 4)).getMessage());
        assertEquals("constraint", assertThrows(IllegalStateException.class,
                () -> format.readValue(new StringBuilder("text/html;q=1"), MediaType::of)).getMessage());
        assertEquals("length", assertThrows(IllegalStateException.class,
                () -> format.readString(CharBuffer.wrap("a/" + "b".repeat(39)))).getMessage());
        assertEquals("syntax", assertThrows(IllegalStateException.class, () -> format.readString("ab")).getMessage());
        assertEquals(List.of("syntax [a/*] 1 4 MEDIA_RANGE 3", "constraint text/html;q=1 0 13 TYPES 4 9",
                "length 0 41 MAX_LENGTH 40", "syntax ab 0 2 NO_SLASH -1"), handed);
    }

    @Test
    void aWriteRefusalIsHandedWhatTheWriteWasAskedToWriteAndItsAnswerIsThrown() {
        List<String> handed = new ArrayList<>();
        MediaTypeFormat format = MediaTypeFormat.builder().suffixes("json").maxLength(20)
                .writeRefusal(new MediaTypeFormat.WriteRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, int from, int to, Reason reason, int index) {
                        handed.add("syntax " + text + " " + from + " " + to + " " + reason + " " + index);
                        return new IllegalStateException();
                    }

                    @Override
                    public RuntimeException length(CharSequence text, int from, int to, Constraint constraint,
                            int bound) {
                        handed.add("text length " + text + " " + from + " " + to + " " + constraint + " " + bound);
                        return new IllegalStateException();
                    }

                    @Override
                    public RuntimeException constraint(CharSequence text, int from, int to, Constraint constraint,
                            int slash, int subtypeEnd) {
                        handed.add("text constraint " + text + " " + from + " " + to + " " + constraint + " " + slash
                                + " " + subtypeEnd);
                        return new IllegalStateException();
                    }

                    @Override
                    public RuntimeException length(MediaType mediaType, Constraint constraint, int bound) {
                        handed.add("value length " + mediaType + " " + constraint + " " + bound);
                        return new IllegalStateException();
                    }

                    @Override
                    public RuntimeException constraint(MediaType mediaType, Constraint constraint) {
                        handed.add("value constraint " + mediaType + " " + constraint);
                        return new IllegalStateException();
                    }
                }).build();
        StringBuilder sink = new StringBuilder();
        assertThrows(IllegalStateException.class, () -> format.write(sink, "a/b c"));
        assertThrows(IllegalStateException.class, () -> format.write(sink, MediaTypeFormat.STANDARD.readMediaType(
                "text/html")));
        assertThrows(IllegalStateException.class, () -> format.write(sink, MediaTypeFormat.STANDARD.readMediaType(
                "application/ld+json;charset=utf-8")));
        assertThrows(IllegalStateException.class, () -> format.write(sink, "[a/b c]", 1, 6, 2, 4));
        assertThrows(IllegalStateException.class, () -> format.write(sink, "Text/HTML"));
        assertThrows(IllegalStateException.class, () -> format.write(sink, "<Text/HTML>", 1, 10, 5, 10));
        assertThrows(IllegalStateException.class, () -> format.write(sink, "application/" + "x".repeat(9) + "+json"));
        assertEquals(List.of("syntax a/b c 0 5 SEPARATOR 4", "value constraint text/html SUFFIXES",
                "value length application/ld+json;charset=utf-8 MAX_LENGTH 20", "syntax [a/b c] 1 6 SEPARATOR 5",
                "text constraint Text/HTML 0 9 SUFFIXES 4 9", "text constraint <Text/HTML> 1 10 SUFFIXES 5 10",
                "text length application/xxxxxxxxx+json 0 26 MAX_LENGTH 20"), handed);
        assertEquals("", sink.toString());
    }

    /** The quiet reads and the check call neither refusal, make no exception, and call no value function refused. */
    @Test
    void isValidAndATryReadCallNeitherRefusal() {
        MediaTypeFormat format = MediaTypeFormat.builder().types("text").maxLength(30).readRefusal(NOT_READ)
                .writeRefusal(NOT_WRITTEN).build();
        for (String refused : List.of("text/*", "image/png", "text/" + "h".repeat(30), "text/html;a", "")) {
            assertFalse(format.isValid(refused), refused);
            assertFalse(format.isValid("[" + refused + "]", 1, refused.length() + 1), refused);
            assertEquals(Optional.empty(), format.tryReadMediaType(refused), refused);
            assertEquals(Optional.empty(), format.tryReadString(refused), refused);
            assertEquals(Optional.empty(), format.tryReadValue(refused, NOT_MADE), refused);
            assertEquals(Optional.empty(), format.tryReadValue(refused, 0, refused.length(), NOT_MADE), refused);
        }
        assertEquals(Optional.of("text/html"), format.tryReadString("text/html"));
        assertEquals(Optional.empty(), format.tryReadValue("text/html", (text, from, to, slash, end) -> null),
                "a value function's null is empty");
    }

    @Test
    void aValueFunctionIsGivenAtTheReadCalledOnceAndItsAnswerIsTheReads() {
        AtomicInteger calls = new AtomicInteger();
        MediaTypeValue<String> subtype = (text, from, to, slash, subtypeEnd) -> {
            calls.incrementAndGet();
            return text.subSequence(slash + 1, subtypeEnd).toString();
        };
        MediaTypeFormat format = MediaTypeFormat.builder().suffixes("json").build();
        assertEquals("LD+JSON", format.readValue("x;Application/LD+JSON ; a=b", 2, 27, subtype));
        assertEquals(1, calls.get());
        assertThrows(MediaTypeConstraintException.class, () -> format.readValue("text/html", subtype));
        assertThrows(MediaTypeSyntaxException.class, () -> format.readValue("text/json;x", subtype));
        assertEquals(1, calls.get(), "no value function is called for a refused text");
        assertNull(format.readValue("a/json", (text, from, to, slash, end) -> null), "a value's null is the read's");
        MediaType held = HeldMediaTypes.COMMON.mediaTypes().iterator().next();
        assertSame(held, MediaTypeFormat.STANDARD.readValue(held.toString().toUpperCase(java.util.Locale.ROOT),
                HeldMediaTypes.COMMON));
        assertThrows(NullPointerException.class, () -> format.readValue("a/json", null));
    }

    /** The parts a value function is handed are written as the text they lie in, and parts no read hands refused. */
    @Test
    void aWriteByPartsAppendsTheTextAndRefusesPartsNoReadHands() {
        String buffer = "Content-Type: Text/HTML ; charset=utf-8\r\n";
        int from = 14;
        int to = buffer.length() - 2;
        int[] parts = MediaTypeFormat.STANDARD.readValue(buffer, from, to, (text, f, t, slash, end) -> new int[] {
            slash, end});
        StringBuilder sink = new StringBuilder();
        MediaTypeFormat.STANDARD.write(sink, buffer, from, to, parts[0], parts[1]);
        assertEquals("Text/HTML ; charset=utf-8", sink.toString());
        assertEquals(MediaTypeFormat.STANDARD.readMediaType(buffer, from, to), MediaTypeFormat.STANDARD.readMediaType(
                sink));
        for (int[] wrong : new int[][] {{parts[0] + 1, parts[1]}, {parts[0], parts[1] - 1}, {-1, parts[1]}}) {
            assertThrows(IllegalArgumentException.class, () -> MediaTypeFormat.STANDARD.write(sink, buffer, from, to,
                    wrong[0], wrong[1]));
        }
        assertThrows(IndexOutOfBoundsException.class, () -> MediaTypeFormat.STANDARD.write(sink, buffer, from,
                buffer.length() + 1, parts[0], parts[1]));
        assertThrows(MediaTypeConstraintException.class, () -> MediaTypeFormat.builder().types("image").build()
                .write(sink, buffer, from, to, parts[0], parts[1]));
        assertEquals("Text/HTML ; charset=utf-8", sink.toString());
    }

    @Test
    void theOptionsAreReadableAndTheBuilderRefusesWhatAdmitsNothing() {
        MediaTypeFormat format = MediaTypeFormat.builder().minLength(3).maxLength(8_192).allowParameters(false)
                .types("Text", "image").suffixes("json").build();
        assertEquals(3, format.minLength());
        assertEquals(8_192, format.maxLength());
        assertFalse(format.allowParameters());
        assertEquals(List.of("Text", "image"), format.types());
        assertEquals(List.of("json"), format.suffixes());
        assertEquals(List.of(), MediaTypeFormat.STANDARD.types());
        assertTrue(MediaTypeFormat.STANDARD.allowParameters());
        assertEquals(1_024, MediaTypeFormat.STANDARD.maxLength());
        for (MediaTypeFormat.Builder refused : List.of(MediaTypeFormat.builder().types(List.of()),
                MediaTypeFormat.builder().suffixes("a+json"), MediaTypeFormat.builder().types("*"),
                MediaTypeFormat.builder().maxLength(8_193), MediaTypeFormat.builder().maxLength(0),
                MediaTypeFormat.builder().minLength(-1), MediaTypeFormat.builder().minLength(5).maxLength(4))) {
            assertThrows(IllegalArgumentException.class, refused::build);
        }
        assertThrows(NullPointerException.class, () -> MediaTypeFormat.builder().readRefusal(null));
        assertThrows(NullPointerException.class, () -> MediaTypeFormat.builder().writeRefusal(null));
    }

    // Accept

    private static final AcceptFormat WIDE_ACCEPT = AcceptFormat.builder().maxLength(8_192).build();

    private static String rangeSpelled() {
        String type = RANDOM.nextInt(4) == 0 ? "*" : run(NAME_FIRST, NAME_REST, 1, 8);
        String subtype = type.equals("*") || RANDOM.nextInt(3) == 0 ? "*" : run(NAME_FIRST, NAME_REST, 1, 8);
        String text;
        do {
            // A parameter named q is a range's weight, which is written last or not at all.
            text = spelled().replaceFirst("^[^;]*", java.util.regex.Matcher.quoteReplacement(type + "/" + subtype));
        } while (text.matches("(?i).*;\\s*q=.*"));
        if (RANDOM.nextBoolean()) {
            text += ";Q=" + (RANDOM.nextInt(5) == 0 ? "1.000" : "0." + run("0123456789", "0123456789", 0, 3));
        }
        return text;
    }

    @Test
    void anAcceptWrittenReadsBackAnEqualValueAndARangeAnEqualRange() {
        for (int i = 0; i < 1_000; i++) {
            StringBuilder field = new StringBuilder();
            int ranges = RANDOM.nextInt(5);
            for (int r = 0; r < ranges; r++) {
                String range = rangeSpelled();
                MediaRange read = WIDE_ACCEPT.readMediaRange(range);
                StringBuilder sink = new StringBuilder("x");
                WIDE_ACCEPT.write(sink, read);
                assertEquals("x" + read, sink.toString(), range);
                assertEquals(read, WIDE_ACCEPT.readMediaRange(sink, 1, sink.length()), range);
                field.append(r == 0 ? "" : RANDOM.nextBoolean() ? " , ," : ",").append(range);
            }
            Accept accept = WIDE_ACCEPT.readAccept(field);
            for (AcceptFormat format : List.of(WIDE_ACCEPT, AcceptFormat.builder().maxLength(Math.max(1,
                    accept.toString().length())).build(), AcceptFormat.builder().minLength(accept.toString().length())
                    .maxLength(8_192).build())) {
                assertEquals(Optional.empty(), format.violation(accept), field.toString());
                StringBuilder sink = new StringBuilder("x");
                format.write(sink, accept);
                assertEquals("x" + accept, sink.toString());
                assertEquals(accept, format.readAccept(sink, 1, sink.length()));
                assertTrue(format.isValid(sink, 1, sink.length()));
            }
        }
    }

    @Test
    void anAcceptWriteRefusesForTheLengthItsReadWouldRefuse() {
        Accept accept = AcceptFormat.STANDARD.readAccept("text/html,application/xml;q=0.9,*/*;q=0.8");
        assertEquals("text/html, application/xml;q=0.9, */*;q=0.8", accept.toString());
        for (int bound = 1; bound < 50; bound++) {
            AcceptFormat most = AcceptFormat.builder().maxLength(bound).build();
            StringBuilder sink = new StringBuilder();
            if (bound < accept.toString().length()) {
                AcceptConstraintException written = assertThrows(AcceptConstraintException.class,
                        () -> most.write(sink, accept));
                AcceptConstraintException read = assertThrows(AcceptConstraintException.class,
                        () -> most.readAccept(accept.toString()));
                assertEquals(read.constraint(), written.constraint());
                assertEquals(read.bound(), written.bound());
                assertEquals("", sink.toString());
                assertEquals(Optional.of(AcceptConstraintException.Constraint.MAX_LENGTH), most.violation(accept));
            } else {
                most.write(sink, accept);
                assertEquals(accept.toString(), sink.toString());
            }
        }
        MediaRange range = accept.ranges().get(1);
        assertEquals(Optional.of(AcceptConstraintException.Constraint.MIN_LENGTH),
                AcceptFormat.builder().minLength(22).build().violation(range));
        assertEquals(Optional.empty(), AcceptFormat.builder().minLength(21).build().violation(range));
        assertEquals(Optional.of(AcceptConstraintException.Constraint.MIN_LENGTH),
                AcceptFormat.builder().minLength(1).build().violation(AcceptFormat.STANDARD.readAccept("")));
        StringBuilder sink = new StringBuilder();
        AcceptFormat.STANDARD.write(sink, AcceptFormat.STANDARD.readAccept(" , "));
        assertEquals("", sink.toString(), "an Accept of no range writes nothing");
    }

    @Test
    void anAcceptStringIsReadAndWrittenAsGivenAndARefusalIsHandedWhatTheReadIs() {
        String field = "text/html , ,*/*;Q=0.5";
        assertEquals(field, AcceptFormat.STANDARD.readString(field));
        StringBuilder sink = new StringBuilder();
        AcceptFormat.STANDARD.write(sink, field);
        assertEquals(field, sink.toString());
        List<String> handed = new ArrayList<>();
        AcceptFormat format = AcceptFormat.builder().maxLength(19).readRefusal(new AcceptFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, AcceptSyntaxException.Reason reason,
                    int index) {
                handed.add("read syntax " + from + " " + to + " " + reason + " " + index);
                return new IllegalStateException();
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to,
                    AcceptConstraintException.Constraint constraint, int bound) {
                handed.add("read length " + from + " " + to + " " + constraint + " " + bound);
                return new IllegalStateException();
            }
        }).writeRefusal(new AcceptFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, AcceptSyntaxException.Reason reason,
                    int index) {
                handed.add("write syntax " + text + " " + from + " " + to + " " + reason + " " + index);
                return new IllegalStateException();
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to,
                    AcceptConstraintException.Constraint constraint, int bound) {
                handed.add("write text length " + text + " " + from + " " + to + " " + constraint + " " + bound);
                return new IllegalStateException();
            }

            @Override
            public RuntimeException length(Accept accept, AcceptConstraintException.Constraint constraint,
                    int bound) {
                handed.add("write accept length " + accept + " " + constraint + " " + bound);
                return new IllegalStateException();
            }

            @Override
            public RuntimeException length(MediaRange range, AcceptConstraintException.Constraint constraint,
                    int bound) {
                handed.add("write range length " + range + " " + constraint + " " + bound);
                return new IllegalStateException();
            }
        }).build();
        assertThrows(IllegalStateException.class, () -> format.readAccept("[a/b;q=2]", 1, 8));
        assertThrows(IllegalStateException.class, () -> format.readMediaRange("a/b, c/d"));
        assertThrows(IllegalStateException.class, () -> format.readString(field));
        assertThrows(IllegalStateException.class, () -> format.write(sink, "a/b;q=2"));
        assertThrows(IllegalStateException.class, () -> format.write(sink, AcceptFormat.STANDARD.readAccept(field)));
        assertThrows(IllegalStateException.class, () -> format.write(sink, field));
        MediaRange range = AcceptFormat.STANDARD.readMediaRange("text/html;level=12;q=0.5");
        assertThrows(IllegalStateException.class, () -> format.write(sink, range));
        assertEquals(List.of("read syntax 1 8 WEIGHT 7", "read syntax 0 8 SUBTYPE_CHARACTER 3",
                "read length 0 22 MAX_LENGTH 19", "write syntax a/b;q=2 0 7 WEIGHT 6",
                "write accept length " + AcceptFormat.STANDARD.readAccept(field) + " MAX_LENGTH 19",
                "write text length " + field + " 0 22 MAX_LENGTH 19",
                "write range length text/html;level=12;q=0.5 MAX_LENGTH 19"), handed);
        assertEquals(field, sink.toString());
    }

    @Test
    void theAcceptChecksAndTryReadsCallNeitherRefusalAndAgreeWithTheReads() {
        AcceptFormat format = AcceptFormat.builder().maxLength(30).readRefusal(NOT_READ_ACCEPT)
                .writeRefusal(NOT_WRITTEN_ACCEPT).build();
        for (String text : List.of("", ",", "text/html", "text/html, a/b", "a/b;q=2", "a/b ", "*/html",
                "a/" + "b".repeat(29), "a/b;x=\"a,b\"")) {
            boolean field = text.length() <= 30 && AcceptFormat.STANDARD.tryReadAccept(text).isPresent();
            boolean range = text.length() <= 30 && AcceptFormat.STANDARD.tryReadMediaRange(text).isPresent();
            assertEquals(field, format.isValid(text), text);
            assertEquals(field, format.tryReadAccept(text).isPresent(), text);
            assertEquals(field, format.tryReadString(text).isPresent(), text);
            assertEquals(range, format.isValidMediaRange(text), text);
            assertEquals(range, format.isValidMediaRange("[" + text + "]", 1, text.length() + 1), text);
            assertEquals(range, format.tryReadMediaRange(text).isPresent(), text);
        }
    }

    private static final MediaTypeValue<Object> NOT_MADE = (text, from, to, slash, subtypeEnd) -> {
        throw new AssertionError("value function called");
    };

    private static final MediaTypeFormat.ReadRefusal NOT_READ = new MediaTypeFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, Reason reason, int index) {
            throw new AssertionError("read refusal called");
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, Constraint constraint, int bound) {
            throw new AssertionError("read refusal called");
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, Constraint constraint, int slash,
                int subtypeEnd) {
            throw new AssertionError("read refusal called");
        }
    };

    private static final MediaTypeFormat.WriteRefusal NOT_WRITTEN = new MediaTypeFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, Reason reason, int index) {
            throw new AssertionError("write refusal called");
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, Constraint constraint, int bound) {
            throw new AssertionError("write refusal called");
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, Constraint constraint, int slash,
                int subtypeEnd) {
            throw new AssertionError("write refusal called");
        }

        @Override
        public RuntimeException length(MediaType mediaType, Constraint constraint, int bound) {
            throw new AssertionError("write refusal called");
        }

        @Override
        public RuntimeException constraint(MediaType mediaType, Constraint constraint) {
            throw new AssertionError("write refusal called");
        }
    };

    private static final AcceptFormat.ReadRefusal NOT_READ_ACCEPT = new AcceptFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, AcceptSyntaxException.Reason reason,
                int index) {
            throw new AssertionError("read refusal called");
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to,
                AcceptConstraintException.Constraint constraint, int bound) {
            throw new AssertionError("read refusal called");
        }
    };

    private static final AcceptFormat.WriteRefusal NOT_WRITTEN_ACCEPT = new AcceptFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, AcceptSyntaxException.Reason reason,
                int index) {
            throw new AssertionError("write refusal called");
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to,
                AcceptConstraintException.Constraint constraint, int bound) {
            throw new AssertionError("write refusal called");
        }

        @Override
        public RuntimeException length(Accept accept, AcceptConstraintException.Constraint constraint, int bound) {
            throw new AssertionError("write refusal called");
        }

        @Override
        public RuntimeException length(MediaRange range, AcceptConstraintException.Constraint constraint,
                int bound) {
            throw new AssertionError("write refusal called");
        }
    };
}
