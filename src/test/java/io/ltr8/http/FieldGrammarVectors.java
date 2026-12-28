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

    /** A form of the field grammar, by its name and its parameters. */
    private static String form(String name, String parameters) {
        return "FieldGrammar." + name + "(" + parameters + ")";
    }

    private static final String TEXT = "CharSequence";
    private static final String RANGE = "CharSequence, int, int";

    /** Every question a case of the field grammar's {@code c.format()} requires, by name. */
    static List<String> required(Case c) {
        List<String> names = new ArrayList<>();
        switch (c.format()) {
            case "tchar" -> names.add(Forms.named("check", form("isTchar", "int")));
            case "ows-char" -> names.add(Forms.named("check", form("isOwsChar", "int")));
            case "token" -> whole(names, form("isToken", TEXT), form("isToken", RANGE));
            case "field-name" -> whole(names, form("isFieldName", TEXT), form("isFieldName", RANGE));
            case "token-end" -> whole(names, form("tokenEnd", RANGE), form("tokenEnd", RANGE));
            case "token-start" -> whole(names, form("tokenStart", RANGE), form("tokenStart", RANGE));
            case "ows-end" -> whole(names, form("owsEnd", RANGE), form("owsEnd", RANGE));
            case "ows-start" -> whole(names, form("owsStart", RANGE), form("owsStart", RANGE));
            case "quoted-string" -> reads(names, "QuotedString");
            case "field-value" -> reads(names, "FieldValue");
            case "token-or-quoted-string" -> SEQUENCES.forEach(s -> names.add(Forms.named("write",
                    Forms.of(form("tokenOrQuotedString", TEXT), s))));
            default -> names.add("no question of the format " + c.format());
        }
        return names;
    }

    private static void whole(List<String> names, String whole, String ranged) {
        names.add(Forms.named("read", Forms.of(whole, "String")));
        names.add(Forms.named("read", Forms.of(whole, "StringBuilder")));
        SEQUENCES.forEach(s -> names.add(Forms.named("read", Forms.range(ranged, s))));
    }

    private static void reads(List<String> names, String name) {
        Reads r = new Reads(name, "");
        for (String form : List.of(r.parse(), r.tryParse(), r.is())) {
            names.add(Forms.named(form.startsWith("FieldGrammar.parse") ? "read" : form.contains("tryParse") ? "quiet"
                    : "check", Forms.of(form, "String")));
        }
        names.add(Forms.named("read", Forms.of(r.parse(), "StringBuilder")));
        for (String s : SEQUENCES) {
            names.addAll(List.of(Forms.named("read", Forms.range(r.parseRange(), s)),
                    Forms.named("quiet", Forms.range(r.tryParseRange(), s)),
                    Forms.named("check", Forms.range(r.isRange(), s))));
        }
    }

    /** Asks the library every question of the case. */
    static void ask(Case c, Judgement j) {
        switch (c.format()) {
            case "tchar" -> character(c, j, form("isTchar", "int"));
            case "ows-char" -> character(c, j, form("isOwsChar", "int"));
            case "token" -> whether(c, j, form("isToken", TEXT), form("isToken", RANGE), "a");
            case "field-name" -> whether(c, j, form("isFieldName", TEXT), form("isFieldName", RANGE), "a");
            case "token-end" -> index(c, j, form("tokenEnd", RANGE), " ", "a");
            case "token-start" -> index(c, j, form("tokenStart", RANGE), "a", " ");
            case "ows-end" -> index(c, j, form("owsEnd", RANGE), "a", " ");
            case "ows-start" -> index(c, j, form("owsStart", RANGE), " ", "a");
            case "quoted-string" -> read(c, j, QUOTED_STRING);
            case "field-value" -> read(c, j, FIELD_VALUE);
            case "token-or-quoted-string" -> write(c, j);
            default -> j.fault("the format " + c.format() + " is no question of the field grammar");
        }
    }

    /**
     * The case's text after a character beyond U+FFFF and {@code before}, and before {@code after}, over each kind of
     * sequence.
     */
    private record Buffer(String name, CharSequence text, int from, int to) {

        static List<Buffer> about(String text, String about) {
            return about(text, about, about);
        }

        static List<Buffer> about(String text, String about, String after) {
            String before = PAIR + about;
            String buffer = before + text + after;
            int from = before.length();
            int to = from + text.length();
            return List.of(new Buffer("String", buffer, from, to),
                    new Buffer("StringBuilder", new StringBuilder(buffer), from, to),
                    new Buffer("CharBuffer", CharBuffer.wrap(buffer), from, to));
        }
    }

    private static void character(Case c, Judgement j, String form) {
        String text = c.input();
        if (text.isEmpty() || text.codePointCount(0, text.length()) != 1) {
            j.fault("fault of the suite: the input is not one code point");
            return;
        }
        j.ask("check", Answer.value(c.accepted()), () -> HubJudgement.check(() -> Forms.check(null, form,
                text.codePointAt(0))));
    }

    private static void whether(Case c, Judgement j, String whole, String ranged, String about) {
        Answer expected = Answer.value(c.accepted());
        j.ask("read", expected, () -> HubJudgement.check(() -> Forms.check(null, whole, c.input())));
        j.ask("read", expected, () -> HubJudgement.check(() -> Forms.check(null, whole,
                new StringBuilder(c.input()))));
        for (Buffer b : Buffer.about(c.input(), about)) {
            j.ask("read", expected, () -> HubJudgement.check(() -> Forms.check(null, ranged, b.text(), b.from(),
                    b.to())));
        }
    }

    /**
     * A run's index, whole and ranged. {@code about}, before the range, is of the run's own characters where the run is
     * read back, so that a run read back past the range's start begins beyond it, and of none where it is read forward,
     * so that one begun before the range's start ends there; {@code after} is of them where the run is read forward, so
     * that one read past the range's end ends beyond it, and of none where it is read back from the end, so that one
     * read back from past the range's end finds no run.
     */
    private static void index(Case c, Judgement j, String form, String about, String after) {
        String text = c.input();
        Answer expected = Answer.value(HubSuite.integer(c.accepted()));
        j.ask("read", expected, () -> at(text, (Integer) Forms.call(null, form, text, 0, text.length()), 0));
        j.ask("read", expected, () -> at(text, (Integer) Forms.call(null, form, new StringBuilder(text), 0,
                text.length()), 0));
        for (Buffer b : Buffer.about(text, about, after)) {
            j.ask("read", expected, () -> at(text, (Integer) Forms.call(null, form, b.text(), b.from(), b.to()),
                    b.from()));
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
     * A read's three forms, each whole and over a range, by the name they share. {@code about} stands on each side of
     * a range: a quote, which a quoted string read past the range would close on, or a space, which a field value read
     * past it would hold.
     */
    private record Reads(String name, String about) {

        String parse() {
            return form("parse" + name, TEXT);
        }

        String parseRange() {
            return form("parse" + name, RANGE);
        }

        String tryParse() {
            return form("tryParse" + name, TEXT);
        }

        String tryParseRange() {
            return form("tryParse" + name, RANGE);
        }

        String is() {
            return form("is" + name, TEXT);
        }

        String isRange() {
            return form("is" + name, RANGE);
        }
    }

    private static final Reads QUOTED_STRING = new Reads("QuotedString", "\"");

    private static final Reads FIELD_VALUE = new Reads("FieldValue", " ");

    private static void read(Case c, Judgement j, Reads r) {
        String text = c.input();
        Answer read = HubJudgement.read(c, Kind.FIELD);
        Answer quiet = HubJudgement.quiet(c);
        Answer valid = HubJudgement.whether(c.accepted() != null);
        Function<Object, Object> same = Function.identity();
        j.ask("read", read, () -> HubJudgement.outcome(() -> Forms.call(null, r.parse(), text), same, text, 0));
        j.ask("read", read, () -> HubJudgement.outcome(() -> Forms.call(null, r.parse(), new StringBuilder(text)), same,
                text, 0));
        j.ask("quiet", quiet, () -> HubJudgement.quiet(() -> Forms.quiet(null, r.tryParse(), text), same, text));
        j.ask("check", valid, () -> HubJudgement.check(() -> Forms.check(null, r.is(), text)));
        for (Buffer b : Buffer.about(text, r.about())) {
            j.ask("read", read, () -> HubJudgement.outcome(() -> Forms.call(null, r.parseRange(), b.text(), b.from(),
                    b.to()), same, text, b.from()));
            j.ask("quiet", quiet, () -> HubJudgement.quiet(() -> Forms.quiet(null, r.tryParseRange(), b.text(),
                    b.from(), b.to()), same, text));
            j.ask("check", valid, () -> HubJudgement.check(() -> Forms.check(null, r.isRange(), b.text(), b.from(),
                    b.to())));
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
        for (CharSequence sequence : List.of(value, new StringBuilder(value), CharBuffer.wrap(value))) {
            j.ask("write", expected, () -> written(() -> (String) Forms.call(null, form("tokenOrQuotedString", TEXT),
                    sequence), value));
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
