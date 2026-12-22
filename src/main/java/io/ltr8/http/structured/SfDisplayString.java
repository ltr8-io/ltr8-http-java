package io.ltr8.http.structured;

import io.ltr8.http.structured.StructuredFieldValueException.Reason;
import io.ltr8.unicode.units.Utf16;
import java.nio.charset.StandardCharsets;

/**
 * A Display String (RFC 9651 §3.3.8): zero or more Unicode scalar values, any code point but a surrogate, for text a
 * person reads. It is held as the {@code String} it is, and is a type of its own so that it stays apart from a
 * {@link SfString}, which holds printable ASCII alone. RFC 9651 §6 warns that it may hold any code point, controls and
 * unassigned ones among them; a caller filters or escapes it before showing it. {@code toString()} is §4.1.11's text:
 * {@code %"}, each octet of the value's UTF-8 that is {@code %}, {@code "} or outside {@code %x20-7E} as {@code %}
 * and two lower-case hexadecimal digits, the others as themselves, and {@code "}.
 *
 * @param value the text
 */
public record SfDisplayString(String value) implements BareItem {

    private static final char[] HEX = "0123456789abcdef".toCharArray();

    /**
     * The Display String {@code value}.
     *
     * @throws StructuredFieldValueException {@code DISPLAY_STRING_SURROGATE}, if it holds a lone surrogate, which no
     *         UTF-8 encodes
     * @throws NullPointerException if {@code value} is null
     */
    public SfDisplayString {
        int lone = Utf16.loneSurrogateIndex(value);
        if (lone >= 0) {
            throw new StructuredFieldValueException(Reason.DISPLAY_STRING_SURROGATE, "a Display String holds Unicode "
                    + "scalar values alone, and this one holds a lone surrogate at index " + lone);
        }
    }

    @Override
    public String toString() {
        byte[] octets = value.getBytes(StandardCharsets.UTF_8);
        StringBuilder output = new StringBuilder(octets.length + 3).append("%\"");
        for (byte octet : octets) {
            int b = octet & 0xFF;
            if (b == '%' || b == '"' || b < 0x20 || b > 0x7E) {
                output.append('%').append(HEX[b >>> 4]).append(HEX[b & 0xF]);
            } else {
                output.append((char) b);
            }
        }
        return output.append('"').toString();
    }
}
