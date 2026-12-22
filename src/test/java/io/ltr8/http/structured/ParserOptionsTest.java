package io.ltr8.http.structured;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.http.structured.StructuredFieldConstraintException.Constraint;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * The length a parser holds a text to: judged in code points, before the text is read, by {@code minLength} and
 * {@code maxLength}; a default that reads each of RFC 9651 §3's least sizes alone; a ceiling of eight times it; and a
 * refusal that holds nothing of the text.
 */
class ParserOptionsTest {

    @Test
    void theDefaultsAreZeroAnd32768() {
        for (StructuredFieldParser<?> parser : List.of(SfItem.parser().build(), SfList.parser().build(),
                SfDictionary.parser().build())) {
            assertEquals(0, parser.minLength());
            assertEquals(32_768, parser.maxLength());
        }
    }

    @Test
    void theLengthIsJudgedAtEachBoundInCodePoints() {
        String longest = "a".repeat(32_768);
        assertEquals(new SfToken(longest), SfItem.parse(longest).bareItem());
        StructuredFieldConstraintException refused = assertThrows(StructuredFieldConstraintException.class,
                () -> SfItem.parse(longest + "a"));
        assertEquals(Constraint.MAX_LENGTH + " " + 32_768, refused.constraint() + " " + refused.bound());
        assertEquals("the text is longer than maxLength, 32768 code points", refused.getMessage());
        assertEquals(Optional.empty(), SfItem.tryParse(longest + "a"));
        assertFalse(SfItem.isValid(longest + "a"));

        StructuredFieldParser<SfItem> three = SfItem.parser().minLength(2).maxLength(3).build();
        assertEquals(new SfToken("abc"), three.parse("abc").bareItem());
        assertEquals(new SfToken("ab"), three.parse("ab").bareItem());
        assertConstraint(Constraint.MAX_LENGTH, 3, () -> three.parse("abcd"));
        assertConstraint(Constraint.MIN_LENGTH, 2, () -> three.parse("a"));
        assertConstraint(Constraint.MIN_LENGTH, 2, () -> three.parse(""));
        assertEquals("the text is shorter than minLength, 2 code points",
                assertThrows(StructuredFieldConstraintException.class, () -> three.parse("a")).getMessage());
        // A pair of surrogates is one code point; the length is judged before the text is read, refused or not.
        StructuredFieldParser<SfItem> one = SfItem.parser().maxLength(1).build();
        assertEquals(StructuredFieldSyntaxException.Reason.NOT_ASCII, assertThrows(
                StructuredFieldSyntaxException.class, () -> one.parse("\ud83d\ude00")).reason());
        assertConstraint(Constraint.MAX_LENGTH, 1, () -> one.parse("\ud83d\ude00\ud83d\ude00"));
        assertConstraint(Constraint.MAX_LENGTH, 3, () -> three.parse("\u00e9\u00e9\u00e9\u00e9"));
        // A range is held to its own length.
        assertEquals(new SfToken("abc"), three.parse("xxabcxx", 2, 5).bareItem());
        assertConstraint(Constraint.MAX_LENGTH, 3, () -> three.parse("abcd", 0, 4));
        assertEquals(Optional.empty(), three.tryParse("abcd"));
        assertFalse(three.isValid("a"));
    }

    /** Each least size of §3 is read alone at the default length, as the working group's large tests read them. */
    @Test
    void eachLeastSizeOfTheRfcIsReadAloneByDefault() {
        String members = String.join(", ", java.util.Collections.nCopies(1_024, "a1"));
        assertEquals(1_024, SfList.parse(members).members().size());
        StringBuilder dictionary = new StringBuilder();
        for (int i = 0; i < 1_024; i++) {
            dictionary.append(i == 0 ? "" : ", ").append("k").append(i).append("=1");
        }
        assertEquals(1_024, SfDictionary.parse(dictionary).size());
        StringBuilder parameters = new StringBuilder("1");
        for (int i = 0; i < 256; i++) {
            parameters.append(";p").append(i);
        }
        assertEquals(256, SfItem.parse(parameters).parameters().size());
        assertEquals(256, SfList.parse("(" + "1 ".repeat(255) + "1)").members().get(0) instanceof InnerList inner
                ? inner.items().size() : 0);
        assertEquals(1, SfDictionary.parse("a".repeat(64)).size());
        assertEquals(new SfString("a".repeat(1_024)), SfItem.parse("\"" + "a".repeat(1_024) + "\"").bareItem());
        assertEquals(new SfToken("a".repeat(512)), SfItem.parse("a".repeat(512)).bareItem());
        String octets = ":" + "AAAA".repeat(16_384 / 3) + "AA==:";
        assertEquals(21_850, octets.length());
        assertEquals(16_384, ((SfByteSequence) SfItem.parse(octets).bareItem()).length());
    }

