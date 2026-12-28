package io.ltr8.http;

import static io.ltr8.http.HubJudgement.Answer;
import static io.ltr8.http.HubJudgement.Answered;
import static io.ltr8.http.HubJudgement.Judgement;
import static io.ltr8.http.HubJudgement.Kind;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import io.ltr8.http.MediaTypeConstraintException.Constraint;
import io.ltr8.vectors.HubSuite;
import io.ltr8.vectors.HubSuite.Case;
import io.ltr8.vectors.HubSuite.Counts;
import io.ltr8.vectors.HubSuite.Format;
import java.io.IOException;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

/**
 * The hub's conformance suite ({@code .suite/cases/}), every case of a media type asked of each read and write of
 * {@link MediaTypeFormat}, and of {@link HeldMediaTypes} and {@link MediaType#of}: whole and over a range, through the
 * library's refusals and a caller's, the quiet reads and the checks; each value read, stated or read again written
 * through every write; and each text written as given. A case of the field grammar is judged by
 * {@link FieldGrammarVectors}, and one of {@code Accept} and the list rule by {@link AcceptVectors}. Every question is
 * compared by {@link HubJudgement}, and every case judged through its wrapper, which holds the questions asked to
 * those the case's shape requires.
 */
class HubVectorsTest {

    private static final Set<String> OPTIONS = Set.of("min_length", "max_length", "allow_parameters", "types",
            "suffixes");
    /** The options that judge a media type read, and not its text, which a value read again is read without. */
    static final Set<String> ON_THE_VALUE = Set.of("allow_parameters", "types", "suffixes");
    static final Map<String, Format> FORMATS = formats();

    /**
     * Text about a range: a character beyond U+FFFF, so that an index in UTF-16 units is seen, then a media type's
     * text, which a read past either end would take.
     */
    private static final String BEFORE = "\uD83D\uDE00a/b;";
    private static final String AFTER = ";x";

    /**
     * The media type's format, the field grammar's eleven and the five of {@code Accept} and the list rule: a format
     * the suite holds beyond them fails. No format of this library has a limit, and only the writer of
     * {@code token-or-quoted-string} has a writer's reason; no option is a writer's, by the README.
     */
    private static Map<String, Format> formats() {
        Map<String, Format> formats = new LinkedHashMap<>(FieldGrammarVectors.FORMATS);
        formats.putAll(AcceptVectors.FORMATS);
        formats.put("media-type", new Format(OPTIONS, reasons(), OPTIONS, Set.of("max_length")));
        formats.put("restricted-name", Format.whether(Set.of()));
        return Map.copyOf(formats);
    }

    private static Map<String, Boolean> reasons() {
        Map<String, Boolean> indexed = new LinkedHashMap<>();
        for (MediaTypeSyntaxException.Reason reason : MediaTypeSyntaxException.Reason.values()) {
            indexed.put(reason.name(), reason != MediaTypeSyntaxException.Reason.NO_SLASH);
        }
        return indexed;
    }

    /** The capability this port lacks, as the hub's {@code docs/differences.md} declares it: it reads characters. */
    private static final Set<String> LACKS = Set.of("octets");

    /** What the suite at {@code SUITE_PIN} comes to: the cases asked, and those skipped. It changes with the pin. */
    private static final Counts COUNTS = new Counts(17_954, Map.of("octets", 471));

    /**
     * What the wrapper counts of the suite at {@code SUITE_PIN}, by format and shape, and the writes asked again of a
     * value read where a constraint on it refused its text. It changes with the pin.
     */
    static final Map<String, Integer> FIGURES = figures();

    private static Map<String, Integer> figures() {
        Map<String, Integer> figures = new TreeMap<>();
        figures.put("judged", 17_954);
        figures.put("again", 118);
        figures.put("spelling out of bounds", 13);
        String[][] shapes = {
            {"accept", "accepted", "1688"}, {"accept", "options", "8"}, {"accept", "refused for a length", "32"},
            {"accept", "refused for a reason", "4704"}, {"accept", "value refused", "38"},
            {"accept", "value written", "33"}, {"accept-text", "accepted", "41"},
            {"accept-weight", "value written", "262"}, {"field-name", "accepted", "636"},
            {"field-value", "accepted", "426"}, {"field-value", "refused for a reason", "604"},
            {"list-elements", "accepted", "1231"}, {"media-range", "accepted", "256"},
            {"media-range", "options", "8"}, {"media-range", "refused for a length", "30"},
            {"media-range", "refused for a reason", "562"}, {"media-range", "value refused", "29"},
            {"media-range", "value written", "35"}, {"media-type", "accepted", "1133"},
            {"media-type", "options", "43"}, {"media-type", "refused for a constraint", "118"},
            {"media-type", "refused for a length", "38"}, {"media-type", "refused for a reason", "1231"},
            {"media-type", "value refused", "190"}, {"media-type", "value written", "107"},
            {"ows-char", "accepted", "382"}, {"ows-end", "accepted", "271"}, {"ows-start", "accepted", "271"},
            {"quoted-string", "accepted", "399"}, {"quoted-string", "refused for a reason", "861"},
            {"restricted-name", "accepted", "342"}, {"tchar", "accepted", "382"}, {"token", "accepted", "636"},
            {"token-end", "accepted", "271"}, {"token-or-quoted-string", "value refused", "164"},
            {"token-or-quoted-string", "value written", "221"}, {"token-start", "accepted", "271"}};
        for (String[] shape : shapes) {
            figures.put(shape[0] + ", " + shape[1], Integer.parseInt(shape[2]));
        }
        return Map.copyOf(figures);
    }

