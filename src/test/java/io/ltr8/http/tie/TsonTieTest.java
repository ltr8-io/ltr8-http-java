package io.ltr8.http.tie;

import static java.lang.invoke.MethodType.methodType;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.ltr8.http.Accept;
import io.ltr8.http.AcceptConstraintException;
import io.ltr8.http.AcceptFormat;
import io.ltr8.http.HeldMediaTypes;
import io.ltr8.http.MediaRange;
import io.ltr8.http.MediaType;
import io.ltr8.http.MediaTypeConstraintException;
import io.ltr8.http.MediaTypeFormat;
import io.ltr8.http.MediaTypeSyntaxException;
import io.ltr8.http.MediaTypeValue;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * A caller shaped as TSON's tie: a type's facets, as TSON's {@code MediaTypeType} holds them, made into one configured
 * format, and a field's Java type bound to method handles on it, {@code (CharSequence)T} and
 * {@code (StringBuilder,T)void}, by rule and with no table: the read is {@code read} and the type's simple name, so
 * {@code readMediaType}, {@code readAccept}, {@code readMediaRange} and {@code readString}; the write is {@code write}
 * of the type. A type of the caller's own is read through {@code readValue} with its value function inserted when the
 * tie is made, and written through the write of its parts, the record's components, in order. No part of it is the
 * library's, and nothing of TSON is used. TSON has no type of an {@code Accept} field; {@code AcceptType} is this
 * test's, of the shape of a type bounded by its length alone.
 */
class TsonTieTest {

    // The facets, as TSON's record holds them, but for its type chain and its pinned spec.

    record MediaTypeType(boolean allowParameters, Optional<List<String>> types, Optional<List<String>> suffixes) {
    }

    record AcceptType(Optional<Long> minLength, Optional<Long> maxLength) {
    }

    // The facets made into one configured format.

    static MediaTypeFormat configure(MediaTypeType facets) {
        MediaTypeFormat.Builder builder = MediaTypeFormat.builder().allowParameters(facets.allowParameters());
        facets.types().ifPresent(builder::types);
        facets.suffixes().ifPresent(builder::suffixes);
        return builder.build();
    }

    static AcceptFormat configure(AcceptType facets) {
        AcceptFormat.Builder builder = AcceptFormat.builder();
        facets.minLength().ifPresent(length -> builder.minLength(Math.toIntExact(length)));
        facets.maxLength().ifPresent(length -> builder.maxLength(Math.toIntExact(length)));
        return builder.build();
    }

    // The tie: a Java type to its read and its write, each a method handle bound to the format.

    record Tie(MethodHandle read, MethodHandle write) {
    }

    private static final MethodHandles.Lookup PUBLIC = MethodHandles.publicLookup();

