package io.ltr8.http;

import static io.ltr8.http.AllocationProbe.sink;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * What a format's read and write allocate. A read allocates what MediaTypeParseAllocationTest holds, and the
 * check and a refused quiet read nothing; a write into a sink with room allocates nothing for a media type with no
 * parameter and only what walking a map takes for one with some, since its length is counted and not made. The
 * README's table states these figures, and this test holds each as a ceiling.
 */
class FormatParseAllocationTest {

    private static final String HTML = "text/html;charset=utf-8";
    private static final String JSON = "application/json";
    private static final String REFUSED = "text/html;charset";
    private static final String LONG = "a/" + "b".repeat(1_023);
    private static final String FIELD = "text/html, application/xml;q=0.9, */*;q=0.8";
    private static final String FIELD_REFUSED = "text/html, application/xml;q=2";
    private static final MediaTypeFormat JSON_ONLY = MediaTypeFormat.builder().refuseParameters(true)
            .types("application").suffixes("json").build();
    private static final MediaType HTML_VALUE = MediaTypeFormat.STANDARD.readMediaType(HTML);
    private static final MediaType JSON_VALUE = MediaTypeFormat.STANDARD.readMediaType(JSON);
    private static final Accept FIELD_VALUE = AcceptFormat.STANDARD.readAccept(FIELD);
    private static final MediaRange RANGE_VALUE = FIELD_VALUE.ranges().get(1);
    private static final StringBuilder SINK = new StringBuilder(1_024);

    /** A value function that returns the instance it holds, comparing nothing: the cost of the read alone. */
    private static final MediaTypeValue<MediaType> HELD = (text, from, to, slash, subtypeEnd) -> JSON_VALUE;

    /** What a call allocates beyond its value, or refusing without throwing, the figures the README states. */
    private static final long OPTIONAL = 16;
    private static final long SYNTAX_REFUSAL = 2_920;
    /** A refusal under {@code refuseParameters}, for {@code PARAMETER}, whose message is shorter. */
    private static final long PARAMETER_REFUSAL = 2_912;
    private static final long CONSTRAINT_REFUSAL = 2_928;
    private static final long WRITE_REFUSAL = 3_064;
    /**
     * The canonical text a write of a value refused by an option hands its refusal, spelled only then: the builder, its
     * array and the walk that writes the parameters, of {@code text/html;charset=utf-8}.
     */
    private static final long SPELLED = 80;
    /**
     * A range read: the {@code MediaRange}, its {@code MediaType}, and the list of one it is read into, whose array is of
     * one element; a list of sixteen would be 56 bytes more.
     */
    private static final long READ_RANGE = 176;
    /** The same of a range with parameters and a weight, {@code application/xml;q=0.9}. */
    private static final long READ_WEIGHTED_RANGE = 256;
    /** The range of a write by parts that is not all of its text, copied for the refusal: {@code text/html}. */
    private static final long RANGE_COPIED = 56;
    /** The walk of a map of parameters, to count the text and then to write it. */
    private static final long WRITE_PARAMETERS = 88;
    /** Of those, the walk that counts the text, which a judgement of the value makes alone. */
    private static final long COUNT_PARAMETERS = 72;
    /** The walk of the list of ranges, to count the text and then to write it. */
    private static final long WRITE_ACCEPT = 64;
    /** Of those, the walk that counts the text, which a write refused for its length makes alone. */
    private static final long WRITE_ACCEPT_COUNTED = WRITE_ACCEPT / 2;
    /** Where a range's weight stands, held while its parameters are read: one array a range with parameters. */
    private static final long WEIGHT_READ = 24;
    private static final long CHECK_ACCEPT = 2 * WEIGHT_READ;

    @BeforeAll
    static void measurable() {
        assumeTrue(AllocationProbe.supported(), "needs HotSpot's per-thread allocation counter");
    }

    @Test
    void mediaTypeFormat() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("Media type format");
        Runnable html = () -> sink = MediaTypeFormat.STANDARD.readValue(HTML, MediaType::of);
        ledger.noneBeyond("STANDARD.readMediaType \"" + HTML + "\"",
                () -> sink = MediaTypeFormat.STANDARD.readMediaType(HTML), html);
        ledger.none("STANDARD.readValue, a held value", () -> sink = MediaTypeFormat.STANDARD.readValue(JSON, HELD));
        ledger.none("STANDARD.readString of a String", () -> sink = MediaTypeFormat.STANDARD.readString(HTML));
        ledger.atMost("STANDARD.tryReadMediaType, a held value", () -> sink = MediaTypeFormat.STANDARD.tryReadValue(
                JSON, HELD), OPTIONAL);
        ledger.none("STANDARD.isValid", () -> sink = MediaTypeFormat.STANDARD.isValid(HTML));
        ledger.none("STANDARD.isValid refused", () -> sink = MediaTypeFormat.STANDARD.isValid(REFUSED));
        ledger.none("STANDARD.isValid refused for its length", () -> sink = MediaTypeFormat.STANDARD.isValid(LONG));
        ledger.none("STANDARD.tryReadMediaType refused",
                () -> sink = MediaTypeFormat.STANDARD.tryReadMediaType(REFUSED));
        ledger.none("STANDARD.tryReadString refused", () -> sink = MediaTypeFormat.STANDARD.tryReadString(REFUSED));
        ledger.throwsAtMost("STANDARD.readMediaType refused", MediaTypeSyntaxException.class,
                () -> sink = MediaTypeFormat.STANDARD.readMediaType(REFUSED), SYNTAX_REFUSAL);
        ledger.throwsAtMost("no parameters, types(application), suffixes(json) .readMediaType \"" + HTML + "\" refused",
                MediaTypeSyntaxException.class, () -> sink = JSON_ONLY.readMediaType(HTML), PARAMETER_REFUSAL);
        ledger.throwsAtMost("no parameters, types(application), suffixes(json) .readMediaType \"application/xml\" "
                + "refused", MediaTypeConstraintException.class, () -> sink = JSON_ONLY.readMediaType("application/xml"),
                CONSTRAINT_REFUSAL);

