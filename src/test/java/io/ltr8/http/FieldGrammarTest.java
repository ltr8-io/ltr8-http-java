package io.ltr8.http;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import io.ltr8.http.FieldSyntaxException.Reason;
import io.ltr8.vectors.HubSuite;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.CharBuffer;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * RFC 9110 section 5's grammar as {@link FieldGrammar} answers it: every character judged as a {@code tchar}, in a
 * quoted string and in a field value; each {@link Reason} with its index, whole and ranged; the forms that do not
 * throw agreeing with those that do; the writer read back by the reader; and the media type reading its parameters by
 * the same rules. Characters beyond ASCII in the texts are escapes.
 */
class FieldGrammarTest {

    record Refused(String text, Reason reason, int index) {
    }

    private static final String TCHARS = "!#$%&'*+-.^_`|~0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    private static final String PAIR = "\uD835\uDC00";

    static final List<Refused> QUOTED_REFUSED = List.of(
            new Refused("", Reason.NO_OPENING_QUOTE, 0),
            new Refused("abc", Reason.NO_OPENING_QUOTE, 0),
            new Refused(" \"a\"", Reason.NO_OPENING_QUOTE, 0),
            new Refused("\"", Reason.UNCLOSED_QUOTE, 0),
            new Refused("\"abc", Reason.UNCLOSED_QUOTE, 0),
            new Refused("\"a\\\"", Reason.UNCLOSED_QUOTE, 0),
            new Refused("\"a\\", Reason.QUOTED_PAIR, 2),
            new Refused("\"a\\\u0001\"", Reason.QUOTED_PAIR, 2),
            new Refused("\"a\\\u007f\"", Reason.QUOTED_PAIR, 2),
            new Refused("\"\\\u00e9\"", Reason.QUOTED_PAIR, 1),
            new Refused("\"\\" + PAIR + "\"", Reason.QUOTED_PAIR, 1),
            new Refused("\"a\u0000\"", Reason.QUOTED_CHARACTER, 2),
            new Refused("\"a\r\nb\"", Reason.QUOTED_CHARACTER, 2),
            new Refused("\"\u007f\"", Reason.QUOTED_CHARACTER, 1),
            new Refused("\"\u0080\"", Reason.QUOTED_CHARACTER, 1),
            new Refused("\"\u00ff\"", Reason.QUOTED_CHARACTER, 1),
            new Refused("\"\u0100\"", Reason.QUOTED_CHARACTER, 1),
            new Refused("\"ab" + PAIR + "\"", Reason.QUOTED_CHARACTER, 3),
            // Faults are met from the left: a string never closed is refused for a character it may not hold.
            new Refused("\"ab\u0001", Reason.QUOTED_CHARACTER, 3),
            new Refused("\"a\"b", Reason.AFTER_CLOSING_QUOTE, 3),
            new Refused("\"a\" ", Reason.AFTER_CLOSING_QUOTE, 3),
            new Refused("\"\"\"", Reason.AFTER_CLOSING_QUOTE, 2));

    /** Each quoted string and the value it quotes. */
    static final List<List<String>> QUOTED_ACCEPTED = List.of(
            List.of("\"\"", ""),
            List.of("\"abc\"", "abc"),
            List.of("\"a b\tc\"", "a b\tc"),
            List.of("\"a\\\"b\"", "a\"b"),
            List.of("\"a\\\\b\"", "a\\b"),
            List.of("\"\\a\\b\"", "ab"),
            List.of("\"\\ \\\t\"", " \t"),
            List.of("\"(),/:;<=>?@[]{}\"", "(),/:;<=>?@[]{}"),
            List.of("\"\\\\\"", "\\"));

