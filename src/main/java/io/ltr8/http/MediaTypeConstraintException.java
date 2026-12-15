package io.ltr8.http;

import io.ltr8.unicode.units.Quote;
import java.util.Optional;

/**
 * Thrown by {@link MediaTypeParser#parse}, and by {@link MediaTypeRefusal#length} and
 * {@link MediaTypeRefusal#constraint} unless a caller overrides them, when the parser's options refuse a text for its
 * length, or the media type it spells: a different type from {@link MediaTypeSyntaxException}, so that text not of the
 * grammar and what is outside the options are told apart. {@link #constraint()} names the option and {@link #mediaType()}
 * is the media type refused; the message is for reading, and may change.
 */
public final class MediaTypeConstraintException extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    /**
     * The option that refused the text or the media type, in the order a parser judges them. A
     * minor version may add a constraint; a caller that matches every constraint keeps a default
     * arm.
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
    private final transient MediaType mediaType;

    MediaTypeConstraintException(Constraint constraint, MediaType mediaType) {
        this(constraint, Quote.of(mediaType.toString()) + " " + switch (constraint) {
            case ALLOW_PARAMETERS -> "carries parameters, which are not admitted";
            case TYPES -> "has the type " + Quote.of(mediaType.type()) + ", which is not admitted";
            case SUFFIXES -> "has the subtype " + Quote.of(mediaType.subtype()) + ", which neither is nor ends with an "
                    + "admitted suffix";
            case MIN_LENGTH, MAX_LENGTH -> throw new IllegalArgumentException(constraint + " refuses a text");
        }, mediaType);
    }

    /** {@code constraint} is {@code MIN_LENGTH} or {@code MAX_LENGTH}, which refuses the text and knows no media type. */
    MediaTypeConstraintException(Constraint constraint, int limit, CharSequence text, int from, int to) {
        this(constraint, Quote.of(text, from, to) + (constraint == Constraint.MIN_LENGTH
                ? " is shorter than minLength, " : " is longer than maxLength, ") + limit + " code points", null);
    }

    private MediaTypeConstraintException(Constraint constraint, String message, MediaType mediaType) {
        super(message);
        this.constraint = constraint;
        this.mediaType = mediaType;
    }

    /** The option that refused the text or the media type. */
    public Constraint constraint() {
        return constraint;
    }

    /**
     * The media type refused, or empty where {@link #constraint()} is {@link Constraint#MIN_LENGTH} or
     * {@link Constraint#MAX_LENGTH}: a text refused for its length is not read.
     */
    public Optional<MediaType> mediaType() {
        return Optional.ofNullable(mediaType);
    }
}
