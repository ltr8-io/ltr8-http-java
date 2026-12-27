package io.ltr8.http;

import org.junit.jupiter.api.Test;

import java.nio.CharBuffer;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A media type with its parameters, one value per spelling. */
class MediaTypeTest {

    private static String refused(String text) {
        return assertThrows(MediaTypeSyntaxException.class, () -> MediaTypeFormat.STANDARD.readMediaType(text)).getMessage();
    }

    @Test
    void theParts() {
        MediaType type = MediaTypeFormat.STANDARD.readMediaType("application/ld+json");
        assertEquals("application", type.type());
        assertEquals("ld+json", type.subtype());
        assertEquals(Optional.of("json"), type.suffix());
        assertEquals(Map.of(), type.parameters());
        assertEquals(Optional.empty(), MediaTypeFormat.STANDARD.readMediaType("text/html").suffix());
    }

    @Test
    void theParametersAreUnmodifiable() {
        for (String text : List.of("text/html", "text/html;a=b")) {
            assertThrows(UnsupportedOperationException.class, () -> MediaTypeFormat.STANDARD.readMediaType(text).parameters()
                    .put("c", "d"));
        }
    }

    /** RFC 9110 §8.3.1's own example: these four are one media type. */
    @Test
    void namesFoldAndAQuotedValueEqualsItsToken() {
        MediaType canonical = MediaTypeFormat.STANDARD.readMediaType("text/html;charset=utf-8");
        for (String spelling : new String[] {
                "text/html;charset=UTF-8", "Text/HTML;Charset=\"utf-8\"", "text/html; charset=\"utf-8\"",
                "text/html ; charset=utf-8"}) {
            assertEquals(canonical, MediaTypeFormat.STANDARD.readMediaType(spelling), spelling);
            assertEquals(canonical.hashCode(), MediaTypeFormat.STANDARD.readMediaType(spelling).hashCode(), spelling);
        }
        assertEquals("text/html;charset=utf-8", MediaTypeFormat.STANDARD.readMediaType("Text/HTML;Charset=\"UTF-8\"")
                .toString());
        assertEquals(MediaTypeFormat.STANDARD.readMediaType("text/plain;format=abc"),
                MediaTypeFormat.STANDARD.readMediaType("text/plain;FORMAT=\"a\\bc\""));
        assertNotEquals(MediaTypeFormat.STANDARD.readMediaType("text/xml"),
                MediaTypeFormat.STANDARD.readMediaType("application/xml"));
        assertNotEquals(MediaTypeFormat.STANDARD.readMediaType("text/xml"),
                MediaTypeFormat.STANDARD.readMediaType("text/html"));
    }

    @Test
    void aValueOtherThanCharsetKeepsItsCase() {
        assertNotEquals(MediaTypeFormat.STANDARD.readMediaType("multipart/form-data;boundary=AbC"),
                MediaTypeFormat.STANDARD.readMediaType("multipart/form-data;boundary=abc"));
    }

    @Test
    void parametersAreAMap() {
        assertEquals(MediaTypeFormat.STANDARD.readMediaType("text/plain;a=1;b=2"),
                MediaTypeFormat.STANDARD.readMediaType("text/plain;b=2;a=1"));
        assertEquals("text/plain;a=1;b=2", MediaTypeFormat.STANDARD.readMediaType("text/plain;b=2;a=1").toString());
        assertTrue(refused("text/plain;a=1;A=2").contains("an earlier one has"));
    }

    @Test
    void aValueThatIsNoTokenIsWrittenQuoted() {
        assertEquals("text/plain;title=\"a b\\\"c\"", MediaTypeFormat.STANDARD.readMediaType("text/plain;title=\"a b\\\"c\"")
                .toString());
        assertEquals("text/plain;title=\"\"", MediaTypeFormat.STANDARD.readMediaType("text/plain;title=\"\"").toString());
    }

    @Test
    void refusals() {
        assertTrue(refused("text/*").contains("media range"));
        assertTrue(refused("*/*").contains("media range"));
        assertTrue(refused("texthtml").contains("'/'"));
        assertTrue(refused("text/").contains("1 to 127"));
        assertTrue(refused("-text/html").contains("letter or digit"));
        assertTrue(refused("text/ht ml").contains("';'"));
        assertTrue(refused("text/html;charset").contains("'='"));
        assertTrue(refused("text/html;charset=").contains("no value"));
        assertTrue(refused("text/html;title=\"open").contains("closing"));
        assertTrue(refused("text/hétml").contains("a character in its subtype"));
        assertTrue(refused("text/html ").contains("whitespace"));
    }

    @Test
    void aSequenceOtherThanAStringIsReadAsTheString() {
        for (String text : List.of("text/html;charset=utf-8", "Text/HTML; Charset=\"UTF-8\"", "application/ld+json",
                "text/*", "texthtml", "text/h\u00e9tml", "text/html ", "")) {
            Object expected = outcome(text);
            for (CharSequence sequence : List.of(new StringBuilder(text), CharBuffer.wrap(text),
                    CharBuffer.wrap(text.toCharArray()))) {
                assertEquals(expected, outcome(sequence), text + " as " + sequence.getClass().getSimpleName());
            }
        }
        assertThrows(NullPointerException.class, () -> MediaTypeFormat.STANDARD.readMediaType(null));
    }

    private static Object outcome(CharSequence text) {
        try {
            return MediaTypeFormat.STANDARD.readMediaType(text);
        } catch (MediaTypeSyntaxException e) {
            return e.getMessage();
        }
    }
}
