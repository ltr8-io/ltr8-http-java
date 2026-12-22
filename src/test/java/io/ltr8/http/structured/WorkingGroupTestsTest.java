package io.ltr8.http.structured;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.vectors.StructuredFieldTests;
import io.ltr8.vectors.StructuredFieldTests.Test;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;
import org.opentest4j.AssertionFailedError;

/**
 * The HTTP working group's tests of RFC 9651 (httpwg/structured-field-tests), every record of every file, the
 * serialisation-tests among them, read by {@link StructuredFieldTests}.
 *
 * <p>A record with {@code raw} is read through every read of its {@code header_type}: {@code parse}, {@code tryParse}
 * and {@code isValid}, a parser built with no option, a range of a larger text and a {@code StringBuilder}. Its lines
 * are joined with {@code ", "}, as RFC 9651 §4.2 asks of a caller. A record that must fail is refused by each with
 * one {@link StructuredFieldSyntaxException}, the same reason everywhere and the index moved by the range's start. Any
 * other is read to the value its {@code expected} gives, which writes its {@code canonical}, or its {@code raw} where
 * it has none, and reads back to the same value. A record that can fail may be refused instead, and each this library
 * refuses is listed. A record with no {@code raw}, of serialisation-tests, is made from its {@code expected}: one that
 * must fail is refused as it is made, with a {@link StructuredFieldValueException}, and any other writes its
 * {@code canonical}.
 *
 * <p>Their records state no reason and no index for a failure; {@link SyntaxReasonTest} holds those.
 */
class WorkingGroupTestsTest {

    private static final String BEFORE = "x\u00e9,";
    private static final String AFTER = ")\u00e9";

    /** What the tests at {@code STRUCTURED_FIELD_TESTS_PIN} come to; each changes with the pin. */
    private static final int FILES = 24;
    private static final int RECORDS = 2_162;
    private static final int READ = 1_607;
    private static final int MADE = 555;

    /** What this library answers each record that may fail: accepted, or the reason and index it is refused for. */
    private static final Map<String, String> MAY_FAIL = new TreeMap<>(Map.of(
            "binary.json: extra padding", "BYTE_SEQUENCE_PADDING at 8",
            "binary.json: non-zero pad bits", "accepted",
            "binary.json: partially padded", "accepted",
            "binary.json: unpadded", "accepted",
            "date.json: syntactic max date - 999,999,999,999,999", "accepted",
            "date.json: syntactic min date - -999,999,999,999,999", "accepted",
            "display-string.json: two lines display string", "accepted",
            "string.json: two lines string", "accepted"));

    @org.junit.jupiter.api.Test
    void everyRecordOfTheWorkingGroupsTestsHolds() {
        List<Test> tests = StructuredFieldTests.read();
        List<String> failures = new ArrayList<>();
        Map<String, String> allowed = new TreeMap<>();
        int read = 0;
        int made = 0;
        for (Test test : tests) {
            String id = test.file() + ": " + test.name();
            try {
                if (test.raw() != null) {
                    read++;
                    String refusedBy = read(test);
                    if (test.canFail()) {
                        allowed.put(id, refusedBy == null ? "accepted" : refusedBy);
                    }
                } else {
                    made++;
                    made(test);
                }
            } catch (AssertionError | RuntimeException e) {
                failures.add(id + ": " + e);
            }
        }
        assertEquals(List.of(), failures);
        assertEquals(FILES, tests.stream().map(Test::file).distinct().count());
        assertEquals(RECORDS, tests.size());
        assertEquals(READ, read);
        assertEquals(MADE, made);
        assertEquals(MAY_FAIL, allowed);
        System.out.println("structured-field-tests: " + tests.size() + " records of " + FILES + " files, " + read
                + " read and " + made + " made, every one passed; of the " + allowed.size() + " that may fail: "
                + allowed);
    }

