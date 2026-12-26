package io.ltr8.http;

import io.ltr8.http.FieldSyntaxException.Reason;
import java.util.Objects;
import java.util.Optional;

/**
 * The grammar of an HTTP field, RFC 9110 section 5, as questions a caller can ask of a text: whether it is a
 * {@code token} or a field name, a {@code quoted-string} and the value it quotes, a value written as a token or
 * quoted, whether it is a field value, and where the elements of a list are. A media type's parameters are read and
 * written by these same rules, and {@code Accept}'s list by the list's.
 *
 * <ul>
 *   <li>A {@code tchar} is a letter, a digit or one of {@code ! # $ % & ' * + - . ^ _ ` | ~} (section 5.6.2), and a
 *       {@code token} one or more of them. A field name is a token (section 5.1).</li>
 *   <li>A {@code quoted-string} is {@code "}, then characters and {@code quoted-pair}s, then {@code "} (section 5.6.4).
 *       A character in it is a tab, a space or a visible ASCII character but {@code "} and {@code \}; a
 *       {@code quoted-pair} is {@code \} and a tab, a space or a visible ASCII character, and stands for the
 *       character after the {@code \}.</li>
 *   <li>A field value is visible ASCII characters, with spaces and tabs between them and none at either end
 *       (section 5.5). It may be empty.</li>
 *   <li>The whitespace of a field, section 5.6.3's {@code OWS}, {@code RWS} and {@code BWS}, is spaces and tabs and
 *       nothing else.</li>
 *   <li>A list-based field's value is elements separated by commas, with whitespace beside them, and empty elements a
 *       recipient ignores (section 5.6.1).</li>
 * </ul>
 *
 * <p><b>Not RFC 9651's.</b> A structured field (RFC 9651) has a Token and a String of its own, and neither is this
 * grammar's. Its Token must begin with a letter or {@code *}, where a {@code token} may begin with any {@code tchar},
 * and may hold {@code :} and {@code /}, which a {@code token} may not. Its String admits no tab, where a
 * {@code quoted-string} does, and its {@code \} escapes {@code "} and {@code \} alone, where a {@code quoted-pair}
 * escapes a tab, a space or any visible character. So no question here reads a structured field.
 *
 * <p><b>Nothing beyond US-ASCII.</b> RFC 9110's grammar admits {@code obs-text}, the octets 0x80 to 0xFF, in a field
 * value, in a quoted string and after a {@code \}. This library reads text, a {@code CharSequence}, and cannot tell a
 * field read one character an octet from one decoded as UTF-8, so it refuses every character from U+0080 up,
 * U+0080 to U+00FF among them, as it refuses them in a media type. A surrogate is beyond US-ASCII, so a character
 * beyond U+FFFF is refused at its first unit.
 *
 * <p>Each question takes a whole text or a range {@code [from, to)} of one, and an index counts UTF-16 units from
 * the start of the sequence given. A refusal is a {@link FieldSyntaxException}, which holds nothing of the text. A
 * text is read by index, in place, and must not change during a call.
 *
 * <p><b>No bound on the length.</b> No question bounds the length of its text, and each takes time linear in it. A
 * question that answers whether, or an index, builds nothing and reads each character once at most, but the list's
 * two: {@code listElementStart} reads each comma it steps past, and the character it stops at, twice, and
 * {@code listElementEnd} reads back from the comma it ends at over the whitespace before it and the character before
 * that, so that a walk of a list reads each character at most three times. {@code tokenEnd}, {@code owsEnd} and the
 * list's two questions read from the left, {@code tokenStart} and {@code owsStart} from the right. A {@code parse}
 * or {@code tryParse} form reads the text once to judge it and builds its value, no longer than the text; a quoted
 * string that holds a {@code quoted-pair} is read a second time, to unescape it. The writer reads its value up to
 * three times, to judge it, to see whether it is a token and to write it, and builds a text at most two characters
 * longer than twice its length. A caller that holds a field to a length holds these to it.
 */
public final class FieldGrammar {

    /**
     * Whether {@code obs-text}, U+0080 to U+00FF, is admitted in a quoted string, after a {@code \} and in a field
     * value. The media type's parameters are read by the same rules, so this decides for them too.
     */
    private static final boolean OBS_TEXT = false;

    private static final Reason[] REASONS = Reason.values();

