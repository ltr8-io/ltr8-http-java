package io.ltr8.http;

import static io.ltr8.http.HubJudgement.Answer;
import static io.ltr8.http.HubJudgement.Kind;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import io.ltr8.vectors.HubSuite;
import io.ltr8.vectors.HubSuite.Case;
import io.ltr8.vectors.HubSuite.Refusal;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.io.TempDir;
import org.opentest4j.AssertionFailedError;

/**
 * The suite's runner, judged by wrong answers and wrong cases planted in it. The suite passing shows a right library
 * agrees with the runner; this shows the runner sees a wrong one, question by question, which no tally of the runner's
 * own can, since a comparison turned off still counts. Each test judges real cases of the suite at the pin: of each
 * format and shape, and every spelling out of bounds and value read again.
 *
 * <ul>
 *   <li>Each question asked of a case is given, alone, every kind of wrong answer in place of the library's: another
 *       verdict, kind, reason or constraint, index, count, bound, value read, text written or check, and a sink
 *       appended to. Each fails the case, naming that question.</li>
 *   <li>Each part of a case the runner builds an expected answer from is planted wrong: every question whose answer
 *       rests on it fails, so that no expected answer is built from the library or from nothing.</li>
 *   <li>A question a case's shape requires and the runner left unasked, one asked twice, a caller's refusal handed the
 *       wrong things, the library's refusal from a format given a caller's, a tally and a README list each fail.</li>
 * </ul>
 */
class HubRunnerTest {

    private static final Path CASES = HubSuite.casesDirectory("ltr8-http");

    @AfterEach
    void plantNothing() {
        HubJudgement.PLANT.remove();
    }

    /** The suite's cases at the pin, every one, as the reader reads them. */
    private static List<Case> all() {
        return HubSuite.cases(CASES, HubVectorsTest.FORMATS);
    }

    /**
     * Real cases of the suite to plant in: the first of each format and shape, of each format with options and without,
     * every spelling out of bounds and the first value read again, and a refusal of each kind of each read format.
     */
    static List<Case> samples() {
        Map<String, Case> chosen = new LinkedHashMap<>();
        for (Case c : all()) {
            if (c.octets() != null) {
                continue;
            }
            String shape = HubJudgement.shape(c);
            chosen.putIfAbsent(c.format() + ", " + shape + (c.options() == null ? "" : ", under options"), c);
            if (HubVectorsTest.outOfBounds(c) != null) {
                chosen.putIfAbsent("spelling " + c.id(), c);
            }
            if (c.refused() != null && c.refused().reason() != null) {
                chosen.putIfAbsent(c.format() + ", " + c.refused().reason(), c);
            }
            if (c.input() != null && !c.input().chars().allMatch(ch -> ch < 0x80)) {
                chosen.putIfAbsent(c.format() + ", beyond ASCII, " + shape, c);
            }
        }
        return List.copyOf(chosen.values());
    }

    /** The names a case is asked, and the answer the library gave each. */
    private static Map<String, Answer> answers(Case c) {
        Map<String, Answer> answers = new LinkedHashMap<>();
        HubJudgement.PLANT.set((name, answer) -> {
            answers.put(name, answer);
            return answer;
        });
        List<String> differences = HubVectorsTest.judge(c);
        HubJudgement.PLANT.remove();
        assertEquals(List.of(), differences, c.id());
        return answers;
    }

    private static List<String> judgedWith(Case c, BiFunction<String, Answer, Answer> plant) {
        HubJudgement.PLANT.set(plant);
        try {
            return HubVectorsTest.judge(c);
        } finally {
            HubJudgement.PLANT.remove();
        }
    }

    /** Every kind of wrong answer to put in place of {@code a}, each named for what it changes. */
    static Map<String, Answer> wrong(Answer a) {
        Map<String, Answer> wrong = new LinkedHashMap<>();
        if (a.isValue()) {
            wrong.put(a.value() instanceof Boolean ? "the check" : a.value() instanceof String ? "the text written"
                    : "the value read", Answer.value(another(a.value())));
            wrong.put("the verdict", Answer.refused(Kind.SYNTAX, "NO_SLASH", 0, null, null));
            wrong.put("nothing", Answer.nothing());
        } else if (a.isRefusal()) {
            Kind other = a.kind() == Kind.CONSTRAINT ? Kind.SYNTAX : Kind.CONSTRAINT;
            wrong.put("the kind", Answer.refused(other, a.name(), a.index(), a.count(), a.bound()));
            wrong.put(a.kind() == Kind.CONSTRAINT ? "the constraint" : "the reason",
                    Answer.refused(a.kind(), a.name() + "_PLANTED", a.index(), a.count(), a.bound()));
            wrong.put("the index", Answer.refused(a.kind(), a.name(), a.index() == null ? 0 : a.index() + 1, a.count(),
                    a.bound()));
            wrong.put("the count", Answer.refused(a.kind(), a.name(), a.index(), a.count() == null ? 1 : a.count() + 1,
                    a.bound()));
            wrong.put("the bound", Answer.refused(a.kind(), a.name(), a.index(), a.count(),
                    a.bound() == null ? 1 : a.bound() + 1));
            wrong.put("the verdict", Answer.value("a/b"));
        } else {
            wrong.put("the verdict", Answer.value("a/b"));
        }
        wrong.put("a sink appended to", a.besides("a planted sink appended to"));
        return wrong;
    }

