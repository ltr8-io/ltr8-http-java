package io.ltr8.http;

import io.ltr8.http.MediaTypeConstraintException.Constraint;
import io.ltr8.http.MediaTypeSyntaxException.Reason;
import java.util.Objects;

/**
 * Answers a parse's refusal, given as arguments and not as an exception: what a parse calls in place of throwing, so
 * that the caller decides what a refusal is. Each method returns the parse's result or throws: the caller's own
 * exception, the value the parse would have made, or a replacement. What it returns is not judged again.
 *
 * <p>Each method receives the sequence and the range the parse was given, so that a function capturing nothing
 * serves every call and nothing is allocated for a refusal it handles. The sequence must not be retained past the
 * call. Every method is the caller's to answer, and none throws unless the caller's does: every parser has a limit on a
 * text's length, whatever its options, so a refusal that answered only {@link #syntax} would be thrown at for a long
 * text. {@link #of} makes a refusal of three lambdas, one a kind; {@link #throwing()} is the refusal a parser has
 * unless it is built with another.
 *
 * @param <T> the value the parse returns
 */
public interface MediaTypeRefusal<T> {

    /**
     * Answers text over {@code [from, to)} of {@code text} that is not a media type.
     * {@link MediaTypeSyntaxException#detail(CharSequence, int, int, Reason, int)} words it.
     *
     * @param reason what was wrong, as {@link MediaTypeSyntaxException#reason()} says it
     * @param index the index into {@code text}, not into the range, that {@code reason} names, or -1 where it names
     *        none
     * @return the parse's result
     */
    T syntax(CharSequence text, int from, int to, Reason reason, int index);

    /**
     * Answers text over {@code [from, to)} of {@code text} whose length breaks {@code constraint},
     * {@link Constraint#MIN_LENGTH} or {@link Constraint#MAX_LENGTH}. It is judged before anything else of the text,
     * which may be no media type.
     *
     * @param limit the parser's {@code minLength} or {@code maxLength}, the one {@code constraint} names, in code points
     * @return the parse's result
     */
    T length(CharSequence text, int from, int to, Constraint constraint, int limit);

    /**
     * Answers a media type the parser's options refuse: the text over {@code [from, to)} of {@code text} is a media
     * type, whose components lie as {@link MediaTypeValue#of} receives them, and it breaks {@code constraint}, the
     * first option in judging order it breaks, neither of them one on its length.
     *
     * @return the parse's result
     */
    T constraint(CharSequence text, int from, int to, Constraint constraint, int slash, int subtypeEnd);

    /**
     * The refusal that answers each kind by its own function: {@code syntax} text that is not a media type,
     * {@code length} a text of a length the options refuse, and {@code constraint} a media type they refuse.
     *
     * @throws NullPointerException if a function is null
     */
    static <T> MediaTypeRefusal<T> of(SyntaxFunction<T> syntax, LengthFunction<T> length,
            ConstraintFunction<T> constraint) {
        Objects.requireNonNull(syntax, "syntax");
        Objects.requireNonNull(length, "length");
        Objects.requireNonNull(constraint, "constraint");
        return new MediaTypeRefusal<>() {

            @Override
            public T syntax(CharSequence text, int from, int to, Reason reason, int index) {
                return syntax.syntax(text, from, to, reason, index);
            }

            @Override
            public T length(CharSequence text, int from, int to, Constraint broken, int limit) {
                return length.length(text, from, to, broken, limit);
            }

            @Override
            public T constraint(CharSequence text, int from, int to, Constraint broken, int slash, int subtypeEnd) {
                return constraint.constraint(text, from, to, broken, slash, subtypeEnd);
            }
        };
    }

    /**
     * The refusal of a parser built without {@link MediaTypeParser.Builder#reading}: it throws a
     * {@link MediaTypeSyntaxException} for text that is not a media type, and a {@link MediaTypeConstraintException} for a
     * text of a length the options refuse or a media type they refuse, each with the reason, index, constraint and
     * message {@code parse} gives, and returns nothing, so it serves a parser of any value.
     */
    @SuppressWarnings("unchecked")
    static <T> MediaTypeRefusal<T> throwing() {
        return (MediaTypeRefusal<T>) ThrowingRefusal.INSTANCE;
    }

    /** {@link MediaTypeRefusal#syntax}, as a function of its own for {@link #of}. */
    @FunctionalInterface
    interface SyntaxFunction<T> {

        /** As {@link MediaTypeRefusal#syntax}. */
        T syntax(CharSequence text, int from, int to, Reason reason, int index);
    }

    /** {@link MediaTypeRefusal#length}, as a function of its own for {@link #of}. */
    @FunctionalInterface
    interface LengthFunction<T> {

        /** As {@link MediaTypeRefusal#length}. */
        T length(CharSequence text, int from, int to, Constraint constraint, int limit);
    }

    /** {@link MediaTypeRefusal#constraint}, as a function of its own for {@link #of}. */
    @FunctionalInterface
    interface ConstraintFunction<T> {

        /** As {@link MediaTypeRefusal#constraint}. */
        T constraint(CharSequence text, int from, int to, Constraint constraint, int slash, int subtypeEnd);
    }
}
