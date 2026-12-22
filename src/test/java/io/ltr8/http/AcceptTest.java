package io.ltr8.http;

import io.ltr8.http.AcceptConstraintException.Constraint;
import io.ltr8.http.AcceptSyntaxException.Reason;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link Accept} as RFC 9110 §12.5.1 reads it: the list rule of §5.6.1, the media range, the weight of §12.4.2, and
 * the weight a field gives a media type. Characters beyond ASCII in the texts parsed are escapes.
 */
class AcceptTest {

    record Refused(String text, Reason reason, int index) {
    }

    private static final String LONG = "x".repeat(128);
    private static final String PAIR = "\uD835\uDC00";

    static final List<Refused> REFUSED = List.of(
            new Refused("texthtml", Reason.NO_SLASH, 0),
            new Refused("text/html, texthtml", Reason.NO_SLASH, 11),
            new Refused(" ", Reason.NO_SLASH, 0),
            // A quote opens a quoted string wherever it stands, as the list rule reads it, so the comma after it is
            // quoted and the element runs on; its type is refused for the quote.
            new Refused("te\"xt, a/b", Reason.TYPE_CHARACTER, 2),
            new Refused("\"a,b\", text/html", Reason.NO_SLASH, 0),
            new Refused("text/html;a=\"b\"c\", d/e\", f", Reason.SEPARATOR, 15),
            // A field value has no whitespace at its start, and an element none before it but after a comma.
            new Refused(" text/html", Reason.TYPE_CHARACTER, 0),
            new Refused("/html", Reason.TYPE_LENGTH, 0),
            new Refused(LONG + "/html", Reason.TYPE_LENGTH, 0),
            new Refused("a/b,/*", Reason.TYPE_LENGTH, 4),
            new Refused("*/html", Reason.TYPE_CHARACTER, 0),
            new Refused("**/*", Reason.TYPE_CHARACTER, 0),
            new Refused("te xt/html", Reason.TYPE_CHARACTER, 2),
            new Refused("t\u00e9xt/html", Reason.TYPE_CHARACTER, 1),
            new Refused(PAIR + "/*", Reason.TYPE_CHARACTER, 0),
            new Refused("text/", Reason.SUBTYPE_LENGTH, 5),
            new Refused("text/, a/b", Reason.SUBTYPE_LENGTH, 5),
            new Refused("text/" + LONG, Reason.SUBTYPE_LENGTH, 5),
            new Refused("text/**", Reason.SUBTYPE_CHARACTER, 5),
            new Refused("text/*x", Reason.SUBTYPE_CHARACTER, 5),
            new Refused("text/h*", Reason.SUBTYPE_CHARACTER, 6),
            new Refused("text/html\n", Reason.SUBTYPE_CHARACTER, 9),
            new Refused("text/html ", Reason.TRAILING_WHITESPACE, 9),
            new Refused("a/b, text/html;q=1 ", Reason.TRAILING_WHITESPACE, 18),
            new Refused("text/html x", Reason.SEPARATOR, 10),
            new Refused("text/html;a=b\"x\"", Reason.SEPARATOR, 13),
            new Refused("text/html;a", Reason.PARAMETER_NAME, 11),
            new Refused("text/html;q =1", Reason.PARAMETER_NAME, 11),
            new Refused("text/html;q= 1", Reason.NO_VALUE, 12),
            new Refused("text/html;a=\"b", Reason.UNCLOSED_QUOTE, 12),
            new Refused("text/html;a=\"b, c/d", Reason.UNCLOSED_QUOTE, 12),
            new Refused("text/html;a=\"\\\u0001\"", Reason.QUOTED_PAIR, 13),
            new Refused("text/html;a=\"\u00e9\"", Reason.QUOTED_CHARACTER, 13),
            new Refused("text/html;a=", Reason.NO_VALUE, 12),
            new Refused("text/html;q=", Reason.NO_VALUE, 12),
            new Refused("text/html;a=1;A=2", Reason.DUPLICATE_PARAMETER, 14),
            new Refused("text/html;q=1;Q=0.5", Reason.DUPLICATE_PARAMETER, 14),
            new Refused("text/html;q=1;level=1;q=1", Reason.DUPLICATE_PARAMETER, 22),
            new Refused("a/b;q=NaN", Reason.WEIGHT, 6),
            new Refused("a/b;q=.5", Reason.WEIGHT, 6),
            new Refused("a/b;q=1e0", Reason.WEIGHT, 7),
            new Refused("a/b;q=0.1234", Reason.WEIGHT, 11),
            new Refused("a/b;q=1.001", Reason.WEIGHT, 10),
            new Refused("a/b;q=1.5", Reason.WEIGHT, 8),
            new Refused("a/b;q=1.0000", Reason.WEIGHT, 11),
            new Refused("a/b;q=2", Reason.WEIGHT, 6),
            new Refused("a/b;q=01", Reason.WEIGHT, 7),
            new Refused("a/b;q=-0", Reason.WEIGHT, 6),
            new Refused("a/b;q=+1", Reason.WEIGHT, 6),
            new Refused("a/b;q=0.5x", Reason.WEIGHT, 9),
            new Refused("a/b;q=0,5", Reason.NO_SLASH, 8),
            // The weight has no quoted form (RFC 9110 §12.4.2), though a parameter's value has.
            new Refused("a/b;q=\"0.5\"", Reason.WEIGHT, 6),
            // The parameters are read before the weight's value is judged, and the elements from the left.
            new Refused("a/b;q=2;x", Reason.PARAMETER_NAME, 9),
            new Refused("a/b;q=2, texthtml", Reason.WEIGHT, 6),
            new Refused("texthtml, a/b;q=2", Reason.NO_SLASH, 0));