    @SuppressWarnings("unchecked")
    private static Object another(Object value) {
        return switch (value) {
            case Boolean b -> !b;
            case String s -> s + "x";
            case Integer i -> i + 1;
            case java.math.BigInteger i -> i.add(java.math.BigInteger.ONE);
            case Map<?, ?> m -> {
                Map<String, Object> more = new TreeMap<>((Map<String, Object>) m);
                more.put("planted", "x");
                yield more;
            }
            case List<?> l -> {
                List<Object> more = new ArrayList<>(l);
                more.add(l.isEmpty() ? Map.of("type", "a", "subtype", "b", "parameters", Map.of(), "weight",
                        java.math.BigInteger.valueOf(1_000)) : l.getLast());
                yield more;
            }
            default -> "another " + value;
        };
    }

    /** Whether {@code differences} hold one of the question {@code name}. */
    private static boolean names(List<String> differences, String name) {
        return differences.stream().anyMatch(d -> d.startsWith(name + ": "));
    }

    @TestFactory
    Stream<DynamicTest> everyQuestionOfACaseSeesEveryWrongAnswer() {
        return samples().stream().map(c -> dynamicTest(c.id(), () -> {
            Map<String, Answer> answers = answers(c);
            assertTrue(answers.keySet().containsAll(HubVectorsTest.required(c)), c.id());
            for (Map.Entry<String, Answer> asked : answers.entrySet()) {
                for (Map.Entry<String, Answer> planted : wrong(asked.getValue()).entrySet()) {
                    List<String> differences = judgedWith(c, (name, answer) -> name.equals(asked.getKey())
                            ? planted.getValue() : answer);
                    assertTrue(names(differences, asked.getKey()), c.id() + ": " + asked.getKey() + " given "
                            + planted.getKey() + " wrong, " + planted.getValue() + ", passed: " + differences);
                }
            }
        }));
    }

    // Wrong cases: each expected answer is built from the case

    private static Case with(Case c, Object accepted, Refusal refused, String written, Object value) {
        return new Case(c.id(), c.format(), c.options(), c.input(), c.octets(), value, refused, accepted, written);
    }

    private static Refusal refusal(Refusal r, String reason, Integer index, String constraint, Long count) {
        return new Refusal(reason, index, constraint, r.options(), count);
    }

    /**
     * Each part of each sample planted wrong, with the questions whose expected answer rests on it: those whose
     * answer is not a check, of the stages named.
     */
    static Map<String, Map.Entry<Case, Predicate<String>>> wrongCases(Case c) {
        Map<String, Map.Entry<Case, Predicate<String>>> wrong = new LinkedHashMap<>();
        Refusal r = c.refused();
        Predicate<String> reads = n -> n.startsWith("read: ") || n.startsWith("caller: ")
                || n.matches("plain: \\w+Format\\.read.*") || n.startsWith("plain: HeldMediaTypes.parse");
        Predicate<String> quiet = n -> (n.startsWith("quiet: ") || n.matches("plain: \\w+Format\\.tryRead.*"))
                && !n.contains(".tryReadString(");
        Predicate<String> textWrites = n -> (n.startsWith("text: ") || n.startsWith("text by a caller: "))
                && !n.contains(".isWritable(");
        Predicate<String> valueWrites = n -> (n.startsWith("written") || n.startsWith("value")
                || n.startsWith("again") || n.matches("plain: \\w+Format\\.write\\(StringBuilder, (MediaType|MediaRange"
                + "|Accept)\\).*") || n.startsWith("unbounded: ") && n.contains(".write("))
                && !n.contains(".isWritable(") && !n.contains(".readMediaType(");
        switch (c.format()) {
            case "media-type", "media-range", "accept" -> {
                if (r != null && r.options()) {
                    // A case of options refused states nothing else: its one question is planted wrong above.
                    return wrong;
                } else if (c.value() != null) {
                    Predicate<String> writes = valueWrites.and(n -> !n.endsWith(".toString()"));
                    if (c.written() != null) {
                        wrong.put("written", Map.entry(with(c, null, null, respelled(c.written()), c.value()),
                                writes));
                    } else if (r.count() != null) {
                        wrong.put("count", Map.entry(with(c, null, refusal(r, null, null, r.constraint(),
                                r.count() + 1), null, c.value()), writes));
                    } else {
                        wrong.put("constraint", Map.entry(with(c, null, refusal(r, null, null, r.constraint()
                                .equals("types") ? "suffixes" : "types", null), null, c.value()), writes));
                    }
                } else if (r == null) {
                    wrong.put("accepted", Map.entry(with(c, another(c.accepted()), null, c.written(), null),
                            reads.or(quiet).and(n -> !n.contains(".readString("))));
                    // Of the same length, so that a spelling out of bounds stays one, refused with the same count.
                    wrong.put("written", Map.entry(with(c, c.accepted(), null, respelled(c.written()), null),
                            valueWrites.and(n -> HubVectorsTest.outOfBounds(c) == null || n.startsWith("unbounded")
                                    || n.endsWith(".toString()"))));
                } else if (r.reason() != null) {
                    wrong.put("reason", Map.entry(with(c, null, refusal(r, r.reason() + "_PLANTED", r.index(), null,
                            null), null, null), reads.or(textWrites)));
                    wrong.put("index", Map.entry(with(c, null, refusal(r, r.reason(), r.index() == null ? 0
                            : r.index() + 1, null, null), null, null), reads.or(textWrites)));
                } else {
                    Long count = r.count() == null ? null : r.count() + 1;
                    Predicate<String> rests = HubSuite.LENGTHS.contains(r.constraint()) ? reads.or(textWrites)
                            : reads.or(textWrites).or(valueWrites);
                    // Another constraint of the same kind, so that the case keeps its shape and its questions.
                    String other = HubSuite.LENGTHS.contains(r.constraint())
                            ? r.constraint().equals("max_length") ? "min_length" : "max_length"
                            : r.constraint().equals("types") ? "suffixes" : "types";
                    wrong.put("constraint", Map.entry(with(c, null, refusal(r, null, null, other, r.count()), null,
                            null), rests));
                    if (count != null) {
                        wrong.put("count", Map.entry(with(c, null, refusal(r, null, null, r.constraint(), count),
                                null, null), rests));
                    }
                }
            }
            case "token-or-quoted-string" -> wrong.put("written", Map.entry(c.written() != null
                    ? with(c, null, null, c.written() + "x", c.value())
                    : with(c, null, refusal(r, "BEYOND_ASCII", null, null, null), null, c.value()), n -> true));
            case "accept-weight" -> wrong.put("written", Map.entry(with(c, null, null, c.written() + "0", c.value()),
                    n -> true));
            default -> {
                if (r != null) {
                    wrong.put("reason", Map.entry(with(c, null, refusal(r, "PLANTED", r.index(), null, null), null,
                            null), n -> n.startsWith("read: ")));
                    wrong.put("index", Map.entry(with(c, null, refusal(r, r.reason(), r.index() + 1, null, null),
                            null, null), n -> n.startsWith("read: ")));
                } else {
                    // Of accept-text, a text read or written as given rests on the input, and a check on the verdict.
                    Predicate<String> asGiven = n -> n.contains(".readString(") || n.contains(".tryReadString(")
                            || n.contains(".write(StringBuilder, String)") || n.contains(".isWritable(");
                    wrong.put("accepted", Map.entry(with(c, another(c.accepted()), null, null, null),
                            n -> (!n.startsWith("check: ") || c.accepted() instanceof Boolean) && !asGiven.test(n)));
                }
            }
        }
        return wrong;
    }

