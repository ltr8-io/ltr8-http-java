package io.ltr8.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.http.MediaTypeConstraintException.Constraint;
import io.ltr8.unicode.units.CodePoints;
import io.ltr8.unicode.units.Quote;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Random;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * The bounds on a text's length: what is counted, that they come before every other refusal, that no more of a text is
 * read than tells, the options that set them, and that the README states them. The suite holds texts at the bounds and
 * past them; what no case states is here.
 */
class LengthBoundTest {

    private static final String PAIR = "😀";
    private static final MediaTypeFormat WIDEST = MediaTypeFormat.builder().maxLength(8_192).build();

    private static String answer(int from, Supplier<MediaType> parse) {
        try {
            return "read " + parse.get();
        } catch (MediaTypeSyntaxException e) {
            return e.reason() + " " + (e.index() < 0 ? "" : e.index() - from);
        } catch (MediaTypeConstraintException e) {
            return e.constraint().name();
        }
    }

    private static MediaType ranged(MediaTypeFormat parser, CharSequence text, int from, int to) {
        return parser.readMediaType(text, from, to);
    }

    /** The rule with no shortcut: each code point one, a lone surrogate among them. */
    private static int points(String text) {
        return (int) text.codePoints().count();
    }

    /** Media types and not, of every width of character, under lengths about their own. */
    @Test
    void everyTextIsHeldToItsCodePoints() {
        String[] pieces = {"a", "/b", ";c=d", ";", " ", "\"", "*", "é", "߿", "ࠀ", "€", "￿", PAIR,
                "\uD83D", "\uDE00"};
        Random random = new Random(12);
        for (int i = 0; i < 40_000; i++) {
            StringBuilder written = new StringBuilder(random.nextInt(8) == 0 ? "" : "a/b");
            for (int n = random.nextInt(8); n > 0; n--) {
                written.append(pieces[random.nextInt(i % 4 == 0 ? 4 : pieces.length)]);
            }
            String text = written.toString();
            int points = points(text);
            int max = Math.max(1, points + random.nextInt(-3, 4));
            int min = Math.clamp(points + random.nextInt(-3, 4), 0, max);
            MediaTypeFormat parser = MediaTypeFormat.builder().minLength(min).maxLength(max).build();
            String expected = points < min ? "MIN_LENGTH" : points > max ? "MAX_LENGTH"
                    : answer(0, () -> WIDEST.readMediaType(text));
            String of = Quote.of(text) + ", " + points + " code points, min " + min + ", max " + max;
            assertEquals(expected, answer(0, () -> parser.readMediaType(text)), of);
            assertEquals(expected.startsWith("read"), parser.isValid(text), of);
            assertEquals(expected.startsWith("read"), parser.tryReadMediaType(text).isPresent(), of);
            // beside each end, the other half of a pair the text may begin or end with half of
            String buffer = "\uD83D" + text + "\uDE00";
            assertEquals(expected, answer(1, () -> ranged(parser, buffer, 1, 1 + text.length())), of);
        }
    }

    /** A text whose characters after its head are a run of units repeated, that counts how many were read. */
    private static final class Watched implements CharSequence {

        private final int length;
        private final String head;
        private final String repeated;
        private long read;

        Watched(int length, String head, String repeated) {
            this.length = length;
            this.head = head;
            this.repeated = repeated;
        }

        @Override
        public int length() {
            return length;
        }

        @Override
        public char charAt(int index) {
            read++;
            return index < head.length() ? head.charAt(index)
                    : repeated.charAt((index - head.length()) % repeated.length());
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            throw new AssertionError("a text past the bound was copied");
        }
    }

    /**
     * A text of more UTF-16 units than twice the bound is of more code points than it, and a check refuses it unread. A
     * read that refuses it counts it then, once, for the count its refusal is handed, reading each unit twice at most.
     */
    @Test
    void noCharacterIsReadOfATextOfMoreThanTwiceTheBoundInUnits() {
        for (int length : new int[] {2_049, 1 << 20, Integer.MAX_VALUE}) {
            for (String repeated : new String[] {"b", " ", "\uD800", PAIR}) {
                Watched text = new Watched(length, "a/b;", repeated);
                assertFalse(MediaTypeFormat.STANDARD.isValid(text));
                assertEquals(Optional.empty(), MediaTypeFormat.STANDARD.tryReadMediaType(text));
                assertEquals(0, text.read, "a check reads none of it");
                if (length == Integer.MAX_VALUE) {
                    continue;
                }
                MediaTypeConstraintException e = assertThrows(MediaTypeConstraintException.class,
                        () -> MediaTypeFormat.STANDARD.readValue(text, (t, from, to, slash, end) -> 0));
                assertEquals(1_024, e.bound());
                assertTrue(text.read <= 2L * length, "a refusal reads each unit twice at most, to count it");
            }
        }
    }