    static final List<Refused> VALUE_REFUSED = List.of(
            new Refused(" ", Reason.LEADING_WHITESPACE, 0),
            new Refused("\t", Reason.LEADING_WHITESPACE, 0),
            new Refused(" a", Reason.LEADING_WHITESPACE, 0),
            new Refused(" a\u0000", Reason.LEADING_WHITESPACE, 0),
            new Refused("a ", Reason.TRAILING_WHITESPACE, 1),
            new Refused("a b \t ", Reason.TRAILING_WHITESPACE, 3),
            new Refused("a\t", Reason.TRAILING_WHITESPACE, 1),
            new Refused("a\rb", Reason.CR_LF_OR_NUL, 1),
            new Refused("a\nb", Reason.CR_LF_OR_NUL, 1),
            new Refused("a\u0000", Reason.CR_LF_OR_NUL, 1),
            new Refused("a\r\n b", Reason.CR_LF_OR_NUL, 1),
            new Refused("\r", Reason.CR_LF_OR_NUL, 0),
            new Refused("a\u0001", Reason.CONTROL, 1),
            new Refused("a\u001f ", Reason.CONTROL, 1),
            new Refused("\u007f", Reason.CONTROL, 0),
            new Refused("a\u000bb", Reason.CONTROL, 1),
            new Refused("\u00e9", Reason.BEYOND_ASCII, 0),
            new Refused("a\u0080", Reason.BEYOND_ASCII, 1),
            new Refused("a\u00ff", Reason.BEYOND_ASCII, 1),
            new Refused("ab" + PAIR, Reason.BEYOND_ASCII, 2),
            new Refused("a\uD800", Reason.BEYOND_ASCII, 1),
            new Refused("a\u00e9\r ", Reason.BEYOND_ASCII, 1));

    static final List<String> VALUE_ACCEPTED = List.of("", "a", "text/html; charset=utf-8", "a \t b", "\"quoted\"",
            "!~", "(),/:;<=>?@[\\]{}", "max-age=0,  no-cache");

    @Test
    void aTcharIsALetterADigitOrOneOfFifteen() {
        StringBuilder found = new StringBuilder();
        for (int c = 0; c <= Character.MAX_CODE_POINT; c++) {
            if (FieldGrammar.isTchar(c)) {
                found.appendCodePoint(c);
            }
        }
        assertEquals(TCHARS.chars().sorted().collect(StringBuilder::new, StringBuilder::appendCodePoint,
                StringBuilder::append).toString(), found.toString());
        assertFalse(FieldGrammar.isTchar(-1));
        assertFalse(FieldGrammar.isTchar('a' + 0x10000));
    }

    @Test
    void aTokenIsOneOrMoreTchar() {
        assertTrue(FieldGrammar.isToken(TCHARS));
        assertTrue(FieldGrammar.isToken("a"));
        assertFalse(FieldGrammar.isToken(""));
        for (char c = 0; c < 0x100; c++) {
            assertEquals(TCHARS.indexOf(c) >= 0, FieldGrammar.isToken("ab" + c + "cd"), "a token holding " + (int) c);
            assertEquals(TCHARS.indexOf(c) >= 0, FieldGrammar.isToken(String.valueOf(c)));
        }
        assertFalse(FieldGrammar.isToken("a" + PAIR));
        assertTrue(FieldGrammar.isToken(" a b ", 1, 2));
        assertFalse(FieldGrammar.isToken(" a b ", 1, 3));
        assertFalse(FieldGrammar.isToken("ab", 1, 1));
        assertTrue(FieldGrammar.isToken(new StringBuilder("x-y"), 0, 3));
    }

    @Test
    void aFieldNameIsAToken() {
        for (char c = 0; c < 0x100; c++) {
            String name = "X-" + c;
            assertEquals(FieldGrammar.isToken(name), FieldGrammar.isFieldName(name), name);
        }
        assertTrue(FieldGrammar.isFieldName("Content-Type"));
        assertFalse(FieldGrammar.isFieldName("Content Type"));
        assertFalse(FieldGrammar.isFieldName("Content-Type:"));
        assertFalse(FieldGrammar.isFieldName(""));
        assertTrue(FieldGrammar.isFieldName("Content-Type: text/html", 0, 12));
        assertFalse(FieldGrammar.isFieldName("Content-Type: text/html", 0, 13));
    }

    @Test
    void aTokensEndsAreFoundEachWay() {
        String text = "a; name=value;x";
        assertEquals(7, FieldGrammar.tokenEnd(text, 3, text.length()));
        assertEquals(3, FieldGrammar.tokenStart(text, 0, 7));
        assertEquals(3, FieldGrammar.tokenStart(text, 3, 7));
        assertEquals(5, FieldGrammar.tokenStart(text, 5, 7));
        assertEquals(1, FieldGrammar.tokenEnd(text, 1, text.length()));
        assertEquals(0, FieldGrammar.tokenStart(text, 0, 1));
        assertEquals(text.length(), FieldGrammar.tokenEnd(text, 14, text.length()));
        assertEquals(10, FieldGrammar.tokenEnd(text, 8, 10));
        assertEquals(0, FieldGrammar.tokenStart("", 0, 0));
        assertEquals(0, FieldGrammar.tokenEnd("", 0, 0));
    }

