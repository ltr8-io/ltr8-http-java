package io.ltr8.http;

import io.ltr8.unicode.units.CodePoints;

/**
 * Thrown when text is not a {@link MediaType}, by the refusals of a {@link MediaTypeFormat} built without its own,
 * {@link MediaTypeFormat.ReadRefusal#throwing()} and {@link MediaTypeFormat.WriteRefusal#throwing()}. {@link #reason()}
 * and {@link #index()} say what was wrong and where, and are the same in every port of this library; {@link #detail()}
 * and the message are for reading, and may change. The exception holds nothing of the text, no character of it and
 * nothing made from it, so that it is safe to log: its message states the reason, the index and, where the reason is a
 * length, that length. A caller who shows its text quotes it itself, with ltr8-unicode-units' {@code Quote}.
 *
 * <p><b>The order a media type is judged in</b>, which decides the reason where text breaks two rules: the
 * {@code /}; then {@code MEDIA_RANGE}; then the type, then the subtype, each by its length before its characters;
 * then the parameters from the left, each wholly before the next.
 *
 * <p>An index counts UTF-16 units from the start of the sequence given, so where a range of it was read, or written
 * by parts, the index is into the caller's own buffer. A caller's own write refusal is handed a whole text, the
 * range's, so the index it is handed counts from the range's start, the start of the text it is handed.
 */
public final class MediaTypeSyntaxException extends MediaTypeParserException {

    /**
     * What was wrong with the text, with the index each reports. A minor version may add a reason; a caller that
     * matches every reason keeps a default arm. A new kind of refusal, a subtype {@link MediaTypeParserException} permits,
     * is a change a caller sees: it breaks a switch over the kinds with no {@code default}.
     */
    public enum Reason {

        /** The text holds no {@code /}, and a media type is a type and a subtype; the index is -1. */
        NO_SLASH,

        /**
         * The type or the subtype is {@code *}: a media range, {@code Accept}'s pattern over media types; the index
         * is the first {@code *}.
         */
        MEDIA_RANGE,

        /**
         * The type, the text before the {@code /}, is empty or longer than RFC 6838 §4.2's 127 characters, counted in
         * code points; the index is where the text begins: 0, or the start of the range read or written by parts.
         */
        TYPE_LENGTH,

        /**
         * The type holds a character RFC 6838 §4.2's {@code restricted-name} may not hold where it stands: a first
         * that is not a letter or digit, or another that is not one of {@code restricted-name-chars}; the index is
         * that character.
         */
        TYPE_CHARACTER,

        /**
         * The subtype, from the {@code /} to the first {@code ;}, space, tab or the end, is empty or longer than 127
         * characters, counted in code points; the index is where the subtype begins, after the {@code /}.
         */
        SUBTYPE_LENGTH,

        /** The subtype holds a character a {@code restricted-name} may not hold where it stands; the index is it. */
        SUBTYPE_CHARACTER,

        /**
         * The text ends in spaces or tabs after the subtype or a parameter, with no {@code ;} between; whitespace after a
         * last {@code ;} is admitted. The index is the first of the whitespace that ends the text.
         */
        TRAILING_WHITESPACE,

        /**
         * A character other than {@code ;} after the subtype or a parameter, where a {@code ;} or the end belongs,
         * but a parameter's first under {@code refuseParameters}, which is {@link #PARAMETER}; the index is that
         * character.
         */
        SEPARATOR,

        /**
         * A parameter, where the format is built with {@code refuseParameters}: after a {@code ;} and the spaces and
         * tabs that follow it, a character other than {@code ;}, judged before any fault of the parameter's own. An
         * empty parameter is none, so {@code text/plain;} and {@code text/plain; ;} are read. The index is the
         * parameter's first character, and of a write of a {@link MediaType} with a parameter, the first parameter's
         * in its canonical text, as a read of that text gives it.
         */
        PARAMETER,

        /**
         * A parameter is not a token name followed by {@code =}; the index is the first character after the name's
         * token characters, the text's length where the text ends there.
         */
        PARAMETER_NAME,

