package io.ltr8.http.structured;

/**
 * A Boolean (RFC 9651 §3.3.6). {@code toString()} is §4.1.9's text, {@code ?1} or {@code ?0}. A parameter or a
 * Dictionary member whose value is the Boolean true is written as its key alone (§4.1.1.2, §4.1.2).
 *
 * @param value the truth
 */
public record SfBoolean(boolean value) implements BareItem {

    /** The true a parameter and a Dictionary member written as a key alone hold, read once. */
    static final SfBoolean TRUE = new SfBoolean(true);
    static final SfBoolean FALSE = new SfBoolean(false);

    @Override
    public String toString() {
        return value ? "?1" : "?0";
    }
}
