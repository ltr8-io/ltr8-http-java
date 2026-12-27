package io.ltr8.http;

/**
 * Thrown by the refusals of an {@link AcceptFormat} built without its own, when the format's options refuse a text for
 * its length, whether or not it is an
 * {@code Accept} value: a different type from {@link AcceptSyntaxException}, so that text not of the grammar and a text
 * the options decline are told apart. {@link #constraint()} names the option and {@link #bound()} its figure; the
 * message is for reading, and may change. It holds nothing of the text.
 */
public final class AcceptConstraintException extends AcceptParserException {

    /**
     * The option that refused the text, in the order a parser judges them. A minor version may add a constraint; a
     * caller that matches every constraint keeps a default arm.
     */
    public enum Constraint {

        /** The text has fewer code points than {@code minLength}. It may be no {@code Accept} value. */
        MIN_LENGTH,

        /** The text has more code points than {@code maxLength}. It may be no {@code Accept} value. */
        MAX_LENGTH
    }

    private final Constraint constraint;
    private final long bound;

    AcceptConstraintException(Constraint constraint, long bound) {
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
    public long bound() {
        return bound;
    }
}