    /** What a scan below answers where it refuses nothing; a refusal is negative. */
    static final long PASSED = 0;

    /** Set in what {@link #quotedEnd} answers where the quoted string holds a {@code quoted-pair}. */
    static final long ESCAPED = 1L << 32;

    private FieldGrammar() {
    }

    /** Whether {@code c}, a character or a code point, is RFC 9110 section 5.6.2's {@code tchar}. */
    public static boolean isTchar(int c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
                || "!#$%&'*+-.^_`|~".indexOf(c) >= 0;
    }

    /**
     * Whether {@code text} is RFC 9110 section 5.6.2's {@code token}: one or more {@code tchar}. It is not RFC 9651's
     * Token, which must begin with a letter or {@code *} and may hold {@code :} and {@code /}, so it does not judge a
     * structured field's.
     *
     * @throws NullPointerException if {@code text} is null
     */
    public static boolean isToken(CharSequence text) {
        return isToken(text, 0, Objects.requireNonNull(text, "text").length());
    }

    /**
     * Whether {@code text} over {@code [from, to)} is a {@code token}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public static boolean isToken(CharSequence text, int from, int to) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length());
        return from < to && scanToken(text, from, to) == to;
    }

    /**
     * Where the run of {@code tchar} that begins at {@code from} ends, no later than {@code to}: {@code from} where
     * the character there is none, {@code to} where every one is. The token is {@code [from, tokenEnd)} where that is
     * not empty.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public static int tokenEnd(CharSequence text, int from, int to) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length());
        return scanToken(text, from, to);
    }

    /**
     * Where the run of {@code tchar} that ends at {@code end} begins, no earlier than {@code from}: {@code end} where
     * the character before it is none. It reads from {@code end} to the left. A reader that has met the {@code =}
     * after a parameter's name finds the name's start this way.
     *
     * @throws IndexOutOfBoundsException if {@code [from, end)} is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public static int tokenStart(CharSequence text, int from, int end) {
        Objects.checkFromToIndex(from, end, Objects.requireNonNull(text, "text").length());
        return scanTokenBack(text, from, end);
    }

    /**
     * Whether {@code c}, a character or a code point, is the whitespace of a field: a space or a tab, and nothing
     * else, the characters of RFC 9110 section 5.6.3's {@code OWS}, {@code RWS} and {@code BWS}. It is not
     * {@link Character#isWhitespace}, which takes a line feed and more.
     */
    public static boolean isOwsChar(int c) {
        return c == ' ' || c == '\t';
    }