    /** A field's whitespace is a space and a tab, and no other character {@link Character#isWhitespace} takes. */
    @Test
    void aFieldsWhitespaceIsASpaceAndATab() {
        StringBuilder found = new StringBuilder();
        for (int c = -1; c <= Character.MAX_CODE_POINT; c++) {
            if (FieldGrammar.isOwsChar(c)) {
                found.appendCodePoint(c);
            }
        }
        assertEquals("\t ", found.toString());
        for (char c : new char[] {'\n', '\r', '\u000b', '\f', '\u00a0', '\u2028', '\u3000'}) {
            assertFalse(FieldGrammar.isOwsChar(c), () -> "U+" + Integer.toHexString(c));
        }
    }

    @Test
    void aRunOfWhitespaceIsSteppedPastEachWay() {
        String text = "a, \t b \t,";
        assertEquals(5, FieldGrammar.owsEnd(text, 2, text.length()));
        assertEquals(2, FieldGrammar.owsEnd(text, 2, 2));
        assertEquals(4, FieldGrammar.owsEnd(text, 2, 4));
        assertEquals(1, FieldGrammar.owsEnd(text, 1, text.length()));
        assertEquals(6, FieldGrammar.owsStart(text, 0, 8));
        assertEquals(7, FieldGrammar.owsStart(text, 7, 8));
        assertEquals(2, FieldGrammar.owsStart(text, 0, 5));
        assertEquals(9, FieldGrammar.owsStart(text, 0, 9));
        assertEquals(0, FieldGrammar.owsStart(" \t", 0, 2));
        assertEquals(2, FieldGrammar.owsEnd(new StringBuilder(" \t"), 0, 2));
        assertEquals(2, FieldGrammar.owsEnd(CharBuffer.wrap("x \n"), 1, 3));
        // The media type steps past the whitespace about its separators by the same scan.
        for (String about : List.of("", " ", "\t", " \t ", "\n", " \r")) {
            String spaced = "a" + about + ";";
            assertEquals(FieldGrammar.owsEnd(spaced, 1, spaced.length()),
                    MediaType.skipWhitespace(spaced, 1, spaced.length()), about);
        }
    }

    @Test
    void eachQuotedRefusalHasItsReasonAndIndex() {
        assertEquals(EnumSet.range(Reason.NO_OPENING_QUOTE, Reason.AFTER_CLOSING_QUOTE), QUOTED_REFUSED.stream()
                .map(Refused::reason).collect(Collectors.toCollection(() -> EnumSet.noneOf(Reason.class))));
        assertAll(QUOTED_REFUSED.stream().map(r -> () -> {
            FieldSyntaxException e = assertThrows(FieldSyntaxException.class,
                    () -> FieldGrammar.parseQuotedString(r.text()), r.text());
            assertEquals(r.reason() + " " + r.index(), e.reason() + " " + e.index(), r.text());
            assertEquals("at index " + e.index() + ", the text " + e.detail(), e.getMessage());
            assertEquals(Optional.empty(), FieldGrammar.tryParseQuotedString(r.text()), r.text());
            assertFalse(FieldGrammar.isQuotedString(r.text()), r.text());
            assertRangedAlike(r, (text, from, to) -> FieldGrammar.parseQuotedString(text, from, to));
            // A closing quote after the range: a read past its end would close a string the range leaves open.
            String closed = "\"x" + r.text() + "\"";
            assertFalse(FieldGrammar.isQuotedString(closed, 2, 2 + r.text().length()), r.text());
            assertFalse(FieldGrammar.isQuotedString(new StringBuilder(closed), 2, 2 + r.text().length()), r.text());
            assertEquals(Optional.empty(), FieldGrammar.tryParseQuotedString(closed, 2, 2 + r.text().length()),
                    r.text());
        }));
    }

    @Test
    void aQuotedStringQuotesItsCharactersAndEachEscapedOne() {
        assertAll(QUOTED_ACCEPTED.stream().map(row -> () -> {
            String text = row.get(0);
            String value = row.get(1);
            assertEquals(value, FieldGrammar.parseQuotedString(text), text);
            assertEquals(value, FieldGrammar.parseQuotedString(new StringBuilder(text)), text);
            assertEquals(Optional.of(value), FieldGrammar.tryParseQuotedString(text), text);
            assertTrue(FieldGrammar.isQuotedString(text), text);
            String buffer = "a=" + text + ";";
            assertEquals(value, FieldGrammar.parseQuotedString(buffer, 2, 2 + text.length()), text);
            assertEquals(value, FieldGrammar.parseQuotedString(CharBuffer.wrap(buffer), 2, 2 + text.length()), text);
            assertEquals(Optional.of(value), FieldGrammar.tryParseQuotedString(buffer, 2, 2 + text.length()), text);
            assertTrue(FieldGrammar.isQuotedString(buffer, 2, 2 + text.length()), text);
        }));
    }