    /** The reader fails, and says to fetch the tests, where they are missing or at another commit. */
    @org.junit.jupiter.api.Test
    void testsThatAreMissingOrAtAnotherCommitFailTheRun() throws IOException {
        Path root = Files.createTempDirectory("structured-field-tests");
        try {
            assertTrue(assertThrows(AssertionFailedError.class, () -> StructuredFieldTests.directory(root))
                    .getMessage().contains("holds no STRUCTURED_FIELD_TESTS_PIN"));
            Files.writeString(root.resolve("STRUCTURED_FIELD_TESTS_PIN"), "a".repeat(40) + "\n");
            assertTrue(assertThrows(AssertionFailedError.class, () -> StructuredFieldTests.directory(root))
                    .getMessage().endsWith(": run scripts/fetch-structured-field-tests.sh"));
            Files.createDirectory(root.resolve(".structured-field-tests"));
            Files.writeString(root.resolve(".structured-field-tests").resolve("PIN"), "b".repeat(40) + "\n");
            assertTrue(assertThrows(AssertionFailedError.class, () -> StructuredFieldTests.directory(root))
                    .getMessage().contains("are of " + "b".repeat(40) + ", and STRUCTURED_FIELD_TESTS_PIN names "));
        } finally {
            Files.deleteIfExists(root.resolve(".structured-field-tests").resolve("PIN"));
            Files.deleteIfExists(root.resolve(".structured-field-tests"));
            Files.deleteIfExists(root.resolve("STRUCTURED_FIELD_TESTS_PIN"));
            Files.delete(root);
        }
    }

    /** Null where every read accepts the record, and otherwise the refusal, for a record that may be refused. */
    private static String read(Test test) {
        String text = String.join(", ", test.raw());
        Reads<?> reads = Reads.of(test.headerType());
        if (test.mustFail() || test.canFail()) {
            String refused = refusal(reads, text);
            if (refused != null) {
                return refused;
            }
            if (test.mustFail()) {
                throw new AssertionError("accepted, and must fail");
            }
        }
        Object value = reads.parse.apply(text);
        assertEquals(value, reads.parser.parse(text), "a parser built with no option");
        assertEquals(value, reads.parser.parse(BEFORE + text + AFTER, BEFORE.length(), BEFORE.length()
                + text.length()), "a range");
        assertEquals(value, reads.parse.apply(new StringBuilder(text)), "a StringBuilder");
        assertEquals(Optional.of(value), reads.tryParse.apply(text), "tryParse");
        assertTrue(reads.isValid.apply(text), "isValid");
        assertEquals(field(test.headerType(), test.expected()), value, "the value read");
        String written = written(test);
        assertEquals(written, value.toString(), "the text written");
        assertEquals(value, reads.parse.apply(written), "the text written, read again");
        return null;
    }

    /** The refusal of every read, the same by each, or null where every read accepts. */
    private static String refusal(Reads<?> reads, String text) {
        StructuredFieldSyntaxException whole;
        try {
            reads.parse.apply(text);
            return null;
        } catch (StructuredFieldSyntaxException e) {
            whole = e;
        }
        StructuredFieldSyntaxException ranged = assertThrows(StructuredFieldSyntaxException.class,
                () -> reads.parser.parse(BEFORE + text + AFTER, BEFORE.length(), BEFORE.length() + text.length()));
        assertEquals(whole.reason() + " at " + (whole.index() + BEFORE.length()), ranged.reason() + " at "
                + ranged.index(), "a range");
        StructuredFieldSyntaxException built = assertThrows(StructuredFieldSyntaxException.class,
                () -> reads.parse.apply(new StringBuilder(text)));
        assertEquals(whole.reason() + " at " + whole.index(), built.reason() + " at " + built.index(),
                "a StringBuilder");
        assertEquals(Optional.empty(), reads.tryParse.apply(text), "tryParse");
        assertEquals(false, reads.isValid.apply(text), "isValid");
        return whole.reason() + " at " + whole.index();
    }

    private static void made(Test test) {
        if (test.mustFail()) {
            assertThrows(StructuredFieldValueException.class, () -> field(test.headerType(), test.expected()),
                    "made, and must fail");
            return;
        }
        assertEquals(written(test), field(test.headerType(), test.expected()).toString(), "the text written");
    }

