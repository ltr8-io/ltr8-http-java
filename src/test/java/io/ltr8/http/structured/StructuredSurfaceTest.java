package io.ltr8.http.structured;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * The public surface of the structured fields' package is exactly the one listed here, kinds and members, so that
 * nothing is added unnoticed; a change to a public name is a change to the hub's {@code docs/surface.md} too.
 */
class StructuredSurfaceTest {

    private static final String PACKAGE = SfItem.class.getPackageName();

    @Test
    void theOnlyPublicTypesAreTheListed() throws Exception {
        Path root = Path.of(SfItem.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        Set<String> exported = new TreeSet<>();
        try (Stream<Path> files = Files.list(root.resolve(PACKAGE.replace('.', '/')))) {
            for (Path file : (Iterable<Path>) files::iterator) {
                String name = file.getFileName().toString();
                if (name.endsWith(".class") && !name.equals("package-info.class")) {
                    Class<?> type = Class.forName(PACKAGE + "." + name.substring(0, name.length() - 6));
                    if (accessible(type)) {
                        exported.add(type.getName().substring(PACKAGE.length() + 1));
                    }
                }
            }
        }
        assertEquals(new TreeSet<>(Set.of("BareItem", "SfInteger", "SfDecimal", "SfString", "SfToken",
                "SfByteSequence", "SfBoolean", "SfDate", "SfDisplayString", "Member", "SfItem", "InnerList",
                "Parameters", "SfList", "SfDictionary", "StructuredFieldParser", "StructuredFieldParser$Builder",
                "StructuredFieldParserException", "StructuredFieldSyntaxException",
                "StructuredFieldSyntaxException$Reason", "StructuredFieldConstraintException",
                "StructuredFieldConstraintException$Constraint", "StructuredFieldValueException",
                "StructuredFieldValueException$Reason")), exported);
    }

    /** The bare items are a sealed interface of eight records, and the members one of two. */
    @Test
    void theSumsAreSealedOverRecords() {
        assertTrue(BareItem.class.isSealed() && BareItem.class.isInterface());
        assertEquals(Set.of(SfInteger.class, SfDecimal.class, SfString.class, SfToken.class, SfByteSequence.class,
                SfBoolean.class, SfDate.class, SfDisplayString.class), Set.of(BareItem.class.getPermittedSubclasses()));
        assertTrue(Member.class.isSealed() && Member.class.isInterface());
        assertEquals(Set.of(SfItem.class, InnerList.class), Set.of(Member.class.getPermittedSubclasses()));
        Map<String, String> components = new TreeMap<>();
        for (Class<?> type : List.of(SfInteger.class, SfDecimal.class, SfString.class, SfToken.class,
                SfByteSequence.class, SfBoolean.class, SfDate.class, SfDisplayString.class, SfItem.class,
                InnerList.class, SfList.class)) {
            assertTrue(type.isRecord(), type::toString);
            StringJoiner joined = new StringJoiner(", ");
            for (RecordComponent component : type.getRecordComponents()) {
                joined.add(component.getGenericType().getTypeName().replace("java.lang.", "")
                        .replace("java.util.", "").replace("java.math.", "").replace("java.time.", "")
                        .replace(PACKAGE + ".", "") + " " + component.getName());
            }
            components.put(type.getSimpleName(), joined.toString());
        }
        assertEquals(new TreeMap<>(Map.ofEntries(Map.entry("SfInteger", "long value"),
                Map.entry("SfDecimal", "BigDecimal value"), Map.entry("SfString", "String value"),
                Map.entry("SfToken", "String value"), Map.entry("SfByteSequence", "byte[] value"),
                Map.entry("SfBoolean", "boolean value"), Map.entry("SfDate", "Instant value"),
                Map.entry("SfDisplayString", "String value"), Map.entry("SfItem", "BareItem bareItem, Parameters "
                        + "parameters"), Map.entry("InnerList", "List<SfItem> items, Parameters parameters"),
                Map.entry("SfList", "List<Member> members"))), components);
        assertFalse(Parameters.class.isRecord());
        assertFalse(SfDictionary.class.isRecord());
    }

    @Test
    void eachTypeHasExactlyTheListedMembers() {
        Map<Class<?>, Set<String>> members = Map.ofEntries(
                Map.entry(BareItem.class, Set.of("toString()")),
                Map.entry(SfInteger.class, Set.of("new SfInteger(long)", "value()", "toString()", "equals(Object)",
                        "hashCode()")),
                Map.entry(SfDecimal.class, Set.of("new SfDecimal(BigDecimal)", "value()", "toString()",
                        "equals(Object)", "hashCode()")),
                Map.entry(SfString.class, Set.of("new SfString(String)", "value()", "toString()", "equals(Object)",
                        "hashCode()")),
                Map.entry(SfToken.class, Set.of("new SfToken(String)", "value()", "toString()", "equals(Object)",
                        "hashCode()")),
                Map.entry(SfByteSequence.class, Set.of("new SfByteSequence(byte[])", "value()", "length()",
                        "octetAt(int)", "toString()", "equals(Object)", "hashCode()")),
                Map.entry(SfBoolean.class, Set.of("new SfBoolean(boolean)", "value()", "toString()",
                        "equals(Object)", "hashCode()")),
                Map.entry(SfDate.class, Set.of("new SfDate(Instant)", "value()", "toString()", "equals(Object)",
                        "hashCode()")),
                Map.entry(SfDisplayString.class, Set.of("new SfDisplayString(String)", "value()", "toString()",
                        "equals(Object)", "hashCode()")),
                Map.entry(Member.class, Set.of("parameters()")),
                Map.entry(SfItem.class, Set.of("new SfItem(BareItem,Parameters)", "bareItem()", "parameters()",
                        "of(BareItem)", "parse(CharSequence)", "tryParse(CharSequence)", "isValid(CharSequence)",
                        "parser()", "toString()", "equals(Object)", "hashCode()")),
                Map.entry(InnerList.class, Set.of("new InnerList(List,Parameters)", "items()", "parameters()",
                        "of(SfItem[])", "toString()", "equals(Object)", "hashCode()")),
                Map.entry(Parameters.class, Set.of("of()", "of(SequencedMap)", "with(String,BareItem)", "size()",
                        "get(String)", "key(int)", "value(int)", "asMap()", "toString()", "equals(Object)",
                        "hashCode()")),
                Map.entry(SfList.class, Set.of("new SfList(List)", "members()", "of(Member[])",
                        "parse(CharSequence)", "tryParse(CharSequence)", "isValid(CharSequence)", "parser()",
                        "toString()", "equals(Object)", "hashCode()")),
                Map.entry(SfDictionary.class, Set.of("of()", "of(SequencedMap)", "with(String,Member)",
                        "parse(CharSequence)", "tryParse(CharSequence)", "isValid(CharSequence)", "parser()",
                        "size()", "get(String)", "key(int)", "value(int)", "asMap()", "toString()", "equals(Object)",
                        "hashCode()")),
                Map.entry(StructuredFieldParser.class, Set.of("parse(CharSequence)", "parse(CharSequence,int,int)",
                        "tryParse(CharSequence)", "isValid(CharSequence)", "minLength()", "maxLength()")),
                Map.entry(StructuredFieldParser.Builder.class, Set.of("minLength(int)", "maxLength(int)",
                        "build()")),
                Map.entry(StructuredFieldParserException.class, Set.of()),
                Map.entry(StructuredFieldSyntaxException.class, Set.of("reason()", "index()", "detail()")),
                Map.entry(StructuredFieldConstraintException.class, Set.of("constraint()", "bound()")),
                Map.entry(StructuredFieldValueException.class, Set.of("reason()")));
        for (Map.Entry<Class<?>, Set<String>> each : members.entrySet()) {
            assertEquals(new TreeSet<>(each.getValue()), publicMembers(each.getKey()), each.getKey()::toString);
        }
    }

    @Test
    void theReasonsAndConstraintsAreTheListed() {
        assertEquals(List.of("NOT_ASCII", "TRAILING_TEXT", "SEPARATOR", "TRAILING_COMMA", "KEY", "BARE_ITEM",
                "INNER_LIST_SEPARATOR", "INNER_LIST_UNCLOSED", "NUMBER_DIGIT", "INTEGER_DIGITS",
                "DECIMAL_INTEGER_DIGITS", "DECIMAL_FRACTION_DIGITS", "DECIMAL_NO_FRACTION", "STRING_CHARACTER",
                "STRING_ESCAPE", "STRING_UNCLOSED", "BYTE_SEQUENCE_UNCLOSED", "BYTE_SEQUENCE_CHARACTER",
                "BYTE_SEQUENCE_PADDING", "BYTE_SEQUENCE_LENGTH", "BOOLEAN_VALUE", "DATE_DECIMAL",
                "DISPLAY_STRING_QUOTE", "DISPLAY_STRING_CHARACTER", "DISPLAY_STRING_ESCAPE", "DISPLAY_STRING_UTF8",
                "DISPLAY_STRING_UNCLOSED"), names(StructuredFieldSyntaxException.Reason.values()));
        assertEquals(List.of("MIN_LENGTH", "MAX_LENGTH"), names(StructuredFieldConstraintException.Constraint.values()));
        assertEquals(List.of("KEY", "INTEGER_RANGE", "DECIMAL_RANGE", "STRING_CHARACTER", "TOKEN", "DATE_RANGE",
                "DISPLAY_STRING_SURROGATE"), names(StructuredFieldValueException.Reason.values()));
    }

    /** The refusals of a text have one sealed base, an {@code IllegalArgumentException}; the value's is apart. */
    @Test
    void theRefusalsAreTheirKinds() {
        assertTrue(StructuredFieldParserException.class.isSealed());
        assertTrue(Modifier.isAbstract(StructuredFieldParserException.class.getModifiers()));
        assertEquals(IllegalArgumentException.class, StructuredFieldParserException.class.getSuperclass());
        assertEquals(Set.of(StructuredFieldSyntaxException.class, StructuredFieldConstraintException.class),
                Set.of(StructuredFieldParserException.class.getPermittedSubclasses()));
        assertEquals(IllegalArgumentException.class, StructuredFieldValueException.class.getSuperclass());
        for (Class<?> type : List.of(StructuredFieldSyntaxException.class, StructuredFieldConstraintException.class,
                StructuredFieldValueException.class, StructuredFieldParser.class, StructuredFieldParser.Builder.class,
                Parameters.class, SfDictionary.class)) {
            assertTrue(Modifier.isFinal(type.getModifiers()), type::toString);
            for (Constructor<?> constructor : type.getDeclaredConstructors()) {
                assertFalse(Modifier.isPublic(constructor.getModifiers())
                        || Modifier.isProtected(constructor.getModifiers()), constructor::toString);
            }
        }
    }

    private static List<String> names(Enum<?>[] values) {
        return Arrays.stream(values).map(Enum::name).toList();
    }

    private static boolean accessible(Class<?> type) {
        for (Class<?> c = type; c != null; c = c.getEnclosingClass()) {
            if (!Modifier.isPublic(c.getModifiers())) {
                return false;
            }
        }
        return true;
    }

    private static Set<String> publicMembers(Class<?> type) {
        Set<String> members = new TreeSet<>();
        for (Method method : type.getDeclaredMethods()) {
            if (Modifier.isPublic(method.getModifiers()) && !method.isSynthetic() && !method.isBridge()) {
                StringJoiner parameters = new StringJoiner(",", method.getName() + "(", ")");
                for (Class<?> parameter : method.getParameterTypes()) {
                    parameters.add(parameter.getSimpleName());
                }
                members.add(parameters.toString());
            }
        }
        for (Constructor<?> constructor : type.getDeclaredConstructors()) {
            if (Modifier.isPublic(constructor.getModifiers())) {
                StringJoiner parameters = new StringJoiner(",", "new " + type.getSimpleName() + "(", ")");
                for (Class<?> parameter : constructor.getParameterTypes()) {
                    parameters.add(parameter.getSimpleName());
                }
                members.add(parameters.toString());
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
