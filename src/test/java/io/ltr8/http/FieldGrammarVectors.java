package io.ltr8.http;

import static io.ltr8.http.HubJudgement.Answer;
import static io.ltr8.http.HubJudgement.Judgement;
import static io.ltr8.http.HubJudgement.Kind;

import io.ltr8.vectors.HubSuite;
import io.ltr8.vectors.HubSuite.Case;
import io.ltr8.vectors.HubSuite.Format;
import java.nio.CharBuffer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The hub's cases of RFC 9110 section 5's field grammar, each asked of every entry point of {@link FieldGrammar} that
 * answers it: the whole text, and a range of it inside text chosen so that a read past either end of the range changes
 * the answer, over a {@code String}, a {@code StringBuilder} and a {@code CharBuffer}; and {@code parse},
 * {@code tryParse} and {@code is} alike. Each is a question of the case's {@link Judgement}, by name. An index the
 * library answers counts UTF-16 units, and is converted to the code points a case states.
 */
final class FieldGrammarVectors {

    /**
     * The formats of the field grammar, as the hub's README lists them: {@code token-or-quoted-string} has no read, and
     * its one reason, {@code QUOTED_CHARACTER}, is a writer's.
     */
    static final Map<String, Format> FORMATS = formats();

    /** What stands about a range: a character beyond U+FFFF first, so that an index not moved by the range is seen. */
    private static final String PAIR = "\uD835\uDC00";

    private FieldGrammarVectors() {
    }

    private static Map<String, Format> formats() {
        Map<String, Format> formats = new LinkedHashMap<>();
        for (String whether : List.of("tchar", "ows-char", "token", "field-name")) {
            formats.put(whether, Format.whether(Set.of()));
        }
        for (String index : List.of("token-end", "token-start", "ows-end", "ows-start")) {
            formats.put(index, new Format(Set.of(), Map.of(), Set.of()).writingNothing());
        }
        formats.put("quoted-string", new Format(Set.of(), reasons(FieldSyntaxException.Reason.NO_OPENING_QUOTE,
                FieldSyntaxException.Reason.AFTER_CLOSING_QUOTE), Set.of()).writingNothing());
        formats.put("token-or-quoted-string", new Format(Set.of(), Map.of(), Set.of())
                .writer(Set.of("QUOTED_CHARACTER"), Set.of()));
        formats.put("field-value", new Format(Set.of(), reasons(FieldSyntaxException.Reason.LEADING_WHITESPACE,
                FieldSyntaxException.Reason.BEYOND_ASCII), Set.of()).writingNothing());
        return Map.copyOf(formats);
    }

    /** The reasons from {@code first} to {@code last} in declared order, each naming an index. */
    private static Map<String, Boolean> reasons(FieldSyntaxException.Reason first, FieldSyntaxException.Reason last) {
        Map<String, Boolean> reasons = new LinkedHashMap<>();
        for (FieldSyntaxException.Reason reason : FieldSyntaxException.Reason.values()) {
            if (reason.compareTo(first) >= 0 && reason.compareTo(last) <= 0) {
                reasons.put(reason.name(), true);
            }
        }
        return reasons;
    }

    private static final List<String> SEQUENCES = List.of("String", "StringBuilder", "CharBuffer");

    /** Every question a case of the field grammar's {@code c.format()} requires, by name. */
    static List<String> required(Case c) {
        List<String> names = new ArrayList<>();
        switch (c.format()) {
            case "tchar" -> names.add("check: isTchar(int)");
            case "ows-char" -> names.add("check: isOwsChar(int)");
            case "token" -> whole(names, "isToken");
            case "field-name" -> whole(names, "isFieldName");
            case "token-end" -> whole(names, "tokenEnd");
            case "token-start" -> whole(names, "tokenStart");
            case "ows-end" -> whole(names, "owsEnd");
            case "ows-start" -> whole(names, "owsStart");
            case "quoted-string" -> reads(names, "QuotedString");
            case "field-value" -> reads(names, "FieldValue");
            case "token-or-quoted-string" -> SEQUENCES.forEach(s -> names.add("write: tokenOrQuotedString(" + s + ")"));
            default -> names.add("no question of the format " + c.format());
        }
        return names;
    }

    private static void whole(List<String> names, String name) {
        names.add("read: " + name + "(String)");
        names.add("read: " + name + "(StringBuilder)");
        SEQUENCES.forEach(s -> names.add("read: " + name + "(" + s + ", from, to)"));
    }

