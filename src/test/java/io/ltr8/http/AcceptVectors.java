package io.ltr8.http;

import io.ltr8.vectors.HubSuite;
import io.ltr8.vectors.HubSuite.Case;
import io.ltr8.vectors.HubSuite.Format;
import java.math.BigInteger;
import java.nio.CharBuffer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The hub's cases of {@code Accept} and of RFC 9110 section 5.6.1's list rule, each judged through every entry point
 * that asks it: the whole text, over a {@code String} and a {@code StringBuilder}, and a range of it inside text chosen
 * so that a read past either end of the range changes the answer, over a {@code String}, a {@code StringBuilder} and a
 * {@code CharBuffer}; and {@code read}, {@code tryRead} and the check alike, of a format of the case's options
 * of each. An index the library answers counts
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
        Format read = new Format(OPTIONS, reasons, OPTIONS, Set.of("max_length")).writingNothing();
        Format answers = new Format(Set.of(), Map.of(), Set.of()).writingNothing();
        Map<String, Format> formats = new LinkedHashMap<>();
        formats.put("list-elements", answers);
        formats.put("media-range", read);
        formats.put("accept", read);
        formats.put("accept-text", answers);
        formats.put("accept-weight", new Format(Set.of(), Map.of(), Set.of()));
        return Map.copyOf(formats);
    }

    /**
     * How many a case asks of a format of its options: {@code readMediaRange} or {@code readAccept} of the two whole
     * and three ranged, {@code tryRead} of the same whole and of three ranged, and the check whole and ranged; and of a
     * field, {@code readString} and the write of the text.
     */
    private static final int FORMAT_RANGE = 11;
    private static final int FORMAT_FIELD = 13;

    /**
     * How many questions a case of each format asks where it sets no option. {@code list-elements}: a walk of the whole
     * text and of a {@code StringBuilder}, and of a range in three sequences. {@code media-range} and {@code accept}:
     * the format's, {@link #FORMAT_RANGE} and {@link #FORMAT_FIELD}. {@code accept-text}: the canonical text of the two
     * whole reads and of three ranged, and the write of the value read. {@code accept-weight}: the weight of the field
     * read whole and of three ranged. A case that asks fewer, or more, fails, so that a format read and not asked is
     * seen.
     */
    static final Map<String, Integer> QUESTIONS = Map.of("list-elements", 5, "media-range", FORMAT_RANGE,
            "accept", FORMAT_FIELD, "accept-text", 6, "accept-weight", 4);

    /**
     * How many a case that sets options asks: the format's questions. A case that refuses its options asks one, the
     * building of the format.
     */
    static final Map<String, Integer> QUESTIONS_UNDER_OPTIONS = Map.of("media-range", FORMAT_RANGE,
            "accept", FORMAT_FIELD);

    /** What a case differs in, and how many questions it asked of the library. */
    private static final class Report extends ArrayList<String> {
        int asked;
    }

    /** The differences between the case and what the library answers, empty where it holds. */
    static List<String> judge(Case c) {
        Report differences = new Report();
        int required;
        switch (c.format()) {
            case "list-elements" -> {
                list(c, differences);
                required = QUESTIONS.get(c.format());
            }
            case "media-range", "accept" -> required = read(c, c.format().equals("accept"), differences);
            case "accept-text" -> {
                text(c, differences);
                required = QUESTIONS.get(c.format());
            }
            case "accept-weight" -> {
                weight(c, differences);
                required = QUESTIONS.get(c.format());
            }
            default -> {
                differences.add("the format " + c.format() + " is no question of Accept");
                return differences;
            }
        }
        if (differences.asked != required) {
            differences.add("the case asked " + differences.asked + " questions of the library, where its format asks "
                    + required);
        }
        return differences;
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

        String range() {
            return "(" + name + ", from, to)";
        }
    }

    // list-elements

    private static void list(Case c, Report differences) {
        String text = c.input();
        walk("listElements", text, text, 0, text.length(), 0, c, differences);
        walk("listElements(StringBuilder)", text, new StringBuilder(text), 0, text.length(), 0, c, differences);
        for (Buffer b : Buffer.about(text, LIST_BEFORE, LIST_AFTER)) {
            walk("listElements" + b.range(), text, b.text(), b.from(), b.to(), b.from(), c, differences);
        }
    }

    /**
     * Walks {@code [from, to)} of {@code sequence} by {@link FieldGrammar#listElementStart} and
     * {@link FieldGrammar#listElementEnd}, as their Javadoc has a caller walk a list, and holds the elements, in code
     * points of the case's text, to the case. A walk that does not move on, or leaves the range, fails.
     */
    private static void walk(String name, String text, CharSequence sequence, int from, int to, int offset, Case c,
                             Report differences) {
        differences.asked++;
        List<Map<String, Object>> elements = new ArrayList<>();
        try {
            for (int start = FieldGrammar.listElementStart(sequence, from, to), end; start < to;
                    start = FieldGrammar.listElementStart(sequence, end, to)) {
                end = FieldGrammar.listElementEnd(sequence, start, to);
                if (start < from || end <= start || end > to) {
                    differences.add(name + " answered the element [" + start + ", " + end + ") of the range [" + from
                            + ", " + to + ")");
                    return;
                }
                Map<String, Object> element = new LinkedHashMap<>();
                element.put("from", position(text, start - offset));
                element.put("to", position(text, end - offset));
                elements.add(element);
            }
        } catch (RuntimeException e) {
            differences.add(name + " raised " + e + ", expected the elements " + HubSuite.describe(c.accepted()));
            return;
        }
        if (!elements.equals(c.accepted())) {
            differences.add(HubSuite.differs(name + " answered", c.accepted(), elements));
        }
    }

    /** The code points before a UTF-16 index, which raises where it is outside the text or inside a character. */
    private static BigInteger position(String text, int index) {
        return BigInteger.valueOf(Case.codePoints(text, index));
    }

    // media-range and accept

    /** Judges a case of {@code media-range} or {@code accept}, answering the number of questions it must ask. */
    private static int read(Case c, boolean field, Report differences) {
        AcceptFormat.Builder builder = AcceptFormat.builder();
        if (c.option("min_length") != null) {
            builder.minLength(HubSuite.integer(c.option("min_length")));
        }
        if (c.option("max_length") != null) {
            builder.maxLength(HubSuite.integer(c.option("max_length")));
        }
        boolean optionsRefused = c.refused() != null && c.refused().options();
        AcceptFormat format;
        try {
            format = builder.build();
        } catch (IllegalArgumentException e) {
            differences.asked++;
            if (!optionsRefused) {
                differences.add("building the format was refused: " + e.getMessage());
            }
            return 1;
        }
        if (optionsRefused) {
            differences.asked++;
            differences.add("the format was built, and the case refuses its options");
            return 1;
        }
        String text = c.input();
        Function<Object, Object> value = field ? AcceptVectors::ranges : AcceptVectors::range;
        formatted(c, format, field, value, differences);
        if (field && c.options() == null && c.accepted() != null) {
            // The README's lenient reading gives what a strict read gives of a field it accepts: a check of the
            // README's example, and no question of the format, so it is not counted.
            List<MediaRange> lenient = FieldListTest.lenient(text);
            if (!ranges(new Accept(lenient)).equals(c.accepted())) {
                differences.add(HubSuite.differs("the README's lenient reading", c.accepted(),
                        ranges(new Accept(lenient))));
            }
        }
        return field ? FORMAT_FIELD : FORMAT_RANGE;
    }

    /** The case through a format of its options, as {@link #FORMAT_RANGE} and {@link #FORMAT_FIELD} count it. */
    private static void formatted(Case c, AcceptFormat format, boolean field, Function<Object, Object> value,
                                  Report differences) {
        String text = c.input();
        String read = field ? "format.readAccept" : "format.readMediaRange";
        raising(read, text, () -> field ? format.readAccept(text) : format.readMediaRange(text), 0, c, value,
                differences);
        raising(read + "(StringBuilder)", text, () -> field ? format.readAccept(new StringBuilder(text))
                : format.readMediaRange(new StringBuilder(text)), 0, c, value, differences);
        for (Buffer b : Buffer.about(text, NAME_CHARACTER, NAME_CHARACTER)) {
            raising(read + b.range(), text, () -> field ? format.readAccept(b.text(), b.from(), b.to())
                    : format.readMediaRange(b.text(), b.from(), b.to()), b.from(), c, value, differences);
        }
        quiet("format.tryRead", field ? format.tryReadAccept(text) : format.tryReadMediaRange(text), c, value,
                differences);
        for (Buffer b : Buffer.about(text, NAME_CHARACTER, NAME_CHARACTER)) {
            quiet("format.tryRead" + b.range(), field ? format.tryReadAccept(b.text(), b.from(), b.to())
                    : format.tryReadMediaRange(b.text(), b.from(), b.to()), c, value, differences);
        }
        boolean accepts = c.accepted() != null;
        same("format.isValid", field ? format.isValid(text) : format.isValidMediaRange(text), accepts, differences);
        Buffer ranged = Buffer.about(text, NAME_CHARACTER, NAME_CHARACTER).get(1);
        same("format.isValid" + ranged.range(), field ? format.isValid(ranged.text(), ranged.from(), ranged.to())
                : format.isValidMediaRange(ranged.text(), ranged.from(), ranged.to()), accepts, differences);
        if (accepts) {
            // The value read is writable by the same format, but where its canonical text is outside the format's
            // bounds, which UNWRITABLE names; and the canonical text reads back to it. No question of the case, so it
            // is not counted.
            Object made = field ? format.readAccept(text) : format.readMediaRange(text);
            long length = made.toString().length();
            boolean writable = length >= format.minLength().orElse(0)
                    && length <= format.maxLength();
            if (writable == UNWRITABLE.contains(c.id())) {
                differences.add("the write rule: the value read is " + (writable ? "" : "not ") + "writable, of "
                        + length + " code points, and UNWRITABLE says otherwise");
            }
            boolean answered = field ? format.isWritable((Accept) made) : format.isWritable((MediaRange) made);
            if (answered != writable) {
                differences.add("format.isWritable answered " + answered + " of the value read");
            }
            AcceptFormat writing = writable ? format : WIDEST_FORMAT;
            StringBuilder sink = new StringBuilder();
            Object again;
            if (field) {
                writing.write(sink, (Accept) made);
                again = writing.readAccept(sink).equals(made);
            } else {
                writing.write(sink, (MediaRange) made);
                again = writing.readMediaRange(sink).equals(made);
            }
            if (!Boolean.TRUE.equals(again)) {
                differences.add("the format's write of the value read wrote " + sink + ", which reads to another");
            }
        }
        if (!field) {
            return;
        }
        raising("format.readString", text, () -> {
            String string = format.readString(text);
            return string.equals(text) ? format.readAccept(text) : "the text " + string;
        }, 0, c, value, differences);
        StringBuilder sink = new StringBuilder("x");
        raising("format.write(String)", text, () -> {
            format.write(sink, text);
            return sink.toString().equals("x" + text) ? format.readAccept(text) : "the text " + sink;
        }, 0, c, value, differences);
        if (!accepts && !sink.toString().equals("x")) {
            differences.add("format.write(String) appended to the sink where it refused");
        }
        if (!accepts) {
            // The caller's write refusal is handed the text and its range: no question of the case, not counted.
            AcceptFormat.Builder same = AcceptFormat.builder().writeRefusal(HANDING);
            format.minLength().ifPresent(same::minLength);
            same.maxLength(format.maxLength());
            AcceptFormat handing = same.build();
            try {
                handing.write(sink, text);
                differences.add("format.write(String) wrote a text the case refuses, with the caller's refusal");
            } catch (Handed handed) {
                if (handed.text != text || handed.from != 0 || handed.to != text.length() || handed.format != handing) {
                    differences.add("the write refusal of a String was not handed the text, its range and the format");
                }
            }
        }
    }

    /** What a write refusal was handed: the text and its range, or the value with no range. */
    private static final class Handed extends RuntimeException {
        final Object text;
        final int from;
        final int to;
        final Object format;

        Handed(Object text, int from, int to, Object format) {
            super(null, null, false, false);
            this.text = text;
            this.from = from;
            this.to = to;
            this.format = format;
        }
    }

    private static final AcceptFormat.WriteRefusal HANDING = new AcceptFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, AcceptFormat format,
                AcceptSyntaxException.Reason reason, int index) {
            return new Handed(text, from, to, format);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, AcceptFormat format,
                AcceptConstraintException.Constraint constraint, long bound) {
            return new Handed(text, from, to, format);
        }

        @Override
        public RuntimeException length(Accept accept, AcceptFormat format,
                AcceptConstraintException.Constraint constraint, long bound) {
            return new Handed(accept, -1, -1, format);
        }

        @Override
        public RuntimeException length(MediaRange range, AcceptFormat format,
                AcceptConstraintException.Constraint constraint, long bound) {
            return new Handed(range, -1, -1, format);
        }
    };

    /** Writes and reads a value again, whatever the length the case read it under. */
    private static final AcceptFormat WIDEST_FORMAT = AcceptFormat.builder().maxLength(8_192).build();

    /**
     * The cases whose value read the same format's write refuses, against the write rule: the canonical text joins the
     * ranges with {@code ", "}, so a field of ranges joined by a bare comma can be read at the format's maximum and
     * written past it. Each is a counter-example the pass reports, held here so that a change to it is seen.
     */
    static final Set<String> UNWRITABLE = Set.of("choice-accept-length.default.9");

    private static void raising(String name, String text, Supplier<Object> call, int offset, Case c,
                                Function<Object, Object> value, Report differences) {
        differences.asked++;
        Object read;
        try {
            read = call.get();
        } catch (AcceptSyntaxException e) {
            Integer index = codePoints(text, e.index() - offset);
            HubSuite.Refusal expected = c.refused();
            if (expected == null || !e.reason().name().equals(expected.reason())
                    || !Objects.equals(index, expected.index())) {
                differences.add(name + " refused " + e.reason() + " at " + (index == null ? "the UTF-16 index "
                        + e.index() : index) + ", expected " + answer(c));
            }
            return;
        } catch (AcceptConstraintException e) {
            HubSuite.Refusal expected = c.refused();
            if (expected == null || expected.constraint() == null
                    || !e.constraint().name().equals(expected.constraint().toUpperCase(Locale.ROOT))) {
                differences.add(name + " refused the constraint " + e.constraint() + ", expected " + answer(c));
            }
            return;
        } catch (RuntimeException e) {
            differences.add(name + " raised " + e + ", expected " + answer(c));
            return;
        }
        if (c.accepted() == null) {
            differences.add(name + " accepted " + read + ", expected " + answer(c));
        } else if (!value.apply(read).equals(c.accepted())) {
            differences.add(HubSuite.differs(name + " read", c.accepted(), value.apply(read)));
        }
    }

    private static void quiet(String name, Optional<?> read, Case c, Function<Object, Object> value,
                              Report differences) {
        differences.asked++;
        boolean accepts = c.accepted() != null;
        if (read.isPresent() != accepts) {
            differences.add(name + (accepts ? " answered empty" : " answered " + read.get()) + ", expected "
                    + answer(c));
        } else if (accepts && !value.apply(read.get()).equals(c.accepted())) {
            differences.add(HubSuite.differs(name + " read", c.accepted(), value.apply(read.get())));
        }
    }

    /** A range as a case holds it: its type, subtype, parameters and weight in thousandths. */
    private static Object range(Object read) {
        MediaRange range = (MediaRange) read;
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("parameters", range.parameters());
        value.put("subtype", range.subtype());
        value.put("type", range.type());
        value.put("weight", BigInteger.valueOf(range.weight()));
        return value;
    }

    /** A field as a case holds it: its ranges in order. */
    private static Object ranges(Object read) {
        return ((Accept) read).ranges().stream().map(AcceptVectors::range).toList();
    }

    // accept-text

    private static void text(Case c, Report differences) {
        String text = c.input();
        written("Accept.parse", () -> AcceptFormat.STANDARD.readAccept(text), c, differences);
        written("STANDARD.readAccept(StringBuilder)", () -> AcceptFormat.STANDARD.readAccept(new StringBuilder(text)), c,
                differences);
        for (Buffer b : Buffer.about(text, NAME_CHARACTER, NAME_CHARACTER)) {
            written("STANDARD.readAccept" + b.range(), () -> AcceptFormat.STANDARD.readAccept(b.text(), b.from(), b.to()), c,
                    differences);
        }
        differences.asked++;
        StringBuilder sink = new StringBuilder("x");
        try {
            AcceptFormat.STANDARD.write(sink, AcceptFormat.STANDARD.readAccept(text));
        } catch (RuntimeException e) {
            differences.add("format.write of the value read raised " + e);
            return;
        }
        if (!sink.substring(1).equals(c.accepted())) {
            differences.add(HubSuite.differs("format.write", c.accepted(), sink.substring(1)));
        }
    }

    private static void written(String name, Supplier<Accept> call, Case c, Report differences) {
        differences.asked++;
        Accept read;
        try {
            read = call.get();
        } catch (RuntimeException e) {
            differences.add(name + " raised " + e + ", expected the text " + HubSuite.describe(c.accepted()));
            return;
        }
        String text = read.toString();
        if (!text.equals(c.accepted())) {
            differences.add(HubSuite.differs(name + " then toString", c.accepted(), text));
        } else if (!read.equals(WIDEST_FORMAT.tryReadAccept(text).orElse(null))) {
            differences.add(name + " then toString wrote a text that does not read back to the same ranges");
        }
    }

    // accept-weight

    private static void weight(Case c, Report differences) {
        Map<?, ?> value = (Map<?, ?>) c.value();
        String field = (String) value.get("accept");
        String type = (String) value.get("media_type");
        if (field == null || type == null || value.size() != 2) {
            differences.add("the value is no object of accept and media_type alone");
            return;
        }
        MediaType mediaType;
        try {
            mediaType = MediaTypeFormat.STANDARD.readMediaType(type);
        } catch (RuntimeException e) {
            differences.add("MediaType.parse of the media type raised " + e);
            return;
        }
        weighed("Accept.parse", () -> AcceptFormat.STANDARD.readAccept(field), mediaType, c, differences);
        for (Buffer b : Buffer.about(field, NAME_CHARACTER, NAME_CHARACTER)) {
            weighed("STANDARD.readAccept" + b.range(), () -> AcceptFormat.STANDARD.readAccept(b.text(), b.from(), b.to()),
                    mediaType,
                    c, differences);
        }
    }

    private static void weighed(String name, Supplier<Accept> call, MediaType mediaType, Case c, Report differences) {
        differences.asked++;
        String written;
        try {
            written = Integer.toString(call.get().weight(mediaType));
        } catch (RuntimeException e) {
            differences.add(name + " then weight raised " + e + ", expected " + HubSuite.describe(c.written()));
            return;
        }
        if (!written.equals(c.written())) {
            differences.add(HubSuite.differs(name + " then weight", c.written(), written));
        }
    }

    // shared

    /** The code points before the UTF-16 index, or null where it is outside the text or inside a character. */
    private static Integer codePoints(String text, int index) {
        try {
            return Case.codePoints(text, index);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String answer(Case c) {
        return c.refused() != null ? HubSuite.expected(c.refused()) : "the value " + HubSuite.describe(c.accepted());
    }

    private static void same(String name, boolean answered, boolean expected, Report differences) {
        differences.asked++;
        if (answered != expected) {
            differences.add(name + " answered " + answered);
        }
    }
}