    /** {@code text} with its last character another, of the same length. */
    private static String respelled(String text) {
        return text.isEmpty() ? "x" : text.substring(0, text.length() - 1) + (text.endsWith("x") ? "y" : "x");
    }

    @TestFactory
    Stream<DynamicTest> everyExpectedAnswerRestsOnTheCase() {
        return samples().stream().map(c -> dynamicTest(c.id(), () -> {
            Map<String, Answer> answers = answers(c);
            Map<String, Map.Entry<Case, Predicate<String>>> wrong = wrongCases(c);
            assertEquals(HubJudgement.shape(c).equals("options"), wrong.isEmpty(), c.id());
            for (Map.Entry<String, Map.Entry<Case, Predicate<String>>> planted : wrong.entrySet()) {
                Case w = planted.getValue().getKey();
                List<String> differences = HubVectorsTest.judge(w);
                assertFalse(differences.isEmpty(), c.id() + " with its " + planted.getKey() + " wrong passed");
                Set<String> rest = new TreeSet<>();
                for (String name : answers.keySet()) {
                    // A value read again whose canonical text breaks a length the case sets is refused for that.
                    Answer answer = answers.get(name);
                    boolean length = name.startsWith("again") && answer.isRefusal()
                            && !answer.name().equalsIgnoreCase(c.refused().constraint());
                    if (planted.getValue().getValue().test(name) && !length && !names(differences, name)) {
                        rest.add(name);
                    }
                }
                assertEquals(Set.of(), rest, c.id() + " with its " + planted.getKey() + " wrong: these passed");
            }
        }));
    }

    // The wrapper, the judgement and a caller's refusals

    @Test
    void aQuestionLeftUnaskedOrAskedTwiceIsAFaultOfTheReader() {
        Case c = samples().getFirst();
        List<String> required = HubVectorsTest.required(c);
        assertEquals(List.of(), HubJudgement.judged(c, required, j -> required.forEach(n -> j.ask(n,
                Answer.value("a"), () -> Answer.value("a")))));
        List<String> unasked = HubJudgement.judged(c, required, j -> required.subList(1, required.size())
                .forEach(n -> j.ask(n, Answer.value("a"), () -> Answer.value("a"))));
        assertEquals(List.of("fault of the reader: it asked no " + required.getFirst()), unasked);
        List<String> twice = HubJudgement.judged(c, List.of("q"), j -> {
            j.ask("q", Answer.value("a"), () -> Answer.value("a"));
            j.ask("q", Answer.value("a"), () -> Answer.value("a"));
        });
        assertEquals(List.of("fault of the reader: it asked q twice"), twice);
        HubJudgement.tallies();
    }

    /** Every format and shape requires its questions: none requires none, and each names those of its kind. */
    @Test
    void everyShapeRequiresItsQuestions() {
        Map<String, Integer> least = new TreeMap<>();
        for (Case c : samples()) {
            List<String> required = HubVectorsTest.required(c);
            assertEquals(new LinkedHashSet<>(required).size(), required.size(), c.id() + " requires a name twice");
            least.merge(c.format() + ", " + HubJudgement.shape(c), required.size(), Math::min);
            if (c.format().equals("media-type") && c.input() != null && c.accepted() != null) {
                assertTrue(required.containsAll(List.of(
                        "written: MediaTypeFormat.write(StringBuilder, MediaType)",
                        "written: MediaTypeFormat.isWritable(CharSequence, int, int, int, int) of String",
                        "text: MediaTypeFormat.write(StringBuilder, CharSequence, int, int, int, int) of a range of"
                                + " StringBuilder",
                        "caller: MediaTypeFormat.readValue(CharSequence, MediaTypeValue) of CharBuffer")), c.id());
            }
            if (c.format().equals("media-type") && c.input() != null && c.options() == null
                    && !HubJudgement.shape(c).equals("options")) {
                assertTrue(required.containsAll(HubVectorsTest.plainReads()), c.id() + " requires the plain reads");
            }
            if (c.value() != null && List.of("media-type", "media-range", "accept").contains(c.format())) {
                assertTrue(required.stream().anyMatch(n -> n.startsWith("made: ")), c.id());
                assertTrue(required.stream().anyMatch(n -> n.startsWith("value by a caller: ")
                        && n.contains(".write(")), c.id());
            }
            if (c.format().equals("accept") && c.input() != null && !HubJudgement.shape(c).equals("options")) {
                assertTrue(required.containsAll(List.of("text: AcceptFormat.write(StringBuilder, String) of String",
                        "text by a caller: AcceptFormat.write(StringBuilder, String) of String",
                        "text: AcceptFormat.isWritable(CharSequence) of String")), c.id());
            }
        }
        least.forEach((shape, n) -> assertTrue(n >= 1, shape));
    }

