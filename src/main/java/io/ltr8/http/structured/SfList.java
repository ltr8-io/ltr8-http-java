package io.ltr8.http.structured;

import java.util.List;
import java.util.Optional;

/**
 * A List (RFC 9651 §3.1): zero or more members, each an {@link SfItem} or an {@link InnerList}, in order. It is one of
 * the three types a field is defined as. A List with no members is a field that is not sent: its {@code toString()}
 * is the empty text, which a caller writes by omitting the field (§4.1, step 1), and the empty text reads as it.
 * Otherwise {@code toString()} is §4.1.1's text: the members separated by {@code ", "}, as {@code sugar, tea, rum}.
 *
 * <p>{@link #parse}, {@link #tryParse} and {@link #isValid} read a field defined as a List, a text of at most 32,768
 * code points; {@link #parser()} builds a {@link StructuredFieldParser} that holds a text to other bounds. <b>A field
 * sent on several lines is read once its lines are joined</b>, each after the first preceded by {@code ", "}, as
 * RFC 9651 §4.2 requires: a read of one line cannot know there were others, and would answer part of the List.
 *
 * @param members the members, in order, a list that cannot be changed
 */
public record SfList(List<Member> members) {

    /**
     * The List of a copy of {@code members}.
     *
     * @throws NullPointerException if {@code members} or a member is null
     */
    public SfList {
        members = List.copyOf(members);
    }

    /** The List of {@code members}. */
    public static SfList of(Member... members) {
        return new SfList(List.of(members));
    }

    /**
     * The List {@code text} spells, read by §4.2 as a field of type {@code list}, in 32,768 code points or fewer. The
     * empty text, and one of spaces, is the List with no members.
     *
     * @throws StructuredFieldConstraintException if the text is longer than that, whether or not it is a List
     * @throws StructuredFieldSyntaxException if it is not a List
     * @throws NullPointerException if {@code text} is null
     */
    public static SfList parse(CharSequence text) {
        return StructuredFieldParser.LIST.parse(text);
    }

    /** The List {@code text} spells, or empty where {@link #parse} would refuse it. */
    public static Optional<SfList> tryParse(CharSequence text) {
        return StructuredFieldParser.LIST.tryParse(text);
    }

    /** Whether {@link #parse} would return a List. */
    public static boolean isValid(CharSequence text) {
        return StructuredFieldParser.LIST.isValid(text);
    }

    /** A builder of a parser of Lists, which may hold a text to other bounds on its length. */
    public static StructuredFieldParser.Builder<SfList> parser() {
        return new StructuredFieldParser.Builder<>(FieldType.LIST);
    }

    @Override
    public String toString() {
        StringBuilder output = new StringBuilder();
        Writer.list(this, output);
        return output.toString();
    }
}
