package io.ltr8.http;

import static io.ltr8.http.HubJudgement.Answer;
import static io.ltr8.http.HubJudgement.Answered;
import static io.ltr8.http.HubJudgement.Judgement;
import static io.ltr8.http.HubJudgement.Kind;

import io.ltr8.vectors.HubSuite;
import io.ltr8.vectors.HubSuite.Case;
import io.ltr8.vectors.HubSuite.Format;
import java.math.BigInteger;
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
 * The hub's cases of {@code Accept} and of RFC 9110 section 5.6.1's list rule, each asked of every entry point that
 * answers it: the whole text, over a {@code String} and a {@code StringBuilder}, and a range of it inside text chosen
 * so that a read past either end of the range changes the answer, over a {@code String}, a {@code StringBuilder} and a
 * {@code CharBuffer}; {@code read}, {@code tryRead} and the check alike, of a format of the case's options, through
 * the library's refusal and a caller's; each value read or stated written by every write of that format, the text a
 * value read is written as, read back by the format that wrote it, and a field written as given. Each is a question of
 * the case's {@link Judgement}, by name. An index the library answers counts
 * UTF-16 units, and is converted to the code points a case states.
 */
final class AcceptVectors {

    private static final Set<String> OPTIONS = Set.of("min_length", "max_length");

    /** The formats of {@code Accept} and the list rule, as the hub's README lists them. */
    static final Map<String, Format> FORMATS = formats();

    /**
     * What stands first before a range: a character beyond U+FFFF, so that an index not moved by the range is seen. The
     * README names U+1F600, which no reason's index can follow but in a read of a range.
     */
    private static final String PAIR = "\uD83D\uDE00";

    /** Beside a range or a field: a range's character, which a read past either end would take into a name. */
    private static final String NAME_CHARACTER = "z";

    /**
     * Before and after a list: a walk begun before the range would find another element, and one begun a character
     * before it would take the {@code a} into the first. After it a comma, which a start sought past the range's end
     * steps over to find another element, and which an end sought past it stops on, trimming the whitespace a last
     * element ends with; no one character does both, since a comma ends an element and anything else begins one.
     */
    private static final String LIST_BEFORE = "a,a";
    private static final String LIST_AFTER = ",a";

    private AcceptVectors() {
    }

    private static Map<String, Format> formats() {
        Map<String, Boolean> reasons = new LinkedHashMap<>();
        for (AcceptSyntaxException.Reason reason : AcceptSyntaxException.Reason.values()) {
            reasons.put(reason.name(), true);
        }
        Format read = new Format(OPTIONS, reasons, OPTIONS, Set.of("max_length"));
        Format answers = new Format(Set.of(), Map.of(), Set.of()).writingNothing();
        Map<String, Format> formats = new LinkedHashMap<>();
        formats.put("list-elements", answers);
        formats.put("media-range", read);
        formats.put("accept", read);
        formats.put("accept-text", answers);
        formats.put("accept-weight", new Format(Set.of(), Map.of(), Set.of()));
        return Map.copyOf(formats);
    }

    private static final List<String> SEQUENCES = List.of("String", "StringBuilder", "CharBuffer");

    private static final String START = "FieldGrammar.listElementStart(CharSequence, int, int)";
    private static final String END = "FieldGrammar.listElementEnd(CharSequence, int, int)";
    private static final String READ_ACCEPT = "AcceptFormat.readAccept(CharSequence)";
    private static final String READ_ACCEPT_RANGE = "AcceptFormat.readAccept(CharSequence, int, int)";
    private static final String TO_STRING = "Accept.toString()";
    private static final String WEIGHT = "Accept.weight(MediaType)";
    private static final String WRITE_ACCEPT = "AcceptFormat.write(StringBuilder, Accept)";
    private static final String STRING = "AcceptFormat.readString(CharSequence)";
    private static final String STRING_RANGE = "AcceptFormat.readString(CharSequence, int, int)";
    private static final String TRY_STRING = "AcceptFormat.tryReadString(CharSequence)";
    private static final String TRY_STRING_RANGE = "AcceptFormat.tryReadString(CharSequence, int, int)";
    private static final String WRITE_STRING = "AcceptFormat.write(StringBuilder, String)";
    private static final String WRITABLE_TEXT = "AcceptFormat.isWritable(CharSequence)";

