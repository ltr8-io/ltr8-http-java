package io.ltr8.vectors;

import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Reads the HTTP working group's tests of RFC 9651 (httpwg/structured-field-tests), as its {@code README.md} gives
 * their format, from {@code .structured-field-tests/} at the commit {@code STRUCTURED_FIELD_TESTS_PIN} names. They are
 * fetched by {@code scripts/fetch-structured-field-tests.sh} and kept out of git: they are the IETF Trust's, under the
 * BSD-style terms of their {@code LICENSE.md}.
 *
 * <p>The tests are never skipped: a run without them, or with them at another commit, fails and says to run the
 * script, as the hub's suite does ({@link HubSuite}). A test record naming a member the format does not, or one of
 * the wrong kind, fails the read, so that a new member of the format is seen and not ignored.
 */
public final class StructuredFieldTests {

    private static final Set<String> MEMBERS =
            Set.of("name", "raw", "header_type", "expected", "must_fail", "can_fail", "canonical");
    private static final Set<String> TYPES = Set.of("item", "list", "dictionary");
    private static final String FETCH = ": run scripts/fetch-structured-field-tests.sh";

    private StructuredFieldTests() {
    }

    /**
     * A test record. {@code raw} and {@code canonical} are null where the record has none, and {@code expected} is
     * the JSON as {@link Json} reads it, null where it has none.
     *
     * @param file the file's path under the directory, as {@code serialisation-tests/number.json}
     */
    public record Test(String file, String name, List<String> raw, String headerType, Object expected,
                       boolean mustFail, boolean canFail, List<String> canonical) {
    }

    /** Every record of every file, the files in the order of their paths. */
    public static List<Test> read() {
        return read(directory(Path.of("").toAbsolutePath()));
    }

    /**
     * {@code .structured-field-tests/} of {@code root}, where its {@code PIN} holds the commit
     * {@code STRUCTURED_FIELD_TESTS_PIN} names, or a failure saying to run the script.
     */
    public static Path directory(Path root) {
        Path tests = root.resolve(".structured-field-tests");
        String pin = firstLine(root.resolve("STRUCTURED_FIELD_TESTS_PIN"));
        if (pin == null) {
            fail(root + " holds no STRUCTURED_FIELD_TESTS_PIN naming the commit of the working group's tests");
        }
        if (!Files.isDirectory(tests)) {
            fail("the working group's tests are not at " + tests + FETCH);
        }
        String fetched = firstLine(tests.resolve("PIN"));
        if (!pin.equals(fetched)) {
            fail("the working group's tests at " + tests + " are of " + (fetched == null ? "no stated commit"
                    : fetched) + ", and STRUCTURED_FIELD_TESTS_PIN names " + pin + FETCH);
        }
        return tests;
    }

    private static List<Test> read(Path directory) {
        List<Path> files = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(directory)) {
            walk.filter(path -> path.toString().endsWith(".json")).sorted().forEach(files::add);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        List<Test> tests = new ArrayList<>();
        for (Path path : files) {
            String file = directory.relativize(path).toString().replace('\\', '/');
            Object top;
            try {
                top = Json.parse(Files.readString(path, StandardCharsets.UTF_8));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            if (!(top instanceof List<?> records)) {
                throw new IllegalStateException(file + " is not an array of test records");
            }
            for (int i = 0; i < records.size(); i++) {
                tests.add(test(file, i, records.get(i)));
            }
        }
        return tests;
    }

    private static Test test(String file, int i, Object element) {
        String at = file + "[" + i + "]";
        if (!(element instanceof Map<?, ?> record)) {
            throw new IllegalStateException(at + " is not an object");
        }
        for (Object key : record.keySet()) {
            if (!MEMBERS.contains(key)) {
                throw new IllegalStateException(at + " has the member " + key + ", which the format does not name");
            }
        }
        if (!(record.get("name") instanceof String name)) {
            throw new IllegalStateException(at + " has no name");
        }
        if (!(record.get("header_type") instanceof String type) || !TYPES.contains(type)) {
            throw new IllegalStateException(at + " has no header_type of the three");
        }
        boolean mustFail = flag(record, "must_fail", at);
        boolean canFail = flag(record, "can_fail", at);
        Object expected = record.get("expected");
        if (expected == null && !mustFail) {
            throw new IllegalStateException(at + " has no expected and is not must_fail");
        }
        return new Test(file, name, strings(record, "raw", at), type, expected, mustFail, canFail,
                strings(record, "canonical", at));
    }

    private static boolean flag(Map<?, ?> record, String member, String at) {
        Object value = record.get(member);
        if (value != null && !(value instanceof Boolean)) {
            throw new IllegalStateException(at + " has a " + member + " that is not a boolean");
        }
        return Boolean.TRUE.equals(value);
    }

    private static List<String> strings(Map<?, ?> record, String member, String at) {
        Object value = record.get(member);
        if (value == null) {
            return null;
        }
        if (!(value instanceof List<?> list) || !list.stream().allMatch(String.class::isInstance)) {
            throw new IllegalStateException(at + " has a " + member + " that is not an array of strings");
        }
        return list.stream().map(String.class::cast).toList();
    }

    private static String firstLine(Path file) {
        try {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            return lines.isEmpty() || lines.get(0).isBlank() ? null : lines.get(0).strip();
        } catch (IOException e) {
            return null;
        }
    }
}