    /**
     * Every character, alone and escaped, is judged in a quoted string as a media type's parameter value judges it,
     * since the one reading is both: the field grammar's verdict, reason and index are the media type's.
     */
    @Test
    void aQuotedStringIsJudgedAsAMediaTypesQuotedValueIs() {
        for (char c = 0; c < Character.MAX_VALUE; c++) {
            for (String quoted : new String[] {"\"" + c + "\"", "\"\\" + c + "\"", "\"a" + c}) {
                String mediaType = "a/b;p=" + quoted;
                Optional<String> read = FieldGrammar.tryParseQuotedString(quoted);
                Optional<MediaType> media = MediaTypeFormat.STANDARD.tryReadMediaType(mediaType);
                assertEquals(media.map(m -> m.parameters().get("p")), read, quoted);
                if (read.isEmpty() && media.isEmpty()) {
                    MediaTypeSyntaxException m = assertThrows(MediaTypeSyntaxException.class,
                            () -> MediaTypeFormat.STANDARD.readMediaType(mediaType));
                    FieldSyntaxException f = assertThrows(FieldSyntaxException.class,
                            () -> FieldGrammar.parseQuotedString(quoted));
                    // What follows a closing quote is the media type's separator, and the quoted string's end.
                    String reason = f.reason() == Reason.AFTER_CLOSING_QUOTE ? "SEPARATOR" : f.reason().name();
                    assertEquals(m.reason().name() + " " + (m.index() - 6), reason + " " + f.index(), quoted);
                }
            }
        }
    }

    @Test
    void aValueIsWrittenAsATokenWhereItIsOneAndQuotedOtherwise() {
        assertEquals("utf-8", FieldGrammar.tokenOrQuotedString("utf-8"));
        assertEquals("\"\"", FieldGrammar.tokenOrQuotedString(""));
        assertEquals("\"a b\"", FieldGrammar.tokenOrQuotedString("a b"));
        assertEquals("\"a\\\"b\\\\c\"", FieldGrammar.tokenOrQuotedString("a\"b\\c"));
        assertEquals("\"a/b\"", FieldGrammar.tokenOrQuotedString(new StringBuilder("a/b")));
        assertEquals("\"\t\"", FieldGrammar.tokenOrQuotedString("\t"));
        for (char c = 0; c < 0x100; c++) {
            String value = "x" + c + "y";
            if (c == '\t' || c >= 0x20 && c <= 0x7E) {
                String written = FieldGrammar.tokenOrQuotedString(value);
                assertEquals(FieldGrammar.isToken(value) ? value : FieldGrammar.parseQuotedString(written), value);
                assertEquals(FieldGrammar.isToken(value), !written.startsWith("\""), value);
                assertEquals(MediaTypeFormat.STANDARD.readMediaType("a/b;p=" + written).toString(), "a/b;p=" + written,
                        value);
            } else {
                FieldSyntaxException e = assertThrows(FieldSyntaxException.class,
                        () -> FieldGrammar.tokenOrQuotedString(value));
                assertEquals(Reason.QUOTED_CHARACTER + " 1", e.reason() + " " + e.index());
            }
        }
        FieldSyntaxException e = assertThrows(FieldSyntaxException.class,
                () -> FieldGrammar.tokenOrQuotedString("ab" + PAIR));
        assertEquals(Reason.QUOTED_CHARACTER + " 2", e.reason() + " " + e.index());
    }

