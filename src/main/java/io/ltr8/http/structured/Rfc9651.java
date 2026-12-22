package io.ltr8.http.structured;

import io.ltr8.http.structured.StructuredFieldValueException.Reason;

/**
 * RFC 9651's character classes, and the judgements §4.1 makes of a value before it writes it: shared by the reader,
 * which reads them, and by every value's constructor, which refuses what the writer could not write.
 */
final class Rfc9651 {

    /** §3.3.1: an Integer, and a Date's seconds, are at most fifteen digits. */
    static final long MAX_INTEGER = 999_999_999_999_999L;

    private Rfc9651() {
    }

    /**
     * The character at {@code i}. A {@code String} is asked as one, so that its reads stay direct in a program that
     * passes other sequences too, where {@code text.charAt} is an interface call.
     */
    static char charAt(CharSequence text, int i) {
        return text instanceof String string ? string.charAt(i) : text.charAt(i);
    }

    static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    static boolean isAlpha(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
    }

    static boolean isLcalpha(char c) {
        return c >= 'a' && c <= 'z';
    }

    /** §4.2.3.3: what a key may hold after its first character. */
    static boolean isKeyChar(char c) {
        return isLcalpha(c) || isDigit(c) || c == '_' || c == '-' || c == '.' || c == '*';
    }

    /** RFC 9110 §5.6.2's {@code tchar}, with the {@code :} and {@code /} a Token adds (§3.3.4). */
    static boolean isTokenChar(char c) {
        return isAlpha(c) || isDigit(c) || "!#$%&'*+-.^_`|~:/".indexOf(c) >= 0;
    }

    /** §3.3.3: a String's characters, and a Display String's as written: {@code %x20-7E}. */
    static boolean isPrintable(char c) {
        return c >= 0x20 && c <= 0x7E;
    }

    /** §4.2.7: base64's alphabet, with its padding. */
    static boolean isBase64Char(char c) {
        return isAlpha(c) || isDigit(c) || c == '+' || c == '/' || c == '=';
    }

    /** §4.2.10: the lower-case hexadecimal digits a Display String's escape takes. */
    static boolean isLowerHex(char c) {
        return isDigit(c) || (c >= 'a' && c <= 'f');
    }

    /** §4.1.1.3: the key, or a refusal. */
    static String key(String key) {
        if (key.isEmpty() || !(isLcalpha(charAt(key, 0)) || charAt(key, 0) == '*')) {
            throw new StructuredFieldValueException(Reason.KEY,
                    "a key begins with a lower-case letter or '*', and this one " + (key.isEmpty() ? "is empty"
                            : "does not"));
        }
        for (int i = 1; i < key.length(); i++) {
            if (!isKeyChar(charAt(key, i))) {
                throw new StructuredFieldValueException(Reason.KEY, "a key holds lower-case letters, digits and "
                        + "_ - . * alone, and this one holds another at index " + i);
            }
        }
        return key;
    }

    /** §4.1.4: the Integer, or a refusal. */
    static long integer(long value) {
        if (value < -MAX_INTEGER || value > MAX_INTEGER) {
            throw new StructuredFieldValueException(Reason.INTEGER_RANGE,
                    "an Integer is from -999,999,999,999,999 to 999,999,999,999,999, and this one is not");
        }
        return value;
    }
}
