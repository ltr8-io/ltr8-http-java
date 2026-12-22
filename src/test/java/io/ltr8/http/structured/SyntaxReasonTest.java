package io.ltr8.http.structured;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.http.structured.StructuredFieldSyntaxException.Reason;
import java.nio.CharBuffer;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Every reason, at its index, where the working group's tests state none: each at the boundary of its rule and on
 * both sides of it, of each type of field it can arise in, read whole, as a range of a larger text and over a
 * sequence that is not a {@code String}; and the order of the steps, where a text breaks two rules.
 */
class SyntaxReasonTest {

    private record Refusal(String type, String text, Reason reason, int index) {
    }

    private static final List<Refusal> REFUSALS = List.of(
            // §4.2 step 1, before every other step, wherever the character stands.
            new Refusal("item", "\u00e9", Reason.NOT_ASCII, 0),
            new Refusal("item", "\"a\u00e9\"", Reason.NOT_ASCII, 2),
            new Refusal("list", "a, b, (c \u00ff)", Reason.NOT_ASCII, 9),
            new Refusal("dictionary", "A=1, b=\"\u0100\"", Reason.NOT_ASCII, 8),
            new Refusal("item", "1 2 \ud83d\ude00", Reason.NOT_ASCII, 4),
            new Refusal("item", "%\"\ud800\"", Reason.NOT_ASCII, 2),
            // §4.2 step 7: what follows an Item.
            new Refusal("item", "1 2", Reason.TRAILING_TEXT, 2),
            new Refusal("item", "1\t", Reason.TRAILING_TEXT, 1),
            new Refusal("item", "1 ;a", Reason.TRAILING_TEXT, 2),
            new Refusal("item", "a,b", Reason.TRAILING_TEXT, 1),
            new Refusal("item", "(1)", Reason.BARE_ITEM, 0),
            // §4.2.1 and §4.2.2: the separators.
            new Refusal("list", "1 2", Reason.SEPARATOR, 2),
            new Refusal("list", "1;a=2 ;b", Reason.SEPARATOR, 6),
            new Refusal("dictionary", "a=1 b=2", Reason.SEPARATOR, 4),
            new Refusal("dictionary", "a =1", Reason.SEPARATOR, 2),
            new Refusal("list", "1,", Reason.TRAILING_COMMA, 1),
            new Refusal("list", "1, \t ", Reason.TRAILING_COMMA, 1),
            new Refusal("dictionary", "a=1 , ", Reason.TRAILING_COMMA, 4),
            new Refusal("list", "1,,2", Reason.BARE_ITEM, 2),
            new Refusal("list", "\t1", Reason.BARE_ITEM, 0),
            // §4.2.3.3: a key.
            new Refusal("dictionary", "A=1", Reason.KEY, 0),
            new Refusal("dictionary", "a=1,,b=2", Reason.KEY, 4),
            new Refusal("dictionary", "1a=1", Reason.KEY, 0),
            new Refusal("dictionary", "_a", Reason.KEY, 0),
            new Refusal("item", "1;", Reason.KEY, 2),
            new Refusal("item", "1; ", Reason.KEY, 3),
            new Refusal("item", "1;=2", Reason.KEY, 2),
            new Refusal("item", "1;A=2", Reason.KEY, 2),
            new Refusal("list", "a;b;-c", Reason.KEY, 4),
            new Refusal("dictionary", "aB=1", Reason.SEPARATOR, 1),
            // §4.2.3.1: what begins a bare item.
            new Refusal("item", "", Reason.BARE_ITEM, 0),
            new Refusal("item", "    ", Reason.BARE_ITEM, 4),
            new Refusal("item", "'a'", Reason.BARE_ITEM, 0),
            new Refusal("item", "1;a=", Reason.BARE_ITEM, 4),
            new Refusal("item", "1;a=(1)", Reason.BARE_ITEM, 4),
            new Refusal("dictionary", "a=", Reason.BARE_ITEM, 2),
            new Refusal("dictionary", "a= 1", Reason.BARE_ITEM, 2),
            new Refusal("list", "((1))", Reason.BARE_ITEM, 1),
            new Refusal("item", "_a", Reason.BARE_ITEM, 0),
            new Refusal("item", "#", Reason.BARE_ITEM, 0),
            // §4.2.1.2: an Inner List.
            new Refusal("list", "(1\t2)", Reason.INNER_LIST_SEPARATOR, 2),
            new Refusal("list", "(1,2)", Reason.INNER_LIST_SEPARATOR, 2),
            new Refusal("list", "(a\"b\")", Reason.INNER_LIST_SEPARATOR, 2),
            new Refusal("list", "(", Reason.INNER_LIST_UNCLOSED, 0),
            new Refusal("list", "( ", Reason.INNER_LIST_UNCLOSED, 0),
            new Refusal("list", "1, (2", Reason.INNER_LIST_UNCLOSED, 3),
            new Refusal("list", "(2 ", Reason.INNER_LIST_UNCLOSED, 0),
            new Refusal("dictionary", "a=(1;b", Reason.INNER_LIST_UNCLOSED, 2),
            new Refusal("list", "(1 2", Reason.INNER_LIST_UNCLOSED, 0),
            // §4.2.4: numbers.
            new Refusal("item", "-", Reason.NUMBER_DIGIT, 1),
            new Refusal("item", "-a", Reason.NUMBER_DIGIT, 1),
            new Refusal("item", "--1", Reason.NUMBER_DIGIT, 1),
            new Refusal("item", "- 1", Reason.NUMBER_DIGIT, 1),
            new Refusal("item", "-.5", Reason.NUMBER_DIGIT, 1),
            new Refusal("item", "1234567890123456", Reason.INTEGER_DIGITS, 15),
            new Refusal("item", "-1234567890123456", Reason.INTEGER_DIGITS, 16),
            new Refusal("item", "0000000000000001", Reason.INTEGER_DIGITS, 15),
            new Refusal("item", "1234567890123456.1", Reason.INTEGER_DIGITS, 15),
            new Refusal("list", "1, 99999999999999999999", Reason.INTEGER_DIGITS, 18),
            new Refusal("item", "1234567890123.4", Reason.DECIMAL_INTEGER_DIGITS, 13),
            new Refusal("item", "-123456789012345.6", Reason.DECIMAL_INTEGER_DIGITS, 16),
            new Refusal("item", "1234567890123.", Reason.DECIMAL_INTEGER_DIGITS, 13),
            new Refusal("item", "1.1234", Reason.DECIMAL_FRACTION_DIGITS, 5),
            new Refusal("item", "-1.1234", Reason.DECIMAL_FRACTION_DIGITS, 6),
            new Refusal("item", "123456789012.1234", Reason.DECIMAL_FRACTION_DIGITS, 16),
            new Refusal("item", "1.123456789012345678", Reason.DECIMAL_FRACTION_DIGITS, 5),
            new Refusal("item", "1.", Reason.DECIMAL_NO_FRACTION, 2),
            new Refusal("item", "1.a", Reason.DECIMAL_NO_FRACTION, 2),
            new Refusal("item", "-0.;a", Reason.DECIMAL_NO_FRACTION, 3),
            new Refusal("item", "1..2", Reason.DECIMAL_NO_FRACTION, 2),
            new Refusal("item", "1.2.3", Reason.TRAILING_TEXT, 3),
            // §4.2.5: a String.
            new Refusal("item", "\"\t\"", Reason.STRING_CHARACTER, 1),
            new Refusal("item", "\"a\u007f\"", Reason.STRING_CHARACTER, 2),
            new Refusal("item", "\"\u0000\"", Reason.STRING_CHARACTER, 1),
            new Refusal("item", "\"\\a\"", Reason.STRING_ESCAPE, 1),
            new Refusal("item", "\"a\\", Reason.STRING_ESCAPE, 2),
            new Refusal("item", "\"\\\"", Reason.STRING_UNCLOSED, 0),
            new Refusal("item", "\"abc", Reason.STRING_UNCLOSED, 0),
            new Refusal("list", "1, \"a", Reason.STRING_UNCLOSED, 3),
            // §4.2.7: a Byte Sequence.
            new Refusal("item", ":", Reason.BYTE_SEQUENCE_UNCLOSED, 0),
            new Refusal("item", ":aGVsbG8=", Reason.BYTE_SEQUENCE_UNCLOSED, 0),
            new Refusal("list", "1;a=:YQ==", Reason.BYTE_SEQUENCE_UNCLOSED, 4),
            new Refusal("item", ":aGVs bG8=:", Reason.BYTE_SEQUENCE_CHARACTER, 5),
            new Refusal("item", ":_-Ah:", Reason.BYTE_SEQUENCE_CHARACTER, 1),
            new Refusal("item", ":aGVsbG8.:", Reason.BYTE_SEQUENCE_CHARACTER, 8),
            new Refusal("list", ":YQ==, a:", Reason.BYTE_SEQUENCE_CHARACTER, 5),
            new Refusal("item", ":=aGVsbG8=:", Reason.BYTE_SEQUENCE_PADDING, 1),
            new Refusal("item", ":a=GVsbG8=:", Reason.BYTE_SEQUENCE_PADDING, 2),
            new Refusal("item", ":aGVsbG8==:", Reason.BYTE_SEQUENCE_PADDING, 8),
            new Refusal("item", ":YQ===:", Reason.BYTE_SEQUENCE_PADDING, 3),
            new Refusal("item", ":aGVs=:", Reason.BYTE_SEQUENCE_PADDING, 5),
            new Refusal("item", ":=:", Reason.BYTE_SEQUENCE_PADDING, 1),
            new Refusal("item", ":a:", Reason.BYTE_SEQUENCE_LENGTH, 1),
            new Refusal("item", ":aGVsb:", Reason.BYTE_SEQUENCE_LENGTH, 5),
            new Refusal("item", ":aGVsb===:", Reason.BYTE_SEQUENCE_LENGTH, 5),
            // §4.2.8: a Boolean.
            new Refusal("item", "?", Reason.BOOLEAN_VALUE, 1),
            new Refusal("item", "?2", Reason.BOOLEAN_VALUE, 1),
            new Refusal("item", "? 1", Reason.BOOLEAN_VALUE, 1),
            new Refusal("item", "?10", Reason.TRAILING_TEXT, 2),
            new Refusal("dictionary", "a=?", Reason.BOOLEAN_VALUE, 3),
            // §4.2.9: a Date.
            new Refusal("item", "@", Reason.NUMBER_DIGIT, 1),
            new Refusal("item", "@-", Reason.NUMBER_DIGIT, 2),
            new Refusal("item", "@ 1", Reason.NUMBER_DIGIT, 1),
            new Refusal("item", "@a", Reason.NUMBER_DIGIT, 1),
            new Refusal("item", "@1.5", Reason.DATE_DECIMAL, 2),
            new Refusal("item", "@-12.000", Reason.DATE_DECIMAL, 4),
            new Refusal("item", "@1000000000000000", Reason.INTEGER_DIGITS, 16),
            new Refusal("item", "@1234567890123.5", Reason.DECIMAL_INTEGER_DIGITS, 14),
            // §4.2.10: a Display String.
            new Refusal("item", "%", Reason.DISPLAY_STRING_QUOTE, 1),
            new Refusal("item", "%a", Reason.DISPLAY_STRING_QUOTE, 1),
            new Refusal("item", "%'a'", Reason.DISPLAY_STRING_QUOTE, 1),
            new Refusal("item", "%\"\t\"", Reason.DISPLAY_STRING_CHARACTER, 2),
            new Refusal("item", "%\"a\u007f\"", Reason.DISPLAY_STRING_CHARACTER, 3),
            new Refusal("item", "%\"%C3%BC\"", Reason.DISPLAY_STRING_ESCAPE, 2),
            new Refusal("item", "%\"%\"", Reason.DISPLAY_STRING_ESCAPE, 2),
            new Refusal("item", "%\"%a\"", Reason.DISPLAY_STRING_ESCAPE, 2),
            new Refusal("item", "%\"%a", Reason.DISPLAY_STRING_ESCAPE, 2),
            new Refusal("item", "%\"ab%g0\"", Reason.DISPLAY_STRING_ESCAPE, 4),
            new Refusal("item", "%\"%c3%28\"", Reason.DISPLAY_STRING_UTF8, 2),
            new Refusal("item", "%\"ab%a0%a1\"", Reason.DISPLAY_STRING_UTF8, 4),
            new Refusal("item", "%\"a%e2%82\"", Reason.DISPLAY_STRING_UTF8, 3),
            new Refusal("item", "%\"%ed%a0%80\"", Reason.DISPLAY_STRING_UTF8, 2),
            new Refusal("item", "%\"%c3%bc%f4%90%80%80\"", Reason.DISPLAY_STRING_UTF8, 8),
            new Refusal("item", "%\"%c0%80\"", Reason.DISPLAY_STRING_UTF8, 2),
            new Refusal("item", "%\"%c3%28 %zz\"", Reason.DISPLAY_STRING_ESCAPE, 9),
            new Refusal("item", "%\"", Reason.DISPLAY_STRING_UNCLOSED, 0),
            new Refusal("item", "%\"abc", Reason.DISPLAY_STRING_UNCLOSED, 0),
            new Refusal("list", "1, %\"%c3", Reason.DISPLAY_STRING_UNCLOSED, 3));

