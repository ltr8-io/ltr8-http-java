package io.ltr8.http.structured;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.ltr8.http.structured.StructuredFieldValueException.Reason;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * The values a caller builds: each refuses, as it is made, what §4.1 could not write, with its reason and a message
 * that holds nothing of it; each writes §4.1's text; and each is immutable and equal by its content, the order of a
 * map's keys included.
 */
class ValueTest {

    private record Made(String what, Supplier<Object> make, Reason reason, String message) {
    }

    private static final List<Made> REFUSED = List.of(
            new Made("a key that is empty", () -> Parameters.of().with("", new SfInteger(1)), Reason.KEY,
                    "a key begins with a lower-case letter or '*', and this one is empty"),
            new Made("a key with a capital first", () -> SfDictionary.of().with("Ab", SfItem.of(new SfInteger(1))),
                    Reason.KEY, "a key begins with a lower-case letter or '*', and this one does not"),
            new Made("a key with a digit first", () -> Parameters.of(map("1a", new SfInteger(1))), Reason.KEY,
                    "a key begins with a lower-case letter or '*', and this one does not"),
            new Made("a key with a capital", () -> SfDictionary.of(map("aB", SfItem.of(new SfInteger(1)))),
                    Reason.KEY, "a key holds lower-case letters, digits and _ - . * alone, and this one holds another "
                    + "at index 1"),
            new Made("a key beyond ASCII", () -> Parameters.of().with("a\u00e9", new SfInteger(1)), Reason.KEY,
                    "a key holds lower-case letters, digits and _ - . * alone, and this one holds another at index 1"),
            new Made("an Integer of sixteen digits", () -> new SfInteger(1_000_000_000_000_000L),
                    Reason.INTEGER_RANGE,
                    "an Integer is from -999,999,999,999,999 to 999,999,999,999,999, and this one is not"),
            new Made("a negative Integer of sixteen digits", () -> new SfInteger(-1_000_000_000_000_000L),
                    Reason.INTEGER_RANGE,
                    "an Integer is from -999,999,999,999,999 to 999,999,999,999,999, and this one is not"),
            new Made("the least long", () -> new SfInteger(Long.MIN_VALUE), Reason.INTEGER_RANGE,
                    "an Integer is from -999,999,999,999,999 to 999,999,999,999,999, and this one is not"),
            new Made("a Decimal of thirteen digits", () -> new SfDecimal(new BigDecimal("1000000000000")),
                    Reason.DECIMAL_RANGE, "a Decimal has at most 12 digits before its point once rounded to three "
                    + "places, and this one has more"),
            new Made("a Decimal that rounds to thirteen digits", () -> new SfDecimal(new BigDecimal(
                    "-999999999999.9995")), Reason.DECIMAL_RANGE, "a Decimal has at most 12 digits before its point "
                    + "once rounded to three places, and this one has more"),
            new Made("a Decimal of a vast exponent", () -> new SfDecimal(new BigDecimal("1e999999999")),
                    Reason.DECIMAL_RANGE, "a Decimal has at most 12 digits before its point once rounded to three "
                    + "places, and this one has more"),
            new Made("a String with a tab", () -> new SfString("a\tb"), Reason.STRING_CHARACTER,
                    "a String holds the characters U+0020 to U+007E alone, and this one holds another at index 1"),
            new Made("a String beyond ASCII", () -> new SfString("\u00fc"), Reason.STRING_CHARACTER,
                    "a String holds the characters U+0020 to U+007E alone, and this one holds another at index 0"),
            new Made("a String with DEL", () -> new SfString("ab\u007f"), Reason.STRING_CHARACTER,
                    "a String holds the characters U+0020 to U+007E alone, and this one holds another at index 2"),
            new Made("an empty Token", () -> new SfToken(""), Reason.TOKEN,
                    "a Token begins with a letter or '*', and this one is empty"),
            new Made("a Token with a digit first", () -> new SfToken("1a"), Reason.TOKEN,
                    "a Token begins with a letter or '*', and this one does not"),
            new Made("a Token with a space", () -> new SfToken("a b"), Reason.TOKEN,
                    "a Token holds RFC 9110's tchar, ':' and '/' alone, and this one holds another at index 1"),
            new Made("a Token with a quote", () -> new SfToken("a\""), Reason.TOKEN,
                    "a Token holds RFC 9110's tchar, ':' and '/' alone, and this one holds another at index 1"),
            new Made("a Date with a fraction", () -> new SfDate(Instant.ofEpochSecond(1, 1)), Reason.DATE_RANGE,
                    "a Date is a whole number of seconds from -999,999,999,999,999 to 999,999,999,999,999 after "
                    + "1970-01-01T00:00:00Z, and this one is not"),
            new Made("a Date past fifteen digits", () -> new SfDate(Instant.ofEpochSecond(1_000_000_000_000_000L)),
                    Reason.DATE_RANGE, "a Date is a whole number of seconds from -999,999,999,999,999 to "
                    + "999,999,999,999,999 after 1970-01-01T00:00:00Z, and this one is not"),
            new Made("a Date before fifteen digits", () -> new SfDate(Instant.ofEpochSecond(-1_000_000_000_000_000L)),
                    Reason.DATE_RANGE, "a Date is a whole number of seconds from -999,999,999,999,999 to "
                    + "999,999,999,999,999 after 1970-01-01T00:00:00Z, and this one is not"),
            new Made("a Display String with a lone surrogate", () -> new SfDisplayString("a\ud800"),
                    Reason.DISPLAY_STRING_SURROGATE,
                    "a Display String holds Unicode scalar values alone, and this one holds a lone surrogate at index 1"),
            new Made("a Display String with a low surrogate first", () -> new SfDisplayString("\udc00\ud83d\ude00"),
                    Reason.DISPLAY_STRING_SURROGATE,
                    "a Display String holds Unicode scalar values alone, and this one holds a lone surrogate at index 0"));