    /** The canonical text: the record's {@code canonical}, or its one line of {@code raw}. */
    private static String written(Test test) {
        List<String> canonical = test.canonical() != null ? test.canonical() : test.raw();
        if (canonical.size() > 1) {
            throw new IllegalStateException("the record has no canonical, and more than one line");
        }
        return canonical.isEmpty() ? "" : canonical.get(0);
    }

    /** The reads of one header type. */
    private record Reads<T>(Function<CharSequence, T> parse, StructuredFieldParser<T> parser,
                            Function<CharSequence, Optional<T>> tryParse, Function<CharSequence, Boolean> isValid) {

        static Reads<?> of(String headerType) {
            return switch (headerType) {
                case "item" -> new Reads<>(SfItem::parse, SfItem.parser().build(), SfItem::tryParse, SfItem::isValid);
                case "list" -> new Reads<>(SfList::parse, SfList.parser().build(), SfList::tryParse, SfList::isValid);
                default -> new Reads<>(SfDictionary::parse, SfDictionary.parser().build(), SfDictionary::tryParse,
                        SfDictionary::isValid);
            };
        }
    }

    /** The value {@code expected} gives, in the README's mapping of the types to JSON. */
    static Object field(String headerType, Object expected) {
        List<?> json = (List<?>) expected;
        return switch (headerType) {
            case "item" -> item(json);
            case "list" -> new SfList(json.stream().map(member -> member((List<?>) member)).toList());
            default -> {
                LinkedHashMap<String, Member> members = new LinkedHashMap<>();
                for (Object pair : json) {
                    List<?> entry = (List<?>) pair;
                    members.put((String) entry.get(0), member((List<?>) entry.get(1)));
                }
                yield SfDictionary.of(members);
            }
        };
    }

    private static Member member(List<?> json) {
        if (json.get(0) instanceof List<?> items) {
            return new InnerList(items.stream().map(item -> item((List<?>) item)).toList(),
                    parameters((List<?>) json.get(1)));
        }
        return item(json);
    }

    private static SfItem item(List<?> json) {
        return new SfItem(bareItem(json.get(0)), parameters((List<?>) json.get(1)));
    }

    private static Parameters parameters(List<?> json) {
        LinkedHashMap<String, BareItem> parameters = new LinkedHashMap<>();
        for (Object pair : json) {
            List<?> entry = (List<?>) pair;
            parameters.put((String) entry.get(0), bareItem(entry.get(1)));
        }
        return Parameters.of(parameters);
    }

    private static BareItem bareItem(Object json) {
        return switch (json) {
            case BigInteger integer -> new SfInteger(integer.longValueExact());
            case BigDecimal decimal -> new SfDecimal(decimal);
            case String string -> new SfString(string);
            case Boolean truth -> new SfBoolean(truth);
            case Map<?, ?> typed -> switch ((String) typed.get("__type")) {
                case "token" -> new SfToken((String) typed.get("value"));
                case "binary" -> new SfByteSequence(base32((String) typed.get("value")));
                case "date" -> new SfDate(Instant.ofEpochSecond(((BigInteger) typed.get("value")).longValueExact()));
                case "displaystring" -> new SfDisplayString((String) typed.get("value"));
                default -> throw new IllegalStateException("a __type of " + typed.get("__type"));
            };
            default -> throw new IllegalStateException("a bare item of " + json.getClass());
        };
    }

    /** RFC 4648 §6's base32, which the README writes a Byte Sequence's octets in, padded. */
    static byte[] base32(String text) {
        String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
        int end = text.indexOf('=') < 0 ? text.length() : text.indexOf('=');
        byte[] octets = new byte[end * 5 / 8];
        int bits = 0;
        int held = 0;
        int written = 0;
        for (int i = 0; i < end; i++) {
            int value = alphabet.indexOf(text.charAt(i));
            if (value < 0) {
                throw new IllegalStateException("base32 of a character outside its alphabet");
            }
            bits = bits << 5 | value;
            held += 5;
            if (held >= 8) {
                held -= 8;
                octets[written++] = (byte) (bits >>> held);
            }
        }
        return octets;
    }
}
