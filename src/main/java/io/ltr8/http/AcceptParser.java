package io.ltr8.http;

import io.ltr8.http.AcceptConstraintException.Constraint;
import io.ltr8.unicode.units.CodePoints;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Reads the value of an {@code Accept} field as {@link Accept#parse} does, and one media range as
 * {@link MediaRange#parse} does, holding the text to the length its options set: from {@link Accept#parser()}.
 * Immutable, and safe to share between threads.
 *
 * <p>The length of a text, in code points, is judged before anything else of it, by {@code minLength} and
 * {@code maxLength}, which is 1,024 unless it is set and 8,192 at most. A text of a length they refuse may be no
 * {@code Accept} value. A range of a text is held to its own length, and a lone surrogate counts one. The bound on the
 * length bounds the number of elements, empty ones included, so no option counts them.
 */
public final class AcceptParser {

    /** The parser {@link Accept#parse} reads with: no option set. */
    public static final AcceptParser ANY = Accept.parser().build();

    /**
     * 1,024 code points hold the longest values in common use, a browser's of several hundred among them, and a media
     * type's own default; 8,192 is eight times it, and the length a server commonly holds a whole field line to.
     */
    static final int DEFAULT_MAX_LENGTH = 1_024;
    static final int GREATEST_MAX_LENGTH = 8 * DEFAULT_MAX_LENGTH;

    /** What {@link #read} answers of a text too short or too long: positive, where a syntax refusal is negative. */
    private static final long TOO_SHORT = 1;
    private static final long TOO_LONG = 2;

    private final int minLength;
    private final int maxLength;

    private AcceptParser(Builder builder) {
        this.minLength = builder.minLength;
        this.maxLength = builder.maxLength;
    }

    /**
     * The {@code Accept} value {@code text} spells.
     *
     * @throws AcceptConstraintException if its length is one the options refuse, whether or not it is an
     *         {@code Accept} value
     * @throws AcceptSyntaxException if it is not an {@code Accept} value
     * @throws NullPointerException if {@code text} is null
     */
    public Accept parse(CharSequence text) {
        return parse(text, 0, Objects.requireNonNull(text, "text").length());
    }

    /**
     * {@link #parse(CharSequence)} of the text {@code text} holds over {@code [from, to)}. An index of a refusal counts
     * from the start of {@code text}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public Accept parse(CharSequence text, int from, int to) {
        List<MediaRange> ranges = new ArrayList<>();
        long refused = read(text, from, to, ranges);
        if (refused == MediaType.PASSED) {
            return new Accept(ranges);
        }
        throw refusal(refused);
    }

    /**
     * The {@code Accept} value {@code text} spells, or empty where {@link #parse(CharSequence)} would refuse it.
     *
     * @throws NullPointerException if {@code text} is null
     */
    public Optional<Accept> tryParse(CharSequence text) {
        List<MediaRange> ranges = new ArrayList<>();
        return read(text, 0, Objects.requireNonNull(text, "text").length(), ranges) == MediaType.PASSED
                ? Optional.of(new Accept(ranges)) : Optional.empty();
    }

    /**
     * Whether {@link #parse(CharSequence)} would return an {@code Accept} value.
     *
     * @throws NullPointerException if {@code text} is null
     */
    public boolean isValid(CharSequence text) {
        return read(text, 0, Objects.requireNonNull(text, "text").length(), new ArrayList<>()) == MediaType.PASSED;
    }

    /**
     * The media range and weight {@code text} spells: one element of an {@code Accept} list, read by the same code as
     * each element {@link #parse(CharSequence)} reads, held to this parser's {@code minLength} and {@code maxLength}.
     * It answers as a list read answers of that element, with the same reasons; the text holds no comma outside a
     * quoted-string, and whitespace at either end is refused, as a field's read refuses it at the ends of the value it
     * is handed. The empty text is no range, {@code NO_SLASH} at 0.
     *
     * @throws AcceptConstraintException if its length is one the options refuse, whether or not it is a media range
     * @throws AcceptSyntaxException if it is not a media range, or its weight is not a {@code qvalue}
     * @throws NullPointerException if {@code text} is null
     */
    public MediaRange parseRange(CharSequence text) {
        return parseRange(text, 0, Objects.requireNonNull(text, "text").length());
    }

    /**
     * {@link #parseRange(CharSequence)} of the text {@code text} holds over {@code [from, to)}. An index of a refusal
     * counts from the start of {@code text}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public MediaRange parseRange(CharSequence text, int from, int to) {
        List<MediaRange> range = new ArrayList<>(1);
        long refused = readRange(text, from, to, range);
        if (refused == MediaType.PASSED) {
            return range.get(0);
        }
        throw refusal(refused);
    }

    /**
     * The media range {@code text} spells, or empty where {@link #parseRange(CharSequence)} would refuse it.
     *
     * @throws NullPointerException if {@code text} is null
     */
    public Optional<MediaRange> tryParseRange(CharSequence text) {
        return tryParseRange(text, 0, Objects.requireNonNull(text, "text").length());
    }

    /**
     * The media range {@code text} spells over {@code [from, to)}, or empty where
     * {@link #parseRange(CharSequence, int, int)} would refuse it: with {@link FieldGrammar#listElementStart} and
     * {@link FieldGrammar#listElementEnd}, the read of each element of a list a caller splits itself.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public Optional<MediaRange> tryParseRange(CharSequence text, int from, int to) {
        List<MediaRange> range = new ArrayList<>(1);
        return readRange(text, from, to, range) == MediaType.PASSED ? Optional.of(range.get(0)) : Optional.empty();
    }

    /**
     * Whether {@link #parseRange(CharSequence)} would return a media range.
     *
     * @throws NullPointerException if {@code text} is null
     */
    public boolean isValidRange(CharSequence text) {
        return readRange(text, 0, Objects.requireNonNull(text, "text").length(), new ArrayList<>(1))
                == MediaType.PASSED;
    }

    /** The least length of a text, in code points. */
    public int minLength() {
        return minLength;
    }

    /** The greatest length of a text, in code points. */
    public int maxLength() {
        return maxLength;
    }

    /**
     * The one read behind every form of a list: {@link MediaType#PASSED} with {@code into} holding the ranges,
     * {@link #TOO_SHORT} or {@link #TOO_LONG}, or a syntax refusal, whose reason and index {@link MediaRange} decodes.
     */
    private long read(CharSequence text, int from, int to, List<MediaRange> into) {
        long length = length(text, from, to);
        if (length != MediaType.PASSED) {
            return length;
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

    /** The one read behind every form of a range alone: the element's read, after the length. */
    private long readRange(CharSequence text, int from, int to, List<MediaRange> into) {
        long length = length(text, from, to);
        return length != MediaType.PASSED ? length : MediaRange.read(text, from, to, into);
    }

    private long length(CharSequence text, int from, int to) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length());
        if (CodePoints.isShorterThan(text, from, to, minLength)) {
            return TOO_SHORT;
        }
        if (CodePoints.isLongerThan(text, from, to, maxLength)) {
            return TOO_LONG;
        }
        return MediaType.PASSED;
    }

    private AcceptParserException refusal(long refused) {
        if (refused == TOO_SHORT) {
            return new AcceptConstraintException(Constraint.MIN_LENGTH, minLength);
        }
        if (refused == TOO_LONG) {
            return new AcceptConstraintException(Constraint.MAX_LENGTH, maxLength);
        }
        return new AcceptSyntaxException(MediaRange.reason(refused), MediaRange.index(refused));
    }

    /**
     * The options of an {@link AcceptParser}, each at its default until given; one given twice is the second.
     */
    public static final class Builder {

        private int minLength;
        private int maxLength = DEFAULT_MAX_LENGTH;

        Builder() {
        }

        /** The greatest length of a text, in code points: 1,024 unless it is given, and 1 to 8,192. */
        public Builder maxLength(int maxLength) {
            this.maxLength = maxLength;
            return this;
        }

        /** The least length of a text, in code points: 0 unless it is given, which is none. */
        public Builder minLength(int minLength) {
            this.minLength = minLength;
            return this;
        }

        /**
         * The parser of these options.
         *
         * @throws IllegalArgumentException naming the option, where {@code minLength} is negative, {@code maxLength} is
         *         less than 1 or greater than 8,192, or {@code minLength} is greater than {@code maxLength}, given or
         *         by default
         */
        public AcceptParser build() {
            if (minLength < 0) {
                throw new IllegalArgumentException("minLength is negative: " + minLength);
            }
            if (maxLength < 1 || maxLength > GREATEST_MAX_LENGTH) {
                throw new IllegalArgumentException("maxLength is " + maxLength + ", and is from 1 to "
                        + GREATEST_MAX_LENGTH);
            }
            if (minLength > maxLength) {
                throw new IllegalArgumentException("minLength, " + minLength + ", is greater than maxLength, "
                        + maxLength);
            }
            return new AcceptParser(this);
        }
    }
}
