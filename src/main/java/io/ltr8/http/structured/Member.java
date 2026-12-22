package io.ltr8.http.structured;

/**
 * A member of an {@link SfList}, or the value of a member of an {@link SfDictionary} (RFC 9651 §3.1, §3.2): an
 * {@link SfItem} or an {@link InnerList}, so that a caller switches over the two with no {@code default}:
 *
 * <pre>{@code
 * switch (member) {
 *     case SfItem(BareItem bareItem, Parameters parameters) -> ...
 *     case InnerList(List<SfItem> items, Parameters parameters) -> ...
 * }
 * }</pre>
 */
public sealed interface Member permits SfItem, InnerList {

    /** The member's Parameters. */
    Parameters parameters();
}
