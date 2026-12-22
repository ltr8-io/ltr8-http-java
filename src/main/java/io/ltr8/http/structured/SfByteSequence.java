package io.ltr8.http.structured;

import java.util.Arrays;

/**
 * A Byte Sequence (RFC 9651 §3.3.5): any octets. The record holds its own copy and hands out copies, so that no caller
 * can change one: {@link #value()} is a new array on every call, and {@link #length()} and {@link #octetAt(int)} read
 * it without one. Two are equal where their octets are. {@code toString()} is §4.1.8's text: the octets in base64
 * (RFC 4648 §4), padded with {@code =} and with its pad bits zero, between two {@code :}.
 *
 * @param value the octets
 */
public record SfByteSequence(byte[] value) implements BareItem {

    private static final char[] ALPHABET =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".toCharArray();

    /**
     * The Byte Sequence of a copy of {@code value}, which a caller may change after with no effect on it.
     *
     * @throws NullPointerException if {@code value} is null
     */
    public SfByteSequence {
        value = value.clone();
    }

    /** The octets, a new array on every call. */
    @Override
    public byte[] value() {
        return value.clone();
    }

    /** The number of octets. */
    public int length() {
        return value.length;
    }

    /**
     * The octet at {@code index}.
     *
     * @throws IndexOutOfBoundsException if {@code index} is not within the octets
     */
    public byte octetAt(int index) {
        return value[index];
    }

    /** Two Byte Sequences are equal where their octets are. */
    @Override
    public boolean equals(Object other) {
        return other instanceof SfByteSequence that && Arrays.equals(value, that.value);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(value);
    }

    @Override
    public String toString() {
        StringBuilder output = new StringBuilder((value.length + 2) / 3 * 4 + 2).append(':');
        int i = 0;
        for (; i + 3 <= value.length; i += 3) {
            int bits = (value[i] & 0xFF) << 16 | (value[i + 1] & 0xFF) << 8 | (value[i + 2] & 0xFF);
            output.append(ALPHABET[bits >>> 18]).append(ALPHABET[bits >>> 12 & 0x3F])
                    .append(ALPHABET[bits >>> 6 & 0x3F]).append(ALPHABET[bits & 0x3F]);
        }
        int left = value.length - i;
        if (left == 1) {
            int bits = (value[i] & 0xFF) << 16;
            output.append(ALPHABET[bits >>> 18]).append(ALPHABET[bits >>> 12 & 0x3F]).append("==");
        } else if (left == 2) {
            int bits = (value[i] & 0xFF) << 16 | (value[i + 1] & 0xFF) << 8;
            output.append(ALPHABET[bits >>> 18]).append(ALPHABET[bits >>> 12 & 0x3F])
                    .append(ALPHABET[bits >>> 6 & 0x3F]).append('=');
        }
        return output.append(':').toString();
    }
}
