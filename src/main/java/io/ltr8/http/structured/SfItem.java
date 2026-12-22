package io.ltr8.http.structured;

import java.util.Objects;
import java.util.Optional;

/**
 * An Item (RFC 9651 §3.3): a {@link BareItem} and its {@link Parameters}. It is one of the three types a field is
 * defined as, and a member of a List, an Inner List or a Dictionary. {@code toString()} is §4.1.3's text: the bare
 * item and the Parameters, as {@code 5;foo=bar}.
 *
 * <p>{@link #parse}, {@link #tryParse} and {@link #isValid} read a field defined as an Item, a text of at most 32,768
 * code points; {@link #parser()} builds a {@link StructuredFieldParser} that holds a text to other bounds. A field
 * sent on several lines is read once its lines are joined, each after the first preceded by {@code ", "}, as
 * RFC 9651 §4.2 requires: a read of one line cannot know there were others.
 *
 * @param bareItem the bare item
 * @param parameters its Parameters
 */
public record SfItem(BareItem bareItem, Parameters parameters) implements Member {

    /**
     * The Item of {@code bareItem} and {@code parameters}.
     *
     * @throws NullPointerException if an argument is null
     */
    public SfItem {
        Objects.requireNonNull(bareItem, "bareItem");
        Objects.requireNonNull(parameters, "parameters");
    }

    /** The Item of {@code bareItem}, with no Parameters. */
    public static SfItem of(BareItem bareItem) {
        return new SfItem(bareItem, Parameters.of());
    }

    /**
     * The Item {@code text} spells, read by §4.2 as a field of type {@code item}, in 32,768 code points or fewer.
     *
     * @throws StructuredFieldConstraintException if the text is longer than that, whether or not it is an Item
     * @throws StructuredFieldSyntaxException if it is not an Item
     * @throws NullPointerException if {@code text} is null
     */
    public static SfItem parse(CharSequence text) {
        return StructuredFieldParser.ITEM.parse(text);
    }

    /** The Item {@code text} spells, or empty where {@link #parse} would refuse it. */
    public static Optional<SfItem> tryParse(CharSequence text) {
        return StructuredFieldParser.ITEM.tryParse(text);
    }

    /** Whether {@link #parse} would return an Item. */
    public static boolean isValid(CharSequence text) {
        return StructuredFieldParser.ITEM.isValid(text);
    }

    /** A builder of a parser of Items, which may hold a text to other bounds on its length. */
    public static StructuredFieldParser.Builder<SfItem> parser() {
        return new StructuredFieldParser.Builder<>(FieldType.ITEM);
    }

    @Override
    public String toString() {
        StringBuilder output = new StringBuilder();
        Writer.item(this, output);
        return output.toString();
    }
}