    /**
     * Where the run of spaces and tabs that begins at {@code from} ends, no later than {@code to}: the step past
     * {@code OWS}. {@code from} where the character there is neither, {@code to} where every one is.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public static int owsEnd(CharSequence text, int from, int to) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length());
        return scanOws(text, from, to);
    }

    /**
     * Where the run of spaces and tabs that ends at {@code end} begins, no earlier than {@code from}: {@code end} where
     * the character before it is neither. It reads from {@code end} to the left. A reader of a list trims an element's
     * end this way, the {@code OWS} before a {@code ,}.
     *
     * @throws IndexOutOfBoundsException if {@code [from, end)} is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public static int owsStart(CharSequence text, int from, int end) {
        Objects.checkFromToIndex(from, end, Objects.requireNonNull(text, "text").length());
        return scanOwsBack(text, from, end);
    }

    /**
     * Where the next element of a list begins, at or after {@code from}, no later than {@code to}: RFC 9110 section
     * 5.6.1's list, a list-based field's value, read as section 5.6.1.2 has a recipient read it,
     * {@code [ element ] *( OWS "," OWS [ element ] )}. The commas, the whitespace beside them and the empty elements
     * between them are stepped over, as a recipient must ignore empty elements; {@code to} where no element is left.
     * {@code from} is the list's start or where {@link #listElementEnd} said an element ends. With it, a caller walks
     * a list's elements in place, allocating nothing:
     *
     * <pre>{@code
     * for (int from = FieldGrammar.listElementStart(text, 0, n), to; from < n;
     *         from = FieldGrammar.listElementStart(text, to, n)) {
     *     to = FieldGrammar.listElementEnd(text, from, n);
     *     // the element is [from, to): not empty, and holding no comma outside a quoted string
     * }
     * }</pre>
     *
     * <p>This is RFC 9110's list, and not RFC 9651's List, a structured field, whose members are read by its own
     * grammar. It is for a field whose elements are tokens, parameters and quoted strings, as {@code Accept}'s are,
     * and not for one whose element may hold a {@code "} or a {@code \} that is no quoted string's: an entity-tag
     * may end in {@code \} (section 8.8.3), so in {@code "abc\", "x"} the rule takes the {@code \} to escape the
     * {@code "} after it and finds one element where {@code If-None-Match} holds two. The list is split and not
     * judged: what an element holds is the caller's to judge, by the element's own grammar. Section 5.5 has the parser
     * of a field line exclude whitespace at either end before it evaluates the value, so a value handed over has none,
     * and the rule takes whitespace at the ends as the list's only beside a comma: whitespace that begins the list and
     * is followed by no comma is handed over as the start of the first element, and whitespace that ends it as the
     * end of the last, for the caller to refuse.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public static int listElementStart(CharSequence text, int from, int to) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length());
        int i = from;
        boolean afterComma = false;
        while (true) {
            int next = scanOws(text, i, to);
            if (next < to && MediaType.charAt(text, next) == ',') {
                i = next + 1;
                afterComma = true;
            } else {
                // After a comma the whitespace is the rule's; at the list's start it is not, and the element has it.
                return afterComma || next == i ? next : i;
            }
        }
    }

    /**
     * Where the element of a list that begins at {@code from} ends, no later than {@code to}: before the whitespace
     * before the first comma outside a quoted string, or {@code to} where no comma follows, so that the element is
     * {@code [from, listElementEnd)}. {@code from} is where {@link #listElementStart} said an element begins.
     *
     * <p>A {@code "} opens a quoted string wherever it stands outside one, as section 5.5 has a member that holds a
     * comma delimited, and a comma within it separates nothing. A quoted string is stepped over and not judged: a
     * {@code \} takes the character after it, so that the end of an element is found also where its quoted string is
     * refused; one never closed, a {@code \} at the end among them, runs to {@code to}. A control character, a
     * character beyond US-ASCII and anything else but a comma and a {@code "} is the element's, for the caller to
     * judge. A comment's parentheses (section 5.6.5) delimit nothing here.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public static int listElementEnd(CharSequence text, int from, int to) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length());
        int i = from;
        while (i < to) {
            char c = MediaType.charAt(text, i);
            if (c == ',') {
                return scanOwsBack(text, from, i);
            }
            if (c == '"') {
                int end = quotedStringEnd(text, i, to);
                if (end < 0) {
                    return to;
                }
                i = end;
            } else {
                i++;
            }
        }
        return to;
    }

    /**
     * Whether {@code text} is a field name, RFC 9110 section 5.1's {@code token}. Field names compare without ASCII
     * case, which this does not judge.
     *
     * @throws NullPointerException if {@code text} is null
     */
    public static boolean isFieldName(CharSequence text) {
        return isToken(text);
    }

    /**
     * Whether {@code text} over {@code [from, to)} is a field name.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public static boolean isFieldName(CharSequence text, int from, int to) {
        return isToken(text, from, to);
    }

    /**
     * The value the {@code quoted-string} {@code text} quotes: the characters between its quotes, each
     * {@code quoted-pair} read as the character after its {@code \}. {@code "a\"b"} quotes {@code a"b}. It is not
     * RFC 9651's String, which admits no tab and escapes only {@code "} and {@code \}, so it does not read a
     * structured field's. It reads the text once to judge it, and where it holds a {@code quoted-pair} reads the
     * value a second time to unescape it.
     *
     * @throws FieldSyntaxException if the text is not a quoted string, with the first fault from the left
     * @throws NullPointerException if {@code text} is null
     */
    public static String parseQuotedString(CharSequence text) {
        return parseQuotedString(text, 0, Objects.requireNonNull(text, "text").length());
    }

    /**
     * {@link #parseQuotedString(CharSequence)} of {@code text} over {@code [from, to)}; an index is into
     * {@code text}.
     *
     * @throws FieldSyntaxException if the range is not a quoted string
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public static String parseQuotedString(CharSequence text, int from, int to) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length());
        long read = quotedString(text, from, to);
        if (read < 0) {
            throw new FieldSyntaxException(reason(read), index(read));
        }
        return quoted(text, from, read);
    }

    /** The value the {@code quoted-string} {@code text} quotes, or empty where it is not one. */
    public static Optional<String> tryParseQuotedString(CharSequence text) {
        return tryParseQuotedString(text, 0, Objects.requireNonNull(text, "text").length());
    }

