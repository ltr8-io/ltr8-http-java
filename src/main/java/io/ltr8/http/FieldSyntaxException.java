package io.ltr8.http;

/**
 * Thrown when a text is not of RFC 9110 section 5's field grammar where {@link FieldGrammar} reads it: not a
 * {@code quoted-string}, not a field value, or a value no quoted string can write. {@link #reason()} and
 * {@link #index()} say what was wrong and where; {@link #detail()} and the message are for reading, and may change.
 * It holds nothing of the text, no character of it and nothing made from it, so that it is safe to log: its message
 * states the reason and the index.
 *
 * <p>It is the field grammar's one kind of refusal, so it has no sealed base of its own, and it is not a
 * {@link MediaTypeParserException}, whose kinds are a media type's. It extends {@link IllegalArgumentException}, as
 * every refusal of this library does. A second kind, should the field grammar gain one, is a change a caller sees.
 *
 * <p>An index counts UTF-16 units from the start of the sequence given, so where a range of it was read the index is
 * into the caller's own buffer. Every reason names a position.
 *
 * <p>Refusals are not meant to be serialized; no serialized form is kept between versions.
 */
public final class FieldSyntaxException extends IllegalArgumentException {

    /**
     * What was wrong with the text, with the index each reports. A minor version may add a reason; a caller that
     * matches every reason keeps a default arm. The first five are a {@code quoted-string}'s, judged from the left,
     * and the rest a field value's, judged from the left too.
     */
    public enum Reason {

        /** The text does not begin with {@code "}; the index is where it begins, its end where it is empty. */
        NO_OPENING_QUOTE,

        /** The quoted string has no closing {@code "}; the index is the opening {@code "}. */
        UNCLOSED_QUOTE,

        /**
         * A {@code \} is not followed by a tab, a space or a visible ASCII character, all RFC 9110 section 5.6.4's
         * {@code quoted-pair} escapes; the index is the {@code \}.
         */
        QUOTED_PAIR,

        /**
         * A character RFC 9110 section 5.6.4's {@code qdtext} does not admit, without {@code obs-text}: a control
         * other than a tab, DEL, or a character beyond US-ASCII; the index is that character. Of a value given to
         * {@link FieldGrammar#tokenOrQuotedString}, a character no quoted string can hold, quoted or escaped.
         */
        QUOTED_CHARACTER,

        /** The text goes on after the quoted string's closing {@code "}; the index is the character after it. */
        AFTER_CLOSING_QUOTE,

        /** The field value begins with a space or a tab; the index is where it begins. */
        LEADING_WHITESPACE,

        /** The field value ends in spaces or tabs; the index is the first of them. */
        TRAILING_WHITESPACE,

        /**
         * The field value holds a CR, an LF or a NUL, which RFC 9110 section 5.5 calls invalid and dangerous; the
         * index is that character.
         */
        CR_LF_OR_NUL,

        /** The field value holds a control other than a tab, a CR, an LF or a NUL, or DEL; the index is it. */
        CONTROL,

        /**
         * The field value holds a character beyond US-ASCII, which {@code obs-text} would admit from U+0080 to
         * U+00FF; the index is that character, the first unit of a surrogate pair.
         */
        BEYOND_ASCII
    }

    private final Reason reason;
    private final int index;

    FieldSyntaxException(Reason reason, int index) {
        super("at index " + index + ", the text " + detail(reason));
        this.reason = reason;
        this.index = index;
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
     * own subject: {@code "has a quoted string with no closing '\"'"}. Its words may change; it is not the contract
     * and not a format to parse.
     */
    public String detail() {
        return detail(reason);
    }

    private static String detail(Reason reason) {
        return switch (reason) {
            case NO_OPENING_QUOTE -> "does not begin with '\"', and a quoted string does";
            case UNCLOSED_QUOTE -> "has a quoted string with no closing '\"'";
            case QUOTED_PAIR -> "has a '\\' escaping nothing it may escape";
            case QUOTED_CHARACTER -> "holds a character a quoted string may not hold";
            case AFTER_CLOSING_QUOTE -> "goes on after the quoted string's closing '\"'";
            case LEADING_WHITESPACE -> "begins with whitespace, and a field value does not";
            case TRAILING_WHITESPACE -> "ends in whitespace, and a field value does not";
            case CR_LF_OR_NUL -> "holds a CR, an LF or a NUL, which no field value may hold";
            case CONTROL -> "holds a control character, which no field value may hold";
            case BEYOND_ASCII -> "holds a character beyond US-ASCII, which this library admits in no field value";
        };
    }
}
