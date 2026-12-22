package io.ltr8.http.structured;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.SequencedMap;

/**
 * The ordered map of {@link Parameters} and of {@link SfDictionary}: keys judged by §4.1.1.3, in the order they were
 * given, each once, read by key and by index (§3.1.2, §3.2). It is no {@code Map}, whose equality ignores order: two
 * are equal where their keys and values are, in the same order, as their texts are.
 */
final class Keyed<V> {

    private final SequencedMap<String, V> map;
    private final List<String> keys;

    /** {@code map} is this one's own, its keys already judged; it is never written to after. */
    Keyed(LinkedHashMap<String, V> map) {
        this.map = Collections.unmodifiableSequencedMap(map);
        this.keys = List.copyOf(map.keySet());
    }

    /** A copy of {@code entries}, each key judged, each value not null. */
    static <V> LinkedHashMap<String, V> judged(SequencedMap<String, ? extends V> entries) {
        LinkedHashMap<String, V> map = LinkedHashMap.newLinkedHashMap(entries.size());
        entries.forEach((key, value) -> map.put(Rfc9651.key(Objects.requireNonNull(key, "key")),
                Objects.requireNonNull(value, "value")));
        return map;
    }

    /** A copy with {@code key} given {@code value}: in its place where it is held, and otherwise last. */
    LinkedHashMap<String, V> with(String key, V value) {
        LinkedHashMap<String, V> copy = LinkedHashMap.newLinkedHashMap(map.size() + 1);
        copy.putAll(map);
        copy.put(Rfc9651.key(Objects.requireNonNull(key, "key")), Objects.requireNonNull(value, "value"));
        return copy;
    }

    int size() {
        return keys.size();
    }

    Optional<V> get(String key) {
        return Optional.ofNullable(map.get(Objects.requireNonNull(key, "key")));
    }

    String key(int index) {
        return keys.get(index);
    }

    V value(int index) {
        return map.get(keys.get(index));
    }

    SequencedMap<String, V> asMap() {
        return map;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Keyed<?> that && keys.equals(that.keys) && map.equals(that.map);
    }

    @Override
    public int hashCode() {
        return 31 * keys.hashCode() + map.hashCode();
    }
}
