package io.ltr8.http.structured;

/**
 * RFC 9651 §4.1, the serializing algorithms, each step as the RFC states it. No step fails: every value was judged as
 * it was made, by the judgements §4.1 makes, so what fails serialization was refused then.
 */
final class Writer {

    private Writer() {
    }

    /** §4.1.1: and the empty text for no members, the field omitted (§4.1, step 1). */
    static void list(SfList list, StringBuilder output) {
        boolean first = true;
        for (Member member : list.members()) {
            if (!first) {
                output.append(", ");
            }
            first = false;
            member(member, output);
        }
    }

    private static void member(Member member, StringBuilder output) {
        switch (member) {
            case InnerList innerList -> innerList(innerList, output);
            case SfItem item -> item(item, output);
        }
    }

    /** §4.1.1.1. */
    static void innerList(InnerList innerList, StringBuilder output) {
        output.append('(');
        boolean first = true;
        for (SfItem item : innerList.items()) {
            if (!first) {
                output.append(' ');
            }
            first = false;
            item(item, output);
        }
        output.append(')');
        parameters(innerList.parameters(), output);
    }

    /** §4.1.1.2. */
    static void parameters(Parameters parameters, StringBuilder output) {
        for (int i = 0; i < parameters.size(); i++) {
            output.append(';').append(parameters.key(i));
            BareItem value = parameters.value(i);
            if (!isTrue(value)) {
                output.append('=').append(value);
            }
        }
    }

    /** §4.1.2: and the empty text for no members, the field omitted (§4.1, step 1). */
    static void dictionary(SfDictionary dictionary, StringBuilder output) {
        for (int i = 0; i < dictionary.size(); i++) {
            if (i > 0) {
                output.append(", ");
            }
            output.append(dictionary.key(i));
            Member member = dictionary.value(i);
            if (member instanceof SfItem item && isTrue(item.bareItem())) {
                parameters(item.parameters(), output);
            } else {
                output.append('=');
                member(member, output);
            }
        }
    }

    /** §4.1.3: the bare item writes itself, by §4.1.3.1. */
    static void item(SfItem item, StringBuilder output) {
        output.append(item.bareItem());
        parameters(item.parameters(), output);
    }

    private static boolean isTrue(BareItem value) {
        return value instanceof SfBoolean(boolean truth) && truth;
    }
}
