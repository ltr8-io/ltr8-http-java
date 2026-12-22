package io.ltr8.http;

import io.ltr8.vectors.HubSuite;
import io.ltr8.vectors.HubSuite.Case;
import io.ltr8.vectors.HubSuite.Format;
import java.nio.CharBuffer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The hub's cases of RFC 9110 section 5's field grammar, each judged through every entry point of {@link FieldGrammar}
 * that asks it: the whole text, and a range of it inside text chosen so that a read past either end of the range
 * changes the answer, over a {@code String}, a {@code StringBuilder} and a {@code CharBuffer}; and {@code parse},
 * {@code tryParse} and {@code is} alike. An index the library answers counts UTF-16 units, and is converted to the code
 * points a case states.
 */
final class FieldGrammarVectors {

    /** The formats of the field grammar, as the hub's README lists them. */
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
        formats.put("token-or-quoted-string", new Format(Set.of(), Map.of("QUOTED_CHARACTER", false), Set.of()));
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

    /**
     * How many questions a case of each format asks: one of a code point; of a whole text and a {@code StringBuilder}
     * and of a range in three sequences, each form; and of the writer, three sequences. A case that asks fewer, or
     * more, fails, so that a format read and not asked is seen.
     */
    static final Map<String, Integer> QUESTIONS = Map.ofEntries(Map.entry("tchar", 1), Map.entry("ows-char", 1),
            Map.entry("token", 5), Map.entry("field-name", 5), Map.entry("token-end", 5),
            Map.entry("token-start", 5), Map.entry("ows-end", 5), Map.entry("ows-start", 5),
            Map.entry("quoted-string", 13), Map.entry("field-value", 13), Map.entry("token-or-quoted-string", 3));

    /** What a case differs in, and how many questions it asked of the library. */
    private static final class Report extends ArrayList<String> {
        int asked;
    }

    /** The differences between the case and what the library answers, empty where it holds. */
    static List<String> judge(Case c) {
        Report differences = new Report();
        switch (c.format()) {
            case "tchar" -> character(c, FieldGrammar::isTchar, "isTchar", differences);
            case "ows-char" -> character(c, FieldGrammar::isOwsChar, "isOwsChar", differences);
            case "token" -> whether(c, "isToken", "a", FieldGrammar::isToken, FieldGrammar::isToken, differences);
            case "field-name" -> whether(c, "isFieldName", "a", FieldGrammar::isFieldName, FieldGrammar::isFieldName,
                    differences);
            case "token-end" -> index(c, "tokenEnd", "a", FieldGrammar::tokenEnd, differences);
            case "token-start" -> index(c, "tokenStart", "a", FieldGrammar::tokenStart, differences);
            case "ows-end" -> index(c, "owsEnd", " ", FieldGrammar::owsEnd, differences);
            case "ows-start" -> index(c, "owsStart", " ", FieldGrammar::owsStart, differences);
            case "quoted-string" -> read(c, QUOTED_STRING, differences);
            case "field-value" -> read(c, FIELD_VALUE, differences);
            case "token-or-quoted-string" -> write(c, differences);
            default -> differences.add("the format " + c.format() + " is no question of the field grammar");
        }
        Integer required = QUESTIONS.get(c.format());
        if (required != null && differences.asked != required) {
            differences.add("the case asked " + differences.asked + " questions of the library, where its format asks "
                    + required);
        }
        return differences;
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
    }

    private static void character(Case c, Function<Integer, Boolean> question, String name, Report differences) {
        String text = c.input();
        if (text.isEmpty() || text.codePointCount(0, text.length()) != 1) {
            differences.add("the input is not one code point");
            return;
        }
        boolean answered = question.apply(text.codePointAt(0));
        differences.asked++;
        if (answered != (Boolean) c.accepted()) {
            differences.add(name + " answered " + answered);
        }
    }

    private static void whether(Case c, String name, String about, Function<CharSequence, Boolean> whole,
                                Ranged<Boolean> ranged, Report differences) {
        boolean expected = (Boolean) c.accepted();
        same(name, whole.apply(c.input()), expected, differences);
        same(name + "(StringBuilder)", whole.apply(new StringBuilder(c.input())), expected, differences);
        for (Buffer b : Buffer.about(c.input(), about)) {
            same(name + "(" + b.name() + ", from, to)", ranged.ask(b.text(), b.from(), b.to()), expected, differences);
        }
    }

    /**
     * A run's index, whole and ranged. {@code about} is of the run's own characters, so that a run read past the range
     * ends or begins beyond it.
     */
    private static void index(Case c, String name, String about, Ranged<Integer> question, Report differences) {
        String text = c.input();
        int expected = HubSuite.integer(c.accepted());
        at(name, text, question.ask(text, 0, text.length()), 0, expected, differences);
        at(name + "(StringBuilder)", text, question.ask(new StringBuilder(text), 0, text.length()), 0, expected,
                differences);
        for (Buffer b : Buffer.about(text, about)) {
            at(name + "(" + b.name() + ", from, to)", text, question.ask(b.text(), b.from(), b.to()), b.from(), expected,
                    differences);
        }
    }

