package io.ltr8.http.structured;

/** RFC 9651 §4.2's {@code field_type}: the top-level type a field is defined as, which a read is told. */
enum FieldType {
    ITEM, LIST, DICTIONARY
}