    /**
     * A write by parts and its check judge the range's length before its parts, so a range past the bound is refused
     * whatever its parts: the check reads none of it, and the write reads only what counting it for its refusal reads.
     */
    @Test
    void aWriteByPartsJudgesTheLengthBeforeTheParts() {
        Watched counted = new Watched(100_000, "", "x");
        assertEquals(100_000, CodePoints.length(counted, 0, 100_000));
        long count = counted.read;
        for (int[] parts : new int[][] {{100_000, 100_000}, {3, -99}}) {
            Watched text = new Watched(100_000, "", "x");
            assertFalse(MediaTypeFormat.STANDARD.isWritable(text, 0, 100_000, parts[0], parts[1]));
            assertEquals(0, text.read, "the check reads none of it");
            MediaTypeConstraintException e = assertThrows(MediaTypeConstraintException.class,
                    () -> MediaTypeFormat.STANDARD.write(new StringBuilder(), text, 0, 100_000, parts[0], parts[1]));
            assertEquals(Constraint.MAX_LENGTH, e.constraint());
            assertEquals(count, text.read, "the write reads only what the count of its refusal reads");
        }
    }

    /** Each is read as often as one a character shorter is, but for that character: its units tell its length. */
    @Test
    void aTextOfUpToItsBoundInUnitsIsNotCounted() {
        long[] read = new long[2];
        for (int i = 0; i < 2; i++) {
            Watched text = new Watched(1_023 + i, "a/b;c=", "d");
            assertTrue(MediaTypeFormat.STANDARD.isValid(text));
            read[i] = text.read;
        }
        assertEquals(read[0] + 1, read[1]);
    }

    /**
     * Between the bound and twice it in units, a count stops once the pairs the units left could hold can no longer
     * change the answer. 150 units of ASCII are past 100 code points once 51 are read, since 50 pairs would be wanted
     * to bring them to 100 and the 99 left hold 49. 75 pairs are short of 80 code points once 71 pairs, 142 units, are
     * read, since 71 pairs bring 150 units to 79.
     */
    @Test
    void aTextIsCountedNoFurtherThanTheAnswerNeeds() {
        Watched ascii = new Watched(150, "", "d");
        assertFalse(MediaTypeFormat.builder().maxLength(100).build().isValid(ascii));
        assertEquals(51, ascii.read);
        Watched pairs = new Watched(150, "", PAIR);
        assertFalse(MediaTypeFormat.builder().minLength(80).build().isValid(pairs));
        assertEquals(142, pairs.read);
    }

    @Test
    void aRefusalStatesTheBoundInForce() {
        MediaTypeFormat parser = MediaTypeFormat.builder().minLength(4).maxLength(6).build();
        assertEquals("the text has 9 code points, more than maxLength, 6", refusal(() -> parser.readMediaType("text/html"))
                .getMessage());
        assertEquals("the text has 3 code points, fewer than minLength, 4",
                refusal(() -> ranged(parser, "text/html", 3, 6)).getMessage());
        for (Supplier<MediaType> read : List.<Supplier<MediaType>>of(() ->
                MediaTypeFormat.STANDARD.readMediaType("a".repeat(1_025)),
                () -> HeldMediaTypes.COMMON.parse("a".repeat(1_025)))) {
            assertEquals("the text has 1025 code points, more than maxLength, 1024", refusal(read).getMessage());
        }
    }

    private static MediaTypeConstraintException refusal(Supplier<MediaType> parse) {
        return assertThrows(MediaTypeConstraintException.class, parse::get);
    }

    /** A spelling of a held media type is held to the default as every other text is, and no longer one is matched. */
    @Test
    void aHeldMediaTypeIsReadUnderTheDefault() {
        String held = "application/json";
        String spaced = held + ";".repeat(1_024 - held.length());
        assertSame(HeldMediaTypes.COMMON.parse(held), HeldMediaTypes.COMMON.parse(spaced));
        assertEquals("MAX_LENGTH", answer(0, () -> HeldMediaTypes.COMMON.parse(spaced + ";")));
        assertEquals("MAX_LENGTH", answer(1, () -> HeldMediaTypes.COMMON.parse("<" + spaced + ";>", 1, 1_026)));
        assertSame(HeldMediaTypes.COMMON.parse(held), MediaTypeFormat.builder().maxLength(8_192).build()
                .readValue(spaced + ";", HeldMediaTypes.COMMON));
    }