    @Test
    void theReadmeStatesTheBounds() throws java.io.IOException {
        List<String[]> rows = java.nio.file.Files.readString(java.nio.file.Path.of("README.md")).lines()
                .dropWhile(line -> !line.startsWith("| What is read as a structured field | Default `maxLength` |"))
                .skip(2).takeWhile(line -> line.startsWith("|")).map(row -> row.split("\\|")).toList();
        assertEquals(1, rows.size());
        assertEquals("32,768 262,144", rows.get(0)[2].strip() + " " + rows.get(0)[3].strip());
        assertEquals(32_768, SfItem.parser().build().maxLength());
        assertEquals(262_144, SfItem.parser().maxLength(262_144).build().maxLength());
        assertThrows(IllegalArgumentException.class, () -> SfItem.parser().maxLength(262_145).build());
    }

    @Test
    void anOptionOutsideItsRangeIsRefusedAsTheParserIsBuilt() {
        assertEquals(262_144, SfList.parser().maxLength(262_144).build().maxLength());
        assertEquals(1, SfList.parser().maxLength(1).build().maxLength());
        assertEquals(32_768, SfList.parser().minLength(32_768).build().minLength());
        assertEquals(5, SfList.parser().maxLength(2).maxLength(5).build().maxLength());
        List<String> messages = new ArrayList<>();
        for (Runnable build : List.<Runnable>of(() -> SfList.parser().maxLength(262_145).build(),
                () -> SfList.parser().maxLength(0).build(), () -> SfDictionary.parser().minLength(-1).build(),
                () -> SfItem.parser().minLength(4).maxLength(3).build(),
                () -> SfItem.parser().minLength(32_769).build())) {
            IllegalArgumentException refused = assertThrows(IllegalArgumentException.class, build::run);
            assertFalse(refused instanceof StructuredFieldParserException);
            messages.add(refused.getMessage());
        }
        assertEquals(List.of("maxLength is 262145, and is from 1 to 262144", "maxLength is 0, and is from 1 to 262144",
                "minLength is negative: -1", "minLength, 4, is greater than maxLength, 3",
                "minLength, 32769, is greater than maxLength, 32768"), messages);
    }

    @Test
    void nullAndARangeOutsideTheTextAreRefusedAsSuch() {
        StructuredFieldParser<SfList> parser = SfList.parser().build();
        assertThrows(NullPointerException.class, () -> parser.parse(null));
        assertThrows(NullPointerException.class, () -> parser.parse(null, 0, 0));
        assertThrows(NullPointerException.class, () -> parser.tryParse(null));
        assertThrows(NullPointerException.class, () -> parser.isValid(null));
        assertThrows(NullPointerException.class, () -> SfItem.parse(null));
        assertThrows(IndexOutOfBoundsException.class, () -> parser.parse("abc", 2, 1));
        assertThrows(IndexOutOfBoundsException.class, () -> parser.parse("abc", -1, 2));
        assertThrows(IndexOutOfBoundsException.class, () -> parser.parse("abc", 0, 4));
    }

    /**
     * A refusal holds nothing of the text: its message is the reason's words and figures, it has no cause, no
     * suppressed exception and no field of the text. The texts are of upper-case letters no message spells.
     */
    @Test
    void aRefusalHoldsNothingOfTheText() {
        List<String> texts = List.of("ABCDEFGH IJKLMNOP", "QRSTUVWX;YZABCDEF=", "\"GHIJKLMN", ":OPQRSTUV",
                "%\"WXYZ%4GBCDEFG\"", "?HIJKLMNOP", "@QRSTUVWX", "(YZABCDEF", "GHIJ, KLMN,",
                "OPQRSTU\u00c9VWXYZ");
        List<Function<CharSequence, ?>> reads = List.of(SfItem::parse, SfList::parse, SfDictionary::parse,
                SfItem.parser().maxLength(4).build()::parse, SfList.parser().minLength(100).build()::parse);
        int refused = 0;
        for (String text : texts) {
            for (Function<CharSequence, ?> read : reads) {
                RuntimeException e;
                try {
                    read.apply(text);
                    continue;
                } catch (RuntimeException thrown) {
                    e = thrown;
                }
                refused++;
                StructuredFieldParserException base = assertInstanceOf(StructuredFieldParserException.class, e);
                assertNull(base.getCause());
                assertEquals(0, base.getSuppressed().length);
                String message = base.getMessage();
                for (int i = 0; i + 3 <= text.length(); i++) {
                    String piece = text.substring(i, i + 3);
                    assertFalse(message.contains(piece), () -> message + " holds " + piece);
                }
                switch (base) {
                    case StructuredFieldSyntaxException syntax -> assertTrue(message.startsWith("at index "
                            + syntax.index() + ", the text " + syntax.detail()), message);
                    case StructuredFieldConstraintException constraint -> assertTrue(message.endsWith(
                            constraint.bound() + " code points"), message);
                }
            }
        }
        assertEquals(50, refused);
    }

    private static void assertConstraint(Constraint constraint, int bound, Runnable parse) {
        StructuredFieldConstraintException refused = assertThrows(StructuredFieldConstraintException.class,
                parse::run);
        assertEquals(constraint + " " + bound, refused.constraint() + " " + refused.bound());
    }
}
