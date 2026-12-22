package io.ltr8.http.structured;

import java.util.LinkedHashMap;
import java.util.Optional;
import java.util.SequencedMap;

/**
 * A Dictionary (RFC 9651 §3.2): an ordered map of keys to members, each an {@link SfItem} or an {@link InnerList}, each
 * key once, which cannot be changed. It is one of the three types a field is defined as. A member is read by its key,
 * {@link #get}, and by its index, {@link #key(int)} and {@link #value(int)}, as §3.2 asks; {@link #asMap()} is the
 * JDK's ordered map of them, to iterate. A key is a lower-case letter or {@code *}, then lower-case letters, digits,
 * {@code _}, {@code -}, {@code .} and {@code *}.
 *
 * <p>Order is part of the value: two Dictionaries are equal where they hold the same keys with equal members in the
 * same order, as their texts are the same, so it is no {@code Map}. A Dictionary with no members is a field that is not
 * sent: its {@code toString()} is the empty text, which a caller writes by omitting the field (§4.1, step 1), and the
 * empty text reads as it. Otherwise {@code toString()} is §4.1.2's text: the members separated by {@code ", "}, each
 * its key and, unless its value is an Item of the Boolean true, {@code =} and the value, as {@code u=3, i}.
 *
 * <p>{@link #parse}, {@link #tryParse} and {@link #isValid} read a field defined as a Dictionary, a text of at most
 * 32,768 code points; {@link #parser()} builds a {@link StructuredFieldParser} that holds a text to other bounds.
 * <b>A field sent on several lines is read once its lines are joined</b>, each after the first preceded by
 * {@code ", "}, as RFC 9651 §4.2 requires: a read of one line cannot know there were others, and would answer part of
 * the Dictionary.
 */
public final class SfDictionary {

    private static final SfDictionary EMPTY = new SfDictionary(new LinkedHashMap<>());

    private final Keyed<Member> keyed;

    /** {@code map} is this one's own, its keys already judged. */
    SfDictionary(LinkedHashMap<String, Member> map) {
        this.keyed = new Keyed<>(map);
    }

    /** The Dictionary with no members. */
    public static SfDictionary of() {
        return EMPTY;
    }

    /**
     * The Dictionary of {@code members}, in its order, copied.
     *
     * @throws StructuredFieldValueException {@code KEY}, if a key is not one §4.1.1.3 writes
     * @throws NullPointerException if the map, a key or a member is null
     */
    public static SfDictionary of(SequencedMap<String, ? extends Member> members) {
        return members.isEmpty() ? EMPTY : new SfDictionary(Keyed.judged(members));
    }

    /**
     * This Dictionary with {@code key} given {@code member}: in its place where this holds the key, as a read keeps a
     * key given twice (§4.2.2), and otherwise after the others. This is left as it was. Each call copies the
     * Dictionary, so a caller with many members builds a map and calls {@link #of(SequencedMap)}.
     *
     * @throws StructuredFieldValueException {@code KEY}, if {@code key} is not one §4.1.1.3 writes
     * @throws NullPointerException if an argument is null
     */
    public SfDictionary with(String key, Member member) {
        return new SfDictionary(keyed.with(key, member));
    }

    /**
     * The Dictionary {@code text} spells, read by §4.2 as a field of type {@code dictionary}, in 32,768 code points or
     * fewer. The empty text, and one of spaces, is the Dictionary with no members.
     *
     * @throws StructuredFieldConstraintException if the text is longer than that, whether or not it is a Dictionary
     * @throws StructuredFieldSyntaxException if it is not a Dictionary
     * @throws NullPointerException if {@code text} is null
     */
    public static SfDictionary parse(CharSequence text) {
        return StructuredFieldParser.DICTIONARY.parse(text);
    }

    /** The Dictionary {@code text} spells, or empty where {@link #parse} would refuse it. */
    public static Optional<SfDictionary> tryParse(CharSequence text) {
        return StructuredFieldParser.DICTIONARY.tryParse(text);
    }

    /** Whether {@link #parse} would return a Dictionary. */
    public static boolean isValid(CharSequence text) {
        return StructuredFieldParser.DICTIONARY.isValid(text);
    }

    /** A builder of a parser of Dictionaries, which may hold a text to other bounds on its length. */
    public static StructuredFieldParser.Builder<SfDictionary> parser() {
        return new StructuredFieldParser.Builder<>(FieldType.DICTIONARY);
    }

    /** The number of members. */
    public int size() {
        return keyed.size();
    }

    /**
     * The member {@code key}, or empty where there is none. A key is compared character for character, and holds no
     * capital.
     *
     * @throws NullPointerException if {@code key} is null
     */
    public Optional<Member> get(String key) {
        return keyed.get(key);
    }

    /**
     * The key of the member at {@code index}, from 0.
     *
     * @throws IndexOutOfBoundsException if {@code index} is not below {@link #size()}
     */
    public String key(int index) {
        return keyed.key(index);
    }

    /**
     * The member at {@code index}, from 0.
     *
     * @throws IndexOutOfBoundsException if {@code index} is not below {@link #size()}
     */
    public Member value(int index) {
        return keyed.value(index);
    }

    /** The members in their order, as a map that cannot be changed. */
    public SequencedMap<String, Member> asMap() {
        return keyed.asMap();
    }

    /** Two Dictionaries are equal where they hold equal members under the same keys in the same order. */
    @Override
    public boolean equals(Object other) {
        return other instanceof SfDictionary that && keyed.equals(that.keyed);
    }

    @Override
    public int hashCode() {
        return keyed.hashCode();
    }

    /** §4.1.2's text, and the empty text for no members. */
    @Override
    public String toString() {
        StringBuilder output = new StringBuilder();
        Writer.dictionary(this, output);
        return output.toString();
    }
}