    /**
     * A media type refused for an option, whose canonical text breaks a length the case sets, is refused for that
     * length when it is written again, with the count of that text. No case of the suite at the pin is one, so a case
     * is made here: {@code a/b ; c=d}, of 9 code points, read under a {@code min_length} of 9 and refused for
     * {@code types}, is written {@code a/b;c=d}, of 7.
     */
    @Test
    void aValueReadAgainIsRefusedForALengthTheCaseSetsBeforeItsConstraint() {
        Map<String, Object> options = Map.of("min_length", java.math.BigInteger.valueOf(9), "types", List.of("x"));
        Case c = new Case("planted.again.1", "media-type", options, "a/b ; c=d", null, null,
                new Refusal(null, null, "types", false), null, null);
        Map<String, Answer> answers = answers(c);
        assertEquals(Answer.refused(Kind.CONSTRAINT, "MIN_LENGTH", null, 7L, 9L),
                answers.get("again: MediaTypeFormat.write(StringBuilder, MediaType)"));
        assertEquals(Answer.value(false), answers.get("again: MediaTypeFormat.isWritable(MediaType)"));
        HubJudgement.tallies();
    }

    /** A question whose call raises anything else is answered so, and agrees with no value, nothing or refusal. */
    @Test
    void aCallThatRaisesIsAnAnswerOfItsOwn() {
        for (Answer expected : List.of(Answer.nothing(), Answer.value("a/b"),
                Answer.refused(Kind.SYNTAX, "NO_SLASH", null, null, null))) {
            List<String> differences = HubJudgement.judged(samples().getFirst(), List.of("q"), j -> j.ask("q",
                    expected, () -> {
                        throw new IllegalStateException("planted");
                    }));
            assertTrue(names(differences, "q"), expected + ": " + differences);
        }
        HubJudgement.tallies();
        Answer raised = HubJudgement.refusal(new IllegalStateException("planted"));
        assertNotNull(raised.raised());
        assertFalse(raised.absent() || raised.isValue() || raised.isRefusal(), String.valueOf(raised));
    }

    @Test
    void aWriteThatAppendsBeforeItRefusesIsSeen() {
        Answer refused = HubJudgement.write(s -> {
            s.append("a/b");
            throw new MediaTypeConstraintException(MediaTypeConstraintException.Constraint.MAX_LENGTH, 3, 2);
        }, null);
        assertEquals("CONSTRAINT", refused.kind().name());
        assertNotNull(refused.besides());
        Answer clean = HubJudgement.write(s -> {
            throw new MediaTypeConstraintException(MediaTypeConstraintException.Constraint.MAX_LENGTH, 3, 2);
        }, null);
        assertEquals(Answer.refused(Kind.CONSTRAINT, "MAX_LENGTH", null, 3L, 2L), clean);
        Answer overwritten = HubJudgement.write(s -> s.setLength(0), null);
        assertNotNull(overwritten.besides());
    }

    @Test
    void anIndexInsideACharacterOrPastTheTextIsSeen() {
        String text = "\uD83D\uDE00a";
        Answer refused = Answer.refused(Kind.SYNTAX, "NO_SLASH", 1, null, null);
        assertNotNull(HubJudgement.inCodePoints(refused, text, 0).besides(), "an index inside a pair");
        assertNotNull(HubJudgement.inCodePoints(refused.at(4), text, 0).besides(), "an index past the text");
        assertEquals(refused.at(1), HubJudgement.inCodePoints(refused.at(2), text, 0));
        assertEquals(refused.at(1), HubJudgement.inCodePoints(refused.at(5), text, 3));
    }

    @Test
    void theLibrarysOwnRefusalFromAFormatGivenACallersIsSeen() {
        assertThrows(HubJudgement.Answered.class, () -> HubJudgement.byCaller(() -> {
            throw new MediaTypeConstraintException(MediaTypeConstraintException.Constraint.TYPES);
        }));
        Answer read = HubJudgement.outcome(() -> HubJudgement.byCaller(() -> MediaTypeFormat.STANDARD
                .readMediaType("a")), HubJudgement::mediaType, "a", 0);
        assertNotNull(read.besides());
        Answer write = HubJudgement.write(HubJudgement.writingByCaller(s -> AcceptFormat.STANDARD.write(s, "a")), "a");
        assertNotNull(write.besides());
    }

