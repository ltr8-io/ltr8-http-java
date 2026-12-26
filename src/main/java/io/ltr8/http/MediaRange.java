package io.ltr8.http;

import io.ltr8.http.AcceptSyntaxException.Reason;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

/**
 * A media range of an {@code Accept} field (RFC 9110 §12.5.1), with the weight that follows it: <code>*&#47;*</code>,
 * every media type; {@code type/*}, every subtype of one type; or {@code type/subtype}, one media type; each with
 * parameters. It is a pattern over media types and not one, so {@link MediaType#parse} refuses it. A range is read as
 * an element of {@link Accept}, or alone by {@link #parse}, which reads exactly what an element is: the range and its
 * weight.
 *
 * <p>The type and subtype are RFC 6838 §4.2's {@code restricted-name}, as a media type's are, or {@code *}. The
 * parameters are read and compared as a media type's are: names without ASCII case, a quoted value equal to its token
 * form, only {@code charset}'s value folded, and a name repeated refused. A parameter named {@code q}, in any case and
 * wherever it stands among them, is the weight and no parameter of the range, as §12.5.1 has a recipient read it.
 *
 * <p>The weight is RFC 9110 §12.4.2's {@code qvalue} in thousandths: an {@code int} from 0 to 1,000, 1,000 where the
 * range has no {@code q}. Three decimal places are all a {@code qvalue} has, so the {@code int} holds each exactly, as
 * no {@code double} holds 0.001, and two weights compare as integers.
 *
 * <p>{@link #toString()} is the canonical text: the range as a media type's canonical text is written, then
 * {@code ;q=} and the weight where it is not 1, in the fewest digits.
 */
public final class MediaRange {

    /** The wildcard, held as the type or subtype of a range that has one. */
    private static final String ANY = "*";

    private static final Reason[] REASONS = Reason.values();

    private static final Map<String, String> NO_PARAMETERS = Collections.unmodifiableMap(new TreeMap<>());

    private final String type;
    private final String subtype;
    private final Map<String, String> parameters;
    private final int weight;

    private MediaRange(String type, String subtype, Map<String, String> parameters, int weight) {
        this.type = type;
        this.subtype = subtype;
        this.parameters = parameters == null || parameters.isEmpty() ? NO_PARAMETERS
                : Collections.unmodifiableMap(parameters);
        this.weight = weight;
    }

    /**
     * The media range and weight {@code text} spells, as one element of an {@code Accept} list is read, in 1,024 code
     * points or fewer: {@link AcceptParser#parseRange(CharSequence)} reads one to another bound. A caller that splits
     * a list itself reads each element by this and gets the answer {@link Accept#parse} gives of it.
     *
     * @throws AcceptConstraintException if the text is longer than that, whether or not it is a media range
     * @throws AcceptSyntaxException if it is not a media range, or its weight is not a {@code qvalue}
     * @throws NullPointerException if {@code text} is null
     */
    public static MediaRange parse(CharSequence text) {
        return AcceptParser.ANY.parseRange(text);
    }

    /**
     * The media range {@code text} spells, or empty where {@link #parse} would refuse it.
     *
     * @throws NullPointerException if {@code text} is null
     */
    public static Optional<MediaRange> tryParse(CharSequence text) {
        return AcceptParser.ANY.tryParseRange(text);
    }

    /**
     * Whether {@link #parse} would return a media range.
     *
     * @throws NullPointerException if {@code text} is null
     */
    public static boolean isValid(CharSequence text) {
        return AcceptParser.ANY.isValidRange(text);
    }

    /** The top-level type, lowercase, or {@code *} where the range is <code>*&#47;*</code>. */
    public String type() {
        return type;
    }

    /** The subtype, lowercase, or {@code *} where the range is {@code type/*} or <code>*&#47;*</code>. */
    public String subtype() {
        return subtype;
    }

    /** The parameters but the weight, names lowercase and sorted, values as read, {@code charset}'s folded. */
    public Map<String, String> parameters() {
        return parameters;
    }

    /** The weight, in thousandths: 0 to 1,000, 0 not acceptable, 1,000 where the range has no {@code q}. */
    public int weight() {
        return weight;
    }

    /**
     * Whether {@code mediaType} is one this range covers: its type is the range's or the range's is {@code *}, its
     * subtype is the range's or the range's is {@code *}, and it has each of the range's parameters with the same
     * value, as {@link MediaType#equals} compares one. It may have others. The weight plays no part.
     *
     * @throws NullPointerException if {@code mediaType} is null
     */
    public boolean matches(MediaType mediaType) {
        Objects.requireNonNull(mediaType, "mediaType");
        if (!ANY.equals(type) && !type.equals(mediaType.type())
                || !ANY.equals(subtype) && !subtype.equals(mediaType.subtype())) {
            return false;
        }
        Map<String, String> of = mediaType.parameters();
        for (Map.Entry<String, String> parameter : parameters.entrySet()) {
            if (!parameter.getValue().equals(of.get(parameter.getKey()))) {
                return false;
            }
        }
        return true;
    }

    /**
     * Whether this range is more specific than {@code other}, so that where both match a media type its weight is
     * the one §12.5.1 gives: {@code type/subtype} over {@code type/*} over <code>*&#47;*</code>, and of two of one
     * kind, the one with more parameters. Of two equally specific, neither precedes, and {@link Accept#weight} takes
     * the first in the field.
     */
    boolean precedes(MediaRange other) {
        int kind = kind();
        int otherKind = other.kind();
        return kind != otherKind ? kind > otherKind : parameters.size() > other.parameters.size();
    }

