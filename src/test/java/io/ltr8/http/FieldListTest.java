package io.ltr8.http;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.CharBuffer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * RFC 9110 section 5.6.1's list as {@link FieldGrammar#listElementStart} and {@link FieldGrammar#listElementEnd} walk
 * it: the elements of each list, as the texts between their bounds; empty elements and the whitespace beside a comma
 * stepped over; a comma in a quoted string separating nothing; and a malformed list split and not judged, in bounds
 * and to its end. Characters beyond ASCII in the texts are escapes.
 */
class FieldListTest {

    /** The elements of the list over {@code [from, to)}, each as the text it spans. */
    static List<String> elements(CharSequence text, int from, int to) {
        List<String> elements = new ArrayList<>();
        int before = from;
        for (int start = FieldGrammar.listElementStart(text, from, to), end; start < to;
                start = FieldGrammar.listElementStart(text, end, to)) {
            end = FieldGrammar.listElementEnd(text, start, to);
            // Each start is at or after the end before it, and each end past its start, so that the walk ends.
            int at = start, until = end, after = before;
            assertTrue(before <= start && start < end && end <= to, () -> text + ": the element [" + at + ", " + until
                    + ") after " + after + ", " + elements);
            elements.add(text.subSequence(start, end).toString());
            before = end;
        }
        return elements;
    }

    static List<String> elements(String text) {
        return elements(text, 0, text.length());
    }

    /** Each list with the elements it holds. */
    static final Map<String, List<String>> LISTS = lists();

    private static Map<String, List<String>> lists() {
        Map<String, List<String>> lists = new LinkedHashMap<>();
        // Section 5.6.1.2's own examples, of which the last three hold no element.
        lists.put("foo,bar", List.of("foo", "bar"));
        lists.put("foo ,bar,", List.of("foo", "bar"));
        lists.put("foo , ,bar,charlie", List.of("foo", "bar", "charlie"));
        lists.put("", List.of());
        lists.put(",", List.of());
        lists.put(",   ,", List.of());
        lists.put("a", List.of("a"));
        lists.put(",,,a,,,", List.of("a"));
        lists.put("a\t,\tb", List.of("a", "b"));
        lists.put("a, b c ,d", List.of("a", "b c", "d"));
        lists.put(" ,a", List.of("a"));
        lists.put("a, ", List.of("a"));
        lists.put("\t, \t,", List.of());
        // A comma in a quoted string separates nothing, wherever the quoted string stands.
        lists.put("\"a,b\", \"c\"", List.of("\"a,b\"", "\"c\""));
        lists.put("W/\"x,y\", \"z\"", List.of("W/\"x,y\"", "\"z\""));
        lists.put("a;p=\"1,2\";q=3, b", List.of("a;p=\"1,2\";q=3", "b"));
        lists.put("\"a\\\",b\",c", List.of("\"a\\\",b\"", "c"));
        lists.put("\"\"", List.of("\"\""));
        lists.put("\"\",\"\"", List.of("\"\"", "\"\""));
        // A comment's parentheses delimit nothing.
        lists.put("(a,b)", List.of("(a", "b)"));
        return lists;
    }

    /**
     * A malformed list, with what the walk answers: it splits and does not judge, so each element is handed over as the
     * rule delimits it, for the caller to judge, and the walk ends in bounds.
     */
    static final Map<String, List<String>> MALFORMED = malformed();

