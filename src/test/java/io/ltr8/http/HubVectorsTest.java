package io.ltr8.http;

import io.ltr8.http.MediaTypeConstraintException.Constraint;
import io.ltr8.unicode.units.CodePoints;
import io.ltr8.vectors.HubSuite;
import io.ltr8.vectors.HubSuite.Case;
import io.ltr8.vectors.HubSuite.Counts;
import io.ltr8.vectors.HubSuite.Format;
import java.nio.CharBuffer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/**
 * The hub's conformance suite ({@code .suite/cases/}), every case of a media type judged through each entry point of
 * {@link MediaTypeFormat} and {@link HeldMediaTypes}: whole and over a range, through a refusal that throws and one that
 * answers, and the value read held to the case field by field and by its canonical text, which the format's write of it
 * is. A case of the field
 * grammar is judged by {@link FieldGrammarVectors}, and one of {@code Accept} and the list rule by
 * {@link AcceptVectors}.
 */
class HubVectorsTest {

    private static final Set<String> OPTIONS = Set.of("min_length", "max_length", "allow_parameters", "types",
            "suffixes");
    private static final Map<String, Format> FORMATS = formats();


    // Text about a range, so that a refusal's index is seen to count from the start of the caller's buffer.
    private static final String BEFORE = "a/b;";
    private static final String AFTER = ";x";