    @Test
    void eachRefusalHasItsReasonAndIndex() {
        Set<Reason> seen = EnumSet.noneOf(Reason.class);
        assertAll(REFUSED.stream().map(refused -> () -> {
            AcceptSyntaxException e = assertThrows(AcceptSyntaxException.class, () -> Accept.parse(refused.text()),
                    refused.text());
            assertEquals(refused.reason() + " " + refused.index(), e.reason() + " " + e.index(), refused.text());
            seen.add(e.reason());
        }));
        assertEquals(EnumSet.allOf(Reason.class), seen);
    }

    @Test
    void theFormsThatDoNotThrowAgreeWithParse() {
        for (Refused refused : REFUSED) {
            assertEquals(Optional.empty(), Accept.tryParse(refused.text()), refused.text());
            assertFalse(Accept.isValid(refused.text()), refused.text());
        }
        for (String text : ACCEPTED.keySet()) {
            assertEquals(Optional.of(Accept.parse(text)), Accept.tryParse(text), text);
            assertTrue(Accept.isValid(text), text);
        }
    }

    /** Each text the list rule admits, with the canonical text of what it reads as. */
    static final Map<String, String> ACCEPTED = accepted();

    private static Map<String, String> accepted() {
        Map<String, String> accepted = new LinkedHashMap<>();
        // The empty text and a list of empty elements are an Accept of no range.
        accepted.put("", "");
        accepted.put(",", "");
        accepted.put(", ,", "");
        accepted.put(" ,", "");
        accepted.put("\t, \t,", "");
        accepted.put(",,,text/html", "text/html");
        accepted.put("text/html,", "text/html");
        accepted.put("text/html, ", "text/html");
        accepted.put("text/html ,text/plain", "text/html, text/plain");
        accepted.put("text/html\t,\ttext/plain", "text/html, text/plain");
        accepted.put("text/html , , text/plain,", "text/html, text/plain");
        // Whitespace after a last ';' is the parameters', as a media type's.
        accepted.put("text/html; ", "text/html");
        accepted.put("text/html;, a/b", "text/html, a/b");
        accepted.put("text/html;;a=b ;", "text/html;a=b");
        // A comma within a quoted-string is no separator of the list.
        accepted.put("a/b;x=\"1,2\", c/d", "a/b;x=\"1,2\", c/d");
        accepted.put("*/*", "*/*");
        accepted.put("TEXT/*", "text/*");
        accepted.put("*/*;charset=UTF-8", "*/*;charset=utf-8");
        accepted.put("Text/HTML;Q=0.50", "text/html;q=0.5");
        accepted.put("text/html;q=1", "text/html");
        accepted.put("text/html;q=1.000", "text/html");
        accepted.put("text/html;q=0", "text/html;q=0");
        accepted.put("text/html;q=0.", "text/html;q=0");
        accepted.put("text/html;q=1.", "text/html");
        accepted.put("text/html;q=0.001", "text/html;q=0.001");
        accepted.put("text/html;q=0.999", "text/html;q=0.999");
        accepted.put("text/html;q=0.05", "text/html;q=0.05");
        // A q is the weight wherever it stands, and a parameter after it is the range's (RFC 9110 §12.5.1).
        accepted.put("text/html;q=0.5;level=1", "text/html;level=1;q=0.5");
        accepted.put("text/html ; level=1 ; q=0.5", "text/html;level=1;q=0.5");
        accepted.put("audio/*; q=0.2, audio/basic", "audio/*;q=0.2, audio/basic");
        accepted.put("text/plain; q=0.5, text/html, text/x-dvi; q=0.8, text/x-c",
                "text/plain;q=0.5, text/html, text/x-dvi;q=0.8, text/x-c");
        return accepted;
    }

