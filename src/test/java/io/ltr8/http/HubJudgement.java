package io.ltr8.http;

import io.ltr8.vectors.HubSuite;
import io.ltr8.vectors.HubSuite.Case;
import io.ltr8.vectors.HubSuite.Refusal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * A case of the suite as the runner judges it. Every question asked of the library is told to the case's
 * {@link Judgement} by name, with the answer the case asks of it, and compared there, whole: an {@link Answer} is a
 * value, nothing, or a refusal of a kind, named, with its index, its count and its bound, and anything else wrong of it
 * besides, and two answers agree only where every part does. The per-case wrapper, {@link #judged}, holds the names
 * asked to those the case's shape requires, so that a question left out fails, and counts each case over the suite
 * ({@link #TALLIES}).
 */
final class HubJudgement {

    /** What a sink holds before a write, which a refused write leaves as it was. */
    static final String BEFORE = "ab";

    /**
     * The kinds of a refusal: a format's syntax refusal, of a media type or of {@code Accept}; a format's constraint
     * refusal; the field grammar's {@link FieldSyntaxException}.
     */
    enum Kind { SYNTAX, CONSTRAINT, FIELD }

    /**
     * One answer: exactly one of a value, nothing ({@code absent}), a refusal of a {@code kind} with its {@code name},
     * and anything raised besides; and {@code besides}, what else is wrong with it, which no expected answer holds. A
     * refusal's {@code index} counts code points of the case's text, and {@code count} and {@code bound} are a length's.
     */
    record Answer(Object value, boolean absent, Kind kind, String name, Integer index, Long count, Long bound,
                  String raised, String besides) {

        static Answer value(Object value) {
            return new Answer(Objects.requireNonNull(value, "value"), false, null, null, null, null, null, null, null);
        }

        static Answer nothing() {
            return new Answer(null, true, null, null, null, null, null, null, null);
        }

        static Answer refused(Kind kind, String name, Integer index, Long count, Long bound) {
            return new Answer(null, false, Objects.requireNonNull(kind, "kind"), Objects.requireNonNull(name, "name"),
                    index, count, bound, null, null);
        }

        static Answer raised(Throwable e) {
            return new Answer(null, false, null, null, null, null, null, String.valueOf(e), null);
        }

        boolean isValue() {
            return value != null;
        }

        boolean isRefusal() {
            return kind != null;
        }

        /** This answer with {@code wrong} besides, joined to anything already wrong with it. */
        Answer besides(String wrong) {
            return wrong == null ? this : new Answer(value, absent, kind, name, index, count, bound, raised,
                    besides == null ? wrong : besides + "; " + wrong);
        }

        /** This refusal with its index as {@code index}. */
        Answer at(Integer index) {
            return new Answer(value, absent, kind, name, index, count, bound, raised, besides);
        }

        @Override
        public String toString() {
            String said = value != null ? (value instanceof String s ? HubSuite.show(s) : String.valueOf(value))
                    : absent ? "nothing" : raised != null ? "raised " + raised
                    : kind.name().toLowerCase(Locale.ROOT) + " " + name + (index == null ? "" : " at " + index)
                    + (count == null ? "" : " of the count " + count) + (bound == null ? "" : " and the bound " + bound);
            return besides == null ? said : said + " (and " + besides + ")";
        }
    }

    /** Thrown by a caller's refusal of the runner, holding what it was handed as an answer, its index in UTF-16 units. */
    static final class Answered extends RuntimeException {
        final Answer answer;

        Answered(Answer answer) {
            super(null, null, false, false);
            this.answer = answer;
        }
    }

    /**
     * What a test of the runner plants in place of the library's answer to the question it names, or the answer as it
     * is; outside those tests, always the answer as it is.
     */
    static final ThreadLocal<BiFunction<String, Answer, Answer>> PLANT = ThreadLocal.withInitial(() -> (n, a) -> a);

    private HubJudgement() {
    }

    // One case's judgement

    /** One case's judgement: what differed, and each question asked, named as it was compared, with its calls. */
    static final class Judgement {
        final List<String> differences = new ArrayList<>();
        final Set<String> asked = new LinkedHashSet<>();
        final Map<String, Forms.Calls> calls = new LinkedHashMap<>();

        /**
         * Asks the library a question at {@code site}, by {@code call}, and compares its answer, whole, with
         * {@code expected}. Its name is the site and the name of each form {@code call} called through
         * {@link Forms#call}, as it called it, so that a question that calls another form, or another text, is
         * another question; one that calls none is the site alone. A name asked twice is a fault of the reader: each
         * is one question, asked once.
         */
        void ask(String site, Answer expected, Supplier<Answer> call) {
            Forms.Calls made = new Forms.Calls(site);
            Forms.Calls outer = Forms.begin(made);
            Answer answer;
            try {
                answer = call.get();
            } catch (RuntimeException | StackOverflowError e) {
                answer = Answer.raised(e);
            } finally {
                Forms.end(outer);
            }
            String name = made.name();
            if (!asked.add(name)) {
                differences.add("fault of the reader: it asked " + name + " twice");
            }
            calls.put(name, made);
            answer = PLANT.get().apply(name, answer);
            if (!expected.equals(answer)) {
                differences.add(name + ": " + answer + ", expected " + expected);
            }
        }

        /** A fault of the reader, or of what it was asked to compare, that is no answer of the library. */
        void fault(String fault) {
            differences.add(fault);
        }
    }

    /** What the wrapper counts over a run of the suite, each by a name: the cases judged, by format and by shape. */
    static final Map<String, Integer> TALLIES = new TreeMap<>();

    /** Counts one of {@code what} over the run. */
    static synchronized void tally(String what) {
        TALLIES.merge(what, 1, Integer::sum);
    }

    /** The spellings out of bounds the runner judged as such over a run, by id. */
    private static final Set<String> SPELLINGS = new TreeSet<>();

    /** Tells that the case {@code id} was judged as a spelling out of bounds. */
    static synchronized void spelling(String id) {
        tally("spelling out of bounds");
        SPELLINGS.add(id);
    }

    /** The spellings out of bounds so far, and none after. */
    static synchronized Set<String> spellings() {
        Set<String> found = new TreeSet<>(SPELLINGS);
        SPELLINGS.clear();
        return found;
    }

    /** The tallies so far, and none after. */
    static synchronized Map<String, Integer> tallies() {
        Map<String, Integer> counted = new TreeMap<>(TALLIES);
        TALLIES.clear();
        return counted;
    }

    /**
     * The shape of a case, as the contract's Judging a case tells its answers apart: the options refused, a value, a
     * text accepted, or a text refused for a reason, for a length, or for a constraint on the value.
     */
    static String shape(Case c) {
        Refusal refused = c.refused();
        if (refused != null && refused.options()) {
            return "options";
        }
        if (c.value() != null) {
            return refused == null ? "value written" : "value refused";
        }
        if (refused == null) {
            return "accepted";
        }
        return refused.reason() != null ? "refused for a reason" : HubSuite.LENGTHS.contains(refused.constraint())
                ? "refused for a length" : "refused for a constraint";
    }

    /**
     * A case's judgement, with the reader's own faults added: each question {@code required} names that the runner did
     * not ask. It counts the case, by its format and shape.
     */
    static List<String> judged(Case c, List<String> required, Consumer<Judgement> judge) {
        return judgement(c, required, judge).getValue();
    }

    /** {@link #judged}, with the judgement itself, whose questions and calls a test of the runner reads. */
    static Map.Entry<Judgement, List<String>> judgement(Case c, List<String> required, Consumer<Judgement> judge) {
        tally("judged");
        tally(c.format() + ", " + shape(c));
        Judgement judgement = new Judgement();
        judge.accept(judgement);
        List<String> differences = new ArrayList<>(judgement.differences);
        for (String name : required) {
            if (!judgement.asked.contains(name)) {
                differences.add("fault of the reader: it asked no " + name);
            }
        }
        return Map.entry(judgement, differences);
    }

    // Expected answers

    /** The bound a case's refusal for {@code constraint}, a length, is held to: as the case sets it, or its default. */
    static long bound(Map<String, Object> options, String constraint) {
        Object set = options == null ? null : options.get(constraint);
        if (set != null) {
            return HubSuite.longValue(set);
        }
        return switch (constraint) {
            case "max_length" -> DEFAULT_MAX_LENGTH;
            case "min_length" -> 0;
            default -> throw new IllegalArgumentException(constraint + " is no length");
        };
    }

    /** The default {@code max_length} of every format that has one, the README's. */
    static final long DEFAULT_MAX_LENGTH = 1_024;

    /**
     * The answer a refusal of a case asks, of {@code kind} for a reason: a reason at the case's index, or a constraint
     * named in upper case, as the port names it, with a length's count and the bound the case's options give it, or
     * none of either. {@code indexed} is false of a write of a value, whose refusal names no index.
     */
    static Answer refused(Refusal refused, Map<String, Object> options, Kind reasons, boolean indexed) {
        if (refused.reason() != null) {
            return Answer.refused(reasons, refused.reason(), indexed ? refused.index() : null, null, null);
        }
        String name = refused.constraint().toUpperCase(Locale.ROOT);
        if (!HubSuite.LENGTHS.contains(refused.constraint())) {
            return Answer.refused(Kind.CONSTRAINT, name, null, null, null);
        }
        return Answer.refused(Kind.CONSTRAINT, name, null, refused.count(), bound(options, refused.constraint()));
    }

    /** The answer of a read of the case's text, whatever entry point gives it: the value accepted, or its refusal. */
    static Answer read(Case c, Kind reasons) {
        return c.accepted() != null ? Answer.value(c.accepted()) : refused(c.refused(), c.options(), reasons, true);
    }

    /** The answer of a read that answers nothing where it refuses. */
    static Answer quiet(Case c) {
        return c.accepted() != null ? Answer.value(c.accepted()) : Answer.nothing();
    }

    /** The answer of a check: whether the text is read, or the value written. */
    static Answer whether(boolean answer) {
        return Answer.value(answer);
    }

    /**
     * The constraint a text's length, {@code count} code points, breaks under {@code options}, by its bounds set or by
     * default, or null where it breaks none.
     */
    static String broken(long count, Map<String, Object> options) {
        if (options != null && options.get("min_length") != null && count < bound(options, "min_length")) {
            return "min_length";
        }
        return count > bound(options, "max_length") ? "max_length" : null;
    }

    /** The answer of a write of {@code text}, the canonical text, under {@code options}: it, or refused for a length. */
    static Answer writes(String text, Map<String, Object> options) {
        long count = codePoints(text);
        String broken = broken(count, options);
        return broken == null ? Answer.value(text) : Answer.refused(Kind.CONSTRAINT, broken.toUpperCase(Locale.ROOT),
                null, count, bound(options, broken));
    }

    /** The ceiling of every format's {@code max_length}, the README's table of ceilings: no format is made with more. */
    static final long CEILING_MAX_LENGTH = 8_192;

    /**
     * The options of the parser that writes a spelling out of bounds, {@code written}: the case's, each length that
     * {@code written} breaks lifted, a {@code max_length}, set or by its default, to the ceiling, and a
     * {@code min_length}, which only a case sets, left out. Null where {@code written} is longer than the ceiling, so
     * that no parser writes it and the refused write is all there is to ask.
     */
    static Map<String, Object> lifted(String written, Map<String, Object> options) {
        long count = codePoints(written);
        Map<String, Object> lifted = options == null ? new TreeMap<>() : new TreeMap<>(options);
        for (String broken; (broken = broken(count, lifted)) != null; ) {
            if (broken.equals("min_length")) {
                lifted.remove(broken);
            } else if (bound(lifted, broken) < CEILING_MAX_LENGTH) {
                lifted.put(broken, BigInteger.valueOf(CEILING_MAX_LENGTH));
            } else {
                return null;
            }
        }
        return lifted;
    }

    /** {@code options} without {@code left}; null where none is left. */
    static Map<String, Object> without(Map<String, Object> options, Set<String> left) {
        if (options == null) {
            return null;
        }
        Map<String, Object> kept = new TreeMap<>(options);
        kept.keySet().removeAll(left);
        return kept.isEmpty() ? null : kept;
    }

    // The library's answers

    /** What a refusal of the library is, as an answer, its index as the library gives it, in UTF-16 units. */
    static Answer refusal(RuntimeException e) {
        return switch (e) {
            case Answered a -> a.answer;
            case MediaTypeSyntaxException s -> Answer.refused(Kind.SYNTAX, s.reason().name(), s.index(), null, null);
            case AcceptSyntaxException s -> Answer.refused(Kind.SYNTAX, s.reason().name(), s.index(), null, null);
            case FieldSyntaxException s -> Answer.refused(Kind.FIELD, s.reason().name(), s.index(), null, null);
            case MediaTypeConstraintException k -> Answer.refused(Kind.CONSTRAINT, k.constraint().name(), null,
                    figure(k.count()), figure(k.bound()));
            case AcceptConstraintException k -> Answer.refused(Kind.CONSTRAINT, k.constraint().name(), null,
                    figure(k.count()), figure(k.bound()));
            default -> Answer.raised(e);
        };
    }

    /** A figure a refusal carries, null where it answers -1 for none. */
    private static Long figure(long figure) {
        return figure == -1 ? null : figure;
    }

    /**
     * The answer of {@code call}, a read: its value made by {@code made}, or its refusal, with the index converted from
     * UTF-16 units from {@code offset} to code points of {@code text}. An index that is no position of the text is
     * kept as it was given, and named besides.
     */
    static Answer outcome(Supplier<Object> call, Function<Object, Object> made, String text, int offset) {
        Object answer;
        try {
            answer = call.get();
        } catch (RuntimeException e) {
            return inCodePoints(refusal(e), text, offset);
        }
        return answer == null ? Answer.raised(new NullPointerException("the read answered null"))
                : Answer.value(made.apply(answer));
    }

    /** A refusal's index, UTF-16 units into a sequence where {@code text} begins at {@code offset}, as code points. */
    static Answer inCodePoints(Answer answer, String text, int offset) {
        if (answer.index() == null) {
            return answer;
        }
        if (answer.index() == -1) {
            return answer.at(null);
        }
        try {
            return answer.at(Case.codePoints(text, answer.index() - offset));
        } catch (IllegalArgumentException e) {
            return answer.besides("an index at no position of the text, " + answer.index() + " from " + offset);
        }
    }

    /**
     * The answer of a write to a sink that holds {@link #BEFORE}: the text it appended, or its refusal, with what it
     * appended besides; and of a write of {@code text}, its refusal's index into it as code points.
     */
    static Answer write(Consumer<StringBuilder> write, String text) {
        return write(write, text, 0);
    }

    /**
     * {@link #write(Consumer, String)} of a write whose refusal counts its index from {@code offset}, where
     * {@code text} begins in the sequence the write was given.
     */
    static Answer write(Consumer<StringBuilder> write, String text, int offset) {
        StringBuilder sink = new StringBuilder(BEFORE);
        Answer refused;
        try {
            write.accept(sink);
            return sink.toString().startsWith(BEFORE) ? Answer.value(sink.substring(BEFORE.length()))
                    : Answer.value(sink.toString()).besides("the sink's own text changed");
        } catch (RuntimeException e) {
            refused = refusal(e);
        }
        if (text != null) {
            refused = inCodePoints(refused, text, offset);
        }
        return sink.toString().equals(BEFORE) ? refused
                : refused.besides("appended " + HubSuite.show(sink.substring(Math.min(BEFORE.length(), sink.length()))));
    }

    /**
     * The answer of {@code call}, a read that answers an {@code Optional}: nothing where it is empty, and otherwise its
     * value made by {@code made}, or its refusal, where it raises one, as {@link #outcome} answers it.
     */
    static Answer quiet(Supplier<Optional<?>> call, Function<Object, Object> made, String text) {
        Answer answer = outcome(call::get, read -> ((Optional<?>) read).map(made).orElse(ABSENT), text, 0);
        return answer.isValue() && answer.value() == ABSENT ? Answer.nothing() : answer;
    }

    private static final Object ABSENT = new Object();

    /**
     * {@code call}, of a format given a caller's refusal: the library's own refusal thrown from it is named besides,
     * so that a format the runner built without the caller's refusal fails where it refuses.
     */
    static Object byCaller(Supplier<Object> call) {
        try {
            return call.get();
        } catch (MediaTypeParserException | AcceptParserException e) {
            throw new Answered(refusal(e).besides("the library's own refusal, from a format given a caller's"));
        }
    }

    /** {@code write}, of a format given a caller's refusal, as {@link #byCaller(Supplier)} asks a read. */
    static Consumer<StringBuilder> writingByCaller(Consumer<StringBuilder> write) {
        return sink -> byCaller(() -> {
            write.accept(sink);
            return sink;
        });
    }

    /** A boolean the library answers. */
    static Answer check(Supplier<Boolean> call) {
        return Answer.value(call.get());
    }

    // Values as a case holds them

    /** A media type as a case holds it: its type, subtype and parameters, and its suffix where it has one. */
    static Object mediaType(Object read) {
        if (!(read instanceof MediaType m)) {
            return "no media type: " + read;
        }
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("parameters", m.parameters());
        value.put("subtype", m.subtype());
        m.suffix().ifPresent(suffix -> value.put("suffix", suffix));
        value.put("type", m.type());
        return value;
    }

    /** A range as a case holds it: its type, subtype, parameters and weight in thousandths. */
    static Object range(Object read) {
        if (!(read instanceof MediaRange range)) {
            return "no media range: " + read;
        }
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("parameters", range.parameters());
        value.put("subtype", range.subtype());
        value.put("type", range.type());
        value.put("weight", BigInteger.valueOf(range.weight()));
        return value;
    }

    /** A field as a case holds it: its ranges in order. */
    static Object accept(Object read) {
        if (!(read instanceof Accept accept)) {
            return "no Accept: " + read;
        }
        return accept.ranges().stream().map(HubJudgement::range).toList();
    }

    // The runner's own spelling, apart from the library's

    /** Whether {@code c} is RFC 9110's {@code tchar}. */
    static boolean tchar(int c) {
        return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' || "!#$%&'*+-.^_`|~".indexOf(c) >= 0;
    }

    /** A parameter's value as the README's canonical text writes it: a token as itself, and otherwise quoted. */
    static String parameterValue(String value) {
        if (!value.isEmpty() && value.chars().allMatch(HubJudgement::tchar)) {
            return value;
        }
        StringBuilder quoted = new StringBuilder("\"");
        for (char c : value.toCharArray()) {
            (c == '"' || c == '\\' ? quoted.append('\\') : quoted).append(c);
        }
        return quoted.append('"').toString();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> object(Object value) {
        return (Map<String, Object>) value;
    }

    /** The parameters of a value, in ascending order of their names, each {@code ;name=value}. */
    private static String parameters(Object parameters) {
        StringBuilder text = new StringBuilder();
        new TreeMap<>(object(parameters)).forEach((name, value) -> text.append(';').append(name).append('=')
                .append(parameterValue((String) value)));
        return text.toString();
    }

    /** The canonical text of a media type or a range's value, as the README's {@code written} spells it. */
    static String canonical(Object value) {
        Map<String, Object> v = object(value);
        String text = v.get("type") + "/" + v.get("subtype") + parameters(v.get("parameters"));
        if (!v.containsKey("weight")) {
            return text;
        }
        int weight = HubSuite.integer(v.get("weight"));
        if (weight == 1_000) {
            return text;
        }
        String digits = String.format(Locale.ROOT, "%03d", weight).replaceAll("0+$", "");
        return text + ";q=0" + (digits.isEmpty() ? "" : "." + digits);
    }

    /** The canonical text of a field's value: each range's, joined by {@code ", "}. */
    static String canonicalField(Object value) {
        return String.join(", ", ((List<?>) value).stream().map(HubJudgement::canonical).toList());
    }

    /**
     * Another spelling of a media type or a range's value, which a read gives as the same value: each name in upper
     * case, {@code charset}'s value too, whitespace about each {@code ;}, every value quoted with each character
     * escaped, and a weight as {@code Q=} and three digits. A value made from it by the library is seen to be made from
     * the value and not from its canonical text.
     */
    static String respelled(Object value) {
        Map<String, Object> v = object(value);
        StringBuilder text = new StringBuilder(((String) v.get("type")).toUpperCase(Locale.ROOT)).append('/')
                .append(((String) v.get("subtype")).toUpperCase(Locale.ROOT));
        new TreeMap<>(object(v.get("parameters"))).forEach((name, given) -> {
            String spelled = name.equals("charset") ? ((String) given).toUpperCase(Locale.ROOT) : (String) given;
            text.append(" ; ").append(name.toUpperCase(Locale.ROOT)).append("=\"");
            for (char c : spelled.toCharArray()) {
                text.append('\\').append(c);
            }
            text.append('"');
        });
        if (v.containsKey("weight")) {
            int weight = HubSuite.integer(v.get("weight"));
            text.append(" ; Q=").append(weight / 1_000).append('.').append(String.format(Locale.ROOT, "%03d",
                    weight % 1_000));
        }
        return text.toString();
    }

    /**
     * Where a read finds the type and subtype of {@code [from, to)}: the first {@code /}, or {@code to}, and the first
     * {@code ;}, space or tab after it, or {@code to}. The runner's own, so that the parts the library is given or
     * hands are held to the text.
     */
    static int[] parts(CharSequence text, int from, int to) {
        int slash = from;
        while (slash < to && text.charAt(slash) != '/') {
            slash++;
        }
        if (slash == to) {
            return new int[] {to, to};
        }
        int end = slash + 1;
        while (end < to && ";\t ".indexOf(text.charAt(end)) < 0) {
            end++;
        }
        return new int[] {slash, end};
    }

    /** The code points of {@code text}, a lone surrogate one. */
    static long codePoints(String text) {
        return text.codePointCount(0, text.length());
    }
}
