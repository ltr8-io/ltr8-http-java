package io.ltr8.http.structured;

/**
 * Thrown by a read of a structured field when the parser's options refuse the text for its length, whether or not it
 * is of the field's type: a different type from {@link StructuredFieldSyntaxException}, so that a text not of the
 * grammar and one outside the options are told apart. {@link #constraint()} names the option and {@link #bound()} its
 * figure; the message is for reading, and may change. It holds nothing of the text: its message states the option and
 * the bound.
 */
public final class StructuredFieldConstraintException extends StructuredFieldParserException {

    /**
     * The option that refused the text, in the order a parser judges them. A minor version may add a constraint; a
     * caller that matches every constraint keeps a default arm.
     */
    public enum Constraint {

        /** The text has fewer code points than {@code minLength}. It may be no structured field. */
        MIN_LENGTH,

        /** The text has more code points than {@code maxLength}. It may be no structured field. */
        MAX_LENGTH
    }

    private final Constraint constraint;
    private final int bound;

    StructuredFieldConstraintException(Constraint constraint, int bound) {
        super((constraint == Constraint.MIN_LENGTH ? "the text is shorter than minLength, "
                : "the text is longer than maxLength, ") + bound + " code points");
        this.constraint = constraint;
        this.bound = bound;
    }

    /** The option that refused the text. */
    public Constraint constraint() {
        return constraint;
    }

    /**
     * The parser's {@code minLength} or {@code maxLength} in code points, the one {@link #constraint()} names. It is
     * the option's figure and nothing of the text.
     */
    public int bound() {
        return bound;
    }
}
