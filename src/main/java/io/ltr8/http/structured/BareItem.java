package io.ltr8.http.structured;

/**
 * A bare item of RFC 9651 (§3.3): the value of an {@link SfItem} and of a parameter, one of the eight types, so that a
 * caller switches over them with no {@code default}:
 *
 * <pre>{@code
 * String said = switch (item.bareItem()) {
 *     case SfInteger(long value) -> "the Integer " + value;
 *     case SfDecimal(BigDecimal value) -> "the Decimal " + value;
 *     case SfString(String value) -> "a String of " + value.length();
 *     case SfToken(String value) -> "the Token " + value;
 *     case SfByteSequence bytes -> "a Byte Sequence of " + bytes.length() + " octets";
 *     case SfBoolean(boolean value) -> "the Boolean " + value;
 *     case SfDate(Instant value) -> "the Date " + value;
 *     case SfDisplayString(String value) -> "a Display String of " + value.length();
 * };
 * }</pre>
 *
 * <p>Each holds the JDK's own type for its value where one holds it exactly, and is a type of its own so that a
 * String, a Token and a Display String, all text, stay apart, as RFC 9651's Appendix B asks. Each refuses, as it is
 * made, a value §4.1 could not write, with a {@link StructuredFieldValueException}; its {@code toString()} is the text
 * §4.1.3.1 writes for it. A new type of bare item, which a later RFC may define, is a change a caller sees: it breaks
 * a switch with no {@code default}.
 */
public sealed interface BareItem
        permits SfInteger, SfDecimal, SfString, SfToken, SfByteSequence, SfBoolean, SfDate, SfDisplayString {

    /** The text §4.1.3.1 writes for this bare item. */
    @Override
    String toString();
}
