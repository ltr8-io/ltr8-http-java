package io.ltr8.http.structured;

import io.ltr8.http.structured.StructuredFieldValueException.Reason;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * A Decimal (RFC 9651 §3.3.2): a number of at most twelve digits before its point and three after it, held exactly as
 * a {@link BigDecimal}, never as a {@code double}.
 *
 * <p><b>A Decimal is held as §4.1.5 writes it.</b> The constructor rounds {@code value} to three places, to the
 * nearest and to the even digit where it is midway ({@link RoundingMode#HALF_EVEN}), as §4.1.5 rounds before it
 * writes, and then holds it with no trailing zero but one after the point: {@code 1.50} is held as {@code 1.5},
 * {@code 2} as {@code 2.0}, and {@code -0.0004} as {@code 0.0}. So two Decimals are equal exactly where they write the
 * same text, and {@link #value()} is what is written. {@code toString()} is §4.1.5's text: {@code 1.5},
 * {@code -0.25}, {@code 10.0}.
 *
 * @param value the number, as rounded
 */
public record SfDecimal(BigDecimal value) implements BareItem {

    /** §3.3.2: twelve digits before the point, so the thousandths are fewer than 10^15. */
    private static final BigDecimal LIMIT = BigDecimal.valueOf(1_000_000_000_000L);

    /**
     * The Decimal {@code value} rounds to, to three places as §4.1.5 rounds it.
     *
     * @throws StructuredFieldValueException {@code DECIMAL_RANGE}, if it has more than twelve digits before its point
     *         once rounded
     * @throws NullPointerException if {@code value} is null
     */
    public SfDecimal {
        // |value| is below 10^magnitude and at least 10^(magnitude - 1): rounding a value far from the range is
        // answered without it, since setScale would build a power of ten as long as the exponent is large.
        long magnitude = (long) value.precision() - value.scale();
        BigDecimal rounded = magnitude > 13 ? LIMIT : magnitude < -3 ? BigDecimal.ZERO
                : value.setScale(3, RoundingMode.HALF_EVEN);
        if (rounded.abs().compareTo(LIMIT) >= 0) {
            throw new StructuredFieldValueException(Reason.DECIMAL_RANGE, "a Decimal has at most 12 digits before "
                    + "its point once rounded to three places, and this one has more");
        }
        BigDecimal stripped = rounded.stripTrailingZeros();
        value = stripped.scale() < 1 ? stripped.setScale(1) : stripped;
    }

    /** §4.1.5, step by step, of the thousandths a Decimal holds, which a {@code long} holds exactly. */
    @Override
    public String toString() {
        long thousandths = value.movePointRight(3).longValueExact();
        StringBuilder output = new StringBuilder(20);
        if (thousandths < 0) {
            output.append('-');
        }
        long magnitude = Math.abs(thousandths);
        output.append(magnitude / 1000).append('.');
        long fraction = magnitude % 1000;
        if (fraction == 0) {
            output.append('0');
        } else {
            String digits = Long.toString(1000 + fraction).substring(1);
            int end = digits.length();
            while (Rfc9651.charAt(digits, end - 1) == '0') {
                end--;
            }
            output.append(digits, 0, end);
        }
        return output.toString();
    }
}
