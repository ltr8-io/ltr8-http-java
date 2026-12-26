package io.ltr8.http;

import io.ltr8.http.MediaTypeSyntaxException.Reason;
import io.ltr8.unicode.units.CodePoints;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * A media type (RFC 6838) with its parameters (RFC 9110 §8.3.1): {@code text/html;charset=utf-8}. The value is the
 * type, the subtype and a map of parameters, so every spelling of one is one value.
 *
 * <p><b>Equality is the RFCs'.</b> The type, subtype and parameter names compare without ASCII case; parameters are a
 * map, so their order carries no meaning and a repeated name is refused; a quoted value equals its token form. A
 * parameter value keeps its case, except {@code charset}'s, which folds (RFC 9110 §8.3.2) -- and only
 * {@code charset}'s, a closed list, since which other registrations fold their values is the registry's to say and
 * not a rule a processor can hold.
 *
 * <p><b>The grammar.</b> The type and subtype are RFC 6838 §4.2's {@code restricted-name}: at most 127 characters,
 * the first a letter or digit. Parameters are RFC 9110's: {@code ;} with optional whitespace around it, a token name,
 * {@code =}, and a token or quoted-string value, read and written by {@link FieldGrammar}'s rules. Nothing beyond
 * US-ASCII. A media range ({@code text/*}) is {@code Accept}'s syntax for a pattern over media types, and not one.
 *
 * <p>{@link #toString()} is the canonical text: lowercase names, the {@code charset} value folded, parameters sorted
 * by name with each value a token where it is one and a quoted-string otherwise, joined by {@code ;} with no
 * whitespace.
 *
 * <p>{@link #parse}, {@link #tryParse} and {@link #isValid} are {@link MediaTypeParser#ANY}'s, and hold a text to 1,024
 * code points, a bound the RFCs do not give. {@link #parser()} builds a {@link MediaTypeParser}, which may hold it to
 * another, may also refuse a media type its options do not admit, and is built with the caller's functions for what a
 * parse builds. A value is written whatever the length of its text.
 *
 * <p>Text is any {@link CharSequence}, read by index and copied only into the strings of the value built. It must
 * not change during a call, and nothing retains it after the call returns.
 */
public final class MediaType {

    /** RFC 6838 §4.2's longest {@code restricted-name}. */
    private static final int MAX_NAME = 127;

    /** What {@link #parameters} answers where it refuses nothing; what it answers of a refusal is negative. */
    static final long PASSED = 0;

    private static final Reason[] REASONS = Reason.values();

    /** The parameters of every media type with none: never written to, so one map serves them all. */
    private static final Map<String, String> NO_PARAMETERS = Collections.unmodifiableMap(new TreeMap<>());

    /** The one parameter name whose value folds, held so that a parse that reads it copies nothing for the name. */
    private static final String CHARSET = "charset";

    /** The parameter name that is a media range's weight, and no parameter of the range. */
    private static final String WEIGHT = "q";

    private final String type;
    private final String subtype;
    private final Map<String, String> parameters;

    private MediaType(String type, String subtype, Map<String, String> parameters) {
        this.type = type;
        this.subtype = subtype;
        this.parameters = parameters.isEmpty() ? NO_PARAMETERS : Collections.unmodifiableMap(parameters);
    }

    /**
     * The media type {@code text} spells, in 1,024 code points or fewer: {@link #parser()} sets another bound.
     *
     * @throws MediaTypeConstraintException if the text is longer than that, whether or not it is a media type
     * @throws MediaTypeSyntaxException if it is not a media type
     * @throws NullPointerException if {@code text} is null
     */
    public static MediaType parse(CharSequence text) {
        return MediaTypeParser.ANY.parse(text);
    }

    /** The media type {@code text} spells, or empty where {@link #parse} would refuse it. */
    public static Optional<MediaType> tryParse(CharSequence text) {
        return MediaTypeParser.ANY.tryParse(text);
    }

    /** Whether {@link #parse} would return a media type. */
    public static boolean isValid(CharSequence text) {
        return MediaTypeParser.ANY.isValid(text);
    }

    /**
     * A builder of a parser of media types that may hold a text to another length, or refuse parameters, or a type or
     * suffix not listed, and may make another value or answer a refusal otherwise
     * ({@link MediaTypeParser.Builder#reading}). Unless it is told otherwise, its parser makes a value with
     * {@link #of(CharSequence, int, int, int, int)} and refuses with {@link MediaTypeRefusal#throwing()}.
     */
    public static MediaTypeParser.Builder<MediaType> parser() {
        return new MediaTypeParser.Builder<>(MediaType::of, MediaTypeRefusal.throwing());
    }

    /**
     * The media type {@code text} spells over {@code [from, to)}, whose type is {@code [from, slash)}, subtype
     * {@code [slash + 1, subtypeEnd)} and parameters {@code [subtypeEnd, to)}: the {@link MediaTypeValue} of a parser
     * built without {@link MediaTypeParser.Builder#reading}. Each component is judged again as it is read,
     * so that no arguments a parse would not give make a media type.
     *
     * @throws IllegalArgumentException if those are not the components of a media type
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public static MediaType of(CharSequence text, int from, int to, int slash, int subtypeEnd) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length());
        if (slash < from || subtypeEnd <= slash || subtypeEnd > to || charAt(text, slash) != '/'
                || !isRestrictedName(text, from, slash) || !isRestrictedName(text, slash + 1, subtypeEnd)
                || subtypeEnd < to && subtypeEnd(text, subtypeEnd, to) != subtypeEnd) {
            throw new IllegalArgumentException("the text over [" + from + ", " + to + ") has no type over [" + from
                    + ", " + slash + ") and subtype over [" + (slash + 1) + ", " + subtypeEnd + ")");
        }
        Map<String, String> parameters = hasParameters(text, subtypeEnd, to) ? new TreeMap<>() : null;
        long read = parameters(text, to, subtypeEnd, parameters);
        if (read != PASSED) {
            throw new IllegalArgumentException("at index " + index(read) + ", the parameters of the text over [" + from
                    + ", " + to + ") are not a media type's: the text "
                    + MediaTypeSyntaxException.detail(text, from, to, reason(read), index(read)));
        }
        return new MediaType(fold(text, from, slash), fold(text, slash + 1, subtypeEnd),
                parameters == null ? NO_PARAMETERS : parameters);
    }

    /** The top-level type, lowercase: {@code text} in {@code text/html}. */
    public String type() {
        return type;
    }

    /** The subtype, lowercase: {@code ld+json} in {@code application/ld+json}. */
    public String subtype() {
        return subtype;
    }

    /** RFC 6839's structured suffix, the subtype's text after its last {@code +}: {@code json} in {@code ld+json}. */
    public Optional<String> suffix() {
        int plus = subtype.lastIndexOf('+');
        return plus < 0 ? Optional.empty() : Optional.of(subtype.substring(plus + 1));
    }

    /** The parameters, names lowercase and sorted, values as read, {@code charset}'s folded. */
    public Map<String, String> parameters() {
        return parameters;
    }

    /** Two media types are equal when type, subtype and parameter map are, however each was spelled. */
    @Override
    public boolean equals(Object other) {
        return other instanceof MediaType that && type.equals(that.type) && subtype.equals(that.subtype)
                && parameters.equals(that.parameters);
    }

    @Override
    public int hashCode() {
        return Objects.hash(type, subtype, parameters);
    }

    /** The canonical text. */
    @Override
    public String toString() {
        return appendParameters(new StringBuilder(type).append('/').append(subtype), parameters).toString();
    }

    /**
     * Writes {@code parameters} as the canonical text does, each as {@code ;name=value}, the value a token where it is
     * one and a quoted-string otherwise: a media range's text writes its parameters as a media type's.
     */
    static StringBuilder appendParameters(StringBuilder text, Map<String, String> parameters) {
        if (!parameters.isEmpty()) {
            parameters.forEach((name, value) -> FieldGrammar.appendTokenOrQuoted(text.append(';').append(name)
                    .append('='), value));
        }
        return text;
    }

    /**
     * Whether {@code name} is RFC 6838 §4.2's {@code restricted-name}: 1 to 127 characters, the first an ASCII letter
     * or digit and each other a letter, a digit or one of {@code ! # $ & - ^ _ . +}. A type and a subtype are each
     * one, and so is a structured syntax suffix, which {@link MediaTypeParser.Builder#suffixes} also requires to hold
     * no {@code +}.
     *
     * @throws NullPointerException if {@code name} is null
     */
    public static boolean isRestrictedName(CharSequence name) {
        return isRestrictedName(name, 0, name.length());
    }

    private static boolean isRestrictedName(CharSequence text, int from, int to) {
        return isNameLength(text, from, to) && nameCharacterRefused(text, from, to) < 0;
    }

    /**
     * Whether the name over {@code [from, to)} is 1 to 127 code points long. A name of up to 127 UTF-16 units, every
     * name a parse accepts, is judged by its units alone, with no call made.
     */
    static boolean isNameLength(CharSequence text, int from, int to) {
        int length = to - from;
        return length >= 1 && (length <= MAX_NAME || !CodePoints.isLongerThan(text, from, to, MAX_NAME));
    }

    /** The first character of the name over {@code [from, to)}, not empty, that may not stand where it does, or -1. */
    static int nameCharacterRefused(CharSequence text, int from, int to) {
        if (!isAlphaNum(charAt(text, from))) {
            return from;
        }
        for (int i = from + 1; i < to; i++) {
            if (!isRestrictedNameChar(charAt(text, i))) {
                return i;
            }
        }
        return -1;
    }

    /**
     * The character at {@code i}, as every read of one asks for it. A {@code String} is asked as one, so that its reads
     * stay direct in a program that passes other sequences too, where {@code text.charAt} is an interface call.
     */
    static char charAt(CharSequence text, int i) {
        return text instanceof String string ? string.charAt(i) : text.charAt(i);
    }

    /** The first {@code /} of {@code [from, to)}, or {@code to}. */
    static int slash(CharSequence text, int from, int to) {
        int i = from;
        while (i < to && charAt(text, i) != '/') {
            i++;
        }
        return i;
    }

    /** Where the subtype beginning at {@code i} ends: the first {@code ;}, space or tab, or {@code to}. */
    static int subtypeEnd(CharSequence text, int i, int to) {
        while (i < to && charAt(text, i) != ';' && !FieldGrammar.isOwsChar(charAt(text, i))) {
            i++;
        }
        return i;
    }

    /** Whether the parameters a parse admitted over {@code [i, to)} are any: there may be only separators. */
    static boolean hasParameters(CharSequence text, int i, int to) {
        for (; i < to; i++) {
            char c = charAt(text, i);
            if (c != ';' && !FieldGrammar.isOwsChar(c)) {
                return true;
            }
        }
        return false;
    }

    private static long refused(Reason reason, int index) {
        return ~((long) reason.ordinal() << 32 | index);
    }

    /** The reason of the refusal {@link #parameters} answered. */
    static Reason reason(long refused) {
        return REASONS[(int) (~refused >>> 32)];
    }

    /** The index of the refusal {@link #parameters} answered. */
    static int index(long refused) {
        return (int) ~refused;
    }

    /**
     * Reads the parameters over {@code [i, to)} of {@code text}, putting each into {@code into} where it is not null,
     * and answers the first refusal, whose {@link #reason} and {@link #index} are within, or {@link #PASSED} where
     * there is none. Read with no map, it allocates nothing for the first parameter, and from the second holds the
     * names read so that a repeat is found without reading them again.
     */
    static long parameters(CharSequence text, int to, int i, Map<String, String> into) {
        return parameters(text, to, i, into, null);
    }

    /**
     * {@link #parameters(CharSequence, int, int, Map)}, but that where {@code weight} is not null, with a map or
     * none, a parameter named {@code q} in any case is a media range's weight (RFC 9110 §12.5.1): it is put not into
     * {@code into} but into {@code weight}, its value's start at 0 and end at 1, as
     * written, quotes and all, and a second one is a {@link Reason#DUPLICATE_PARAMETER}. {@code weight[0]} is -1 where
     * none has been read. Its value is judged by the caller, which knows the grammar of a {@code qvalue}.
     */
    static long parameters(CharSequence text, int to, int i, Map<String, String> into, int[] weight) {
        int first = -1;
        Set<String> names = null;
        while (i < to) {
            int whitespace = i;
            i = skipWhitespace(text, i, to);
            if (i == to) {
                return refused(Reason.TRAILING_WHITESPACE, whitespace);
            }
            if (charAt(text, i) != ';') {
                return refused(Reason.SEPARATOR, i);
            }
            i = skipWhitespace(text, i + 1, to);
            if (i == to || charAt(text, i) == ';') {
                continue;
            }
            int nameStart = i;
            int nameEnd = tokenEnd(text, i, to);
            if (nameEnd == nameStart || nameEnd == to || charAt(text, nameEnd) != '=') {
                return refused(Reason.PARAMETER_NAME, nameEnd);
            }
            int valueStart = nameEnd + 1;
            int valueEnd;
            boolean quoted = valueStart < to && charAt(text, valueStart) == '"';
            boolean escaped = false;
            if (quoted) {
                long read = FieldGrammar.quotedEnd(text, valueStart, to);
                if (read < 0) {
                    return refused(switch (FieldGrammar.reason(read)) {
                        case UNCLOSED_QUOTE -> Reason.UNCLOSED_QUOTE;
                        case QUOTED_PAIR -> Reason.QUOTED_PAIR;
                        default -> Reason.QUOTED_CHARACTER;
                    }, FieldGrammar.index(read));
                }
                escaped = (read & FieldGrammar.ESCAPED) != 0;
                valueEnd = (int) read;
            } else {
                valueEnd = tokenEnd(text, valueStart, to);
                if (valueEnd == valueStart) {
                    return refused(Reason.NO_VALUE, valueStart);
                }
            }
            i = valueEnd;
            boolean repeated;
            if (weight != null && MediaTypeParser.isFolded(text, nameStart, nameEnd, WEIGHT)) {
                repeated = weight[0] >= 0;
                weight[0] = valueStart;
                weight[1] = valueEnd;
            } else if (into != null) {
                boolean charset = MediaTypeParser.isFolded(text, nameStart, nameEnd, CHARSET);
                String value = !quoted ? text.subSequence(valueStart, valueEnd).toString()
                        : escaped ? FieldGrammar.unquoted(text, valueStart + 1, valueEnd - 1)
                        : text.subSequence(valueStart + 1, valueEnd - 1).toString();
                repeated = into.putIfAbsent(charset ? CHARSET : fold(text, nameStart, nameEnd),
                        charset ? value.toLowerCase(Locale.ROOT) : value) != null;
            } else if (first < 0) {
                first = nameStart;
                repeated = false;
            } else {
                if (names == null) {
                    names = new HashSet<>();
                    names.add(fold(text, first, tokenEnd(text, first, to)));
                }
                repeated = !names.add(fold(text, nameStart, nameEnd));
            }
            if (repeated) {
                return refused(Reason.DUPLICATE_PARAMETER, nameStart);
            }
        }
        return PASSED;
    }

    /**
     * The text over {@code [from, to)} in lowercase: a name, which is ASCII. A name with a capital is copied twice, and
     * the copy {@code toLowerCase} folds is dropped: folding in an array instead drops less, and was measured to make
     * a parse of {@code Application/JSON} half as slow again.
     */
    static String fold(CharSequence text, int from, int to) {
        return text.subSequence(from, to).toString().toLowerCase(Locale.ROOT);
    }

    /** Where the run of token characters beginning at {@code i} ends: {@link FieldGrammar#tokenEnd}, unchecked. */
    static int tokenEnd(CharSequence text, int i, int to) {
        return FieldGrammar.scanToken(text, i, to);
    }

    /** Where the run of token characters ending at {@code end} begins: {@link FieldGrammar#tokenStart}, unchecked. */
    static int tokenStart(CharSequence text, int from, int end) {
        return FieldGrammar.scanTokenBack(text, from, end);
    }

    private static boolean isRestrictedNameChar(char c) {
        return isAlphaNum(c) || "!#$&-^_.+".indexOf(c) >= 0;
    }

    /** Where the {@code OWS} beginning at {@code i} ends: {@link FieldGrammar#owsEnd}, unchecked. */
    static int skipWhitespace(CharSequence text, int i, int to) {
        return FieldGrammar.scanOws(text, i, to);
    }

    private static boolean isAlphaNum(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9');
    }

    /** RFC 9110 §5.6.4's {@code qdtext}, as {@link FieldGrammar} reads it. */
    static boolean isQdtext(char c) {
        return FieldGrammar.isQdtext(c);
    }

    /** What a {@code quoted-pair} may escape, as {@link FieldGrammar} reads it. */
    static boolean isQuotedPairChar(char c) {
        return FieldGrammar.isQuotedPairChar(c);
    }
}