    @TestFactory
    List<DynamicTest> everyCaseOfTheHubsSuiteHolds() {
        return tests(HubSuite.casesDirectory("ltr8-http"), FIGURES);
    }

    /**
     * The suite's tests of the suite in {@code cases}, and a last test of the runner's own tallies: those of the
     * wrapper against {@code figures}, and the spellings out of bounds it found against the README's list of them.
     * The reader's own tests give it a planted suite, or planted figures.
     */
    static List<DynamicTest> tests(Path cases, Map<String, Integer> figures) {
        HubJudgement.tallies();
        HubJudgement.spellings();
        List<DynamicTest> tests = new ArrayList<>(HubSuite.tests(cases, "ltr8-http", FORMATS, c -> List.of(), LACKS,
                COUNTS, HubVectorsTest::judge));
        tests.add(dynamicTest("the runner's tallies", () -> {
            List<String> faults = new ArrayList<>();
            Map<String, Integer> counted = HubJudgement.tallies();
            Set<String> names = new TreeSet<>(counted.keySet());
            names.addAll(figures.keySet());
            for (String name : names) {
                if (!counted.getOrDefault(name, 0).equals(figures.getOrDefault(name, 0))) {
                    faults.add("fault of the reader: it counts " + counted.getOrDefault(name, 0) + " of " + name
                            + ", and the suite at the pin comes to " + figures.getOrDefault(name, 0));
                }
            }
            faults.addAll(spellingsFaults(cases, HubJudgement.spellings()));
            if (!faults.isEmpty()) {
                fail(String.join("\n  ", faults));
            }
        }));
        return tests;
    }

    /**
     * Where the README's list of the spellings out of bounds and those the runner found part, both ways: a case the
     * runner judges as one and the README does not list, or the other way, is a fault of the suite or of the reader.
     */
    static List<String> spellingsFaults(Path cases, Set<String> found) throws IOException {
        String readme = Files.readString(cases.resolve("README.md"), StandardCharsets.UTF_8);
        int from = readme.indexOf("\n### The spellings out of bounds\n");
        if (from < 0) {
            return List.of("fault of the suite: its README has no section The spellings out of bounds");
        }
        int to = readme.indexOf("\n#", from + 1);
        String section = readme.substring(from, to < 0 ? readme.length() : to);
        int listFrom = section.indexOf("spelling out of bounds:");
        int listTo = section.indexOf("A reader expects", Math.max(listFrom, 0));
        if (listFrom < 0 || listTo < 0) {
            return List.of("fault of the suite: its README's The spellings out of bounds lists no case");
        }
        Set<String> listed = new TreeSet<>();
        Matcher id = Pattern.compile("`([a-z0-9.-]+)`").matcher(section.substring(listFrom, listTo));
        while (id.find()) {
            listed.add(id.group(1));
        }
        List<String> faults = new ArrayList<>();
        for (String c : new TreeSet<>(found)) {
            if (!listed.contains(c)) {
                faults.add("fault of the suite or of the reader: " + c + " is a spelling out of bounds the README"
                        + " does not list");
            }
        }
        for (String c : listed) {
            if (!found.contains(c)) {
                faults.add("fault of the suite or of the reader: the README lists " + c + " as a spelling out of"
                        + " bounds, and the runner found no such case");
            }
        }
        return faults;
    }

    /**
     * The README's The writer's reasons, The writer's options and The limits are the runner's: {@code QUOTED_CHARACTER}
     * of {@code token-or-quoted-string} the one writer's reason, no option a writer's, no refusal a limit, and the
     * ceiling of each {@code max_length} eight times its default, the library's own figures.
     */
    @Test
    void theReadmesWritersReasonsOptionsAndLimitsAreThisPorts() throws IOException {
        String readme = Files.readString(HubSuite.casesDirectory("ltr8-http").resolve("README.md"),
                StandardCharsets.UTF_8);
        assertEquals(Map.of("QUOTED_CHARACTER", Set.of("token-or-quoted-string")), table(readme,
                "The writer's reasons"));
        assertEquals(Set.of("QUOTED_CHARACTER"), FORMATS.get("token-or-quoted-string").writerReasons());
        String options = section(readme, "The writer's options");
        assertTrue(options.contains("\nNo option of this library is a writer's.\n"), options);
        assertEquals(Map.of(), table(readme, "The writer's options"));
        FORMATS.values().forEach(f -> assertEquals(Set.of(), f.writerOptions()));
        String limits = section(readme, "The limits");
        assertTrue(limits.contains("\nNo refusal of this library is a limit.\n"), limits);
        for (String format : List.of("media-type", "media-range", "accept")) {
            assertTrue(limits.contains("| `" + format + "` | 1,024 | 8,192 |"), format);
        }
        assertEquals(List.of(1_024, 8_192), List.of(MediaTypeFormat.DEFAULT_MAX_LENGTH,
                MediaTypeFormat.GREATEST_MAX_LENGTH));
        assertEquals(List.of(1_024, 8_192), List.of(AcceptFormat.DEFAULT_MAX_LENGTH, AcceptFormat.GREATEST_MAX_LENGTH));
        assertEquals(HubJudgement.DEFAULT_MAX_LENGTH, MediaTypeFormat.STANDARD.maxLength());
        assertEquals(HubJudgement.DEFAULT_MAX_LENGTH, AcceptFormat.STANDARD.maxLength());
    }

