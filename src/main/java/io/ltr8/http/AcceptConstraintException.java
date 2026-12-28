package io.ltr8.http;

/**
 * Thrown by the refusals of an {@link AcceptFormat} built without its own, when the format's options refuse a text for
 * its length, whether or not it is an
 * {@code Accept} value: a different type from {@link AcceptSyntaxException}, so that text not of the grammar and a text
 * the options decline are told apart. {@link #constraint()} names the option, {@link #bound()} its figure and
 * {@link #count()} the length; the message is for reading, and may change. It holds nothing of the text: its message
 * states the option, the count and the bound.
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
    private final long count;

    /** {@code count} is the text's code points. */
    AcceptConstraintException(Constraint constraint, long count, long bound) {
        super("the text has " + count + (constraint == Constraint.MIN_LENGTH ? " code points, fewer than minLength, "
                : " code points, more than maxLength, ") + bound);
        this.constraint = constraint;
        this.bound = bound;
        this.count = count;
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

    /**
     * The code points of the text {@link #constraint()} held to {@link #bound()}: of the text read, or of the text a
     * write would have written, the canonical text where it was given a range or an {@code Accept}. It is a count and
     * nothing of the text.
     */
    public long count() {
        return count;
    }
}
