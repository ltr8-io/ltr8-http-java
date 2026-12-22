package io.ltr8.http.structured;

import io.ltr8.http.structured.StructuredFieldSyntaxException.Reason;

/**
 * A step of §4.2 that failed, carried out of the nested reads to {@link StructuredFieldParser}, which alone catches
 * it: it never reaches a caller. It has no stack trace, since none is read, and so costs no more than its two fields.
 */
final class Refused extends RuntimeException {

    final Reason reason;
    final int index;

    Refused(Reason reason, int index) {
        super(null, null, false, false);
        this.reason = reason;
        this.index = index;
    }
}