    @Test
    void eachValueThatCouldNotBeWrittenIsRefusedAsItIsMade() {
        Set<Reason> seen = EnumSet.noneOf(Reason.class);
        List<String> wrong = new ArrayList<>();
        for (Made made : REFUSED) {
            try {
                Object value = made.make().get();
                wrong.add(made.what() + ": made " + value);
            } catch (StructuredFieldValueException e) {
                seen.add(e.reason());
                assertNull(e.getCause());
                if (e.reason() != made.reason() || !e.getMessage().equals(made.message())) {
                    wrong.add(made.what() + ": " + e.reason() + ", " + e.getMessage());
                }
            }
        }
        assertEquals(List.of(), wrong);
        assertEquals(EnumSet.allOf(Reason.class), seen);
    }

    @Test
    void theBoundsOfEachValueAreMade() {
        assertEquals("999999999999999", new SfInteger(999_999_999_999_999L).toString());
        assertEquals("-999999999999999", new SfInteger(-999_999_999_999_999L).toString());
        assertEquals("999999999999.999", new SfDecimal(new BigDecimal("999999999999.999")).toString());
        assertEquals("-999999999999.999", new SfDecimal(new BigDecimal("-999999999999.9994")).toString());
        assertEquals("@999999999999999", new SfDate(Instant.ofEpochSecond(999_999_999_999_999L)).toString());
        assertEquals("@-999999999999999", new SfDate(Instant.ofEpochSecond(-999_999_999_999_999L)).toString());
        assertEquals("\" ~\"", new SfString(" ~").toString());
        assertEquals("*a:/!#$%&'*+-.^_`|~9Z", new SfToken("*a:/!#$%&'*+-.^_`|~9Z").toString());
        assertEquals(";*a_-.*9", Parameters.of().with("*a_-.*9", new SfBoolean(true)).toString());
    }

