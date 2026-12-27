package io.ltr8.http;

/**
 * Each format's {@code throwing()} refusals: the one place the library's exceptions are built, so that their
 * constructors stay out of the public surface and a caller wanting them passes these refusals. None holds anything of
 * what it refused.
 */
final class ThrowingRefusals {

    static final MediaTypeFormat.ReadRefusal MEDIA_TYPE_READ = new MediaTypeFormat.ReadRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, MediaTypeFormat format,
                MediaTypeSyntaxException.Reason reason, int index) {
            return new MediaTypeSyntaxException(text, from, to, reason, index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, MediaTypeFormat format,
                MediaTypeConstraintException.Constraint constraint, long count, long bound) {
            return new MediaTypeConstraintException(constraint, bound);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, int slash, int subtypeEnd,
                MediaTypeFormat format, MediaTypeConstraintException.Constraint constraint) {
            return new MediaTypeConstraintException(constraint);
        }
    };

    static final MediaTypeFormat.WriteRefusal MEDIA_TYPE_WRITE = new MediaTypeFormat.WriteRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, MediaTypeFormat format,
                MediaTypeSyntaxException.Reason reason, int index) {
            return new MediaTypeSyntaxException(text, from, to, reason, index);
        }

        @Override
        public RuntimeException length(MediaTypeFormat format, MediaTypeConstraintException.Constraint constraint,
                long count, long bound) {
            return new MediaTypeConstraintException(constraint, bound);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, int slash, int subtypeEnd,
                MediaTypeFormat format, MediaTypeConstraintException.Constraint constraint) {
            return new MediaTypeConstraintException(constraint);
        }
    };

    static final AcceptFormat.ReadRefusal ACCEPT_READ = new AcceptFormat.ReadRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, AcceptFormat format,
                AcceptSyntaxException.Reason reason, int index) {
            return new AcceptSyntaxException(reason, index);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, AcceptFormat format,
                AcceptConstraintException.Constraint constraint, long count, long bound) {
            return new AcceptConstraintException(constraint, bound);
        }
    };

    static final AcceptFormat.WriteRefusal ACCEPT_WRITE = new AcceptFormat.WriteRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, AcceptFormat format, AcceptSyntaxException.Reason reason,
                int index) {
            return new AcceptSyntaxException(reason, index);
        }

        @Override
        public RuntimeException length(AcceptFormat format, AcceptConstraintException.Constraint constraint, long count,
                long bound) {
            return new AcceptConstraintException(constraint, bound);
        }
    };

    private ThrowingRefusals() {
    }
}