    @Test
    void theListRuleAdmitsEmptyElementsAndWhitespaceBesideACommaAlone() {
        assertAll(ACCEPTED.entrySet().stream().map(each -> () ->
                assertEquals(each.getValue(), Accept.parse(each.getKey()).toString(), each.getKey())));
    }

    @Test
    void theCanonicalTextReadsAsTheSameValue() {
        for (String text : ACCEPTED.keySet()) {
            Accept accept = Accept.parse(text);
            assertEquals(accept, Accept.parse(accept.toString()), text);
            assertEquals(accept.hashCode(), Accept.parse(accept.toString()).hashCode(), text);
        }
    }

    @Test
    void aRangeHoldsItsNamesParametersAndWeight() {
        MediaRange range = Accept.parse("Text/Plain; Format=Flowed; Q=0.25; Charset=\"UTF-8\"").ranges().get(0);
        assertEquals("text", range.type());
        assertEquals("plain", range.subtype());
        assertEquals(Map.of("format", "Flowed", "charset", "utf-8"), range.parameters());
        assertEquals(List.of("charset", "format"), List.copyOf(range.parameters().keySet()));
        assertEquals(250, range.weight());
        MediaRange any = Accept.parse("*/*").ranges().get(0);
        assertEquals("* * {} 1000", any.type() + " " + any.subtype() + " " + any.parameters() + " " + any.weight());
        MediaRange anySubtype = Accept.parse("image/*;q=0").ranges().get(0);
        assertEquals("image * 0", anySubtype.type() + " " + anySubtype.subtype() + " " + anySubtype.weight());
        assertThrows(UnsupportedOperationException.class, () -> range.parameters().put("a", "b"));
        assertThrows(UnsupportedOperationException.class, () -> Accept.parse("a/b").ranges().add(any));
    }

    @Test
    void everyWeightIsReadAsItsThousandths() {
        Map<String, Integer> weights = new LinkedHashMap<>();
        weights.put("0", 0);
        weights.put("0.", 0);
        weights.put("0.0", 0);
        weights.put("0.000", 0);
        weights.put("0.001", 1);
        weights.put("0.01", 10);
        weights.put("0.1", 100);
        weights.put("0.12", 120);
        weights.put("0.5", 500);
        weights.put("0.999", 999);
        weights.put("1", 1_000);
        weights.put("1.", 1_000);
        weights.put("1.0", 1_000);
        weights.put("1.00", 1_000);
        weights.put("1.000", 1_000);
        weights.forEach((qvalue, weight) -> assertEquals(weight,
                Accept.parse("a/b;q=" + qvalue).ranges().get(0).weight(), qvalue));
        assertEquals(1_000, Accept.parse("a/b").ranges().get(0).weight());
    }

    @Test
    void everyWeightIsWrittenInTheFewestDigitsAndReadBack() {
        for (int weight = 0; weight <= 1_000; weight++) {
            String written = QualityValue.write(new StringBuilder(), weight).toString();
            assertEquals(weight, QualityValue.read(written, 0, written.length()), written);
            assertFalse(written.length() > 2 && written.endsWith("0"), written);
        }
        assertEquals("0 1 0.5 0.05 0.001 0.12", String.join(" ", List.of(0, 1_000, 500, 50, 1, 120).stream()
                .map(weight -> QualityValue.write(new StringBuilder(), weight).toString()).toList()));
    }