    /** §4.1.5 rounds to three places, the even digit where it is midway, and writes no trailing zero but one. */
    @Test
    void aDecimalIsHeldAsItIsWritten() {
        Map<String, String> written = new LinkedHashMap<>();
        written.put("1.5", "1.5");
        written.put("1.50", "1.5");
        written.put("2", "2.0");
        written.put("100", "100.0");
        written.put("1E+2", "100.0");
        written.put("0", "0.0");
        written.put("-0.0", "0.0");
        written.put("-0.0004", "0.0");
        written.put("-0.0005", "0.0");
        written.put("-0.00051", "-0.001");
        written.put("0.0015", "0.002");
        written.put("0.0025", "0.002");
        written.put("0.0005", "0.0");
        written.put("0.00049999999999999999999", "0.0");
        written.put("1e-999999999", "0.0");
        written.put("9.9995", "10.0");
        written.put("-1.0105", "-1.01");
        written.put("0.125", "0.125");
        written.put("12.010", "12.01");
        written.put("999999999999.9994", "999999999999.999");
        for (Map.Entry<String, String> each : written.entrySet()) {
            SfDecimal decimal = new SfDecimal(new BigDecimal(each.getKey()));
            assertEquals(each.getValue(), decimal.toString(), each.getKey());
            assertEquals(new BigDecimal(each.getValue()), decimal.value(), each.getKey());
            assertEquals(new SfDecimal(new BigDecimal(each.getValue())), decimal, each.getKey());
        }
        assertEquals(new SfDecimal(new BigDecimal("1.5")), new SfDecimal(new BigDecimal("1.500")));
        assertNotEquals(new SfDecimal(new BigDecimal("1.5")), new SfDecimal(new BigDecimal("1.501")));
    }

    @Test
    void eachBareItemWritesItsText() {
        assertEquals("42", new SfInteger(42).toString());
        assertEquals("-42", new SfInteger(-42).toString());
        assertEquals("0", new SfInteger(-0).toString());
        assertEquals("\"a \\\"b\\\" \\\\ c\"", new SfString("a \"b\" \\ c").toString());
        assertEquals("\"\"", new SfString("").toString());
        assertEquals("text/html", new SfToken("text/html").toString());
        assertEquals("::", new SfByteSequence(new byte[0]).toString());
        assertEquals(":YQ==:", new SfByteSequence(new byte[] {'a'}).toString());
        assertEquals(":YWI=:", new SfByteSequence(new byte[] {'a', 'b'}).toString());
        assertEquals(":YWJj:", new SfByteSequence(new byte[] {'a', 'b', 'c'}).toString());
        assertEquals(":/+8=:", new SfByteSequence(new byte[] {(byte) 0xFF, (byte) 0xEF}).toString());
        assertEquals("?1", new SfBoolean(true).toString());
        assertEquals("?0", new SfBoolean(false).toString());
        assertEquals("@1659578233", new SfDate(Instant.ofEpochSecond(1_659_578_233)).toString());
        assertEquals("@-1", new SfDate(Instant.ofEpochSecond(-1)).toString());
        assertEquals("%\"f%c3%bc%c3%bc %25 %22 \\ %0a %7f %f0%9f%98%80\"",
                new SfDisplayString("f\u00fc\u00fc % \" \\ \n \u007f \ud83d\ude00").toString());
        assertEquals("%\"\"", new SfDisplayString("").toString());
    }

    @Test
    void eachContainerWritesItsText() {
        Parameters parameters = Parameters.of().with("a", new SfInteger(1)).with("b", new SfBoolean(true))
                .with("c", new SfBoolean(false));
        assertEquals(";a=1;b;c=?0", parameters.toString());
        assertEquals("", Parameters.of().toString());
        SfItem item = new SfItem(new SfToken("abc"), parameters);
        assertEquals("abc;a=1;b;c=?0", item.toString());
        InnerList inner = new InnerList(List.of(SfItem.of(new SfInteger(1)), item), Parameters.of().with("q",
                new SfDecimal(new BigDecimal("0.5"))));
        assertEquals("(1 abc;a=1;b;c=?0);q=0.5", inner.toString());
        assertEquals("()", InnerList.of().toString());
        assertEquals("1, (1 abc;a=1;b;c=?0);q=0.5, ()", SfList.of(SfItem.of(new SfInteger(1)), inner,
                InnerList.of()).toString());
        assertEquals("", SfList.of().toString());
        SfDictionary dictionary = SfDictionary.of().with("u", SfItem.of(new SfInteger(3)))
                .with("i", SfItem.of(new SfBoolean(true)))
                .with("t", new SfItem(new SfBoolean(true), Parameters.of().with("x", new SfString("y"))))
                .with("f", SfItem.of(new SfBoolean(false)))
                .with("l", inner);
        assertEquals("u=3, i, t;x=\"y\", f=?0, l=(1 abc;a=1;b;c=?0);q=0.5", dictionary.toString());
        assertEquals("", SfDictionary.of().toString());
        assertEquals(dictionary, SfDictionary.parse(dictionary.toString()));
    }