    private static Map<String, List<String>> malformed() {
        Map<String, List<String>> lists = new LinkedHashMap<>();
        // A quoted string never closed runs to the end, commas and all.
        lists.put("a, \"b, c", List.of("a", "\"b, c"));
        lists.put("\"", List.of("\""));
        // A backslash at the end takes nothing, and the string is not closed.
        lists.put("a, \"b\\", List.of("a", "\"b\\"));
        lists.put("\"b\\\"", List.of("\"b\\\""));
        // A backslash outside a quoted string is a character of its element.
        lists.put("a\\,b", List.of("a\\", "b"));
        // A quoted string the grammar refuses is still stepped over, so the next element is found.
        lists.put("\"a\u0001b\", c", List.of("\"a\u0001b\"", "c"));
        lists.put("\"a\\\u0001\", c", List.of("\"a\\\u0001\"", "c"));
        // Controls and characters beyond ASCII are the element's.
        lists.put("a\u0000b, c\r\nd", List.of("a\u0000b", "c\r\nd"));
        lists.put("\u00e9, \uD835\uDC00", List.of("\u00e9", "\uD835\uDC00"));
        lists.put("\uD800,", List.of("\uD800"));
        // Whitespace at either end of the field is not the list's: it is handed over with the element beside it.
        lists.put(" a", List.of(" a"));
        lists.put("a ", List.of("a "));
        lists.put(" ", List.of(" "));
        lists.put("  a  ,b", List.of("  a", "b"));
        lists.put("a,b ", List.of("a", "b "));
        // A line feed is no whitespace of a field, so it is an element's.
        lists.put("a,\n,b", List.of("a", "\n", "b"));
        return lists;
    }

    @Test
    void eachListHoldsItsElements() {
        assertAll(LISTS.entrySet().stream().map(each -> () ->
                assertEquals(each.getValue(), elements(each.getKey()), each.getKey())));
    }

    @Test
    void aMalformedListIsSplitAndNotJudged() {
        assertAll(MALFORMED.entrySet().stream().map(each -> () ->
                assertEquals(each.getValue(), elements(each.getKey()), each.getKey())));
    }

    @Test
    void aRangeOfATextIsWalkedAndEveryIndexCountsFromTheTextsStart() {
        String buffer = "[a, \"b,c\" , d]";
        assertEquals(List.of("a", "\"b,c\"", "d"), elements(buffer, 1, buffer.length() - 1));
        assertEquals(1, FieldGrammar.listElementStart(buffer, 1, 13));
        assertEquals(2, FieldGrammar.listElementEnd(buffer, 1, 13));
        assertEquals(4, FieldGrammar.listElementStart(buffer, 2, 13));
        assertEquals(9, FieldGrammar.listElementEnd(buffer, 4, 13));
        assertEquals(12, FieldGrammar.listElementStart(buffer, 9, 13));
        assertEquals(13, FieldGrammar.listElementEnd(buffer, 12, 13));
        assertEquals(13, FieldGrammar.listElementStart(buffer, 13, 13));
        // The walk stops at the range's end, a quoted string open at it included.
        assertEquals(List.of("\"b"), elements(buffer, 4, 6));
        assertEquals(elements("a, \"b,c\" , d"), elements(CharBuffer.wrap("a, \"b,c\" , d"), 0, 12));
        assertEquals(elements("a, \"b,c\" , d"), elements(new StringBuilder("a, \"b,c\" , d"), 0, 12));
    }

    @Test
    void theQuestionsRefuseARangeOutsideTheText() {
        assertThrows(IndexOutOfBoundsException.class, () -> FieldGrammar.listElementStart("abc", 2, 4));
        assertThrows(IndexOutOfBoundsException.class, () -> FieldGrammar.listElementEnd("abc", -1, 2));
        assertThrows(IndexOutOfBoundsException.class, () -> FieldGrammar.listElementEnd("abc", 2, 1));
        assertThrows(NullPointerException.class, () -> FieldGrammar.listElementStart(null, 0, 0));
        assertThrows(NullPointerException.class, () -> FieldGrammar.listElementEnd(null, 0, 0));
    }