    private static String section(String readme, String heading) {
        int from = readme.indexOf("\n## " + heading + "\n");
        assertTrue(from >= 0, "the suite's README has no section " + heading);
        int to = readme.indexOf("\n## ", from + 1);
        return readme.substring(from, to < 0 ? readme.length() : to);
    }

    /** Each row of the README's table under {@code heading}: its first cell's name, and the formats of its second. */
    private static Map<String, Set<String>> table(String readme, String heading) {
        Map<String, Set<String>> listed = new HashMap<>();
        Matcher row = Pattern.compile("(?m)^\\| `([A-Za-z_]+)` \\| ([^|]+) \\|").matcher(section(readme, heading));
        while (row.find()) {
            Set<String> of = new HashSet<>();
            for (String format : row.group(2).split(",")) {
                of.add(format.trim().replace("`", ""));
            }
            listed.put(row.group(1), of);
        }
        return listed;
    }

    /** Judges a case through the wrapper, which holds the questions asked to those its shape requires. */
    static List<String> judge(Case c) {
        return HubJudgement.judged(c, required(c), j -> ask(c, j));
    }

    /** Every question the contract asks of a case, by its format and shape, named as the runner asks it. */
    static List<String> required(Case c) {
        return switch (c.format()) {
            case "restricted-name" -> List.of("check: isRestrictedName(String)", "check: isRestrictedName(StringBuilder)");
            case "media-type" -> mediaTypeRequired(c);
            case "list-elements", "media-range", "accept", "accept-text", "accept-weight" -> AcceptVectors.required(c);
            default -> FieldGrammarVectors.required(c);
        };
    }

    private static void ask(Case c, Judgement j) {
        switch (c.format()) {
            case "restricted-name" -> {
                Answer expected = Answer.value(c.accepted());
                j.ask("check: isRestrictedName(String)", expected,
                        () -> HubJudgement.check(() -> MediaType.isRestrictedName(c.input())));
                j.ask("check: isRestrictedName(StringBuilder)", expected,
                        () -> HubJudgement.check(() -> MediaType.isRestrictedName(new StringBuilder(c.input()))));
            }
            case "media-type" -> mediaType(c, j);
            case "list-elements", "media-range", "accept", "accept-text", "accept-weight" -> AcceptVectors.ask(c, j);
            default -> FieldGrammarVectors.ask(c, j);
        }
    }

    // The questions a case of a media type requires

    private static final List<String> READS = List.of("read: readMediaType(String)",
            "read: readMediaType(CharBuffer)", "read: readMediaType(StringBuilder, from, to)",
            "read: readValue(String, MediaType::of)", "read: readValue(CharBuffer, from, to, a value function)",
            "read: readValue(String, from, to, HeldMediaTypes.COMMON)", "read: readString(StringBuilder)",
            "read: readString(String, from, to)", "caller: readMediaType(StringBuilder)",
            "caller: readMediaType(String, from, to)", "caller: readValue(CharBuffer, a value function)",
            "caller: readValue(StringBuilder, from, to, HeldMediaTypes.COMMON)", "caller: readString(String)",
            "caller: readString(CharBuffer, from, to)", "quiet: tryReadMediaType(String)",
            "quiet: tryReadMediaType(StringBuilder, from, to)", "quiet: tryReadValue(CharBuffer, MediaType::of)",
            "quiet: tryReadValue(String, from, to, a value function)", "quiet: tryReadString(StringBuilder)",
            "quiet: tryReadString(CharBuffer, from, to)", "check: isValid(String)",
            "check: isValid(StringBuilder, from, to)");

    private static final List<String> TEXT = List.of("text: write(StringBuilder, String)",
            "text: caller's write(StringBuilder, String)", "text: isWritable(CharSequence)", "text: write by parts",
            "text: caller's write by parts", "text: isWritable by parts", "text: write by parts of a range",
            "text: caller's write by parts of a range", "text: isWritable by parts of a range");

    private static final List<String> PLAIN_READS = List.of("plain: STANDARD.readMediaType(String)",
            "plain: STANDARD.readMediaType(CharBuffer, from, to)", "plain: STANDARD.tryReadMediaType(String)",
            "plain: STANDARD.isValid(String)", "plain: HeldMediaTypes.COMMON.parse(String)",
            "plain: HeldMediaTypes.COMMON.parse(StringBuilder, from, to)", "plain: STANDARD.write(StringBuilder, String)");

    private static final List<String> PLAIN_WRITES = List.of("plain: STANDARD.write(StringBuilder, MediaType)",
            "plain: STANDARD.isWritable(MediaType)");