    /**
     * The writer's refusal names the first character no quoted string can hold, at every place it can stand: alone,
     * first, last, after a token, after what is escaped and after whitespace, before another such character and
     * before a character the writer takes. The hub's cases hold a writer's reason alone, so its index is held here.
     */
    @Test
    void aValueRefusedForWritingIsRefusedAtItsFirstUnwritableCharacter() {
        List<String> before = List.of("", "a", "ab", "a b", "a\"", "\\", "\t", "x\ty");
        List<String> after = List.of("", "y", "\u0001", "\u00e9", PAIR, "\"");
        List<String> refused = new ArrayList<>();
        for (int c = 0; c <= 0x100; c++) {
            if (c != '\t' && (c < 0x20 || c > 0x7E)) {
                refused.add(String.valueOf((char) c));
            }
        }
        for (char c : new char[] {0x7FF, 0x800, 0xD7FF, 0xD800, 0xDBFF, 0xDC00, 0xDFFF, 0xE000, 0xFEFF, 0xFFFF}) {
            refused.add(String.valueOf(c));
        }
        refused.add(PAIR);
        refused.add("\uDFFF\uD800");
        for (String c : refused) {
            for (String b : before) {
                for (String a : after) {
                    String value = b + c + a;
                    for (CharSequence given : List.<CharSequence>of(value, new StringBuilder(value),
                            CharBuffer.wrap(value))) {
                        FieldSyntaxException e = assertThrows(FieldSyntaxException.class,
                                () -> FieldGrammar.tokenOrQuotedString(given));
                        if (e.reason() != Reason.QUOTED_CHARACTER || e.index() != b.length()) {
                            fail(e.reason() + " at " + e.index() + " of " + HubSuite.show(value) + ", expected "
                                    + Reason.QUOTED_CHARACTER + " at " + b.length());
                        }
                    }
                }
            }
        }
    }

    @Test
    void eachFieldValueRefusalHasItsReasonAndIndex() {
        assertEquals(EnumSet.range(Reason.LEADING_WHITESPACE, Reason.BEYOND_ASCII), VALUE_REFUSED.stream()
                .map(Refused::reason).collect(Collectors.toCollection(() -> EnumSet.noneOf(Reason.class))));
        assertAll(VALUE_REFUSED.stream().map(r -> () -> {
            FieldSyntaxException e = assertThrows(FieldSyntaxException.class,
                    () -> FieldGrammar.parseFieldValue(r.text()), r.text());
            assertEquals(r.reason() + " " + r.index(), e.reason() + " " + e.index(), r.text());
            assertEquals("at index " + e.index() + ", the text " + e.detail(), e.getMessage());
            assertEquals(Optional.empty(), FieldGrammar.tryParseFieldValue(r.text()), r.text());
            assertFalse(FieldGrammar.isFieldValue(r.text()), r.text());
            assertRangedAlike(r, (text, from, to) -> FieldGrammar.parseFieldValue(text, from, to));
            assertFalse(FieldGrammar.isFieldValue("x" + r.text() + "x", 1, 1 + r.text().length()), r.text());
        }));
    }

    @Test
    void aFieldValueIsVisibleAsciiWithWhitespaceWithin() {
        assertAll(VALUE_ACCEPTED.stream().map(text -> () -> {
            assertEquals(text, FieldGrammar.parseFieldValue(text));
            assertEquals(text, FieldGrammar.parseFieldValue(new StringBuilder(text)));
            assertEquals(Optional.of(text), FieldGrammar.tryParseFieldValue(text));
            assertTrue(FieldGrammar.isFieldValue(text), text);
            String buffer = " \r" + text + "\n ";
            assertEquals(text, FieldGrammar.parseFieldValue(buffer, 2, 2 + text.length()));
            assertEquals(Optional.of(text), FieldGrammar.tryParseFieldValue(buffer, 2, 2 + text.length()));
            assertTrue(FieldGrammar.isFieldValue(buffer, 2, 2 + text.length()), text);
        }));
    }

    /** Every UTF-16 unit, U+0000 to U+FFFF and the surrogates among them, between two others, for its verdict and reason. */
    @Test
    void everyCharacterIsJudgedInAFieldValue() {
        for (int unit = 0; unit <= Character.MAX_VALUE; unit++) {
            char c = (char) unit;
            String text = "a" + c + "b";
            Reason expected = c == ' ' || c == '\t' || c >= 0x21 && c <= 0x7E ? null
                    : c == '\r' || c == '\n' || c == 0 ? Reason.CR_LF_OR_NUL
                    : c < 0x20 || c == 0x7F ? Reason.CONTROL : Reason.BEYOND_ASCII;
            assertEquals(expected == null, FieldGrammar.isFieldValue(text), text);
            if (expected != null) {
                FieldSyntaxException e = assertThrows(FieldSyntaxException.class,
                        () -> FieldGrammar.parseFieldValue(text));
                assertEquals(expected + " 1", e.reason() + " " + e.index(), text);
            }
        }
    }