    /** RFC 9110 §12.5.1's first two examples. */
    @Test
    void theRfcsExamplesGiveTheirWeights() {
        Accept audio = Accept.parse("audio/*; q=0.2, audio/basic");
        assertEquals(1_000, audio.weight(MediaType.parse("audio/basic")));
        assertEquals(200, audio.weight(MediaType.parse("audio/mpeg")));
        assertEquals(0, audio.weight(MediaType.parse("text/html")));
        Accept text = Accept.parse("text/plain; q=0.5, text/html, text/x-dvi; q=0.8, text/x-c");
        assertEquals(1_000, text.weight(MediaType.parse("text/html")));
        assertEquals(1_000, text.weight(MediaType.parse("text/x-c")));
        assertEquals(800, text.weight(MediaType.parse("text/x-dvi")));
        assertEquals(500, text.weight(MediaType.parse("text/plain")));
    }

    /** RFC 9110 §12.5.1's ranges in order of precedence, each over all that follow it. */
    @Test
    void theRfcsPrecedenceHoldsEachRangeOverThoseAfterIt() {
        List<MediaRange> ranges = Accept.parse("text/plain;format=flowed, text/plain, text/*, */*").ranges();
        for (int i = 0; i < ranges.size(); i++) {
            for (int j = 0; j < ranges.size(); j++) {
                assertEquals(i < j, ranges.get(i).precedes(ranges.get(j)), ranges.get(i) + " over " + ranges.get(j));
            }
        }
        Accept accept = Accept.parse("text/*;q=0.3, text/plain;q=0.4, text/plain;format=flowed;q=0.5, */*;q=0.1");
        assertEquals(500, accept.weight(MediaType.parse("text/plain;format=flowed")));
        assertEquals(400, accept.weight(MediaType.parse("text/plain")));
        assertEquals(400, accept.weight(MediaType.parse("text/plain;format=fixed")));
        assertEquals(300, accept.weight(MediaType.parse("text/html")));
        assertEquals(100, accept.weight(MediaType.parse("image/png")));
    }

    /**
     * RFC 9110 §12.5.1's Table 5, as erratum 7138 (verified) corrects it: {@code text/html;level=3} is matched by
     * {@code text/*;q=0.3} and no more specific range, so its weight is 0.3; the RFC's table prints 0.7, which no reading
     * of the field gives.
     */
    @Test
    void theRfcsTableOfWeightsHolds() {
        Accept accept = Accept.parse("text/*;q=0.3, text/plain;q=0.7, text/plain;format=flowed, "
                + "text/plain;format=fixed;q=0.4, */*;q=0.5");
        Map<String, Integer> table = new LinkedHashMap<>();
        table.put("text/plain;format=flowed", 1_000);
        table.put("text/plain", 700);
        table.put("text/html", 300);
        table.put("image/jpeg", 500);
        table.put("text/plain;format=fixed", 400);
        table.put("text/html;level=3", 300);
        assertAll(table.entrySet().stream().map(row -> () ->
                assertEquals(row.getValue(), accept.weight(MediaType.parse(row.getKey())), row.getKey())));
    }

    @Test
    void aRangesParametersMatchAsAMediaTypesCompare() {
        Accept accept = Accept.parse("text/plain;charset=\"UTF-8\";q=0.5, text/plain;format=Flowed;q=0.4");
        assertEquals(500, accept.weight(MediaType.parse("text/plain;charset=utf-8")));
        assertEquals(500, accept.weight(MediaType.parse("Text/Plain; Charset=utf-8; format=fixed")));
        // A value other than charset's keeps its case, in the range as in the media type.
        assertEquals(0, accept.weight(MediaType.parse("text/plain;format=flowed")));
        assertEquals(400, accept.weight(MediaType.parse("text/plain;format=\"Flowed\"")));
        // A range with a parameter does not match a media type without it.
        assertEquals(0, accept.weight(MediaType.parse("text/plain")));
        assertTrue(accept.ranges().get(0).matches(MediaType.parse("text/plain;charset=utf-8;a=b")));
        assertFalse(accept.ranges().get(0).matches(MediaType.parse("text/html;charset=utf-8")));
        // A media type's own q is a parameter of it like any other, and no range's.
        assertEquals(1_000, Accept.parse("application/json").weight(MediaType.parse("application/json;q=0.1")));
    }