    private static void reads(List<String> names, String name) {
        names.addAll(List.of("read: parse" + name + "(String)", "read: parse" + name + "(StringBuilder)",
                "quiet: tryParse" + name + "(String)", "check: is" + name + "(String)"));
        for (String s : SEQUENCES) {
            String range = "(" + s + ", from, to)";
            names.addAll(List.of("read: parse" + name + range, "quiet: tryParse" + name + range,
                    "check: is" + name + range));
        }
    }

    /** Asks the library every question of the case. */
    static void ask(Case c, Judgement j) {
        switch (c.format()) {
            case "tchar" -> character(c, j, "check: isTchar(int)", FieldGrammar::isTchar);
            case "ows-char" -> character(c, j, "check: isOwsChar(int)", FieldGrammar::isOwsChar);
            case "token" -> whether(c, j, "isToken", "a", FieldGrammar::isToken, FieldGrammar::isToken);
            case "field-name" -> whether(c, j, "isFieldName", "a", FieldGrammar::isFieldName, FieldGrammar::isFieldName);
            case "token-end" -> index(c, j, "tokenEnd", "a", FieldGrammar::tokenEnd);
            case "token-start" -> index(c, j, "tokenStart", "a", FieldGrammar::tokenStart);
            case "ows-end" -> index(c, j, "owsEnd", " ", FieldGrammar::owsEnd);
            case "ows-start" -> index(c, j, "owsStart", " ", FieldGrammar::owsStart);
            case "quoted-string" -> read(c, j, QUOTED_STRING);
            case "field-value" -> read(c, j, FIELD_VALUE);
            case "token-or-quoted-string" -> write(c, j);
            default -> j.fault("the format " + c.format() + " is no question of the field grammar");
        }
    }

    private interface Ranged<T> {
        T ask(CharSequence text, int from, int to);
    }

    /** The case's text inside {@code about}, which begins with a character beyond U+FFFF, over each kind of sequence. */
    private record Buffer(String name, CharSequence text, int from, int to) {

        static List<Buffer> about(String text, String about) {
            String before = PAIR + about;
            String buffer = before + text + about;
            int from = before.length();
            int to = from + text.length();
            return List.of(new Buffer("String", buffer, from, to),
                    new Buffer("StringBuilder", new StringBuilder(buffer), from, to),
                    new Buffer("CharBuffer", CharBuffer.wrap(buffer), from, to));
        }

        String range() {
            return "(" + name + ", from, to)";
        }
    }

    private static void character(Case c, Judgement j, String name, Function<Integer, Boolean> question) {
        String text = c.input();
        if (text.isEmpty() || text.codePointCount(0, text.length()) != 1) {
            j.fault("fault of the suite: the input is not one code point");
            return;
        }
        j.ask(name, Answer.value(c.accepted()), () -> HubJudgement.check(() -> question.apply(text.codePointAt(0))));
    }

    private static void whether(Case c, Judgement j, String name, String about, Function<CharSequence, Boolean> whole,
                                Ranged<Boolean> ranged) {
        Answer expected = Answer.value(c.accepted());
        j.ask("read: " + name + "(String)", expected, () -> HubJudgement.check(() -> whole.apply(c.input())));
        j.ask("read: " + name + "(StringBuilder)", expected,
                () -> HubJudgement.check(() -> whole.apply(new StringBuilder(c.input()))));
        for (Buffer b : Buffer.about(c.input(), about)) {
            j.ask("read: " + name + b.range(), expected,
                    () -> HubJudgement.check(() -> ranged.ask(b.text(), b.from(), b.to())));
        }
    }

    /**
     * A run's index, whole and ranged. {@code about} is of the run's own characters, so that a run read past the range
     * ends or begins beyond it.
     */
    private static void index(Case c, Judgement j, String name, String about, Ranged<Integer> question) {
        String text = c.input();
        Answer expected = Answer.value(HubSuite.integer(c.accepted()));
        j.ask("read: " + name + "(String)", expected, () -> at(text, question.ask(text, 0, text.length()), 0));
        j.ask("read: " + name + "(StringBuilder)", expected,
                () -> at(text, question.ask(new StringBuilder(text), 0, text.length()), 0));
        for (Buffer b : Buffer.about(text, about)) {
            j.ask("read: " + name + b.range(), expected,
                    () -> at(text, question.ask(b.text(), b.from(), b.to()), b.from()));
        }
    }

