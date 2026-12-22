package io.ltr8.http;

import java.util.Objects;

/**
 * RFC 9110 section 5.6.1's list rule, as section 5.6.1.2 has a recipient read it:
 * {@code [ element ] *( OWS "," OWS [ element ] )}. A list-based field's value is its elements, separated by commas
 * with optional whitespace around them. An empty element is admitted wherever the rule admits one and counts for
 * nothing, so a value joined from several field lines, an empty one among them, is read whole. A comma within a
 * {@code quoted-string} separates nothing.
 *
 * <p>A text is a field value, which has no whitespace at either end (section 5.5), so the rule admits whitespace there
 * only beside a comma: {@code " ,a"} and {@code "a, "} are lists of one element. An element is handed over as the rule
 * delimits it and is the caller's to judge: one that begins with whitespace, at the start of the text, is handed over
 * with it, and so is the whitespace that ends the text, since what may end an element is its own grammar's to say.
 *
 * <p>The whitespace is {@link FieldGrammar#isOwsChar}'s, a space and a tab. Each question takes a range
 * {@code [from, to)} of a text, and an index counts UTF-16 units from the start of the sequence given. The text is read
 * once, from the left, in place, and must not change during a call. Nothing bounds its length; a caller that reads a
 * field bounds the field, and each empty element costs one step.
 */
final class FieldList {

    /** What an {@link Element} answers to go on to the next element. */
    static final long PASSED = 0;

    /** What {@link #read} hands each element that is not empty. */
    @FunctionalInterface
    interface Element {

        /**
         * Reads the element over {@code [from, to)} of {@code text}, which is not empty and holds no comma outside a
         * quoted-string. An element followed by a comma ends before the whitespace before that comma; the last ends
         * where the list does.
         *
         * @return {@link #PASSED} to go on, or any other value, which stops the read and is what it answers
         */
        long read(CharSequence text, int from, int to);
    }

    private FieldList() {
    }

    /**
     * Hands each element of the list over {@code [from, to)} to {@code element}, from the left, skipping the empty
     * ones, and answers {@link #PASSED} or the first other value {@code element} answered.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} or {@code element} is null
     */
    static long read(CharSequence text, int from, int to, Element element) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length());
        Objects.requireNonNull(element, "element");
        int i = from;
        while (i < to) {
            int next = FieldGrammar.owsEnd(text, i, to);
            if (next < to && MediaType.charAt(text, next) == ',') {
                i = next + 1;
                continue;
            }
            // After a comma, whitespace is the rule's; at the start it is no element's, and the element judges it.
            if (i > from || next == i) {
                i = next;
            }
            if (i == to) {
                break;
            }
            int end = elementEnd(text, i, to);
            long answer = element.read(text, i, end < to ? FieldGrammar.owsStart(text, i, end) : to);
            if (answer != PASSED) {
                return answer;
            }
            i = end < to ? end + 1 : to;
        }
        return PASSED;
    }

    /**
     * Where the element beginning at {@code from} ends: the first comma outside a quoted-string, or {@code to}. A
     * {@code "} opens a quoted-string only where a parameter's value begins, after {@code =}, so that a stray one
     * elsewhere is the element's fault and does not run the element on into the next. A quoted-string is skipped and
     * not judged, its {@code \} taking the character after it, so that the end is found of one its element's reader
     * refuses; an unclosed one runs to {@code to}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    static int elementEnd(CharSequence text, int from, int to) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length());
        int i = from;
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
}
