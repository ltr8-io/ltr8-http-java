package io.ltr8.http;

import io.ltr8.http.MediaTypeSyntaxException.Reason;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Each {@link Reason} with the index it reports, the forms that do not throw agreeing with
 * {@link MediaTypeFormat#readMediaType}, and the sentence a refusal carries. Characters beyond ASCII in the texts read
 * are escapes.
 */
class SyntaxReasonTest {

    record Refused(String text, Reason reason, int index) {
    }

    private static final String LONG = "x".repeat(128);
    private static final String PAIR = "\uD835\uDC00";

    static final List<Refused> REFUSED = List.of(
            new Refused("texthtml", Reason.NO_SLASH, -1),
            new Refused("", Reason.NO_SLASH, -1),
            new Refused("*/*", Reason.MEDIA_RANGE, 0),
            new Refused("*/html", Reason.MEDIA_RANGE, 0),
            new Refused("text/*", Reason.MEDIA_RANGE, 5),
            new Refused(LONG + "/*", Reason.MEDIA_RANGE, 129),
            new Refused("-text/*", Reason.MEDIA_RANGE, 6),
            // The index counts UTF-16 units: the type is one character and two of them.
            new Refused(PAIR + "/*", Reason.MEDIA_RANGE, 3),
            new Refused("/html", Reason.TYPE_LENGTH, 0),
            new Refused(LONG + "/html", Reason.TYPE_LENGTH, 0),
            new Refused("-text/html", Reason.TYPE_CHARACTER, 0),
            new Refused("te xt/html", Reason.TYPE_CHARACTER, 2),
            new Refused("-text/", Reason.TYPE_CHARACTER, 0),
            new Refused("-text/-html", Reason.TYPE_CHARACTER, 0),
            new Refused("/", Reason.TYPE_LENGTH, 0),
            new Refused("t\u00e9xt/html", Reason.TYPE_CHARACTER, 1),
            new Refused("text/", Reason.SUBTYPE_LENGTH, 5),
            new Refused("text/;a=b", Reason.SUBTYPE_LENGTH, 5),
            new Refused("text/" + LONG, Reason.SUBTYPE_LENGTH, 5),
            // A name's length counts code points: 127 of them here, the last a surrogate pair.
            new Refused("x".repeat(126) + PAIR + "/html", Reason.TYPE_CHARACTER, 126),
            new Refused("text/" + "y".repeat(126) + PAIR, Reason.SUBTYPE_CHARACTER, 131),
            new Refused(PAIR.repeat(127) + "/html", Reason.TYPE_CHARACTER, 0),
            new Refused("text/" + PAIR.repeat(127), Reason.SUBTYPE_CHARACTER, 5),
            new Refused("x".repeat(127) + PAIR + "/html", Reason.TYPE_LENGTH, 0),
            new Refused(PAIR.repeat(128) + "/html", Reason.TYPE_LENGTH, 0),
            new Refused("text/" + PAIR.repeat(128), Reason.SUBTYPE_LENGTH, 5),
            new Refused("text/.html", Reason.SUBTYPE_CHARACTER, 5),
            new Refused("text/h\u00e9tml", Reason.SUBTYPE_CHARACTER, 6),
            new Refused("text/a/b", Reason.SUBTYPE_CHARACTER, 6),
            new Refused("text/-html;a", Reason.SUBTYPE_CHARACTER, 5),
            new Refused("text/html ", Reason.TRAILING_WHITESPACE, 9),
            new Refused("text/html;a=b \t", Reason.TRAILING_WHITESPACE, 13),
            new Refused("text/ht ml", Reason.SEPARATOR, 8),
            new Refused("text/html;a=b x", Reason.SEPARATOR, 14),
            new Refused("text/html;a=\"b\"c", Reason.SEPARATOR, 15),
            new Refused("text/html;charset", Reason.PARAMETER_NAME, 17),
            new Refused("text/html;=x", Reason.PARAMETER_NAME, 10),
            new Refused("text/html;a b=c", Reason.PARAMETER_NAME, 11),
            new Refused("text/html;title=\"open", Reason.UNCLOSED_QUOTE, 16),
            new Refused("text/html;a=\"x\\", Reason.QUOTED_PAIR, 14),
            new Refused("text/html;a=\"\\\u00e9\"", Reason.QUOTED_PAIR, 13),
            new Refused("text/html;a=\"\u00e9\"", Reason.QUOTED_CHARACTER, 13),
            new Refused("text/html;a=\"\u0001\"", Reason.QUOTED_CHARACTER, 13),
            new Refused("text/html;charset=", Reason.NO_VALUE, 18),
            new Refused("text/html;a=;b=c", Reason.NO_VALUE, 12),
            new Refused("text/plain;a=1;A=2", Reason.DUPLICATE_PARAMETER, 15),
            new Refused("text/plain;a=1;A=2;b=", Reason.DUPLICATE_PARAMETER, 15),
            new Refused("text/plain;a=1;A=", Reason.NO_VALUE, 17));

    static final List<String> ADMITTED = List.of("text/html", "Text/HTML; Charset=\"UTF-8\"", "application/ld+json",
            "application/json", "image/svg+xml", "multipart/form-data;boundary=AbC", "text/plain;a=1;b=2",
            "text/plain;title=\"a b\\\"c\"", "text/html; ", "text/html;;a=b", "x/" + "y".repeat(127));

    @Test
    void everyReasonIsInTheTable() {
        // PARAMETER is refuseParameters' alone, and this table is STANDARD's: ConfigurableParserTest holds it.
        assertEquals(EnumSet.complementOf(EnumSet.of(Reason.PARAMETER)), REFUSED.stream().map(Refused::reason)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(Reason.class))));
    }

    @Test
    void eachRefusalHasItsReasonAndIndex() {
        assertAll(REFUSED.stream().map(r -> () -> {
            MediaTypeSyntaxException e = assertThrows(MediaTypeSyntaxException.class, () ->
                    MediaTypeFormat.STANDARD.readMediaType(r.text()),
                    r.text());
            assertEquals(r.reason() + " " + r.index(), e.reason() + " " + e.index(), r.text());
            assertEquals((e.index() < 0 ? "" : "at index " + e.index() + ", ") + "the text " + e.detail(),
                    e.getMessage());
        }));
    }

    // The padding holds a '/' and no ';' or space on each side, so a detail that read past the range would count
    // or place the type and subtype differently.
    @Test
    void aRangedRefusalHasTheWholeTextsDetail() {
        String before = "ab/";
        String after = "/cd";
        assertAll(REFUSED.stream().map(r -> () -> {
            MediaTypeSyntaxException whole = assertThrows(MediaTypeSyntaxException.class,
                    () -> MediaTypeFormat.STANDARD.readMediaType(r.text()), r.text());
            String padded = before + r.text() + after;
            int from = before.length();
            MediaTypeSyntaxException ranged = assertThrows(MediaTypeSyntaxException.class,
                    () -> MediaTypeFormat.STANDARD.readMediaType(padded, from, from + r.text().length()), r.text());
            assertEquals(whole.reason(), ranged.reason(), r.text());
            assertEquals(whole.index() < 0 ? -1 : whole.index() + from, ranged.index(), r.text());
            assertEquals(whole.detail(), ranged.detail(), r.text());
        }));
    }

    @Test
    void theFormsThatDoNotThrowAgreeWithParse() {
        assertAll(REFUSED.stream().map(r -> () -> {
            assertEquals(Optional.empty(), MediaTypeFormat.STANDARD.tryReadMediaType(r.text()), r.text());
            assertFalse(MediaTypeFormat.STANDARD.isValid(r.text()), r.text());
        }));
        assertAll(ADMITTED.stream().map(text -> () -> {
            assertEquals(Optional.of(MediaTypeFormat.STANDARD.readMediaType(text)),
                    MediaTypeFormat.STANDARD.tryReadMediaType(text), text);
            assertTrue(MediaTypeFormat.STANDARD.isValid(text), text);
        }));
    }

    @Test
    void aNullTextIsRefusedAtEntry() {
        assertEquals("text", assertThrows(NullPointerException.class, () -> MediaTypeFormat.STANDARD.readMediaType(null))
                .getMessage());
        assertEquals("text", assertThrows(NullPointerException.class, () -> MediaTypeFormat.STANDARD.tryReadMediaType(null))
                .getMessage());
        assertEquals("text", assertThrows(NullPointerException.class, () -> MediaTypeFormat.STANDARD.isValid(null))
                .getMessage());
    }

    @Test
    void theDetailCountsANamesCodePoints() {
        assertEquals("has a type of 128 characters, and a type is 1 to 127 (RFC 6838 §4.2)",
                assertThrows(MediaTypeSyntaxException.class, () -> MediaTypeFormat.STANDARD.readMediaType(PAIR.repeat(128)
                        + "/html"))
                        .detail());
        assertEquals("has a subtype of 128 characters, and a subtype is 1 to 127 (RFC 6838 §4.2)",
                assertThrows(MediaTypeSyntaxException.class, () -> MediaTypeFormat.STANDARD.readMediaType("text/" + PAIR
                        + "y".repeat(127)))
                        .detail());
    }

    @Test
    void theDetailNamesNoCharacterOfTheText() {
        String emoji = "\uD83D\uDE00";
        assertEquals("has a character in its subtype other than letters, digits and ! # $ & - ^ _ . + (RFC 6838 "
                + "§4.2)", assertThrows(MediaTypeSyntaxException.class, () ->
                        MediaTypeFormat.STANDARD.readMediaType("text/a" + emoji))
                .detail());
        assertEquals("has a type beginning with a character other than a letter or digit (RFC 6838 §4.2)",
                assertThrows(MediaTypeSyntaxException.class, () -> MediaTypeFormat.STANDARD.readMediaType(emoji + "/html"))
                        .detail());
        assertEquals("holds a character a quoted parameter value may not hold",
                assertThrows(MediaTypeSyntaxException.class, () -> MediaTypeFormat.STANDARD.readMediaType("text/html;a=\""
                        + emoji + "\""))
                        .detail());
        assertEquals("has a character other than ';' where ';' or the end belongs",
                assertThrows(MediaTypeSyntaxException.class, () -> MediaTypeFormat.STANDARD.readMediaType("text/html "
                        + emoji)).detail());
    }

    /** The sentences are for reading and may change; these pin that a refusal carries the one {@code parse} words. */
    @Test
    void theDetailIsAPredicateOnTheText() {
        assertEquals(Set.of(
                        "has no '/', and a media type is a type and a subtype",
                        "is a media range, Accept's pattern over media types, and not a media type",
                        "has a subtype of 0 characters, and a subtype is 1 to 127 (RFC 6838 §4.2)",
                        "has a type beginning with a character other than a letter or digit (RFC 6838 §4.2)",
                        "has a character in its subtype other than letters, digits and ! # $ & - ^ _ . + (RFC 6838 "
                                + "§4.2)",
                        "ends in whitespace",
                        "has a character other than ';' where ';' or the end belongs",
                        "has a parameter that is not a token name, '=', and a value",
                        "has a quoted parameter value with no closing '\"'",
                        "has a '\\' escaping nothing it may escape",
                        "holds a character a quoted parameter value may not hold",
                        "has a parameter with no value",
                        "has a parameter whose name an earlier one has, and parameters are a map"),
                Set.of("texthtml", "text/*", "text/", "-text/html", "text/h\u00e9tml", "text/html ", "text/ht ml",
                        "text/html;charset", "text/html;title=\"open", "text/html;a=\"x\\",
                        "text/html;a=\"\u0001\"", "text/html;charset=", "text/plain;a=1;A=2").stream()
                        .map(text -> assertThrows(MediaTypeSyntaxException.class, () ->
                                MediaTypeFormat.STANDARD.readMediaType(text))
                                .detail())
                        .collect(Collectors.toSet()));
    }
}
