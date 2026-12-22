package io.ltr8.http.structured;

import io.ltr8.http.structured.StructuredFieldValueException.Reason;

/**
 * A String (RFC 9651 §3.3.3): zero or more printable ASCII characters, {@code %x20-7E}, held as the {@code String} it
 * is. It is a type of its own so that it stays apart from a {@link SfToken} and a {@link SfDisplayString}, which are
 * text too. {@code toString()} is §4.1.6's text: the characters in {@code "}, with each {@code "} and {@code \}
 * escaped by a {@code \}.
 *
 * @param value the characters, unescaped
 */
public record SfString(String value) implements BareItem {

    /**
     * The String {@code value}.
     *
     * @throws StructuredFieldValueException {@code STRING_CHARACTER}, if it holds a character outside {@code %x20-7E}
     * @throws NullPointerException if {@code value} is null
     */
    public SfString {
        for (int i = 0; i < value.length(); i++) {
            if (!Rfc9651.isPrintable(Rfc9651.charAt(value, i))) {
                throw new StructuredFieldValueException(Reason.STRING_CHARACTER, "a String holds the characters "
                        + "U+0020 to U+007E alone, and this one holds another at index " + i);
            }
        }
    }

    @Override
    public String toString() {
        StringBuilder output = new StringBuilder(value.length() + 2).append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = Rfc9651.charAt(value, i);
            if (c == '\\' || c == '"') {
                output.append('\\');
            }
            output.append(c);
        }
        return output.append('"').toString();
    }
}
