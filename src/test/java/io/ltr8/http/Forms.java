package io.ltr8.http;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.CharBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Every public method of the library's formats and values, by its signature, and the one way the reader calls those it
 * asks: {@link #call}, by the signature it records. The method is looked up by that signature among the class's public
 * methods and invoked, so the name a question records and the method it calls are one thing: a question that calls
 * another form records the other's name, and its case's required names fall short.
 *
 * <p>The name of a call is its signature, then the type of the text it was handed, a range of it where the range ends
 * before the sequence does, and the constant it was called on where that is one, {@code STANDARD} or {@code COMMON}:
 * {@code MediaTypeFormat.tryReadString(CharSequence, int, int) of a range of CharBuffer}. Its end alone names a range,
 * since a walk of a list calls a form at each element's start; that the range begins after the sequence's start is
 * proven by a plant of {@link RangePlant}, which calls it from 0 and must fail. A question's name is its site and the
 * names of the calls it made, in order, each once: {@code quiet: } and that.
 *
 * <p>The table is held both ways to {@link Class#getMethods()} of each class it holds: each public method is a form
 * the reader asks or one set aside, with why, and no other is either.
 */
final class Forms {

    /** The classes whose public methods the table holds: the formats, the field grammar and the values. */
    static final List<Class<?>> CLASSES = List.of(MediaTypeFormat.class, AcceptFormat.class, FieldGrammar.class,
            HeldMediaTypes.class, MediaType.class, MediaRange.class, Accept.class);

    /** Each public method the reader asks of a case, by its signature. */
    static final Set<String> ASKED = Set.of(
            "MediaTypeFormat.readMediaType(CharSequence)", "MediaTypeFormat.readMediaType(CharSequence, int, int)",
            "MediaTypeFormat.readValue(CharSequence, MediaTypeValue)",
            "MediaTypeFormat.readValue(CharSequence, int, int, MediaTypeValue)",
            "MediaTypeFormat.readString(CharSequence)", "MediaTypeFormat.readString(CharSequence, int, int)",
            "MediaTypeFormat.tryReadMediaType(CharSequence)", "MediaTypeFormat.tryReadMediaType(CharSequence, int, int)",
            "MediaTypeFormat.tryReadValue(CharSequence, MediaTypeValue)",
            "MediaTypeFormat.tryReadValue(CharSequence, int, int, MediaTypeValue)",
            "MediaTypeFormat.tryReadString(CharSequence)", "MediaTypeFormat.tryReadString(CharSequence, int, int)",
            "MediaTypeFormat.isValid(CharSequence)", "MediaTypeFormat.isValid(CharSequence, int, int)",
            "MediaTypeFormat.write(StringBuilder, MediaType)",
            "MediaTypeFormat.write(StringBuilder, CharSequence, int, int, int, int)",
            "MediaTypeFormat.write(StringBuilder, String)", "MediaTypeFormat.isWritable(MediaType)",
            "MediaTypeFormat.isWritable(CharSequence, int, int, int, int)", "MediaTypeFormat.isWritable(CharSequence)",
            "AcceptFormat.readAccept(CharSequence)", "AcceptFormat.readAccept(CharSequence, int, int)",
            "AcceptFormat.readMediaRange(CharSequence)", "AcceptFormat.readMediaRange(CharSequence, int, int)",
            "AcceptFormat.readString(CharSequence)", "AcceptFormat.readString(CharSequence, int, int)",
            "AcceptFormat.tryReadAccept(CharSequence)", "AcceptFormat.tryReadAccept(CharSequence, int, int)",
            "AcceptFormat.tryReadMediaRange(CharSequence)", "AcceptFormat.tryReadMediaRange(CharSequence, int, int)",
            "AcceptFormat.tryReadString(CharSequence)", "AcceptFormat.tryReadString(CharSequence, int, int)",
            "AcceptFormat.isValid(CharSequence)", "AcceptFormat.isValid(CharSequence, int, int)",
            "AcceptFormat.isValidMediaRange(CharSequence)", "AcceptFormat.isValidMediaRange(CharSequence, int, int)",
            "AcceptFormat.write(StringBuilder, Accept)", "AcceptFormat.write(StringBuilder, MediaRange)",
            "AcceptFormat.write(StringBuilder, String)", "AcceptFormat.isWritable(CharSequence)",
            "AcceptFormat.isWritable(Accept)", "AcceptFormat.isWritable(MediaRange)",
            "FieldGrammar.isTchar(int)", "FieldGrammar.isToken(CharSequence)",
            "FieldGrammar.isToken(CharSequence, int, int)",
            "FieldGrammar.tokenEnd(CharSequence, int, int)", "FieldGrammar.tokenStart(CharSequence, int, int)",
            "FieldGrammar.isOwsChar(int)", "FieldGrammar.owsEnd(CharSequence, int, int)",
            "FieldGrammar.owsStart(CharSequence, int, int)", "FieldGrammar.listElementStart(CharSequence, int, int)",
            "FieldGrammar.listElementEnd(CharSequence, int, int)", "FieldGrammar.isFieldName(CharSequence)",
            "FieldGrammar.isFieldName(CharSequence, int, int)", "FieldGrammar.parseQuotedString(CharSequence)",
            "FieldGrammar.parseQuotedString(CharSequence, int, int)", "FieldGrammar.tryParseQuotedString(CharSequence)",
            "FieldGrammar.tryParseQuotedString(CharSequence, int, int)", "FieldGrammar.isQuotedString(CharSequence)",
            "FieldGrammar.isQuotedString(CharSequence, int, int)", "FieldGrammar.tokenOrQuotedString(CharSequence)",
            "FieldGrammar.parseFieldValue(CharSequence)", "FieldGrammar.parseFieldValue(CharSequence, int, int)",
            "FieldGrammar.tryParseFieldValue(CharSequence)", "FieldGrammar.tryParseFieldValue(CharSequence, int, int)",
            "FieldGrammar.isFieldValue(CharSequence)", "FieldGrammar.isFieldValue(CharSequence, int, int)",
            "HeldMediaTypes.parse(CharSequence)", "HeldMediaTypes.parse(CharSequence, int, int)",
            "MediaType.of(CharSequence, int, int, int, int)", "MediaType.isRestrictedName(CharSequence)",
            "MediaType.toString()", "MediaRange.toString()", "Accept.toString()", "Accept.weight(MediaType)");

    /** Each public method the reader asks no case of, by its signature, with why. */
    static final Map<String, String> SET_ASIDE = setAside();

    private static Map<String, String> setAside() {
        Map<String, String> aside = new TreeMap<>();
        String options = "an accessor of an option, which no case asks; FormatTest holds it";
        for (String format : List.of("MediaTypeFormat", "AcceptFormat")) {
            aside.put(format + ".builder()", "makes each format the reader asks, by the case's options");
            aside.put(format + ".minLength()", options);
            aside.put(format + ".maxLength()", options);
            aside.put(format + ".maxLengthCeiling()", "the greatest maxLength, which no case asks; LengthBoundTest "
                    + "holds it");
        }
        aside.put("MediaTypeFormat.refuseParameters()", options);
        aside.put("MediaTypeFormat.types()", options);
        aside.put("MediaTypeFormat.suffixes()", options);
        String held = "a value function of a set the caller holds; the suite states no set, and HeldMediaTypesTest"
                + " holds it";
        aside.put("HeldMediaTypes.holding(Collection)", held);
        aside.put("HeldMediaTypes.holding(MediaType[])", held);
        aside.put("HeldMediaTypes.mediaTypes()", held);
        aside.put("HeldMediaTypes.of(CharSequence, int, int, int, int)", "the value function a read calls: the reader"
                + " hands HeldMediaTypes.COMMON to readValue, which calls it");
        String part = "a part of a value, read to compare the value as the case states it";
        for (String value : List.of("MediaType", "MediaRange")) {
            aside.put(value + ".type()", part);
            aside.put(value + ".subtype()", part);
            aside.put(value + ".parameters()", part);
        }
        aside.put("MediaType.suffix()", part);
        aside.put("MediaRange.weight()", part);
        aside.put("Accept.ranges()", part);
        String equality = "a value's equality, which no case states; the values' own tests hold it";
        for (String value : List.of("MediaType", "MediaRange", "Accept")) {
            aside.put(value + ".equals(Object)", equality);
            aside.put(value + ".hashCode()", equality);
        }
        aside.put("MediaRange.matches(MediaType)", "whether a range covers a media type, which no case states but"
                + " through Accept.weight; AcceptTest holds it");
        return Map.copyOf(aside);
    }

    /** Every public method of {@link #CLASSES}, declared there, by its signature. */
    static final Map<String, Method> METHODS = methods();

    private static Map<String, Method> methods() {
        Map<String, Method> methods = new TreeMap<>();
        for (Class<?> c : CLASSES) {
            for (Method m : c.getMethods()) {
                if (m.getDeclaringClass() == c && !m.isSynthetic() && !m.isBridge()) {
                    methods.put(signature(m), m);
                }
            }
        }
        return Map.copyOf(methods);
    }

    /** A method's signature as the table holds it: its class, its name and its parameters' types, each simple. */
    static String signature(Method m) {
        return m.getDeclaringClass().getSimpleName() + "." + m.getName() + "(" + Arrays.stream(m.getParameterTypes())
                .map(Class::getSimpleName).collect(Collectors.joining(", ")) + ")";
    }

    /**
     * Where the table and the classes' public methods part, both ways, and where a method is held under a name not its
     * own; none where they agree.
     */
    static List<String> tableFaults() {
        List<String> faults = tableFaults(ASKED, SET_ASIDE, METHODS.keySet());
        faults.addAll(methodFaults(METHODS));
        return faults;
    }

    /**
     * Where {@code methods} holds a method under a name other than its own signature, so that a call of that name would
     * call another form; none where each is its own.
     */
    static List<String> methodFaults(Map<String, Method> methods) {
        List<String> faults = new ArrayList<>();
        methods.forEach((name, method) -> {
            if (!signature(method).equals(name)) {
                faults.add("fault of the reader: " + name + " calls " + signature(method));
            }
        });
        return faults;
    }

    /** Where {@code asked} and {@code aside} part from {@code methods}, both ways, or overlap. */
    static List<String> tableFaults(Set<String> asked, Map<String, String> aside, Set<String> methods) {
        List<String> faults = new ArrayList<>();
        Set<String> both = new TreeSet<>(asked);
        both.retainAll(aside.keySet());
        both.forEach(s -> faults.add(s + " is both asked and set aside"));
        Set<String> held = new TreeSet<>(asked);
        held.addAll(aside.keySet());
        for (String s : methods) {
            if (!held.contains(s)) {
                faults.add(s + " is a public method the table neither asks nor sets aside");
            }
        }
        for (String s : held) {
            if (!methods.contains(s)) {
                faults.add(s + " is in the table and no public method of " + CLASSES.stream().map(Class::getSimpleName)
                        .toList());
            }
        }
        return faults;
    }

    // Calling

    /** The calls of the question being asked: the name of each, in order, once, and what each threw, by name. */
    static final class Calls {
        final String site;
        final Set<String> names = new LinkedHashSet<>();
        final Map<String, Class<?>> thrown = new LinkedHashMap<>();

        Calls(String site) {
            this.site = site;
        }

        /** The question's name: its site, and the name of each call it made. */
        String name() {
            return names.isEmpty() ? site : site + ": " + String.join(" then ", names);
        }
    }

    private static final ThreadLocal<Calls> CALLS = new ThreadLocal<>();

    /** Starts the calls of a question at {@code site}, and answers those of the question it was asked within. */
    static Calls begin(Calls calls) {
        Calls outer = CALLS.get();
        CALLS.set(calls);
        return outer;
    }

    static void end(Calls outer) {
        if (outer == null) {
            CALLS.remove();
        } else {
            CALLS.set(outer);
        }
    }

    /**
     * A range planted wrong: each call named {@code name} at {@code site} is made with its range from 0, or to its
     * sequence's length, in place of the range the reader gave. A reader whose range is all of the sequence on that
     * side answers the same, and a test that needs the plant to fail sees it.
     */
    record RangePlant(String site, String name, boolean fromZero) {
    }

    static final ThreadLocal<RangePlant> RANGE_PLANT = new ThreadLocal<>();

    /** How often each form was called, by signature, since {@link #counted()} last answered. */
    private static final Map<String, Integer> COUNTED = new TreeMap<>();

    static synchronized Map<String, Integer> counted() {
        Map<String, Integer> counted = new TreeMap<>(COUNTED);
        COUNTED.clear();
        return counted;
    }

    static synchronized void count(String form) {
        COUNTED.merge(form, 1, Integer::sum);
    }

    /** Where the forms called over a run and those the table asks part, both ways; none where they agree. */
    static List<String> countFaults(Map<String, Integer> counted) {
        List<String> faults = new ArrayList<>();
        for (String form : new TreeSet<>(ASKED)) {
            if (!counted.containsKey(form)) {
                faults.add("fault of the reader: the table asks " + form + ", and no case called it");
            }
        }
        for (String form : counted.keySet()) {
            if (!ASKED.contains(form)) {
                faults.add("fault of the reader: a case called " + form + ", which the table does not ask");
            }
        }
        return faults;
    }

    /**
     * Calls {@code form}, a signature of the table, on {@code target}, or statically where it is null, with
     * {@code args}, and tells its name to the question being asked. What the method throws is thrown as it is.
     */
    static Object call(Object target, String form, Object... args) {
        Calls calls = CALLS.get();
        if (calls == null) {
            throw new IllegalStateException("fault of the reader: " + form + " called outside a question");
        }
        Method method = METHODS.get(form);
        if (method == null || !ASKED.contains(form)) {
            throw new IllegalStateException("fault of the reader: " + form + " is no form the table asks");
        }
        if ((target == null) != Modifier.isStatic(method.getModifiers())) {
            throw new IllegalStateException("fault of the reader: " + form + " called on " + target);
        }
        String name = name(form, target, method, args);
        Object[] given = planted(calls.site, name, method, args);
        calls.names.add(name);
        count(form);
        try {
            Object answer = method.invoke(target, given);
            calls.thrown.putIfAbsent(name, null);
            return answer;
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            calls.thrown.put(name, cause.getClass());
            if (cause instanceof RuntimeException r) {
                throw r;
            }
            if (cause instanceof Error r) {
                throw r;
            }
            throw new IllegalStateException(cause);
        } catch (IllegalAccessException | IllegalArgumentException e) {
            throw new IllegalStateException("fault of the reader: " + form + " could not be called with "
                    + Arrays.toString(args), e);
        }
    }

    /** {@link #call} of a form that answers a boolean. */
    static boolean check(Object target, String form, Object... args) {
        return (Boolean) call(target, form, args);
    }

    /** {@link #call} of a form that answers an {@code Optional}. */
    static Optional<?> quiet(Object target, String form, Object... args) {
        return (Optional<?>) call(target, form, args);
    }

    /** The parameter where the text is, or -1: the first of a {@code CharSequence} or a {@code String}. */
    static int text(Method method) {
        Class<?>[] types = method.getParameterTypes();
        for (int i = 0; i < types.length; i++) {
            if (types[i] == CharSequence.class || types[i] == String.class) {
                return i;
            }
        }
        return -1;
    }

    /** Whether the text at {@code at} is followed by a range, {@code from} and {@code to}. */
    static boolean ranged(Method method, int at) {
        Class<?>[] types = method.getParameterTypes();
        return at >= 0 && at + 2 < types.length && types[at + 1] == int.class && types[at + 2] == int.class;
    }

    /** The name of a call of {@code form} on {@code target} with {@code args}. */
    static String name(String form, Object target, Method method, Object[] args) {
        StringBuilder name = new StringBuilder(form);
        int at = text(method);
        if (at >= 0 && at < args.length && args[at] instanceof CharSequence text) {
            name.append(" of ");
            if (ranged(method, at) && args[at + 2] instanceof Integer to && to != text.length()) {
                name.append("a range of ");
            }
            name.append(host(text));
        }
        String on = target == MediaTypeFormat.STANDARD || target == AcceptFormat.STANDARD ? "STANDARD"
                : target == HeldMediaTypes.COMMON ? "COMMON" : null;
        if (on != null) {
            name.append(" on ").append(on);
        }
        return name.toString();
    }

    /** The type of a text as a name records it: a {@code CharBuffer} as such, whatever its class. */
    static String host(CharSequence text) {
        return text instanceof CharBuffer ? "CharBuffer" : text.getClass().getSimpleName();
    }

    /** The name a question at {@code site} records of one call: {@code key(form, host)}. */
    static String named(String site, String... calls) {
        return site + ": " + String.join(" then ", calls);
    }

    /** The name of a call of {@code form} of a whole text of {@code host}. */
    static String of(String form, String host) {
        return form + " of " + host;
    }

    /** The name of a call of {@code form} of a range of a text of {@code host}. */
    static String range(String form, String host) {
        return form + " of a range of " + host;
    }

    private static Object[] planted(String site, String name, Method method, Object[] args) {
        RangePlant plant = RANGE_PLANT.get();
        if (plant == null || !plant.site().equals(site) || !plant.name().equals(name)) {
            return args;
        }
        int at = text(method);
        if (!ranged(method, at)) {
            throw new IllegalStateException("a range planted in " + name + ", which takes none");
        }
        Object[] given = args.clone();
        if (plant.fromZero()) {
            given[at + 1] = 0;
        } else {
            given[at + 2] = ((CharSequence) args[at]).length();
        }
        return given;
    }

    private Forms() {
    }
}