        /** A quoted parameter value has no closing {@code "}; the index is the opening {@code "}. */
        UNCLOSED_QUOTE,

        /**
         * A {@code \} in a quoted parameter value is not followed by a tab, space or visible ASCII character, all
         * RFC 9110 §5.6.4's {@code quoted-pair} escapes; the index is the {@code \}.
         */
        QUOTED_PAIR,

        /**
         * A quoted parameter value holds a character RFC 9110 §5.6.4's {@code qdtext} does not admit, without
         * {@code obs-text}; the index is that character.
         */
        QUOTED_CHARACTER,

        /**
         * A parameter's {@code =} is followed by neither a quoted value nor a token character; the index is the
         * character after the {@code =}, the text's length where the text ends there.
         */
        NO_VALUE,

        /**
         * A parameter's name, without case, is one an earlier parameter has; the index is the later name's first
         * character.
         */
        DUPLICATE_PARAMETER
    }

    private final Reason reason;
    private final int index;
    private final String detail;

    MediaTypeSyntaxException(CharSequence text, int from, int to, Reason reason, int index) {
        this(reason, index, detail(text, from, to, reason, index));
    }

    private MediaTypeSyntaxException(Reason reason, int index, String detail) {
        super(index < 0 ? "the text " + detail : "at index " + index + ", the text " + detail);
        this.reason = reason;
        this.index = index;
        this.detail = detail;
    }

    /**
     * The {@link #detail()} of the refusal a read reports with these arguments, as
     * {@link MediaTypeFormat.ReadRefusal#syntax} receives them: for a caller whose refusal words its own message and
     * builds no exception of this library's.
     */
    public static String detail(CharSequence text, int from, int to, Reason reason, int index) {
        return switch (reason) {
            case NO_SLASH -> "has no '/', and a media type is a type and a subtype";
            case MEDIA_RANGE -> "is a media range, Accept's pattern over media types, and not a media type";
            case TYPE_LENGTH -> length("type", CodePoints.length(text, from, MediaType.slash(text, from, to)));
            case TYPE_CHARACTER -> character("type", index == from);
            case SUBTYPE_LENGTH -> length("subtype",
                    CodePoints.length(text, index, MediaType.subtypeEnd(text, index, to)));
            case SUBTYPE_CHARACTER -> character("subtype", index == MediaType.slash(text, from, to) + 1);
            case TRAILING_WHITESPACE -> "ends in whitespace";
            case SEPARATOR -> "has a character other than ';' where ';' or the end belongs";
            case PARAMETER -> "has a parameter, and the format refuses parameters";
            case PARAMETER_NAME -> "has a parameter that is not a token name, '=', and a value";
            case UNCLOSED_QUOTE -> "has a quoted parameter value with no closing '\"'";
            case QUOTED_PAIR -> "has a '\\' escaping nothing it may escape";
            case QUOTED_CHARACTER -> "holds a character a quoted parameter value may not hold";
            case NO_VALUE -> "has a parameter with no value";
            case DUPLICATE_PARAMETER -> "has a parameter whose name an earlier one has, and parameters are a map";
        };
    }

    private static String length(String part, int length) {
        return "has a " + part + " of " + length + " characters, and a " + part + " is 1 to 127 (RFC 6838 §4.2)";
    }

    private static String character(String part, boolean first) {
        return first ? "has a " + part + " beginning with a character other than a letter or digit (RFC 6838 §4.2)"
                : "has a character in its " + part + " other than letters, digits and ! # $ & - ^ _ . + "
                        + "(RFC 6838 §4.2)";
    }

    /** Why the text was refused. */
    public Reason reason() {
        return reason;
    }

    /** The index, from 0, the {@link Reason} names, or -1 where it names none. */
    public int index() {
        return index;
    }

    /**
     * What is wrong, for a person, as a predicate on the text that does not quote it, so a caller can lead with its
     * own subject: {@code "is a media range, Accept's pattern over media types, and not a media type"}. Its words may
     * change; it is not the contract and not a format to parse.
     */
    public String detail() {
        return detail;
    }
}