    @Test
    void aCallersRefusalHandedTheWrongThingsSaysSo() {
        String text = "a/b";
        MediaTypeFormat format = MediaTypeFormat.STANDARD;
        HubVectorsTest.CallerRead read = new HubVectorsTest.CallerRead(text, 0, 3);
        read.format = format;
        assertNull(read.handed(text, 0, 3, format));
        assertNotNull(read.handed(new StringBuilder(text), 0, 3, format), "another sequence");
        assertNotNull(read.handed(text, 1, 3, format), "another start");
        assertNotNull(read.handed(text, 0, 2, format), "another end");
        assertNotNull(read.handed(text, 0, 3, MediaTypeFormat.builder().build()), "another format");
        HubJudgement.Answered parts = (HubJudgement.Answered) read.constraint(text, 0, 3, format,
                MediaTypeConstraintException.Constraint.TYPES, 2, 3);
        assertNotNull(parts.answer.besides(), "other parts");
        HubVectorsTest.CallerWrite write = new HubVectorsTest.CallerWrite(null, text);
        write.format = format;
        assertNull(write.handed(new StringBuilder(text), format));
        assertNotNull(write.handed("a/c", format), "another text");
        assertNotNull(write.handed(text, MediaTypeFormat.builder().build()), "another format");
        HubJudgement.Answered writeParts = (HubJudgement.Answered) write.constraint(text, format,
                MediaTypeConstraintException.Constraint.TYPES, 1, 2);
        assertNotNull(writeParts.answer.besides(), "a write refusal handed other parts");
        assertNull(((HubJudgement.Answered) write.constraint(text, format,
                MediaTypeConstraintException.Constraint.TYPES, 1, 3)).answer.besides());
        HubJudgement.Answered writeLength = (HubJudgement.Answered) write.length(MediaTypeFormat.builder().build(),
                MediaTypeConstraintException.Constraint.MAX_LENGTH, 3, 2);
        assertNotNull(writeLength.answer.besides(), "a write refusal of a length handed another format");
        assertNull(((HubJudgement.Answered) write.length(format, MediaTypeConstraintException.Constraint.MAX_LENGTH,
                3, 2)).answer.besides());
        HubVectorsTest.CallerWrite same = new HubVectorsTest.CallerWrite(text, text);
        same.format = format;
        assertNotNull(same.handed(new StringBuilder(text), format), "an equal text that is not the one written");
        Object made = new HubVectorsTest.Valued(text, 0, 3).of(text, 0, 3, 2, 3);
        assertTrue(made instanceof String, "a value function handed other parts");
        Object other = new HubVectorsTest.Valued(text, 0, 3).of(new StringBuilder(text), 0, 3, 1, 3);
        assertTrue(other instanceof String, "a value function handed another sequence");
        assertTrue(new HubVectorsTest.Valued(text, 0, 3).of(text, 0, 3, 1, 3) instanceof MediaType);

        AcceptVectors.CallerRead accept = new AcceptVectors.CallerRead(text, 0, 3);
        accept.format = AcceptFormat.STANDARD;
        HubJudgement.Answered handed = (HubJudgement.Answered) accept.length(text, 0, 2, AcceptFormat.STANDARD,
                AcceptConstraintException.Constraint.MAX_LENGTH, 3, 2);
        assertNotNull(handed.answer.besides(), "another end");
        AcceptVectors.CallerWrite field = new AcceptVectors.CallerWrite(text);
        field.format = AcceptFormat.STANDARD;
        HubJudgement.Answered syntax = (HubJudgement.Answered) field.syntax(new StringBuilder(text),
                AcceptFormat.STANDARD, AcceptSyntaxException.Reason.NO_SLASH, 0);
        assertNotNull(syntax.answer.besides(), "another text");
        HubJudgement.Answered length = (HubJudgement.Answered) field.length(AcceptFormat.builder().build(),
                AcceptConstraintException.Constraint.MAX_LENGTH, 3, 2);
        assertNotNull(length.answer.besides(), "another format");
    }

    /** The runner's canonical text and its other spelling are its own, and read to the same value. */
    @Test
    void theRunnersSpellingsReadToTheValue() {
        for (Case c : all()) {
            if (c.value() == null || c.refused() != null && c.refused().options()) {
                continue;
            }
            switch (c.format()) {
                case "media-type" -> {
                    String spelled = HubJudgement.respelled(c.value());
                    int[] parts = HubJudgement.parts(spelled, 0, spelled.length());
                    assertEquals(c.value(), HubJudgement.mediaType(MediaType.of(spelled, 0, spelled.length(),
                            parts[0], parts[1])), c.id());
                    assertFalse(spelled.equals(HubJudgement.canonical(c.value())), c.id());
                }
                case "media-range", "accept" -> {
                    boolean field = c.format().equals("accept");
                    Object made = AcceptVectors.make(c.value(), field);
                    assertEquals(c.value(), field ? HubJudgement.accept(made) : HubJudgement.range(made), c.id());
                }
                default -> {
                }
            }
        }
    }

    // The tallies and the README's list

    @Test
    void aTallyThatDiffersFromTheFigureFails() throws Throwable {
        Map<String, Integer> figures = new HashMap<>(HubVectorsTest.FIGURES);
        figures.merge("again", 1, Integer::sum);
        List<DynamicTest> tests = HubVectorsTest.tests(CASES, figures);
        for (DynamicTest test : tests.subList(0, tests.size() - 1)) {
            test.getExecutable().execute();
        }
        AssertionFailedError failed = assertThrows(AssertionFailedError.class,
                () -> tests.getLast().getExecutable().execute());
        assertTrue(failed.getMessage().contains("it counts 118 of again, and the suite at the pin comes to 119"),
                failed.getMessage());
    }

    /** The suite's last test fails where a form outside the table was called over the run, and names it alone. */
    @Test
    void aFormCalledOutsideTheTableFailsTheRunsLastTest() throws Throwable {
        List<DynamicTest> tests = HubVectorsTest.tests(CASES, HubVectorsTest.FIGURES);
        for (DynamicTest test : tests.subList(0, tests.size() - 1)) {
            test.getExecutable().execute();
        }
        Forms.count("MediaTypeFormat.minLength()");
        AssertionFailedError failed = assertThrows(AssertionFailedError.class,
                () -> tests.getLast().getExecutable().execute());
        assertEquals("fault of the reader: a case called MediaTypeFormat.minLength(), which the table does not ask",
                failed.getMessage());
    }

