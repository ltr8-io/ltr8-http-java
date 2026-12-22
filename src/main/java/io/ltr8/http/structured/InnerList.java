package io.ltr8.http.structured;

import java.util.List;
import java.util.Objects;

/**
 * An Inner List (RFC 9651 §3.1.1): zero or more {@link SfItem}s and Parameters of its own, a member of a List or the
 * value of a Dictionary's member. It holds Items alone, so no list is nested deeper. {@code toString()} is §4.1.1.1's
 * text: {@code (}, the Items separated by one space, {@code )} and the Parameters, as {@code (1 2);a}.
 *
 * @param items the Items, in order, a list that cannot be changed
 * @param parameters the Inner List's own Parameters
 */
public record InnerList(List<SfItem> items, Parameters parameters) implements Member {

    /**
     * The Inner List of a copy of {@code items} and of {@code parameters}.
     *
     * @throws NullPointerException if an argument or an Item is null
     */
    public InnerList {
        items = List.copyOf(items);
        Objects.requireNonNull(parameters, "parameters");
    }

    /** The Inner List of {@code items}, with no Parameters. */
    public static InnerList of(SfItem... items) {
        return new InnerList(List.of(items), Parameters.of());
    }

    @Override
    public String toString() {
        StringBuilder output = new StringBuilder();
        Writer.innerList(this, output);
        return output.toString();
    }
}
