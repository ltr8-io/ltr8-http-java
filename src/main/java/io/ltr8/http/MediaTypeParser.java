package io.ltr8.http;

import io.ltr8.http.MediaTypeConstraintException.Constraint;
import io.ltr8.http.MediaTypeSyntaxException.Reason;
import io.ltr8.unicode.units.Quote;
import io.ltr8.unicode.units.CodePoints;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Reads a media type as {@link MediaType#parse} does, judges it against the options, and answers with the value
 * function and the refusal it was built with: from {@link MediaType#parser()}. Immutable, and safe to share between
 * threads where those two functions are.
 *
 * <p>The length of a text, in code points, is judged before anything else of it, by {@code minLength} and
 * {@code maxLength}, which is 1,024 unless it is set. A text of a length they refuse may be no media type. A range is
 * held to its own length, and a lone surrogate counts one.
 *
 * <p>A media type is then judged in the order {@link Constraint} declares: it must have no parameters where
 * {@code allowParameters} is false; its type must be one of {@code types} where that list is not empty; and its
 * subtype must be, or end {@code +} and, one of {@code suffixes} where that list is not empty. A name is compared
 * without ASCII case, as RFC 6838 §4.2 compares one.
 *
 * <p>The caller decides what a parse builds, once, on the builder: {@link Builder#reading} takes the function that
 * makes the value and the one that answers a refusal, and a parser built without it makes the value with
 * {@code MediaType::of} and refuses with {@link MediaTypeRefusal#throwing()}. {@link #parse} answers through the two;
 * {@link #tryParse} makes its value with the value function and answers a refusal itself; {@link #isValid} and
 * {@link #violation} consult neither: they state what the options admit.
 *
 * <p>The text and the options are judged before anything is built, in place, so that a refusal builds nothing the
 * refusal function does not. Text is read by index, whole or as a range {@code [from, to)}. It must not change
 * during a call, and nothing retains it after the call returns.
 *
 * @param <T> the value a parse returns
 */
public final class MediaTypeParser<T> {

    /** The parser of every media type: no option set, and the value and refusal {@link MediaType#parse} has. */
    public static final MediaTypeParser<MediaType> ANY = MediaType.parser().build();

    private static final MediaTypeValue<Boolean> ADMITTED = (text, from, to, slash, subtypeEnd) -> Boolean.TRUE;
    private static final MediaTypeRefusal<Boolean> REFUSED = new Answer<>(Boolean.FALSE);
    @SuppressWarnings("rawtypes")
    private static final MediaTypeRefusal EMPTY = new Answer<>(Optional.empty());

    static final int DEFAULT_MAX_LENGTH = 1_024;
    static final int GREATEST_MAX_LENGTH = 8 * DEFAULT_MAX_LENGTH;

    private final int minLength;
    private final int maxLength;
    private final boolean allowParameters;
    private final List<String> types;
    private final List<String> suffixes;
    private final String[] foldedTypes;
    private final String[] foldedSuffixes;
    private final MediaTypeValue<T> value;
    private final MediaTypeRefusal<T> refusal;
    /** {@code value} under {@code tryParse}, made once here so that a call captures nothing. */
    private final MediaTypeValue<Optional<T>> present;

    private MediaTypeParser(Builder<T> builder) {
        this.minLength = builder.minLength;
        this.maxLength = builder.maxLength;
        this.allowParameters = builder.allowParameters;
        this.types = builder.types == null ? List.of() : builder.types;
        this.suffixes = builder.suffixes == null ? List.of() : builder.suffixes;
        this.foldedTypes = types.stream().map(name -> name.toLowerCase(Locale.ROOT)).toArray(String[]::new);
        this.foldedSuffixes = suffixes.stream().map(name -> name.toLowerCase(Locale.ROOT)).toArray(String[]::new);
        MediaTypeValue<T> value = builder.value;
        this.value = value;
        this.refusal = builder.refusal;
        this.present = (text, from, to, slash, subtypeEnd) -> Optional.ofNullable(value.of(text, from, to, slash,
                subtypeEnd));
    }

    /**
     * What the value function makes of the media type {@code text} spells, if the options admit it, and otherwise what
     * the refusal answers. The options are judged before the value function is called, so a refused media type is
     * never made, and whatever either function returns or throws is the parse's. With the builder's defaults it is
     * the media type, and a refusal throws.
     *
     * @throws MediaTypeSyntaxException with the default refusal, if the text is not a media type
     * @throws MediaTypeConstraintException with the default refusal, if it is one and an option refuses it, or if its
     *         length is one an option refuses, whether or not it is a media type
     * @throws NullPointerException if {@code text} is null
     */
    public T parse(CharSequence text) {
        return read(text, 0, Objects.requireNonNull(text, "text").length(), value, refusal);
    }

    /**
     * {@link #parse(CharSequence)} of the text {@code text} holds over {@code [from, to)}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public T parse(CharSequence text, int from, int to) {
        return read(text, from, to, value, refusal);
    }

    /**
     * What the value function makes of the media type {@code text} spells, or empty where it is not one or an option
     * refuses it. The parser's refusal is never called: a refusal is answered empty. A value function that returns
     * null is answered empty too.
     *
     * @throws NullPointerException if {@code text} is null
     */
    @SuppressWarnings("unchecked")
    public Optional<T> tryParse(CharSequence text) {
        return read(text, 0, Objects.requireNonNull(text, "text").length(), present,
                (MediaTypeRefusal<Optional<T>>) EMPTY);
    }

    /** Whether the text is a media type the options admit; neither the value function nor the refusal is called. */
    public boolean isValid(CharSequence text) {
        return read(text, 0, Objects.requireNonNull(text, "text").length(), ADMITTED, REFUSED);
    }

    /**
     * The first option {@code mediaType} breaks, or empty where every one admits it. The options on a length are on a
     * text and not on a value, so none is ever {@link Constraint#MIN_LENGTH} or {@link Constraint#MAX_LENGTH}.
     */
    public Optional<Constraint> violation(MediaType mediaType) {
        Objects.requireNonNull(mediaType, "mediaType");
        String type = mediaType.type();
        String subtype = mediaType.subtype();
        return Optional.ofNullable(judge(!mediaType.parameters().isEmpty(), type, 0, type.length(), subtype, 0,
                subtype.length()));
    }

    /** The least length of a text, in code points. */
    public int minLength() {
        return minLength;
    }

    /** The greatest length of a text, in code points. */
    public int maxLength() {
        return maxLength;
    }

    public boolean allowParameters() {
        return allowParameters;
    }

    /** The top-level types admitted, as given; empty where every type is, no parser holding an empty list. */
    public List<String> types() {
        return types;
    }

    /** The structured syntax suffixes admitted, as given; empty where every subtype is, as {@link #types()}. */
    public List<String> suffixes() {
        return suffixes;
    }

    /**
     * The one scanner and the one judgement behind every form. {@code tryParse} and {@code isValid} pass functions
     * of the library's own that build no refusal, so that they catch nothing.
     */
    private <R> R read(CharSequence text, int from, int to, MediaTypeValue<R> value, MediaTypeRefusal<R> refusal) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length());
        if (CodePoints.isShorterThan(text, from, to, minLength)) {
            return refusal.length(text, from, to, Constraint.MIN_LENGTH, minLength);
        }
        if (CodePoints.isLongerThan(text, from, to, maxLength)) {
            return refusal.length(text, from, to, Constraint.MAX_LENGTH, maxLength);
        }
        int slash = MediaType.slash(text, from, to);
        if (slash == to) {
            return refusal.syntax(text, from, to, Reason.NO_SLASH, -1);
        }
        int subtypeEnd = MediaType.subtypeEnd(text, slash + 1, to);
        if (isStar(text, from, slash) || isStar(text, slash + 1, subtypeEnd)) {
            return refusal.syntax(text, from, to, Reason.MEDIA_RANGE,
                    isStar(text, from, slash) ? from : slash + 1);
        }
        if (!MediaType.isNameLength(text, from, slash)) {
            return refusal.syntax(text, from, to, Reason.TYPE_LENGTH, from);
        }
        int refused = MediaType.nameCharacterRefused(text, from, slash);
        if (refused >= 0) {
            return refusal.syntax(text, from, to, Reason.TYPE_CHARACTER, refused);
        }
        if (!MediaType.isNameLength(text, slash + 1, subtypeEnd)) {
            return refusal.syntax(text, from, to, Reason.SUBTYPE_LENGTH, slash + 1);
        }
        refused = MediaType.nameCharacterRefused(text, slash + 1, subtypeEnd);
        if (refused >= 0) {
            return refusal.syntax(text, from, to, Reason.SUBTYPE_CHARACTER, refused);
        }
        long parameters = MediaType.parameters(text, to, subtypeEnd, null);
        if (parameters != MediaType.PASSED) {
            return refusal.syntax(text, from, to, MediaType.reason(parameters), MediaType.index(parameters));
        }
        Constraint broken = judge(!allowParameters && MediaType.hasParameters(text, subtypeEnd, to), text, from,
                slash, text, slash + 1, subtypeEnd);
        return broken == null ? value.of(text, from, to, slash, subtypeEnd)
                : refusal.constraint(text, from, to, broken, slash, subtypeEnd);
    }

    /** Whether the name over {@code [from, to)} is {@code *}, a media range's wildcard. */
    static boolean isStar(CharSequence text, int from, int to) {
        return to - from == 1 && MediaType.charAt(text, from) == '*';
    }

    /**
     * Judged on the components in place, so that a media type the options refuse is never built to be judged.
     * {@code parameters} is whether it has any, which need not be found where {@code allowParameters} is true.
     */
    private Constraint judge(boolean parameters, CharSequence type, int typeFrom, int typeTo, CharSequence subtype,
            int subtypeFrom, int subtypeTo) {
        if (!allowParameters && parameters) {
            return Constraint.ALLOW_PARAMETERS;
        }
        if (foldedTypes.length > 0 && !isOneOf(type, typeFrom, typeTo, foldedTypes)) {
            return Constraint.TYPES;
        }
        if (foldedSuffixes.length == 0) {
            return null;
        }
        for (String suffix : foldedSuffixes) {
            int plus = subtypeTo - suffix.length() - 1;
            if (isFolded(subtype, subtypeFrom, subtypeTo, suffix)
                    || plus >= subtypeFrom && MediaType.charAt(subtype, plus) == '+'
                    && isFolded(subtype, plus + 1, subtypeTo, suffix)) {
                return null;
            }
        }
        return Constraint.SUFFIXES;
    }

    private static boolean isOneOf(CharSequence text, int from, int to, String[] folded) {
        for (String name : folded) {
            if (isFolded(text, from, to, name)) {
                return true;
            }
        }
        return false;
    }

    /** Whether the name over {@code [from, to)}, which is ASCII, is {@code folded} without case. */
    static boolean isFolded(CharSequence text, int from, int to, String folded) {
        if (to - from != folded.length()) {
            return false;
        }
        for (int i = from; i < to; i++) {
            char c = MediaType.charAt(text, i);
            if ((c >= 'A' && c <= 'Z' ? (char) (c + ('a' - 'A')) : c) != MediaType.charAt(folded, i - from)) {
                return false;
            }
        }
        return true;
    }

    /** The answer of {@code tryParse} and {@code isValid} to every refusal, a constant, so that none allocates. */
    private record Answer<T>(T answer) implements MediaTypeRefusal<T> {

        @Override
        public T syntax(CharSequence text, int from, int to, Reason reason, int index) {
            return answer;
        }

        @Override
        public T length(CharSequence text, int from, int to, Constraint constraint, int bound) {
            return answer;
        }

        @Override
        public T constraint(CharSequence text, int from, int to, Constraint constraint, int slash, int subtypeEnd) {
            return answer;
        }
    }

    /**
     * The options of a {@link MediaTypeParser}, and the value function and refusal it answers with, each at its default
     * until given; one given twice is the second. A list is the set it holds, so an empty one admits no media type and
     * is refused, where an unset one admits every media type.
     *
     * @param <T> the value a parse of the parser built returns
     */
    public static final class Builder<T> {

        private int minLength;
        private int maxLength = DEFAULT_MAX_LENGTH;
        private boolean allowParameters = true;
        /** Each null where unset. */
        private List<String> types;
        private List<String> suffixes;
        private final MediaTypeValue<T> value;
        private final MediaTypeRefusal<T> refusal;

        Builder(MediaTypeValue<T> value, MediaTypeRefusal<T> refusal) {
            this.value = value;
            this.refusal = refusal;
        }

        /**
         * A builder of these options whose parser makes a value with {@code value} and answers a refusal with
         * {@code refusal}, in place of {@code MediaType::of} and {@link MediaTypeRefusal#throwing()}. This builder is
         * left as it was, so that no reference to it holds a parser of another value than its type says.
         *
         * @throws NullPointerException if an argument is null
         */
        public <U> Builder<U> reading(MediaTypeValue<U> value, MediaTypeRefusal<U> refusal) {
            Builder<U> reading = new Builder<>(Objects.requireNonNull(value, "value"),
                    Objects.requireNonNull(refusal, "refusal"));
            reading.minLength = minLength;
            reading.maxLength = maxLength;
            reading.allowParameters = allowParameters;
            reading.types = types;
            reading.suffixes = suffixes;
            return reading;
        }

        /**
         * The greatest length of a text, in code points, its parameters and whitespace included: 1,024 unless it is
         * given, and 1 to 8,192.
         */
        public Builder<T> maxLength(int maxLength) {
            this.maxLength = maxLength;
            return this;
        }

        /** The least length of a text, in code points: 0 unless it is given, which is none. */
        public Builder<T> minLength(int minLength) {
            this.minLength = minLength;
            return this;
        }

        /** Whether a media type may carry parameters; true, the default, admits them. */
        public Builder<T> allowParameters(boolean allow) {
            allowParameters = allow;
            return this;
        }

        /**
         * The top-level types admitted, each an RFC 6838 {@code restricted-name}, compared without case; unset, every
         * type is.
         */
        public Builder<T> types(Collection<String> types) {
            this.types = List.copyOf(types);
            return this;
        }

        /** The top-level types admitted, as {@link #types(Collection)} takes them. */
        public Builder<T> types(String... types) {
            return types(Arrays.asList(types));
        }

        /**
         * The RFC 6839 structured syntax suffixes admitted, each an RFC 6838 {@code restricted-name} without a
         * {@code +}, compared without case; unset, every subtype is. A suffix admits a subtype that
         * ends {@code +} and the suffix, and the subtype that is the suffix itself: {@code json} admits
         * {@code application/ld+json} and {@code application/json}.
         */
        public Builder<T> suffixes(Collection<String> suffixes) {
            this.suffixes = List.copyOf(suffixes);
            return this;
        }

        /** The suffixes admitted, as {@link #suffixes(Collection)} takes them. */
        public Builder<T> suffixes(String... suffixes) {
            return suffixes(Arrays.asList(suffixes));
        }

        /**
         * The parser of these options.
         *
         * @throws IllegalArgumentException naming the option, where {@code minLength} is negative, {@code maxLength} is
         *         less than 1 or greater than 8,192, or {@code minLength} is greater than {@code maxLength}, given or
         *         by default; or where {@code types} or {@code suffixes} is empty, {@code suffixes} holds a {@code +},
         *         or {@code types} or {@code suffixes} a name that is not an RFC 6838 {@code restricted-name}
         */
        public MediaTypeParser<T> build() {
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
            refuseEmpty("types", types);
            refuseEmpty("suffixes", suffixes);
            for (String type : types == null ? List.<String>of() : types) {
                if (!MediaType.isRestrictedName(type)) {
                    throw new IllegalArgumentException("types holds " + Quote.of(type)
                            + ", which is not an RFC 6838 name");
                }
            }
            for (String suffix : suffixes == null ? List.<String>of() : suffixes) {
                if (suffix.indexOf('+') >= 0) {
                    throw new IllegalArgumentException("suffixes holds " + Quote.of(suffix) + ", and a suffix is the "
                            + "text after a subtype's last '+'");
                }
                if (!MediaType.isRestrictedName(suffix)) {
                    throw new IllegalArgumentException("suffixes holds " + Quote.of(suffix) + ", which is not an "
                            + "RFC 6838 name");
                }
            }
            return new MediaTypeParser<>(this);
        }

        private static void refuseEmpty(String option, List<String> names) {
            if (names != null && names.isEmpty()) {
                throw new IllegalArgumentException(option + " is empty, so the parser would admit nothing");
            }
        }
    }
}
