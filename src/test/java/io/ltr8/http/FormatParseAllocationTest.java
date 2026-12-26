package io.ltr8.http;

import static io.ltr8.http.AllocationProbe.sink;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * What a format's read and write allocate. A read allocates what the parser's read of the same text does, and the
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
    private static final MediaTypeFormat JSON_ONLY = MediaTypeFormat.builder().allowParameters(false)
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
    private static final long CONSTRAINT_REFUSAL = 2_920;
    private static final long WRITE_REFUSAL = 2_976;
    /** The walk of a map of parameters, to count the text and then to write it. */
    private static final long WRITE_PARAMETERS = 88;
    /** The walk of the list of ranges, to count the text and then to write it. */
    private static final long WRITE_ACCEPT = 64;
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
        ledger.throwsAtMost("no parameters, types(application), suffixes(json) .readMediaType refused",
                MediaTypeConstraintException.class, () -> sink = JSON_ONLY.readMediaType(HTML), CONSTRAINT_REFUSAL);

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
        ledger.none("STANDARD.violation \"" + JSON + "\"", () -> sink = MediaTypeFormat.STANDARD.violation(JSON_VALUE));
        ledger.throwsAtMost("no parameters, types(application), suffixes(json) .write refused",
                MediaTypeConstraintException.class, () -> JSON_ONLY.write(SINK, HTML_VALUE), WRITE_REFUSAL);
    }

    @Test
    void acceptFormat() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("Accept format");
        ledger.atMost("STANDARD.isValid \"" + FIELD + "\"", () -> sink = AcceptFormat.STANDARD.isValid(FIELD),
                CHECK_ACCEPT);
        ledger.atMost("STANDARD.isValid refused", () -> sink = AcceptFormat.STANDARD.isValid(FIELD_REFUSED), WEIGHT_READ);
        ledger.atMost("STANDARD.isValidMediaRange", () -> sink = AcceptFormat.STANDARD.isValidMediaRange(
                "application/xml;q=0.9"), WEIGHT_READ);
        ledger.atMost("STANDARD.readString of a String", () -> sink = AcceptFormat.STANDARD.readString(FIELD), CHECK_ACCEPT);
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
    }
}