    private int kind() {
        return ANY.equals(type) ? 0 : ANY.equals(subtype) ? 1 : 2;
    }

    /** Two ranges are equal when type, subtype, parameter map and weight are, however each was spelled. */
    @Override
    public boolean equals(Object other) {
        return other instanceof MediaRange that && type.equals(that.type) && subtype.equals(that.subtype)
                && parameters.equals(that.parameters) && weight == that.weight;
    }

    @Override
    public int hashCode() {
        return Objects.hash(type, subtype, parameters, weight);
    }

    /** The canonical text. */
    @Override
    public String toString() {
        return write(new StringBuilder()).toString();
    }

    /** The length of {@link #write}'s text, in code points, which are its UTF-16 units: a range holds only ASCII. */
    long writtenLength() {
        long length = type.length() + 1L + subtype.length() + MediaTypeFormat.parametersLength(parameters);
        return weight == QualityValue.ONE ? length : length + 3 + QualityValue.writtenLength(weight);
    }

    StringBuilder write(StringBuilder text) {
        MediaType.appendParameters(text.append(type).append('/').append(subtype), parameters);
        return weight == QualityValue.ONE ? text : QualityValue.write(text.append(";q="), weight);
    }

    /**
     * Reads the media range and weight over {@code [from, to)}, an element of an {@code Accept} list, adding it to
     * {@code into} where that is not null, and building nothing where it is, and answers {@link MediaType#PASSED} or
     * the refusal, whose {@link #reason} and {@link #index} are within. The range is judged as a media type is, in
     * the same order and by the same code, with {@code *} admitted where the range's grammar admits it, and its weight
     * last.
     */
    static long read(CharSequence text, int from, int to, List<MediaRange> into) {
        int slash = MediaType.slash(text, from, to);
        if (slash == to) {
            return refused(Reason.NO_SLASH, from);
        }
        int subtypeEnd = MediaType.subtypeEnd(text, slash + 1, to);
        boolean anySubtype = MediaTypeParser.isStar(text, slash + 1, subtypeEnd);
        // A star type stands only before a star subtype: */html is no range, and its '*' is no type's character.
        boolean anyType = anySubtype && MediaTypeParser.isStar(text, from, slash);
        if (!anyType) {
            if (!MediaType.isNameLength(text, from, slash)) {
                return refused(Reason.TYPE_LENGTH, from);
            }
            int refused = MediaType.nameCharacterRefused(text, from, slash);
            if (refused >= 0) {
                return refused(Reason.TYPE_CHARACTER, refused);
            }
        }
        if (!anySubtype) {
            if (!MediaType.isNameLength(text, slash + 1, subtypeEnd)) {
                return refused(Reason.SUBTYPE_LENGTH, slash + 1);
            }
            int refused = MediaType.nameCharacterRefused(text, slash + 1, subtypeEnd);
            if (refused >= 0) {
                return refused(Reason.SUBTYPE_CHARACTER, refused);
            }
        }
        Map<String, String> parameters = null;
        int weight = QualityValue.ONE;
        if (MediaType.hasParameters(text, subtypeEnd, to)) {
            parameters = into == null ? null : new TreeMap<>();
            int[] weightAt = {-1, -1};
            long read = MediaType.parameters(text, to, subtypeEnd, parameters, weightAt);
            if (read != MediaType.PASSED) {
                return refused(reason(MediaType.reason(read)), MediaType.index(read));
            }
            if (weightAt[0] >= 0) {
                weight = QualityValue.read(text, weightAt[0], weightAt[1]);
                if (weight < 0) {
                    return refused(Reason.WEIGHT, ~weight);
                }
            }
        } else {
            // Only separators: the media type's reading judges their whitespace, and holds no map for them.
            long read = MediaType.parameters(text, to, subtypeEnd, null);
            if (read != MediaType.PASSED) {
                return refused(reason(MediaType.reason(read)), MediaType.index(read));
            }
        }
        if (into == null) {
            return MediaType.PASSED;
        }
        into.add(new MediaRange(anyType ? ANY : MediaType.fold(text, from, slash),
                anySubtype ? ANY : MediaType.fold(text, slash + 1, subtypeEnd), parameters, weight));
        return MediaType.PASSED;
    }

    /** The reason of a media range for the media type's refusal of its parameters, which reads them. */
    private static Reason reason(MediaTypeSyntaxException.Reason reason) {
        return switch (reason) {
            case TRAILING_WHITESPACE -> Reason.TRAILING_WHITESPACE;
            case SEPARATOR -> Reason.SEPARATOR;
            case PARAMETER_NAME -> Reason.PARAMETER_NAME;
            case UNCLOSED_QUOTE -> Reason.UNCLOSED_QUOTE;
            case QUOTED_PAIR -> Reason.QUOTED_PAIR;
            case QUOTED_CHARACTER -> Reason.QUOTED_CHARACTER;
            case NO_VALUE -> Reason.NO_VALUE;
            case DUPLICATE_PARAMETER -> Reason.DUPLICATE_PARAMETER;
            case NO_SLASH, MEDIA_RANGE, TYPE_LENGTH, TYPE_CHARACTER, SUBTYPE_LENGTH, SUBTYPE_CHARACTER ->
                    throw new AssertionError(reason + " is no refusal of parameters");
        };
    }

    private static long refused(Reason reason, int index) {
        return ~((long) reason.ordinal() << 32 | index);
    }

    /** The reason of the refusal {@link #read} answered. */
    static Reason reason(long refused) {
        return REASONS[(int) (~refused >>> 32)];
    }

    /** The index of the refusal {@link #read} answered. */
    static int index(long refused) {
        return (int) ~refused;
    }
}
