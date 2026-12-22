package io.ltr8.http.structured;

/**
 * An Integer (RFC 9651 §3.3.1): a whole number from -999,999,999,999,999 to 999,999,999,999,999, fifteen digits
 * signed. A {@code long} holds every one exactly. {@code toString()} is §4.1.4's text: the digits, with a {@code -}
 * where it is negative, and no leading zeros.
 *
 * @param value the number
 */
public record SfInteger(long value) implements BareItem {

    /**
     * The Integer {@code value}.
     *
     * @throws StructuredFieldValueException {@code INTEGER_RANGE}, if it has more than fifteen digits
     */
    public SfInteger {
        Rfc9651.integer(value);
    }

    @Override
    public String toString() {
        return Long.toString(value);
    }
}