    @Test
    void theReadmesListOfSpellingsIsHeldBothWays(@TempDir Path dir) throws IOException {
        String readme = Files.readString(CASES.resolve("README.md"), StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("README.md"), readme, StandardCharsets.UTF_8);
        Set<String> found = new TreeSet<>();
        for (Case c : all()) {
            if (HubVectorsTest.outOfBounds(c) != null) {
                found.add(c.id());
            }
        }
        assertEquals(13, found.size());
        assertEquals(List.of(), HubVectorsTest.spellingsFaults(dir, found));
        Set<String> fewer = new TreeSet<>(found);
        fewer.remove("choice-accept-length.default.9");
        assertEquals(1, HubVectorsTest.spellingsFaults(dir, fewer).size(), "a case the runner did not find");
        Set<String> more = new TreeSet<>(found);
        more.add("choice-length-limit.spelling.1");
        assertEquals(1, HubVectorsTest.spellingsFaults(dir, more).size(), "a case the README does not list");
        Files.writeString(dir.resolve("README.md"), readme.replace("`choice-length-limit.spelling.6`,\n", ""),
                StandardCharsets.UTF_8);
        assertEquals(1, HubVectorsTest.spellingsFaults(dir, found).size(), "a case dropped from the README");
    }

    /** What the wrong answers are, each a kind the contract's reader's own tests name. */
    @Test
    void theWrongAnswersAreEveryKindTheContractNames() {
        Set<String> kinds = new TreeSet<>();
        Function<Answer, Set<String>> of = a -> wrong(a).keySet();
        kinds.addAll(of.apply(Answer.value(true)));
        kinds.addAll(of.apply(Answer.value("a/b")));
        kinds.addAll(of.apply(Answer.value(Map.of())));
        kinds.addAll(of.apply(Answer.refused(Kind.SYNTAX, "NO_SLASH", 0, null, null)));
        kinds.addAll(of.apply(Answer.refused(Kind.CONSTRAINT, "MAX_LENGTH", null, 3L, 2L)));
        assertEquals(new TreeSet<>(List.of("a sink appended to", "nothing", "the bound", "the check",
                "the constraint", "the count", "the index", "the kind", "the reason", "the text written",
                "the value read", "the verdict")), kinds);
    }

    // The forms: the name a question records is the method it calls, of the text and the range it was handed

    /** The judgement of {@code c}, with no plant, whose questions and calls a test reads. */
    private static HubJudgement.Judgement judgement(Case c) {
        Map.Entry<HubJudgement.Judgement, List<String>> judged = HubJudgement.judgement(c, HubVectorsTest.required(c),
                j -> HubVectorsTest.ask(c, j));
        assertEquals(List.of(), judged.getValue(), c.id());
        return judged.getKey();
    }

    /**
     * Every form the table asks is called by the cases of the suite, and none it does not ask; the faults the suite's run
     * adds of its forms, {@link HubVectorsTest#formFaults}, are none, and a form the cases leave uncalled, or one called
     * outside the table, is one of them.
     */
    @Test
    void everyFormTheTableAsksIsCalledOverTheSuite() {
        Forms.counted();
        for (Case c : all()) {
            if (c.octets() == null) {
                HubVectorsTest.judge(c);
            }
        }
        HubJudgement.tallies();
        HubJudgement.spellings();
        Map<String, Integer> counted = Forms.counted();
        assertEquals(Forms.ASKED, counted.keySet());
        assertEquals(List.of(), HubVectorsTest.formFaults(counted));
        Map<String, Integer> missing = new TreeMap<>(counted);
        missing.remove("FieldGrammar.isTchar(int)");
        assertEquals(List.of("fault of the reader: the table asks FieldGrammar.isTchar(int), and no case called it"),
                HubVectorsTest.formFaults(missing));
        Map<String, Integer> extra = new TreeMap<>(counted);
        extra.put("MediaTypeFormat.minLength()", 1);
        assertEquals(List.of("fault of the reader: a case called MediaTypeFormat.minLength(), which the table does not"
                + " ask"), HubVectorsTest.formFaults(extra));
    }

    @Test
    void theTableOfFormsIsEveryPublicMethodBothWays() {
        assertEquals(List.of(), Forms.tableFaults());
        assertTrue(Forms.METHODS.keySet().containsAll(List.of("HeldMediaTypes.holding(Collection)",
                "HeldMediaTypes.holding(MediaType[])", "HeldMediaTypes.mediaTypes()")));
        assertEquals(Forms.METHODS.size(), Forms.ASKED.size() + Forms.SET_ASIDE.size());
        // A public method the table does not hold, a form it holds that is no public method, and one both asked and
        // set aside, each fail.
        Set<String> asked = new TreeSet<>(Forms.ASKED);
        asked.remove("HeldMediaTypes.parse(CharSequence)");
        assertEquals(1, Forms.tableFaults(asked, Forms.SET_ASIDE, Forms.METHODS.keySet()).size());
        asked.add("HeldMediaTypes.parse(CharSequence)");
        asked.add("MediaTypeFormat.readMediaType(String)");
        assertEquals(1, Forms.tableFaults(asked, Forms.SET_ASIDE, Forms.METHODS.keySet()).size());
        asked.remove("MediaTypeFormat.readMediaType(String)");
        asked.add("HeldMediaTypes.mediaTypes()");
        assertEquals(1, Forms.tableFaults(asked, Forms.SET_ASIDE, Forms.METHODS.keySet()).size());
        // Each name calls the method of its own signature, and a name that calls its sibling fails: the check and the
        // write of a text, of one type and meant to answer alike.
        Forms.METHODS.forEach((name, method) -> assertEquals(name, Forms.signature(method), "the method of " + name));
        assertEquals(List.of(), Forms.methodFaults(Forms.METHODS));
        Map<String, Method> swapped = new TreeMap<>(Forms.METHODS);
        swapped.put("MediaTypeFormat.isWritable(CharSequence)",
                Forms.METHODS.get("MediaTypeFormat.isValid(CharSequence)"));
        assertEquals(List.of("fault of the reader: MediaTypeFormat.isWritable(CharSequence) calls"
                + " MediaTypeFormat.isValid(CharSequence)"), Forms.methodFaults(swapped));
    }

