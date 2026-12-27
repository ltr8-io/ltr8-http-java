package io.ltr8.http;

/**
 * RFC 9110 §12.4.2's {@code qvalue}, the weight every content negotiation field shares, held as an {@code int} of
 * thousandths from 0 to 1,000. Three decimal places are all the grammar admits, so the thousandths hold every weight
 * exactly, compare as integers, and are written back as they were read; a {@code double} holds 0.001 inexactly, and
 * a host parser of one would take {@code NaN}, {@code .5} and {@code 1e0}. The grammar is read here and nowhere else,
 * so that {@code Accept-Language}, {@code Accept-Encoding} and {@code Accept-Charset} can read their weights by it.
 */
final class QualityValue {

    /** The weight of a range with no {@code q}, and the greatest: 1. */
    static final int ONE = 1_000;

    private QualityValue() {
    }

    /**
     * The weight over {@code [from, to)}, in thousandths, or the complement of the index of the first character
     * {@code ( "0" [ "." 0*3DIGIT ] ) / ( "1" [ "." 0*3("0") ] )} does not admit where it stands, the character past
     * the third decimal digit included. An empty range is refused at {@code from}.
     */
    static int read(CharSequence text, int from, int to) {
        if (from == to) {
            return ~from;
        }
        char units = MediaType.charAt(text, from);
        if (units != '0' && units != '1') {
            return ~from;
        }
        int i = from + 1;
        if (i == to) {
            return units == '1' ? ONE : 0;
        }
        if (MediaType.charAt(text, i) != '.') {
            return ~i;
        }
        i++;
        int weight = units == '1' ? ONE : 0;
        for (int place = 100; place > 0 && i < to; place /= 10, i++) {
            char digit = MediaType.charAt(text, i);
            if (digit < '0' || digit > (units == '1' ? '0' : '9')) {
                return ~i;
            }
            weight += (digit - '0') * place;
        }
        return i == to ? weight : ~i;
    }

    /** The length of {@link #write}'s text of {@code weight}. */
    static int writtenLength(int weight) {
        if (weight == ONE || weight == 0) {
            return 1;
        }
        int digits = 0;
        for (int place = 100; weight > 0; place /= 10) {
            digits++;
            weight %= place;
        }
        return 2 + digits;
    }

    /** Writes {@code weight}, in thousandths, as the shortest {@code qvalue} that reads as it: 0.5, not 0.500. */
    static StringBuilder write(StringBuilder text, int weight) {
        if (weight == ONE || weight == 0) {
            return text.append(weight == ONE ? '1' : '0');
        }
        text.append("0.");
        for (int place = 100; weight > 0; place /= 10) {
            text.append((char) ('0' + weight / place));
            weight %= place;
        }
        return text;
    }
}
