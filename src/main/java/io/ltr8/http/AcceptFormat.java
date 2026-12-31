package io.ltr8.http;

import io.ltr8.http.AcceptConstraintException.Constraint;
import io.ltr8.http.AcceptSyntaxException.Reason;
import io.ltr8.unicode.units.CodePoints;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * Reads the value of an {@code Accept} field (RFC 9110 §12.5.1), and one media range of it alone, and writes each,
 * under one set of options: from {@link #builder()}. Immutable, and as safe to share between threads as the refusals
 * it is built with; safe where it is given none.
 *
 * <p>A read takes a whole text or a range {@code [from, to)} of one. The length of the text, in code points, is judged
 * first, by {@code minLength} and {@code maxLength}, which is 1,024 unless it is set and 8,192 at most; a text of a
 * length they refuse may be no {@code Accept} value. The bound on the length bounds the number of elements, empty ones
 * included, so no option counts them. {@link #readAccept} reads a field's combined value, {@link #readMediaRange} one
 * element of it alone, by the same code, and {@link #readString} answers the text of a field as given. A refused read
 * throws what the format's {@link ReadRefusal} answers. {@code tryRead} and its siblings answer empty in place of
 * refusing, and {@link #isValid} and {@link #isValidMediaRange} a boolean; neither calls the refusal, and neither makes
 * an exception or a range. It takes no value function: a read answers an {@link Accept}, a {@link MediaRange} or the
 * text, and has no {@code readValue}.
 *
 * <p>A write appends to a {@link StringBuilder} the text that a read of this format gives back as the same value: of an
 * {@link Accept} or a {@link MediaRange}, its canonical text, and of a text, the text as given. It refuses where that
 * read would refuse the text, through the format's {@link WriteRefusal}, and the sink is then as it was.
 *
 * <p>A value this format reads is a value it writes, for every option but the bound on the length. The bound judges
 * the text read, and a write chooses one spelling, the canonical text, which may be shorter than {@code minLength} or
 * longer than {@code maxLength} though the text read was within them; {@code isWritable} answers false of it. An
 * {@code Accept}'s canonical text joins its ranges with {@code ", "}, so a field joined by bare commas can be read at
 * the format's maximum and written past it, and a range's canonical text, never longer than the text read, can be
 * shorter. {@link #readString} and
 * {@code write(StringBuilder, String)} always go both ways.
 *
 * <p>Text must not change during a call, and nothing retains it after the call returns.
 */
public final class AcceptFormat {

    /**
     * 1,024 code points hold the longest values in common use, a browser's of several hundred among them, and a media
     * type's own default; 8,192 is eight times it, and the length a server commonly holds a whole field line to.
     */
    static final int DEFAULT_MAX_LENGTH = 1_024;
    static final int GREATEST_MAX_LENGTH = 8 * DEFAULT_MAX_LENGTH;

    /**
     * The format of the standard's reading under the library's default bounds, a text of 1,024 code points at most:
     * no option set, and the library's refusals.
     */
    public static final AcceptFormat STANDARD = builder().build();

    /** What {@link #scan} answers of a text too short or too long: positive, where a syntax refusal is negative. */
    private static final long TOO_SHORT = 1;
    private static final long TOO_LONG = 2;

    private final int minLength;
    private final int maxLength;
    private final ReadRefusal readRefusal;
    private final WriteRefusal writeRefusal;

    private AcceptFormat(Builder builder) {
        this.minLength = (int) builder.minLength.orElse(0);
        this.maxLength = (int) builder.maxLength.orElse(DEFAULT_MAX_LENGTH);
        this.readRefusal = builder.readRefusal;
        this.writeRefusal = builder.writeRefusal;
    }

    /**
     * A builder of the standard's reading under the library's default bounds: no option set, and the library's
     * refusals.
     */
    public static Builder builder() {
        return new Builder();
    }

    /** As {@link #readAccept(CharSequence, int, int)}, of the whole of {@code text}. */
    public Accept readAccept(CharSequence text) {
        return readAccept(text, 0, length(text));
    }

    /**
     * The {@code Accept} value {@code [from, to)} of {@code text} spells. An index of a refusal counts from the start
     * of {@code text}.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default an
     *         {@link AcceptSyntaxException} or an {@link AcceptConstraintException}, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public Accept readAccept(CharSequence text, int from, int to) {
        List<MediaRange> ranges = new ArrayList<>();
        long refused = scan(MediaTypeFormat.checked(text, from, to), from, to, true, ranges);
        if (refused == MediaType.PASSED) {
            return new Accept(ranges);
        }
        throw read(refused, text, from, to);
    }

    /** As {@link #readMediaRange(CharSequence, int, int)}, of the whole of {@code text}. */
    public MediaRange readMediaRange(CharSequence text) {
        return readMediaRange(text, 0, length(text));
    }

    /**
     * The media range and weight {@code [from, to)} of {@code text} spells: one element of an {@code Accept} list, read
     * by the same code as each element {@link #readAccept} reads, held to this format's {@code minLength} and
     * {@code maxLength}. It answers as a list read answers of that element, with the same reasons; the text holds no
     * comma outside a quoted-string, and whitespace at either end is refused, as a field's read refuses it at the ends
     * of the value it is handed. The empty text is no range, {@code NO_SLASH} at its start. With
     * {@link FieldGrammar#listElementStart} and {@link FieldGrammar#listElementEnd}, it is the read of each element of
     * a list a caller splits itself.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public MediaRange readMediaRange(CharSequence text, int from, int to) {
        List<MediaRange> range = new ArrayList<>(1);
        long refused = scan(MediaTypeFormat.checked(text, from, to), from, to, false, range);
        if (refused == MediaType.PASSED) {
            return range.get(0);
        }
        throw read(refused, text, from, to);
    }

    /** As {@link #readString(CharSequence, int, int)}, of the whole of {@code text}. */
    public String readString(CharSequence text) {
        return readString(text, 0, length(text));
    }

    /**
     * The text {@code [from, to)} of {@code text}, as given, if {@link #readAccept(CharSequence, int, int)} would read
     * it: judged by every option, and refused as that read refuses it. It is not the canonical text.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public String readString(CharSequence text, int from, int to) {
        long refused = scan(MediaTypeFormat.checked(text, from, to), from, to, true, null);
        if (refused != MediaType.PASSED) {
            throw read(refused, text, from, to);
        }
        return MediaTypeFormat.string(text, from, to);
    }

    /** As {@link #tryReadAccept(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<Accept> tryReadAccept(CharSequence text) {
        return tryReadAccept(text, 0, length(text));
    }

    /**
     * The value {@link #readAccept(CharSequence, int, int)} would answer, or empty where it would refuse the text. The
     * refusal is not called.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public Optional<Accept> tryReadAccept(CharSequence text, int from, int to) {
        List<MediaRange> ranges = new ArrayList<>();
        return scan(MediaTypeFormat.checked(text, from, to), from, to, true, ranges) == MediaType.PASSED
                ? Optional.of(new Accept(ranges)) : Optional.empty();
    }

    /** As {@link #tryReadMediaRange(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<MediaRange> tryReadMediaRange(CharSequence text) {
        return tryReadMediaRange(text, 0, length(text));
    }

    /**
     * The range {@link #readMediaRange(CharSequence, int, int)} would answer, or empty where it would refuse the text.
     * The refusal is not called.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public Optional<MediaRange> tryReadMediaRange(CharSequence text, int from, int to) {
        List<MediaRange> range = new ArrayList<>(1);
        return scan(MediaTypeFormat.checked(text, from, to), from, to, false, range) == MediaType.PASSED
                ? Optional.of(range.get(0)) : Optional.empty();
    }

    /** As {@link #tryReadString(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<String> tryReadString(CharSequence text) {
        return tryReadString(text, 0, length(text));
    }

    /**
     * What {@link #readString(CharSequence, int, int)} would answer, or empty where it would refuse the text. The
     * refusal is not called.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public Optional<String> tryReadString(CharSequence text, int from, int to) {
        return isValid(text, from, to) ? Optional.of(MediaTypeFormat.string(text, from, to)) : Optional.empty();
    }

    /** As {@link #isValid(CharSequence, int, int)}, of the whole of {@code text}. */
    public boolean isValid(CharSequence text) {
        return isValid(text, 0, length(text));
    }

    /**
     * Whether {@link #readAccept(CharSequence, int, int)} would answer an {@code Accept} value: no refusal is called,
     * no range is built, and no exception is made.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public boolean isValid(CharSequence text, int from, int to) {
        return scan(MediaTypeFormat.checked(text, from, to), from, to, true, null) == MediaType.PASSED;
    }

    /** As {@link #isValidMediaRange(CharSequence, int, int)}, of the whole of {@code text}. */
    public boolean isValidMediaRange(CharSequence text) {
        return isValidMediaRange(text, 0, length(text));
    }

    /**
     * Whether {@link #readMediaRange(CharSequence, int, int)} would answer a range: no refusal is called, no range is
     * built, and no exception is made.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public boolean isValidMediaRange(CharSequence text, int from, int to) {
        return scan(MediaTypeFormat.checked(text, from, to), from, to, false, null) == MediaType.PASSED;
    }

    /**
     * Appends {@code accept}'s canonical text to {@code sink}, {@link Accept#toString()}, which {@link #readAccept}
     * reads back to an equal value: each range's canonical text, in order, joined by {@code ", "}, and nothing for an
     * {@code Accept} of no range. Its length is judged as a read of it would judge it, without the text being made.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal#length} answers, handed the count and the bound
     *         and nothing of {@code accept}, by default an {@link AcceptConstraintException}, where the length of the
     *         text is one the options refuse
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, Accept accept) {
        Objects.requireNonNull(sink, "sink");
        long length = writtenLength(Objects.requireNonNull(accept, "accept"));
        Constraint broken = violated(length);
        if (broken != null) {
            throw writeRefusal.length(this, broken, length, bound(broken));
        }
        boolean first = true;
        for (MediaRange range : accept.ranges()) {
            range.write(first ? sink : sink.append(", "));
            first = false;
        }
    }

    /**
     * Appends {@code range}'s canonical text to {@code sink}, {@link MediaRange#toString()}, which
     * {@link #readMediaRange} reads back to an equal range. Its length is judged as {@link #write(StringBuilder,
     * Accept)} judges one.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal#length} answers, handed the count and the bound
     *         and nothing of {@code range}, by default an {@link AcceptConstraintException}, where the length of the
     *         text is one the options refuse
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, MediaRange range) {
        Objects.requireNonNull(sink, "sink");
        long length = Objects.requireNonNull(range, "range").writtenLength();
        Constraint broken = violated(length);
        if (broken != null) {
            throw writeRefusal.length(this, broken, length, bound(broken));
        }
        range.write(sink);
    }

    /**
     * Whether {@link #write(StringBuilder, String)} would write {@code text}: what {@link #isValid(CharSequence)}
     * answers, of any sequence. No refusal is called and no exception is made.
     *
     * @throws NullPointerException if {@code text} is null
     */
    public boolean isWritable(CharSequence text) {
        return isValid(text);
    }

    /**
     * Appends {@code text} to {@code sink} as given, where {@link #readString} reads it.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers where the read would refuse the text:
     *         handed the text with the reason and the index the read gives, or, for its length, the count and the bound
     *         and no text
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, String text) {
        Objects.requireNonNull(sink, "sink");
        long refused = scan(Objects.requireNonNull(text, "text"), 0, text.length(), true, null);
        if (refused != MediaType.PASSED) {
            // A count only now, for the refusal.
            throw refused == TOO_SHORT ? writeRefusal.length(this, Constraint.MIN_LENGTH, CodePoints.length(text),
                    minLength)
                    : refused == TOO_LONG ? writeRefusal.length(this, Constraint.MAX_LENGTH, CodePoints.length(text),
                    maxLength)
                    : writeRefusal.syntax(text, this, MediaRange.reason(refused), MediaRange.index(refused));
        }
        sink.append(text);
    }

    /**
     * Whether {@link #write(StringBuilder, Accept)} would write {@code accept}: the length of its canonical text,
     * counted and not made. No refusal is called and no exception is made.
     *
     * @throws NullPointerException if {@code accept} is null
     */
    public boolean isWritable(Accept accept) {
        return violated(writtenLength(Objects.requireNonNull(accept, "accept"))) == null;
    }

    /**
     * Whether {@link #write(StringBuilder, MediaRange)} would write {@code range}, as {@link #isWritable(Accept)}.
     *
     * @throws NullPointerException if {@code range} is null
     */
    public boolean isWritable(MediaRange range) {
        return violated(Objects.requireNonNull(range, "range").writtenLength()) == null;
    }

    /** The least length of a text, in code points, in force: as given, or 0 where it was not. */
    public long minLength() {
        return minLength;
    }

    /** The greatest length of a text, in code points, in force: as given, or 1,024 where it was not. */
    public long maxLength() {
        return maxLength;
    }

    /**
     * The largest {@code maxLength} the builder takes, in code points: 8,192, eight times the default. A
     * {@code MAX_LENGTH} refusal whose {@code bound()} is the format's {@code maxLengthCeiling()} cannot be moved by
     * raising the option.
     */
    public long maxLengthCeiling() {
        return GREATEST_MAX_LENGTH;
    }

    private static long writtenLength(Accept accept) {
        List<MediaRange> ranges = accept.ranges();
        long length = ranges.isEmpty() ? 0 : 2L * (ranges.size() - 1);
        for (MediaRange range : ranges) {
            length += range.writtenLength();
        }
        return length;
    }

    private Constraint violated(long length) {
        return length < minLength ? Constraint.MIN_LENGTH : length > maxLength ? Constraint.MAX_LENGTH : null;
    }

    private long bound(Constraint broken) {
        return broken == Constraint.MIN_LENGTH ? minLength : maxLength;
    }

    /**
     * The one read behind every form: {@link MediaType#PASSED} with {@code into} holding the ranges where it is not
     * null, {@link #TOO_SHORT} or {@link #TOO_LONG}, or a syntax refusal, whose reason and index {@link MediaRange}
     * decodes. {@code field} reads a list, and otherwise one range alone.
     */
    private long scan(CharSequence text, int from, int to, boolean field, List<MediaRange> into) {
        if (CodePoints.isShorterThan(text, from, to, minLength)) {
            return TOO_SHORT;
        }
        if (CodePoints.isLongerThan(text, from, to, maxLength)) {
            return TOO_LONG;
        }
        if (!field) {
            return MediaRange.read(text, from, to, into);
        }
        for (int start = FieldGrammar.listElementStart(text, from, to), end; start < to;
                start = FieldGrammar.listElementStart(text, end, to)) {
            end = FieldGrammar.listElementEnd(text, start, to);
            long refused = MediaRange.read(text, start, end, into);
            if (refused != MediaType.PASSED) {
                return refused;
            }
        }
        return MediaType.PASSED;
    }

    private RuntimeException read(long refused, CharSequence text, int from, int to) {
        return refused == TOO_SHORT ? readRefusal.length(text, from, to, this, Constraint.MIN_LENGTH,
                CodePoints.length(text, from, to), minLength)
                : refused == TOO_LONG ? readRefusal.length(text, from, to, this, Constraint.MAX_LENGTH,
                CodePoints.length(text, from, to), maxLength)
                : readRefusal.syntax(text, from, to, this, MediaRange.reason(refused), MediaRange.index(refused));
    }

    private static int length(CharSequence text) {
        return Objects.requireNonNull(text, "text").length();
    }

    /**
     * What a read of an {@link AcceptFormat} throws in place of a value it refuses: the format is built with one, and
     * throws what it answers. Each method is given the sequence and the range the read was given, the format that
     * refused, so that it can read the options back, and why it refused, and answers the exception to throw, which must
     * not be null. The sequence is the very one the read was given, the same reference, with the range, so a caller may
     * know its call by it. It is called only where a read refuses, and never by a {@code tryRead} or a check. The
     * sequence must not be retained past the call. No method has a default.
     */
    public interface ReadRefusal {

        /**
         * The exception for {@code [from, to)} of {@code text}, which is not an {@code Accept} value, or not a media
         * range where one is read alone.
         *
         * @param format the format that refused the text
         * @param reason what was wrong, as {@link AcceptSyntaxException#reason()} says it
         * @param index the index into {@code text}, not into the range, that {@code reason} names
         */
        RuntimeException syntax(CharSequence text, int from, int to, AcceptFormat format, Reason reason, int index);

        /**
         * The exception for {@code [from, to)} of {@code text}, whose length breaks {@code constraint}: it is judged
         * before anything else of the text.
         *
         * @param count the range's length in code points, counted only for the refusal
         * @param bound the format's {@code minLength} or {@code maxLength}, the one {@code constraint} names
         */
        RuntimeException length(CharSequence text, int from, int to, AcceptFormat format, Constraint constraint,
                long count, long bound);

        /**
         * The refusal a format reads with where it is given none: an {@link AcceptSyntaxException} or an
         * {@link AcceptConstraintException}, with what its method is given and nothing of the text.
         */
        static ReadRefusal throwing() {
            return ThrowingRefusals.ACCEPT_READ;
        }
    }

    /**
     * What a write of an {@link AcceptFormat} throws in place of what it refuses: the format is built with one, and
     * throws what it answers. A write refuses where the format's read would refuse the text it would write. It is
     * text-only, and never handed an {@link Accept} or a {@link MediaRange}: a write of a value is refused only for its
     * length, which is handed no text, since a field may be long, only the count and the bound; a write of a
     * {@code String} refused for its syntax is handed the caller's own text. Each method is handed the format that
     * refused. Each answers the exception to throw, which must not be null; the sink is then as it was. No method has a
     * default.
     */
    public interface WriteRefusal {

        /**
         * The exception for {@code text}, a {@code String} written as given, which the format's read refuses for
         * {@code reason} at {@code index}, an index into {@code text}. A write of a value never reaches it.
         */
        RuntimeException syntax(CharSequence text, AcceptFormat format, Reason reason, int index);

        /**
         * The exception for a text, as given or the canonical text of an {@code Accept} or a range, whose length
         * breaks {@code constraint}.
         *
         * @param count the text's length in code points: of a value, its canonical text's, counted and not made
         * @param bound the format's {@code minLength} or {@code maxLength}, the one {@code constraint} names
         */
        RuntimeException length(AcceptFormat format, Constraint constraint, long count, long bound);

        /**
         * The refusal a format writes with where it is given none: an {@link AcceptSyntaxException} or an
         * {@link AcceptConstraintException}, holding nothing of the value.
         */
        static WriteRefusal throwing() {
            return ThrowingRefusals.ACCEPT_WRITE;
        }
    }

    /**
     * The options of an {@link AcceptFormat} and its refusals, each at its default until given; one given twice is the
     * second.
     */
    public static final class Builder {

        private OptionalLong minLength = OptionalLong.empty();
        private OptionalLong maxLength = OptionalLong.empty();
        private ReadRefusal readRefusal = ReadRefusal.throwing();
        private WriteRefusal writeRefusal = WriteRefusal.throwing();

        private Builder() {
        }

        /** The greatest length of a text, in code points: 1,024 unless it is given, and 1 to 8,192. */
        public Builder maxLength(long maxLength) {
            this.maxLength = OptionalLong.of(maxLength);
            return this;
        }

        /** The least length of a text, in code points: 0 unless it is given, which is none. */
        public Builder minLength(long minLength) {
            this.minLength = OptionalLong.of(minLength);
            return this;
        }

        /** What a read throws in place of a value it refuses: {@link ReadRefusal#throwing()} until given. */
        public Builder readRefusal(ReadRefusal refusal) {
            readRefusal = Objects.requireNonNull(refusal, "refusal");
            return this;
        }

        /** What a write throws in place of a value it refuses: {@link WriteRefusal#throwing()} until given. */
        public Builder writeRefusal(WriteRefusal refusal) {
            writeRefusal = Objects.requireNonNull(refusal, "refusal");
            return this;
        }

        /**
         * The format of these options and refusals.
         *
         * @throws IllegalArgumentException naming the option, where {@code minLength} is negative, {@code maxLength} is
         *         less than 1 or greater than 8,192, or {@code minLength} is greater than {@code maxLength}, given or
         *         by default
         */
        public AcceptFormat build() {
            MediaTypeFormat.checkLengths(minLength.orElse(0), maxLength.orElse(DEFAULT_MAX_LENGTH), GREATEST_MAX_LENGTH);
            return new AcceptFormat(this);
        }
    }
}
