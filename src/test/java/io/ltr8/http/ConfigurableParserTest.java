package io.ltr8.http;

import io.ltr8.http.MediaTypeConstraintException.Constraint;
import io.ltr8.http.MediaTypeSyntaxException.Reason;
import io.ltr8.unicode.units.Quote;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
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

    private static final MediaTypeFormat NO_PARAMETERS = MediaTypeFormat.builder().refuseParameters(true).build();
    private static final MediaTypeFormat TEXT_OR_IMAGE = MediaTypeFormat.builder().types("Text", "image").build();
    private static final MediaTypeFormat JSON = MediaTypeFormat.builder().suffixes("JSON").build();
    private static final MediaTypeFormat ALL = MediaTypeFormat.builder().refuseParameters(true).types("application")
            .suffixes("json", "xml").build();

    static final List<String> MEDIA_TYPES = List.of("text/html", "text/html;charset=utf-8", "image/svg+xml",
            "application/json", "application/ld+json", "Application/LD+JSON", "application/jsonx", "application/xjson",
            "application/a+json+xml", "application/json+xml;q=1", "text/json");

    /** The constraint a read refuses {@code text} for, or {@code PARAMETER}, the one reason an option gives. */
    private static Enum<?> verdict(MediaTypeFormat parser, String text) {
        try {
            parser.readMediaType(text);
            return null;
        } catch (MediaTypeConstraintException e) {
            return e.constraint();
        } catch (MediaTypeSyntaxException e) {
            assertEquals(Reason.PARAMETER, e.reason(), text);
            return e.reason();
        }
    }

    private static void judges(MediaTypeFormat parser, Enum<?>... verdicts) {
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
        Reason p = Reason.PARAMETER;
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
        assertEquals(Reason.PARAMETER, written(ALL, "text/plain;a=b"));
        assertEquals(Constraint.TYPES, written(ALL, "text/plain"));
        assertEquals(Constraint.SUFFIXES, written(ALL, "application/plain"));
        assertTrue(ALL.isWritable(MediaTypeFormat.STANDARD.readMediaType("application/xml")));
        assertEquals(Reason.PARAMETER, written(ALL, "application/plain;a=b"));
        assertEquals(Reason.PARAMETER, written(ALL, "application/json;a=b"));
    }

    /**
     * What a write of the media type {@code text} spells is refused for: a constraint, or {@code PARAMETER}, refused as
     * a read of its canonical text refuses it, with the same index and detail.
     */
    private static Enum<?> written(MediaTypeFormat format, String text) {
        MediaType mediaType = MediaTypeFormat.STANDARD.readMediaType(text);
        RuntimeException e = assertThrows(MediaTypeParserException.class,
                () -> format.write(new StringBuilder(), mediaType));
        if (e instanceof MediaTypeSyntaxException syntax) {
            MediaTypeSyntaxException read = assertThrows(MediaTypeSyntaxException.class,
                    () -> format.readMediaType(mediaType.toString()));
            assertEquals(read.reason() + " " + read.index() + " " + read.detail(),
                    syntax.reason() + " " + syntax.index() + " " + syntax.detail(), text);
            return syntax.reason();
        }
        return ((MediaTypeConstraintException) e).constraint();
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
        MediaTypeFormat none = MediaTypeFormat.builder().types("none").suffixes("none").build();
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
        assertEquals("at index 12, the text has a parameter, and the format refuses parameters",
                assertThrows(MediaTypeSyntaxException.class, () -> ALL.readMediaType("text/plain; A=b")).getMessage());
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
        assertEquals(Constraint.TYPES + " -1", constraintAndBound(() -> ALL.readMediaType("Text/Plain")));
        assertEquals(Constraint.SUFFIXES + " -1", constraintAndBound(() -> ALL.readMediaType("Application/LD+YAML")));
    }

    private static String constraintAndBound(Executable parse) {
        MediaTypeConstraintException e = assertThrows(MediaTypeConstraintException.class, parse);
        return e.constraint() + " " + e.bound();
    }

    @Test
    void anOptionGivenTwiceIsTheSecond() {
        MediaTypeFormat parser = MediaTypeFormat.builder().refuseParameters(true).refuseParameters(false).types("text")
                .types("image").suffixes("xml").suffixes("json").maxLength(5).maxLength(9).minLength(8).minLength(7).build();
        assertFalse(parser.refuseParameters());
        assertTrue(MediaTypeFormat.builder().refuseParameters(false).refuseParameters(true).build().refuseParameters());
        assertEquals(7, parser.minLength());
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
        assertFalse(TEXT_OR_IMAGE.refuseParameters());
        assertEquals(Optional.of(List.of("JSON")), JSON.suffixes());
        assertEquals(Optional.empty(), JSON.types());
        assertTrue(ALL.refuseParameters());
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
        assertEquals(0, MediaTypeFormat.STANDARD.minLength());
        assertEquals(1_024, MediaTypeFormat.STANDARD.maxLength());
        assertFalse(MediaTypeFormat.STANDARD.refuseParameters());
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

    /** The reason and index a read of {@code text} by {@code format} refuses it for, or what it reads. */
    private static String read(MediaTypeFormat format, CharSequence text, int from, int to) {
        try {
            return format.readMediaType(text, from, to).toString();
        } catch (MediaTypeSyntaxException e) {
            return e.reason() + " " + e.index();
        } catch (MediaTypeConstraintException e) {
            return e.constraint() + " " + e.count();
        }
    }

    private static String read(MediaTypeFormat format, String text) {
        return read(format, text, 0, text.length());
    }

    /**
     * A parameter is refused at its first character: after the {@code ;} and the spaces and tabs that follow it, and
     * before anything of its own is judged, a character that is no token's among them; an empty parameter is none.
     */
    @Test
    void aParameterIsRefusedAtItsFirstCharacterBeforeAnyFaultOfItsOwn() {
        String[][] refused = {
            {"a/b;c=d", "4"}, {"a/b; c=d", "5"}, {"a/b;\tc=d", "5"}, {"a/b;;c=d", "5"}, {"a/b; ;c=d", "6"},
            {"a/b ;c=d", "5"}, {"a/b \t; \t;\t c=d", "11"}, {"a/b;=", "4"}, {"a/b;\"x\"", "4"}, {"a/b;c=d ", "4"},
            {"a/b; c", "5"}, {"text/html;a", "10"}, {"a/b;@", "4"}, {"a/b;c=\"d", "4"}, {"a/b;c=d;c=d", "4"},
            {"a/b;c=\u00e9", "4"}, {"a/b;\u00e9", "4"}, {"a/b;c=d;e", "4"}, {"a/b;,", "4"}, {"a/b;/", "4"},
        };
        for (String[] r : refused) {
            assertEquals("PARAMETER " + r[1], read(NO_PARAMETERS, r[0]), r[0]);
            assertFalse(read(MediaTypeFormat.STANDARD, r[0]).startsWith("PARAMETER "), r[0]);
        }
    }

    @Test
    void anEmptyParameterIsNoneAndWhatComesBeforeAParameterIsJudgedFirst() {
        for (String text : List.of("a/b;", "a/b; ", "a/b;;", "a/b; ;", "a/b ;", "a/b\t;\t", "a/b;;;")) {
            assertEquals("a/b", read(NO_PARAMETERS, text), text);
        }
        String[][] first = {
            {"a/b x;c=d", "SEPARATOR 4"}, {"a/b ", "TRAILING_WHITESPACE 3"}, {"a/b;c", "PARAMETER 4"},
            {"*/b;c=d", "MEDIA_RANGE 0"}, {"a/*;c=d", "MEDIA_RANGE 2"}, {"a/b@;c=d", "SUBTYPE_CHARACTER 3"},
            {"-a/b;c=d", "TYPE_CHARACTER 0"}, {"/b;c=d", "TYPE_LENGTH 0"}, {"a/;c=d", "SUBTYPE_LENGTH 2"},
            {"ab;c=d", "NO_SLASH -1"}, {"a/b;x", "PARAMETER 4"},
        };
        for (String[] f : first) {
            assertEquals(f[1], read(NO_PARAMETERS, f[0]), f[0]);
        }
        assertEquals("MAX_LENGTH 7", read(MediaTypeFormat.builder().refuseParameters(true).maxLength(6).build(),
                "a/b;c=d"));
        assertEquals("MIN_LENGTH 7", read(MediaTypeFormat.builder().refuseParameters(true).minLength(8).build(),
                "a/b;c=d"));
    }

    /** The index of a range read counts from the start of the caller's sequence, as every index does. */
    @Test
    void theIndexOfARangeReadIsIntoTheCallersText() {
        String text = "x; a/b; c=d;e";
        assertEquals("PARAMETER 8", read(NO_PARAMETERS, text, 3, 11));
        assertEquals("PARAMETER 8", read(NO_PARAMETERS, new StringBuilder(text), 3, 11));
        assertEquals("a/b", read(NO_PARAMETERS, text, 3, 7));
    }

    /** A format built with {@code refuseParameters(false)} answers every text and value as one built without it. */
    @Test
    void refuseParametersFalseIsTheFormatWithoutIt() {
        MediaTypeFormat unset = MediaTypeFormat.builder().types("text", "a").build();
        MediaTypeFormat off = MediaTypeFormat.builder().refuseParameters(false).types("text", "a").build();
        List<String> texts = Stream.concat(Stream.concat(MEDIA_TYPES.stream(), SyntaxReasonTest.ADMITTED.stream()),
                SyntaxReasonTest.REFUSED.stream().map(SyntaxReasonTest.Refused::text)).toList();
        for (String text : texts) {
            assertEquals(read(unset, text), read(off, text), text);
            assertEquals(read(MediaTypeFormat.STANDARD, text),
                    read(MediaTypeFormat.builder().refuseParameters(false).build(), text), text);
        }
        for (String text : MEDIA_TYPES) {
            MediaType value = MediaTypeFormat.STANDARD.readMediaType(text);
            assertEquals(unset.isWritable(value), off.isWritable(value), text);
        }
    }

    /**
     * A write of a value with a parameter is refused for {@code PARAMETER} after its length and before {@code types}
     * and {@code suffixes}, as a read of its canonical text refuses it, at that read's index; a write of a text, as
     * its read refuses it, at the read's index.
     */
    @Test
    void aWriteOfAParameterIsRefusedAfterTheLengthAndBeforeTheOptionsOnTheValue() {
        MediaType value = MediaTypeFormat.STANDARD.readMediaType("text/plain;a=b");
        MediaTypeFormat format = MediaTypeFormat.builder().refuseParameters(true).types("image").suffixes("json")
                .build();
        StringBuilder sink = new StringBuilder("x");
        MediaTypeSyntaxException e = assertThrows(MediaTypeSyntaxException.class, () -> format.write(sink, value));
        assertEquals("PARAMETER 11", e.reason() + " " + e.index());
        assertEquals("at index 11, the text has a parameter, and the format refuses parameters", e.getMessage());
        MediaTypeSyntaxException read = assertThrows(MediaTypeSyntaxException.class,
                () -> format.readMediaType(value.toString()));
        assertEquals(read.reason() + " " + read.index() + " " + read.detail() + " " + read.getMessage(),
                e.reason() + " " + e.index() + " " + e.detail() + " " + e.getMessage(), "as the read of its text");
        assertEquals("x", sink.toString());
        assertFalse(format.isWritable(value));
        MediaTypeConstraintException length = assertThrows(MediaTypeConstraintException.class,
                () -> MediaTypeFormat.builder().refuseParameters(true).types("image").maxLength(13).build()
                        .write(sink, value));
        assertEquals("MAX_LENGTH 14", length.constraint() + " " + length.count());
        assertEquals(Constraint.TYPES, written(format, "text/plain"));
        assertTrue(format.isWritable(MediaTypeFormat.STANDARD.readMediaType("image/json")));
        MediaTypeSyntaxException text = assertThrows(MediaTypeSyntaxException.class,
                () -> format.write(sink, "image/json; a=b"));
        assertEquals("PARAMETER 12", text.reason() + " " + text.index());
        MediaTypeSyntaxException parts = assertThrows(MediaTypeSyntaxException.class,
                () -> format.write(sink, "x;image/json; a=b", 2, 17, 7, 12));
        assertEquals("PARAMETER 14", parts.reason() + " " + parts.index());
        assertFalse(format.isWritable("image/json; a=b"));
        assertFalse(format.isWritable("x;image/json; a=b", 2, 17, 7, 12));
        assertEquals("x", sink.toString());
        format.write(sink, "image/json; ");
        assertEquals("ximage/json; ", sink.toString());
    }

    /**
     * A caller's write refusal of a value with a parameter is handed its canonical text and the index of its first
     * parameter, as a read of that text gives; of a text by parts of a range, the range's text and the index into it.
     * Each index names, in the text it is handed with, the character refused.
     */
    @Test
    void aCallersWriteRefusalIsHandedTheTextAndTheIndexItsReadGives() {
        List<String> handed = new ArrayList<>();
        List<CharSequence> texts = new ArrayList<>();
        List<Integer> indexes = new ArrayList<>();
        MediaTypeFormat.WriteRefusal refusal = new MediaTypeFormat.WriteRefusal() {
            @Override
            public RuntimeException syntax(CharSequence text, MediaTypeFormat format, Reason reason, int index) {
                handed.add(text + " " + reason + " " + index);
                texts.add(text);
                indexes.add(index);
                return new IllegalStateException();
            }

            @Override
            public RuntimeException length(MediaTypeFormat format, Constraint constraint, long count, long bound) {
                throw new AssertionError("length");
            }

            @Override
            public RuntimeException constraint(CharSequence text, MediaTypeFormat format, Constraint constraint,
                    int slash, int subtypeEnd) {
                throw new AssertionError("constraint");
            }
        };
        MediaTypeFormat format = MediaTypeFormat.builder().refuseParameters(true).types("image").writeRefusal(refusal)
                .build();
        MediaType value = MediaTypeFormat.STANDARD.readMediaType("Text/Plain; B=\"c d\"; a=b");
        assertThrows(IllegalStateException.class, () -> format.write(new StringBuilder(), value));
        String larger = "x;text/plain;a=b";
        assertThrows(IllegalStateException.class, () -> format.write(new StringBuilder(), larger, 2, 16, 6, 12));
        assertEquals(List.of("text/plain;a=b;b=\"c d\" PARAMETER 11", "text/plain;a=b PARAMETER 11"), handed);
        MediaTypeFormat refusing = MediaTypeFormat.builder().refuseParameters(true).build();
        MediaTypeSyntaxException canonical = assertThrows(MediaTypeSyntaxException.class,
                () -> refusing.readMediaType(texts.get(0)));
        assertEquals(canonical.index(), indexes.get(0), "as a read of the canonical text handed");
        MediaTypeSyntaxException ranged = assertThrows(MediaTypeSyntaxException.class,
                () -> refusing.readMediaType(texts.get(1)));
        assertEquals(ranged.index(), indexes.get(1), "as a read of the range's text handed");
        MediaTypeSyntaxException own = assertThrows(MediaTypeSyntaxException.class,
                () -> MediaTypeFormat.builder().refuseParameters(true).types("image").build()
                        .write(new StringBuilder(), larger, 2, 16, 6, 12));
        assertEquals(13, own.index(), "the library's own, into the caller's sequence");
        assertEquals(larger.charAt(own.index()), texts.get(1).charAt(indexes.get(1)),
                "the text and the index handed are a pair: the character refused");
        assertEquals('a', texts.get(0).charAt(indexes.get(0)), "the canonical text's first parameter, a=b");
    }

    @Test
    void aNullIsRefusedWhenGiven() {
        assertThrows(NullPointerException.class, () -> MediaTypeFormat.builder().types((List<String>) null));
        assertThrows(NullPointerException.class, () -> MediaTypeFormat.builder().types("text", null));
        assertThrows(NullPointerException.class, () -> MediaTypeFormat.builder().suffixes(Arrays.asList("json", null)));
        assertEquals("mediaType", assertThrows(NullPointerException.class, () -> ALL.isWritable((MediaType) null))
                .getMessage());
        assertEquals("text", assertThrows(NullPointerException.class, () -> ALL.readMediaType(null)).getMessage());
        assertEquals("text", assertThrows(NullPointerException.class, () -> ALL.tryReadMediaType(null)).getMessage());
        assertEquals("text", assertThrows(NullPointerException.class, () -> ALL.isValid(null)).getMessage());
    }
}