    private static void at(String name, String text, int answered, int offset, int expected, Report differences) {
        differences.asked++;
        Integer index = codePoints(text, answered - offset);
        if (!Objects.equals(index, expected)) {
            differences.add(name + " answered " + (index == null ? "the UTF-16 index " + answered : index)
                    + ", expected " + expected);
        }
    }

    /** The code points before the UTF-16 index, or null where it is outside the text or inside a character. */
    private static Integer codePoints(String text, int index) {
        try {
            return Case.codePoints(text, index);
        } catch (IllegalArgumentException e) {
            return null;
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

    private static void read(Case c, Reads r, Report differences) {
        String text = c.input();
        String expected = (String) c.accepted();
        parsed("parse" + r.name(), text, () -> r.parse().apply(text), 0, c, differences);
        parsed("parse" + r.name() + "(StringBuilder)", text, () -> r.parse().apply(new StringBuilder(text)), 0, c,
                differences);
        quiet("tryParse" + r.name(), r.tryParse().apply(text), expected, differences);
        same("is" + r.name(), r.is().apply(text), expected != null, differences);
        for (Buffer b : Buffer.about(text, r.about())) {
            String range = "(" + b.name() + ", from, to)";
            parsed("parse" + r.name() + range, text, () -> r.parseRange().ask(b.text(), b.from(), b.to()), b.from(), c,
                    differences);
            quiet("tryParse" + r.name() + range, r.tryParseRange().ask(b.text(), b.from(), b.to()), expected,
                    differences);
            same("is" + r.name() + range, r.isRange().ask(b.text(), b.from(), b.to()), expected != null, differences);
        }
    }

    private static void parsed(String name, String text, Supplier<String> call, int offset, Case c,
                               Report differences) {
        differences.asked++;
        String read;
        try {
            read = call.get();
        } catch (FieldSyntaxException e) {
            Integer index = codePoints(text, e.index() - offset);
            HubSuite.Refusal expected = c.refused();
            if (expected == null || !e.reason().name().equals(expected.reason())
                    || !Objects.equals(index, expected.index())) {
                differences.add(name + " refused " + e.reason() + " at " + (index == null ? "the UTF-16 index "
                        + e.index() : index) + ", expected " + answer(c));
            }
            return;
        } catch (RuntimeException e) {
            differences.add(name + " raised " + e + ", expected " + answer(c));
            return;
        }
        if (!read.equals(c.accepted())) {
            differences.add(HubSuite.differs(name + " read", c.accepted() == null ? answer(c) : c.accepted(), read));
        }
    }

    private static void write(Case c, Report differences) {
        String value = (String) c.value();
        for (CharSequence given : List.<CharSequence>of(value, new StringBuilder(value), CharBuffer.wrap(value))) {
            String name = "tokenOrQuotedString(" + given.getClass().getSimpleName() + ")";
            differences.asked++;
            String written;
            try {
                written = FieldGrammar.tokenOrQuotedString(given);
            } catch (FieldSyntaxException e) {
                // A writer's refusal is held to its reason alone: a value has no position the case can state.
                if (c.refused() == null || !e.reason().name().equals(c.refused().reason())) {
                    differences.add(name + " refused " + e.reason() + ", expected " + answer(c));
                }
                continue;
            } catch (RuntimeException e) {
                differences.add(name + " raised " + e + ", expected " + answer(c));
                continue;
            }
            if (!written.equals(c.written())) {
                differences.add(HubSuite.differs(name + " wrote", c.written() == null ? answer(c) : c.written(),
                        written));
            } else if (!FieldGrammar.isToken(written)
                    && !FieldGrammar.tryParseQuotedString(written).equals(Optional.of(value))) {
                differences.add(name + " wrote a quoted string that does not read back to the value");
            }
        }
    }

    private static String answer(Case c) {
        if (c.refused() != null) {
            return HubSuite.expected(c.refused());
        }
        return c.written() != null ? "the text " + HubSuite.describe(c.written())
                : "the value " + HubSuite.describe(c.accepted());
    }

    private static void quiet(String name, Optional<String> read, String expected, Report differences) {
        differences.asked++;
        if (!read.equals(Optional.ofNullable(expected))) {
            differences.add(HubSuite.differs(name + " answered", Optional.ofNullable(expected), read));
        }
    }

    private static void same(String name, boolean answered, boolean expected, Report differences) {
        differences.asked++;
        if (answered != expected) {
            differences.add(name + " answered " + answered);
        }
    }
}