    @Test
    void ofTwoRangesOfOneKindMoreParametersAreMoreSpecificAndOfTwoAsSpecificTheFirstDecides() {
        Accept accept = Accept.parse("text/plain;a=1;q=0.2, text/plain;a=1;b=2;q=0.7, text/plain;b=2;q=0.9");
        assertEquals(700, accept.weight(MediaType.parse("text/plain;a=1;b=2")));
        assertEquals(200, accept.weight(MediaType.parse("text/plain;a=1")));
        assertEquals(900, accept.weight(MediaType.parse("text/plain;b=2")));
        assertEquals(200, Accept.parse("text/plain;a=1;q=0.2, text/plain;b=2;q=0.7")
                .weight(MediaType.parse("text/plain;a=1;b=2")));
        assertEquals(500, Accept.parse("text/html;q=0.5, text/html;q=0.9").weight(MediaType.parse("text/html")));
        // A range's kind decides before its parameters: a subtype over a star subtype with parameters.
        Accept kinds = Accept.parse("text/*;charset=utf-8;q=0.6, text/plain;q=0.1");
        assertEquals(100, kinds.weight(MediaType.parse("text/plain;charset=utf-8")));
        assertEquals(600, kinds.weight(MediaType.parse("text/html;charset=utf-8")));
        assertEquals(0, kinds.weight(MediaType.parse("text/html")));
    }

    @Test
    void aMediaTypeNoRangeMatchesAndEveryOneOfAnEmptyAcceptIsNotAcceptable() {
        assertEquals(0, Accept.parse("text/html").weight(MediaType.parse("application/json")));
        assertEquals(0, Accept.parse("").weight(MediaType.parse("text/html")));
        assertEquals(0, Accept.parse(", ,").weight(MediaType.parse("text/html")));
        assertEquals(0, Accept.parse("*/*;q=0").weight(MediaType.parse("text/html")));
        assertEquals(0, Accept.parse("text/html;q=0, */*").weight(MediaType.parse("text/html")));
        assertEquals(1_000, Accept.parse("text/html;q=0, */*").weight(MediaType.parse("text/plain")));
        assertEquals(1_000, Accept.parse("*/*").weight(MediaType.parse("application/vnd.example+json;v=2")));
        assertEquals(List.of(), Accept.parse("").ranges());
        assertThrows(NullPointerException.class, () -> Accept.parse("*/*").weight(null));
        assertThrows(NullPointerException.class, () -> Accept.parse("*/*").ranges().get(0).matches(null));
    }

    @Test
    void equalityIsOfTheRangesInOrderWhateverTheSpelling() {
        assertEquals(Accept.parse("text/html;q=1, */*;q=0.1"), Accept.parse("Text/HTML , */*; Q=0.100"));
        assertNotEquals(Accept.parse("a/b, c/d"), Accept.parse("c/d, a/b"));
        assertNotEquals(Accept.parse("a/b;q=0.5"), Accept.parse("a/b"));
        assertNotEquals(Accept.parse("a/b;x=1"), Accept.parse("a/b"));
        assertEquals(Accept.parse("a/b;x=\"1\""), Accept.parse("a/b;x=1"));
        assertEquals(Accept.parse("a/b").ranges().get(0), Accept.parse("A/B;q=1").ranges().get(0));
        assertNotEquals(Accept.parse("text/*").ranges().get(0), Accept.parse("*/*").ranges().get(0));
    }

    @Test
    void aMediaTypeStillRefusesARange() {
        MediaTypeSyntaxException e = assertThrows(MediaTypeSyntaxException.class, () -> MediaType.parse("text/*"));
        assertEquals(MediaTypeSyntaxException.Reason.MEDIA_RANGE + " 5", e.reason() + " " + e.index());
        // A media type's parameter named q stays its parameter: only a range's reading takes it as a weight.
        assertEquals(Map.of("q", "0.5"), MediaType.parse("text/html;q=0.5").parameters());
        assertThrows(MediaTypeSyntaxException.class, () -> MediaType.parse("text/html;q=1;Q=2"));
    }

    @Test
    void aRangeOfATextIsReadAndAnIndexCountsFromTheStartOfTheText() {
        String buffer = "xx text/html;q=2 yy";
        AcceptSyntaxException e = assertThrows(AcceptSyntaxException.class,
                () -> AcceptParser.ANY.parse(buffer, 3, 16));
        assertEquals(Reason.WEIGHT + " 15", e.reason() + " " + e.index());
        assertEquals(Accept.parse("text/html, a/b"), AcceptParser.ANY.parse("[text/html, a/b]", 1, 15));
        assertEquals(Accept.parse(""), AcceptParser.ANY.parse("abc", 1, 1));
        assertThrows(IndexOutOfBoundsException.class, () -> AcceptParser.ANY.parse("abc", 2, 4));
        assertThrows(NullPointerException.class, () -> Accept.parse(null));
        assertEquals(Accept.parse("text/html"), Accept.parse(new StringBuilder("text/html")));
    }

