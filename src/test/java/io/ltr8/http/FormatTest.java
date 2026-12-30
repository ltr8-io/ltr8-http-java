package io.ltr8.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
            formats.add(MediaTypeFormat.builder().refuseParameters(true).build());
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
                assertTrue(format.isWritable(mediaType), text);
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
            {MediaTypeFormat.builder().refuseParameters(true).build(), Reason.PARAMETER},
            {MediaTypeFormat.builder().maxLength(29).build(), Constraint.MAX_LENGTH},
            {MediaTypeFormat.builder().minLength(31).build(), Constraint.MIN_LENGTH},
            {MediaTypeFormat.builder().refuseParameters(true).types("text").maxLength(10).build(),
                Constraint.MAX_LENGTH},
            {MediaTypeFormat.builder().refuseParameters(true).types("text").build(), Reason.PARAMETER},
        };
        for (Object[] refusal : refusals) {
            MediaTypeFormat format = (MediaTypeFormat) refusal[0];
            StringBuilder sink = new StringBuilder("x");
            MediaTypeParserException written = assertThrows(MediaTypeParserException.class,
                    () -> format.write(sink, json));
            assertEquals(refusal[1], what(written));
            assertEquals("x", sink.toString(), "a refused write appends nothing");
            assertFalse(format.isWritable(json));
            MediaTypeParserException read = assertThrows(MediaTypeParserException.class,
                    () -> format.readMediaType(json.toString()));
            assertEquals(what(written), what(read), "the write refuses as the read of its text");
            assertEquals(read.getMessage(), written.getMessage());
            if (read instanceof MediaTypeConstraintException constraint) {
                assertEquals(constraint.bound(), ((MediaTypeConstraintException) written).bound());
            } else {
                assertEquals(17, ((MediaTypeSyntaxException) read).index());
                assertEquals(17, ((MediaTypeSyntaxException) written).index(), "the read's index into the text");
            }
        }
        assertEquals(30, json.toString().length());
        StringBuilder sink = new StringBuilder();
        MediaTypeFormat.builder().maxLength(30).minLength(30).build().write(sink, json);
        assertEquals("application/json;charset=utf-8", sink.toString());
    }

    /** The reason or the constraint of a refusal. */
    private static Enum<?> what(MediaTypeParserException e) {
        return switch (e) {
            case MediaTypeSyntaxException syntax -> syntax.reason();
            case MediaTypeConstraintException constraint -> constraint.constraint();
        };
    }

    /** A value's text is counted, not made, and is counted as the canonical text is written: quotes and escapes. */
    @Test
    void theLengthAWriteJudgesIsThatOfTheTextItWrites() {
        for (String text : List.of("a/b;x=\"\"", "a/b;x=\"a b\"", "a/b;x=\"\\\"\\\\\"", "a/b;x=y;z=\"\\a\"",
                "A/B ; X = y", "a/b;;;c=d")) {
            MediaType mediaType = WIDE.readMediaType(text.replace(" = ", "="));
            int length = mediaType.toString().length();
            MediaTypeFormat exact = MediaTypeFormat.builder().minLength(length).maxLength(length).build();
            assertTrue(exact.isWritable(mediaType), text);
            assertFalse(MediaTypeFormat.builder().maxLength(length - 1).build().isWritable(mediaType), text);
            assertFalse(MediaTypeFormat.builder().minLength(length + 1).build().isWritable(mediaType), text);
        }
    }

    /**
     * The write rule, by generated texts read under a format whose bounds are the text's own length: the format writes
     * the value it read, but where the canonical text is outside its bounds. A media type's canonical text is never
     * longer than the text read, so only a {@code minLength} can break the rule for it.
     */
    @Test
    void aMediaTypeReadIsWrittenByTheSameFormatButWhereItsCanonicalTextIsShorterThanMinLength() {
        int shorter = 0;
        for (int i = 0; i < 2_000; i++) {
            String text = spelled();
            MediaTypeFormat exact = MediaTypeFormat.builder().minLength(text.length()).maxLength(text.length()).build();
            MediaType read = exact.readMediaType(text);
            int length = read.toString().length();
            assertTrue(length <= text.length(), text);
            assertEquals(length == text.length(), exact.isWritable(read), text);
            assertTrue(MediaTypeFormat.builder().maxLength(text.length()).build().isWritable(read), text);
            if (length < text.length()) {
                shorter++;
                assertEquals(Constraint.MIN_LENGTH, assertThrows(MediaTypeConstraintException.class,
                        () -> exact.write(new StringBuilder(), read)).constraint(), text);
            }
        }
        assertTrue(shorter > 0, "some texts read are longer than their canonical text");
    }

    /** The counter-examples to the write rule, each a value a format reads and its own write refuses. */
    @Test
    void aValueReadIsRefusedByItsOwnFormatWhereItsCanonicalTextIsOutsideTheBounds() {
        MediaTypeFormat nine = MediaTypeFormat.builder().minLength(9).build();
        MediaType spaced = nine.readMediaType("a/b ; c=d");
        assertEquals("a/b;c=d", spaced.toString());
        assertFalse(nine.isWritable(spaced));
        AcceptFormat seven = AcceptFormat.builder().maxLength(7).build();
        Accept joined = seven.readAccept("a/b,c/d");
        assertEquals("a/b, c/d", joined.toString());
        assertFalse(seven.isWritable(joined));
        assertEquals(AcceptConstraintException.Constraint.MAX_LENGTH, assertThrows(AcceptConstraintException.class,
                () -> seven.write(new StringBuilder(), joined)).constraint());
        Accept standard = AcceptFormat.STANDARD.readAccept("a/b,".repeat(255) + "a/b");
        assertEquals(1_278, standard.toString().length());
        assertFalse(AcceptFormat.STANDARD.isWritable(standard), "the standard format's own read, past its own write");
        AcceptFormat ten = AcceptFormat.builder().minLength(10).build();
        MediaRange weighed = ten.readMediaRange("a/b;q=0.50");
        assertEquals("a/b;q=0.5", weighed.toString());
        assertFalse(ten.isWritable(weighed));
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
        MediaTypeFormat noParameters = MediaTypeFormat.builder().refuseParameters(true).build();
        MediaTypeSyntaxException parameter = assertThrows(MediaTypeSyntaxException.class,
                () -> noParameters.write(new StringBuilder(), spelled));
        assertEquals(Reason.PARAMETER + " 12", parameter.reason() + " " + parameter.index());
    }

    /** What a read's refusal is handed: the sequence and range read, and what the library's exception holds. */
    @Test
    void aReadRefusalIsHandedWhatTheParsersIs() {
        List<CharSequence> seen = new ArrayList<>();
        List<String> handed = new ArrayList<>();
        List<Object> formats = new ArrayList<>();
        MediaTypeFormat format = MediaTypeFormat.builder().types("application").maxLength(40)
                .readRefusal(new MediaTypeFormat.ReadRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, int from, int to, MediaTypeFormat format,
                            Reason reason, int index) {
                        formats.add(format);
                        handed.add("syntax " + text + " " + from + " " + to + " " + reason + " " + index);
                        seen.add(text);
                        return new IllegalStateException("syntax");
                    }

                    @Override
                    public RuntimeException length(CharSequence text, int from, int to, MediaTypeFormat format,
                            Constraint constraint, long count, long bound) {
                        formats.add(format);
                        handed.add("length " + from + " " + to + " " + constraint + " " + count + " " + bound);
                        seen.add(text);
                        return new IllegalStateException("length");
                    }

                    @Override
                    public RuntimeException constraint(CharSequence text, int from, int to, MediaTypeFormat format,
                            Constraint constraint, int slash, int subtypeEnd) {
                        formats.add(format);
                        handed.add("constraint " + text + " " + from + " " + to + " " + constraint + " " + slash + " "
                                + subtypeEnd);
                        seen.add(text);
                        return new IllegalStateException("constraint");
                    }
                }).build();
        List<CharSequence> given = List.of("[a/*]", new StringBuilder("text/html;q=1"),
                CharBuffer.wrap("a/" + "b".repeat(39)), "ab");
        assertEquals("syntax", assertThrows(IllegalStateException.class,
                () -> format.readMediaType(given.get(0), 1, 4)).getMessage());
        assertEquals("constraint", assertThrows(IllegalStateException.class,
                () -> format.readValue(given.get(1), MediaType::of)).getMessage());
        assertEquals("length", assertThrows(IllegalStateException.class,
                () -> format.readString(given.get(2))).getMessage());
        assertEquals("syntax", assertThrows(IllegalStateException.class, () -> format.readString(given.get(3)))
                .getMessage());
        assertEquals(List.of("syntax [a/*] 1 4 MEDIA_RANGE 3", "constraint text/html;q=1 0 13 TYPES 4 9",
                "length 0 41 MAX_LENGTH 41 40", "syntax ab 0 2 NO_SLASH -1"), handed);
        for (int i = 0; i < given.size(); i++) {
            assertSame(given.get(i), seen.get(i), "a read's refusal is handed the very sequence the read was given");
        }
        assertEquals(handed.size(), formats.size());
        formats.forEach(handedFormat -> assertSame(format, handedFormat, "each refusal is handed the format"));
    }

    @Test
    void aWriteRefusalIsHandedWhatTheWriteWasAskedToWriteAndItsAnswerIsThrown() {
        List<String> handed = new ArrayList<>();
        List<Object> formats = new ArrayList<>();
        List<CharSequence> seen = new ArrayList<>();
        MediaTypeFormat format = MediaTypeFormat.builder().suffixes("json").maxLength(20)
                .writeRefusal(new MediaTypeFormat.WriteRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, MediaTypeFormat format, Reason reason,
                            int index) {
                        formats.add(format);
                        handed.add("syntax " + text + " " + reason + " " + index);
                        seen.add(text);
                        return new IllegalStateException();
                    }

                    @Override
                    public RuntimeException length(MediaTypeFormat format, Constraint constraint, long count,
                            long bound) {
                        formats.add(format);
                        handed.add("length " + constraint + " " + count + " " + bound);
                        return new IllegalStateException();
                    }

                    @Override
                    public RuntimeException constraint(CharSequence text, MediaTypeFormat format, Constraint constraint,
                            int slash, int subtypeEnd) {
                        formats.add(format);
                        handed.add("constraint " + text + " " + constraint + " " + slash + " " + subtypeEnd);
                        seen.add(text);
                        return new IllegalStateException();
                    }
                }).build();
        StringBuilder sink = new StringBuilder();
        String spaced = "a/b c";
        assertThrows(IllegalStateException.class, () -> format.write(sink, spaced));
        assertThrows(IllegalStateException.class, () -> format.write(sink, MediaTypeFormat.STANDARD.readMediaType(
                "text/html")));
        assertThrows(IllegalStateException.class, () -> format.write(sink, MediaTypeFormat.STANDARD.readMediaType(
                "application/ld+json;charset=utf-8")));
        assertThrows(IllegalStateException.class, () -> format.write(sink, "[a/b c]", 1, 6, 2, 4));
        String html = "Text/HTML";
        assertThrows(IllegalStateException.class, () -> format.write(sink, html));
        assertThrows(IllegalStateException.class, () -> format.write(sink, "<Text/HTML>", 1, 10, 5, 10));
        StringBuilder whole = new StringBuilder("Text/HTML");
        assertThrows(IllegalStateException.class, () -> format.write(sink, whole, 0, 9, 4, 9));
        assertThrows(IllegalStateException.class, () -> format.write(sink, "application/" + "x".repeat(9) + "+json"));
        assertEquals(List.of("syntax a/b c SEPARATOR 4", "constraint text/html SUFFIXES 4 9", "length MAX_LENGTH 33 20",
                "syntax a/b c SEPARATOR 4", "constraint Text/HTML SUFFIXES 4 9", "constraint Text/HTML SUFFIXES 4 9",
                "constraint Text/HTML SUFFIXES 4 9", "length MAX_LENGTH 26 20"), handed,
                "a whole text, each index from its start; a value spelled as its canonical text; a length hands none");
        assertSame(spaced, seen.get(0), "a write of a String hands the caller's String");
        assertSame(html, seen.get(3));
        assertSame(whole, seen.get(5), "a write by parts of all of a sequence hands the caller's sequence");
        assertEquals(String.class, seen.get(2).getClass(), "a range of a String is handed as its characters");
        assertEquals(handed.size(), formats.size());
        formats.forEach(handedFormat -> assertSame(format, handedFormat, "each refusal is handed the format"));
        assertEquals("", sink.toString());
    }

    /**
     * A write by parts of a range of a larger text refused for its syntax throws, by the library's own refusal, the
     * exception a read of the range throws, its index from the sequence's start, and hands a caller's refusal the
     * range's text, its index from that text's start.
     */
    @Test
    void aWriteByPartsOfARangeCountsTheLibrarysIndexFromTheSequencesStartAndACallersFromTheRangesStart() {
        // Each text is a range of a larger one, from above 0: a separator, a type's first character, a type's length
        // and a subtype's length, whose detail counts its own length in the sequence given.
        String sub = "b".repeat(128);
        List<CharSequence> texts = List.of("[a/b c]", new StringBuilder("[[_a/b]"), "<</" + sub + ">",
                CharBuffer.wrap("<a/" + sub + ">"));
        List<int[]> ranges = List.of(new int[] {1, 6, 2, 4}, new int[] {2, 6, 4, 6}, new int[] {2, 131, 2, 131},
                new int[] {1, 131, 2, 131});
        List<Reason> reasons = List.of(Reason.SEPARATOR, Reason.TYPE_CHARACTER, Reason.TYPE_LENGTH,
                Reason.SUBTYPE_LENGTH);
        List<Integer> indexes = List.of(5, 2, 2, 3);
        List<String> handed = new ArrayList<>();
        List<Character> named = new ArrayList<>();
        MediaTypeFormat caller = MediaTypeFormat.builder().writeRefusal(new MediaTypeFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, MediaTypeFormat format, Reason reason, int index) {
                handed.add(text + " " + reason + " " + index);
                named.add(index < text.length() ? text.charAt(index) : null);
                return new IllegalStateException();
            }

            @Override
            public RuntimeException length(MediaTypeFormat format, Constraint constraint, long count, long bound) {
                return new IllegalArgumentException("no length is refused");
            }

            @Override
            public RuntimeException constraint(CharSequence text, MediaTypeFormat format, Constraint constraint,
                    int slash, int subtypeEnd) {
                return new IllegalArgumentException("no option is set");
            }
        }).build();
        for (int i = 0; i < texts.size(); i++) {
            CharSequence text = texts.get(i);
            int[] r = ranges.get(i);
            StringBuilder sink = new StringBuilder("ab");
            MediaTypeSyntaxException written = assertThrows(MediaTypeSyntaxException.class,
                    () -> MediaTypeFormat.STANDARD.write(sink, text, r[0], r[1], r[2], r[3]));
            MediaTypeSyntaxException read = assertThrows(MediaTypeSyntaxException.class,
                    () -> MediaTypeFormat.STANDARD.readMediaType(text, r[0], r[1]));
            assertEquals(reasons.get(i), written.reason(), text.toString());
            assertEquals(indexes.get(i), written.index(), "the library's own: from the sequence's start, not from "
                    + r[0]);
            assertEquals(read.index(), written.index(), "as a read of the range counts it");
            assertEquals(read.getMessage(), written.getMessage());
            assertEquals(read.detail(), written.detail());
            assertThrows(IllegalStateException.class, () -> caller.write(sink, text, r[0], r[1], r[2], r[3]));
            assertEquals(text.subSequence(r[0], r[1]) + " " + reasons.get(i) + " " + (indexes.get(i) - r[0]),
                    handed.get(i), "a caller's: handed the range's text, its index from that text's start");
            Character refused = written.index() < text.length() ? text.charAt(written.index()) : null;
            assertEquals(refused, named.get(i), "the text and the index a caller is handed are a pair: the character "
                    + "at that index of that text is the one the library's own index names in the caller's sequence");
            assertEquals("ab", sink.toString(), "nothing appended");
        }
        // All of a sequence: the two counts are one.
        assertEquals(4, assertThrows(MediaTypeSyntaxException.class,
                () -> MediaTypeFormat.STANDARD.write(new StringBuilder(), "a/b c", 0, 5, 1, 3)).index());
    }

    /** A ranged read's length refusal is handed the count of the range, not of the text before it. */
    @Test
    void aRangedReadsLengthRefusalCountsTheRangeAlone() {
        List<Long> counts = new ArrayList<>();
        MediaTypeFormat media = MediaTypeFormat.builder().maxLength(5).readRefusal(new MediaTypeFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, MediaTypeFormat format, Reason reason,
                    int index) {
                return new IllegalStateException("syntax");
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, MediaTypeFormat format,
                    Constraint constraint, long count, long bound) {
                counts.add(count);
                return new IllegalStateException("length");
            }

            @Override
            public RuntimeException constraint(CharSequence text, int from, int to, MediaTypeFormat format,
                    Constraint constraint, int slash, int subtypeEnd) {
                return new IllegalStateException("constraint");
            }
        }).build();
        AcceptFormat accept = AcceptFormat.builder().maxLength(5).readRefusal(new AcceptFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, AcceptFormat format,
                    AcceptSyntaxException.Reason reason, int index) {
                return new IllegalStateException("syntax");
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, AcceptFormat format,
                    AcceptConstraintException.Constraint constraint, long count, long bound) {
                counts.add(count);
                return new IllegalStateException("length");
            }
        }).build();
        String text = "Accept: a/bcdefgh, \uD83D\uDE00";
        assertThrows(IllegalStateException.class, () -> media.readMediaType(text, 8, 17));
        assertThrows(IllegalStateException.class, () -> accept.readAccept(text, 8, 21));
        assertThrows(IllegalStateException.class, () -> accept.readMediaRange(text, 8, 17));
        assertEquals(List.of(9L, 12L, 9L), counts, "the range's code points, from its start");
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
        assertEquals("value, the value function, returned null", assertThrows(NullPointerException.class,
                () -> format.tryReadValue("text/html", (text, from, to, slash, end) -> null)).getMessage());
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
        assertEquals("value, the value function, returned null", assertThrows(NullPointerException.class,
                () -> format.readValue("a/json", (text, from, to, slash, end) -> null)).getMessage());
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
        assertTrue(MediaTypeFormat.STANDARD.isWritable(buffer, from, to, parts[0], parts[1]));
        MediaTypeFormat.STANDARD.write(sink, buffer, from, to, parts[0], parts[1]);
        assertEquals("Text/HTML ; charset=utf-8", sink.toString());
        assertEquals(MediaTypeFormat.STANDARD.readMediaType(buffer, from, to), MediaTypeFormat.STANDARD.readMediaType(
                sink));
        for (int[] wrong : new int[][] {{parts[0] + 1, parts[1]}, {parts[0], parts[1] - 1}, {-1, parts[1]}}) {
            // the exact class: a refusal is an IllegalArgumentException too
            assertEquals(IllegalArgumentException.class, assertThrows(IllegalArgumentException.class,
                    () -> MediaTypeFormat.STANDARD.write(sink, buffer, from, to, wrong[0], wrong[1])).getClass());
            assertFalse(MediaTypeFormat.STANDARD.isWritable(buffer, from, to, wrong[0], wrong[1]));
        }
        assertThrows(IndexOutOfBoundsException.class, () -> MediaTypeFormat.STANDARD.write(sink, buffer, from,
                buffer.length() + 1, parts[0], parts[1]));
        assertThrows(MediaTypeConstraintException.class, () -> MediaTypeFormat.builder().types("image").build()
                .write(sink, buffer, from, to, parts[0], parts[1]));
        assertFalse(MediaTypeFormat.builder().types("image").readRefusal(NOT_READ).writeRefusal(NOT_WRITTEN).build()
                .isWritable(buffer, from, to, parts[0], parts[1]));
        assertFalse(MediaTypeFormat.STANDARD.isWritable("a/b;c", 0, 5, 1, 3), "a text a read refuses");
        // A range with no slash: slash and subtypeEnd are each to, and the write is refused for NO_SLASH, whose index
        // is -1 wherever the range starts; other parts are no read's.
        assertEquals(IllegalArgumentException.class, assertThrows(IllegalArgumentException.class,
                () -> MediaTypeFormat.STANDARD.write(sink, "abc", 0, 3, 3, -99)).getClass());
        assertFalse(MediaTypeFormat.STANDARD.isWritable("abc", 0, 3, 3, -99));
        MediaTypeSyntaxException noSlash = assertThrows(MediaTypeSyntaxException.class,
                () -> MediaTypeFormat.STANDARD.write(sink, "[abc]", 1, 4, 4, 4));
        assertEquals(Reason.NO_SLASH, noSlash.reason());
        assertEquals(-1, noSlash.index());
        assertFalse(MediaTypeFormat.STANDARD.isWritable("[abc]", 1, 4, 4, 4));
        assertThrows(IndexOutOfBoundsException.class, () -> MediaTypeFormat.STANDARD.isWritable(buffer, from,
                buffer.length() + 1, parts[0], parts[1]));
        assertEquals("Text/HTML ; charset=utf-8", sink.toString());
    }

    @Test
    void theOptionsAreReadableAndTheBuilderRefusesWhatAdmitsNothing() {
        MediaTypeFormat format = MediaTypeFormat.builder().minLength(3).maxLength(8_192).refuseParameters(true)
                .types("Text", "image").suffixes("json").build();
        assertEquals(3, format.minLength());
        assertEquals(8_192, format.maxLength());
        assertTrue(format.refuseParameters());
        assertEquals(Optional.of(List.of("Text", "image")), format.types());
        assertEquals(Optional.of(List.of("json")), format.suffixes());
        assertEquals(Optional.empty(), MediaTypeFormat.STANDARD.types());
        assertEquals(Optional.empty(), MediaTypeFormat.STANDARD.suffixes());
        assertFalse(MediaTypeFormat.STANDARD.refuseParameters());
        assertEquals(0, MediaTypeFormat.STANDARD.minLength(), "the minimum in force, 0 where none was given");
        assertEquals(1_024, MediaTypeFormat.STANDARD.maxLength(), "the default in force");
        for (MediaTypeFormat.Builder refused : List.of(MediaTypeFormat.builder().types(List.of()),
                MediaTypeFormat.builder().suffixes("a+json"), MediaTypeFormat.builder().types("*"),
                MediaTypeFormat.builder().maxLength(8_193), MediaTypeFormat.builder().maxLength(0),
                MediaTypeFormat.builder().minLength(-1), MediaTypeFormat.builder().minLength(5).maxLength(4),
                MediaTypeFormat.builder().maxLength(Integer.MAX_VALUE + 1L), MediaTypeFormat.builder().minLength(
                        Long.MAX_VALUE), MediaTypeFormat.builder().maxLength(Long.MIN_VALUE))) {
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
                assertTrue(read.toString().length() <= range.length(), "a range's canonical text is no longer");
                StringBuilder sink = new StringBuilder("x");
                WIDE_ACCEPT.write(sink, read);
                assertEquals("x" + read, sink.toString(), range);
                assertEquals(read, WIDE_ACCEPT.readMediaRange(sink, 1, sink.length()), range);
                field.append(r == 0 ? "" : RANDOM.nextBoolean() ? " , ," : ",").append(range);
            }
            Accept accept = WIDE_ACCEPT.readAccept(field);
            int length = accept.toString().length();
            assertTrue(length <= field.length() + Math.max(0, ranges - 1), field.toString());
            AcceptFormat exact = AcceptFormat.builder().minLength(field.length()).maxLength(Math.max(1,
                    field.length())).build();
            assertEquals(length == field.length(), exact.isWritable(exact.readAccept(field)), field.toString());
            for (AcceptFormat format : List.of(WIDE_ACCEPT, AcceptFormat.builder().maxLength(Math.max(1,
                    accept.toString().length())).build(), AcceptFormat.builder().minLength(accept.toString().length())
                    .maxLength(8_192).build())) {
                assertTrue(format.isWritable(accept), field.toString());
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
                assertFalse(most.isWritable(accept));
            } else {
                most.write(sink, accept);
                assertEquals(accept.toString(), sink.toString());
            }
        }
        MediaRange range = accept.ranges().get(1);
        assertFalse(AcceptFormat.builder().minLength(22).build().isWritable(range));
        assertTrue(AcceptFormat.builder().minLength(21).build().isWritable(range));
        assertFalse(AcceptFormat.builder().minLength(1).build().isWritable(AcceptFormat.STANDARD.readAccept("")));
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
        List<CharSequence> seen = new ArrayList<>();
        List<String> handed = new ArrayList<>();
        List<Object> formats = new ArrayList<>();
        AcceptFormat format = AcceptFormat.builder().maxLength(19).readRefusal(new AcceptFormat.ReadRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, AcceptFormat format,
                    AcceptSyntaxException.Reason reason, int index) {
                formats.add(format);
                handed.add("read syntax " + from + " " + to + " " + reason + " " + index);
                seen.add(text);
                return new IllegalStateException();
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, AcceptFormat format,
                    AcceptConstraintException.Constraint constraint, long count, long bound) {
                formats.add(format);
                handed.add("read length " + from + " " + to + " " + constraint + " " + count + " " + bound);
                seen.add(text);
                return new IllegalStateException();
            }
        }).writeRefusal(new AcceptFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, AcceptFormat format, AcceptSyntaxException.Reason reason,
                    int index) {
                formats.add(format);
                handed.add("write syntax " + text + " " + reason + " " + index);
                return new IllegalStateException();
            }

            @Override
            public RuntimeException length(AcceptFormat format, AcceptConstraintException.Constraint constraint,
                    long count, long bound) {
                formats.add(format);
                handed.add("write length " + constraint + " " + count + " " + bound);
                return new IllegalStateException();
            }
        }).build();
        StringBuilder weighed = new StringBuilder("[a/b;q=2]");
        assertThrows(IllegalStateException.class, () -> format.readAccept(weighed, 1, 8));
        assertThrows(IllegalStateException.class, () -> format.readMediaRange("a/b, c/d"));
        assertThrows(IllegalStateException.class, () -> format.readString(field));
        assertSame(weighed, seen.get(0), "a read's refusal is handed the very sequence the read was given");
        assertSame(field, seen.get(2));
        assertThrows(IllegalStateException.class, () -> format.write(sink, "a/b;q=2"));
        assertThrows(IllegalStateException.class, () -> format.write(sink, AcceptFormat.STANDARD.readAccept(field)));
        assertThrows(IllegalStateException.class, () -> format.write(sink, field));
        MediaRange range = AcceptFormat.STANDARD.readMediaRange("text/html;level=12;q=0.5");
        assertThrows(IllegalStateException.class, () -> format.write(sink, range));
        assertEquals(List.of("read syntax 1 8 WEIGHT 7", "read syntax 0 8 SUBTYPE_CHARACTER 3",
                "read length 0 22 MAX_LENGTH 22 19", "write syntax a/b;q=2 WEIGHT 6",
                "write length MAX_LENGTH " + AcceptFormat.STANDARD.readAccept(field).toString().length() + " 19",
                "write length MAX_LENGTH 22 19", "write length MAX_LENGTH 24 19"), handed);
        assertEquals(handed.size(), formats.size());
        formats.forEach(handedFormat -> assertSame(format, handedFormat, "each refusal is handed the format"));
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
        public RuntimeException syntax(CharSequence text, int from, int to, MediaTypeFormat format, Reason reason,
                int index) {
            throw new AssertionError("read refusal called");
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, MediaTypeFormat format,
                Constraint constraint, long count, long bound) {
            throw new AssertionError("read refusal called");
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, MediaTypeFormat format,
                Constraint constraint, int slash, int subtypeEnd) {
            throw new AssertionError("read refusal called");
        }
    };

    private static final MediaTypeFormat.WriteRefusal NOT_WRITTEN = new MediaTypeFormat.WriteRefusal() {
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

    private static final AcceptFormat.ReadRefusal NOT_READ_ACCEPT = new AcceptFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, AcceptFormat format,
                AcceptSyntaxException.Reason reason, int index) {
            throw new AssertionError("read refusal called");
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, AcceptFormat format,
                AcceptConstraintException.Constraint constraint, long count, long bound) {
            throw new AssertionError("read refusal called");
        }
    };

    private static final AcceptFormat.WriteRefusal NOT_WRITTEN_ACCEPT = new AcceptFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, AcceptFormat format, AcceptSyntaxException.Reason reason,
                int index) {
            throw new AssertionError("write refusal called");
        }

        @Override
        public RuntimeException length(AcceptFormat format, AcceptConstraintException.Constraint constraint, long count,
                long bound) {
            throw new AssertionError("write refusal called");
        }
    };
}
