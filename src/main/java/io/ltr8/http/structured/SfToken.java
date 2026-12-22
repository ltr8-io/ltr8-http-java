package io.ltr8.http.structured;

import io.ltr8.http.structured.StructuredFieldValueException.Reason;

/**
 * A Token (RFC 9651 §3.3.4): a short word that begins with a letter or {@code *} and goes on in RFC 9110's
 * {@code tchar}, {@code :} and {@code /}, as {@code foo123/456} or {@code text/html}. It is RFC 9651's own Token, not
 * RFC 9110's {@code token}, whose alphabet differs. It is a type of its own so that it stays apart from a
 * {@link SfString}, as RFC 9651's Appendix B asks; its case is kept, and compared. {@code toString()} is §4.1.7's text:
 * the characters themselves.
 *
 * @param value the characters
 */
public record SfToken(String value) implements BareItem {

    /**
     * The Token {@code value}.
     *
     * @throws StructuredFieldValueException {@code TOKEN}, if it is empty, begins with other than a letter or
     *         {@code *}, or holds another character than {@code tchar}, {@code :} and {@code /}
     * @throws NullPointerException if {@code value} is null
     */
    public SfToken {
        if (value.isEmpty() || !(Rfc9651.isAlpha(Rfc9651.charAt(value, 0)) || Rfc9651.charAt(value, 0) == '*')) {
            throw new StructuredFieldValueException(Reason.TOKEN, "a Token begins with a letter or '*', and this one "
                    + (value.isEmpty() ? "is empty" : "does not"));
        }
        for (int i = 1; i < value.length(); i++) {
            if (!Rfc9651.isTokenChar(Rfc9651.charAt(value, i))) {
                throw new StructuredFieldValueException(Reason.TOKEN, "a Token holds RFC 9110's tchar, ':' and '/' "
                        + "alone, and this one holds another at index " + i);
            }
        }
    }

    @Override
    public String toString() {
        return value;
    }
}