    /**
     * The value the {@code quoted-string} over {@code [from, to)} of {@code text} quotes, or empty where it is not
     * one.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public static Optional<String> tryParseQuotedString(CharSequence text, int from, int to) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length());
        long read = quotedString(text, from, to);
        return read < 0 ? Optional.empty() : Optional.of(quoted(text, from, read));
    }

    /**
     * Whether {@code text} is RFC 9110 section 5.6.4's {@code quoted-string}, as
     * {@link #parseQuotedString(CharSequence)} would read it.
     *
     * @throws NullPointerException if {@code text} is null
     */
    public static boolean isQuotedString(CharSequence text) {
        return isQuotedString(text, 0, Objects.requireNonNull(text, "text").length());
    }

    /**
     * Whether {@code text} over {@code [from, to)} is a {@code quoted-string}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public static boolean isQuotedString(CharSequence text, int from, int to) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length());
        return quotedString(text, from, to) >= 0;
    }

    /**
     * {@code value} written as RFC 9110 section 5.6.6 writes a parameter's value: as itself where it is a
     * {@code token}, and otherwise as a {@code quoted-string}, with a {@code \} before each {@code "} and {@code \}
     * and before nothing else, as section 5.6.4 says a sender quotes. The empty value is {@code ""}. A media type's
     * {@link MediaType#toString()} writes each parameter's value so, and {@link #parseQuotedString} reads a quoted one
     * back to {@code value}. It reads the value up to three times, to judge it, to see whether it is a token and to
     * write it.
     *
     * @throws FieldSyntaxException with {@link Reason#QUOTED_CHARACTER} and its index in {@code value}, if
     *         {@code value} holds a character no quoted string can hold, quoted or escaped: a control other than a
     *         tab, DEL, or a character beyond US-ASCII
     * @throws NullPointerException if {@code value} is null
     */
    public static String tokenOrQuotedString(CharSequence value) {
        int length = Objects.requireNonNull(value, "value").length();
        for (int i = 0; i < length; i++) {
            if (!isQuotedPairChar(MediaType.charAt(value, i))) {
                throw new FieldSyntaxException(Reason.QUOTED_CHARACTER, i);
            }
        }
        if (length > 0 && scanToken(value, 0, length) == length) {
            return value.toString();
        }
        StringBuilder written = new StringBuilder(quotedCapacity(length));
        appendQuoted(written, value);
        return written.toString();
    }

    /**
     * The capacity to start writing a value of {@code length} quoted with: its length and its two quotes, or its length
     * where that sum is no {@code int}, so that a value too large to write fails as the host fails a text too large.
     */
    static int quotedCapacity(int length) {
        return length > Integer.MAX_VALUE - 2 ? length : length + 2;
    }

    /**
     * The field value {@code text}, as a {@code String}: visible ASCII characters with spaces and tabs between them
     * and none at either end, RFC 9110 section 5.5's {@code field-value}. It may be empty.
     *
     * @throws FieldSyntaxException if the text is not a field value, with the first fault from the left: whitespace
     *         that begins it, then each character in turn, then whitespace that ends it
     * @throws NullPointerException if {@code text} is null
     */
    public static String parseFieldValue(CharSequence text) {
        return parseFieldValue(text, 0, Objects.requireNonNull(text, "text").length());
    }

    /**
     * {@link #parseFieldValue(CharSequence)} of {@code text} over {@code [from, to)}; an index is into {@code text}.
     *
     * @throws FieldSyntaxException if the range is not a field value
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public static String parseFieldValue(CharSequence text, int from, int to) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length());
        long read = fieldValue(text, from, to);
        if (read < 0) {
            throw new FieldSyntaxException(reason(read), index(read));
        }
        return text.subSequence(from, to).toString();
    }

    /** The field value {@code text}, as a {@code String}, or empty where it is not one. */
    public static Optional<String> tryParseFieldValue(CharSequence text) {
        return tryParseFieldValue(text, 0, Objects.requireNonNull(text, "text").length());
    }

