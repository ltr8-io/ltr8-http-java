package io.ltr8.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Each format's members, by the one rule: {@code read} and the host type's simple name for each type the library
 * answers, {@code readString} for the text as given, {@code readValue} for a caller's value function, given at the
 * read; {@code tryRead} of each, {@code isValid}, and {@code write} of each type, of the parts a value function is
 * handed, and of a {@code String}. A builder states the options and the two refusals, and nothing else; a refusal
 * answers the exception to throw, and has no default and no factory of functions.
 */
class FormatSurfaceTest {

    private static final String SEQUENCE = "(CharSequence)";
    private static final String RANGE = "(CharSequence,int,int)";

    private static Set<String> reads(String name, String... more) {
        Set<String> members = new TreeSet<>(Set.of(name + SEQUENCE, name + RANGE));
        String tryName = "tryR" + name.substring(1);
        members.add(tryName + SEQUENCE);
        members.add(tryName + RANGE);
        members.addAll(List.of(more));
        return members;
    }

    @Test
    void theMediaTypeFormatHasExactlyTheMembersOfTheRule() {
        Set<String> members = new TreeSet<>();
        members.addAll(reads("readMediaType"));
        members.addAll(reads("readString"));
        members.addAll(Set.of("readValue(CharSequence,MediaTypeValue)", "readValue(CharSequence,int,int,MediaTypeValue)",
                "tryReadValue(CharSequence,MediaTypeValue)", "tryReadValue(CharSequence,int,int,MediaTypeValue)",
                "isValid(CharSequence)", "isValid(CharSequence,int,int)", "write(StringBuilder,MediaType)",
                "write(StringBuilder,CharSequence,int,int,int,int)", "write(StringBuilder,String)",
                "isWritable(MediaType)", "isWritable(CharSequence)", "isWritable(CharSequence,int,int,int,int)",
                "minLength()", "maxLength()", "maxLengthCeiling()", "refuseParameters()", "types()", "suffixes()",
                "builder()", "field STANDARD"));
        assertEquals(members, publicMembers(MediaTypeFormat.class));
        assertEquals(Set.of("minLength(long)", "maxLength(long)", "refuseParameters(boolean)", "types(Collection)",
                "types(String[])", "suffixes(Collection)", "suffixes(String[])", "readRefusal(ReadRefusal)",
                "writeRefusal(WriteRefusal)", "build()"), publicMembers(MediaTypeFormat.Builder.class));
        // the format after the text and its range, and the figures after the constraint
        assertEquals(Set.of("syntax(CharSequence,int,int,MediaTypeFormat,Reason,int)",
                "length(CharSequence,int,int,MediaTypeFormat,Constraint,long,long)",
                "constraint(CharSequence,int,int,MediaTypeFormat,Constraint,int,int)", "throwing()"),
                publicMembers(MediaTypeFormat.ReadRefusal.class));
        // text-only and whole: no method is handed a MediaType or a range, and a length is handed no text
        assertEquals(Set.of("syntax(CharSequence,MediaTypeFormat,Reason,int)",
                "length(MediaTypeFormat,Constraint,long,long)",
                "constraint(CharSequence,MediaTypeFormat,Constraint,int,int)", "throwing()"),
                publicMembers(MediaTypeFormat.WriteRefusal.class));
    }

    /**
     * An accessor answers what holds in the format: each bound on the length in force, its default included, as a
     * {@code long}; and an {@code Optional} where an unset option is no restriction, the lists.
     */
    @Test
    void anAccessorAnswersWhatHoldsInTheFormat() throws NoSuchMethodException {
        for (Class<?> format : List.of(MediaTypeFormat.class, AcceptFormat.class)) {
            assertEquals(long.class, format.getMethod("minLength").getReturnType());
            assertEquals(long.class, format.getMethod("maxLength").getReturnType());
            assertEquals(long.class, format.getMethod("maxLengthCeiling").getReturnType());
        }
        assertEquals(Optional.class, MediaTypeFormat.class.getMethod("types").getReturnType());
        assertEquals(Optional.class, MediaTypeFormat.class.getMethod("suffixes").getReturnType());
        assertEquals(boolean.class, MediaTypeFormat.class.getMethod("refuseParameters").getReturnType());
    }

