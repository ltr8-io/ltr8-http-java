package io.ltr8.http;

/**
 * Each format's {@code throwing()} refusals: the one place the library's exceptions are built, so that their
 * constructors stay out of the public surface and a caller wanting them passes these refusals. None holds anything of
 * what it refused.
 */
final class ThrowingRefusals {

    static final MediaTypeFormat.ReadRefusal MEDIA_TYPE_READ = new MediaTypeFormat.ReadRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, MediaTypeSyntaxException.Reason reason,
                int index) {
            return new MediaTypeSyntaxException(text, from, to, reason, index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to,
                MediaTypeConstraintException.Constraint constraint, int bound) {
            return new MediaTypeConstraintException(constraint, bound);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to,
                MediaTypeConstraintException.Constraint constraint, int slash, int subtypeEnd) {
            return new MediaTypeConstraintException(constraint);
        }
    };

    static final MediaTypeFormat.WriteRefusal MEDIA_TYPE_WRITE = new MediaTypeFormat.WriteRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, MediaTypeSyntaxException.Reason reason,
                int index) {
            return new MediaTypeSyntaxException(text, from, to, reason, index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to,
                MediaTypeConstraintException.Constraint constraint, int bound) {
            return new MediaTypeConstraintException(constraint, bound);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to,
                MediaTypeConstraintException.Constraint constraint, int slash, int subtypeEnd) {
            return new MediaTypeConstraintException(constraint);
        }

        @Override
        public RuntimeException length(MediaType mediaType, MediaTypeConstraintException.Constraint constraint,
                int bound) {
            return new MediaTypeConstraintException(constraint, bound);
        }

        @Override
        public RuntimeException constraint(MediaType mediaType, MediaTypeConstraintException.Constraint constraint) {
            return new MediaTypeConstraintException(constraint);
        }
    };

    static final AcceptFormat.ReadRefusal ACCEPT_READ = new AcceptFormat.ReadRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, AcceptSyntaxException.Reason reason,
                int index) {
            return new AcceptSyntaxException(reason, index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to,
                AcceptConstraintException.Constraint constraint, int bound) {
            return new AcceptConstraintException(constraint, bound);
        }
    };

    static final AcceptFormat.WriteRefusal ACCEPT_WRITE = new AcceptFormat.WriteRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, AcceptSyntaxException.Reason reason,
                int index) {
            return new AcceptSyntaxException(reason, index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to,
                AcceptConstraintException.Constraint constraint, int bound) {
            return new AcceptConstraintException(constraint, bound);
        }

        @Override
        public RuntimeException length(Accept accept, AcceptConstraintException.Constraint constraint, int bound) {
            return new AcceptConstraintException(constraint, bound);
        }

        @Override
        public RuntimeException length(MediaRange range, AcceptConstraintException.Constraint constraint, int bound) {
            return new AcceptConstraintException(constraint, bound);
        }
    };

    private ThrowingRefusals() {
    }
}