    @Test
    void eachRefusalHasItsReasonAndIndex() {
        List<String> wrong = new ArrayList<>();
        Set<Reason> seen = EnumSet.noneOf(Reason.class);
        for (Refusal refusal : REFUSALS) {
            seen.add(refusal.reason());
            String expected = refusal.reason() + " at " + refusal.index();
            String answered = answer(refusal.type(), refusal.text());
            if (!expected.equals(answered)) {
                wrong.add(refusal.type() + " " + escaped(refusal.text()) + ": " + answered + ", not " + expected);
            }
        }
        assertEquals(List.of(), wrong);
        assertEquals(EnumSet.allOf(Reason.class), seen);
    }

    /** A range's index is into the caller's buffer, and its step 1 judges the range alone. */
    @Test
    void aRangeIsRefusedAtTheIndexInTheCallersBuffer() {
        for (Refusal refusal : REFUSALS) {
            String before = "\u00e9(\"";
            String buffer = before + refusal.text() + "\"\u00ff";
            StructuredFieldParser<?> parser = parser(refusal.type());
            StructuredFieldSyntaxException refused = assertThrows(StructuredFieldSyntaxException.class,
                    () -> parser.parse(buffer, before.length(), before.length() + refusal.text().length()));
            assertEquals(refusal.reason() + " at " + (refusal.index() + before.length()),
                    refused.reason() + " at " + refused.index(), refusal::toString);
            StructuredFieldSyntaxException overBuffer = assertThrows(StructuredFieldSyntaxException.class,
                    () -> parser.parse(CharBuffer.wrap(refusal.text())));
            assertEquals(refusal.reason() + " at " + refusal.index(),
                    overBuffer.reason() + " at " + overBuffer.index(), refusal::toString);
        }
    }