    private static String of(String form, String host) {
        return Forms.of(form, host);
    }

    private static String range(String form, String host) {
        return Forms.range(form, host);
    }

    private static String standard(String name) {
        return name + " on STANDARD";
    }

    /** The name of a walk of a list: the start of each element, then where it ends, where it has any. */
    private static String walked(String site, boolean elements, Function<String, String> named) {
        return elements ? Forms.named(site, named.apply(START), named.apply(END)) : Forms.named(site, named.apply(START));
    }

    /** Every question a case of {@code Accept} or the list rule requires, by name. */
    static List<String> required(Case c) {
        List<String> names = new ArrayList<>();
        switch (c.format()) {
            case "list-elements" -> {
                boolean elements = c.accepted() instanceof List<?> l && !l.isEmpty();
                names.add(walked("walk", elements, form -> of(form, "String")));
                names.add(walked("walk", elements, form -> of(form, "StringBuilder")));
                SEQUENCES.forEach(s -> names.add(walked("walk", elements, form -> range(form, s))));
            }
            case "media-range", "accept" -> formatRequired(c, names);
            case "accept-text" -> {
                names.add(Forms.named("text", standard(of(READ_ACCEPT, "String")), TO_STRING));
                names.add(Forms.named("text", standard(of(READ_ACCEPT, "StringBuilder")), TO_STRING));
                SEQUENCES.forEach(s -> names.add(Forms.named("text", standard(range(READ_ACCEPT_RANGE, s)),
                        TO_STRING)));
                names.add(Forms.named("text", standard(of(READ_ACCEPT, "String")), standard(WRITE_ACCEPT)));
                names.addAll(textNames(c));
            }
            case "accept-weight" -> {
                names.add(Forms.named("weight", standard(of(READ_ACCEPT, "String")), WEIGHT));
                SEQUENCES.forEach(s -> names.add(Forms.named("weight", standard(range(READ_ACCEPT_RANGE, s)),
                        WEIGHT)));
            }
            default -> names.add("no question of the format " + c.format());
        }
        return names;
    }

    private static void formatRequired(Case c, List<String> names) {
        Of of = c.format().equals("accept") ? FIELD : RANGE;
        names.add("options: build");
        String shape = HubJudgement.shape(c);
        if (shape.equals("options")) {
            return;
        }
        if (c.value() != null) {
            names.add("made: " + (of.field() ? "new Accept(List)" : "MediaRange.read"));
            names.addAll(writes("value", of));
            names.add(Forms.named("value", of.toText()));
            if (c.options() == null) {
                names.addAll(plainWrites(of));
            }
            return;
        }
        names.add(Forms.named("read", of(of.read(), "String")));
        names.add(Forms.named("read", of(of.read(), "StringBuilder")));
        SEQUENCES.forEach(s -> names.add(Forms.named("read", range(of.readRange(), s))));
        names.add(Forms.named("caller", of(of.read(), "StringBuilder")));
        names.add(Forms.named("caller", range(of.readRange(), "CharBuffer")));
        names.add(Forms.named("quiet", of(of.tryRead(), "String")));
        SEQUENCES.forEach(s -> names.add(Forms.named("quiet", range(of.tryReadRange(), s))));
        names.add(Forms.named("check", of(of.valid(), "String")));
        names.add(Forms.named("check", range(of.validRange(), "StringBuilder")));
        if (of.field()) {
            names.addAll(fieldTextNames(c));
        }
        if (c.options() == null) {
            names.add(Forms.named("plain", standard(of(of.read(), "String"))));
            names.add(Forms.named("plain", standard(of(of.tryRead(), "String"))));
        }
        if (shape.equals("accepted")) {
            names.addAll(writes("written", of));
            names.add(Forms.named("written", of.toText()));
            if (c.options() == null) {
                names.addAll(plainWrites(of));
                if (of.field()) {
                    names.add("readme: the lenient reading");
                }
            }
            names.addAll(HubVectorsTest.readBack(c, of.write(), of.writable(), of.read()));
        }
    }

