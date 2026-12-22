package io.ltr8.http;

/**
 * RFC 9110 §5.6.1's list rule, as §5.6.1.2 has a recipient read it: {@code [ element ] *( OWS "," OWS [ element ] )}.
 * An empty element is admitted wherever the rule admits one and counts for nothing; the bound on the text's length
 * bounds how many there are, and each costs one step. The rule is read here and nowhere else, so that every list a
 * field holds is split alike.
 *
 * <p>A text is a field value, which has no whitespace at either end (§5.5), so the rule admits whitespace there only
 * beside a comma: {@code " ,a/b"} and {@code "a/b, "} are lists, {@code " a/b"} is refused by the element's reader,
 * and {@code "a/b "} is the element's to judge, since a media range may end in {@code ;} and whitespace.
 */
final class FieldList {

    /** What an element's reader answers where it refuses nothing; a refusal is any other value. */
    static final long PASSED = 0;

    /** Reads one element: what {@link #read} calls for each that is not empty. */
    @FunctionalInterface
    interface Element {

        /**
         * Judges the element over {@code [from, to)}, which is not empty and does not begin with a comma: an element
         * followed by a comma ends before the whitespace before that comma, and the last ends where the list does.
         *
         * @return {@link #PASSED}, or the refusal, which the list answers
         */
        long read(CharSequence text, int from, int to);
    }

    private FieldList() {
    }

    /** Reads the list over {@code [from, to)}, each element by {@code element}, and answers its first refusal. */
    static long read(CharSequence text, int from, int to, Element element) {
        int i = from;
        while (i < to) {
            int next = MediaType.skipWhitespace(text, i, to);
            if (next < to && MediaType.charAt(text, next) == ',') {
                i = next + 1;
                continue;
            }
            // After a comma, whitespace is the rule's; at the start it is no element's, and the element refuses it.
            if (i > from || next == i) {
                i = next;
            }
            if (i == to) {
                break;
            }
            int end = elementEnd(text, i, to);
            int last = end;
            if (end < to) {
                while (last > i && isWhitespace(MediaType.charAt(text, last - 1))) {
                    last--;
                }
            }
            long refused = element.read(text, i, last);
            if (refused != PASSED) {
                return refused;
            }
            i = end < to ? end + 1 : to;
        }
        return PASSED;
    }

    /**
     * Where the element beginning at {@code i} ends: the first comma outside a quoted-string, or {@code to}. A
     * {@code "} opens a quoted-string only where a parameter's value begins, after {@code =}, so that a stray one
     * elsewhere is the element's fault and does not run the element on into the next. An unclosed one runs to the
     * end, where the element's reader refuses it.
     */
    static int elementEnd(CharSequence text, int i, int to) {
        int from = i;
        while (i < to) {
            char c = MediaType.charAt(text, i);
            if (c == ',') {
                return i;
            }
            if (c == '"' && i > from && MediaType.charAt(text, i - 1) == '=') {
                i++;
                while (i < to && MediaType.charAt(text, i) != '"') {
                    i += MediaType.charAt(text, i) == '\\' ? 2 : 1;
                }
                if (i >= to) {
                    return to;
                }
            }
            i++;
        }
        return to;
    }

    private static boolean isWhitespace(char c) {
        return c == ' ' || c == '\t';
    }
}