    /** The writes of a value, read, stated or read again, each under its stage's name. */
    private static List<String> writes(String stage) {
        return List.of(stage + ": write(StringBuilder, MediaType)", stage + ": caller's write(StringBuilder, MediaType)",
                stage + ": isWritable(MediaType)", stage + ": write by parts of the canonical text",
                stage + ": caller's write by parts of the canonical text",
                stage + ": isWritable by parts of the canonical text");
    }

    private static List<String> mediaTypeRequired(Case c) {
        List<String> names = new ArrayList<>(List.of("options: build"));
        String shape = HubJudgement.shape(c);
        if (shape.equals("options")) {
            return names;
        }
        if (c.value() != null) {
            names.add("made: MediaType.of");
            names.addAll(writes("value"));
            names.add("value: toString");
            if (c.options() == null) {
                names.addAll(PLAIN_WRITES);
            }
            return names;
        }
        names.addAll(READS);
        names.addAll(TEXT);
        if (c.options() == null) {
            names.addAll(PLAIN_READS);
        }
        if (shape.equals("accepted")) {
            names.addAll(writes("written"));
            names.add("written: toString");
            if (c.options() == null) {
                names.addAll(PLAIN_WRITES);
            }
            if (outOfBounds(c) != null && c.options() != null && c.options().containsKey(outOfBounds(c))) {
                names.addAll(List.of("unbounded: write(StringBuilder, MediaType)", "unbounded: isWritable(MediaType)"));
            }
        } else if (shape.equals("refused for a constraint")) {
            names.add("again: readMediaType under the lengths alone");
            names.addAll(writes("again"));
        }
        return names;
    }

    /**
     * The length a spelling out of bounds breaks: of an accepted case, the constraint its {@code written}'s code points
     * break under its own options, set or by default; or null.
     */
    static String outOfBounds(Case c) {
        return c.accepted() == null || c.written() == null ? null
                : HubJudgement.broken(HubJudgement.codePoints(c.written()), c.options());
    }

    // Asking a case of a media type

    /** A builder of the format of {@code options}, each as the case sets it, and nothing else. */
    static MediaTypeFormat.Builder builder(Map<String, Object> options) {
        MediaTypeFormat.Builder builder = MediaTypeFormat.builder();
        if (options == null) {
            return builder;
        }
        if (options.get("min_length") != null) {
            builder.minLength(HubSuite.longValue(options.get("min_length")));
        }
        if (options.get("max_length") != null) {
            builder.maxLength(HubSuite.longValue(options.get("max_length")));
        }
        if (options.get("allow_parameters") != null) {
            builder.allowParameters((Boolean) options.get("allow_parameters"));
        }
        if (options.get("types") != null) {
            builder.types(strings(options.get("types")));
        }
        if (options.get("suffixes") != null) {
            builder.suffixes(strings(options.get("suffixes")));
        }
        return builder;
    }

    private static List<String> strings(Object value) {
        return ((List<?>) value).stream().map(String.class::cast).toList();
    }

    /** Whether {@code options} make a format: the answer of the question {@code options: build}. */
    static Answer built(Supplier<Object> build) {
        try {
            build.get();
            return Answer.value("a format");
        } catch (IllegalArgumentException e) {
            return Answer.value("no format");
        }
    }

    private static void mediaType(Case c, Judgement j) {
        boolean optionsRefused = c.refused() != null && c.refused().options();
        j.ask("options: build", Answer.value(optionsRefused ? "no format" : "a format"),
                () -> built(() -> builder(c.options()).build()));
        if (optionsRefused) {
            return;
        }
        if (c.value() != null) {
            value(c, j);
        } else {
            text(c, j);
        }
    }

    /** A format of the case's options whose read refusal is {@code read} and write refusal {@code write}. */
    private static MediaTypeFormat caller(Map<String, Object> options, CallerRead read, CallerWrite write) {
        MediaTypeFormat.Builder builder = builder(options);
        if (read != null) {
            builder.readRefusal(read);
        }
        if (write != null) {
            builder.writeRefusal(write);
        }
        MediaTypeFormat format = builder.build();
        if (read != null) {
            read.format = format;
        }
        if (write != null) {
            write.format = format;
        }
        return format;
    }

    private static Answer read(Supplier<Object> call, String text, int offset) {
        return HubJudgement.outcome(call, HubJudgement::mediaType, text, offset);
    }

    private static Answer readString(Supplier<Object> call, String text, int offset) {
        return HubJudgement.outcome(call, Function.identity(), text, offset);
    }