    @Test
    void aTextIsHeldToItsLengthInCodePointsBeforeAnythingElse() {
        String fits = "a/b,".repeat(256);
        assertEquals(1_024, fits.length());
        assertEquals(256, Accept.parse(fits).ranges().size());
        AcceptConstraintException e = assertThrows(AcceptConstraintException.class, () -> Accept.parse(fits + ","));
        assertEquals(Constraint.MAX_LENGTH + " 1024", e.constraint() + " " + e.bound());
        assertEquals("the text is longer than maxLength, 1024 code points", e.getMessage());
        // A text past its bound is refused for that, whatever else is wrong with it.
        assertThrows(AcceptConstraintException.class, () -> Accept.parse("x".repeat(1_025)));
        assertFalse(Accept.isValid(fits + ","));
        assertEquals(Optional.empty(), Accept.tryParse(fits + ","));
        // A character beyond U+FFFF counts one: 1,024 of them are within the bound, and refused as no range.
        assertThrows(AcceptSyntaxException.class, () -> Accept.parse(PAIR.repeat(1_024)));
        assertThrows(AcceptConstraintException.class, () -> Accept.parse(PAIR.repeat(1_025)));

        AcceptParser longest = Accept.parser().maxLength(8_192).build();
        assertEquals(2_048, longest.parse("a/b,".repeat(2_048)).ranges().size());
        AcceptConstraintException past = assertThrows(AcceptConstraintException.class,
                () -> longest.parse("a/b,".repeat(2_048) + ","));
        assertEquals(8_192, past.bound());

        AcceptParser shortest = Accept.parser().minLength(4).build();
        AcceptConstraintException tooShort = assertThrows(AcceptConstraintException.class, () -> shortest.parse("a/b"));
        assertEquals(Constraint.MIN_LENGTH + " 4", tooShort.constraint() + " " + tooShort.bound());
        assertEquals("the text is shorter than minLength, 4 code points", tooShort.getMessage());
        assertEquals(1, shortest.parse("a/b,").ranges().size());
        assertEquals("0 1024 4 8192", AcceptParser.ANY.minLength() + " " + AcceptParser.ANY.maxLength() + " "
                + shortest.minLength() + " " + longest.maxLength());
    }

    @Test
    void optionsThatAdmitNothingBuildNoParser() {
        assertThrows(IllegalArgumentException.class, () -> Accept.parser().maxLength(8_193).build());
        assertThrows(IllegalArgumentException.class, () -> Accept.parser().maxLength(0).build());
        assertThrows(IllegalArgumentException.class, () -> Accept.parser().minLength(-1).build());
        assertThrows(IllegalArgumentException.class, () -> Accept.parser().minLength(5).maxLength(4).build());
        assertThrows(IllegalArgumentException.class, () -> Accept.parser().minLength(1_025).build());
        assertEquals(1, Accept.parser().maxLength(1).build().maxLength());
    }

    /**
     * A refusal holds nothing of the text: its message is made of its reason and its index alone, the same for every
     * text refused for that reason, and it has no cause.
     */
    @Test
    void noRefusalHoldsAPieceOfTheTextOrACause() {
        Map<Reason, String> details = new EnumMap<>(Reason.class);
        List<RuntimeException> refusals = new ArrayList<>();
        for (Refused refused : REFUSED) {
            AcceptSyntaxException e = assertThrows(AcceptSyntaxException.class, () -> Accept.parse(refused.text()));
            String detail = details.computeIfAbsent(e.reason(), reason -> e.detail());
            assertEquals(detail, e.detail(), refused.text());
            assertEquals("at index " + e.index() + ", the text " + detail, e.getMessage());
            refusals.add(e);
        }
        refusals.add(assertThrows(AcceptConstraintException.class, () -> Accept.parse("Q".repeat(1_025))));
        for (RuntimeException e : refusals) {
            assertNull(e.getCause());
            assertEquals(0, e.getSuppressed().length);
            // No default: this compiles only while the base permits exactly these two kinds, as a caller's would.
            AcceptParserException base = (AcceptParserException) e;
            assertTrue(switch (base) {
                case AcceptSyntaxException s -> s.index() >= 0;
                case AcceptConstraintException c -> c.bound() > 0;
            });
        }
    }

