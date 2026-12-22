package io.ltr8.http.structured;

/**
 * Thrown where a caller builds a value that RFC 9651 §4.1 could not write: a key, an Integer, a Decimal, a String, a
 * Token, a Date or a Display String outside what its serializing algorithm takes. Every value of this package is
 * judged as it is made, so a value that exists can always be written. {@link #reason()} says what was wrong; the
 * message is for reading, and may change. It holds nothing of the value refused, which may be anything a caller holds,
 * and has no cause.
 *
 * <p>It is no {@link StructuredFieldParserException}: it refuses an argument of the caller's program, not a text that
 * arrived. Refusals are not meant to be serialized; no serialized form is kept between versions.
 */
public final class StructuredFieldValueException extends IllegalArgumentException {

    /**
     * What the value breaks, the step of §4.1 that would fail. A minor version may add a reason; a caller that matches
     * every reason keeps a default arm.
     */
    public enum Reason {

        /**
         * A key that is empty, begins with other than a lower-case letter or {@code *}, or holds a character other
         * than a lower-case letter, a digit, {@code _}, {@code -}, {@code .} and {@code *} (§4.1.1.3).
         */
        KEY,

        /** An Integer outside -999,999,999,999,999 to 999,999,999,999,999 (§4.1.4). */
        INTEGER_RANGE,

        /** A Decimal of more than 12 digits before its point once rounded to three places (§4.1.5). */
        DECIMAL_RANGE,

        /** A String holding a character outside {@code %x20-7E} (§4.1.6). */
        STRING_CHARACTER,

        /**
         * A Token that is empty, begins with other than a letter or {@code *}, or holds a character other than
         * {@code tchar}, {@code :} and {@code /} (§4.1.7).
         */
        TOKEN,

        /**
         * A Date that is not a whole number of seconds from -999,999,999,999,999 to 999,999,999,999,999 after
         * 1970-01-01T00:00:00Z (§4.1.10, by §4.1.4).
         */
        DATE_RANGE,

        /** A Display String holding a lone surrogate, which UTF-8 cannot encode (§4.1.11). */
        DISPLAY_STRING_SURROGATE
    }

    private final Reason reason;

    StructuredFieldValueException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    /** What the value breaks. */
    public Reason reason() {
        return reason;
    }
}
