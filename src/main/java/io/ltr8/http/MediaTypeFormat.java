package io.ltr8.http;

import io.ltr8.http.MediaTypeConstraintException.Constraint;
import io.ltr8.http.MediaTypeSyntaxException.Reason;
import io.ltr8.unicode.units.CodePoints;
import io.ltr8.unicode.units.Quote;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * Reads a media type (RFC 6838, with the parameters of RFC 9110 and the suffix of RFC 6839) and writes it, under one
 * set of options: from {@link #builder()}. Immutable, and as safe to share between threads as the refusals it is built
 * with; safe where it is given none.
 *
 * <p>A read takes a whole text or a range {@code [from, to)} of one. The length of the text, in code points, is judged
 * first, by {@code minLength} and {@code maxLength}, which is 1,024 unless it is set; then the grammar, as
 * {@link MediaTypeSyntaxException.Reason} orders its reasons, which under {@code refuseParameters} admits no parameter;
 * then the options on the value, in the order {@link Constraint} declares them: a type of {@code types} and a subtype
 * of {@code suffixes} where each is set. A name is compared without ASCII case. Each read is named for what it
 * answers: {@link #readMediaType}, {@link #readString}, the text as given, and
 * {@link #readValue(CharSequence, MediaTypeValue)}, what the caller's value function makes of where the components
 * stand, given at the read. A refused read throws what the format's {@link ReadRefusal} answers. {@code tryRead} and
 * its siblings answer empty in place of refusing, and {@link #isValid} a boolean; neither calls the refusal, and neither
 * makes an exception.
 *
 * <p>A write appends to a {@link StringBuilder} the text that a read of this format gives back as the same value: of a
 * {@link MediaType}, its canonical text, {@link MediaType#toString()}, and of a text, the text as given. It refuses
 * where that read would refuse the text, through the format's {@link WriteRefusal}, and the sink is then as it was.
 *
 * <p>A value this format reads is a value it writes, for every option but the bound on the length. The bound judges
 * the text read, and a write chooses one spelling, the canonical text, which may be shorter than {@code minLength} or
 * longer than {@code maxLength} though the text read was within them; {@code isWritable} answers false of it. A media
 * type's canonical text is never longer than the text read, and can be shorter. {@link #readString} and
 * {@code write(StringBuilder, String)} always go both ways.
 *
 * <p>Text must not change during a call, and nothing retains it after the call returns.
 */
public final class MediaTypeFormat {

    static final int DEFAULT_MAX_LENGTH = 1_024;
    static final int GREATEST_MAX_LENGTH = 8 * DEFAULT_MAX_LENGTH;

    /**
     * The format of the standard's reading under the library's default bounds, a text of 1,024 code points at most:
     * no option set, and the library's refusals.
     */
    public static final MediaTypeFormat STANDARD = builder().build();

    private static final MediaTypeValue<MediaType> MEDIA_TYPE = MediaType::of;
    private static final MediaTypeValue<Boolean> ADMITTED = (text, from, to, slash, subtypeEnd) -> Boolean.TRUE;
    /** What a quiet read answers for a refusal: no value function answers it. */
    private static final Object REFUSED = new Object();
    private static final int READ = 0;
    private static final int QUIET = 1;
    private static final int WRITE = 2;

    private final int minLength;
    private final int maxLength;
    private final boolean refuseParameters;
    /** Each null where unset. */
    private final List<String> types;
    private final List<String> suffixes;
    private final String[] foldedTypes;
    private final String[] foldedSuffixes;
    private final ReadRefusal readRefusal;
    private final WriteRefusal writeRefusal;

    private MediaTypeFormat(Builder builder) {
        this.minLength = (int) builder.minLength.orElse(0);
        this.maxLength = (int) builder.maxLength.orElse(DEFAULT_MAX_LENGTH);
        this.refuseParameters = builder.refuseParameters;
        this.types = builder.types;
        this.suffixes = builder.suffixes;
        this.foldedTypes = folded(types);
        this.foldedSuffixes = folded(suffixes);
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

    private static String[] folded(List<String> names) {
        return names == null ? new String[0]
                : names.stream().map(name -> name.toLowerCase(Locale.ROOT)).toArray(String[]::new);
    }

    /** As {@link #readMediaType(CharSequence, int, int)}, of the whole of {@code text}. */
    public MediaType readMediaType(CharSequence text) {
        return readMediaType(text, 0, length(text));
    }

    /**
     * The media type {@code [from, to)} of {@code text} spells, if the options admit it.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, by default a
     *         {@link MediaTypeSyntaxException} or a {@link MediaTypeConstraintException}, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public MediaType readMediaType(CharSequence text, int from, int to) {
        return (MediaType) judged(checked(text, from, to), from, to, MEDIA_TYPE, READ);
    }

    /** As {@link #readValue(CharSequence, int, int, MediaTypeValue)}, of the whole of {@code text}. */
    public <T> T readValue(CharSequence text, MediaTypeValue<T> value) {
        return readValue(text, 0, length(text), value);
    }

    /**
     * What {@code value} makes of the media type {@code [from, to)} of {@code text} spells, if the options admit it.
     * The text and the options are judged before {@code value} is called, once, so a refused media type is never made;
     * what it returns or throws is the read's. A value function may not answer null: every read through it,
     * {@code readValue} and {@code tryReadValue} alike, throws a {@link NullPointerException} whose message is
     * {@code the value function answered null}. {@link HeldMediaTypes} is one such function.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code value} is null, or where {@code value} answers null, with
     *         the message {@code the value function answered null}
     */
    @SuppressWarnings("unchecked")
    public <T> T readValue(CharSequence text, int from, int to, MediaTypeValue<T> value) {
        return (T) judged(checked(text, from, to), from, to, Objects.requireNonNull(value, "value"), READ);
    }

    /** As {@link #readString(CharSequence, int, int)}, of the whole of {@code text}. */
    public String readString(CharSequence text) {
        return readString(text, 0, length(text));
    }

    /**
     * The text {@code [from, to)} of {@code text}, as given, if {@link #readMediaType(CharSequence, int, int)} would
     * read it: judged by every option, and refused as that read refuses it. It is not the canonical text.
     *
     * @throws RuntimeException what the format's {@link ReadRefusal} answers, where the text is refused
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public String readString(CharSequence text, int from, int to) {
        judged(checked(text, from, to), from, to, ADMITTED, READ);
        return string(text, from, to);
    }

    /** As {@link #tryReadMediaType(CharSequence, int, int)}, of the whole of {@code text}. */
    public Optional<MediaType> tryReadMediaType(CharSequence text) {
        return tryReadMediaType(text, 0, length(text));
    }

    /**
     * The media type {@link #readMediaType(CharSequence, int, int)} would answer, or empty where it would refuse the
     * text. The refusal is not called.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public Optional<MediaType> tryReadMediaType(CharSequence text, int from, int to) {
        return optional(judged(checked(text, from, to), from, to, MEDIA_TYPE, QUIET));
    }

    /** As {@link #tryReadValue(CharSequence, int, int, MediaTypeValue)}, of the whole of {@code text}. */
    public <T> Optional<T> tryReadValue(CharSequence text, MediaTypeValue<T> value) {
        return tryReadValue(text, 0, length(text), value);
    }

    /**
     * What {@link #readValue(CharSequence, int, int, MediaTypeValue)} would answer, or empty where it would refuse the
     * text. The refusal is not called. A value function may not answer null: every read through it, {@code readValue}
     * and {@code tryReadValue} alike, throws a {@link NullPointerException} whose message is
     * {@code the value function answered null}. So an empty answer is always a refusal.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code value} is null, or where {@code value} answers null, with
     *         the message {@code the value function answered null}
     */
    public <T> Optional<T> tryReadValue(CharSequence text, int from, int to, MediaTypeValue<T> value) {
        return optional(judged(checked(text, from, to), from, to, Objects.requireNonNull(value, "value"), QUIET));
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
        return judged(checked(text, from, to), from, to, ADMITTED, QUIET) == REFUSED ? Optional.empty()
                : Optional.of(string(text, from, to));
    }

    /** As {@link #isValid(CharSequence, int, int)}, of the whole of {@code text}. */
    public boolean isValid(CharSequence text) {
        return isValid(text, 0, length(text));
    }

    /**
     * Whether a read of {@code [from, to)} of {@code text} would answer a media type: no refusal is called, no value
     * function, and no exception is made.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public boolean isValid(CharSequence text, int from, int to) {
        return judged(checked(text, from, to), from, to, ADMITTED, QUIET) != REFUSED;
    }

    /**
     * Appends {@code mediaType}'s canonical text to {@code sink}, {@link MediaType#toString()}, which
     * {@link #readMediaType} reads back to an equal media type: the names in lowercase, {@code charset}'s value folded,
     * the parameters sorted by name, each value a token where it is one and quoted otherwise, joined by {@code ;} with
     * no whitespace. The text is judged as a read of it would be, its length first, then a parameter under
     * {@code refuseParameters}, and then the options on the value, without being made.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers, by default a
     *         {@link MediaTypeConstraintException} or a {@link MediaTypeSyntaxException}: {@link WriteRefusal#length}
     *         where the length of the text refuses it, handed no text; {@link WriteRefusal#syntax} where it has a
     *         parameter and {@code refuseParameters} is true, handed the canonical text, spelled only then, with
     *         {@link MediaTypeSyntaxException.Reason#PARAMETER} and the index a read of that text gives, its first
     *         parameter's; and {@link WriteRefusal#constraint} where an option on the value refuses it, handed the
     *         canonical text, spelled only then
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, MediaType mediaType) {
        Objects.requireNonNull(sink, "sink");
        long length = writtenLength(Objects.requireNonNull(mediaType, "mediaType"));
        Constraint broken = lengthBroken(length);
        if (broken != null) {
            throw writeRefusal.length(this, broken, length, broken == Constraint.MIN_LENGTH ? minLength : maxLength);
        }
        boolean parameter = isRefused(mediaType);
        broken = parameter ? null : judge(mediaType);
        if (parameter || broken != null) {
            // Spelled only now, for the refusal: within the format's bound, so never longer than 8,192 code points.
            StringBuilder text = spelled(new StringBuilder((int) length), mediaType);
            int slash = mediaType.type().length();
            int subtypeEnd = slash + 1 + mediaType.subtype().length();
            if (parameter) {
                // The canonical text has no whitespace, so its first parameter follows the subtype's ';'.
                throw writeRefusal.syntax(text, this, Reason.PARAMETER, subtypeEnd + 1);
            }
            throw writeRefusal.constraint(text, this, broken, slash, subtypeEnd);
        }
        spelled(sink, mediaType);
    }

    private static StringBuilder spelled(StringBuilder sink, MediaType mediaType) {
        return MediaType.appendParameters(sink.append(mediaType.type()).append('/').append(mediaType.subtype()),
                mediaType.parameters());
    }

    /**
     * Appends the media type {@code [from, to)} of {@code text} spells, as given, where its type is
     * {@code [from, slash)} and its subtype {@code [slash + 1, subtypeEnd)}: the parts a {@link MediaTypeValue} is
     * handed, which {@link #readValue(CharSequence, MediaTypeValue)} reads back to the same text. The range's length is
     * judged first, counting no further than the bounds need, so a range past them meets the length refusal whatever
     * its parts; then the parts, which must be where a read of the range finds them; and then the rest, as a read of
     * the range judges it. Where the range has no {@code /}, {@code slash} and {@code subtypeEnd} are each {@code to},
     * and the write is refused for {@code NO_SLASH}.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers where the read would refuse the text:
     *         handed the range's text, {@code text} itself where the range is all of it and otherwise
     *         {@code text.subSequence(from, to)}, with the reason and the index, or the constraint and the parts, the
     *         read gives, each index counted from the range's start; or, for its length, the count and the bound and
     *         no text. The library's own refusal, {@link WriteRefusal#throwing()}, throws a
     *         {@link MediaTypeSyntaxException} whose index counts from the start of {@code text}, as a read of the
     *         range does, and not from {@code from}
     * @throws IllegalArgumentException if the range's length is within the bounds and {@code slash} or
     *         {@code subtypeEnd} is not where a read finds it, which no read hands a value function
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, CharSequence text, int from, int to, int slash, int subtypeEnd) {
        Objects.requireNonNull(sink, "sink");
        lengthRefused(checked(text, from, to), from, to, WRITE);
        if (!isRead(text, from, to, slash, subtypeEnd)) {
            throw new IllegalArgumentException("the text over [" + from + ", " + to + ") has no type over [" + from
                    + ", " + slash + ") and subtype over [" + (slash + 1) + ", " + subtypeEnd + ")");
        }
        grammar(text, from, to, ADMITTED, WRITE);
        sink.append(text, from, to);
    }

    /**
     * Appends {@code text} to {@code sink} as given, where {@link #readString} reads it.
     *
     * @throws RuntimeException what the format's {@link WriteRefusal} answers where the read would refuse the text:
     *         handed {@code text}, the same reference, with the reason and the index, or the constraint and the parts,
     *         the read gives; or, for its length, the count and the bound and no text
     * @throws NullPointerException if an argument is null
     */
    public void write(StringBuilder sink, String text) {
        Objects.requireNonNull(sink, "sink");
        judged(Objects.requireNonNull(text, "text"), 0, text.length(), ADMITTED, WRITE);
        sink.append(text);
    }

    /**
     * Whether {@link #write(StringBuilder, MediaType)} would write {@code mediaType}: the length of its canonical text,
     * counted and not made, then its parameters and the options, judged as the write judges them. No refusal is called
     * and no exception is made; a caller who wants what it breaks writes it, and the refusal is handed that.
     *
     * @throws NullPointerException if {@code mediaType} is null
     */
    public boolean isWritable(MediaType mediaType) {
        return lengthBroken(writtenLength(Objects.requireNonNull(mediaType, "mediaType"))) == null
                && !isRefused(mediaType) && judge(mediaType) == null;
    }

    /**
     * Whether {@link #write(StringBuilder, CharSequence, int, int, int, int)} would write the parts, judged in the
     * write's order: false where the range's length is outside the bounds, counted no further than they need; where
     * {@code slash} or {@code subtypeEnd} is not where a read finds it; or where a read of the range would refuse it.
     * No refusal is called and no exception is made.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public boolean isWritable(CharSequence text, int from, int to, int slash, int subtypeEnd) {
        return lengthRefused(checked(text, from, to), from, to, QUIET) == null
                && isRead(text, from, to, slash, subtypeEnd) && grammar(text, from, to, ADMITTED, QUIET) != REFUSED;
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

    /** Whether a read of {@code [from, to)} would hand a value function these parts, its text aside. */
    private static boolean isRead(CharSequence text, int from, int to, int slash, int subtypeEnd) {
        return slash == MediaType.slash(text, from, to)
                && subtypeEnd == (slash == to ? to : MediaType.subtypeEnd(text, slash + 1, to));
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

    /** Whether a media type with a parameter is refused, for {@code PARAMETER}: false unless it was given true. */
    public boolean refuseParameters() {
        return refuseParameters;
    }

    /** The top-level types admitted, as given; empty where it was not, and every type is admitted. */
    public Optional<List<String>> types() {
        return Optional.ofNullable(types);
    }

    /** The structured syntax suffixes admitted, as given; empty where it was not, and every subtype is admitted. */
    public Optional<List<String>> suffixes() {
        return Optional.ofNullable(suffixes);
    }

    /** The bound a canonical text of {@code length} code points breaks, or null. */
    private Constraint lengthBroken(long length) {
        return length < minLength ? Constraint.MIN_LENGTH : length > maxLength ? Constraint.MAX_LENGTH : null;
    }

    /** Whether the read of {@code mediaType}'s canonical text would refuse it for {@code PARAMETER}. */
    private boolean isRefused(MediaType mediaType) {
        return refuseParameters && !mediaType.parameters().isEmpty();
    }

    /** The option on the value {@code mediaType} breaks, or null. */
    private Constraint judge(MediaType mediaType) {
        String type = mediaType.type();
        String subtype = mediaType.subtype();
        return judge(type, 0, type.length(), subtype, 0, subtype.length());
    }

    /**
     * The length of the canonical text, in code points, which are its UTF-16 units: every character a media type holds
     * is ASCII.
     */
    static long writtenLength(MediaType mediaType) {
        long length = mediaType.type().length() + 1L + mediaType.subtype().length();
        return length + parametersLength(mediaType.parameters());
    }

    /** The length of {@code parameters} as {@link MediaType#appendParameters} writes them. */
    static long parametersLength(Map<String, String> parameters) {
        if (parameters.isEmpty()) {
            return 0;
        }
        long length = 0;
        for (Map.Entry<String, String> parameter : parameters.entrySet()) {
            length += 2L + parameter.getKey().length() + FieldGrammar.tokenOrQuotedLength(parameter.getValue());
        }
        return length;
    }

    /**
     * The one scan and the one judgement behind every read and the write of a text: a read throws what the read
     * refusal answers, a write what the write refusal answers, and a quiet read answers {@link #REFUSED}, so that it
     * makes no exception.
     */
    private Object judged(CharSequence text, int from, int to, MediaTypeValue<?> value, int mode) {
        Object refused = lengthRefused(text, from, to, mode);
        return refused != null ? refused : grammar(text, from, to, value, mode);
    }

    /**
     * The refusal of {@code [from, to)} for its length, counting no further than the bounds need, or null where it is
     * within them.
     */
    private Object lengthRefused(CharSequence text, int from, int to, int mode) {
        if (CodePoints.isShorterThan(text, from, to, minLength)) {
            return length(text, from, to, Constraint.MIN_LENGTH, minLength, mode);
        }
        if (CodePoints.isLongerThan(text, from, to, maxLength)) {
            return length(text, from, to, Constraint.MAX_LENGTH, maxLength, mode);
        }
        return null;
    }

    /** {@link #judged} of a range whose length is within the bounds: its grammar, and then the options. */
    private Object grammar(CharSequence text, int from, int to, MediaTypeValue<?> value, int mode) {
        int slash = MediaType.slash(text, from, to);
        if (slash == to) {
            return syntax(text, from, to, Reason.NO_SLASH, -1, mode);
        }
        int subtypeEnd = MediaType.subtypeEnd(text, slash + 1, to);
        if (MediaType.isStar(text, from, slash) || MediaType.isStar(text, slash + 1, subtypeEnd)) {
            return syntax(text, from, to, Reason.MEDIA_RANGE, MediaType.isStar(text, from, slash) ? from
                    : slash + 1, mode);
        }
        if (!MediaType.isNameLength(text, from, slash)) {
            return syntax(text, from, to, Reason.TYPE_LENGTH, from, mode);
        }
        int refused = MediaType.nameCharacterRefused(text, from, slash);
        if (refused >= 0) {
            return syntax(text, from, to, Reason.TYPE_CHARACTER, refused, mode);
        }
        if (!MediaType.isNameLength(text, slash + 1, subtypeEnd)) {
            return syntax(text, from, to, Reason.SUBTYPE_LENGTH, slash + 1, mode);
        }
        refused = MediaType.nameCharacterRefused(text, slash + 1, subtypeEnd);
        if (refused >= 0) {
            return syntax(text, from, to, Reason.SUBTYPE_CHARACTER, refused, mode);
        }
        long parameters = MediaType.parameters(text, to, subtypeEnd, refuseParameters);
        if (parameters != MediaType.PASSED) {
            return syntax(text, from, to, MediaType.reason(parameters), MediaType.index(parameters), mode);
        }
        Constraint broken = judge(text, from, slash, text, slash + 1, subtypeEnd);
        if (broken == null) {
            return Objects.requireNonNull(value.of(text, from, to, slash, subtypeEnd),
                    "the value function answered null");
        }
        if (mode == QUIET) {
            return REFUSED;
        }
        if (mode == READ) {
            throw readRefusal.constraint(text, from, to, this, broken, slash, subtypeEnd);
        }
        throw writeRefusal.constraint(written(text, from, to), this, broken, slash - from, subtypeEnd - from);
    }

    private Object length(CharSequence text, int from, int to, Constraint constraint, long bound, int mode) {
        if (mode == QUIET) {
            return REFUSED;
        }
        // Counted only now, for the refusal.
        long count = CodePoints.length(text, from, to);
        throw mode == READ ? readRefusal.length(text, from, to, this, constraint, count, bound)
                : writeRefusal.length(this, constraint, count, bound);
    }

    private Object syntax(CharSequence text, int from, int to, Reason reason, int index, int mode) {
        if (mode == QUIET) {
            return REFUSED;
        }
        if (mode == READ) {
            throw readRefusal.syntax(text, from, to, this, reason, index);
        }
        if (writeRefusal == ThrowingRefusals.MEDIA_TYPE_WRITE) {
            // The library's own exception counts its index from the start of the sequence given, as a read of the
            // range does; a caller's refusal is handed the range's text, with its index into that text.
            throw new MediaTypeSyntaxException(text, from, to, reason, index);
        }
        throw writeRefusal.syntax(written(text, from, to), this, reason, index < 0 ? index : index - from);
    }

    /**
     * The text a write's refusal is handed: the caller's sequence where the range is all of it, and otherwise its
     * {@code subSequence}, made only for the refusal, so that each index counts from the text's start. It is within the
     * format's bound, since the length is judged first.
     */
    private static CharSequence written(CharSequence text, int from, int to) {
        return from == 0 && to == text.length() ? text : text.subSequence(from, to);
    }

    /** Judged on the components in place, so that a media type the options refuse is never built to be judged. */
    private Constraint judge(CharSequence type, int typeFrom, int typeTo, CharSequence subtype, int subtypeFrom,
            int subtypeTo) {
        if (foldedTypes.length > 0 && !isOneOf(type, typeFrom, typeTo, foldedTypes)) {
            return Constraint.TYPES;
        }
        if (foldedSuffixes.length == 0) {
            return null;
        }
        for (String suffix : foldedSuffixes) {
            int plus = subtypeTo - suffix.length() - 1;
            if (MediaType.isFolded(subtype, subtypeFrom, subtypeTo, suffix)
                    || plus >= subtypeFrom && MediaType.charAt(subtype, plus) == '+'
                    && MediaType.isFolded(subtype, plus + 1, subtypeTo, suffix)) {
                return null;
            }
        }
        return Constraint.SUFFIXES;
    }

    private static boolean isOneOf(CharSequence text, int from, int to, String[] folded) {
        for (String name : folded) {
            if (MediaType.isFolded(text, from, to, name)) {
                return true;
            }
        }
        return false;
    }

    private static int length(CharSequence text) {
        return Objects.requireNonNull(text, "text").length();
    }

    static CharSequence checked(CharSequence text, int from, int to) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length());
        return text;
    }

    /** The range as a {@code String}: a whole {@code String} is itself, and nothing is copied twice. */
    static String string(CharSequence text, int from, int to) {
        if (text instanceof String string) {
            return string.substring(from, to);
        }
        return new StringBuilder(to - from).append(text, from, to).toString();
    }

    /** What a quiet read answered, empty where it is refused. */
    @SuppressWarnings("unchecked")
    private static <T> Optional<T> optional(Object answer) {
        return answer == REFUSED ? Optional.empty() : Optional.of((T) answer);
    }

    /**
     * What a read of a {@link MediaTypeFormat} throws in place of a media type it refuses: the format is built with
     * one, and throws what it answers, so that the caller owns the refusal's type and its wording. Each method is given
     * what the read was, the sequence and the range, then the format that refused, so that it can read the options
     * back, and then why it refused, and answers the exception to throw, which must not be null. The sequence is the
     * very one the read was given, the same reference, with the range, so a caller may know its call by it. It is
     * called only where a read refuses, and never by a {@code tryRead} or {@link #isValid}. The sequence must not be
     * retained past the call. No method has a default, so that a refusal answers each kind itself: every format has a
     * bound on a text's length, so one that answered only {@link #syntax} would be reached for a long text.
     */
    public interface ReadRefusal {

        /**
         * The exception for {@code [from, to)} of {@code text}, which is not a media type.
         * {@link MediaTypeSyntaxException#detail(CharSequence, int, int, Reason, int)} words it.
         *
         * @param format the format that refused the text
         * @param reason what was wrong, as {@link MediaTypeSyntaxException#reason()} says it
         * @param index the index into {@code text}, not into the range, that {@code reason} names, or -1 where it
         *        names none
         */
        RuntimeException syntax(CharSequence text, int from, int to, MediaTypeFormat format, Reason reason, int index);

        /**
         * The exception for {@code [from, to)} of {@code text}, whose length breaks {@code constraint},
         * {@link Constraint#MIN_LENGTH} or {@link Constraint#MAX_LENGTH}. It is judged before anything else of the
         * text, which may be no media type.
         *
         * @param constraint {@link Constraint#MIN_LENGTH} or {@link Constraint#MAX_LENGTH}, and no other
         * @param count the range's length in code points, counted only for the refusal
         * @param bound the format's {@code minLength} or {@code maxLength}, the one {@code constraint} names
         */
        RuntimeException length(CharSequence text, int from, int to, MediaTypeFormat format, Constraint constraint,
                long count, long bound);

        /**
         * The exception for {@code [from, to)} of {@code text}, a media type whose components lie as
         * {@link MediaTypeValue#of} receives them, which breaks {@code constraint}, the first option in judging order
         * it breaks, and none on its length: {@code TYPES} or {@code SUFFIXES}, and never
         * {@code MIN_LENGTH} or {@code MAX_LENGTH}, which arrive at {@link #length} alone.
         *
         * @param slash the index into {@code text} of the type's {@code /}
         * @param subtypeEnd the index into {@code text} where the subtype ends
         */
        RuntimeException constraint(CharSequence text, int from, int to, MediaTypeFormat format, Constraint constraint,
                int slash, int subtypeEnd);

        /**
         * The refusal a format reads with where it is given none: a {@link MediaTypeSyntaxException} or a
         * {@link MediaTypeConstraintException}, with what its method is given and nothing of the text.
         */
        static ReadRefusal throwing() {
            return ThrowingRefusals.MEDIA_TYPE_READ;
        }
    }

    /**
     * What a write of a {@link MediaTypeFormat} throws in place of what it refuses: the format is built with one, and
     * throws what it answers. A write refuses where the format's read would refuse the text it would write. It is
     * text-only: a method is handed the text the write was asked to write, never the {@link MediaType}, and then the
     * format that refused and why. The text is whole, and every index is counted from its start. A write of a {@code
     * String} hands the caller's {@code String}, the same reference. A write by parts hands the caller's sequence where
     * the range is all of it, the same reference, and otherwise {@code text.subSequence(from, to)}, made only for the
     * refusal: the sequence type's own, a copy of a {@code String} or a {@code StringBuilder}, a view over the caller's
     * buffer of a {@link java.nio.CharBuffer}, and whatever a caller's own type makes. A write of a {@code MediaType}
     * refused by an option hands the text the write would have appended had it not been refused, spelled only for the
     * refusal: the canonical text, {@link MediaType#toString()}, since the format has no option on the spelling. A
     * refusal of the length is handed no text, since a media type may be long, only the count and the bound. Each
     * answers the exception to throw, which must not be null; it is called only where a write refuses, and the sink is
     * then as it was. No method has a default.
     */
    public interface WriteRefusal {

        /**
         * The exception for {@code text}, a text written as given, a {@code String} or the range of the parts, which
         * the format's read refuses for {@code reason} at {@code index}, an index into {@code text} counted from its
         * start, or -1 where the reason names no place. A write of a {@code MediaType} reaches it only for
         * {@link MediaTypeSyntaxException.Reason#PARAMETER}, under {@code refuseParameters}, handed its canonical text
         * and the index of its first parameter, as a read of that text gives it.
         */
        RuntimeException syntax(CharSequence text, MediaTypeFormat format, Reason reason, int index);

        /**
         * The exception for a text, as given or the canonical text of a {@code MediaType}, whose length breaks
         * {@code constraint}: {@link Constraint#MIN_LENGTH} or {@link Constraint#MAX_LENGTH}, and no other.
         *
         * @param count the text's length in code points: of a {@code MediaType}, its canonical text's, counted and
         *        not made
         * @param bound the format's {@code minLength} or {@code maxLength}, the one {@code constraint} names
         */
        RuntimeException length(MediaTypeFormat format, Constraint constraint, long count, long bound);

        /**
         * The exception for {@code text}, a media type whose type is {@code [0, slash)} and whose subtype ends at
         * {@code subtypeEnd}, counted from its start, which breaks {@code constraint}, an option on the value:
         * {@code TYPES} or {@code SUFFIXES}, and never {@code MIN_LENGTH} or
         * {@code MAX_LENGTH}, which arrive at {@link #length} alone. The text is the caller's of a write of a
         * {@code String} or by parts, and the canonical text of a write of a {@code MediaType}.
         */
        RuntimeException constraint(CharSequence text, MediaTypeFormat format, Constraint constraint, int slash,
                int subtypeEnd);

        /**
         * The refusal a format writes with where it is given none: a {@link MediaTypeSyntaxException} or a
         * {@link MediaTypeConstraintException}, holding nothing of the value. Of a write by parts of a range, a
         * format with this refusal throws its {@code MediaTypeSyntaxException} itself, its index counted from the
         * start of the sequence given, as a read of the range counts it, and not from the range's start.
         */
        static WriteRefusal throwing() {
            return ThrowingRefusals.MEDIA_TYPE_WRITE;
        }
    }

    /**
     * The options of a {@link MediaTypeFormat} and its refusals, each at its default until given; one given twice is
     * the second. A list is the set it holds, so an empty one admits no media type and is refused, where an unset one
     * admits every media type.
     */
    public static final class Builder {

        private OptionalLong minLength = OptionalLong.empty();
        private OptionalLong maxLength = OptionalLong.empty();
        private boolean refuseParameters;
        /** Each null where unset. */
        private List<String> types;
        private List<String> suffixes;
        private ReadRefusal readRefusal = ReadRefusal.throwing();
        private WriteRefusal writeRefusal = WriteRefusal.throwing();

        private Builder() {
        }

        /**
         * The greatest length of a text, in code points, its parameters and whitespace included: 1,024 unless it is
         * given, and 1 to 8,192.
         */
        public Builder maxLength(long maxLength) {
            this.maxLength = OptionalLong.of(maxLength);
            return this;
        }

        /** The least length of a text, in code points: 0 unless it is given, which is none. */
        public Builder minLength(long minLength) {
            this.minLength = OptionalLong.of(minLength);
            return this;
        }

        /**
         * Whether a media type with a parameter is refused: false, the default, admits parameters. Where true, a
         * parameter is no text of the format, refused as syntax, for {@code PARAMETER}, at its first character; an
         * empty parameter is none, so {@code text/plain;} is read.
         */
        public Builder refuseParameters(boolean refuse) {
            refuseParameters = refuse;
            return this;
        }

        /**
         * The top-level types admitted, each an RFC 6838 {@code restricted-name}, compared without case; unset, every
         * type is.
         */
        public Builder types(Collection<String> types) {
            this.types = List.copyOf(types);
            return this;
        }

        /** The top-level types admitted, as {@link #types(Collection)} takes them. */
        public Builder types(String... types) {
            return types(Arrays.asList(types));
        }

        /**
         * The RFC 6839 structured syntax suffixes admitted, each an RFC 6838 {@code restricted-name} without a
         * {@code +}, compared without case; unset, every subtype is. A suffix admits a subtype that ends {@code +} and
         * the suffix, and the subtype that is the suffix itself: {@code json} admits {@code application/ld+json} and
         * {@code application/json}.
         */
        public Builder suffixes(Collection<String> suffixes) {
            this.suffixes = List.copyOf(suffixes);
            return this;
        }

        /** The suffixes admitted, as {@link #suffixes(Collection)} takes them. */
        public Builder suffixes(String... suffixes) {
            return suffixes(Arrays.asList(suffixes));
        }

        /** What a read throws in place of a media type it refuses: {@link ReadRefusal#throwing()} until given. */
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
         *         by default; or where {@code types} or {@code suffixes} is empty, {@code suffixes} holds a {@code +},
         *         or {@code types} or {@code suffixes} a name that is not an RFC 6838 {@code restricted-name}
         */
        public MediaTypeFormat build() {
            checkLengths(minLength.orElse(0), maxLength.orElse(DEFAULT_MAX_LENGTH), GREATEST_MAX_LENGTH);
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
            return new MediaTypeFormat(this);
        }

        private static void refuseEmpty(String option, List<String> names) {
            if (names != null && names.isEmpty()) {
                throw new IllegalArgumentException(option + " is empty, so the format would admit nothing");
            }
        }
    }

    /** The checks every format's builder makes of {@code minLength} and {@code maxLength}. */
    static void checkLengths(long minLength, long maxLength, int greatest) {
        if (minLength < 0) {
            throw new IllegalArgumentException("minLength is negative: " + minLength);
        }
        if (maxLength < 1 || maxLength > greatest) {
            throw new IllegalArgumentException("maxLength is " + maxLength + ", and is from 1 to " + greatest);
        }
        if (minLength > maxLength) {
            throw new IllegalArgumentException("minLength, " + minLength + ", is greater than maxLength, "
                    + maxLength);
        }
    }
}
