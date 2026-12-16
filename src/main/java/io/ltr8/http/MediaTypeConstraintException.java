package io.ltr8.http;

/**
 * Thrown by {@link MediaTypeParser#parse}, and by {@link MediaTypeRefusal#throwing()} in any parser built with it, when the
 * parser's options refuse a text for its length, or the media type it spells: a different type from
 * {@link MediaTypeSyntaxException}, so that text not of the grammar and what is outside the options are told apart.
 * {@link #constraint()} names the option, and {@link #bound()} the bound a length was held to; the message is for
 * reading, and may change. Like a syntax exception, it holds nothing of the text, the media type refused included: its
 * message states the option and, for a length, the bound.
 */
public final class MediaTypeConstraintException extends MediaTypeParserException {

    private static final long serialVersionUID = 1L;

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
    private final int bound;

    /** {@code constraint} is one judged on the media type, and not on the text's length. */
    MediaTypeConstraintException(Constraint constraint) {
        this(constraint, -1, "the media type " + switch (constraint) {
            case ALLOW_PARAMETERS -> "carries parameters, which are not admitted";
            case TYPES -> "has a type that is not admitted";
            case SUFFIXES -> "has a subtype that neither is nor ends with an admitted suffix";
            case MIN_LENGTH, MAX_LENGTH -> throw new IllegalArgumentException(constraint + " refuses a text");
        });
    }

    /** {@code constraint} is {@code MIN_LENGTH} or {@code MAX_LENGTH}. */
    MediaTypeConstraintException(Constraint constraint, int bound) {
        this(constraint, bound, (constraint == Constraint.MIN_LENGTH ? "the text is shorter than minLength, "
                : "the text is longer than maxLength, ") + bound + " code points");
    }

    private MediaTypeConstraintException(Constraint constraint, int bound, String message) {
        super(message);
        this.constraint = constraint;
        this.bound = bound;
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
    public int bound() {
        return bound;
    }
}