    /** RFC 9651's Priority (RFC 9218), a Dictionary, as the README reads and writes it. */
    @Test
    void priorityIsReadAndWritten() {
        SfDictionary priority = SfDictionary.parse("u=3, i");
        long urgency = priority.get("u").orElse(null) instanceof SfItem(SfInteger(long u), Parameters p)
                && u >= 0 && u <= 7 ? u : 3;
        boolean incremental = priority.get("i").orElse(null) instanceof SfItem(SfBoolean(boolean i), Parameters p)
                && i;
        assertEquals(3, urgency);
        assertEquals(true, incremental);
        assertEquals("u=5, i", SfDictionary.of().with("u", SfItem.of(new SfInteger(5)))
                .with("i", SfItem.of(new SfBoolean(true))).toString());
    }

    /** RFC 9211's Cache-Status, a List of Tokens and Strings with parameters, as the README reads and writes it. */
    @Test
    void cacheStatusIsReadAndWritten() {
        SfList status = SfList.parse("ExampleCache; hit, Origin; fwd=uri-miss; stored, \"CDN Company\"; ttl=376");
        List<String> said = new ArrayList<>();
        for (Member member : status.members()) {
            if (member instanceof SfItem(BareItem cache, Parameters parameters)) {
                boolean hit = parameters.get("hit").orElse(null) instanceof SfBoolean(boolean b) && b;
                String forward = parameters.get("fwd").orElse(null) instanceof SfToken(String fwd) ? fwd : "-";
                said.add(cache + " " + hit + " " + forward);
            }
        }
        assertEquals(List.of("ExampleCache true -", "Origin false uri-miss", "\"CDN Company\" false -"), said);
        assertEquals("ExampleCache;hit, Origin;fwd=uri-miss;stored, \"CDN Company\";ttl=376", status.toString());
        SfList written = SfList.of(new SfItem(new SfToken("ExampleCache"), Parameters.of().with("hit",
                new SfBoolean(true)).with("ttl", new SfInteger(376))));
        assertEquals("ExampleCache;hit;ttl=376", written.toString());
    }

    /** A map's keys are its order: equal where keys and values are equal in order, and a key given again in place. */
    @Test
    void aMapIsOrderedAndReadByKeyAndByIndex() {
        Parameters ab = Parameters.of().with("a", new SfInteger(1)).with("b", new SfInteger(2));
        Parameters ba = Parameters.of().with("b", new SfInteger(2)).with("a", new SfInteger(1));
        assertNotEquals(ab, ba);
        assertEquals(ab, Parameters.of(map("a", new SfInteger(1), "b", new SfInteger(2))));
        assertEquals(ab.hashCode(), Parameters.of(map("a", new SfInteger(1), "b", new SfInteger(2))).hashCode());
        assertEquals(ab.asMap(), ba.asMap());
        assertEquals(";a=3;b=2", ab.with("a", new SfInteger(3)).toString());
        assertEquals(";a=1;b=2", ab.toString());
        assertEquals(2, ab.size());
        assertEquals("b", ab.key(1));
        assertEquals(new SfInteger(2), ab.value(1));
        assertEquals(Optional.of(new SfInteger(1)), ab.get("a"));
        assertEquals(Optional.empty(), ab.get("A"));
        assertThrows(IndexOutOfBoundsException.class, () -> ab.key(2));
        assertThrows(UnsupportedOperationException.class, () -> ab.asMap().put("c", new SfInteger(3)));
        assertSame(Parameters.of(), Parameters.of(new LinkedHashMap<>()));

        SfDictionary dictionary = SfDictionary.parse("a=1, b=2, a=3");
        assertEquals("a=3, b=2", dictionary.toString());
        assertEquals("a", dictionary.key(0));
        assertEquals(SfItem.of(new SfInteger(3)), dictionary.value(0));
        assertEquals(Optional.of(SfItem.of(new SfInteger(2))), dictionary.get("b"));
        assertNotEquals(dictionary, SfDictionary.parse("b=2, a=3"));
        assertEquals(dictionary, SfDictionary.parse("a=3,b=2"));
        assertThrows(UnsupportedOperationException.class, () -> dictionary.asMap().clear());
        assertEquals("a;b=1;c=2", SfItem.parse("a;b=1;c=2").toString());
        assertEquals("a;b=3;c=2", SfItem.parse("a;b=1;c=2;b=3").toString());
    }