    /** The questions of a field's text read as given and written as given, and on {@code STANDARD} without options. */
    private static List<String> fieldTextNames(Case c) {
        List<String> names = new ArrayList<>(List.of(Forms.named("read", of(STRING, "String")),
                Forms.named("read", range(STRING_RANGE, "CharBuffer")),
                Forms.named("caller", of(STRING, "StringBuilder")), Forms.named("quiet", of(TRY_STRING, "String")),
                Forms.named("quiet", range(TRY_STRING_RANGE, "StringBuilder")),
                Forms.named("text", of(WRITE_STRING, "String")),
                Forms.named("text by a caller", of(WRITE_STRING, "String")),
                Forms.named("text", of(WRITABLE_TEXT, "String"))));
        if (c.options() == null) {
            names.add(Forms.named("plain", standard(of(WRITE_STRING, "String"))));
        }
        return names;
    }

    /**
     * The questions of {@code accept-text} beyond its reads on {@code STANDARD}: every other read of {@code accept},
     * of the format made with no option and of {@code STANDARD}, the field's text as given, the writes of the value
     * read and the read back of its text.
     */
    private static List<String> textNames(Case c) {
        List<String> names = new ArrayList<>(List.of(Forms.named("text", of(READ_ACCEPT, "String"), TO_STRING),
                Forms.named("quiet", of(FIELD.tryRead(), "String"), TO_STRING),
                Forms.named("quiet", range(FIELD.tryReadRange(), "StringBuilder"), TO_STRING),
                Forms.named("plain", standard(of(FIELD.tryRead(), "String")), TO_STRING),
                Forms.named("check", of(FIELD.valid(), "String")),
                Forms.named("check", range(FIELD.validRange(), "StringBuilder"))));
        names.addAll(fieldTextNames(c));
        names.addAll(writes("written", FIELD));
        names.addAll(List.of(Forms.named("plain", standard(FIELD.writable())),
                Forms.named("read back", of(READ_ACCEPT, "String")),
                Forms.named("read back", standard(of(READ_ACCEPT, "String")))));
        return names;
    }

    private static List<String> writes(String stage, Of of) {
        return List.of(Forms.named(stage, of.write()), Forms.named(stage + " by a caller", of.write()),
                Forms.named(stage, of.writable()));
    }

    private static List<String> plainWrites(Of of) {
        return List.of(Forms.named("plain", standard(of.write())), Forms.named("plain", standard(of.writable())));
    }

    /** Asks the library every question of the case. */
    static void ask(Case c, Judgement j) {
        switch (c.format()) {
            case "list-elements" -> list(c, j);
            case "media-range", "accept" -> format(c, j);
            case "accept-text" -> text(c, j);
            case "accept-weight" -> weight(c, j);
            default -> j.fault("the format " + c.format() + " is no question of Accept");
        }
    }

    /** The case's text inside {@code before} and {@code after}, over each kind of sequence. */
    private record Buffer(String name, CharSequence text, int from, int to) {

        static List<Buffer> about(String text, String before, String after) {
            String head = PAIR + before;
            String buffer = head + text + after;
            int from = head.length();
            int to = from + text.length();
            return List.of(new Buffer("String", buffer, from, to),
                    new Buffer("StringBuilder", new StringBuilder(buffer), from, to),
                    new Buffer("CharBuffer", CharBuffer.wrap(buffer), from, to));
        }

        static List<Buffer> about(String text) {
            return about(text, NAME_CHARACTER, NAME_CHARACTER);
        }
    }

    // list-elements

    private static void list(Case c, Judgement j) {
        String text = c.input();
        Answer expected = Answer.value(c.accepted());
        j.ask("walk", expected, () -> walk(text, text, 0, text.length(), 0));
        j.ask("walk", expected, () -> walk(text, new StringBuilder(text), 0, text.length(), 0));
        for (Buffer b : Buffer.about(text, LIST_BEFORE, LIST_AFTER)) {
            j.ask("walk", expected, () -> walk(text, b.text(), b.from(), b.to(), b.from()));
        }
    }