    @Test
    void lengthsThatAdmitNothingOrPastTheGreatestAreRefused() {
        assertEquals("minLength is negative: -1", refused(MediaTypeFormat.builder().minLength(-1)));
        for (int max : new int[] {-1, 0, 8_193}) {
            assertEquals("maxLength is " + max + ", and is from 1 to 8192", refused(MediaTypeFormat.builder()
                    .maxLength(max)));
        }
        assertEquals("minLength, 1025, is greater than maxLength, 1024", refused(MediaTypeFormat.builder()
                .minLength(1_025)));
        assertEquals("minLength, 6, is greater than maxLength, 5", refused(MediaTypeFormat.builder().maxLength(5)
                .minLength(6)));
        MediaTypeFormat exact = MediaTypeFormat.builder().minLength(9).maxLength(9).build();
        assertEquals(List.of(false, true, false), List.of(exact.isValid("text/htm"), exact.isValid("text/html"),
                exact.isValid("text/html;")));
    }

    /**
     * Each format answers the largest {@code maxLength} its builder takes, whatever its options; the builder takes that
     * and refuses one more; and a text of one code point more than the ceiling, under a {@code maxLength} at it, is
     * refused with the ceiling as its bound, by the library's refusal and to a caller's.
     */
    @Test
    void aFormatAnswersItsCeilingAndATextPastItIsRefusedWithItAsTheBound() {
        List<MediaTypeFormat> mediaTypes = List.of(MediaTypeFormat.STANDARD, MediaTypeFormat.builder().maxLength(5)
                .build(), MediaTypeFormat.builder().types("text").suffixes("json").refuseParameters(true).build());
        for (MediaTypeFormat format : mediaTypes) {
            assertEquals(8_192L, format.maxLengthCeiling());
        }
        for (AcceptFormat format : List.of(AcceptFormat.STANDARD, AcceptFormat.builder().maxLength(5).build())) {
            assertEquals(8_192L, format.maxLengthCeiling());
        }
        long ceiling = MediaTypeFormat.STANDARD.maxLengthCeiling();
        MediaTypeFormat widest = MediaTypeFormat.builder().maxLength(ceiling).build();
        assertEquals(ceiling, widest.maxLength());
        assertEquals("maxLength is 8193, and is from 1 to 8192", refused(MediaTypeFormat.builder().maxLength(ceiling + 1)));
        long acceptCeiling = AcceptFormat.STANDARD.maxLengthCeiling();
        AcceptFormat widestAccept = AcceptFormat.builder().maxLength(acceptCeiling).build();
        assertEquals(acceptCeiling, widestAccept.maxLength());
        assertEquals("maxLength is 8193, and is from 1 to 8192", assertThrows(IllegalArgumentException.class,
                () -> AcceptFormat.builder().maxLength(acceptCeiling + 1).build()).getMessage());

        String past = PAIR.repeat((int) ceiling + 1);
        MediaTypeConstraintException read = assertThrows(MediaTypeConstraintException.class,
                () -> widest.readMediaType(past));
        assertEquals(List.of(Constraint.MAX_LENGTH, ceiling, ceiling + 1), List.of(read.constraint(), read.bound(),
                read.count()));
        MediaTypeConstraintException written = assertThrows(MediaTypeConstraintException.class,
                () -> widest.write(new StringBuilder(), past));
        assertEquals(List.of(Constraint.MAX_LENGTH, ceiling, ceiling + 1), List.of(written.constraint(),
                written.bound(), written.count()));
        assertEquals(MediaTypeSyntaxException.class, assertThrows(MediaTypeParserException.class,
                () -> widest.readMediaType(PAIR.repeat((int) ceiling))).getClass(), "the ceiling itself is within");
        long[] handed = new long[2];
        MediaTypeFormat callers = MediaTypeFormat.builder().maxLength(ceiling).readRefusal(
                new MediaTypeFormat.ReadRefusal() {
                    @Override
                    public RuntimeException syntax(CharSequence text, int from, int to, MediaTypeFormat format,
                            MediaTypeSyntaxException.Reason reason, int index) {
                        throw new AssertionError(reason);
                    }

                    @Override
                    public RuntimeException length(CharSequence text, int from, int to, MediaTypeFormat format,
                            Constraint constraint, long count, long bound) {
                        handed[0] = count;
                        handed[1] = bound;
                        return new IllegalStateException();
                    }

                    @Override
                    public RuntimeException constraint(CharSequence text, int from, int to, MediaTypeFormat format,
                            Constraint constraint, int slash, int subtypeEnd) {
                        throw new AssertionError(constraint);
                    }
                }).build();
        assertThrows(IllegalStateException.class, () -> callers.readMediaType(past));
        assertEquals(List.of(ceiling + 1, callers.maxLengthCeiling()), List.of(handed[0], handed[1]));

        String acceptPast = PAIR.repeat((int) acceptCeiling + 1);
        AcceptConstraintException accept = assertThrows(AcceptConstraintException.class,
                () -> widestAccept.readAccept(acceptPast));
        assertEquals(List.of(AcceptConstraintException.Constraint.MAX_LENGTH, acceptCeiling, acceptCeiling + 1),
                List.of(accept.constraint(), accept.bound(), accept.count()));
        AcceptConstraintException range = assertThrows(AcceptConstraintException.class,
                () -> widestAccept.readMediaRange(acceptPast));
        assertEquals(List.of(acceptCeiling, acceptCeiling + 1), List.of(range.bound(), range.count()));
        AcceptConstraintException acceptWritten = assertThrows(AcceptConstraintException.class,
                () -> widestAccept.write(new StringBuilder(), acceptPast));
        assertEquals(List.of(acceptCeiling, acceptCeiling + 1), List.of(acceptWritten.bound(), acceptWritten.count()));
    }

