package io.ltr8.http;

/**
 * Makes the value of a media type a read admits, from the text and the ranges of its components: given to
 * {@link MediaTypeFormat#readValue(CharSequence, MediaTypeValue)} at the read, so that the caller decides what is built.
 * {@code MediaType::of} is one, and {@link HeldMediaTypes} another.
 *
 * <p>A read calls it once for a text it admits, after the text is read and the format's options are judged, and
 * never for a text it refuses. A function that captures nothing and returns an instance it holds, comparing the
 * components in place, makes a read that allocates nothing. The sequence must not be retained past the call. The
 * parts it is handed are those {@link MediaTypeFormat#write(StringBuilder, CharSequence, int, int, int, int)} writes.
 *
 * @param <T> the value the read returns
 */
@FunctionalInterface
public interface MediaTypeValue<T> {

    /**
     * The value of the media type that {@code text} spells over {@code [from, to)}: its type is
     * {@code [from, slash)}, its subtype {@code [slash + 1, subtypeEnd)}, and its parameters, where it has any,
     * {@code [subtypeEnd, to)}. What it returns is the read's result. A value function may not answer null: every read
     * through it, {@code readValue} and {@code tryReadValue} alike, throws a {@link NullPointerException} whose message
     * is {@code the value function answered null}.
     */
    T of(CharSequence text, int from, int to, int slash, int subtypeEnd);
}