    /**
     * A value is written whatever its length: the canonical text of a field within the bound may pass it, since each
     * comma gains a space, and a parser of a greater bound reads it back to the same value.
     */
    @Test
    void aCanonicalTextMayPassTheBoundItsFieldWasReadTo() {
        String field = "a/b,".repeat(255) + "a/b";
        assertEquals(1_023, field.length());
        Accept read = Accept.parse(field);
        String written = read.toString();
        assertEquals(1_278, written.length());
        assertEquals(Optional.empty(), Accept.tryParse(written));
        assertEquals(read, Accept.parser().maxLength(8_192).build().parse(written));
    }

    /** Work is bounded by the length: a value of the greatest length is read, however it is made up. */
    @Test
    void aValueOfTheGreatestLengthIsReadWhateverItHolds() {
        AcceptParser longest = Accept.parser().maxLength(8_192).build();
        assertEquals(0, longest.parse(",".repeat(8_192)).ranges().size());
        assertEquals(0, longest.parse(" ,".repeat(4_096)).ranges().size());
        String parameters = "a/b" + ";x=1".repeat(2_000);
        assertThrows(AcceptSyntaxException.class, () -> longest.parse(parameters));
        String distinct = "a/b" + java.util.stream.IntStream.range(0, 1_000).mapToObj(i -> ";p" + i + "=1")
                .reduce("", String::concat);
        assertEquals(1_000, longest.parse(distinct).ranges().get(0).parameters().size());
        assertEquals(1, longest.parse("a/b;x=\"" + "\\,".repeat(4_000) + "\"").ranges().size());
    }

    @Test
    void theReadmesExampleDoesWhatItSays() throws java.io.IOException {
        String readme = java.nio.file.Files.readString(java.nio.file.Path.of("README.md"));
        String text = "text/html, application/xhtml+xml, application/xml;q=0.9, */*;q=0.8";
        assertTrue(readme.contains("Accept accept = Accept.parse(\"" + text + "\");"));
        Accept accept = Accept.parse(text);
        assertEquals(1_000, accept.weight(MediaType.parse("text/html")));
        assertEquals(900, accept.weight(MediaType.parse("application/xml")));
        assertEquals(800, accept.weight(MediaType.parse("image/png")));
        assertEquals("*", accept.ranges().get(3).type());
        assertTrue(accept.toString().startsWith("text/html, application/xhtml+xml, "));
        assertTrue(readme.contains("AcceptParser longer = Accept.parser().maxLength(8_192).build();"));
        assertTrue(readme.contains("MediaRange range = MediaRange.parse(\"text/*;q=0.5\");"));
        assertEquals(500, MediaRange.parse("text/*;q=0.5").weight());
        assertTrue(MediaRange.parse("text/*;q=0.5").matches(MediaType.parse("text/plain")));
        assertTrue(readme.contains("**a caller that serves only where `weight(...) > 0` answers every client that sends"));
    }

    /** The elements of the list over the whole of {@code text}, each as {@code {from, to}}, as the list rule hands them. */
    private static List<int[]> elements(String text) {
        List<int[]> elements = new ArrayList<>();
        int n = text.length();
        for (int from = FieldGrammar.listElementStart(text, 0, n), to; from < n;
                from = FieldGrammar.listElementStart(text, to, n)) {
            to = FieldGrammar.listElementEnd(text, from, n);
            elements.add(new int[] {from, to});
        }
        return elements;
    }