    /** Every read of the case's text, each with the answer the case asks of it. */
    private static void reads(Case c, Judgement j) {
        String text = c.input();
        Map<String, Object> options = c.options();
        MediaTypeFormat f = builder(options).build();
        String buffer = BEFORE + text + AFTER;
        int from = BEFORE.length();
        int to = from + text.length();
        Answer read = HubJudgement.read(c, Kind.SYNTAX);
        Answer string = c.accepted() != null ? Answer.value(text) : read;
        Answer quiet = HubJudgement.quiet(c);
        Answer quietString = c.accepted() != null ? Answer.value(text) : Answer.nothing();
        Answer valid = HubJudgement.whether(c.accepted() != null);

        j.ask("read: readMediaType(String)", read, () -> read(() -> f.readMediaType(text), text, 0));
        j.ask("read: readMediaType(CharBuffer)", read, () -> read(() -> f.readMediaType(CharBuffer.wrap(text)), text,
                0));
        j.ask("read: readMediaType(StringBuilder, from, to)", read,
                () -> read(() -> f.readMediaType(new StringBuilder(buffer), from, to), text, from));
        j.ask("read: readValue(String, MediaType::of)", read, () -> read(() -> f.readValue(text, MediaType::of), text,
                0));
        CharBuffer valued = CharBuffer.wrap(buffer);
        j.ask("read: readValue(CharBuffer, from, to, a value function)", read,
                () -> read(() -> f.readValue(valued, from, to, new Valued(valued, from, to)), text, from));
        j.ask("read: readValue(String, from, to, HeldMediaTypes.COMMON)", read,
                () -> read(() -> f.readValue(buffer, from, to, HeldMediaTypes.COMMON), text, from));
        j.ask("read: readString(StringBuilder)", string, () -> readString(() -> f.readString(new StringBuilder(text)),
                text, 0));
        j.ask("read: readString(String, from, to)", string, () -> readString(() -> f.readString(buffer, from, to),
                text, from));

        StringBuilder whole = new StringBuilder(text);
        CallerRead byWhole = new CallerRead(whole, 0, text.length());
        j.ask("caller: readMediaType(StringBuilder)", read,
                () -> read(() -> HubJudgement.byCaller(() -> caller(options, byWhole, null).readMediaType(whole)), text, 0));
        CallerRead byRange = new CallerRead(buffer, from, to);
        j.ask("caller: readMediaType(String, from, to)", read,
                () -> read(() -> HubJudgement.byCaller(() -> caller(options, byRange, null).readMediaType(buffer, from, to)),
                        text, from));
        CharBuffer wrapped = CharBuffer.wrap(text);
        CallerRead byValue = new CallerRead(wrapped, 0, text.length());
        j.ask("caller: readValue(CharBuffer, a value function)", read, () -> read(() -> HubJudgement.byCaller(
                () -> caller(options, byValue, null).readValue(wrapped, new Valued(wrapped, 0, text.length()))), text,
                0));
        StringBuilder held = new StringBuilder(buffer);
        CallerRead byHeld = new CallerRead(held, from, to);
        j.ask("caller: readValue(StringBuilder, from, to, HeldMediaTypes.COMMON)", read, () -> read(() -> HubJudgement
                .byCaller(() -> caller(options, byHeld, null).readValue(held, from, to, HeldMediaTypes.COMMON)), text,
                from));
        CallerRead byString = new CallerRead(text, 0, text.length());
        j.ask("caller: readString(String)", string, () -> readString(() -> HubJudgement.byCaller(
                () -> caller(options, byString, null).readString(text)), text, 0));
        CharBuffer ranged = CharBuffer.wrap(buffer);
        CallerRead byStringRange = new CallerRead(ranged, from, to);
        j.ask("caller: readString(CharBuffer, from, to)", string, () -> readString(() -> HubJudgement.byCaller(
                () -> caller(options, byStringRange, null).readString(ranged, from, to)), text, from));

        // A quiet read is asked of a format whose refusal answers what it is handed, so that one that consults it fails.
        MediaTypeFormat q = caller(options, new CallerRead("", 0, 0), null);
        j.ask("quiet: tryReadMediaType(String)", quiet, () -> HubJudgement.quiet(() -> q.tryReadMediaType(text),
                HubJudgement::mediaType, text));
        j.ask("quiet: tryReadMediaType(StringBuilder, from, to)", quiet,
                () -> HubJudgement.quiet(() -> q.tryReadMediaType(new StringBuilder(buffer), from, to),
                        HubJudgement::mediaType, text));
        j.ask("quiet: tryReadValue(CharBuffer, MediaType::of)", quiet,
                () -> HubJudgement.quiet(() -> q.tryReadValue(CharBuffer.wrap(text), MediaType::of),
                        HubJudgement::mediaType, text));
        j.ask("quiet: tryReadValue(String, from, to, a value function)", quiet,
                () -> HubJudgement.quiet(() -> q.tryReadValue(buffer, from, to, new Valued(buffer, from, to)),
                        HubJudgement::mediaType, text));
        j.ask("quiet: tryReadString(StringBuilder)", quietString,
                () -> HubJudgement.quiet(() -> q.tryReadString(new StringBuilder(text)), Function.identity(), text));
        j.ask("quiet: tryReadString(CharBuffer, from, to)", quietString,
                () -> HubJudgement.quiet(() -> q.tryReadString(CharBuffer.wrap(buffer), from, to), Function.identity(),
                        text));
        j.ask("check: isValid(String)", valid, () -> HubJudgement.check(() -> q.isValid(text)));
        j.ask("check: isValid(StringBuilder, from, to)", valid,
                () -> HubJudgement.check(() -> q.isValid(new StringBuilder(buffer), from, to)));
    }