    /**
     * The media type's two formats, the field grammar's eleven and the five of {@code Accept} and the list rule: a format
     * the suite holds beyond them fails.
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
    private static final Counts COUNTS = new Counts(17452, Map.of("octets", 471));

    @TestFactory
    List<DynamicTest> everyCaseOfTheHubsSuiteHolds() {
        return HubSuite.tests("ltr8-http", FORMATS, LACKS, COUNTS, HubVectorsTest::judge);
    }

    private static List<String> judge(Case c) {
        return switch (c.format()) {
            case "restricted-name" -> name(c);
            case "media-type" -> mediaType(c);
            case "list-elements", "media-range", "accept", "accept-text", "accept-weight" -> AcceptVectors.judge(c);
            default -> FieldGrammarVectors.judge(c);
        };
    }

    private static List<String> name(Case c) {
        boolean expected = (Boolean) c.accepted();
        boolean answered = MediaType.isRestrictedName(c.input());
        return answered == expected ? List.of() : List.of("isRestrictedName answered " + answered);
    }

    private static List<String> mediaType(Case c) {
        MediaTypeFormat.Builder builder = MediaTypeFormat.builder();
        if (c.option("min_length") != null) {
            builder.minLength(HubSuite.integer(c.option("min_length")));
        }
        if (c.option("max_length") != null) {
            builder.maxLength(HubSuite.integer(c.option("max_length")));
        }
        if (c.option("allow_parameters") != null) {
            builder.allowParameters((Boolean) c.option("allow_parameters"));
        }
        if (c.option("types") != null) {
            builder.types(strings(c.option("types")));
        }
        if (c.option("suffixes") != null) {
            builder.suffixes(strings(c.option("suffixes")));
        }
        MediaTypeFormat format;
        try {
            format = builder.build();
        } catch (IllegalArgumentException e) {
            return c.refused() != null && c.refused().options() ? List.of()
                    : List.of("building the format was refused: " + e.getMessage());
        }
        if (c.refused() != null && c.refused().options()) {
            return List.of("the format was built, and the case refuses its options");
        }
        List<String> differences = new ArrayList<>();
        formatted(c, format, builder, differences);
        if (c.options() == null) {
            String text = c.input();
            String buffer = BEFORE + text + AFTER;
            int from = BEFORE.length();
            new Read("HeldMediaTypes.parse", true, () -> HeldMediaTypes.COMMON.parse(text), 0).judge(c, text,
                    differences);
            new Read("HeldMediaTypes.parse(from, to)", true, () -> HeldMediaTypes.COMMON.parse(buffer, from,
                    from + text.length()), from).judge(c, text, differences);
        }
        if (c.accepted() != null) {
            MediaType read = format.readMediaType(c.input());
            if (!read.toString().equals(c.written())) {
                differences.add(HubSuite.differs("toString", c.written(), read.toString()));
            }
        }
        return differences;
    }

    /**
     * The case through a format of its options: each read, whole and over a range, of each kind of sequence, by a
     * refusal that throws and one that answers; the quiet reads; and each write, of the value read, of its parts and
     * of the text, which a refused text is refused by as its read refuses it.
     */
    private static void formatted(Case c, MediaTypeFormat format, MediaTypeFormat.Builder builder,
                                  List<String> differences) {
        String text = c.input();
        String buffer = BEFORE + text + AFTER;
        int from = BEFORE.length();
        int to = from + text.length();
        MediaTypeFormat answering = builder.readRefusal(ANSWERING).build();
        List<Read> reads = new ArrayList<>(List.of(
                new Read("format.readMediaType", true, () -> format.readMediaType(text), 0),
                new Read("format.readMediaType(CharBuffer)", true, () -> format.readMediaType(CharBuffer.wrap(text)), 0),
                new Read("format.readMediaType(from, to)", true, () -> format.readMediaType(buffer, from, to), from),
                new Read("format.readValue(of)", true, () -> format.readValue(text, MediaType::of), 0),
                new Read("format.readValue(StringBuilder, from, to, held)", true,
                        () -> format.readValue(new StringBuilder(buffer), from, to, HeldMediaTypes.COMMON), from),
                new Read("answering.readMediaType", true, () -> answering.readMediaType(text), 0),
                new Read("answering.readMediaType(StringBuilder, from, to)", true,
                        () -> answering.readMediaType(new StringBuilder(buffer), from, to), from)));
        for (Read read : reads) {
            read.judge(c, text, differences);
        }
        boolean accepts = c.accepted() != null;
        quiet("format.tryReadMediaType", format.tryReadMediaType(text), accepts, c, differences);
        quiet("format.tryReadValue(from, to)", format.tryReadValue(buffer, from, to, MediaType::of), accepts, c,
                differences);
        same("format.isValid", format.isValid(text), accepts, differences);
        same("format.isValid(from, to)", format.isValid(new StringBuilder(buffer), from, to), accepts, differences);
        same("format.isWritable(String)", format.isWritable(text), accepts, differences);
        same("format.tryReadString", format.tryReadString(text).equals(accepts ? Optional.of(text) : Optional.empty()),
                true, differences);
        StringBuilder sink = new StringBuilder("x");
        if (accepts) {
            if (!format.readString(buffer, from, to).equals(text)) {
                differences.add("format.readString(from, to) answered other than the text");
            }
            MediaType read = format.readMediaType(text);
            if (!format.isWritable(read)) {
                differences.add("format.isWritable answered false of the value read");
            }
            format.write(sink, read);
            if (!sink.toString().equals("x" + c.written())) {
                differences.add(HubSuite.differs("format.write", c.written(), sink.substring(1)));
            }
            MediaType again = WIDE_FORMAT.tryReadMediaType(sink, 1, sink.length()).orElse(null);
            if (!read.equals(again)) {
                differences.add("format.write wrote a text that reads to " + again);
            }
            sink.setLength(1);
            format.write(sink, text);
            if (!sink.toString().equals("x" + text)) {
                differences.add("format.write(String) wrote other than the text");
            }
            int[] parts = format.readValue(buffer, from, to, (t, f, e, slash, subtypeEnd) -> new int[] {slash,
                    subtypeEnd});
            if (!format.isWritable(buffer, from, to, parts[0], parts[1])) {
                differences.add("format.isWritable answered false of the parts read");
            }
            sink.setLength(1);
            format.write(sink, buffer, from, to, parts[0], parts[1]);
            if (!sink.toString().equals("x" + text)) {
                differences.add("format.write by parts wrote other than the text");
            }
            return;
        }
        Refused written;
        try {
            format.write(sink, text);
            differences.add("format.write(String) wrote a text the case refuses");
            return;
        } catch (MediaTypeSyntaxException e) {
            written = new Refused(e.reason(), e.index(), null);
        } catch (MediaTypeConstraintException e) {
            written = new Refused(null, -1, e.constraint());
        }
        if (!sink.toString().equals("x")) {
            differences.add("format.write(String) appended to the sink where it refused");
        }
        Refused refusedWrite = written;
        new Read("format.write(String)", true, () -> refusedWrite, 0).judge(c, text, differences);
        MediaTypeFormat handing = builder.writeRefusal(HANDING).build();
        try {
            handing.write(sink, text);
            differences.add("format.write(String) wrote a text the case refuses, with the caller's refusal");
        } catch (Handed handed) {
            boolean length = c.refused().constraint() != null && c.refused().constraint().endsWith("_length");
            if (handed.format != handing || (length
                    ? !handed.what.equals(CodePoints.length(text) + "/" + (named(Constraint.MIN_LENGTH,
                    c.refused().constraint()) ? handing.minLength() : handing.maxLength()))
                    : handed.what != text || handed.from != 0 || handed.to != text.length())) {
                differences.add("the write refusal of a String was not handed the text, its range and the format, or"
                        + " of a length the count and the bound");
            }
        }
        if (c.refused().constraint() != null && !c.refused().constraint().endsWith("_length")) {
            MediaType read = MediaTypeFormat.STANDARD.readMediaType(text);
            if (format.isWritable(read)) {
                differences.add("format.isWritable answered true of a media type the case refuses");
            }
            try {
                format.write(sink, read);
                differences.add("format.write wrote a media type the case refuses");
            } catch (MediaTypeConstraintException e) {
                if (!named(e.constraint(), c.refused().constraint()) || !sink.toString().equals("x")) {
                    differences.add("format.write refused " + e.constraint() + ", or appended");
                }
            }
            try {
                handing.write(sink, read);
                differences.add("format.write wrote a media type the case refuses, with the caller's refusal");
            } catch (Handed handed) {
                if (!handed.what.toString().equals(read.toString()) || handed.from != 0
                        || handed.to != read.toString().length() || handed.format != handing) {
                    differences.add("the write refusal of a value was not handed its canonical text and the format");
                }
            }
        }
    }

