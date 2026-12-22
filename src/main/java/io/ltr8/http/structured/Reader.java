package io.ltr8.http.structured;

import static io.ltr8.http.structured.Rfc9651.charAt;
import static io.ltr8.http.structured.Rfc9651.isAlpha;
import static io.ltr8.http.structured.Rfc9651.isBase64Char;
import static io.ltr8.http.structured.Rfc9651.isDigit;
import static io.ltr8.http.structured.Rfc9651.isKeyChar;
import static io.ltr8.http.structured.Rfc9651.isLcalpha;
import static io.ltr8.http.structured.Rfc9651.isLowerHex;
import static io.ltr8.http.structured.Rfc9651.isPrintable;
import static io.ltr8.http.structured.Rfc9651.isTokenChar;

import io.ltr8.http.structured.StructuredFieldSyntaxException.Reason;
import io.ltr8.unicode.units.Utf8;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * RFC 9651 §4.2, the parsing algorithms, each step as the RFC states it, over {@code [from, to)} of a text: where the
 * RFC consumes a character of {@code input_string}, this moves {@link #at} past it. Each read of a type is a method of
 * the section's name, and each "fail parsing" is a {@link #fail} with the reason that names the step.
 *
 * <p>No step looks behind it or reads a character twice but a Byte Sequence's and a Display String's, which are read
 * once to find their end and once to decode, so a read is linear in the text. An Inner List holds Items alone, so the
 * reads nest two deep at most.
 */
final class Reader {

    private final CharSequence text;
    private final int from;
    private final int to;
    private int at;
    /** Where the last Decimal read has its {@code .}, for a Date that is one. */
    private int point;

    private Reader(CharSequence text, int from, int to) {
        this.text = text;
        this.from = from;
        this.to = to;
        this.at = from;
    }

    /**
     * §4.2: the field {@code text} holds over {@code [from, to)}, of {@code type}.
     *
     * @throws Refused where parsing fails
     */
    static Object read(CharSequence text, int from, int to, FieldType type) {
        Reader reader = new Reader(text, from, to);
        // Step 1, the text into ASCII, is judged where a step fails: every character an accepted text holds is
        // ASCII, so a text beyond it always fails, and is refused for that whatever step fails (fail).
        reader.discardSpaces();
        Object output = switch (type) {
            case LIST -> reader.list();
            case DICTIONARY -> reader.dictionary();
            case ITEM -> reader.item();
        };
        reader.discardSpaces();
        if (reader.at < to) {
            throw reader.fail(Reason.TRAILING_TEXT, reader.at);
        }
        return output;
    }

    /** §4.2.1. */
    private SfList list() {
        List<Member> members = new ArrayList<>();
        while (at < to) {
            members.add(itemOrInnerList());
            discardOws();
            if (at == to) {
                break;
            }
            if (charAt(text, at) != ',') {
                throw fail(Reason.SEPARATOR, at);
            }
            int comma = at++;
            discardOws();
            if (at == to) {
                throw fail(Reason.TRAILING_COMMA, comma);
            }
        }
        return new SfList(members);
    }

    /** §4.2.1.1. */
    private Member itemOrInnerList() {
        return at < to && charAt(text, at) == '(' ? innerList() : item();
    }

    /**
     * §4.2.1.2. Where the text ends, after a space or an Item, the RFC fails in Parsing an Item or at its step 4: either
     * is {@code INNER_LIST_UNCLOSED} here, at the {@code (}.
     */
    private InnerList innerList() {
        int open = at++;
        List<SfItem> items = new ArrayList<>();
        while (at < to) {
            discardSpaces();
            if (at < to && charAt(text, at) == ')') {
                at++;
                return new InnerList(items, parameters());
            }
            if (at == to) {
                break;
            }
            items.add(item());
            if (at < to && charAt(text, at) != ' ' && charAt(text, at) != ')') {
                throw fail(Reason.INNER_LIST_SEPARATOR, at);
            }
        }
        throw fail(Reason.INNER_LIST_UNCLOSED, open);
    }

    /** §4.2.2: a key given twice keeps its first place and its last value, as {@code LinkedHashMap.put} does. */
    private SfDictionary dictionary() {
        LinkedHashMap<String, Member> dictionary = new LinkedHashMap<>();
        while (at < to) {
            String key = key();
            Member member;
            if (at < to && charAt(text, at) == '=') {
                at++;
                member = itemOrInnerList();
            } else {
                member = new SfItem(SfBoolean.TRUE, parameters());
            }
            dictionary.put(key, member);
            discardOws();
            if (at == to) {
                break;
            }
            if (charAt(text, at) != ',') {
                throw fail(Reason.SEPARATOR, at);
            }
            int comma = at++;
            discardOws();
            if (at == to) {
                throw fail(Reason.TRAILING_COMMA, comma);
            }
        }
        return new SfDictionary(dictionary);
    }

    /** §4.2.3. */
    private SfItem item() {
        BareItem bareItem = bareItem();
        return new SfItem(bareItem, parameters());
    }

    /** §4.2.3.1. */
    private BareItem bareItem() {
        if (at == to) {
            throw fail(Reason.BARE_ITEM, at);
        }
        char first = charAt(text, at);
        if (first == '-' || isDigit(first)) {
            return integerOrDecimal();
        }
        if (first == '"') {
            return string();
        }
        if (isAlpha(first) || first == '*') {
            return token();
        }
        return switch (first) {
            case ':' -> byteSequence();
            case '?' -> booleanValue();
            case '@' -> date();
            case '%' -> displayString();
            default -> throw fail(Reason.BARE_ITEM, at);
        };
    }

    /** §4.2.3.2: a key given twice keeps its first place and its last value, as {@code LinkedHashMap.put} does. */
    private Parameters parameters() {
        LinkedHashMap<String, BareItem> parameters = null;
        while (at < to && charAt(text, at) == ';') {
            at++;
            discardSpaces();
            String key = key();
            BareItem value = SfBoolean.TRUE;
            if (at < to && charAt(text, at) == '=') {
                at++;
                value = bareItem();
            }
            if (parameters == null) {
                parameters = new LinkedHashMap<>();
            }
            parameters.put(key, value);
        }
        return parameters == null ? Parameters.of() : new Parameters(parameters);
    }

    /** §4.2.3.3. */
    private String key() {
        if (at == to || !(isLcalpha(charAt(text, at)) || charAt(text, at) == '*')) {
            throw fail(Reason.KEY, at);
        }
        int start = at;
        while (at < to && isKeyChar(charAt(text, at))) {
            at++;
        }
        return text.subSequence(start, at).toString();
    }

    /**
     * §4.2.4. {@code input_number} is counted, not built: its digits are at most fifteen, so its value is accumulated in
     * a {@code long}, and a Decimal is that value scaled by its digits after the {@code .}.
     */
    private BareItem integerOrDecimal() {
        boolean decimal = false;
        boolean negative = false;
        int length = 0;
        long digits = 0;
        if (charAt(text, at) == '-') {
            negative = true;
            at++;
        }
        if (at == to || !isDigit(charAt(text, at))) {
            throw fail(Reason.NUMBER_DIGIT, at);
        }
        while (at < to) {
            char c = charAt(text, at);
            if (isDigit(c)) {
                digits = digits * 10 + (c - '0');
            } else if (!decimal && c == '.') {
                if (length > 12) {
                    throw fail(Reason.DECIMAL_INTEGER_DIGITS, at);
                }
                decimal = true;
                point = at;
            } else {
                break;
            }
            at++;
            length++;
            if (!decimal && length > 15) {
                throw fail(Reason.INTEGER_DIGITS, at - 1);
            }
            if (decimal && length > 16) {
                throw fail(Reason.DECIMAL_FRACTION_DIGITS, point + 4);
            }
        }
        long signed = negative ? -digits : digits;
        if (!decimal) {
            return new SfInteger(signed);
        }
        if (point == at - 1) {
            throw fail(Reason.DECIMAL_NO_FRACTION, at);
        }
        int fraction = at - point - 1;
        if (fraction > 3) {
            throw fail(Reason.DECIMAL_FRACTION_DIGITS, point + 4);
        }
        return new SfDecimal(BigDecimal.valueOf(signed, fraction));
    }

    /** §4.2.5: a String with no escape is one copy of the text. */
    private SfString string() {
        int open = at++;
        StringBuilder output = null;
        int run = at;
        while (at < to) {
            char c = charAt(text, at);
            if (c == '\\') {
                if (at + 1 == to || charAt(text, at + 1) != '"' && charAt(text, at + 1) != '\\') {
                    throw fail(Reason.STRING_ESCAPE, at);
                }
                if (output == null) {
                    output = new StringBuilder();
                }
                output.append(text, run, at).append(charAt(text, at + 1));
                at += 2;
                run = at;
            } else if (c == '"') {
                String value = output == null ? text.subSequence(run, at).toString()
                        : output.append(text, run, at).toString();
                at++;
                return new SfString(value);
            } else if (!isPrintable(c)) {
                throw fail(Reason.STRING_CHARACTER, at);
            } else {
                at++;
            }
        }
        throw fail(Reason.STRING_UNCLOSED, open);
    }

    /** §4.2.6. */
    private SfToken token() {
        int start = at++;
        while (at < to && isTokenChar(charAt(text, at))) {
            at++;
        }
        return new SfToken(text.subSequence(start, at).toString());
    }

    /**
     * §4.2.7, and the base64 of RFC 4648 §4 with padding synthesized where it is missing, as the step 7 says: the
     * characters before the first {@code =} are the data, and the {@code =} after them, if any, must be no more than
     * complete the last quantum. Padding that is missing or short, and non-zero pad bits, are accepted, since §4.2.7
     * says a parser SHOULD NOT fail on them; more {@code =} than the quantum takes is no base64 once padding is
     * synthesized, and fails.
     */
    private SfByteSequence byteSequence() {
        int open = at++;
        int close = at;
        while (close < to && charAt(text, close) != ':') {
            close++;
        }
        if (close == to) {
            throw fail(Reason.BYTE_SEQUENCE_UNCLOSED, open);
        }
        int start = at;
        for (int i = start; i < close; i++) {
            if (!isBase64Char(charAt(text, i))) {
                throw fail(Reason.BYTE_SEQUENCE_CHARACTER, i);
            }
        }
        int padding = start;
        while (padding < close && charAt(text, padding) != '=') {
            padding++;
        }
        for (int i = padding; i < close; i++) {
            if (charAt(text, i) != '=') {
                throw fail(Reason.BYTE_SEQUENCE_PADDING, padding);
            }
        }
        int data = padding - start;
        if (data % 4 == 1) {
            throw fail(Reason.BYTE_SEQUENCE_LENGTH, padding - 1);
        }
        if (close - padding > (data % 4 == 0 ? 0 : 4 - data % 4)) {
            throw fail(Reason.BYTE_SEQUENCE_PADDING, padding);
        }
        byte[] octets = new byte[data / 4 * 3 + (data % 4 == 0 ? 0 : data % 4 - 1)];
        int written = 0;
        int bits = 0;
        int held = 0;
        for (int i = start; i < padding; i++) {
            bits = bits << 6 | sextet(charAt(text, i));
            held += 6;
            if (held >= 8) {
                held -= 8;
                octets[written++] = (byte) (bits >>> held);
            }
        }
        at = close + 1;
        return new SfByteSequence(octets);
    }

    private static int sextet(char c) {
        if (c >= 'A' && c <= 'Z') {
            return c - 'A';
        }
        if (c >= 'a' && c <= 'z') {
            return c - 'a' + 26;
        }
        if (isDigit(c)) {
            return c - '0' + 52;
        }
        return c == '+' ? 62 : 63;
    }

    /** §4.2.8. */
    private SfBoolean booleanValue() {
        at++;
        if (at < to && charAt(text, at) == '1') {
            at++;
            return SfBoolean.TRUE;
        }
        if (at < to && charAt(text, at) == '0') {
            at++;
            return SfBoolean.FALSE;
        }
        throw fail(Reason.BOOLEAN_VALUE, at);
    }

    /** §4.2.9. */
    private SfDate date() {
        at++;
        if (at == to || charAt(text, at) != '-' && !isDigit(charAt(text, at))) {
            throw fail(Reason.NUMBER_DIGIT, at);
        }
        return switch (integerOrDecimal()) {
            case SfInteger(long seconds) -> new SfDate(Instant.ofEpochSecond(seconds));
            default -> throw fail(Reason.DATE_DECIMAL, point);
        };
    }

    /**
     * §4.2.10. The text is read once to judge each step and count the octets, and once to make them, so that the array
     * is the octets' size and not the text's: a List of many short Display Strings allocates no more than it holds.
     */
    private SfDisplayString displayString() {
        int start = at;
        if (at + 1 >= to || charAt(text, at + 1) != '"') {
            throw fail(Reason.DISPLAY_STRING_QUOTE, at + 1);
        }
        int count = 0;
        int i = at + 2;
        while (true) {
            if (i == to) {
                throw fail(Reason.DISPLAY_STRING_UNCLOSED, start);
            }
            char c = charAt(text, i);
            if (!isPrintable(c)) {
                throw fail(Reason.DISPLAY_STRING_CHARACTER, i);
            }
            if (c == '"') {
                break;
            }
            if (c == '%') {
                if (to - i < 3 || !isLowerHex(charAt(text, i + 1)) || !isLowerHex(charAt(text, i + 2))) {
                    throw fail(Reason.DISPLAY_STRING_ESCAPE, i);
                }
                i += 3;
            } else {
                i++;
            }
            count++;
        }
        int close = i;
        byte[] octets = new byte[count];
        int written = 0;
        for (i = start + 2; i < close; written++) {
            char c = charAt(text, i);
            if (c == '%') {
                octets[written] = (byte) (hex(charAt(text, i + 1)) << 4 | hex(charAt(text, i + 2)));
                i += 3;
            } else {
                octets[written] = (byte) c;
                i++;
            }
        }
        Object decoded = Utf8.read(octets, 0, count, Reader::decoded, Reader::refusedAt);
        if (decoded instanceof Integer octet) {
            throw fail(Reason.DISPLAY_STRING_UTF8, textIndex(start + 2, octet));
        }
        at = close + 1;
        return new SfDisplayString((String) decoded);
    }

    /** The octets ltr8-unicode-units has judged to be UTF-8, decoded: none is replaced, since none is ill-formed. */
    private static Object decoded(byte[] octets, int from, int to) {
        return new String(octets, from, to - from, StandardCharsets.UTF_8);
    }

    private static Object refusedAt(byte[] octets, int from, int to, Object reason, int index, int length) {
        return index;
    }

    /** Where in a Display String's text, whose content begins at {@code i}, the octet at {@code octet} is. */
    private int textIndex(int i, int octet) {
        for (; octet > 0; octet--) {
            i += charAt(text, i) == '%' ? 3 : 1;
        }
        return i;
    }

    private static int hex(char c) {
        return isDigit(c) ? c - '0' : c - 'a' + 10;
    }

    /** §4.2's "discard any leading SP characters". */
    private void discardSpaces() {
        while (at < to && charAt(text, at) == ' ') {
            at++;
        }
    }

    /** §4.2.1's and §4.2.2's "discard any leading OWS characters": spaces and tabs. */
    private void discardOws() {
        while (at < to && (charAt(text, at) == ' ' || charAt(text, at) == '\t')) {
            at++;
        }
    }

    /**
     * The refusal of a step that fails at {@code index} for {@code reason}; or, where the text holds a character beyond
     * US-ASCII, of §4.2's step 1, which comes before every other.
     */
    private Refused fail(Reason reason, int index) {
        for (int i = from; i < to; i++) {
            if (charAt(text, i) > 0x7F) {
                return new Refused(Reason.NOT_ASCII, i);
            }
        }
        return new Refused(reason, index);
    }
}