    /** Every text of up to five characters of an alphabet that holds each of the rule's own is walked to its end. */
    @Test
    void everyShortTextIsWalkedInBoundsToItsEnd() {
        String alphabet = "a, \t\"\\";
        int count = 0;
        for (int length = 0; length <= 5; length++) {
            int[] digits = new int[length];
            while (true) {
                StringBuilder text = new StringBuilder();
                for (int digit : digits) {
                    text.append(alphabet.charAt(digit));
                }
                List<String> found = elements(text, 0, text.length());
                String joined = String.join("", found);
                assertTrue(joined.length() <= text.length(), text::toString);
                count++;
                int i = 0;
                while (i < length && ++digits[i] == alphabet.length()) {
                    digits[i++] = 0;
                }
                if (i == length) {
                    break;
                }
            }
        }
        assertEquals(1 + 6 + 36 + 216 + 1_296 + 7_776, count);
    }

    /** A list of the greatest length a reader of a field might hand it, of empty elements alone, is walked in one pass. */
    @Test
    void aLongListOfEmptyElementsIsSteppedOverAtOnce() {
        String commas = ", ".repeat(100_000);
        assertEquals(commas.length(), FieldGrammar.listElementStart(commas, 0, commas.length()));
        String quoted = "\"" + "\\,".repeat(100_000);
        assertEquals(quoted.length(), FieldGrammar.listElementEnd(quoted, 0, quoted.length()));
    }

    /**
     * The README's lenient reading of an {@code Accept}: over each text {@code AcceptTest.ACCEPTED} holds it gives
     * exactly what {@link AcceptFormat#readAccept} gives, and over one with a malformed element it keeps the others.
     * The suite's reader, {@code AcceptVectors}, holds it to every accepted {@code accept} case of the hub that sets no
     * option.
     */
    @Test
    void theReadmesLenientReadingIsAcceptsWhereNoElementIsMalformed() throws Exception {
        String readme = java.nio.file.Files.readString(java.nio.file.Path.of("README.md"));
        assertTrue(readme.contains(
                "for (int from = FieldGrammar.listElementStart(text, 0, n), to; from < n;"));
        assertTrue(readme.contains("        from = FieldGrammar.listElementStart(text, to, n)) {"));
        assertTrue(readme.contains("    to = FieldGrammar.listElementEnd(text, from, n);"));
        assertTrue(readme.contains("    AcceptFormat.STANDARD.tryReadMediaRange(text, from, to).ifPresent(ranges::add);"));
        for (String text : AcceptTest.ACCEPTED.keySet()) {
            List<MediaRange> lenient = lenient(text);
            assertEquals(AcceptFormat.STANDARD.readAccept(text).ranges(), lenient, text);
            for (int i = 0; i < lenient.size(); i++) {
                assertEquals(AcceptFormat.STANDARD.readAccept(text).ranges().get(i).weight(), lenient.get(i).weight(), text);
            }
        }
        List<MediaRange> kept = lenient("text/html, a/b;q=2, */*;q=0.1, texthtml");
        assertEquals(AcceptFormat.STANDARD.readAccept("text/html, */*;q=0.1").ranges(), kept);
        Accept joined = AcceptFormat.STANDARD.readAccept(String.join(", ", kept.stream().map(MediaRange::toString)
                .toList()));
        assertEquals(100, joined.weight(MediaTypeFormat.STANDARD.readMediaType("image/png")));
    }

    /**
     * The README's lenient reading, as it is written there, with a check the README's has not: each start at or after
     * the end before it, and each end past its start, so that a wrong answer of the library fails and ends the walk.
     */
    static List<MediaRange> lenient(String text) {
        int n = text.length();
        List<MediaRange> ranges = new ArrayList<>();
        int before = 0;
        for (int from = FieldGrammar.listElementStart(text, 0, n), to; from < n;
                from = FieldGrammar.listElementStart(text, to, n)) {
            to = FieldGrammar.listElementEnd(text, from, n);
            int at = from, until = to, after = before;
            assertTrue(before <= from && from < to && to <= n, () -> text + ": the element [" + at + ", " + until
                    + ") after " + after);
            AcceptFormat.STANDARD.tryReadMediaRange(text, from, to).ifPresent(ranges::add);
            before = to;
        }
        return ranges;
    }
}