    /**
     * Walks {@code [from, to)} of {@code sequence} by {@link FieldGrammar#listElementStart} and
     * {@link FieldGrammar#listElementEnd}, as their Javadoc has a caller walk a list: the elements, in code points of
     * the case's text. A walk that does not move on, or leaves the range, answers that besides and ends: each start is
     * held to the end before it, and each end past its start and within the range, so that it ends whatever the library
     * answers.
     */
    private static Answer walk(String text, CharSequence sequence, int from, int to, int offset) {
        List<Map<String, Object>> elements = new ArrayList<>();
        int start = (Integer) Forms.call(null, START, sequence, from, to);
        int before = from;
        for (int end; start < to; start = (Integer) Forms.call(null, START, sequence, end, to)) {
            end = (Integer) Forms.call(null, END, sequence, start, to);
            if (start < before || end <= start || end > to) {
                return Answer.value(elements).besides("the element [" + start + ", " + end + ") of the range ["
                        + from + ", " + to + ")");
            }
            Map<String, Object> element = new LinkedHashMap<>();
            element.put("from", BigInteger.valueOf(Case.codePoints(text, start - offset)));
            element.put("to", BigInteger.valueOf(Case.codePoints(text, end - offset)));
            elements.add(element);
            before = end;
        }
        // Where no element is left, the start is the range's end, and no further.
        return start == to ? Answer.value(elements) : Answer.value(elements).besides("the walk ended at " + start
                + ", past the range's end " + to);
    }

    // media-range and accept

    /** A builder of the format of {@code options}, each as the case sets it, and nothing else. */
    static AcceptFormat.Builder builder(Map<String, Object> options) {
        AcceptFormat.Builder builder = AcceptFormat.builder();
        if (options == null) {
            return builder;
        }
        if (options.get("min_length") != null) {
            builder.minLength(HubSuite.longValue(options.get("min_length")));
        }
        if (options.get("max_length") != null) {
            builder.maxLength(HubSuite.longValue(options.get("max_length")));
        }
        return builder;
    }

    private static AcceptFormat caller(Map<String, Object> options, CallerRead read, CallerWrite write) {
        AcceptFormat.Builder builder = builder(options);
        if (read != null) {
            builder.readRefusal(read);
        }
        if (write != null) {
            builder.writeRefusal(write);
        }
        AcceptFormat format = builder.build();
        if (read != null) {
            read.format = format;
        }
        if (write != null) {
            write.format = format;
        }
        return format;
    }

    /** The forms of one of the two formats, a range or a field, each by its signature. */
    private record Of(boolean field, String name, Function<Object, Object> value) {

        String read() {
            return "AcceptFormat.read" + name + "(CharSequence)";
        }

        String readRange() {
            return "AcceptFormat.read" + name + "(CharSequence, int, int)";
        }

        String tryRead() {
            return "AcceptFormat.tryRead" + name + "(CharSequence)";
        }

        String tryReadRange() {
            return "AcceptFormat.tryRead" + name + "(CharSequence, int, int)";
        }

        String valid() {
            return field ? "AcceptFormat.isValid(CharSequence)" : "AcceptFormat.isValidMediaRange(CharSequence)";
        }

        String validRange() {
            return field ? "AcceptFormat.isValid(CharSequence, int, int)"
                    : "AcceptFormat.isValidMediaRange(CharSequence, int, int)";
        }

        String write() {
            return "AcceptFormat.write(StringBuilder, " + type() + ")";
        }

        String writable() {
            return "AcceptFormat.isWritable(" + type() + ")";
        }

        String toText() {
            return type() + ".toString()";
        }

        String type() {
            return field ? "Accept" : "MediaRange";
        }

        String canonical(Object value) {
            return field ? HubJudgement.canonicalField(value) : HubJudgement.canonical(value);
        }
    }

    private static final Of RANGE = new Of(false, "MediaRange", HubJudgement::range);
    private static final Of FIELD = new Of(true, "Accept", HubJudgement::accept);

    private static void format(Case c, Judgement j) {
        Of of = c.format().equals("accept") ? FIELD : RANGE;
        boolean optionsRefused = c.refused() != null && c.refused().options();
        j.ask("options: build", Answer.value(optionsRefused ? "no format" : "a format"),
                () -> HubVectorsTest.built(() -> builder(c.options()).build()));
        if (optionsRefused) {
            return;
        }
        if (c.value() != null) {
            value(c, of, j);
            return;
        }
        reads(c, of, j);
        if (c.accepted() != null) {
            written(c, of, j);
        }
    }

    private static Answer read(Supplier<Object> call, Of of, String text, int offset) {
        return HubJudgement.outcome(call, of.value(), text, offset);
    }