    /**
     * The field value {@code text} holds over {@code [from, to)}, as a {@code String}, or empty where it is not one.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public static Optional<String> tryParseFieldValue(CharSequence text, int from, int to) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length());
        return fieldValue(text, from, to) < 0 ? Optional.empty() : Optional.of(text.subSequence(from, to).toString());
    }

    /**
     * Whether {@code text} is a field value, as {@link #parseFieldValue(CharSequence)} would read it.
     *
     * @throws NullPointerException if {@code text} is null
     */
    public static boolean isFieldValue(CharSequence text) {
        return isFieldValue(text, 0, Objects.requireNonNull(text, "text").length());
    }

    /**
     * Whether {@code text} over {@code [from, to)} is a field value.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public static boolean isFieldValue(CharSequence text, int from, int to) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length());
        return fieldValue(text, from, to) == PASSED;
    }

    /** Where the run of {@code tchar} beginning at {@code i} ends; the range is the caller's to have judged. */
    static int scanToken(CharSequence text, int i, int to) {
        while (i < to && isTchar(MediaType.charAt(text, i))) {
            i++;
        }
        return i;
    }

    /** Where the run of {@code tchar} ending at {@code end} begins, no earlier than {@code from}. */
    static int scanTokenBack(CharSequence text, int from, int end) {
        while (end > from && isTchar(MediaType.charAt(text, end - 1))) {
            end--;
        }
        return end;
    }

    /** Where the run of spaces and tabs beginning at {@code i} ends; the range is the caller's to have judged. */
    static int scanOws(CharSequence text, int i, int to) {
        while (i < to && isOwsChar(MediaType.charAt(text, i))) {
            i++;
        }
        return i;
    }

    /** Where the run of spaces and tabs ending at {@code end} begins, no earlier than {@code from}. */
    static int scanOwsBack(CharSequence text, int from, int end) {
        while (end > from && isOwsChar(MediaType.charAt(text, end - 1))) {
            end--;
        }
        return end;
    }

    /** RFC 9110 section 5.6.4's {@code qdtext}: a character a quoted string holds unescaped. */
    static boolean isQdtext(char c) {
        return c == '\t' || c == ' ' || c == 0x21 || (c >= 0x23 && c <= 0x5B) || (c >= 0x5D && c <= 0x7E)
                || isObsText(c);
    }

    /** What a {@code quoted-pair} may escape: a tab, a space or a visible character. */
    static boolean isQuotedPairChar(char c) {
        return c == '\t' || (c >= 0x20 && c <= 0x7E) || isObsText(c);
    }

    private static boolean isObsText(char c) {
        return OBS_TEXT && c >= 0x80 && c <= 0xFF;
    }

    /**
     * Reads the quoted string whose opening {@code "} is at {@code open}, no further than {@code to}, and answers
     * where it ends, after its closing {@code "}, with {@link #ESCAPED} set where it holds a {@code quoted-pair}; or
     * the first refusal, {@code UNCLOSED_QUOTE}, {@code QUOTED_PAIR} or {@code QUOTED_CHARACTER}, whose
     * {@link #reason} and {@link #index} are within. A media type's parameter value is read by it.
     */
    static long quotedEnd(CharSequence text, int open, int to) {
        boolean escaped = false;
        int i = open + 1;
        while (true) {
            if (i >= to) {
                return refused(Reason.UNCLOSED_QUOTE, open);
            }
            char c = MediaType.charAt(text, i);
            if (c == '"') {
                return (escaped ? ESCAPED : 0) | (i + 1);
            }
            if (c == '\\') {
                if (i + 1 >= to || !isQuotedPairChar(MediaType.charAt(text, i + 1))) {
                    return refused(Reason.QUOTED_PAIR, i);
                }
                escaped = true;
                i += 2;
            } else if (isQdtext(c)) {
                i++;
            } else {
                return refused(Reason.QUOTED_CHARACTER, i);
            }
        }
    }

    /**
     * Where the quoted string whose opening {@code "} is at {@code open} ends, after its closing {@code "}, found and
     * not judged: a {@code \} takes the character after it, whatever that is, and any other character but {@code "}
     * stands for itself. -1 where it is not closed before {@code to}, a {@code \} that is the last character
     * included. The list rule steps over a quoted string by it, so that a list's elements are found also where one of
     * them is refused; {@link #quotedEnd} judges a quoted string in the one pass it reads it in, and does not call it.
     */
    private static int quotedStringEnd(CharSequence text, int open, int to) {
        int i = open + 1;
        while (i < to) {
            char c = MediaType.charAt(text, i);
            if (c == '"') {
                return i + 1;
            }
            // A backslash last before to takes nothing: stepping past to could pass the largest index an int holds.
            i += c == '\\' && i + 1 < to ? 2 : 1;
        }
        return -1;
    }