        ledger.none("STANDARD.write \"" + JSON + "\"", () -> {
            SINK.setLength(0);
            MediaTypeFormat.STANDARD.write(SINK, JSON_VALUE);
        });
        ledger.none("no parameters, types(application), suffixes(json) .write \"" + JSON + "\"", () -> {
            SINK.setLength(0);
            JSON_ONLY.write(SINK, JSON_VALUE);
        });
        ledger.atMost("STANDARD.write \"" + HTML + "\"", () -> {
            SINK.setLength(0);
            MediaTypeFormat.STANDARD.write(SINK, HTML_VALUE);
        }, WRITE_PARAMETERS);
        ledger.none("STANDARD.write a String", () -> {
            SINK.setLength(0);
            MediaTypeFormat.STANDARD.write(SINK, HTML);
        });
        ledger.none("STANDARD.isWritable \"" + JSON + "\"", () -> sink = MediaTypeFormat.STANDARD.isWritable(JSON_VALUE));
        ledger.throwsAtMost("no parameters, types(application), suffixes(json) .write refused",
                MediaTypeSyntaxException.class, () -> JSON_ONLY.write(SINK, HTML_VALUE), WRITE_REFUSAL);
        // A write refusal is handed the text: through a refusal that answers an exception it holds, a refused write
        // allocates what judging it does, which is what isWritable allocates of the same value, and, where an option
        // refuses a value, the canonical text spelled for the refusal; a length refused is handed none.
        String json = "no parameters, types(application), suffixes(json), a held write refusal: ";
        ledger.atMost("no parameters, types(application), suffixes(json) .isWritable \"" + HTML + "\"",
                () -> sink = JSON_ONLY.isWritable(HTML_VALUE), COUNT_PARAMETERS);
        ledger.throwsAtMost(json + ".write \"" + HTML + "\" refused", Held.class,
                () -> HELD_JSON.write(SINK, HTML_VALUE), COUNT_PARAMETERS + SPELLED);
        ledger.throwsAtMost(json + ".write \"text/html\" refused", Held.class,
                () -> HELD_JSON.write(SINK, "text/html"), 0);
        ledger.throwsAtMost(json + ".write \"" + REFUSED + "\" refused", Held.class,
                () -> HELD_JSON.write(SINK, REFUSED), 0);
        ledger.throwsAtMost(json + ".write a long String refused", Held.class, () -> HELD_JSON.write(SINK, LONG), 0);
        ledger.throwsAtMost(json + ".write by parts refused", Held.class,
                () -> HELD_JSON.write(SINK, "text/html", 0, 9, 4, 9), 0);
        // A range of a larger text is handed as its characters, copied only for the refusal: the String of nine.
        ledger.throwsAtMost(json + ".write by parts of a range refused", Held.class,
                () -> HELD_JSON.write(SINK, "<text/html>", 1, 10, 5, 10), RANGE_COPIED);
        ledger.none(json + ".isWritable by parts", () -> sink = HELD_JSON.isWritable("text/html", 0, 9, 4, 9));
        ledger.none("STANDARD.isWritable a String", () -> sink = MediaTypeFormat.STANDARD.isWritable(HTML));
        ledger.none("STANDARD.isWritable by parts", () -> sink = MediaTypeFormat.STANDARD.isWritable(HTML, 0,
                HTML.length(), 4, 9));
        ledger.throwsAtMost("maxLength(10), a held write refusal: .write \"" + HTML + "\" refused", Held.class,
                () -> HELD_SHORT.write(SINK, HTML_VALUE), COUNT_PARAMETERS);
    }

    /** An exception a refusal holds, with no stack trace: throwing it allocates nothing. */
    private static final class Held extends RuntimeException {
        Held() {
            super(null, null, false, false);
        }
    }

    private static final Held HELD_REFUSED = new Held();

    private static final MediaTypeFormat.WriteRefusal HELD_WRITE = new MediaTypeFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, MediaTypeFormat format,
                MediaTypeSyntaxException.Reason reason, int index) {
            return HELD_REFUSED;
        }

        @Override
        public RuntimeException length(MediaTypeFormat format, MediaTypeConstraintException.Constraint constraint,
                long count, long bound) {
            return HELD_REFUSED;
        }

        @Override
        public RuntimeException constraint(CharSequence text, MediaTypeFormat format,
                MediaTypeConstraintException.Constraint constraint, int slash, int subtypeEnd) {
            return HELD_REFUSED;
        }
    };

    private static final MediaTypeFormat HELD_JSON = MediaTypeFormat.builder().refuseParameters(true)
            .types("application").suffixes("json").writeRefusal(HELD_WRITE).build();
    private static final MediaTypeFormat HELD_SHORT = MediaTypeFormat.builder().maxLength(10).writeRefusal(HELD_WRITE)
            .build();

    private static final AcceptFormat.WriteRefusal HELD_ACCEPT_WRITE = new AcceptFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, AcceptFormat format, AcceptSyntaxException.Reason reason,
                int index) {
            return HELD_REFUSED;
        }

        @Override
        public RuntimeException length(AcceptFormat format, AcceptConstraintException.Constraint constraint, long count,
                long bound) {
            return HELD_REFUSED;
        }
    };

    private static final AcceptFormat HELD_ACCEPT = AcceptFormat.builder().maxLength(10)
            .writeRefusal(HELD_ACCEPT_WRITE).build();

    @Test
    void acceptFormat() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("Accept format");
        ledger.atMost("STANDARD.isValid \"" + FIELD + "\"", () -> sink = AcceptFormat.STANDARD.isValid(FIELD),
                CHECK_ACCEPT);
        ledger.atMost("STANDARD.isValid refused", () -> sink = AcceptFormat.STANDARD.isValid(FIELD_REFUSED), WEIGHT_READ);
        ledger.atMost("STANDARD.isValidMediaRange", () -> sink = AcceptFormat.STANDARD.isValidMediaRange(
                "application/xml;q=0.9"), WEIGHT_READ);
        ledger.atMost("STANDARD.readString of a String", () -> sink = AcceptFormat.STANDARD.readString(FIELD), CHECK_ACCEPT);
        ledger.atMost("STANDARD.readMediaRange \"text/html\"", () -> sink = AcceptFormat.STANDARD.readMediaRange(
                "text/html"), READ_RANGE);
        ledger.atMost("STANDARD.readMediaRange \"application/xml;q=0.9\"", () -> sink = AcceptFormat.STANDARD
                .readMediaRange("application/xml;q=0.9"), READ_WEIGHTED_RANGE);
        ledger.atMost("STANDARD.write \"" + FIELD + "\"", () -> {
            SINK.setLength(0);
            AcceptFormat.STANDARD.write(SINK, FIELD_VALUE);
        }, WRITE_ACCEPT);
        ledger.none("STANDARD.write a range of no parameter", () -> {
            SINK.setLength(0);
            AcceptFormat.STANDARD.write(SINK, RANGE_VALUE);
        });
        ledger.atMost("STANDARD.write a String", () -> {
            SINK.setLength(0);
            AcceptFormat.STANDARD.write(SINK, FIELD);
        }, CHECK_ACCEPT);
        // Refused through a held exception, a write allocates what its count of the text does, and nothing to hand
        // the value or the text to the refusal.
        String held = "maxLength(10), a held write refusal: ";
        ledger.throwsAtMost(held + ".write \"" + FIELD + "\" refused", Held.class,
                () -> HELD_ACCEPT.write(SINK, FIELD_VALUE), WRITE_ACCEPT_COUNTED);
        ledger.throwsAtMost(held + ".write a range refused", Held.class, () -> HELD_ACCEPT.write(SINK, RANGE_VALUE),
                0);
        ledger.throwsAtMost(held + ".write a String refused", Held.class, () -> HELD_ACCEPT.write(SINK, FIELD), 0);
        ledger.throwsAtMost(held + ".write \"a/b;q=2\" refused", Held.class,
                () -> HELD_ACCEPT.write(SINK, "a/b;q=2"), WEIGHT_READ);
        // isWritable judges as the write does, and allocates what the write's count of the text does.
        ledger.atMost("STANDARD.isWritable a String refused", () -> sink = AcceptFormat.STANDARD.isWritable(
                FIELD_REFUSED), WEIGHT_READ);
        ledger.atMost("STANDARD.isWritable \"" + FIELD + "\"", () -> sink = AcceptFormat.STANDARD.isWritable(
                FIELD_VALUE), WRITE_ACCEPT_COUNTED);
        ledger.atMost(held + ".isWritable \"" + FIELD + "\"", () -> sink = HELD_ACCEPT.isWritable(FIELD_VALUE),
                WRITE_ACCEPT_COUNTED);
        ledger.none("STANDARD.isWritable a range", () -> sink = AcceptFormat.STANDARD.isWritable(RANGE_VALUE));
    }
}