    private static void reads(Case c, Of of, Judgement j) {
        String text = c.input();
        Map<String, Object> options = c.options();
        AcceptFormat f = builder(options).build();
        Answer read = HubJudgement.read(c, Kind.SYNTAX);
        Answer quiet = HubJudgement.quiet(c);
        Answer valid = HubJudgement.whether(c.accepted() != null);
        j.ask("read", read, () -> read(() -> Forms.call(f, of.read(), text), of, text, 0));
        j.ask("read", read, () -> read(() -> Forms.call(f, of.read(), new StringBuilder(text)), of, text, 0));
        for (Buffer b : Buffer.about(text)) {
            j.ask("read", read, () -> read(() -> Forms.call(f, of.readRange(), b.text(), b.from(), b.to()), of, text,
                    b.from()));
        }
        StringBuilder whole = new StringBuilder(text);
        CallerRead byWhole = new CallerRead(whole, 0, text.length());
        j.ask("caller", read, () -> read(() -> HubJudgement.byCaller(
                () -> Forms.call(caller(options, byWhole, null), of.read(), whole)), of, text, 0));
        Buffer ranged = Buffer.about(text).get(2);
        CallerRead byRange = new CallerRead(ranged.text(), ranged.from(), ranged.to());
        j.ask("caller", read, () -> read(() -> HubJudgement.byCaller(() -> Forms.call(caller(options, byRange, null),
                of.readRange(), ranged.text(), ranged.from(), ranged.to())), of, text, ranged.from()));

        // A quiet read is asked of a format whose refusal answers what it is handed, so that one that consults it fails.
        AcceptFormat q = caller(options, new CallerRead("", 0, 0), null);
        j.ask("quiet", quiet, () -> HubJudgement.quiet(() -> Forms.quiet(q, of.tryRead(), text), of.value(), text));
        for (Buffer b : Buffer.about(text)) {
            j.ask("quiet", quiet, () -> HubJudgement.quiet(() -> Forms.quiet(q, of.tryReadRange(), b.text(), b.from(),
                    b.to()), of.value(), text));
        }
        j.ask("check", valid, () -> HubJudgement.check(() -> Forms.check(q, of.valid(), text)));
        Buffer checked = Buffer.about(text).get(1);
        j.ask("check", valid, () -> HubJudgement.check(() -> Forms.check(q, of.validRange(), checked.text(),
                checked.from(), checked.to())));

        if (of.field()) {
            fieldText(c, j, f, q);
        }
        if (options == null) {
            AcceptFormat standard = AcceptFormat.STANDARD;
            j.ask("plain", read, () -> read(() -> Forms.call(standard, of.read(), text), of, text, 0));
            j.ask("plain", quiet, () -> HubJudgement.quiet(() -> Forms.quiet(standard, of.tryRead(), text), of.value(),
                    text));
        }
    }

    /** A field's text: read as given, and written as given, through the library's refusal and a caller's. */
    private static void fieldText(Case c, Judgement j, AcceptFormat f, AcceptFormat q) {
        String text = c.input();
        Map<String, Object> options = c.options();
        Answer string = c.accepted() != null ? Answer.value(text) : HubJudgement.read(c, Kind.SYNTAX);
        Answer quietString = c.accepted() != null ? Answer.value(text) : Answer.nothing();
        Function<Object, Object> same = Function.identity();
        j.ask("read", string, () -> HubJudgement.outcome(() -> Forms.call(f, STRING, text), same, text, 0));
        Buffer ranged = Buffer.about(text).get(2);
        j.ask("read", string, () -> HubJudgement.outcome(() -> Forms.call(f, STRING_RANGE, ranged.text(),
                ranged.from(), ranged.to()), same, text, ranged.from()));
        StringBuilder whole = new StringBuilder(text);
        CallerRead byString = new CallerRead(whole, 0, text.length());
        j.ask("caller", string, () -> HubJudgement.outcome(() -> HubJudgement.byCaller(
                () -> Forms.call(caller(options, byString, null), STRING, whole)), same, text, 0));
        j.ask("quiet", quietString, () -> HubJudgement.quiet(() -> Forms.quiet(q, TRY_STRING, text), same, text));
        Buffer held = Buffer.about(text).get(1);
        j.ask("quiet", quietString, () -> HubJudgement.quiet(() -> Forms.quiet(q, TRY_STRING_RANGE, held.text(),
                held.from(), held.to()), same, text));
        j.ask("text", string, () -> HubJudgement.write(s -> Forms.call(f, WRITE_STRING, s, text), text));
        CallerWrite byText = new CallerWrite(text);
        j.ask("text by a caller", string, () -> HubJudgement.write(HubJudgement.writingByCaller(
                s -> Forms.call(caller(options, null, byText), WRITE_STRING, s, text)), text));
        j.ask("text", HubJudgement.whether(c.accepted() != null),
                () -> HubJudgement.check(() -> Forms.check(f, WRITABLE_TEXT, text)));
        if (options == null) {
            j.ask("plain", string, () -> HubJudgement.write(s -> Forms.call(AcceptFormat.STANDARD, WRITE_STRING, s,
                    text), text));
        }
    }

