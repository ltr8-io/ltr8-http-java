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
 * the library's refusal and a caller's; each value read or stated written by every write of that format, and a field
 * written as given. Each is a question of the case's {@link Judgement}, by name. An index the library answers counts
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

    /** Before and after a list: a walk begun before the range, or run past it, would find another element. */
    private static final String LIST_BEFORE = "a,";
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

    /** Every question a case of {@code Accept} or the list rule requires, by name. */
    static List<String> required(Case c) {
        List<String> names = new ArrayList<>();
        switch (c.format()) {
            case "list-elements" -> {
                names.add("walk: listElements(String)");
                names.add("walk: listElements(StringBuilder)");
                SEQUENCES.forEach(s -> names.add("walk: listElements(" + s + ", from, to)"));
            }
            case "media-range", "accept" -> formatRequired(c, names);
            case "accept-text" -> {
                names.add("text: readAccept(String) then toString");
                names.add("text: readAccept(StringBuilder) then toString");
                SEQUENCES.forEach(s -> names.add("text: readAccept(" + s + ", from, to) then toString"));
                names.add("text: write(StringBuilder, Accept)");
            }
            case "accept-weight" -> {
                names.add("weight: readAccept(String) then weight");
                SEQUENCES.forEach(s -> names.add("weight: readAccept(" + s + ", from, to) then weight"));
            }
            default -> names.add("no question of the format " + c.format());
        }
        return names;
    }

    private static void formatRequired(Case c, List<String> names) {
        boolean field = c.format().equals("accept");
        String type = field ? "Accept" : "MediaRange";
        names.add("options: build");
        String shape = HubJudgement.shape(c);
        if (shape.equals("options")) {
            return;
        }
        if (c.value() != null) {
            names.add("made: " + (field ? "new Accept(List)" : "MediaRange.read"));
            names.addAll(writes("value", type));
            names.add("value: toString");
            if (c.options() == null) {
                names.addAll(plainWrites(type));
            }
            return;
        }
        String read = field ? "readAccept" : "readMediaRange";
        String valid = field ? "isValid" : "isValidMediaRange";
        names.add("read: " + read + "(String)");
        names.add("read: " + read + "(StringBuilder)");
        SEQUENCES.forEach(s -> names.add("read: " + read + "(" + s + ", from, to)"));
        names.add("caller: " + read + "(StringBuilder)");
        names.add("caller: " + read + "(CharBuffer, from, to)");
        names.add("quiet: try" + capital(read) + "(String)");
        SEQUENCES.forEach(s -> names.add("quiet: try" + capital(read) + "(" + s + ", from, to)"));
        names.add("check: " + valid + "(String)");
        names.add("check: " + valid + "(StringBuilder, from, to)");
        if (field) {
            names.addAll(List.of("read: readString(String)", "read: readString(CharBuffer, from, to)",
                    "caller: readString(StringBuilder)", "quiet: tryReadString(String)",
                    "quiet: tryReadString(StringBuilder, from, to)", "text: write(StringBuilder, String)",
                    "text: caller's write(StringBuilder, String)", "text: isWritable(CharSequence)"));
        }
        if (c.options() == null) {
            names.add("plain: STANDARD." + read + "(String)");
            names.add("plain: STANDARD.try" + capital(read) + "(String)");
        }
        if (shape.equals("accepted")) {
            names.addAll(writes("written", type));
            names.add("written: toString");
            if (c.options() == null) {
                names.addAll(plainWrites(type));
                if (field) {
                    names.add("readme: the lenient reading");
                }
            }
            String broken = HubVectorsTest.outOfBounds(c);
            if (broken != null && c.options() != null && c.options().containsKey(broken)) {
                names.addAll(List.of("unbounded: write(StringBuilder, " + type + ")",
                        "unbounded: isWritable(" + type + ")"));
            }
        }
    }

    private static String capital(String name) {
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    private static List<String> writes(String stage, String type) {
        return List.of(stage + ": write(StringBuilder, " + type + ")",
                stage + ": caller's write(StringBuilder, " + type + ")", stage + ": isWritable(" + type + ")");
    }

    private static List<String> plainWrites(String type) {
        return List.of("plain: STANDARD.write(StringBuilder, " + type + ")", "plain: STANDARD.isWritable(" + type + ")");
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

        String range() {
            return "(" + name + ", from, to)";
        }
    }

    // list-elements

    private static void list(Case c, Judgement j) {
        String text = c.input();
        Answer expected = Answer.value(c.accepted());
        j.ask("walk: listElements(String)", expected, () -> walk(text, text, 0, text.length(), 0));
        j.ask("walk: listElements(StringBuilder)", expected,
                () -> walk(text, new StringBuilder(text), 0, text.length(), 0));
        for (Buffer b : Buffer.about(text, LIST_BEFORE, LIST_AFTER)) {
            j.ask("walk: listElements" + b.range(), expected, () -> walk(text, b.text(), b.from(), b.to(), b.from()));
        }
    }

    /**
     * Walks {@code [from, to)} of {@code sequence} by {@link FieldGrammar#listElementStart} and
     * {@link FieldGrammar#listElementEnd}, as their Javadoc has a caller walk a list: the elements, in code points of
     * the case's text. A walk that does not move on, or leaves the range, answers that besides.
     */
    private static Answer walk(String text, CharSequence sequence, int from, int to, int offset) {
        List<Map<String, Object>> elements = new ArrayList<>();
        for (int start = FieldGrammar.listElementStart(sequence, from, to), end; start < to;
                start = FieldGrammar.listElementStart(sequence, end, to)) {
            end = FieldGrammar.listElementEnd(sequence, start, to);
            if (start < from || end <= start || end > to) {
                return Answer.value(elements).besides("the element [" + start + ", " + end + ") of the range ["
                        + from + ", " + to + ")");
            }
            Map<String, Object> element = new LinkedHashMap<>();
            element.put("from", BigInteger.valueOf(Case.codePoints(text, start - offset)));
            element.put("to", BigInteger.valueOf(Case.codePoints(text, end - offset)));
            elements.add(element);
        }
        return Answer.value(elements);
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

    /** The reads, writes and checks of one of the two formats: a range or a field. */
    private record Of(boolean field, String read, Function<Object, Object> value) {

        Object read(AcceptFormat f, CharSequence text) {
            return field ? f.readAccept(text) : f.readMediaRange(text);
        }

        Object read(AcceptFormat f, CharSequence text, int from, int to) {
            return field ? f.readAccept(text, from, to) : f.readMediaRange(text, from, to);
        }

        Optional<?> tryRead(AcceptFormat f, CharSequence text) {
            return field ? f.tryReadAccept(text) : f.tryReadMediaRange(text);
        }

        Optional<?> tryRead(AcceptFormat f, CharSequence text, int from, int to) {
            return field ? f.tryReadAccept(text, from, to) : f.tryReadMediaRange(text, from, to);
        }

        boolean isValid(AcceptFormat f, CharSequence text) {
            return field ? f.isValid(text) : f.isValidMediaRange(text);
        }

        boolean isValid(AcceptFormat f, CharSequence text, int from, int to) {
            return field ? f.isValid(text, from, to) : f.isValidMediaRange(text, from, to);
        }

        void write(AcceptFormat f, StringBuilder sink, Object value) {
            if (field) {
                f.write(sink, (Accept) value);
            } else {
                f.write(sink, (MediaRange) value);
            }
        }

        boolean isWritable(AcceptFormat f, Object value) {
            return field ? f.isWritable((Accept) value) : f.isWritable((MediaRange) value);
        }

        String type() {
            return field ? "Accept" : "MediaRange";
        }

        String canonical(Object value) {
            return field ? HubJudgement.canonicalField(value) : HubJudgement.canonical(value);
        }
    }

    private static final Of RANGE = new Of(false, "readMediaRange", HubJudgement::range);
    private static final Of FIELD = new Of(true, "readAccept", HubJudgement::accept);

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
        String name = of.read();
        String tryName = "try" + capital(name);
        j.ask("read: " + name + "(String)", read, () -> read(() -> of.read(f, text), of, text, 0));
        j.ask("read: " + name + "(StringBuilder)", read,
                () -> read(() -> of.read(f, new StringBuilder(text)), of, text, 0));
        for (Buffer b : Buffer.about(text)) {
            j.ask("read: " + name + b.range(), read,
                    () -> read(() -> of.read(f, b.text(), b.from(), b.to()), of, text, b.from()));
        }
        StringBuilder whole = new StringBuilder(text);
        CallerRead byWhole = new CallerRead(whole, 0, text.length());
        j.ask("caller: " + name + "(StringBuilder)", read, () -> read(() -> HubJudgement.byCaller(
                () -> of.read(caller(options, byWhole, null), whole)), of, text, 0));
        Buffer ranged = Buffer.about(text).get(2);
        CallerRead byRange = new CallerRead(ranged.text(), ranged.from(), ranged.to());
        j.ask("caller: " + name + "(CharBuffer, from, to)", read, () -> read(() -> HubJudgement.byCaller(
                () -> of.read(caller(options, byRange, null), ranged.text(), ranged.from(), ranged.to())), of, text,
                ranged.from()));

        // A quiet read is asked of a format whose refusal answers what it is handed, so that one that consults it fails.
        AcceptFormat q = caller(options, new CallerRead("", 0, 0), null);
        j.ask("quiet: " + tryName + "(String)", quiet, () -> HubJudgement.quiet(() -> of.tryRead(q, text), of.value(),
                text));
        for (Buffer b : Buffer.about(text)) {
            j.ask("quiet: " + tryName + b.range(), quiet,
                    () -> HubJudgement.quiet(() -> of.tryRead(q, b.text(), b.from(), b.to()), of.value(), text));
        }
        String validName = of.field() ? "isValid" : "isValidMediaRange";
        j.ask("check: " + validName + "(String)", valid, () -> HubJudgement.check(() -> of.isValid(q, text)));
        Buffer checked = Buffer.about(text).get(1);
        j.ask("check: " + validName + "(StringBuilder, from, to)", valid, () -> HubJudgement.check(
                () -> of.isValid(q, checked.text(), checked.from(), checked.to())));

        if (of.field()) {
            fieldText(c, j, f, q);
        }
        if (options == null) {
            AcceptFormat standard = AcceptFormat.STANDARD;
            j.ask("plain: STANDARD." + name + "(String)", read, () -> read(() -> of.read(standard, text), of, text, 0));
            j.ask("plain: STANDARD." + tryName + "(String)", quiet,
                    () -> HubJudgement.quiet(() -> of.tryRead(standard, text), of.value(), text));
        }
    }

    /** A field's text: read as given, and written as given, through the library's refusal and a caller's. */
    private static void fieldText(Case c, Judgement j, AcceptFormat f, AcceptFormat q) {
        String text = c.input();
        Map<String, Object> options = c.options();
        Answer string = c.accepted() != null ? Answer.value(text) : HubJudgement.read(c, Kind.SYNTAX);
        Answer quietString = c.accepted() != null ? Answer.value(text) : Answer.nothing();
        Function<Object, Object> same = Function.identity();
        j.ask("read: readString(String)", string, () -> HubJudgement.outcome(() -> f.readString(text), same, text, 0));
        Buffer ranged = Buffer.about(text).get(2);
        j.ask("read: readString(CharBuffer, from, to)", string, () -> HubJudgement.outcome(
                () -> f.readString(ranged.text(), ranged.from(), ranged.to()), same, text, ranged.from()));
        StringBuilder whole = new StringBuilder(text);
        CallerRead byString = new CallerRead(whole, 0, text.length());
        j.ask("caller: readString(StringBuilder)", string, () -> HubJudgement.outcome(() -> HubJudgement.byCaller(
                () -> caller(options, byString, null).readString(whole)), same, text, 0));
        j.ask("quiet: tryReadString(String)", quietString,
                () -> HubJudgement.quiet(() -> q.tryReadString(text), same, text));
        Buffer held = Buffer.about(text).get(1);
        j.ask("quiet: tryReadString(StringBuilder, from, to)", quietString, () -> HubJudgement.quiet(
                () -> q.tryReadString(held.text(), held.from(), held.to()), same, text));
        j.ask("text: write(StringBuilder, String)", string, () -> HubJudgement.write(s -> f.write(s, text), text));
        CallerWrite byText = new CallerWrite(text);
        j.ask("text: caller's write(StringBuilder, String)", string, () -> HubJudgement.write(
                HubJudgement.writingByCaller(s -> caller(options, null, byText).write(s, text)), text));
        j.ask("text: isWritable(CharSequence)", HubJudgement.whether(c.accepted() != null),
                () -> HubJudgement.check(() -> f.isWritable(text)));
    }

    /**
     * Every write of {@code value}, under {@code stage}'s name, through a format of {@code options}, the library's
     * refusal and a caller's, and its check.
     */
    private static void writes(String stage, Of of, Object value, Map<String, Object> options, Answer expected,
                               Judgement j) {
        AcceptFormat f = builder(options).build();
        String type = of.type();
        j.ask(stage + ": write(StringBuilder, " + type + ")", expected,
                () -> HubJudgement.write(s -> of.write(f, s, value), null));
        CallerWrite byValue = new CallerWrite(null);
        j.ask(stage + ": caller's write(StringBuilder, " + type + ")", expected, () -> HubJudgement.write(
                HubJudgement.writingByCaller(s -> of.write(caller(options, null, byValue), s, value)), null));
        j.ask(stage + ": isWritable(" + type + ")", HubJudgement.whether(expected.isValue()),
                () -> HubJudgement.check(() -> of.isWritable(f, value)));
    }

    private static void plainWrites(Of of, Object value, Answer expected, Judgement j) {
        String type = of.type();
        j.ask("plain: STANDARD.write(StringBuilder, " + type + ")", expected,
                () -> HubJudgement.write(s -> of.write(AcceptFormat.STANDARD, s, value), null));
        j.ask("plain: STANDARD.isWritable(" + type + ")", HubJudgement.whether(expected.isValue()),
                () -> HubJudgement.check(() -> of.isWritable(AcceptFormat.STANDARD, value)));
    }

    /**
     * The value read written by every write: its {@code written}, or, of a spelling out of bounds, refused for the
     * length its {@code written} breaks, with the code points of {@code written} as its count, and written where the
     * case sets that bound and the format is made without it.
     */
    private static void written(Case c, Of of, Judgement j) {
        Object value;
        try {
            value = of.read(builder(c.options()).build(), c.input());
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
        j.ask("written: toString", Answer.value(c.written()), () -> Answer.value(value.toString()));
        if (c.options() == null) {
            plainWrites(of, value, expected, j);
            if (of.field()) {
                // The README's lenient reading gives what a strict read gives of a field it accepts.
                j.ask("readme: the lenient reading", Answer.value(c.accepted()),
                        () -> Answer.value(HubJudgement.accept(new Accept(FieldListTest.lenient(c.input())))));
            }
        }
        if (broken != null && c.options() != null && c.options().containsKey(broken)) {
            AcceptFormat f = builder(HubJudgement.without(c.options(), Set.of(broken))).build();
            j.ask("unbounded: write(StringBuilder, " + of.type() + ")", Answer.value(c.written()),
                    () -> HubJudgement.write(s -> of.write(f, s, value), null));
            j.ask("unbounded: isWritable(" + of.type() + ")", HubJudgement.whether(true),
                    () -> HubJudgement.check(() -> of.isWritable(f, value)));
        }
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
        j.ask("value: toString", Answer.value(canonical), () -> Answer.value(made[0].toString()));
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
        j.ask("text: readAccept(String) then toString", expected, () -> canonical(() -> standard.readAccept(text)));
        j.ask("text: readAccept(StringBuilder) then toString", expected,
                () -> canonical(() -> standard.readAccept(new StringBuilder(text))));
        for (Buffer b : Buffer.about(text)) {
            j.ask("text: readAccept" + b.range() + " then toString", expected,
                    () -> canonical(() -> standard.readAccept(b.text(), b.from(), b.to())));
        }
        j.ask("text: write(StringBuilder, Accept)", expected,
                () -> HubJudgement.write(s -> standard.write(s, standard.readAccept(text)), null));
    }

    /** Writes and reads a value again, whatever the length the case read it under. */
    private static final AcceptFormat WIDEST_FORMAT = AcceptFormat.builder().maxLength(8_192).build();

    /** The canonical text of the field read, which reads back to the same ranges, or what else it is besides. */
    private static Answer canonical(Supplier<Accept> read) {
        Accept accept = read.get();
        String text = accept.toString();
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
        j.ask("weight: readAccept(String) then weight", expected,
                () -> Answer.value(Integer.toString(AcceptFormat.STANDARD.readAccept(field).weight(mediaType))));
        for (Buffer b : Buffer.about(field)) {
            j.ask("weight: readAccept" + b.range() + " then weight", expected, () -> Answer.value(Integer.toString(
                    AcceptFormat.STANDARD.readAccept(b.text(), b.from(), b.to()).weight(mediaType))));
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
