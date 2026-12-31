package io.ltr8.http;

/**
 * Thrown when text is not the value of an {@code Accept} field, by the refusals of an {@link AcceptFormat} built without
 * its own.
 * {@link #reason()} and {@link #index()} say what was wrong and where; {@link #detail()} and the message are for
 * reading, and may change. The exception holds nothing of the text, no character of it and nothing made from it, so
 * that it is safe to log: its message states the reason and the index.
 *
 * <p><b>The order a value is judged in</b>, which decides the reason where text breaks two rules: the list's elements
 * from the left, each wholly before the next. A media range is judged as a media type is: the {@code /}; then the
 * type, then the subtype, each by its length before its characters, where it is not a {@code *} the range admits;
 * then the parameters from the left, each wholly before the next; and last the weight's value.
 *
 * <p>An index counts UTF-16 units from the start of the sequence given, so where a range of it was read the index is
 * into the caller's own buffer. A write is only of a whole {@code String}, so its index counts from the start of that
 * text.
 */
public final class AcceptSyntaxException extends AcceptParserException {

    /**
     * What was wrong with the text, with the index each reports. The reasons a media type also has keep its names and
     * its meanings, of the media range they are found in. A minor version may add a reason; a caller that matches every
     * reason keeps a default arm.
     */
    public enum Reason {

        /**
         * A media range holds no {@code /}; the index is where the range begins, the element's first character, where
         * a media type's {@code NO_SLASH} names no place.
         */
        NO_SLASH,

        /**
         * A media range's type, the text before the {@code /}, is empty or longer than RFC 6838 §4.2's 127
         * characters, counted in code points; the index is where the range begins.
         */
        TYPE_LENGTH,

        /**
         * A media range's type holds a character a {@code restricted-name} may not hold where it stands, a
         * {@code *} included unless the range is <code>*&#47;*</code>; the index is that character.
         */
        TYPE_CHARACTER,

        /**
         * A media range's subtype, from the {@code /} to the first {@code ;}, space, tab or the range's end, is empty
         * or longer than 127 characters; the index is where the subtype begins, after the {@code /}.
         */
        SUBTYPE_LENGTH,

        /**
         * A media range's subtype holds a character a {@code restricted-name} may not hold where it stands, and is
         * not {@code *}; the index is that character.
         */
        SUBTYPE_CHARACTER,

        /**
         * The text ends in spaces or tabs after a media range's subtype or a parameter, with no {@code ;} or
         * {@code ,} between; the index is the first of the whitespace that ends the text.
         */
        TRAILING_WHITESPACE,

        /**
         * A character other than {@code ;} after a media range's subtype or a parameter, where a {@code ;}, a
         * {@code ,} or the end belongs; the index is that character.
         */
        SEPARATOR,

        /**
         * A parameter is not a token name followed by {@code =}; the index is the first character after the name's
         * token characters.
         */
        PARAMETER_NAME,

        /** A quoted parameter value has no closing {@code "}; the index is the opening {@code "}. */
        UNCLOSED_QUOTE,

        /**
         * A {@code \} in a quoted parameter value is not followed by a tab, space or visible ASCII character; the
         * index is the {@code \}.
         */
        QUOTED_PAIR,

        /**
         * A quoted parameter value holds a character RFC 9110 §5.6.4's {@code qdtext} does not admit, without
         * {@code obs-text}; the index is that character.
         */
        QUOTED_CHARACTER,

        /**
         * A parameter's {@code =} is followed by neither a quoted value nor a token character; the index is the
         * character after the {@code =}.
         */
        NO_VALUE,

        /**
         * A parameter's name, without case, is one an earlier parameter of the same media range has, {@code q} a
         * second time included; the index is the later name's first character.
         */
        DUPLICATE_PARAMETER,

        /**
         * The value of a media range's {@code q} parameter is not RFC 9110 §12.4.2's {@code qvalue}: a {@code 0} or a
         * {@code 1}, then optionally a {@code .} and up to three digits, all zero after a {@code 1}. The index is the
         * first character the grammar does not admit where it stands, a quote included.
         */
        WEIGHT
    }

    private final Reason reason;
    private final int index;
    private final String detail;

    AcceptSyntaxException(Reason reason, int index) {
        super("at index " + index + ", the text " + detail(reason));
        this.reason = reason;
        this.index = index;
        this.detail = detail(reason);
    }

    private static String detail(Reason reason) {
        return switch (reason) {
            case NO_SLASH -> "has a media range with no '/', and a range is a type and a subtype";
            case TYPE_LENGTH -> "has a media range whose type is not 1 to 127 characters (RFC 6838 §4.2)";
            case TYPE_CHARACTER -> "has a media range whose type holds a character a type may not (RFC 6838 §4.2)";
            case SUBTYPE_LENGTH -> "has a media range whose subtype is not 1 to 127 characters (RFC 6838 §4.2)";
            case SUBTYPE_CHARACTER ->
                    "has a media range whose subtype holds a character a subtype may not (RFC 6838 §4.2)";
            case TRAILING_WHITESPACE -> "ends in whitespace";
            case SEPARATOR -> "has a character other than ';' where ';', ',' or the end belongs";
            case PARAMETER_NAME -> "has a parameter that is not a token name, '=', and a value";
            case UNCLOSED_QUOTE -> "has a quoted parameter value with no closing '\"'";
            case QUOTED_PAIR -> "has a '\\' escaping nothing it may escape";
            case QUOTED_CHARACTER -> "holds a character a quoted parameter value may not hold";
            case NO_VALUE -> "has a parameter with no value";
            case DUPLICATE_PARAMETER -> "has a media range with a parameter whose name an earlier one has";
            case WEIGHT -> "has a weight that is not 0 to 1 with up to three decimal digits (RFC 9110 §12.4.2)";
        };
    }

    /** Why the text was refused. */
    public Reason reason() {
        return reason;
    }

    /** The index, from 0, the {@link Reason} names. */
    public int index() {
        return index;
    }

    /**
     * What is wrong, for a person, as a predicate on the text that does not quote it, so a caller can lead with its
     * own subject. Its words may change; it is not the contract and not a format to parse. They turn on the reason
     * alone, and there is no static form of them, as {@code MediaTypeSyntaxException.detail} is of a media type's: a
     * caller's refusal words its own from the reason.
     */
    public String detail() {
        return detail;
    }
}