    /** Reads a canonical text again, whatever the length the case read it under. */
    private static final MediaTypeFormat WIDE_FORMAT = MediaTypeFormat.builder().maxLength(8_192).build();

    /** A refusal the format throws, carrying what the refusal was handed, so that it is held to the case. */
    private static final class Answered extends RuntimeException {
        final Refused refused;

        Answered(Refused refused) {
            super(null, null, false, false);
            this.refused = refused;
        }
    }

    private static final MediaTypeFormat.ReadRefusal ANSWERING = new MediaTypeFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, MediaTypeFormat format,
                MediaTypeSyntaxException.Reason reason, int index) {
            return new Answered(new Refused(reason, index, null));
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, MediaTypeFormat format,
                Constraint constraint, long count, long bound) {
            return new Answered(new Refused(null, -1, constraint));
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, int slash, int subtypeEnd,
                MediaTypeFormat format, Constraint constraint) {
            return new Answered(new Refused(null, -1, constraint));
        }
    };

    /** What a write refusal was handed: the text and its range, or of a length the count and the bound. */
    private static final class Handed extends RuntimeException {
        final Object what;
        final int from;
        final int to;
        final Object format;

        Handed(Object what, int from, int to, Object format) {
            super(null, null, false, false);
            this.what = what;
            this.from = from;
            this.to = to;
            this.format = format;
        }
    }

    private static final MediaTypeFormat.WriteRefusal HANDING = new MediaTypeFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, MediaTypeFormat format,
                MediaTypeSyntaxException.Reason reason, int index) {
            return new Handed(text, from, to, format);
        }

        @Override
        public RuntimeException length(MediaTypeFormat format, Constraint constraint, long count, long bound) {
            return new Handed(count + "/" + bound, -1, -1, format);
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, int slash, int subtypeEnd,
                MediaTypeFormat format, Constraint constraint) {
            return new Handed(text, from, to, format);
        }
    };

    /** What a read refused with: the reason and the index, or the constraint. */
    private record Refused(MediaTypeSyntaxException.Reason reason, int index, Constraint constraint) {
    }

    /**
     * One entry point that says why it refuses, whether it says so by throwing, and where in its sequence the text
     * begins.
     */
    private record Read(String name, boolean throwing, Supplier<Object> call, int offset) {

        void judge(Case c, String text, List<String> differences) {
            Object answered;
            try {
                answered = call.get();
            } catch (RuntimeException e) {
                if (e instanceof Answered answeredRefusal) {
                    answered = answeredRefusal.refused;
                } else if (throwing && e instanceof MediaTypeSyntaxException syntax) {
                    answered = new Refused(syntax.reason(), syntax.index(), null);
                } else if (throwing && e instanceof MediaTypeConstraintException constraint) {
                    answered = new Refused(null, -1, constraint.constraint());
                } else {
                    differences.add(name + " raised " + e + ", expected " + answer(c));
                    return;
                }
            }
            if (answered instanceof Refused refused) {
                refused(refused, c, text, differences);
            } else if (c.accepted() == null) {
                differences.add(name + " accepted " + answered + ", expected " + answer(c));
            } else {
                value(name, (MediaType) answered, c, differences);
            }
        }

        private void refused(Refused refused, Case c, String text, List<String> differences) {
            HubSuite.Refusal expected = c.refused();
            if (refused.constraint() != null) {
                if (expected == null || expected.constraint() == null
                        || !named(refused.constraint(), expected.constraint())) {
                    differences.add(name + " refused the constraint " + refused.constraint() + ", expected "
                            + answer(c));
                }
                return;
            }
            Integer index = refused.index() < 0 ? null : Case.codePoints(text, refused.index() - offset);
            if (expected == null || !refused.reason().name().equals(expected.reason())
                    || !Objects.equals(index, expected.index())) {
                differences.add(name + " refused " + refused.reason() + (index == null ? "" : " at " + index)
                        + ", expected " + answer(c));
            }
        }
    }

    private static void value(String name, MediaType read, Case c, List<String> differences) {
        Map<?, ?> expected = (Map<?, ?>) c.accepted();
        Map<String, Object> actual = new LinkedHashMap<>();
        actual.put("parameters", read.parameters());
        actual.put("subtype", read.subtype());
        read.suffix().ifPresent(suffix -> actual.put("suffix", suffix));
        actual.put("type", read.type());
        if (!actual.equals(expected)) {
            differences.add(HubSuite.differs(name + " read", expected, actual));
        }
    }

    private static String answer(Case c) {
        return c.accepted() != null ? "the media type " + c.written() : HubSuite.expected(c.refused());
    }

    /** Whether the constraint is named as the case's option is, in Java's casing for a constant. */
    private static boolean named(Constraint constraint, String option) {
        return constraint.name().equals(option.toUpperCase(Locale.ROOT));
    }

    private static List<String> strings(Object value) {
        return ((List<?>) value).stream().map(String.class::cast).toList();
    }

    private static void quiet(String name, Optional<MediaType> read, boolean accepts, Case c,
                              List<String> differences) {
        if (read.isPresent() != accepts) {
            differences.add(name + (accepts ? " refused" : " accepted") + ", expected " + answer(c));
        } else if (accepts) {
            value(name, read.get(), c, differences);
        }
    }

    private static void same(String name, boolean answered, boolean expected, List<String> differences) {
        if (answered != expected) {
            differences.add(name + " answered " + answered);
        }
    }
}