    /**
     * Every write of the case's text as given, whole, by parts and by the parts of a range of a larger text. The
     * library's own refusal of a write by parts of a range counts its index from the larger text's start, as a read
     * of the range does; a caller's is handed the range's text, with its index from that text's start.
     */
    private static void textWrites(Case c, Judgement j) {
        String text = c.input();
        Map<String, Object> options = c.options();
        MediaTypeFormat f = builder(options).build();
        Answer written = c.accepted() != null ? Answer.value(text) : HubJudgement.read(c, Kind.SYNTAX);
        Answer writable = HubJudgement.whether(c.accepted() != null);
        int[] parts = HubJudgement.parts(text, 0, text.length());
        j.ask("text: write(StringBuilder, String)", written, () -> HubJudgement.write(s -> f.write(s, text), text));
        CallerWrite byText = new CallerWrite(text, text);
        j.ask("text: caller's write(StringBuilder, String)", written,
                () -> HubJudgement.write(HubJudgement.writingByCaller(s -> caller(options, null, byText).write(s, text)),
                        text));
        j.ask("text: isWritable(CharSequence)", writable, () -> HubJudgement.check(() -> f.isWritable(text)));
        j.ask("text: write by parts", written,
                () -> HubJudgement.write(s -> f.write(s, text, 0, text.length(), parts[0], parts[1]), text));
        CallerWrite byParts = new CallerWrite(text, text);
        j.ask("text: caller's write by parts", written, () -> HubJudgement.write(HubJudgement.writingByCaller(
                s -> caller(options, null, byParts).write(s, text, 0, text.length(), parts[0], parts[1])), text));
        j.ask("text: isWritable by parts", writable,
                () -> HubJudgement.check(() -> f.isWritable(text, 0, text.length(), parts[0], parts[1])));
        StringBuilder buffer = new StringBuilder(BEFORE + text + AFTER);
        int from = BEFORE.length();
        int to = from + text.length();
        int[] ranged = HubJudgement.parts(buffer, from, to);
        j.ask("text: write by parts of a range", written,
                () -> HubJudgement.write(s -> f.write(s, buffer, from, to, ranged[0], ranged[1]), text, from));
        CallerWrite byRange = new CallerWrite(null, text);
        j.ask("text: caller's write by parts of a range", written, () -> HubJudgement.write(HubJudgement.writingByCaller(
                s -> caller(options, null, byRange).write(s, buffer, from, to, ranged[0], ranged[1])), text));
        j.ask("text: isWritable by parts of a range", writable,
                () -> HubJudgement.check(() -> f.isWritable(buffer, from, to, ranged[0], ranged[1])));
    }

    /**
     * Every write of {@code value}, under {@code stage}'s name, through a format of {@code options}: of the media type,
     * of its canonical text by parts, and the checks of each, through the library's refusal and a caller's.
     * {@code canonical} is the text the write is to write, or would have written.
     */
    private static void writes(String stage, MediaType value, String canonical, Map<String, Object> options,
                               Answer expected, Judgement j) {
        MediaTypeFormat f = builder(options).build();
        Answer writable = HubJudgement.whether(expected.isValue());
        int[] parts = HubJudgement.parts(canonical, 0, canonical.length());
        j.ask(stage + ": write(StringBuilder, MediaType)", expected, () -> HubJudgement.write(s -> f.write(s, value),
                null));
        CallerWrite byValue = new CallerWrite(null, canonical);
        j.ask(stage + ": caller's write(StringBuilder, MediaType)", expected,
                () -> HubJudgement.write(HubJudgement.writingByCaller(s -> caller(options, null, byValue).write(s, value)),
                        null));
        j.ask(stage + ": isWritable(MediaType)", writable, () -> HubJudgement.check(() -> f.isWritable(value)));
        j.ask(stage + ": write by parts of the canonical text", expected, () -> HubJudgement.write(s -> f.write(s,
                canonical, 0, canonical.length(), parts[0], parts[1]), canonical));
        CallerWrite byParts = new CallerWrite(canonical, canonical);
        j.ask(stage + ": caller's write by parts of the canonical text", expected, () -> HubJudgement.write(
                HubJudgement.writingByCaller(s -> caller(options, null, byParts).write(s, canonical, 0,
                        canonical.length(), parts[0], parts[1])), canonical));
        j.ask(stage + ": isWritable by parts of the canonical text", writable, () -> HubJudgement.check(
                () -> f.isWritable(canonical, 0, canonical.length(), parts[0], parts[1])));
    }

    private static void plainWrites(MediaType value, Answer expected, Judgement j) {
        j.ask("plain: STANDARD.write(StringBuilder, MediaType)", expected,
                () -> HubJudgement.write(s -> MediaTypeFormat.STANDARD.write(s, value), null));
        j.ask("plain: STANDARD.isWritable(MediaType)", HubJudgement.whether(expected.isValue()),
                () -> HubJudgement.check(() -> MediaTypeFormat.STANDARD.isWritable(value)));
    }