    /**
     * Every write of {@code value}, under {@code stage}'s name, through a format of {@code options}, the library's
     * refusal and a caller's, and its check.
     */
    private static void writes(String stage, Of of, Object value, Map<String, Object> options, Answer expected,
                               Judgement j) {
        AcceptFormat f = builder(options).build();
        j.ask(stage, expected, () -> HubJudgement.write(s -> Forms.call(f, of.write(), s, value), null));
        CallerWrite byValue = new CallerWrite(null);
        j.ask(stage + " by a caller", expected, () -> HubJudgement.write(HubJudgement.writingByCaller(
                s -> Forms.call(caller(options, null, byValue), of.write(), s, value)), null));
        j.ask(stage, HubJudgement.whether(expected.isValue()),
                () -> HubJudgement.check(() -> Forms.check(f, of.writable(), value)));
    }

    private static void plainWrites(Of of, Object value, Answer expected, Judgement j) {
        AcceptFormat standard = AcceptFormat.STANDARD;
        j.ask("plain", expected, () -> HubJudgement.write(s -> Forms.call(standard, of.write(), s, value), null));
        j.ask("plain", HubJudgement.whether(expected.isValue()),
                () -> HubJudgement.check(() -> Forms.check(standard, of.writable(), value)));
    }

    /**
     * The value read written by every write: its {@code written}, or, of a spelling out of bounds, refused for the
     * length its {@code written} breaks, with the code points of {@code written} as its count; and {@code written} read
     * back, as {@link HubVectorsTest#readBack(Case, Judgement, Function, Object, String, String, String, Object,
     * Function)} asks it.
     */
    private static void written(Case c, Of of, Judgement j) {
        Object value;
        try {
            value = c.format().equals("accept") ? builder(c.options()).build().readAccept(c.input())
                    : builder(c.options()).build().readMediaRange(c.input());
        } catch (RuntimeException e) {
            j.fault("the value read could not be read to be written: " + e);
            return;
        }
        if (!of.canonical(c.accepted()).equals(c.written())) {
            j.fault("fault of the reader: its canonical text of the value accepted, "
                    + HubSuite.show(of.canonical(c.accepted())) + ", is not the case's written");
        }
        Answer expected = HubJudgement.writes(c.written(), c.options());
        String broken = HubVectorsTest.outOfBounds(c);
        if (broken != null) {
            HubJudgement.spelling(c.id());
        }
        writes("written", of, value, c.options(), expected, j);
        j.ask("written", Answer.value(c.written()), () -> Answer.value(Forms.call(value, of.toText())));
        if (c.options() == null) {
            plainWrites(of, value, expected, j);
            if (of.field()) {
                // The README's lenient reading gives what a strict read gives of a field it accepts.
                j.ask("readme: the lenient reading", Answer.value(c.accepted()),
                        () -> Answer.value(HubJudgement.accept(new Accept(FieldListTest.lenient(c.input())))));
            }
        }
        HubVectorsTest.readBack(c, j, options -> builder(options).build(), AcceptFormat.STANDARD, of.write(),
                of.writable(), of.read(), value, of.value());
    }

