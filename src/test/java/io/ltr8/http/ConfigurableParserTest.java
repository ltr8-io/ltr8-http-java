package io.ltr8.http;

import io.ltr8.http.MediaTypeConstraintException.Constraint;
import io.ltr8.unicode.units.Quote;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link MediaTypeFormat}: its options, the order they are judged in, what each refuses, and the forms that do not
 * throw agreeing with {@link MediaTypeFormat#readMediaType}.
 */
class ConfigurableParserTest {

    private static final MediaTypeFormat NO_PARAMETERS = MediaTypeFormat.builder().allowParameters(false).build();
    private static final MediaTypeFormat TEXT_OR_IMAGE = MediaTypeFormat.builder().types("Text", "image").build();
    private static final MediaTypeFormat JSON = MediaTypeFormat.builder().suffixes("JSON").build();
    private static final MediaTypeFormat ALL = MediaTypeFormat.builder().allowParameters(false).types("application")
            .suffixes("json", "xml").build();

    static final List<String> MEDIA_TYPES = List.of("text/html", "text/html;charset=utf-8", "image/svg+xml",
            "application/json", "application/ld+json", "Application/LD+JSON", "application/jsonx", "application/xjson",
            "application/a+json+xml", "application/json+xml;q=1", "text/json");

    private static Constraint verdict(MediaTypeFormat parser, String text) {
        try {
            parser.readMediaType(text);
            return null;
        } catch (MediaTypeConstraintException e) {
            return e.constraint();
        }
    }

    private static void judges(MediaTypeFormat parser, Constraint... verdicts) {
        List<String> expected = new ArrayList<>();
        List<String> actual = new ArrayList<>();
        for (int i = 0; i < MEDIA_TYPES.size(); i++) {
            expected.add(MEDIA_TYPES.get(i) + " " + verdicts[i]);
            actual.add(MEDIA_TYPES.get(i) + " " + verdict(parser, MEDIA_TYPES.get(i)));
        }
        assertEquals(expected, actual);
    }

    @Test
    void eachParserAdmitsAndRefusesAsWritten() {
        Constraint p = Constraint.ALLOW_PARAMETERS;
        Constraint t = Constraint.TYPES;
        Constraint s = Constraint.SUFFIXES;
        judges(MediaTypeFormat.STANDARD, null, null, null, null, null, null, null, null, null, null, null);
        judges(NO_PARAMETERS, null, p, null, null, null, null, null, null, null, p, null);
        judges(TEXT_OR_IMAGE, null, null, null, t, t, t, t, t, t, t, null);
        judges(JSON, s, s, s, null, null, null, s, s, s, s, null);
        judges(ALL, t, p, t, null, null, null, s, s, null, p, t);
    }

    @Test
    void isWritableJudgesAValueAsParseJudgesItsText() {
        for (MediaTypeFormat parser : List.of(MediaTypeFormat.STANDARD, NO_PARAMETERS, TEXT_OR_IMAGE, JSON, ALL)) {
            for (String text : MEDIA_TYPES) {
                assertEquals(verdict(parser, text) == null,
                        parser.isWritable(MediaTypeFormat.STANDARD.readMediaType(text)), text);
            }
        }
    }

    @Test
    void theOptionsAreJudgedParametersThenTypeThenSuffix() {
        assertEquals(Constraint.ALLOW_PARAMETERS, written(ALL, "text/plain;a=b"));
        assertEquals(Constraint.TYPES, written(ALL, "text/plain"));
        assertEquals(Constraint.SUFFIXES, written(ALL, "application/plain"));
        assertTrue(ALL.isWritable(MediaTypeFormat.STANDARD.readMediaType("application/xml")));
    }

    /** What a write of the media type {@code text} spells is refused for. */
    private static Constraint written(MediaTypeFormat format, String text) {
        MediaType mediaType = MediaTypeFormat.STANDARD.readMediaType(text);
        return assertThrows(MediaTypeConstraintException.class, () -> format.write(new StringBuilder(), mediaType))
                .constraint();
    }

    /** {@code json} admits the subtype {@code json} as well as every subtype ending {@code +json}. */
    @Test
    void aSuffixAdmitsTheSubtypeThatIsTheSuffix() {
        assertTrue(JSON.isValid("application/json"));
        assertTrue(JSON.isValid("application/geo+json"));
        assertTrue(JSON.isValid("application/a+b+json"));
        assertFalse(JSON.isValid("application/json+xml"));
        assertFalse(JSON.isValid("application/geojson"));
    }

    @Test
    void namesAreComparedWithoutCase() {
        assertTrue(TEXT_OR_IMAGE.isValid("TEXT/plain"));
        assertTrue(TEXT_OR_IMAGE.isValid("Image/PNG"));
        assertTrue(JSON.isValid("application/LD+Json"));
        assertTrue(MediaTypeFormat.builder().suffixes("Json").build().isValid("APPLICATION/JSON"));
    }

    @Test
    void theFormsThatDoNotThrowAgreeWithParse() {
        List<String> texts = Stream.concat(Stream.concat(MEDIA_TYPES.stream(), SyntaxReasonTest.ADMITTED.stream()),
                SyntaxReasonTest.REFUSED.stream().map(SyntaxReasonTest.Refused::text)).toList();
        assertAll(Stream.of(MediaTypeFormat.STANDARD, NO_PARAMETERS, TEXT_OR_IMAGE, JSON, ALL).flatMap(parser ->
                texts.stream().map(text -> () -> {
                    Optional<MediaType> parsed;
                    try {
                        parsed = Optional.of(parser.readMediaType(text));
                    } catch (MediaTypeSyntaxException | MediaTypeConstraintException e) {
                        parsed = Optional.empty();
                    }
                    assertEquals(parsed, parser.tryReadMediaType(text), text);
                    assertEquals(parsed.isPresent(), parser.isValid(text), text);
                })));
    }

    @Test
    void aSyntaxErrorIsThrownBeforeAnyOptionIsJudged() {
        MediaTypeFormat none = MediaTypeFormat.builder().allowParameters(false).types("none").suffixes("none").build();
        for (SyntaxReasonTest.Refused refused : SyntaxReasonTest.REFUSED) {
            MediaTypeSyntaxException e = assertThrows(MediaTypeSyntaxException.class,
                    () -> none.readMediaType(refused.text()), refused.text());
            assertEquals(refused.reason() + " " + refused.index(), e.reason() + " " + e.index(), refused.text());
        }
    }

    @Test
    void aRefusalCarriesTheConstraint() {
        MediaTypeConstraintException e = assertThrows(MediaTypeConstraintException.class,
                () -> ALL.readMediaType("Application/LD+YAML"));
        assertEquals(Constraint.SUFFIXES, e.constraint());
        assertEquals("the media type has a subtype that neither is nor ends with an admitted suffix", e.getMessage());
        assertEquals("the media type carries parameters, which are not admitted",
                assertThrows(MediaTypeConstraintException.class, () -> ALL.readMediaType("text/plain; A=b")).getMessage());
        assertEquals("the media type has a type that is not admitted",
                assertThrows(MediaTypeConstraintException.class, () -> ALL.readMediaType("Text/Plain")).getMessage());
    }

    @Test
    void aLengthRefusalCarriesItsBoundAndAConstraintOnTheMediaTypeNone() {
        assertEquals(Constraint.MAX_LENGTH + " 5", constraintAndBound(() -> MediaTypeFormat.builder().maxLength(5).build()
                .readMediaType("text/html")));
        assertEquals(Constraint.MAX_LENGTH + " 1024", constraintAndBound(() -> MediaTypeFormat.STANDARD.readMediaType("a/"
                + "b".repeat(1_023))));
        assertEquals(Constraint.MIN_LENGTH + " 100", constraintAndBound(() -> MediaTypeFormat.builder().minLength(100)
                .build()
                .readMediaType("text/html")));
        assertEquals(Constraint.ALLOW_PARAMETERS + " -1", constraintAndBound(() -> ALL.readMediaType("text/plain; A=b")));
        assertEquals(Constraint.TYPES + " -1", constraintAndBound(() -> ALL.readMediaType("Text/Plain")));
        assertEquals(Constraint.SUFFIXES + " -1", constraintAndBound(() -> ALL.readMediaType("Application/LD+YAML")));
    }

    private static String constraintAndBound(Executable parse) {
        MediaTypeConstraintException e = assertThrows(MediaTypeConstraintException.class, parse);
        return e.constraint() + " " + e.bound();
    }

    @Test
    void anOptionGivenTwiceIsTheSecond() {
        MediaTypeFormat parser = MediaTypeFormat.builder().allowParameters(false).allowParameters(true).types("text")
                .types("image").suffixes("xml").suffixes("json").maxLength(5).maxLength(9).minLength(8).minLength(7).build();
        assertTrue(parser.allowParameters());
        assertEquals(OptionalLong.of(7), parser.minLength());
        assertEquals(9, parser.maxLength());
        assertEquals(Optional.of(List.of("image")), parser.types());
        assertEquals(Optional.of(List.of("json")), parser.suffixes());
    }

    @Test
    void anEmptyListAdmitsNoMediaTypeAndBuildsNoFormat() {
        assertEquals("types is empty, so the format would admit nothing", assertThrows(IllegalArgumentException.class,
                () -> MediaTypeFormat.builder().types(List.of()).build()).getMessage());
        assertEquals("suffixes is empty, so the format would admit nothing",
                assertThrows(IllegalArgumentException.class, () -> MediaTypeFormat.builder().suffixes().build())
                        .getMessage());
        assertThrows(IllegalArgumentException.class, () -> MediaTypeFormat.builder().types().suffixes("json").build());
    }

    @Test
    void theAccessorsAnswerTheOptionsAsGivenAndUnmodifiable() {
        assertEquals(Optional.of(List.of("Text", "image")), TEXT_OR_IMAGE.types());
        assertEquals(Optional.empty(), TEXT_OR_IMAGE.suffixes());
        assertTrue(TEXT_OR_IMAGE.allowParameters());
        assertEquals(Optional.of(List.of("JSON")), JSON.suffixes());
        assertEquals(Optional.empty(), JSON.types());
        assertFalse(ALL.allowParameters());
        assertThrows(UnsupportedOperationException.class, () -> TEXT_OR_IMAGE.types().orElseThrow().add("audio"));
        assertThrows(UnsupportedOperationException.class, () -> JSON.suffixes().orElseThrow().clear());
    }

    @Test
    void theOptionsAreCopiedWhenGiven() {
        List<String> types = new ArrayList<>(List.of("text"));
        MediaTypeFormat.Builder builder = MediaTypeFormat.builder().types(types);
        types.add("image");
        MediaTypeFormat parser = builder.build();
        assertEquals(Optional.of(List.of("text")), parser.types());
        assertFalse(parser.isValid("image/png"));
    }

    @Test
    void anyIsAParserWithNoOptionSet() {
        assertEquals(OptionalLong.empty(), MediaTypeFormat.STANDARD.minLength());
        assertEquals(1_024, MediaTypeFormat.STANDARD.maxLength());
        assertTrue(MediaTypeFormat.STANDARD.allowParameters());
        assertEquals(Optional.empty(), MediaTypeFormat.STANDARD.types());
        assertEquals(Optional.empty(), MediaTypeFormat.STANDARD.suffixes());
        for (String text : MEDIA_TYPES) {
            assertEquals(MediaTypeFormat.STANDARD.readMediaType(text), MediaTypeFormat.STANDARD.readMediaType(text));
        }
    }

    @Test
    void aNameThatIsNoRestrictedNameIsRefusedNamingTheOption() {
        for (String name : new String[] {"", "-json", "a b", "a/b", "*", "téxt", "a;b", "x".repeat(128)}) {
            assertEquals("types holds " + Quote.of(name) + ", which is not an RFC 6838 name",
                    assertThrows(IllegalArgumentException.class, () -> MediaTypeFormat.builder().types("text", name).build())
                            .getMessage());
            assertEquals("suffixes holds " + Quote.of(name) + ", which is not an RFC 6838 name",
                    assertThrows(IllegalArgumentException.class, () -> MediaTypeFormat.builder().suffixes(name).build())
                            .getMessage());
        }
        assertEquals(Optional.of(List.of("x".repeat(127))), MediaTypeFormat.builder().types("x".repeat(127)).build()
                .types());
        assertEquals(Optional.of(List.of("vnd.a-b_c")), MediaTypeFormat.builder().types("vnd.a-b_c").build().types());
    }

    /** A {@code +} is judged first, so an entry that also breaks the name grammar is told of the {@code +}. */
    @Test
    void aSuffixHoldingAPlusIsRefused() {
        for (String suffix : List.of("ld+json", "+json", "a+b;")) {
            assertEquals("suffixes holds \"" + suffix + "\", and a suffix is the text after a subtype's last '+'",
                    assertThrows(IllegalArgumentException.class, () -> MediaTypeFormat.builder().suffixes(suffix).build())
                            .getMessage());
        }
        assertTrue(MediaTypeFormat.builder().types("a+b").build().isValid("a+b/c"));
    }

    @Test
    void aRestrictedNameIsRfc6838s() {
        for (String name : List.of("a", "text", "vnd.a-b_c", "a+b", "X!#$&-^_.+", "x".repeat(127))) {
            assertTrue(MediaType.isRestrictedName(name), name);
            assertTrue(MediaType.isRestrictedName(new StringBuilder(name)), name);
        }
        for (String name : List.of("", "-a", "+a", ".a", "*", "a/b", "a;b", "a b", "a=b", "t\u00e9xt",
                "x".repeat(128))) {
            assertFalse(MediaType.isRestrictedName(name), name);
        }
        assertThrows(NullPointerException.class, () -> MediaType.isRestrictedName(null));
    }

    @Test
    void aNullIsRefusedWhenGiven() {
        assertThrows(NullPointerException.class, () -> MediaTypeFormat.builder().types((List<String>) null));
        assertThrows(NullPointerException.class, () -> MediaTypeFormat.builder().types("text", null));
        assertThrows(NullPointerException.class, () -> MediaTypeFormat.builder().suffixes(Arrays.asList("json", null)));
        assertEquals("mediaType", assertThrows(NullPointerException.class, () -> ALL.isWritable(null)).getMessage());
        assertEquals("text", assertThrows(NullPointerException.class, () -> ALL.readMediaType(null)).getMessage());
        assertEquals("text", assertThrows(NullPointerException.class, () -> ALL.tryReadMediaType(null)).getMessage());
        assertEquals("text", assertThrows(NullPointerException.class, () -> ALL.isValid(null)).getMessage());
    }
}
