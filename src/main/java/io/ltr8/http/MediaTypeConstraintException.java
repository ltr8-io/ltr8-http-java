package io.ltr8.http;

/**
 * Thrown by the refusals of a {@link MediaTypeFormat} built without its own, when the format's options refuse a text for
 * its length, or the media type it spells or a write is given: a different type from
 * {@link MediaTypeSyntaxException}, so that text not of the grammar and what is outside the options are told apart.
 * {@link #constraint()} names the option, {@link #bound()} the bound a length was held to and {@link #count()} the
 * length; the message is for reading, and may change. Like a syntax exception, it holds nothing of the text, the media
 * type refused included: its message states the option and, for a length, the count and the bound.
 */
public final class MediaTypeConstraintException extends MediaTypeParserException {

    /**
     * The option that refused the text or the media type, in the order a parser judges them. A minor version may add
     * a constraint; a caller that matches every constraint keeps a default arm. A new kind of refusal, a subtype
     * {@link MediaTypeParserException} permits, is a change a caller sees: it breaks a switch over the kinds with no
     * {@code default}.
     */
    public enum Constraint {

        /** The text has fewer code points than {@code minLength}. It may be no media type. */
        MIN_LENGTH,

        /** The text has more code points than {@code maxLength}. It may be no media type. */
        MAX_LENGTH,

        /** The media type has parameters, and {@code allowParameters} is false. */
        ALLOW_PARAMETERS,

        /** The media type's type is not one {@code types} lists. */
        TYPES,

        /** The media type's subtype neither is nor ends {@code +} and a suffix {@code suffixes} lists. */
        SUFFIXES
    }

    private final Constraint constraint;
    private final long bound;
    /** The code points of the text a length was held to, or -1. */
    private final long count;

    /** {@code constraint} is one judged on the media type, and not on the text's length. */
    MediaTypeConstraintException(Constraint constraint) {
        this(constraint, -1, -1, "the media type " + switch (constraint) {
            case ALLOW_PARAMETERS -> "carries parameters, which are not admitted";
            case TYPES -> "has a type that is not admitted";
            case SUFFIXES -> "has a subtype that neither is nor ends with an admitted suffix";
            case MIN_LENGTH, MAX_LENGTH -> throw new IllegalArgumentException(constraint + " refuses a text");
        });
    }

    /** {@code constraint} is {@code MIN_LENGTH} or {@code MAX_LENGTH}, and {@code count} the text's code points. */
    MediaTypeConstraintException(Constraint constraint, long count, long bound) {
        this(constraint, bound, count, "the text has " + count + (constraint == Constraint.MIN_LENGTH
                ? " code points, fewer than minLength, " : " code points, more than maxLength, ") + bound);
    }

    private MediaTypeConstraintException(Constraint constraint, long bound, long count, String message) {
        super(message);
        this.constraint = constraint;
        this.bound = bound;
        this.count = count;
    }

    /** The option that refused the text or the media type. */
    public Constraint constraint() {
        return constraint;
    }

    /**
     * The parser's {@code minLength} or {@code maxLength} in code points, the one {@link #constraint()} names, where it
     * is {@code MIN_LENGTH} or {@code MAX_LENGTH}; -1 where the constraint is judged on the media type. It is the
     * option's figure and nothing of the text.
     */
    public long bound() {
        return bound;
    }

    /**
     * The code points of the text {@link #constraint()} held to {@link #bound()}, where it is {@code MIN_LENGTH} or
     * {@code MAX_LENGTH}: of the text read, or of the text a write would have written, its canonical text where it was
     * given a media type; -1 where the constraint is judged on the media type. It is a count and nothing of the text.
     */
    public long count() {
        return count;
    }
}