    /** A map given by a caller is copied, so a change to it after changes nothing. */
    @Test
    void aValueIsCopiedFromWhatTheCallerGives() {
        LinkedHashMap<String, BareItem> given = new LinkedHashMap<>(Map.of("a", new SfInteger(1)));
        Parameters parameters = Parameters.of(given);
        given.put("b", new SfInteger(2));
        assertEquals(";a=1", parameters.toString());
        List<Member> members = new ArrayList<>(List.of(SfItem.of(new SfInteger(1))));
        SfList list = new SfList(members);
        members.add(SfItem.of(new SfInteger(2)));
        assertEquals("1", list.toString());
        assertThrows(UnsupportedOperationException.class, () -> list.members().add(SfItem.of(new SfInteger(3))));
        byte[] octets = {1, 2, 3};
        SfByteSequence bytes = new SfByteSequence(octets);
        octets[0] = 9;
        assertEquals(1, bytes.octetAt(0));
        bytes.value()[1] = 9;
        assertArrayEquals(new byte[] {1, 2, 3}, bytes.value());
        assertEquals(3, bytes.length());
        assertEquals(new SfByteSequence(new byte[] {1, 2, 3}), bytes);
        assertEquals(new SfByteSequence(new byte[] {1, 2, 3}).hashCode(), bytes.hashCode());
        assertNotEquals(new SfByteSequence(new byte[] {1, 2}), bytes);
    }

    @Test
    void nullIsRefusedAsNullAndNotAsAValue() {
        assertThrows(NullPointerException.class, () -> new SfString(null));
        assertThrows(NullPointerException.class, () -> new SfToken(null));
        assertThrows(NullPointerException.class, () -> new SfDecimal(null));
        assertThrows(NullPointerException.class, () -> new SfDate(null));
        assertThrows(NullPointerException.class, () -> new SfDisplayString(null));
        assertThrows(NullPointerException.class, () -> new SfByteSequence(null));
        assertThrows(NullPointerException.class, () -> new SfItem(null, Parameters.of()));
        assertThrows(NullPointerException.class, () -> new SfItem(new SfInteger(1), null));
        assertThrows(NullPointerException.class, () -> new InnerList(null, Parameters.of()));
        assertThrows(NullPointerException.class, () -> new SfList(null));
        assertThrows(NullPointerException.class, () -> Parameters.of().with("a", null));
        assertThrows(NullPointerException.class, () -> Parameters.of().with(null, new SfInteger(1)));
        assertThrows(NullPointerException.class, () -> SfDictionary.of().get(null));
        Map<String, BareItem> withNull = new LinkedHashMap<>();
        withNull.put("a", null);
        assertThrows(NullPointerException.class, () -> Parameters.of((LinkedHashMap<String, BareItem>) withNull));
    }

    private static <V> LinkedHashMap<String, V> map(Object... pairs) {
        LinkedHashMap<String, V> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            @SuppressWarnings("unchecked")
            V value = (V) pairs[i + 1];
            map.put((String) pairs[i], value);
        }
        return map;
    }
}