    private static String refused(MediaTypeFormat.Builder builder) {
        return assertThrows(IllegalArgumentException.class, builder::build).getMessage();
    }

    /** A value has no bound of its own, and a format's write holds its text to the format's bound. */
    @Test
    void aValueHasNoBoundAndAWriteHoldsItsText() {
        String text = "a/b;c=" + "d".repeat(2_000);
        MediaType mediaType = WIDEST.readMediaType(text);
        assertEquals(text, mediaType.toString());
        assertEquals(mediaType, MediaType.of(text, 0, text.length(), 1, 3));
        assertFalse(MediaTypeFormat.STANDARD.isWritable(mediaType));
        assertTrue(WIDEST.isWritable(mediaType));
    }

    @Test
    void theReadmeStatesTheBounds() throws IOException {
        String readme = Files.readString(Path.of("README.md"));
        List<String[]> rows = readme.lines()
                .dropWhile(line -> !line.startsWith("| What is read | Default `maxLength` | At most |")).skip(2)
                .takeWhile(line -> line.startsWith("|")).map(row -> row.split("\\|")).toList();
        assertEquals(2, rows.size());
        assertTrue(rows.get(1)[1].contains("`Accept`"));
        int acceptBound = number(rows.get(1)[2]);
        assertTrue(AcceptFormat.STANDARD.isValid("a/b;c=" + "d".repeat(acceptBound - 6)));
        assertThrows(AcceptConstraintException.class, () -> AcceptFormat.STANDARD.readAccept("a/b;c="
                + "d".repeat(acceptBound - 5)));
        int acceptMost = number(rows.get(1)[3]);
        assertTrue(AcceptFormat.builder().maxLength(acceptMost).build().isValid("a/b;c=" + "d".repeat(acceptMost - 6)));
        assertThrows(IllegalArgumentException.class, () -> AcceptFormat.builder().maxLength(acceptMost + 1).build());
        int bound = number(rows.get(0)[2]);
        assertTrue(MediaTypeFormat.STANDARD.isValid("a/b;c=" + "d".repeat(bound - 6)));
        assertEquals("MAX_LENGTH", answer(0, () -> MediaTypeFormat.STANDARD.readMediaType("a/b;c="
                + "d".repeat(bound - 5))));
        int most = number(rows.get(0)[3]);
        assertTrue(MediaTypeFormat.builder().maxLength(most).build().isValid("a/b;c=" + "d".repeat(most - 6)));
        refused(MediaTypeFormat.builder().maxLength(most + 1));
        assertEquals(List.of((long) most, (long) acceptMost), List.of(MediaTypeFormat.STANDARD.maxLengthCeiling(),
                AcceptFormat.STANDARD.maxLengthCeiling()), "the README's At most is each format's ceiling");
        assertTrue(readme.contains("A text of more than " + rows.get(0)[2].strip() + " code points is refused for its"));
    }

    private static int number(String cell) {
        int number = Integer.parseInt(cell.strip().replace(",", ""));
        assertEquals(cell.strip(), String.format(Locale.ROOT, "%,d", number));
        return number;
    }

    @Test
    void theReadmesExampleDoesWhatItSays() throws IOException {
        String readme = Files.readString(Path.of("README.md"));
        assertTrue(readme.contains("MediaTypeFormat longer = MediaTypeFormat.builder().maxLength(4_096).build();"));
        assertTrue(readme.contains(
                "longer.readMediaType(\"multipart/signed;micalg=\\\"\" + \"a\".repeat(2_000) + \"\\\"\");"));
        String text = "multipart/signed;micalg=\"" + "a".repeat(2_000) + "\"";
        assertEquals("a".repeat(2_000), MediaTypeFormat.builder().maxLength(4_096).build().readMediaType(text).parameters()
                .get("micalg"));
        assertEquals("MAX_LENGTH", answer(0, () -> MediaTypeFormat.STANDARD.readMediaType(text)));
    }
}