    /** {@code tryParse} and {@code isValid} refuse what {@code parse} refuses, and accept what it accepts. */
    @Test
    void theFormsThatDoNotThrowAgreeWithParse() {
        for (Refusal refusal : REFUSALS) {
            switch (refusal.type()) {
                case "item" -> {
                    assertEquals(Optional.empty(), SfItem.tryParse(refusal.text()));
                    assertFalse(SfItem.isValid(refusal.text()));
                }
                case "list" -> {
                    assertEquals(Optional.empty(), SfList.tryParse(refusal.text()));
                    assertFalse(SfList.isValid(refusal.text()));
                }
                default -> {
                    assertEquals(Optional.empty(), SfDictionary.tryParse(refusal.text()));
                    assertFalse(SfDictionary.isValid(refusal.text()));
                }
            }
        }
        assertEquals(Optional.of(SfItem.parse("1;a")), SfItem.tryParse("1;a"));
        assertTrue(SfList.isValid(""));
        assertTrue(SfDictionary.isValid("a, b=?0"));
    }

    /** The same text is a field of one type and not another: the read is told the type. */
    @Test
    void theTypeReadIsTheOneTheCallerNames() {
        assertEquals(SfItem.of(new SfToken("a")), SfItem.parse("a"));
        assertEquals("a", SfList.parse("a").toString());
        assertEquals("a", SfDictionary.parse("a").toString());
        assertEquals(Reason.TRAILING_TEXT, assertThrows(StructuredFieldSyntaxException.class,
                () -> SfItem.parse("a, b")).reason());
        assertEquals(Reason.KEY, assertThrows(StructuredFieldSyntaxException.class,
                () -> SfDictionary.parse("1, 2")).reason());
        assertEquals(Reason.BARE_ITEM, assertThrows(StructuredFieldSyntaxException.class,
                () -> SfItem.parse("")).reason());
        assertEquals(SfList.of(), SfList.parse(""));
        assertEquals(SfDictionary.of(), SfDictionary.parse("   "));
    }

    /** The message states the reason's words and the index, and the detail the words alone. */
    @Test
    void theMessageIsTheIndexAndTheDetail() {
        StructuredFieldSyntaxException refused = assertThrows(StructuredFieldSyntaxException.class,
                () -> SfItem.parse("\"abc"));
        assertEquals("at index 0, the text has a String with no closing '\"'", refused.getMessage());
        assertEquals("has a String with no closing '\"'", refused.detail());
    }

    private static String answer(String type, String text) {
        try {
            return "read " + parser(type).parse(text);
        } catch (StructuredFieldSyntaxException e) {
            return e.reason() + " at " + e.index();
        }
    }

    private static StructuredFieldParser<?> parser(String type) {
        return switch (type) {
            case "item" -> SfItem.parser().build();
            case "list" -> SfList.parser().build();
            default -> SfDictionary.parser().build();
        };
    }

    private static String escaped(String text) {
        StringBuilder out = new StringBuilder();
        text.chars().forEach(c -> out.append(c < 0x20 || c > 0x7E ? String.format("\\u%04x", c) : (char) c));
        return out.toString();
    }
}
