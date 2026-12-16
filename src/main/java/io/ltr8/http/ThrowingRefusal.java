package io.ltr8.http;

import io.ltr8.http.MediaTypeConstraintException.Constraint;
import io.ltr8.http.MediaTypeSyntaxException.Reason;

/**
 * {@link MediaTypeRefusal#throwing()}: the one place a {@link MediaTypeSyntaxException} or a
 * {@link MediaTypeConstraintException} is built, so that their constructors stay out of the public surface and a
 * caller wanting one passes this refusal.
 */
final class ThrowingRefusal implements MediaTypeRefusal<Object> {

    static final ThrowingRefusal INSTANCE = new ThrowingRefusal();

    private ThrowingRefusal() {
    }

    @Override
    public Object syntax(CharSequence text, int from, int to, Reason reason, int index) {
        throw new MediaTypeSyntaxException(text, from, to, reason, index);
    }

    @Override
    public Object length(CharSequence text, int from, int to, Constraint constraint, int bound) {
        throw new MediaTypeConstraintException(constraint, bound);
    }

    @Override
    public Object constraint(CharSequence text, int from, int to, Constraint constraint, int slash, int subtypeEnd) {
        throw new MediaTypeConstraintException(constraint);
    }
}