    /** The name of the read of {@code type}, by the one rule: {@code read} and the type's simple name. */
    private static String readOf(Class<?> type) {
        String name = type.getSimpleName();
        return "read" + Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    /**
     * The read and the write of {@code type} on {@code format}, found by name and type alone. A type the format does
     * not read is refused here, at configuration, and not at a read.
     */
    static Tie tie(Object format, Class<?> type) throws ReflectiveOperationException {
        Class<?> of = format.getClass();
        MethodHandle read = PUBLIC.findVirtual(of, readOf(type), methodType(type, CharSequence.class)).bindTo(format);
        MethodHandle write = PUBLIC.findVirtual(of, "write", methodType(void.class, StringBuilder.class, type))
                .bindTo(format);
        return new Tie(read, write);
    }

    /**
     * The read and the write of a record of the caller's own: {@code readValue} of the format's value function that
     * {@code value} is, inserted here, and the write of the record's components, in order, as the value function is
     * handed them.
     */
    static Tie tieRecord(Object format, Class<? extends Record> type, Object value, MethodHandles.Lookup lookup)
            throws ReflectiveOperationException {
        Class<?> of = format.getClass();
        Method readValue = null;
        for (Method method : of.getMethods()) {
            if (method.getName().equals("readValue") && method.getParameterCount() == 2
                    && method.getParameterTypes()[0] == CharSequence.class
                    && method.getParameterTypes()[1].isInstance(value)) {
                readValue = method;
            }
        }
        if (readValue == null) {
            throw new NoSuchMethodException("no readValue of " + of.getSimpleName() + " takes " + value);
        }
        MethodHandle read = MethodHandles.insertArguments(PUBLIC.unreflect(readValue).bindTo(format), 1, value)
                .asType(methodType(type, CharSequence.class));
        RecordComponent[] components = type.getRecordComponents();
        Class<?>[] parts = new Class<?>[components.length + 1];
        parts[0] = StringBuilder.class;
        MethodHandle[] accessors = new MethodHandle[components.length];
        int[] reorder = new int[components.length + 1];
        for (int i = 0; i < components.length; i++) {
            parts[i + 1] = components[i].getType();
            accessors[i] = lookup.unreflect(components[i].getAccessor());
            reorder[i + 1] = 1;
        }
        MethodHandle byParts = PUBLIC.findVirtual(of, "write", methodType(void.class, parts)).bindTo(format);
        MethodHandle write = MethodHandles.permuteArguments(MethodHandles.filterArguments(byParts, 1, accessors),
                methodType(void.class, StringBuilder.class, type), reorder);
        return new Tie(read, write);
    }

    // The tie in use.

    /** TSON's {@code media_type}: no parameters, its {@code allow_parameters} false unless set. */
    private static final MediaTypeType MEDIA_TYPE = new MediaTypeType(false, Optional.empty(), Optional.empty());
    private static final AcceptType ANY_ACCEPT = new AcceptType(Optional.empty(), Optional.empty());

    @Test
    void eachHandleIsOfTheExactType() throws ReflectiveOperationException {
        Object[][] ties = {{MediaType.class, configure(MEDIA_TYPE)}, {String.class, configure(MEDIA_TYPE)},
            {Accept.class, configure(ANY_ACCEPT)}, {MediaRange.class, configure(ANY_ACCEPT)},
            {String.class, configure(ANY_ACCEPT)}};
        for (Object[] each : ties) {
            Class<?> type = (Class<?>) each[0];
            Tie tie = tie(each[1], type);
            assertEquals(methodType(type, CharSequence.class), tie.read().type());
            assertEquals(methodType(void.class, StringBuilder.class, type), tie.write().type());
        }
        assertThrows(NoSuchMethodException.class, () -> tie(configure(MEDIA_TYPE), Accept.class),
                "a type the format does not read is refused at configuration");
        assertThrows(NoSuchMethodException.class, () -> tie(configure(ANY_ACCEPT), MediaType.class));
    }

    @Test
    void aMediaTypeFieldReadsAndWritesAMediaType() throws Throwable {
        MediaTypeType facets = new MediaTypeType(true, Optional.of(List.of("application")),
                Optional.of(List.of("json")));
        Tie tie = tie(configure(facets), MediaType.class);
        MediaType read = (MediaType) tie.read().invokeExact((CharSequence) "Application/LD+JSON; Profile=\"a b\"");
        assertEquals("application/ld+json;profile=\"a b\"", read.toString());
        StringBuilder sink = new StringBuilder();
        tie.write().invokeExact(sink, read);
        assertEquals("application/ld+json;profile=\"a b\"", sink.toString(), "a write is the canonical text");
        MediaTypeConstraintException refused = assertThrows(MediaTypeConstraintException.class, () -> {
            MediaType unused = (MediaType) tie.read().invokeExact((CharSequence) "text/json");
        });
        assertEquals(MediaTypeConstraintException.Constraint.TYPES, refused.constraint());
        StringBuilder untouched = new StringBuilder("x");
        MediaType xml = MediaTypeFormat.STANDARD.readMediaType("application/xml");
        assertThrows(MediaTypeConstraintException.class, () -> {
            tie.write().invokeExact(untouched, xml);
        });
        assertEquals("x", untouched.toString(), "a refused write appends nothing");
        Tie bare = tie(configure(MEDIA_TYPE), MediaType.class);
        assertThrows(MediaTypeConstraintException.class, () -> {
            bare.write().invokeExact(new StringBuilder(), read);
        }, "TSON's media_type refuses parameters");
    }

    /** A {@code String} field keeps the text as given: every option judges it, and its write appends it. */
    @Test
    void aStringFieldIsJudgedByEveryOptionAndKeptAsGiven() throws Throwable {
        Tie text = tie(configure(MEDIA_TYPE), String.class);
        String read = (String) text.read().invokeExact((CharSequence) "Text/HTML");
        assertEquals("Text/HTML", read);
        StringBuilder sink = new StringBuilder();
        text.write().invokeExact(sink, read);
        assertEquals("Text/HTML", sink.toString());
        MediaTypeSyntaxException refused = assertThrows(MediaTypeSyntaxException.class, () -> {
            text.write().invokeExact(sink, "text/*");
        });
        assertEquals(MediaTypeSyntaxException.Reason.MEDIA_RANGE, refused.reason());
        assertEquals(5, refused.index());
        assertThrows(MediaTypeConstraintException.class, () -> {
            text.write().invokeExact(sink, "text/html;charset=utf-8");
        });
        assertEquals("Text/HTML", sink.toString());
    }

    @Test
    void anAcceptFieldReadsAndWritesItsValueAndARangeAlone() throws Throwable {
        AcceptFormat format = configure(new AcceptType(Optional.empty(), Optional.of(30L)));
        Tie accept = tie(format, Accept.class);
        Accept read = (Accept) accept.read().invokeExact((CharSequence) "text/html,*/*;Q=0.8");
        StringBuilder sink = new StringBuilder();
        accept.write().invokeExact(sink, read);
        assertEquals("text/html, */*;q=0.8", sink.toString());
        Accept longer = AcceptFormat.STANDARD.readAccept("application/json, application/xml;q=0.9");
        StringBuilder untouched = new StringBuilder();
        AcceptConstraintException refused = assertThrows(AcceptConstraintException.class, () -> {
            accept.write().invokeExact(untouched, longer);
        });
        assertEquals(30, refused.bound());
        assertEquals("", untouched.toString());
        Tie range = tie(format, MediaRange.class);
        MediaRange one = (MediaRange) range.read().invokeExact((CharSequence) "Text/*;q=0.250");
        sink.setLength(0);
        range.write().invokeExact(sink, one);
        assertEquals("text/*;q=0.25", sink.toString());
    }

    /**
     * A media type as the caller holds it: the text it was spelled in, copied, and where its components stand, the
     * parts a {@link MediaTypeValue} is handed. The sequence a value function is handed is not kept past the call, so
     * the function copies the range and moves the parts with it.
     */
    record Spelled(CharSequence text, int from, int to, int slash, int subtypeEnd) {
    }

    private static final MediaTypeValue<Spelled> SPELLED = (text, from, to, slash, subtypeEnd) -> new Spelled(
            text.subSequence(from, to).toString(), 0, to - from, slash - from, subtypeEnd - from);

    @Test
    void aTypeOfTheCallersOwnIsReadThroughItsValueFunctionAndWrittenByItsParts() throws Throwable {
        MediaTypeFormat format = configure(new MediaTypeType(true, Optional.empty(), Optional.of(List.of("json"))));
        Tie spelled = tieRecord(format, Spelled.class, SPELLED, MethodHandles.lookup());
        assertEquals(methodType(Spelled.class, CharSequence.class), spelled.read().type());
        assertEquals(methodType(void.class, StringBuilder.class, Spelled.class), spelled.write().type());
        Spelled read = (Spelled) spelled.read().invokeExact((CharSequence) "Application/JSON ; charset=UTF-8");
        assertEquals(new Spelled("Application/JSON ; charset=UTF-8", 0, 32, 11, 16), read);
        StringBuilder sink = new StringBuilder();
        spelled.write().invokeExact(sink, read);
        assertEquals("Application/JSON ; charset=UTF-8", sink.toString(), "the caller's spelling goes both ways");
        assertThrows(IllegalArgumentException.class, () -> {
            spelled.write().invokeExact(new StringBuilder(), new Spelled("a/json", 0, 6, 2, 6));
        }, "a part no read hands a value function is the caller's error");
        assertThrows(MediaTypeConstraintException.class, () -> {
            spelled.write().invokeExact(new StringBuilder(), new Spelled("a/xml", 0, 5, 1, 5));
        });

        // The library's own value function is one more: the instance held, where one is.
        MethodHandle held = MethodHandles.insertArguments(PUBLIC.findVirtual(MediaTypeFormat.class, "readValue",
                methodType(Object.class, CharSequence.class, MediaTypeValue.class)).bindTo(format), 1,
                HeldMediaTypes.COMMON).asType(methodType(MediaType.class, CharSequence.class));
        MediaType common = (MediaType) held.invokeExact((CharSequence) "Application/JSON");
        assertEquals(HeldMediaTypes.COMMON.mediaTypes().stream().filter(common::equals).findFirst().orElseThrow(),
                common);
        assertThrows(NoSuchMethodException.class, () -> tieRecord(configure(ANY_ACCEPT), Spelled.class, SPELLED,
                MethodHandles.lookup()), "a format with no value function is refused at configuration");
    }
}