    /**
     * A {@code value}: the range or field made from another spelling of it, read by the package-private
     * {@link MediaRange#read}, which holds it to no length, and every write of it.
     */
    private static void value(Case c, Of of, Judgement j) {
        Object[] made = new Object[1];
        j.ask("made: " + (of.field() ? "new Accept(List)" : "MediaRange.read"), Answer.value(c.value()),
                () -> HubJudgement.outcome(() -> made[0] = make(c.value(), of.field()), of.value(), "", 0));
        if (made[0] == null) {
            return;
        }
        String canonical = of.canonical(c.value());
        if (c.written() != null && !canonical.equals(c.written())) {
            j.fault("fault of the reader: its canonical text of the value, " + HubSuite.show(canonical)
                    + ", is not the case's written");
        }
        Answer expected = c.written() != null ? Answer.value(c.written())
                : HubJudgement.refused(c.refused(), c.options(), Kind.SYNTAX, false);
        writes("value", of, made[0], c.options(), expected, j);
        j.ask("value", Answer.value(canonical), () -> Answer.value(Forms.call(made[0], of.toText())));
        if (c.options() == null) {
            plainWrites(of, made[0], expected, j);
        }
    }

    /** A range or a field made from the runner's other spelling of each range of {@code value}. */
    static Object make(Object value, boolean field) {
        List<MediaRange> ranges = new ArrayList<>();
        for (Object range : field ? (List<?>) value : List.of(value)) {
            String spelled = HubJudgement.respelled(range);
            long refused = MediaRange.read(spelled, 0, spelled.length(), ranges);
            if (refused != MediaType.PASSED) {
                throw new IllegalStateException("the runner's spelling of a range was refused: " + refused);
            }
        }
        return field ? new Accept(ranges) : ranges.get(0);
    }

    // accept-text

    private static void text(Case c, Judgement j) {
        String text = c.input();
        Answer expected = Answer.value(c.accepted());
        AcceptFormat standard = AcceptFormat.STANDARD;
        j.ask("text", expected, () -> canonical(() -> (Accept) Forms.call(standard, READ_ACCEPT, text)));
        j.ask("text", expected,
                () -> canonical(() -> (Accept) Forms.call(standard, READ_ACCEPT, new StringBuilder(text))));
        for (Buffer b : Buffer.about(text)) {
            j.ask("text", expected, () -> canonical(() -> (Accept) Forms.call(standard, READ_ACCEPT_RANGE, b.text(),
                    b.from(), b.to())));
        }
        j.ask("text", expected, () -> HubJudgement.write(s -> Forms.call(standard, WRITE_ACCEPT, s,
                Forms.call(standard, READ_ACCEPT, text)), null));

        // Every other read of accept, of the format made with no option as of STANDARD, and the write of a text.
        AcceptFormat f = builder(null).build();
        AcceptFormat q = caller(null, new CallerRead("", 0, 0), null);
        j.ask("text", expected, () -> canonical(() -> (Accept) Forms.call(f, READ_ACCEPT, text)));
        j.ask("quiet", expected, () -> canonical(() -> (Accept) Forms.quiet(q, FIELD.tryRead(), text).orElseThrow()));
        Buffer held = Buffer.about(text).get(1);
        j.ask("quiet", expected, () -> canonical(() -> (Accept) Forms.quiet(q, FIELD.tryReadRange(), held.text(),
                held.from(), held.to()).orElseThrow()));
        j.ask("plain", expected, () -> canonical(() -> (Accept) Forms.quiet(standard, FIELD.tryRead(), text)
                .orElseThrow()));
        j.ask("check", HubJudgement.whether(true), () -> HubJudgement.check(() -> Forms.check(q, FIELD.valid(), text)));
        j.ask("check", HubJudgement.whether(true), () -> HubJudgement.check(() -> Forms.check(q, FIELD.validRange(),
                held.text(), held.from(), held.to())));
        fieldText(c, j, f, q);

        // The value read, written by every write of a field, and its text read back to the same value.
        Accept value;
        try {
            value = f.readAccept(text);
        } catch (RuntimeException e) {
            j.fault("the value read could not be read to be written: " + e);
            return;
        }
        writes("written", FIELD, value, null, expected, j);
        j.ask("plain", HubJudgement.whether(true),
                () -> HubJudgement.check(() -> Forms.check(standard, FIELD.writable(), value)));
        Object ranges = HubJudgement.accept(value);
        String written = c.accepted() instanceof String s ? s : "";
        j.ask("read back", Answer.value(ranges), () -> HubJudgement.outcome(() -> Forms.call(f, READ_ACCEPT, written),
                HubJudgement::accept, written, 0));
        j.ask("read back", Answer.value(ranges), () -> HubJudgement.outcome(() -> Forms.call(standard, READ_ACCEPT,
                written), HubJudgement::accept, written, 0));
        HubJudgement.tally("read back");
    }