    /** The quoted string that is the whole of {@code [from, to)}: what {@link #quotedEnd} answers, or a refusal. */
    private static long quotedString(CharSequence text, int from, int to) {
        if (from == to || MediaType.charAt(text, from) != '"') {
            return refused(Reason.NO_OPENING_QUOTE, from);
        }
        long read = quotedEnd(text, from, to);
        if (read >= 0 && (int) read != to) {
            return refused(Reason.AFTER_CLOSING_QUOTE, (int) read);
        }
        return read;
    }

    /** The value of the quoted string at {@code from} that {@code read}, what {@link #quotedEnd} answered, ends. */
    private static String quoted(CharSequence text, int from, long read) {
        int end = (int) read - 1;
        return (read & ESCAPED) != 0 ? unquoted(text, from + 1, end) : text.subSequence(from + 1, end).toString();
    }

    /** The quoted string's content over {@code [from, to)}, which holds a {@code quoted-pair}, each read. */
    static String unquoted(CharSequence text, int from, int to) {
        char[] built = new char[to - from];
        int length = 0;
        for (int i = from; i < to; i++) {
            built[length++] = MediaType.charAt(text, i) == '\\' ? MediaType.charAt(text, ++i) : MediaType.charAt(text, i);
        }
        return new String(built, 0, length);
    }

    /**
     * Appends {@code value} as a token where it is one and quoted otherwise. The value is one a quoted string can
     * hold, as every value a parse reads is.
     */
    static void appendTokenOrQuoted(StringBuilder written, CharSequence value) {
        int length = value.length();
        if (length > 0 && scanToken(value, 0, length) == length) {
            written.append(value);
        } else {
            appendQuoted(written, value);
        }
    }

    /**
     * The length of {@code value} as {@link #appendTokenOrQuoted} writes it: itself where it is a token, and otherwise
     * its two quotes, its characters and a backslash before each quote and backslash.
     */
    static long tokenOrQuotedLength(CharSequence value) {
        int length = value.length();
        if (length > 0 && scanToken(value, 0, length) == length) {
            return length;
        }
        long written = length + 2L;
        for (int i = 0; i < length; i++) {
            char c = MediaType.charAt(value, i);
            if (c == '"' || c == '\\') {
                written++;
            }
        }
        return written;
    }

    private static void appendQuoted(StringBuilder written, CharSequence value) {
        written.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = MediaType.charAt(value, i);
            if (c == '"' || c == '\\') {
                written.append('\\');
            }
            written.append(c);
        }
        written.append('"');
    }

    /**
     * Judges the field value over {@code [from, to)} from the left, and answers {@link #PASSED} or the first refusal:
     * whitespace that begins it, then each character, then whitespace that ends it.
     */
    private static long fieldValue(CharSequence text, int from, int to) {
        if (from < to && isOwsChar(MediaType.charAt(text, from))) {
            return refused(Reason.LEADING_WHITESPACE, from);
        }
        int end = from;
        for (int i = from; i < to; i++) {
            char c = MediaType.charAt(text, i);
            if (isOwsChar(c)) {
                continue;
            }
            if (!(c >= 0x21 && c <= 0x7E || isObsText(c))) {
                return refused(c == '\r' || c == '\n' || c == 0 ? Reason.CR_LF_OR_NUL
                        : c < 0x20 || c == 0x7F ? Reason.CONTROL : Reason.BEYOND_ASCII, i);
            }
            end = i + 1;
        }
        return end < to ? refused(Reason.TRAILING_WHITESPACE, end) : PASSED;
    }

    private static long refused(Reason reason, int index) {
        return ~((long) reason.ordinal() << 32 | index);
    }

    /** The reason of a refusal a scan here answered. */
    static Reason reason(long refused) {
        return REASONS[(int) (~refused >>> 32)];
    }

    /** The index of a refusal a scan here answered. */
    static int index(long refused) {
        return (int) ~refused;
    }
}
