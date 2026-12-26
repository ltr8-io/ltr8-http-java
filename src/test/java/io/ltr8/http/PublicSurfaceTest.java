package io.ltr8.http;

import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.lang.module.ModuleDescriptor;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.StringJoiner;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The public surface is exactly the one the project settled, so that nothing is added to it unnoticed. */
class PublicSurfaceTest {

    @Test
    void theOnlyPublicTypesAreTheSettled() throws Exception {
        Path root = Path.of(MediaType.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        String packageName = MediaType.class.getPackageName();
        Path dir = root.resolve(packageName.replace('.', '/'));
        Set<String> exported = new TreeSet<>();
        try (Stream<Path> files = Files.list(dir)) {
            for (Path file : (Iterable<Path>) files::iterator) {
                String name = file.getFileName().toString();
                if (!name.endsWith(".class") || name.equals("package-info.class")) {
                    continue;
                }
                String binary = packageName + "." + name.substring(0, name.length() - ".class".length());
                Class<?> type = Class.forName(binary);
                if (accessible(type)) {
                    exported.add(binary.substring(packageName.length() + 1));
                }
            }
        }
        assertEquals(Set.of("MediaType", "MediaTypeSyntaxException", "MediaTypeSyntaxException$Reason",
                "MediaTypeParser", "MediaTypeParser$Builder", "MediaTypeConstraintException",
                "MediaTypeConstraintException$Constraint", "MediaTypeParserException", "MediaTypeValue", "MediaTypeRefusal",
                "MediaTypeRefusal$SyntaxFunction", "MediaTypeRefusal$LengthFunction",
                "MediaTypeRefusal$ConstraintFunction", "HeldMediaTypes", "FieldGrammar", "FieldSyntaxException",
                "FieldSyntaxException$Reason", "Accept", "MediaRange", "AcceptParser", "AcceptParser$Builder",
                "AcceptParserException", "AcceptSyntaxException", "AcceptSyntaxException$Reason",
                "AcceptConstraintException", "AcceptConstraintException$Constraint", "MediaTypeFormat",
                "MediaTypeFormat$Builder", "MediaTypeFormat$ReadRefusal", "MediaTypeFormat$WriteRefusal",
                "AcceptFormat", "AcceptFormat$Builder", "AcceptFormat$ReadRefusal", "AcceptFormat$WriteRefusal"),
                exported);
    }

    @Test
    void acceptHasExactlyTheSettledMembers() {
        assertEquals(Set.of("parse(CharSequence)", "tryParse(CharSequence)", "isValid(CharSequence)", "parser()",
                "ranges()", "weight(MediaType)", "equals(Object)", "hashCode()", "toString()"),
                publicMembers(Accept.class));
        assertEquals(Set.of("parse(CharSequence)", "tryParse(CharSequence)", "isValid(CharSequence)", "type()",
                "subtype()", "parameters()", "weight()", "matches(MediaType)", "equals(Object)", "hashCode()",
                "toString()"), publicMembers(MediaRange.class));
        assertEquals(Set.of("field ANY", "parse(CharSequence)", "parse(CharSequence,int,int)",
                "tryParse(CharSequence)", "isValid(CharSequence)", "parseRange(CharSequence)",
                "parseRange(CharSequence,int,int)", "tryParseRange(CharSequence)", "tryParseRange(CharSequence,int,int)",
                "isValidRange(CharSequence)",
                "minLength()", "maxLength()"),
                publicMembers(AcceptParser.class));
        assertEquals(Set.of("minLength(int)", "maxLength(int)", "build()"),
                publicMembers(AcceptParser.Builder.class));
    }

    @Test
    void acceptsRefusalsAreABaseOfTheirOwnOverTwoKinds() {
        assertTrue(AcceptParserException.class.isSealed());
        assertTrue(Modifier.isAbstract(AcceptParserException.class.getModifiers()));
        assertEquals(IllegalArgumentException.class, AcceptParserException.class.getSuperclass());
        assertEquals(Set.of(AcceptSyntaxException.class, AcceptConstraintException.class),
                Set.of(AcceptParserException.class.getPermittedSubclasses()));
        assertEquals(Set.of(), publicMembers(AcceptParserException.class));
        assertEquals(Set.of("reason()", "index()", "detail()"), publicMembers(AcceptSyntaxException.class));
        assertEquals(Set.of("constraint()", "bound()"), publicMembers(AcceptConstraintException.class));
        assertEquals(List.of("NO_SLASH", "TYPE_LENGTH", "TYPE_CHARACTER", "SUBTYPE_LENGTH", "SUBTYPE_CHARACTER",
                "TRAILING_WHITESPACE", "SEPARATOR", "PARAMETER_NAME", "UNCLOSED_QUOTE", "QUOTED_PAIR",
                "QUOTED_CHARACTER", "NO_VALUE", "DUPLICATE_PARAMETER", "WEIGHT"),
                Stream.of(AcceptSyntaxException.Reason.values()).map(Enum::name).toList());
        assertEquals(List.of(AcceptConstraintException.Constraint.MIN_LENGTH,
                AcceptConstraintException.Constraint.MAX_LENGTH),
                List.of(AcceptConstraintException.Constraint.values()));
    }

    @Test
    void theMediaTypeHasExactlyTheSettledMembers() {
        assertEquals(Set.of("parse(CharSequence)", "tryParse(CharSequence)", "isValid(CharSequence)", "parser()",
                "of(CharSequence,int,int,int,int)", "isRestrictedName(CharSequence)", "type()", "subtype()",
                "suffix()", "parameters()", "equals(Object)", "hashCode()", "toString()"),
                publicMembers(MediaType.class));
    }

    @Test
    void theParserHasExactlyTheSettledMembers() {
        assertEquals(Set.of("field ANY", "parse(CharSequence)", "parse(CharSequence,int,int)",
                "tryParse(CharSequence)", "isValid(CharSequence)", "violation(MediaType)", "minLength()",
                "maxLength()", "allowParameters()", "types()", "suffixes()"),
                publicMembers(MediaTypeParser.class));
        assertEquals(Set.of("minLength(int)", "maxLength(int)", "allowParameters(boolean)", "types(Collection)",
                "types(String[])", "suffixes(Collection)", "suffixes(String[])",
                "reading(MediaTypeValue,MediaTypeRefusal)", "build()"),
                publicMembers(MediaTypeParser.Builder.class));
    }

    /** A parser's value and refusal are bound by its builder, and no read takes them per call or binds them later. */
    @Test
    void noParseTakesAFunctionAndNoReaderBindsThem() {
        for (Method method : MediaTypeParser.class.getMethods()) {
            for (Class<?> parameter : method.getParameterTypes()) {
                assertFalse(parameter == MediaTypeValue.class || parameter == MediaTypeRefusal.class,
                        method::toString);
            }
        }
        assertThrows(ClassNotFoundException.class, () -> Class.forName("io.ltr8.http.MediaTypeReader"));
    }

    @Test
    void theFunctionsAreAValueOfTheComponentsAndARefusalOfThreeKinds() {
        assertEquals(Set.of("of(CharSequence,int,int,int,int)"), publicMembers(MediaTypeValue.class));
        assertTrue(MediaTypeValue.class.isAnnotationPresent(FunctionalInterface.class));
        assertEquals(Set.of("syntax(CharSequence,int,int,Reason,int)",
                "length(CharSequence,int,int,Constraint,int)", "constraint(CharSequence,int,int,Constraint,int,int)",
                "of(SyntaxFunction,LengthFunction,ConstraintFunction)", "throwing()"),
                publicMembers(MediaTypeRefusal.class));
        assertFalse(MediaTypeRefusal.class.isAnnotationPresent(FunctionalInterface.class));
        for (Method method : MediaTypeRefusal.class.getDeclaredMethods()) {
            assertFalse(method.isDefault(), method::toString);
        }
        assertEquals(Set.of("syntax(CharSequence,int,int,Reason,int)"),
                publicMembers(MediaTypeRefusal.SyntaxFunction.class));
        assertEquals(Set.of("length(CharSequence,int,int,Constraint,int)"),
                publicMembers(MediaTypeRefusal.LengthFunction.class));
        assertEquals(Set.of("constraint(CharSequence,int,int,Constraint,int,int)"),
                publicMembers(MediaTypeRefusal.ConstraintFunction.class));
        for (Class<?> function : List.of(MediaTypeRefusal.SyntaxFunction.class, MediaTypeRefusal.LengthFunction.class,
                MediaTypeRefusal.ConstraintFunction.class)) {
            assertTrue(function.isAnnotationPresent(FunctionalInterface.class), function::toString);
        }
    }

    @Test
    void theHeldMediaTypesAreAValueFunctionWithItsParse() {
        assertEquals(Set.of("field COMMON", "holding(Collection)", "holding(MediaType[])", "mediaTypes()",
                "parse(CharSequence)", "parse(CharSequence,int,int)", "of(CharSequence,int,int,int,int)"),
                publicMembers(HeldMediaTypes.class));
        assertEquals(List.of(MediaTypeValue.class), List.of(HeldMediaTypes.class.getInterfaces()));
    }

    /**
     * The field grammar's members: those of the eight choices ruled; the three of a field's whitespace,
     * {@code isOwsChar}, {@code owsEnd} and {@code owsStart}, which await a ruling; and the list rule's two,
     * {@code listElementStart} and {@code listElementEnd}, public by the owner's ruling, their names and shape awaiting
     * one.
     */
    @Test
    void theFieldGrammarHasExactlyTheRuledMembersAndTheWhitespaceProposed() {
        assertEquals(Set.of("isTchar(int)", "isToken(CharSequence)", "isToken(CharSequence,int,int)",
                "tokenEnd(CharSequence,int,int)", "tokenStart(CharSequence,int,int)", "isFieldName(CharSequence)",
                "isFieldName(CharSequence,int,int)", "parseQuotedString(CharSequence)",
                "parseQuotedString(CharSequence,int,int)", "tryParseQuotedString(CharSequence)",
                "tryParseQuotedString(CharSequence,int,int)", "isQuotedString(CharSequence)",
                "isQuotedString(CharSequence,int,int)", "tokenOrQuotedString(CharSequence)",
                "parseFieldValue(CharSequence)", "parseFieldValue(CharSequence,int,int)",
                "tryParseFieldValue(CharSequence)", "tryParseFieldValue(CharSequence,int,int)",
                "isFieldValue(CharSequence)", "isFieldValue(CharSequence,int,int)", "isOwsChar(int)",
                "owsEnd(CharSequence,int,int)", "owsStart(CharSequence,int,int)",
                "listElementStart(CharSequence,int,int)", "listElementEnd(CharSequence,int,int)"),
                publicMembers(FieldGrammar.class));
        for (Method method : FieldGrammar.class.getMethods()) {
            assertTrue(method.getDeclaringClass() != FieldGrammar.class || Modifier.isStatic(method.getModifiers()),
                    method::toString);
        }
    }

    /** The field grammar's one kind of refusal has no base, and is none of the media type's kinds. */
    @Test
    void theFieldSyntaxExceptionHasExactlyTheSettledMembers() {
        assertEquals(Set.of("reason()", "index()", "detail()"), publicMembers(FieldSyntaxException.class));
        assertEquals(IllegalArgumentException.class, FieldSyntaxException.class.getSuperclass());
        assertFalse(MediaTypeParserException.class.isAssignableFrom(FieldSyntaxException.class));
    }

    @Test
    void theFieldReasonsAreTheTenCodesInTheirOrder() {
        assertEquals(List.of("NO_OPENING_QUOTE", "UNCLOSED_QUOTE", "QUOTED_PAIR", "QUOTED_CHARACTER",
                "AFTER_CLOSING_QUOTE", "LEADING_WHITESPACE", "TRAILING_WHITESPACE", "CR_LF_OR_NUL", "CONTROL",
                "BEYOND_ASCII"), Stream.of(FieldSyntaxException.Reason.values()).map(Enum::name).toList());
    }

    @Test
    void nothingIsMadeOutsideThePackage() {
        for (Class<?> type : List.of(MediaType.class, MediaTypeParser.class, MediaTypeParser.Builder.class,
                MediaTypeSyntaxException.class, MediaTypeConstraintException.class, MediaTypeParserException.class,
                HeldMediaTypes.class, FieldGrammar.class, FieldSyntaxException.class, Accept.class, MediaRange.class,
                AcceptParser.class, AcceptParser.Builder.class,
                AcceptParserException.class, AcceptSyntaxException.class, AcceptConstraintException.class)) {
            for (Constructor<?> constructor : type.getDeclaredConstructors()) {
                assertFalse(Modifier.isPublic(constructor.getModifiers()) || Modifier.isProtected(
                        constructor.getModifiers()), constructor::toString);
            }
        }
    }

    @Test
    void theModuleExportsTheOnePackageAndRequiresTheBaseAndUnicodeUnitsAlone() throws Exception {
        Path root = Path.of(MediaType.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        ModuleDescriptor module;
        try (InputStream in = Files.newInputStream(root.resolve("module-info.class"))) {
            module = ModuleDescriptor.read(in);
        }
        assertEquals("io.ltr8.http " + Set.of("io.ltr8.http"), module.name() + " "
                + module.exports().stream().map(ModuleDescriptor.Exports::source).collect(Collectors.toSet()));
        assertEquals(Set.of("java.base", "io.ltr8.unicode.units"), module.requires().stream()
                .map(ModuleDescriptor.Requires::name).collect(Collectors.toSet()));
        // No type of ltr8-unicode-units is in this surface, so a caller is not handed the module.
        assertTrue(module.requires().stream().noneMatch(r -> r.modifiers().contains(ModuleDescriptor.Requires.Modifier
                .TRANSITIVE)));
    }

    @Test
    void theSyntaxExceptionHasExactlyTheSettledMembers() {
        assertEquals(Set.of("reason()", "index()", "detail()",
                "detail(CharSequence,int,int,Reason,int)"),
                publicMembers(MediaTypeSyntaxException.class));
        assertEquals(MediaTypeParserException.class, MediaTypeSyntaxException.class.getSuperclass());
    }

    @Test
    void theConstraintExceptionHasExactlyTheSettledMembers() {
        assertEquals(Set.of("constraint()", "bound()"), publicMembers(MediaTypeConstraintException.class));
        assertEquals(MediaTypeParserException.class, MediaTypeConstraintException.class.getSuperclass());
    }

    @Test
    void theBaseIsSealedOverTheTwoKindsAndHasNoMemberOfItsOwn() {
        assertTrue(MediaTypeParserException.class.isSealed());
        assertTrue(Modifier.isAbstract(MediaTypeParserException.class.getModifiers()));
        assertEquals(IllegalArgumentException.class, MediaTypeParserException.class.getSuperclass());
        assertEquals(Set.of(MediaTypeSyntaxException.class, MediaTypeConstraintException.class),
                Set.of(MediaTypeParserException.class.getPermittedSubclasses()));
        assertEquals(Set.of(), publicMembers(MediaTypeParserException.class));
    }

    @Test
    void theConstraintsAreTheFiveCodesInJudgingOrder() {
        assertEquals(List.of(MediaTypeConstraintException.Constraint.MIN_LENGTH,
                MediaTypeConstraintException.Constraint.MAX_LENGTH, MediaTypeConstraintException.Constraint.ALLOW_PARAMETERS,
                MediaTypeConstraintException.Constraint.TYPES, MediaTypeConstraintException.Constraint.SUFFIXES),
                List.of(MediaTypeConstraintException.Constraint.values()));
        assertEquals(Set.of("field MIN_LENGTH", "field MAX_LENGTH", "field ALLOW_PARAMETERS", "field TYPES",
                "field SUFFIXES", "values()", "valueOf(String)"),
                publicMembers(MediaTypeConstraintException.Constraint.class));
    }

    @Test
    void theReasonsAreTheFourteenCodes() {
        assertEquals(Set.of("field NO_SLASH", "field MEDIA_RANGE", "field TYPE_LENGTH", "field TYPE_CHARACTER",
                "field SUBTYPE_LENGTH", "field SUBTYPE_CHARACTER", "field TRAILING_WHITESPACE", "field SEPARATOR",
                "field PARAMETER_NAME", "field UNCLOSED_QUOTE", "field QUOTED_PAIR", "field QUOTED_CHARACTER",
                "field NO_VALUE", "field DUPLICATE_PARAMETER", "values()", "valueOf(String)"),
                publicMembers(MediaTypeSyntaxException.Reason.class));
    }

    @Test
    void thePublicClassesAreFinal() {
        for (Class<?> type : List.of(MediaType.class, MediaTypeParser.class, MediaTypeParser.Builder.class,
                MediaTypeSyntaxException.class, MediaTypeConstraintException.class, HeldMediaTypes.class,
                FieldGrammar.class, FieldSyntaxException.class,
                Accept.class, MediaRange.class, AcceptParser.class, AcceptParser.Builder.class,
                AcceptSyntaxException.class, AcceptConstraintException.class)) {
            assertTrue(Modifier.isFinal(type.getModifiers()), type::toString);
        }
    }

    /** Public, and public all the way out, so that code outside the package can name it. */
    private static boolean accessible(Class<?> type) {
        for (Class<?> c = type; c != null; c = c.getEnclosingClass()) {
            if (!Modifier.isPublic(c.getModifiers())) {
                return false;
            }
        }
        return true;
    }

    /** The public members {@code type} declares, constructors and fields included, as name and parameter types. */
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
                members.add("new " + constructor);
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