    @Test
    void aRangeOutsideTheTextAndANullAreRefusedAtEntry() {
        List<Executable> misuse = List.of(() -> FieldGrammar.isToken("ab", 1, 3), () -> FieldGrammar.isToken("ab", 2, 1),
                () -> FieldGrammar.tokenEnd("ab", -1, 1), () -> FieldGrammar.tokenStart("ab", 0, 3),
                () -> FieldGrammar.isFieldName("ab", 0, 3), () -> FieldGrammar.parseQuotedString("\"\"", 0, 3),
                () -> FieldGrammar.tryParseQuotedString("\"\"", 0, 3), () -> FieldGrammar.isQuotedString("ab", 3, 3),
                () -> FieldGrammar.parseFieldValue("ab", 0, 3), () -> FieldGrammar.tryParseFieldValue("ab", 0, 3),
                () -> FieldGrammar.isFieldValue("ab", -1, 2), () -> FieldGrammar.owsEnd("ab", 0, 3),
                () -> FieldGrammar.owsStart("ab", 2, 1));
        for (Executable call : misuse) {
            assertThrows(IndexOutOfBoundsException.class, call);
        }
        // A range whose start is after its end, both within the text, which no read of a character would refuse.
        String text = "\"a\"b";
        misuse = List.of(() -> FieldGrammar.isToken(text, 2, 1), () -> FieldGrammar.tokenEnd(text, 2, 1),
                () -> FieldGrammar.tokenStart(text, 2, 1), () -> FieldGrammar.isFieldName(text, 2, 1),
                () -> FieldGrammar.owsEnd(text, 2, 1), () -> FieldGrammar.owsStart(text, 2, 1),
                () -> FieldGrammar.parseQuotedString(text, 2, 0), () -> FieldGrammar.tryParseQuotedString(text, 2, 0),
                () -> FieldGrammar.isQuotedString(text, 2, 0), () -> FieldGrammar.parseFieldValue(text, 2, 1),
                () -> FieldGrammar.tryParseFieldValue(text, 2, 1), () -> FieldGrammar.isFieldValue(text, 2, 1));
        for (Executable call : misuse) {
            assertThrows(IndexOutOfBoundsException.class, call);
        }
        List<Executable> nulls = List.of(() -> FieldGrammar.isToken(null), () -> FieldGrammar.isToken(null, 0, 0),
                () -> FieldGrammar.tokenEnd(null, 0, 0), () -> FieldGrammar.tokenStart(null, 0, 0),
                () -> FieldGrammar.isFieldName(null), () -> FieldGrammar.parseQuotedString(null),
                () -> FieldGrammar.tryParseQuotedString(null), () -> FieldGrammar.isQuotedString(null),
                () -> FieldGrammar.tokenOrQuotedString(null), () -> FieldGrammar.parseFieldValue(null),
                () -> FieldGrammar.tryParseFieldValue(null), () -> FieldGrammar.isFieldValue(null),
                () -> FieldGrammar.owsEnd(null, 0, 0), () -> FieldGrammar.owsStart(null, 0, 0));
        for (Executable call : nulls) {
            assertThrows(NullPointerException.class, call);
        }
    }