    @Test
    void aFormCalledOutsideTheTableOrOutsideAQuestionIsAFaultOfTheReader() {
        assertThrows(IllegalStateException.class, () -> Forms.call(MediaTypeFormat.STANDARD,
                "MediaTypeFormat.readMediaType(CharSequence)", "a/b"), "outside a question");
        List<String> differences = HubJudgement.judged(samples().getFirst(), List.of(), j -> j.ask("q",
                Answer.value("a/b"), () -> Answer.value(Forms.call(MediaTypeFormat.STANDARD,
                        "MediaTypeFormat.minLength()"))));
        assertTrue(differences.getFirst().contains("is no form the table asks"), String.valueOf(differences));
        HubJudgement.tallies();
        assertTrue(Forms.countFaults(Map.of()).size() == Forms.ASKED.size(), "a form the table asks and none called");
        Map<String, Integer> every = new TreeMap<>();
        Forms.ASKED.forEach(f -> every.put(f, 1));
        assertEquals(List.of(), Forms.countFaults(every));
        every.put("MediaTypeFormat.minLength()", 1);
        assertEquals(1, Forms.countFaults(every).size(), "a form called that the table does not ask");
    }

    /**
     * A question's name is what it called: a form swapped for its sibling, whole for ranged or ranged for whole, or
     * of another type of text, or of all of a sequence for a range of it, records another name, and its case's
     * required names fall short.
     */
    @Test
    void aQuestionsNameIsTheFormItCalledOfTheTextItWasHanded() {
        Case c = samples().stream().filter(s -> s.format().equals("media-type") && s.accepted() != null
                && s.options() == null).findFirst().orElseThrow();
        String text = c.input();
        String buffer = "x" + text + "y";
        String tryString = "MediaTypeFormat.tryReadString(CharSequence)";
        String tryStringRange = "MediaTypeFormat.tryReadString(CharSequence, int, int)";
        Map<String, Runnable> swaps = new LinkedHashMap<>();
        MediaTypeFormat f = MediaTypeFormat.builder().build();
        swaps.put("quiet: " + tryString + " of StringBuilder", () -> Forms.call(f, tryString,
                new StringBuilder(text)));
        swaps.put("quiet: " + tryStringRange + " of StringBuilder", () -> Forms.call(f, tryStringRange,
                new StringBuilder(text), 0, text.length()));
        swaps.put("quiet: " + tryStringRange + " of a range of String", () -> Forms.call(f, tryStringRange, buffer, 1,
                1 + text.length()));
        swaps.put("quiet: " + tryString + " of String on STANDARD", () -> Forms.call(MediaTypeFormat.STANDARD,
                tryString, text));
        swaps.put("quiet: " + tryString + " of String", () -> Forms.call(MediaTypeFormat.builder().build(),
                tryString, text));
        swaps.put("check: MediaTypeFormat.isValid(CharSequence) of String", () -> Forms.call(
                MediaTypeFormat.builder().build(), "MediaTypeFormat.isValid(CharSequence)", text));
        swaps.put("quiet", () -> MediaTypeFormat.STANDARD.tryReadString(text));
        for (Map.Entry<String, Runnable> swap : swaps.entrySet()) {
            HubJudgement.Judgement j = new HubJudgement.Judgement();
            j.ask(swap.getKey().contains(":") ? swap.getKey().substring(0, swap.getKey().indexOf(':')) : swap.getKey(),
                    Answer.value("a"), () -> {
                        swap.getValue().run();
                        return Answer.value("a");
                    });
            assertEquals(Set.of(swap.getKey()), j.asked, swap.getKey());
        }
        // Each media type case's required names are the names its questions record, and none of them twice.
        HubJudgement.Judgement j = judgement(c);
        assertEquals(new TreeSet<>(HubVectorsTest.required(c)), new TreeSet<>(j.asked), c.id());
        HubJudgement.tallies();
    }

    /** The text about a range is text: a range read from 0, or to the sequence's end, would read it. */
    @Test
    void theTextAboutEachRangeIsNotEmpty() throws ReflectiveOperationException {
        for (Map.Entry<Class<?>, List<String>> about : Map.of(HubVectorsTest.class, List.of("BEFORE", "AFTER"),
                AcceptVectors.class, List.of("PAIR", "NAME_CHARACTER", "LIST_BEFORE", "LIST_AFTER"),
                FieldGrammarVectors.class, List.of("PAIR")).entrySet()) {
            for (String name : about.getValue()) {
                java.lang.reflect.Field field = about.getKey().getDeclaredField(name);
                field.setAccessible(true);
                assertFalse(((String) field.get(null)).isEmpty(), about.getKey().getSimpleName() + "." + name);
            }
        }
    }

