package io.ltr8.http;

import static io.ltr8.http.AllocationProbe.sink;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * What a parse of a media type allocates: on success, beyond the value it returns; on a refusal, by the throwing
 * form and by the forms that do not throw. The README's table states these figures, and this test holds each as a
 * ceiling.
 *
 * <p>The text is read in place, so a {@code String}, another {@link CharSequence} and a range of a larger buffer cost
 * the same, and each is measured.
 */
class MediaTypeParseAllocationTest {

    /** A media type's value as the parse builds it: its constructor is private, so it is reached by a handle. */
    private static final MethodHandle MEDIA_TYPE;

    static {
        try {
            MEDIA_TYPE = MethodHandles.privateLookupIn(MediaType.class, MethodHandles.lookup()).findConstructor(
                    MediaType.class, MethodType.methodType(void.class, String.class, String.class, Map.class));
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static final String HTML = "text/html;charset=utf-8";
    private static final StringBuilder HTML_BUILDER = new StringBuilder(HTML);
    private static final String HTML_SPELLED = "Text/HTML; Charset=\"UTF-8\"";
    private static final String LIST = " , text/html;x=\"a,b\" , */*";
    private static final String HTML_QUOTED = "text/html;charset=\"utf-8\"";
    private static final String JSON = "application/json";
    private static final String REFUSED = "text/html;charset";
    private static final MediaTypeParser.Builder<MediaType> JSON_ONLY_OPTIONS = MediaType.parser()
            .allowParameters(false).types("application").suffixes("json");
    private static final MediaTypeParser<MediaType> JSON_ONLY = JSON_ONLY_OPTIONS.build();
    private static final String LD_JSON = "application/ld+json";
    private static final String HAL_JSON = "application/hal+json";
    private static final String HAL_JSON_IN_BUFFER = "type=" + HAL_JSON + ";";
    private static final String XML = "application/xml";
    private static final String TWO = "text/plain;a=1;b=2";
    private static final String REPEATED = "text/plain;a=1;A=2";

    private static final String LD_JSON_IN_BUFFER = "type=" + LD_JSON + ";";
    private static final int FROM = LD_JSON_IN_BUFFER.indexOf('=') + 1;
    private static final int TO = LD_JSON_IN_BUFFER.length() - 1;
    private static final StringBuilder LD_JSON_BUILDER = new StringBuilder(LD_JSON);
    private static final String REFUSED_IN_BUFFER = "type=" + REFUSED + ",";
    private static final int REFUSED_TO = REFUSED_IN_BUFFER.length() - 1;
    private static final String LONG = "a/" + "b".repeat(1_023);
    private static final StringBuilder REFUSED_BUILDER = new StringBuilder(REFUSED);
    private static final String XML_IN_BUFFER = "type=" + XML + ";";
    private static final int XML_TO = XML_IN_BUFFER.length() - 1;
    private static final StringBuilder XML_BUILDER = new StringBuilder(XML);

    /** A thrown refusal, the figures the README states. */
    private static final long SYNTAX_REFUSAL = 2_920;
    private static final long CONSTRAINT_REFUSAL = 2_920;
    private static final long LENGTH_REFUSAL = 2_896;
    /** What a call allocates beyond its value, or refusing without throwing, the figures the README states. */
    private static final long OPTIONAL = 16;
    private static final long FOLDED = 144;
    private static final long NAMES_READ = 304;
    private static final long NAMES_READ_REPEATED = 320;

    private static final MediaType LD_JSON_HELD = MediaType.parse(LD_JSON);
    /** A value function that returns the instance it holds for the one media type it knows, compared in place. */
    private static final MediaTypeValue<MediaType> HELD = (text, from, to, slash, subtypeEnd) ->
            subtypeEnd == to && isLdJson(text, from, to) ? LD_JSON_HELD
                    : MediaType.of(text, from, to, slash, subtypeEnd);
    /** A refusal function that answers every refusal with a sentinel it holds. */
    private static final MediaTypeRefusal<MediaType> SENTINEL = new MediaTypeRefusal<>() {
        @Override
        public MediaType syntax(CharSequence text, int from, int to, MediaTypeSyntaxException.Reason reason,
                int index) {
            return LD_JSON_HELD;
        }

        @Override
        public MediaType length(CharSequence text, int from, int to, MediaTypeConstraintException.Constraint constraint,
                int bound) {
            return LD_JSON_HELD;
        }

        @Override
        public MediaType constraint(CharSequence text, int from, int to,
                MediaTypeConstraintException.Constraint constraint, int slash, int subtypeEnd) {
            return LD_JSON_HELD;
        }
    };
    private static final MediaTypeParser<MediaType> THROWING_JSON = JSON_ONLY_OPTIONS.reading(MediaType::of,
            MediaTypeRefusal.throwing()).build();
    private static final MediaTypeParser<MediaType> HELD_JSON = JSON_ONLY_OPTIONS.reading(HELD, SENTINEL).build();
    private static final MediaTypeParser<MediaType> HELD_ANY = MediaType.parser().reading(HELD, SENTINEL).build();

    @BeforeAll
    static void measurable() {
        assumeTrue(AllocationProbe.supported(), "needs HotSpot's per-thread allocation counter");
    }

    @BeforeAll
    static void eachValueIsBuiltAsTheParseBuildsIt() {
        assertEquals(MediaType.parse(HTML), html());
        assertEquals(MediaType.parse(HTML_QUOTED), html());
        assertEquals(MediaType.parse(JSON), json());
        assertEquals(MediaType.parse(LD_JSON), ldJson());
        assertEquals(MediaType.parse(LATIN1), latin1());
    }

    private static MediaType mediaType(String type, String subtype, Map<String, String> parameters) {
        try {
            return (MediaType) MEDIA_TYPE.invokeExact(type, subtype, parameters);
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    /** {@code text/html;charset=utf-8}, from the substrings the parse takes and the name it holds. */
    private static MediaType html() {
        Map<String, String> parameters = new TreeMap<>();
        parameters.put("charset", HTML.substring(18));
        return mediaType(HTML.substring(0, 4), HTML.substring(5, 9), parameters);
    }

    private static MediaType json() {
        return mediaType(JSON.substring(0, 11), JSON.substring(12), Map.of());
    }

    private static MediaType ldJson() {
        return mediaType(LD_JSON.substring(0, 11), LD_JSON.substring(12), Map.of());
    }

    private static boolean isLdJson(CharSequence text, int from, int to) {
        if (to - from != LD_JSON.length()) {
            return false;
        }
        for (int i = from; i < to; i++) {
            if (Character.toLowerCase(text.charAt(i)) != LD_JSON.charAt(i - from)) {
                return false;
            }
        }
        return true;
    }

    @Test
    void mediaType() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("Media type");
        Runnable html = () -> sink = html();
        ledger.noneBeyond("MediaType.parse \"" + HTML + "\"", () -> sink = MediaType.parse(HTML), html);
        ledger.noneBeyond("MediaType.parse StringBuilder", () -> sink = MediaType.parse(HTML_BUILDER), html);
        ledger.noneBeyond("MediaType.parse \"" + HTML_QUOTED + "\"", () -> sink = MediaType.parse(HTML_QUOTED), html);
        ledger.beyondAtMost("MediaType.parse \"" + HTML_SPELLED + "\"", () -> sink = MediaType.parse(HTML_SPELLED), html,
                FOLDED);
        ledger.noneBeyond("MediaType.parse \"" + JSON + "\"", () -> sink = MediaType.parse(JSON),
                () -> sink = json());
        ledger.throwsAtMost("MediaType.parse refused \"" + REFUSED + "\"", MediaTypeSyntaxException.class,
                () -> sink = MediaType.parse(REFUSED), SYNTAX_REFUSAL);
        ledger.beyondAtMost("MediaType.tryParse", () -> sink = MediaType.tryParse(HTML), html, OPTIONAL);
        ledger.none("MediaType.isValid", () -> sink = MediaType.isValid(HTML));
        ledger.none("MediaType.tryParse refused", () -> sink = MediaType.tryParse(REFUSED));
        ledger.none("MediaType.isValid refused", () -> sink = MediaType.isValid(REFUSED));
        ledger.throwsAtMost("MediaType.parse refused for its length", MediaTypeConstraintException.class,
                () -> sink = MediaType.parse(LONG), LENGTH_REFUSAL);
        ledger.none("MediaType.tryParse refused for its length", () -> sink = MediaType.tryParse(LONG));
        ledger.none("MediaType.isValid refused for its length", () -> sink = MediaType.isValid(LONG));
        ledger.atMost("MediaType.isValid \"" + TWO + "\"", () -> sink = MediaType.isValid(TWO), NAMES_READ);
        ledger.atMost("MediaType.isValid refused \"" + REPEATED + "\"", () -> sink = MediaType.isValid(REPEATED),
                NAMES_READ_REPEATED);

        ledger.noneBeyond("MediaTypeParser.ANY.parse", () -> sink = MediaTypeParser.ANY.parse(HTML), html);
        ledger.beyondAtMost("MediaTypeParser.ANY.tryParse", () -> sink = MediaTypeParser.ANY.tryParse(HTML), html, OPTIONAL);
        ledger.none("MediaTypeParser.ANY.isValid", () -> sink = MediaTypeParser.ANY.isValid(HTML));
        ledger.throwsAtMost("MediaTypeParser.ANY.parse refused", MediaTypeSyntaxException.class,
                () -> sink = MediaTypeParser.ANY.parse(REFUSED), SYNTAX_REFUSAL);
        ledger.none("MediaTypeParser.ANY.tryParse refused", () -> sink = MediaTypeParser.ANY.tryParse(REFUSED));
        ledger.none("MediaTypeParser.ANY.isValid refused", () -> sink = MediaTypeParser.ANY.isValid(REFUSED));

        Runnable ldJson = () -> sink = ldJson();
        String configured = "no parameters, types(application), suffixes(json)";
        ledger.noneBeyond(configured + " .parse \"" + LD_JSON + "\"", () -> sink = JSON_ONLY.parse(LD_JSON), ldJson);
        ledger.beyondAtMost(configured + " .tryParse", () -> sink = JSON_ONLY.tryParse(LD_JSON), ldJson, OPTIONAL);
        ledger.none(configured + " .isValid", () -> sink = JSON_ONLY.isValid(LD_JSON));
        ledger.throwsAtMost(configured + " .parse refused \"" + REFUSED + "\"", MediaTypeSyntaxException.class,
                () -> sink = JSON_ONLY.parse(REFUSED), SYNTAX_REFUSAL);
        ledger.none(configured + " .tryParse refused", () -> sink = JSON_ONLY.tryParse(REFUSED));
        ledger.none(configured + " .isValid refused", () -> sink = JSON_ONLY.isValid(REFUSED));
        ledger.throwsAtMost(configured + " .parse refused \"" + XML + "\"", MediaTypeConstraintException.class,
                () -> sink = JSON_ONLY.parse(XML), CONSTRAINT_REFUSAL);
        ledger.none(configured + " .tryParse refused \"" + XML + "\"", () -> sink = JSON_ONLY.tryParse(XML));
        ledger.none(configured + " .isValid refused \"" + XML + "\"", () -> sink = JSON_ONLY.isValid(XML));
    }

    /**
     * A parser built with the caller's functions, whole, ranged and over a {@code StringBuilder}: with
     * {@code MediaType::of}, the media type and nothing else; with functions that return an instance they hold,
     * nothing on success and nothing on either refusal, {@code tryParse} its {@code Optional} alone; with
     * {@link MediaTypeRefusal#throwing()}, what {@code parse} costs. The functions are bound once, so no call captures
     * them.
     */
    @Test
    void callerFunctions() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("Media type, the caller's functions");
        Runnable ldJson = () -> sink = ldJson();
        String ofThrowing = "the configured parser, reading(MediaType::of, throwing())";
        String held = "the configured parser, reading(a held value, a held sentinel)";
        String any = "reading(a held value, a held sentinel)";

        ledger.noneBeyond(ofThrowing + " .parse", () -> sink = THROWING_JSON.parse(LD_JSON), ldJson);
        ledger.noneBeyond(ofThrowing + " .parse ranged", () -> sink = THROWING_JSON.parse(LD_JSON_IN_BUFFER, FROM, TO),
                ldJson);
        ledger.noneBeyond(ofThrowing + " .parse StringBuilder", () -> sink = THROWING_JSON.parse(LD_JSON_BUILDER),
                ldJson);

        ledger.none(held + " .parse", () -> sink = HELD_JSON.parse(LD_JSON));
        ledger.none(held + " .parse ranged", () -> sink = HELD_JSON.parse(LD_JSON_IN_BUFFER, FROM, TO));
        ledger.none(held + " .parse StringBuilder", () -> sink = HELD_JSON.parse(LD_JSON_BUILDER));
        ledger.atMost(held + " .tryParse", () -> sink = HELD_JSON.tryParse(LD_JSON), OPTIONAL);

        ledger.none(any + " .parse refused", () -> sink = HELD_ANY.parse(REFUSED));
        ledger.none(any + " .parse refused for its length", () -> sink = HELD_ANY.parse(LONG));
        ledger.none(held + " .parse refused", () -> sink = HELD_JSON.parse(REFUSED));
        ledger.none(held + " .parse ranged refused", () -> sink = HELD_JSON.parse(REFUSED_IN_BUFFER, FROM, REFUSED_TO));
        ledger.none(held + " .parse StringBuilder refused", () -> sink = HELD_JSON.parse(REFUSED_BUILDER));
        ledger.none(held + " .tryParse refused", () -> sink = HELD_JSON.tryParse(REFUSED));

        ledger.none(held + " .parse constraint refused", () -> sink = HELD_JSON.parse(XML));
        ledger.none(held + " .parse ranged constraint refused", () -> sink = HELD_JSON.parse(XML_IN_BUFFER, FROM, XML_TO));
        ledger.none(held + " .parse StringBuilder constraint refused", () -> sink = HELD_JSON.parse(XML_BUILDER));
        ledger.none(held + " .tryParse constraint refused", () -> sink = HELD_JSON.tryParse(XML));
        ledger.atMost(any + " .parse refused \"" + REPEATED + "\"", () -> sink = HELD_ANY.parse(REPEATED),
                NAMES_READ_REPEATED);

        ledger.throwsAtMost(ofThrowing + " .parse refused", MediaTypeSyntaxException.class,
                () -> sink = THROWING_JSON.parse(REFUSED), SYNTAX_REFUSAL);
        ledger.throwsAtMost(ofThrowing + " .parse constraint refused", MediaTypeConstraintException.class,
                () -> sink = THROWING_JSON.parse(XML), CONSTRAINT_REFUSAL);
    }

    private static final String JSON_IN_BUFFER = "type=" + JSON + ";";
    private static final int JSON_TO = JSON_IN_BUFFER.length() - 1;
    private static final StringBuilder JSON_BUILDER = new StringBuilder(JSON);
    private static final String PROBLEM = "Application/Problem+JSON";
    private static final String LATIN1 = "text/html;charset=iso-8859-1";
    private static final HeldMediaTypes BOUNDARY = HeldMediaTypes.holding(MediaType.parse(
            "multipart/form-data;boundary=AbC"));
    private static final MediaTypeParser<MediaType> COMMON_ANY = MediaType.parser().reading(HeldMediaTypes.COMMON,
            MediaTypeRefusal.throwing()).build();
    private static final MediaTypeParser<MediaType> COMMON_JSON = JSON_ONLY_OPTIONS.reading(HeldMediaTypes.COMMON,
            MediaTypeRefusal.throwing()).build();

    /** {@code text/html;charset=iso-8859-1}, from the substrings the parse takes and the name it holds. */
    private static MediaType latin1() {
        Map<String, String> parameters = new TreeMap<>();
        parameters.put("charset", LATIN1.substring(18));
        return mediaType(LATIN1.substring(0, 4), LATIN1.substring(5, 9), parameters);
    }

    /**
     * {@link HeldMediaTypes}: a text equal to a media type held allocates nothing, in any spelling and through any
     * form; one equal to none allocates the value {@code parse} builds and nothing else.
     */
    @Test
    void heldMediaTypes() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("Media type, held");
        HeldMediaTypes common = HeldMediaTypes.COMMON;

        ledger.none("COMMON.parse \"" + JSON + "\"", () -> sink = common.parse(JSON));
        ledger.none("COMMON.parse \"" + PROBLEM + "\"", () -> sink = common.parse(PROBLEM));
        ledger.none("COMMON.parse \"" + HTML_SPELLED + "\"", () -> sink = common.parse(HTML_SPELLED));
        ledger.none("COMMON.parse ranged", () -> sink = common.parse(JSON_IN_BUFFER, FROM, JSON_TO));
        ledger.none("COMMON.parse StringBuilder", () -> sink = common.parse(JSON_BUILDER));
        ledger.none("reading(COMMON, throwing()) .parse", () -> sink = COMMON_ANY.parse(HTML_SPELLED));
        ledger.none("reading(COMMON, throwing()) .parse ranged",
                () -> sink = COMMON_ANY.parse(JSON_IN_BUFFER, FROM, JSON_TO));
        ledger.none("reading(COMMON, throwing()) .parse StringBuilder", () -> sink = COMMON_ANY.parse(JSON_BUILDER));
        ledger.none("no parameters, types(application), suffixes(json), reading(COMMON, throwing()) .parse \""
                + PROBLEM + "\"", () -> sink = COMMON_JSON.parse(PROBLEM));
        ledger.none("holding(multipart/form-data;boundary=AbC).parse",
                () -> sink = BOUNDARY.parse("multipart/form-data; Boundary=\"AbC\""));

        Runnable halJson = () -> sink = mediaType(HAL_JSON.substring(0, 11), HAL_JSON.substring(12), Map.of());
        ledger.noneBeyond("COMMON.parse \"" + HAL_JSON + "\", held by none", () -> sink = common.parse(HAL_JSON),
                halJson);
        ledger.noneBeyond("COMMON.parse ranged \"" + HAL_JSON + "\", held by none",
                () -> sink = common.parse(HAL_JSON_IN_BUFFER, FROM, HAL_JSON_IN_BUFFER.length() - 1), halJson);
        ledger.noneBeyond("COMMON.parse \"" + LATIN1 + "\", held by none", () -> sink = common.parse(LATIN1),
                () -> sink = latin1());
        ledger.noneBeyond("reading(COMMON, throwing()) .parse \"" + HAL_JSON + "\", held by none",
                () -> sink = COMMON_ANY.parse(HAL_JSON), halJson);
        ledger.throwsAtMost("COMMON.parse refused \"" + REFUSED + "\"", MediaTypeSyntaxException.class,
                () -> sink = common.parse(REFUSED), SYNTAX_REFUSAL);
    }

    private static final String QUOTED = "\"utf-8\"";
    private static final String QUOTED_IN_BUFFER = "charset=" + QUOTED + ";";
    private static final String ESCAPED = "\"a\\\"b\"";
    private static final StringBuilder QUOTED_BUILDER = new StringBuilder(QUOTED);
    private static final String UNCLOSED = "\"utf-8";
    private static final String FIELD_VALUE = "max-age=0, no-cache";
    private static final String FIELD_VALUE_IN_BUFFER = "Cache-Control: " + FIELD_VALUE + "\r\n";
    private static final StringBuilder FIELD_VALUE_BUILDER = new StringBuilder(FIELD_VALUE);
    private static final String TOKEN = "no-cache";
    private static final String NOT_A_FIELD_VALUE = "max-age=0,\r\n no-cache";
    /** A field grammar's thrown refusal, the figures the README states: their messages differ in length. */
    private static final long QUOTED_REFUSAL = 2_904;
    private static final long FIELD_VALUE_REFUSAL = 2_920;
    /** What a quoted string with a {@code quoted-pair} allocates beyond its value: the array it is built in. */
    private static final long UNQUOTED = 24;

    /**
     * {@link FieldGrammar}: a question that answers a {@code boolean} allocates nothing, whole, ranged and over a
     * {@code StringBuilder}, nor does a form that answers empty; a read allocates its value, whole, ranged and over a
     * {@code StringBuilder}, a quoted string with a {@code quoted-pair} the array it builds it in besides.
     */
    @Test
    void fieldGrammar() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("Field grammar");
        int valueFrom = FIELD_VALUE_IN_BUFFER.indexOf(' ') + 1;
        int valueTo = valueFrom + FIELD_VALUE.length();
        ledger.none("FieldGrammar.isToken", () -> sink = FieldGrammar.isToken(JSON));
        ledger.none("FieldGrammar.isToken ranged", () -> sink = FieldGrammar.isToken(JSON_IN_BUFFER, 0, 4));
        ledger.none("FieldGrammar.isFieldName StringBuilder", () -> sink = FieldGrammar.isFieldName(JSON_BUILDER));
        ledger.none("FieldGrammar.isTchar", () -> sink = FieldGrammar.isTchar('~'));
        ledger.none("FieldGrammar.tokenEnd", () -> sink = FieldGrammar.tokenEnd(HTML, 10, HTML.length()));
        ledger.none("FieldGrammar.tokenStart", () -> sink = FieldGrammar.tokenStart(HTML, 0, 17));
        ledger.none("FieldGrammar.isOwsChar", () -> sink = FieldGrammar.isOwsChar('\t'));
        ledger.none("FieldGrammar.owsEnd", () -> sink = FieldGrammar.owsEnd(HTML_SPELLED, 10, HTML_SPELLED.length()));
        ledger.none("FieldGrammar.owsStart", () -> sink = FieldGrammar.owsStart(HTML_SPELLED, 0, 11));
        ledger.none("FieldGrammar.listElementStart", () -> sink = FieldGrammar.listElementStart(LIST, 0, LIST.length()));
        ledger.none("FieldGrammar.listElementEnd", () -> sink = FieldGrammar.listElementEnd(LIST, 3, LIST.length()));
        ledger.none("FieldGrammar.isQuotedString", () -> sink = FieldGrammar.isQuotedString(QUOTED));
        ledger.none("FieldGrammar.isQuotedString ranged",
                () -> sink = FieldGrammar.isQuotedString(QUOTED_IN_BUFFER, 8, 8 + QUOTED.length()));
        ledger.none("FieldGrammar.isQuotedString refused", () -> sink = FieldGrammar.isQuotedString(UNCLOSED));
        ledger.none("FieldGrammar.tryParseQuotedString refused",
                () -> sink = FieldGrammar.tryParseQuotedString(UNCLOSED));
        ledger.none("FieldGrammar.isFieldValue", () -> sink = FieldGrammar.isFieldValue(FIELD_VALUE));
        ledger.none("FieldGrammar.isFieldValue ranged",
                () -> sink = FieldGrammar.isFieldValue(FIELD_VALUE_IN_BUFFER, valueFrom, valueTo));
        ledger.none("FieldGrammar.isFieldValue StringBuilder",
                () -> sink = FieldGrammar.isFieldValue(FIELD_VALUE_BUILDER));
        ledger.none("FieldGrammar.isFieldValue refused", () -> sink = FieldGrammar.isFieldValue(NOT_A_FIELD_VALUE));
        ledger.none("FieldGrammar.tryParseFieldValue refused",
                () -> sink = FieldGrammar.tryParseFieldValue(NOT_A_FIELD_VALUE));
        // A String is its own whole range, so the value read of one is the String given.
        ledger.none("FieldGrammar.parseFieldValue of a String", () -> sink = FieldGrammar.parseFieldValue(FIELD_VALUE));
        ledger.none("FieldGrammar.tokenOrQuotedString of a token", () -> sink = FieldGrammar.tokenOrQuotedString(TOKEN));

        Runnable utf8 = () -> sink = QUOTED.substring(1, 6);
        ledger.noneBeyond("FieldGrammar.parseQuotedString \"" + QUOTED + "\"",
                () -> sink = FieldGrammar.parseQuotedString(QUOTED), utf8);
        ledger.noneBeyond("FieldGrammar.parseQuotedString ranged",
                () -> sink = FieldGrammar.parseQuotedString(QUOTED_IN_BUFFER, 8, 8 + QUOTED.length()), utf8);
        ledger.noneBeyond("FieldGrammar.parseQuotedString StringBuilder",
                () -> sink = FieldGrammar.parseQuotedString(QUOTED_BUILDER), utf8);
        ledger.beyondAtMost("FieldGrammar.tryParseQuotedString", () -> sink = FieldGrammar.tryParseQuotedString(QUOTED),
                utf8, OPTIONAL);
        ledger.beyondAtMost("FieldGrammar.parseQuotedString \"" + ESCAPED + "\"",
                () -> sink = FieldGrammar.parseQuotedString(ESCAPED), () -> sink = ESCAPED.substring(1, 5), UNQUOTED);
        Runnable fieldValue = () -> sink = FIELD_VALUE_IN_BUFFER.substring(valueFrom, valueTo);
        ledger.noneBeyond("FieldGrammar.parseFieldValue ranged",
                () -> sink = FieldGrammar.parseFieldValue(FIELD_VALUE_IN_BUFFER, valueFrom, valueTo), fieldValue);
        ledger.noneBeyond("FieldGrammar.parseFieldValue StringBuilder",
                () -> sink = FieldGrammar.parseFieldValue(FIELD_VALUE_BUILDER), fieldValue);
        ledger.beyondAtMost("FieldGrammar.tryParseFieldValue StringBuilder",
                () -> sink = FieldGrammar.tryParseFieldValue(FIELD_VALUE_BUILDER), fieldValue, OPTIONAL);
        ledger.beyondAtMost("FieldGrammar.tryParseFieldValue ranged",
                () -> sink = FieldGrammar.tryParseFieldValue(FIELD_VALUE_IN_BUFFER, valueFrom, valueTo), fieldValue,
                OPTIONAL);
        ledger.throwsAtMost("FieldGrammar.parseQuotedString refused \"" + UNCLOSED + "\"", FieldSyntaxException.class,
                () -> sink = FieldGrammar.parseQuotedString(UNCLOSED), QUOTED_REFUSAL);
        ledger.throwsAtMost("FieldGrammar.parseFieldValue refused", FieldSyntaxException.class,
                () -> sink = FieldGrammar.parseFieldValue(NOT_A_FIELD_VALUE), FIELD_VALUE_REFUSAL);
    }
}