    private static void plainReads(Case c, Judgement j) {
        String text = c.input();
        Answer read = HubJudgement.read(c, Kind.SYNTAX);
        String buffer = BEFORE + text + AFTER;
        int from = BEFORE.length();
        int to = from + text.length();
        MediaTypeFormat standard = MediaTypeFormat.STANDARD;
        j.ask("plain: STANDARD.readMediaType(String)", read, () -> read(() -> standard.readMediaType(text), text, 0));
        j.ask("plain: STANDARD.readMediaType(CharBuffer, from, to)", read,
                () -> read(() -> standard.readMediaType(CharBuffer.wrap(buffer), from, to), text, from));
        j.ask("plain: STANDARD.tryReadMediaType(String)", HubJudgement.quiet(c),
                () -> HubJudgement.quiet(() -> standard.tryReadMediaType(text), HubJudgement::mediaType, text));
        j.ask("plain: STANDARD.isValid(String)", HubJudgement.whether(c.accepted() != null),
                () -> HubJudgement.check(() -> standard.isValid(text)));
        j.ask("plain: HeldMediaTypes.COMMON.parse(String)", read, () -> read(() -> HeldMediaTypes.COMMON.parse(text),
                text, 0));
        j.ask("plain: HeldMediaTypes.COMMON.parse(StringBuilder, from, to)", read,
                () -> read(() -> HeldMediaTypes.COMMON.parse(new StringBuilder(buffer), from, to), text, from));
        j.ask("plain: STANDARD.write(StringBuilder, String)", c.accepted() != null ? Answer.value(text) : read,
                () -> HubJudgement.write(s -> standard.write(s, text), text));
    }

    /** A case of a text: every read and every write of it, then the writes of the value read, or read again. */
    private static void text(Case c, Judgement j) {
        reads(c, j);
        textWrites(c, j);
        if (c.options() == null) {
            plainReads(c, j);
        }
        String shape = HubJudgement.shape(c);
        if (shape.equals("accepted")) {
            written(c, j);
        } else if (shape.equals("refused for a constraint")) {
            again(c, j);
        }
    }

    /**
     * The value read written by every write: its {@code written}, or, of a spelling out of bounds, refused for the
     * length its {@code written} breaks, with the code points of {@code written} as its count, and written where the
     * case sets that bound and the format is made without it.
     */
    private static void written(Case c, Judgement j) {
        MediaType value;
        try {
            value = builder(c.options()).build().readMediaType(c.input());
        } catch (RuntimeException e) {
            j.fault("the value read could not be read to be written: " + e);
            return;
        }
        if (!HubJudgement.canonical(c.accepted()).equals(c.written())) {
            j.fault("fault of the reader: its canonical text of the value accepted, "
                    + HubSuite.show(HubJudgement.canonical(c.accepted())) + ", is not the case's written");
        }
        Answer expected = HubJudgement.writes(c.written(), c.options());
        String broken = outOfBounds(c);
        if (broken != null) {
            HubJudgement.spelling(c.id());
        }
        // The parts are of the runner's own canonical text, so that a case's written is held by the write alone.
        writes("written", value, HubJudgement.canonical(c.accepted()), c.options(), expected, j);
        j.ask("written: toString", Answer.value(c.written()), () -> Answer.value(value.toString()));
        if (c.options() == null) {
            plainWrites(value, expected, j);
        }
        if (broken != null && c.options() != null && c.options().containsKey(broken)) {
            Map<String, Object> unbounded = HubJudgement.without(c.options(), Set.of(broken));
            MediaTypeFormat f = builder(unbounded).build();
            j.ask("unbounded: write(StringBuilder, MediaType)", Answer.value(c.written()),
                    () -> HubJudgement.write(s -> f.write(s, value), null));
            j.ask("unbounded: isWritable(MediaType)", HubJudgement.whether(true),
                    () -> HubJudgement.check(() -> f.isWritable(value)));
        }
    }

    /**
     * A text refused for a constraint on the value, read again with its lengths alone and written under all its
     * options: refused for the case's constraint, or for a length the case sets that the canonical text breaks, judged
     * first, with that text's count.
     */
    private static void again(Case c, Judgement j) {
        MediaTypeFormat lengths = builder(HubJudgement.without(c.options(), ON_THE_VALUE)).build();
        MediaType[] value = new MediaType[1];
        j.ask("again: readMediaType under the lengths alone", Answer.value("a media type"), () -> HubJudgement.outcome(
                () -> value[0] = lengths.readMediaType(c.input()), read -> "a media type", c.input(), 0));
        if (value[0] == null) {
            return;
        }
        HubJudgement.tally("again");
        String canonical = HubJudgement.canonical(HubJudgement.mediaType(value[0]));
        Answer length = HubJudgement.writes(canonical, c.options());
        Answer expected = length.isRefusal() ? length
                : HubJudgement.refused(c.refused(), c.options(), Kind.SYNTAX, false);
        writes("again", value[0], canonical, c.options(), expected, j);
    }

    /** A {@code value}: the media type made from it, and every write of it. */
    private static void value(Case c, Judgement j) {
        String spelled = HubJudgement.respelled(c.value());
        int[] parts = HubJudgement.parts(spelled, 0, spelled.length());
        MediaType[] made = new MediaType[1];
        j.ask("made: MediaType.of", Answer.value(c.value()), () -> HubJudgement.outcome(
                () -> made[0] = MediaType.of(spelled, 0, spelled.length(), parts[0], parts[1]),
                HubJudgement::mediaType, spelled, 0));
        if (made[0] == null) {
            return;
        }
        String canonical = HubJudgement.canonical(c.value());
        if (c.written() != null && !canonical.equals(c.written())) {
            j.fault("fault of the reader: its canonical text of the value, " + HubSuite.show(canonical)
                    + ", is not the case's written");
        }
        Answer expected = c.written() != null ? Answer.value(c.written())
                : HubJudgement.refused(c.refused(), c.options(), Kind.SYNTAX, false);
        writes("value", made[0], canonical, c.options(), expected, j);
        j.ask("value: toString", Answer.value(canonical), () -> Answer.value(made[0].toString()));
        if (c.options() == null) {
            plainWrites(made[0], expected, j);
        }
    }