    /**
     * Each question of a range, of every sample, is planted with its range from 0, and then with its range to the
     * sequence's end, alone: each plant fails its question in some case of the suite of the formats that ask it, the
     * first to fail ending the search. So no ranged question is asked of all of a sequence, or of a range that begins
     * at its start, or one that ends at its end, whatever its name.
     */
    @Test
    void everyRangedQuestionIsAskedOfARangeWithTextOnBothSides() {
        // Every ranged call a required name holds, by its site and its name with the type of its text, so that each
        // type a form is asked of is planted on its own.
        Map<String, Set<String>> ranged = new TreeMap<>();
        Map<String, List<Case>> byFormat = new LinkedHashMap<>();
        for (Case c : all()) {
            if (c.octets() != null) {
                continue;
            }
            byFormat.computeIfAbsent(c.format(), k -> new ArrayList<>()).add(c);
            for (String name : HubVectorsTest.required(c)) {
                int colon = name.indexOf(": ");
                for (String call : colon < 0 ? new String[0] : name.substring(colon + 2).split(" then ")) {
                    if (call.contains(" of a range of ")) {
                        ranged.computeIfAbsent(name.substring(0, colon) + "\u0000" + call, k -> new TreeSet<>())
                                .add(c.format());
                    }
                }
            }
        }
        // The samples ask no ranged call the required names do not hold.
        for (Case c : samples()) {
            for (Forms.Calls asked : judgement(c).calls.values()) {
                for (String call : asked.names) {
                    if (call.contains(" of a range of ")) {
                        assertTrue(ranged.containsKey(asked.site + "\u0000" + call), asked.site + ": " + call);
                    }
                }
            }
        }
        assertTrue(ranged.size() >= 80, "the ranged questions: " + ranged.size());
        List<String> passed = new ArrayList<>();
        for (Map.Entry<String, Set<String>> question : ranged.entrySet()) {
            String site = question.getKey().substring(0, question.getKey().indexOf('\u0000'));
            String call = question.getKey().substring(question.getKey().indexOf('\u0000') + 1);
            for (boolean fromZero : List.of(true, false)) {
                Forms.RANGE_PLANT.set(new Forms.RangePlant(site, call, fromZero));
                try {
                    boolean failed = question.getValue().stream().flatMap(format -> byFormat.get(format).stream())
                            .anyMatch(c -> HubVectorsTest.judge(c).stream().anyMatch(d -> d.startsWith(site + ": ")
                                    && d.contains(call)));
                    if (!failed) {
                        passed.add(site + ": " + call + (fromZero ? ", from 0" : ", to the end"));
                    }
                } finally {
                    Forms.RANGE_PLANT.remove();
                }
            }
        }
        HubJudgement.tallies();
        assertEquals(List.of(), passed, "a range planted wrong that no sample saw");
    }

    /**
     * A question of a format given a caller's refusal, of a case refused for a reason or a length, takes the caller's
     * path: the form throws the caller's own exception, {@link HubJudgement.Answered}, and not the library's. A
     * quiet read and a check throw nothing.
     */
    @Test
    void aCallersRefusalIsTheOneTheFormThrows() {
        int callers = 0;
        for (Case c : samples()) {
            String shape = HubJudgement.shape(c);
            if (!shape.startsWith("refused") && !shape.equals("value refused")) {
                continue;
            }
            HubJudgement.Judgement j = judgement(c);
            for (Map.Entry<String, Forms.Calls> asked : j.calls.entrySet()) {
                Forms.Calls calls = asked.getValue();
                for (Map.Entry<String, Class<?>> thrown : calls.thrown.entrySet()) {
                    if (calls.site.equals("caller") || calls.site.endsWith(" by a caller")) {
                        if (!thrown.getKey().contains(".isWritable(")) {
                            assertEquals(HubJudgement.Answered.class, thrown.getValue(), c.id() + ": " + asked.getKey());
                            callers++;
                        }
                    } else if (calls.site.equals("quiet") || calls.site.equals("check")) {
                        assertNull(thrown.getValue(), c.id() + ": " + asked.getKey());
                    }
                }
            }
        }
        assertTrue(callers >= 100, "the caller's questions of refused cases: " + callers);
        HubJudgement.tallies();
    }

    /** The README's writer's reasons, writer's options and limits, each planted wrong, are each a fault. */
    @Test
    void theReadmesWritersReasonsOptionsAndLimitsPlantedWrongAreFaults() throws IOException {
        String readme = Files.readString(CASES.resolve("README.md"), StandardCharsets.UTF_8);
        assertEquals(List.of(), HubVectorsTest.readmeFaults(readme));
        String row = readme.lines().filter(l -> l.startsWith("| `QUOTED_CHARACTER` | `token-or-quoted-string` |"))
                .findFirst().orElseThrow();
        Map<String, String> planted = new LinkedHashMap<>();
        planted.put("the reason's row dropped", readme.replace(row + "\n", ""));
        planted.put("a reason of another format", readme.replace(row, row.replace("`token-or-quoted-string`",
                "`media-type`")));
        planted.put("an option a writer's", readme.replace("No option of this library is a writer's.\n",
                "| Option | Of | What |\n|---|---|---|\n| `max_length` | `media-type` | a bound |\n"));
        planted.put("a refusal a limit", readme.replace("No refusal of this library is a limit.", "A limit."));
        planted.put("a ceiling moved", readme.replace("| `accept` | 1,024 | 8,192 |", "| `accept` | 1,024 | 4,096 |"));
        for (Map.Entry<String, String> plant : planted.entrySet()) {
            assertFalse(plant.getValue().equals(readme), plant.getKey() + " changed nothing");
            assertFalse(HubVectorsTest.readmeFaults(plant.getValue()).isEmpty(), plant.getKey() + " passed");
        }
    }
}