    /**
     * A range read alone answers as the list read answers of that element: the same range, or the same reason, with the
     * index into the text given, so over the element's own text it is shifted by where the element begins.
     */
    @Test
    void aRangeReadAloneAnswersAsItsElementInTheList() {
        Set<Reason> seen = EnumSet.noneOf(Reason.class);
        for (String text : ACCEPTED.keySet()) {
            List<MediaRange> read = new ArrayList<>();
            for (int[] element : elements(text)) {
                read.add(AcceptParser.ANY.parseRange(text, element[0], element[1]));
                assertEquals(read.get(read.size() - 1), MediaRange.parse(text.substring(element[0], element[1])), text);
            }
            assertEquals(Accept.parse(text).ranges(), read, text);
        }
        for (Refused refused : REFUSED) {
            String text = refused.text();
            int i = 0;
            List<int[]> elements = elements(text);
            for (; i < elements.size(); i++) {
                int from = elements.get(i)[0];
                int to = elements.get(i)[1];
                String alone = text.substring(from, to);
                if (MediaRange.isValid(alone)) {
                    assertEquals(Optional.of(MediaRange.parse(alone)), MediaRange.tryParse(alone), text);
                    continue;
                }
                AcceptSyntaxException ranged = assertThrows(AcceptSyntaxException.class,
                        () -> AcceptParser.ANY.parseRange(text, from, to), text);
                assertEquals(refused.reason() + " " + refused.index(), ranged.reason() + " " + ranged.index(), text);
                AcceptSyntaxException e = assertThrows(AcceptSyntaxException.class, () -> MediaRange.parse(alone), text);
                assertEquals(refused.reason() + " " + (refused.index() - from), e.reason() + " " + e.index(), text);
                assertEquals(Optional.empty(), MediaRange.tryParse(alone), text);
                assertFalse(AcceptParser.ANY.isValidRange(alone), text);
                seen.add(e.reason());
                break;
            }
            assertTrue(i < elements.size(), text + " has no element refused alone");
        }
        assertEquals(EnumSet.allOf(Reason.class), seen);
    }

    @Test
    void aRangeReadAloneIsOneElementWithItsWeight() {
        MediaRange range = MediaRange.parse("Text/HTML; level=1; Q=0.5");
        assertEquals("text/html;level=1;q=0.5 500", range + " " + range.weight());
        assertEquals("*/* 1000", MediaRange.parse("*/*") + " " + MediaRange.parse("*/*").weight());
        assertEquals(MediaRange.parse("a/b;x=\"1,2\""), Accept.parse("a/b;x=\"1,2\"").ranges().get(0));
        assertTrue(MediaRange.isValid("text/html; "));
        Map<String, String> refusals = new LinkedHashMap<>();
        refusals.put("", "NO_SLASH 0");
        refusals.put(",", "NO_SLASH 0");
        refusals.put(" a/b", "TYPE_CHARACTER 0");
        refusals.put("a/b ", "TRAILING_WHITESPACE 3");
        refusals.put("a/b,c/d", "SUBTYPE_CHARACTER 3");
        refusals.put("a/b, ", "SUBTYPE_CHARACTER 3");
        refusals.forEach((text, answer) -> {
            AcceptSyntaxException e = assertThrows(AcceptSyntaxException.class, () -> MediaRange.parse(text), text);
            assertEquals(answer, e.reason() + " " + e.index(), text);
            assertFalse(MediaRange.isValid(text), text);
        });
        assertThrows(NullPointerException.class, () -> MediaRange.parse(null));
        assertThrows(IndexOutOfBoundsException.class, () -> AcceptParser.ANY.parseRange("a/b", 2, 4));
        assertEquals(MediaRange.parse("a/b"), AcceptParser.ANY.parseRange("[a/b]", 1, 4));
    }

    @Test
    void aRangeReadAloneIsHeldToTheParsersLength() {
        String fits = "a/b;c=" + "d".repeat(1_018);
        assertEquals(1_024, fits.length());
        assertTrue(MediaRange.isValid(fits));
        AcceptConstraintException e = assertThrows(AcceptConstraintException.class, () -> MediaRange.parse(fits + "d"));
        assertEquals(Constraint.MAX_LENGTH + " 1024", e.constraint() + " " + e.bound());
        assertEquals(Optional.empty(), MediaRange.tryParse(fits + "d"));
        assertThrows(AcceptConstraintException.class, () -> MediaRange.parse("x".repeat(1_025)));
        AcceptParser longer = Accept.parser().maxLength(2_048).build();
        assertEquals(fits + "d", "a/b;c=" + longer.parseRange(fits + "d").parameters().get("c"));
        AcceptConstraintException tooShort = assertThrows(AcceptConstraintException.class,
                () -> Accept.parser().minLength(4).build().parseRange("a/b"));
        assertEquals(Constraint.MIN_LENGTH + " 4", tooShort.constraint() + " " + tooShort.bound());
        assertTrue(Accept.parser().minLength(4).build().isValidRange("a/b;"));
        assertEquals(Optional.empty(), Accept.parser().minLength(4).build().tryParseRange("a/b"));
    }
}