    // A caller's refusals and value function, each holding what it is handed to what it should be

    /**
     * A value function that makes the media type where it is handed the sequence read, its range and the parts a read
     * finds in it, and answers what it was handed otherwise, which is no media type.
     */
    static final class Valued implements MediaTypeValue<Object> {
        private final CharSequence sequence;
        private final int from;
        private final int to;

        Valued(CharSequence sequence, int from, int to) {
            this.sequence = sequence;
            this.from = from;
            this.to = to;
        }

        @Override
        public Object of(CharSequence text, int from, int to, int slash, int subtypeEnd) {
            int[] parts = HubJudgement.parts(text, from, to);
            if (text != sequence || from != this.from || to != this.to || slash != parts[0]
                    || subtypeEnd != parts[1]) {
                return "a value function handed [" + from + ", " + to + ") of another sequence or the parts " + slash
                        + " and " + subtypeEnd;
            }
            return MediaType.of(text, from, to, slash, subtypeEnd);
        }
    }

    /**
     * A caller's read refusal, which answers what it is handed, with anything it was handed other than the sequence
     * read, its range, the format and, of a constraint, the parts a read finds, named besides.
     */
    static final class CallerRead implements MediaTypeFormat.ReadRefusal {
        private final CharSequence sequence;
        private final int from;
        private final int to;
        MediaTypeFormat format;

        CallerRead(CharSequence sequence, int from, int to) {
            this.sequence = sequence;
            this.from = from;
            this.to = to;
        }

        String handed(CharSequence text, int from, int to, MediaTypeFormat format) {
            return text == sequence && from == this.from && to == this.to && format == this.format ? null
                    : "the read refusal handed [" + from + ", " + to + ") of another sequence or another format";
        }

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, MediaTypeFormat format,
                MediaTypeSyntaxException.Reason reason, int index) {
            return new Answered(Answer.refused(Kind.SYNTAX, reason.name(), index, null, null)
                    .besides(handed(text, from, to, format)));
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, MediaTypeFormat format,
                Constraint constraint, long count, long bound) {
            return new Answered(Answer.refused(Kind.CONSTRAINT, constraint.name(), null, count, bound)
                    .besides(handed(text, from, to, format)));
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, MediaTypeFormat format,
                Constraint constraint, int slash, int subtypeEnd) {
            int[] parts = HubJudgement.parts(text, from, to);
            return new Answered(Answer.refused(Kind.CONSTRAINT, constraint.name(), null, null, null)
                    .besides(handed(text, from, to, format)).besides(slash == parts[0] && subtypeEnd == parts[1] ? null
                            : "the read refusal handed the parts " + slash + " and " + subtypeEnd));
        }
    }

    /**
     * A caller's write refusal, which answers what it is handed, with anything it was handed other than the text the
     * write was to write, {@code identity} itself where it is not null and otherwise a text equal to {@code content},
     * the format, and, of a constraint, the parts a read finds in that text, named besides.
     */
    static final class CallerWrite implements MediaTypeFormat.WriteRefusal {
        private final CharSequence identity;
        private final String content;
        MediaTypeFormat format;

        CallerWrite(CharSequence identity, String content) {
            this.identity = identity;
            this.content = content;
        }

        String handed(CharSequence text, MediaTypeFormat format) {
            boolean same = identity != null ? text == identity : text != null && content.contentEquals(text);
            return same && format == this.format ? null : "the write refusal handed another text or another format";
        }

        @Override
        public RuntimeException syntax(CharSequence text, MediaTypeFormat format, MediaTypeSyntaxException.Reason reason,
                int index) {
            return new Answered(Answer.refused(Kind.SYNTAX, reason.name(), index, null, null)
                    .besides(handed(text, format)));
        }

        @Override
        public RuntimeException length(MediaTypeFormat format, Constraint constraint, long count, long bound) {
            return new Answered(Answer.refused(Kind.CONSTRAINT, constraint.name(), null, count, bound)
                    .besides(format == this.format ? null : "the write refusal handed another format"));
        }

        @Override
        public RuntimeException constraint(CharSequence text, MediaTypeFormat format, Constraint constraint, int slash,
                int subtypeEnd) {
            int[] parts = text == null ? new int[] {-1, -1} : HubJudgement.parts(text, 0, text.length());
            return new Answered(Answer.refused(Kind.CONSTRAINT, constraint.name(), null, null, null)
                    .besides(handed(text, format)).besides(slash == parts[0] && subtypeEnd == parts[1] ? null
                            : "the write refusal handed the parts " + slash + " and " + subtypeEnd));
        }
    }

}