    /** Writes and reads a value again, whatever the length the case read it under. */
    private static final AcceptFormat WIDEST_FORMAT = AcceptFormat.builder().maxLength(8_192).build();

    /** The canonical text of the field read, which reads back to the same ranges, or what else it is besides. */
    private static Answer canonical(Supplier<Accept> read) {
        Accept accept = read.get();
        String text = (String) Forms.call(accept, TO_STRING);
        return accept.equals(WIDEST_FORMAT.tryReadAccept(text).orElse(null)) ? Answer.value(text)
                : Answer.value(text).besides("a text that does not read back to the same ranges");
    }

    // accept-weight

    private static void weight(Case c, Judgement j) {
        Map<?, ?> value = (Map<?, ?>) c.value();
        String field = (String) value.get("accept");
        String type = (String) value.get("media_type");
        if (field == null || type == null || value.size() != 2) {
            j.fault("fault of the suite: the value is no object of accept and media_type alone");
            return;
        }
        MediaType mediaType;
        try {
            mediaType = MediaTypeFormat.STANDARD.readMediaType(type);
        } catch (RuntimeException e) {
            j.fault("fault of the suite: its media type is refused: " + e);
            return;
        }
        Answer expected = Answer.value(c.written());
        AcceptFormat standard = AcceptFormat.STANDARD;
        j.ask("weight", expected, () -> Answer.value(Integer.toString((Integer) Forms.call(
                Forms.call(standard, READ_ACCEPT, field), WEIGHT, mediaType))));
        for (Buffer b : Buffer.about(field)) {
            j.ask("weight", expected, () -> Answer.value(Integer.toString((Integer) Forms.call(
                    Forms.call(standard, READ_ACCEPT_RANGE, b.text(), b.from(), b.to()), WEIGHT, mediaType))));
        }
    }

    // A caller's refusals, each holding what it is handed to what it should be

    /**
     * A caller's read refusal, which answers what it is handed, with anything it was handed other than the sequence
     * read, its range and the format named besides.
     */
    static final class CallerRead implements AcceptFormat.ReadRefusal {
        private final CharSequence sequence;
        private final int from;
        private final int to;
        AcceptFormat format;

        CallerRead(CharSequence sequence, int from, int to) {
            this.sequence = sequence;
            this.from = from;
            this.to = to;
        }

        private String handed(CharSequence text, int from, int to, AcceptFormat format) {
            return text == sequence && from == this.from && to == this.to && format == this.format ? null
                    : "the read refusal handed [" + from + ", " + to + ") of another sequence or another format";
        }

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, AcceptFormat format,
                AcceptSyntaxException.Reason reason, int index) {
            return new Answered(Answer.refused(Kind.SYNTAX, reason.name(), index, null, null)
                    .besides(handed(text, from, to, format)));
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, AcceptFormat format,
                AcceptConstraintException.Constraint constraint, long count, long bound) {
            return new Answered(Answer.refused(Kind.CONSTRAINT, constraint.name(), null, count, bound)
                    .besides(handed(text, from, to, format)));
        }
    }

    /**
     * A caller's write refusal, which answers what it is handed, with anything it was handed other than the text
     * written, {@code identity} itself, and the format named besides. A write of a value hands no text.
     */
    static final class CallerWrite implements AcceptFormat.WriteRefusal {
        private final CharSequence identity;
        AcceptFormat format;

        CallerWrite(CharSequence identity) {
            this.identity = identity;
        }

        @Override
        public RuntimeException syntax(CharSequence text, AcceptFormat format, AcceptSyntaxException.Reason reason,
                int index) {
            return new Answered(Answer.refused(Kind.SYNTAX, reason.name(), index, null, null).besides(
                    identity != null && text == identity && format == this.format ? null
                            : "the write refusal handed another text or another format"));
        }

        @Override
        public RuntimeException length(AcceptFormat format, AcceptConstraintException.Constraint constraint,
                long count, long bound) {
            return new Answered(Answer.refused(Kind.CONSTRAINT, constraint.name(), null, count, bound)
                    .besides(format == this.format ? null : "the write refusal handed another format"));
        }
    }
}