    /**
     * A caller that binds by signature finds, for each host type {@code T}, exactly one read {@code (CharSequence)T},
     * one ranged read {@code (CharSequence,int,int)T} and one write {@code (StringBuilder,T)void}, so that no name is
     * needed to choose between them.
     */
    @Test
    void eachHostTypeHasOneReadAndOneWriteOfTheTiesShape() {
        for (Class<?> type : List.of(MediaType.class, String.class)) {
            assertEquals(1, shaped(MediaTypeFormat.class, type, CharSequence.class), type::toString);
            assertEquals(1, shaped(MediaTypeFormat.class, type, CharSequence.class, int.class, int.class),
                    type::toString);
            assertEquals(1, shaped(MediaTypeFormat.class, void.class, StringBuilder.class, type), type::toString);
        }
        for (Class<?> type : List.of(Accept.class, MediaRange.class, String.class)) {
            assertEquals(1, shaped(AcceptFormat.class, type, CharSequence.class), type::toString);
            assertEquals(1, shaped(AcceptFormat.class, type, CharSequence.class, int.class, int.class), type::toString);
            assertEquals(1, shaped(AcceptFormat.class, void.class, StringBuilder.class, type), type::toString);
        }
    }

    private static long shaped(Class<?> format, Class<?> returned, Class<?>... parameters) {
        return Stream.of(format.getMethods()).filter(m -> !Modifier.isStatic(m.getModifiers())
                && m.getReturnType() == returned && Arrays.equals(m.getParameterTypes(), parameters)).count();
    }

    @Test
    void theAcceptFormatHasExactlyTheMembersOfTheRule() {
        Set<String> members = new TreeSet<>();
        members.addAll(reads("readAccept"));
        members.addAll(reads("readMediaRange"));
        members.addAll(reads("readString"));
        members.addAll(Set.of("isValid(CharSequence)", "isValid(CharSequence,int,int)",
                "isValidMediaRange(CharSequence)", "isValidMediaRange(CharSequence,int,int)",
                "write(StringBuilder,Accept)", "write(StringBuilder,MediaRange)", "write(StringBuilder,String)",
                "isWritable(Accept)", "isWritable(MediaRange)", "isWritable(CharSequence)", "minLength()", "maxLength()",
                "maxLengthCeiling()", "builder()", "field STANDARD"));
        assertEquals(members, publicMembers(AcceptFormat.class));
        assertEquals(Set.of("minLength(long)", "maxLength(long)", "readRefusal(ReadRefusal)",
                "writeRefusal(WriteRefusal)", "build()"), publicMembers(AcceptFormat.Builder.class));
        assertEquals(Set.of("syntax(CharSequence,int,int,AcceptFormat,Reason,int)",
                "length(CharSequence,int,int,AcceptFormat,Constraint,long,long)", "throwing()"),
                publicMembers(AcceptFormat.ReadRefusal.class));
        // text-only: no method is handed an Accept or a range, and a length is handed no text
        assertEquals(Set.of("syntax(CharSequence,AcceptFormat,Reason,int)", "length(AcceptFormat,Constraint,long,long)",
                "throwing()"), publicMembers(AcceptFormat.WriteRefusal.class));
    }

    /**
     * A refusal answers each kind itself, so none has a default, and none is a functional interface: a lambda of one
     * kind would be reached for another. Every format's builder is reached through {@code builder()} alone.
     */
    @Test
    void noRefusalHasADefaultAndNoFormatIsMadeOutsideThePackage() {
        for (Class<?> refusal : List.of(MediaTypeFormat.ReadRefusal.class, MediaTypeFormat.WriteRefusal.class,
                AcceptFormat.ReadRefusal.class, AcceptFormat.WriteRefusal.class)) {
            assertFalse(refusal.isAnnotationPresent(FunctionalInterface.class), refusal::toString);
            for (Method method : refusal.getDeclaredMethods()) {
                assertFalse(method.isDefault(), method::toString);
                assertTrue(Modifier.isStatic(method.getModifiers())
                        || method.getReturnType() == RuntimeException.class, method::toString);
            }
        }
        for (Class<?> type : List.of(MediaTypeFormat.class, MediaTypeFormat.Builder.class, AcceptFormat.class,
                AcceptFormat.Builder.class)) {
            assertTrue(Modifier.isFinal(type.getModifiers()), type::toString);
            for (Constructor<?> constructor : type.getDeclaredConstructors()) {
                assertTrue(Modifier.isPrivate(constructor.getModifiers()), constructor::toString);
            }
        }
    }

    /** The public members {@code type} declares, fields included, as name and parameter types. */
    static Set<String> publicMembers(Class<?> type) {
        Set<String> members = new TreeSet<>();
        for (Method method : type.getDeclaredMethods()) {
            if (Modifier.isPublic(method.getModifiers()) && !method.isSynthetic() && !method.isBridge()) {
                StringBuilder name = new StringBuilder(method.getName()).append('(');
                Class<?>[] parameters = method.getParameterTypes();
                for (int i = 0; i < parameters.length; i++) {
                    name.append(i == 0 ? "" : ",").append(parameters[i].getSimpleName());
                }
                members.add(name.append(')').toString());
            }
        }
        for (Field field : type.getDeclaredFields()) {
            if (Modifier.isPublic(field.getModifiers())) {
                members.add("field " + field.getName());
            }
        }
        return members;
    }
}
