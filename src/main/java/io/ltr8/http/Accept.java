package io.ltr8.http;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The value of an {@code Accept} field (RFC 9110 §12.5.1): the media ranges a request prefers, each with its weight,
 * in the order the field gives them, as in <code>text/html, application/xml;q=0.9, *&#47;*;q=0.8</code>.
 *
 * <p><b>The text is the field's combined value.</b> A request may carry {@code Accept} on several field lines, and its
 * value is the lines' values in order, joined by commas (RFC 9110 §5.2, §5.3), so a caller with several lines joins
 * them with {@code ", "} and reads the one text. Read alone, the first line holds only part of what the request
 * prefers. A single line's value is itself a combined value of one line.
 *
 * <p><b>The list</b> is read by §5.6.1's rule for a recipient: elements separated by a comma with optional whitespace
 * around it, and empty elements, as in <code>"text/html, , *&#47;*"</code> or a trailing {@code ", "}, admitted and
 * counted for nothing, whitespace beside a comma among them. §5.5 has the parser of a field line exclude whitespace at
 * either end before it evaluates the value, so a value handed over has none, and this library refuses whitespace at
 * the ends of the text it is handed, beside no comma: the library's reading, not the letter of the RFC.
 *
 * <p><b>A field present and empty.</b> A text of no range at all, the empty text or {@code ","}, is an {@code Accept}
 * of no range, and {@link #ranges()} is empty: §12.5.1's grammar, {@code #( media-range [ weight ] )}, admits none.
 * Every media type's weight is then 0, by §12.4.3: "If no wildcard is present, values that are not explicitly
 * mentioned in the field are considered unacceptable." A caller that serves only where {@code weight(...) > 0}
 * answers such a request with 406 (Not Acceptable). §12.4.1 lets a server do that, or disregard the field: "the
 * origin server can either honor the header field by sending a 406 (Not Acceptable) response or disregard the header
 * field by treating the response as if it is not subject to content negotiation for that request header field." Which
 * is the caller's to choose, and an empty {@link #ranges()} tells it it has the case.
 *
 * <p><b>A request with no {@code Accept} field</b> has no preference (§12.4.1), which is not a value of this type: a
 * caller with no field reads every media type as acceptable, weight 1, and reads no text. An {@code Accept} of
 * <code>*&#47;*</code> gives every media type that weight.
 *
 * <p>{@link #weight(MediaType)} answers the one question §12.5.1 answers of a field: the weight it gives a media type.
 * Choosing what to send among what a server has is the caller's: it ranks its own representations by those weights.
 *
 * <p>{@link #parse}, {@link #tryParse} and {@link #isValid} are {@link AcceptParser#ANY}'s, and hold a text to 1,024
 * code points, a bound the RFC does not give; {@link #parser()} builds an {@link AcceptParser} with another. Text is any
 * {@link CharSequence}, read by index; it must not change during a call, and nothing retains it after the call.
 */
public final class Accept {

    private final List<MediaRange> ranges;

    Accept(List<MediaRange> ranges) {
        this.ranges = List.copyOf(ranges);
    }

    /**
     * The {@code Accept} value {@code text} spells, in 1,024 code points or fewer: {@link #parser()} sets another bound.
     *
     * @throws AcceptConstraintException if the text is longer than that, whether or not it is an {@code Accept} value
     * @throws AcceptSyntaxException if it is not an {@code Accept} value
     * @throws NullPointerException if {@code text} is null
     */
    public static Accept parse(CharSequence text) {
        return AcceptParser.ANY.parse(text);
    }

    /**
     * The {@code Accept} value {@code text} spells, or empty where {@link #parse} would refuse it.
     *
     * @throws NullPointerException if {@code text} is null
     */
    public static Optional<Accept> tryParse(CharSequence text) {
        return AcceptParser.ANY.tryParse(text);
    }

    /**
     * Whether {@link #parse} would return an {@code Accept} value.
     *
     * @throws NullPointerException if {@code text} is null
     */
    public static boolean isValid(CharSequence text) {
        return AcceptParser.ANY.isValid(text);
    }

    /** A builder of a parser of {@code Accept} values that holds a text to another length. */
    public static AcceptParser.Builder parser() {
        return new AcceptParser.Builder();
    }

    /** The media ranges, each with its weight, in the order the field gives them; empty elements are none of them. */
    public List<MediaRange> ranges() {
        return ranges;
    }

    /**
     * The weight this field gives {@code mediaType}, in thousandths from 0 to 1,000, by RFC 9110 §12.5.1: the weight
     * of the most specific range that {@link MediaRange#matches} it. {@code type/subtype} is more specific than
     * {@code type/*}, which is more specific than <code>*&#47;*</code>, and of two of one kind, the one with more
     * parameters; of two as specific, the first in the field. Where no range matches it the weight is 0, not
     * acceptable (§12.4.3), and so it is for every media type of an {@code Accept} of no range.
     *
     * @throws NullPointerException if {@code mediaType} is null
     */
    public int weight(MediaType mediaType) {
        Objects.requireNonNull(mediaType, "mediaType");
        MediaRange decides = null;
        for (MediaRange range : ranges) {
            if ((decides == null || range.precedes(decides)) && range.matches(mediaType)) {
                decides = range;
            }
        }
        return decides == null ? 0 : decides.weight();
    }

    /** Two values are equal when their ranges are, in the same order, however each was spelled. */
    @Override
    public boolean equals(Object other) {
        return other instanceof Accept that && ranges.equals(that.ranges);
    }

    @Override
    public int hashCode() {
        return ranges.hashCode();
    }

    /**
     * The canonical text: each range's, in order, joined by {@code ", "}; empty for an {@code Accept} of no range. RFC
     * 9110 §5.3 says, of a recipient that combines a field's lines into one, that they are "separated by a comma (",")
     * and optional whitespace" and "For consistency, use comma SP."; the ranges are joined so. A value is written
     * whatever its length, so the text may be longer than the field it was read from, and longer than the 1,024 code
     * points {@link #parse} reads: {@code a/b,a/b} writes {@code a/b, a/b}.
     */
    @Override
    public String toString() {
        StringBuilder text = new StringBuilder();
        for (MediaRange range : ranges) {
            range.write(text.isEmpty() ? text : text.append(", "));
        }
        return text.toString();
    }
}