    /** An index the library answered, UTF-16 units from {@code offset}, as code points of {@code text}. */
    private static Answer at(String text, int answered, int offset) {
        try {
            return Answer.value(Case.codePoints(text, answered - offset));
        } catch (IllegalArgumentException e) {
            return Answer.value(answered).besides("the UTF-16 index " + answered + " is no position of the text");
        }
    }

    /**
     * A read's three forms, each whole and over a range. {@code about} stands on each side of a range: a quote, which a
     * quoted string read past the range would close on, or a space, which a field value read past it would hold.
     */
    private record Reads(String name, String about, Function<CharSequence, String> parse, Ranged<String> parseRange,
                         Function<CharSequence, Optional<String>> tryParse, Ranged<Optional<String>> tryParseRange,
                         Function<CharSequence, Boolean> is, Ranged<Boolean> isRange) {
    }

    private static final Reads QUOTED_STRING = new Reads("QuotedString", "\"", FieldGrammar::parseQuotedString,
            FieldGrammar::parseQuotedString, FieldGrammar::tryParseQuotedString, FieldGrammar::tryParseQuotedString,
            FieldGrammar::isQuotedString, FieldGrammar::isQuotedString);

    private static final Reads FIELD_VALUE = new Reads("FieldValue", " ", FieldGrammar::parseFieldValue,
            FieldGrammar::parseFieldValue, FieldGrammar::tryParseFieldValue, FieldGrammar::tryParseFieldValue,
            FieldGrammar::isFieldValue, FieldGrammar::isFieldValue);

    private static void read(Case c, Judgement j, Reads r) {
        String text = c.input();
        Answer read = HubJudgement.read(c, Kind.FIELD);
        Answer quiet = HubJudgement.quiet(c);
        Answer valid = HubJudgement.whether(c.accepted() != null);
        Function<Object, Object> same = Function.identity();
        j.ask("read: parse" + r.name() + "(String)", read,
                () -> HubJudgement.outcome(() -> r.parse().apply(text), same, text, 0));
        j.ask("read: parse" + r.name() + "(StringBuilder)", read,
                () -> HubJudgement.outcome(() -> r.parse().apply(new StringBuilder(text)), same, text, 0));
        j.ask("quiet: tryParse" + r.name() + "(String)", quiet,
                () -> HubJudgement.quiet(() -> r.tryParse().apply(text), same, text));
        j.ask("check: is" + r.name() + "(String)", valid, () -> HubJudgement.check(() -> r.is().apply(text)));
        for (Buffer b : Buffer.about(text, r.about())) {
            j.ask("read: parse" + r.name() + b.range(), read, () -> HubJudgement.outcome(
                    () -> r.parseRange().ask(b.text(), b.from(), b.to()), same, text, b.from()));
            j.ask("quiet: tryParse" + r.name() + b.range(), quiet, () -> HubJudgement.quiet(
                    () -> r.tryParseRange().ask(b.text(), b.from(), b.to()), same, text));
            j.ask("check: is" + r.name() + b.range(), valid,
                    () -> HubJudgement.check(() -> r.isRange().ask(b.text(), b.from(), b.to())));
        }
    }

    /**
     * The writer over each kind of sequence: its text, which, quoted, reads back to the value, or its refusal for the
     * writer's reason, held to the reason alone, since a value case states no index.
     */
    private static void write(Case c, Judgement j) {
        String value = (String) c.value();
        Answer expected = c.written() != null ? Answer.value(c.written())
                : HubJudgement.refused(c.refused(), null, Kind.FIELD, false);
        List<CharSequence> given = List.of(value, new StringBuilder(value), CharBuffer.wrap(value));
        for (int i = 0; i < given.size(); i++) {
            CharSequence sequence = given.get(i);
            j.ask("write: tokenOrQuotedString(" + SEQUENCES.get(i) + ")", expected,
                    () -> written(() -> FieldGrammar.tokenOrQuotedString(sequence), value));
        }
    }

    private static Answer written(Supplier<String> write, String value) {
        Answer answer = HubJudgement.outcome(write::get, Function.identity(), value, 0);
        if (answer.isRefusal()) {
            return answer.at(null);
        }
        if (answer.isValue() && !FieldGrammar.isToken((String) answer.value())
                && !FieldGrammar.tryParseQuotedString((String) answer.value()).equals(Optional.of(value))) {
            return answer.besides("a quoted string that does not read back to the value");
        }
        return answer;
    }
}
