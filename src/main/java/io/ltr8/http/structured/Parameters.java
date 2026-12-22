package io.ltr8.http.structured;

import java.util.LinkedHashMap;
import java.util.Optional;
import java.util.SequencedMap;

/**
 * The Parameters of an {@link SfItem} or an {@link InnerList} (RFC 9651 §3.1.2): an ordered map of keys to bare items,
 * each key once, which cannot be changed. A parameter is read by its key, {@link #get}, and by its index,
 * {@link #key(int)} and {@link #value(int)}, as §3.1.2 asks; {@link #asMap()} is the JDK's ordered map of them, to
 * iterate. A key is a lower-case letter or {@code *}, then lower-case letters, digits, {@code _}, {@code -}, {@code .}
 * and {@code *}.
 *
 * <p>Order is part of the value: two Parameters are equal where they hold the same keys with equal values in the same
 * order, as their texts are the same. So it is no {@code Map}, whose equality ignores order. {@code toString()} is
 * §4.1.1.2's text: for each, {@code ;}, the key, and {@code =} and the value unless the value is the Boolean true,
 * as {@code ;a=1;b}; the empty Parameters write nothing.
 */
public final class Parameters {

    private static final Parameters EMPTY = new Parameters(new LinkedHashMap<>());

    private final Keyed<BareItem> keyed;

    /** {@code map} is this one's own, its keys already judged. */
    Parameters(LinkedHashMap<String, BareItem> map) {
        this.keyed = new Keyed<>(map);
    }

    /** The Parameters with none. */
    public static Parameters of() {
        return EMPTY;
    }

    /**
     * The Parameters of {@code parameters}, in its order, copied.
     *
     * @throws StructuredFieldValueException {@code KEY}, if a key is not one §4.1.1.3 writes
     * @throws NullPointerException if the map, a key or a value is null
     */
    public static Parameters of(SequencedMap<String, ? extends BareItem> parameters) {
        return parameters.isEmpty() ? EMPTY : new Parameters(Keyed.judged(parameters));
    }

    /**
     * These Parameters with {@code key} given {@code value}: in its place where this holds the key, as a read keeps a
     * key given twice (§4.2.3.2), and otherwise after the others. This is left as it was. Each call copies the
     * Parameters, so a caller with many builds a map and calls {@link #of(SequencedMap)}.
     *
     * @throws StructuredFieldValueException {@code KEY}, if {@code key} is not one §4.1.1.3 writes
     * @throws NullPointerException if an argument is null
     */
    public Parameters with(String key, BareItem value) {
        return new Parameters(keyed.with(key, value));
    }

    /** The number of parameters. */
    public int size() {
        return keyed.size();
    }

    /**
     * The value of the parameter {@code key}, or empty where there is none. A key is compared character for character,
     * and holds no capital.
     *
     * @throws NullPointerException if {@code key} is null
     */
    public Optional<BareItem> get(String key) {
        return keyed.get(key);
    }

    /**
     * The key of the parameter at {@code index}, from 0.
     *
     * @throws IndexOutOfBoundsException if {@code index} is not below {@link #size()}
     */
    public String key(int index) {
        return keyed.key(index);
    }

    /**
     * The value of the parameter at {@code index}, from 0.
     *
     * @throws IndexOutOfBoundsException if {@code index} is not below {@link #size()}
     */
    public BareItem value(int index) {
        return keyed.value(index);
    }

    /** The parameters in their order, as a map that cannot be changed. */
    public SequencedMap<String, BareItem> asMap() {
        return keyed.asMap();
    }

    /** Two Parameters are equal where they hold equal parameters in the same order. */
    @Override
    public boolean equals(Object other) {
        return other instanceof Parameters that && keyed.equals(that.keyed);
    }

    @Override
    public int hashCode() {
        return keyed.hashCode();
    }

    /** §4.1.1.2's text: nothing for no parameters. */
    @Override
    public String toString() {
        StringBuilder output = new StringBuilder();
        Writer.parameters(this, output);
        return output.toString();
    }
}