    /**
     * A refusal holds nothing of the text, as every refusal of the library does. The texts are of upper-case letters
     * no message spells, so that any three characters of one in a message are a piece of it.
     */
    @Test
    void aRefusalHoldsNothingOfTheText() {
        List<FieldSyntaxException> refusals = new ArrayList<>();
        for (String text : List.of("QZXW", "\"QZXW", "\"QZX\\", "\"QZX\u0001\"", "\"QZX\"WKV")) {
            refusals.add(assertThrows(FieldSyntaxException.class, () -> FieldGrammar.parseQuotedString(text)));
            refusals.add(assertThrows(FieldSyntaxException.class,
                    () -> FieldGrammar.parseQuotedString("QZ" + text, 2, 2 + text.length())));
        }
        for (String text : List.of(" QZXW", "QZXW ", "QZX\rWKV", "QZX\u0001WKV", "QZX\u00e9WKV")) {
            refusals.add(assertThrows(FieldSyntaxException.class, () -> FieldGrammar.parseFieldValue(text)));
            refusals.add(assertThrows(FieldSyntaxException.class,
                    () -> FieldGrammar.parseFieldValue(new StringBuilder("QZ" + text), 2, 2 + text.length())));
        }
        refusals.add(assertThrows(FieldSyntaxException.class, () -> FieldGrammar.tokenOrQuotedString("QZX\u0001WKV")));
        Set<Reason> reasons = EnumSet.noneOf(Reason.class);
        for (FieldSyntaxException refused : refusals) {
            assertNull(refused.getCause());
            for (String said : List.of(refused.getMessage(), refused.toString(), refused.detail(),
                    String.valueOf(refused.reason()))) {
                for (String piece : List.of("QZX", "ZXW", "XWK", "WKV")) {
                    assertFalse(said.contains(piece), () -> said + " holds " + piece);
                }
            }
            reasons.add(refused.reason());
        }
        assertEquals(EnumSet.allOf(Reason.class), reasons);
        Set<String> fields = new TreeSet<>();
        for (Field field : FieldSyntaxException.class.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers())) {
                fields.add(field.getType().getSimpleName() + " " + field.getName());
            }
        }
        assertEquals(Set.of("Reason reason", "int index"), fields);
    }

    @Test
    void theDetailIsAPredicateOnTheText() {
        assertEquals("at index 0, the text has a quoted string with no closing '\"'",
                assertThrows(FieldSyntaxException.class, () -> FieldGrammar.parseQuotedString("\"a")).getMessage());
        assertEquals("at index 3, the text holds a CR, an LF or a NUL, which no field value may hold",
                assertThrows(FieldSyntaxException.class, () -> FieldGrammar.parseFieldValue("abc\n")).getMessage());
        assertEquals(10, Set.of(Reason.values()).stream().map(reason -> new FieldSyntaxException(reason, 0).detail())
                .collect(Collectors.toSet()).size());
    }

    /**
     * An index beyond 16 bits, and one near the largest an {@code int} holds, is answered whole: each reason's, and
     * each scan's. The text is computed, a character an index, so that it holds no array of its length.
     */
    @Test
    void anIndexBeyondSixteenBitsIsAnsweredWhole() {
        int largest = Integer.MAX_VALUE;
        List<Refused> quoted = List.of(new Refused("x", Reason.NO_OPENING_QUOTE, 0),
                new Refused("\"ab", Reason.UNCLOSED_QUOTE, 0), new Refused("\"a\\\u0001\"", Reason.QUOTED_PAIR, 2),
                new Refused("\"a\u0001\"", Reason.QUOTED_CHARACTER, 2),
                new Refused("\"a\"b", Reason.AFTER_CLOSING_QUOTE, 3));
        List<Refused> values = List.of(new Refused(" a", Reason.LEADING_WHITESPACE, 0),
                new Refused("a ", Reason.TRAILING_WHITESPACE, 1), new Refused("a\rb", Reason.CR_LF_OR_NUL, 1),
                new Refused("a\u0001b", Reason.CONTROL, 1), new Refused("a\u00e9b", Reason.BEYOND_ASCII, 1));
        for (int at : new int[] {0x10000, 0x1FFFF, 0x12345678, largest - 16}) {
            for (Refused r : quoted) {
                Computed text = new Computed(largest, at, r.text(), 'a');
                FieldSyntaxException e = assertThrows(FieldSyntaxException.class,
                        () -> FieldGrammar.parseQuotedString(text, at, at + r.text().length()), r.text());
                assertEquals(r.reason() + " " + ((long) at + r.index()), e.reason() + " " + e.index(), r.text());
            }
            for (Refused r : values) {
                Computed text = new Computed(largest, at, r.text(), 'a');
                FieldSyntaxException e = assertThrows(FieldSyntaxException.class,
                        () -> FieldGrammar.parseFieldValue(text, at, at + r.text().length()), r.text());
                assertEquals(r.reason() + " " + ((long) at + r.index()), e.reason() + " " + e.index(), r.text());
            }
            assertEquals(at + 2, FieldGrammar.tokenEnd(new Computed(largest, at, "ab;", 'a'), at, at + 3));
            assertEquals(at + 1, FieldGrammar.tokenStart(new Computed(largest, at, ";ab", 'a'), at, at + 3));
            assertEquals(at + 2, FieldGrammar.owsEnd(new Computed(largest, at, " \tx", ' '), at, at + 3));
            assertEquals(at + 1, FieldGrammar.owsStart(new Computed(largest, at, "x \t", ' '), at, at + 3));
            FieldSyntaxException e = assertThrows(FieldSyntaxException.class,
                    () -> FieldGrammar.tokenOrQuotedString(new Computed(at + 2, at, "\u0001", 'a')));
            assertEquals(Reason.QUOTED_CHARACTER + " " + at, e.reason() + " " + e.index());
        }
        // A scan over the whole of the longest text answers its length, and its start.
        assertEquals(largest, FieldGrammar.tokenEnd(new Computed(largest, 0, "", 'a'), 0, largest));
        assertEquals(0, FieldGrammar.owsStart(new Computed(largest, 0, "", ' '), 0, largest));
    }

    /**
     * A {@code \} that is the last character of a quoted string ending at the largest index an {@code int} holds, or
     * just under it, takes nothing past the end: every question that reads a quoted string answers it as unclosed, or
     * refuses its {@code \}, and none steps an index past {@code Integer.MAX_VALUE}. The text is computed.
     */
    @Test
    void aBackslashLastAtTheLargestIndexTakesNothingPastTheEnd() {
        for (int length : new int[] {Integer.MAX_VALUE, Integer.MAX_VALUE - 1}) {
            int from = length - 3;
            Computed quoted = new Computed(length, from, "\"a\\", 'a');
            assertEquals(from, FieldGrammar.listElementStart(quoted, from, length));
            assertEquals(length, FieldGrammar.listElementEnd(quoted, from, length));
            assertFalse(FieldGrammar.isQuotedString(quoted, from, length));
            assertEquals(Optional.empty(), FieldGrammar.tryParseQuotedString(quoted, from, length));
            FieldSyntaxException e = assertThrows(FieldSyntaxException.class,
                    () -> FieldGrammar.parseQuotedString(quoted, from, length));
            assertEquals(Reason.QUOTED_PAIR + " " + (length - 1), e.reason() + " " + e.index());
            int start = length - 9;
            Computed range = new Computed(length, start, "a/b;c=\"d\\", 'a');
            MediaTypeSyntaxException type = assertThrows(MediaTypeSyntaxException.class,
                    () -> MediaTypeFormat.STANDARD.readMediaType(range, start, length));
            assertEquals(MediaTypeSyntaxException.Reason.QUOTED_PAIR + " " + (length - 1),
                    type.reason() + " " + type.index());
            for (Executable read : List.<Executable>of(() -> AcceptFormat.STANDARD.readAccept(range, start, length),
                    () -> AcceptFormat.STANDARD.readMediaRange(range, start, length))) {
                AcceptSyntaxException accept = assertThrows(AcceptSyntaxException.class, read);
                assertEquals(AcceptSyntaxException.Reason.QUOTED_PAIR + " " + (length - 1),
                        accept.reason() + " " + accept.index());
            }
            assertEquals(Optional.empty(), AcceptFormat.STANDARD.tryReadMediaRange(range, start, length));
        }
    }

    /** The writer's capacity is its value's length and two quotes, and never an {@code int} that has overflowed. */
    @Test
    void theWritersCapacityNeverOverflows() {
        assertEquals(2, FieldGrammar.quotedCapacity(0));
        assertEquals(Integer.MAX_VALUE, FieldGrammar.quotedCapacity(Integer.MAX_VALUE - 2));
        assertEquals(Integer.MAX_VALUE - 1, FieldGrammar.quotedCapacity(Integer.MAX_VALUE - 1));
        assertEquals(Integer.MAX_VALUE, FieldGrammar.quotedCapacity(Integer.MAX_VALUE));
    }

    /**
     * A text of {@code length} characters, each {@code fill} but {@code tail}, which stands at {@code at}. It is
     * computed a character an index, and holds no array of its length.
     */
    private record Computed(int length, int at, String tail, char fill) implements CharSequence {

        @Override
        public char charAt(int index) {
            Objects.checkIndex(index, length);
            return index >= at && index - at < tail.length() ? tail.charAt(index - at) : fill;
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            Objects.checkFromToIndex(start, end, length);
            StringBuilder built = new StringBuilder(end - start);
            for (int i = start; i < end; i++) {
                built.append(charAt(i));
            }
            return built.toString();
        }

        @Override
        public String toString() {
            return "a computed text of " + length + " characters";
        }
    }

    /** A function of a range, as the ranged forms are. */
    private interface Ranged {
        Object read(CharSequence text, int from, int to);
    }

    /** The refusal of {@code r}'s text within a larger buffer, at its index moved by where the range begins. */
    private static void assertRangedAlike(Refused r, Ranged read) {
        for (Function<String, CharSequence> sequence : List.<Function<String, CharSequence>>of(s -> s,
                StringBuilder::new, CharBuffer::wrap)) {
            String buffer = "\"x" + r.text() + "\"x";
            FieldSyntaxException e = assertThrows(FieldSyntaxException.class,
                    () -> read.read(sequence.apply(buffer), 2, 2 + r.text().length()), r.text());
            assertEquals(r.reason() + " " + (r.index() + 2), e.reason() + " " + e.index(), r.text());
        }
    }
}
