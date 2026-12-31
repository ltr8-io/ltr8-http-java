# ltr8-http

ltr8-http is a Java library that reads the values an HTTP field carries, each to the RFC that defines it. The first is
the media type of [RFC 6838](https://www.rfc-editor.org/rfc/rfc6838), with the parameters of
[RFC 9110](https://www.rfc-editor.org/rfc/rfc9110) and the structured syntax suffix of
[RFC 6839](https://www.rfc-editor.org/rfc/rfc6839): a top-level type and a subtype, as in `text/html`, and parameters,
as in `charset=utf-8`.

It is the Java port of the ltr8-http project, one library in several languages, whose hub is
[ltr8-io/ltr8-http](https://github.com/ltr8-io/ltr8-http). The documentation of the ltr8 libraries is published at
https://ltr8.io.

It holds two values: `MediaType`, an RFC 6838 media type with its RFC 9110 parameters, such as
`text/html;charset=utf-8`, and `Accept`, the value of RFC 9110's `Accept` field, a list of media ranges each with
its weight, such as `text/html, application/json;q=0.9, */*;q=0.1` ([below](#accept)). Beside them, `FieldGrammar`
answers the grammar of a field that RFC 9110 section 5 gives: a token, a field name, a quoted string and a field value
([below](#the-field-grammar)).

## Requirements

- Java 21 or later: the jar is compiled with `--release 21`.
- One runtime dependency, [ltr8-unicode-units](https://github.com/ltr8-io/ltr8-unicode-units) 1.0.0
  (`io.ltr8:ltr8-unicode-units`, module `io.ltr8.unicode.units`), which counts a text's and a name's code points and
  quotes an argument the caller gave, and none outside the ltr8 libraries.

The module is `io.ltr8.http`, exporting the package `io.ltr8.http`.
The coordinates are `io.ltr8:ltr8-http:1.0.0`, on Maven Central:

```kotlin
implementation("io.ltr8:ltr8-http:1.0.0")
```

```xml
<dependency>
    <groupId>io.ltr8</groupId>
    <artifactId>ltr8-http</artifactId>
    <version>1.0.0</version>
</dependency>
```

## What it reads, and what it refuses

The type and subtype are RFC 6838 §4.2's `restricted-name`: 1 to 127 characters, counted in code points, the first a
letter or digit. Parameters are RFC 9110 §8.3.1's: `;` with optional whitespace around it, a token name, `=`, and a
token or quoted-string value. The value is the type, the subtype and a map of parameters, so every spelling of one is one
value: names compare without ASCII case, a quoted value equals its token form, parameter order carries no meaning,
and `charset`'s value folds (RFC 9110 §8.3.2). `suffix()` is RFC 6839's structured suffix.

Refused with a `MediaTypeSyntaxException`: anything beyond US-ASCII, a repeated parameter, a parameter with no
value, and a media range (`text/*`), which is `Accept`'s pattern over media types and not one. Its `reason()` is a
code saying what is wrong, its `index()` where in the text, counted from the start of the sequence a read or a
write by parts was given, a range of it or all of it, and both are the contract; `detail()` is a sentence for a
person, whose words may change.
A minor version may add a reason; a caller that matches every reason keeps a default arm.
`MediaType.isRestrictedName` judges a type, subtype or suffix on its own.

A refusal holds nothing of the text, and is safe to log: no character of it, no part of it and nothing made from it,
in its message, its accessors or a cause, of which it has none. Its message states the reason, the index and, where a
name's length is the reason, that length, as
`at index 0, the text has a type of 128 characters, and a type is 1 to 127 (RFC 6838 §4.2)`, and of a refusal for the
text's length its count and its bound, each a figure and nothing of the text. A caller who wants to
show the text quotes it itself, with ltr8-unicode-units' `Quote.of`. An argument the caller gave, a type or suffix
listed to a format's builder, is the caller's own and is quoted in the message that refuses it. Refusals are not
meant to be serialized; no serialized form is kept between versions.

A text of more than 1,024 code points is refused for its length, unless the caller sets another bound:
[below](#the-bound-on-a-texts-length).

A format built with options also refuses a media type its options do not admit: a top-level type not listed, or a
subtype that neither is nor ends `+` and a structured suffix listed. That refusal is a
`MediaTypeConstraintException`, a different type, whose `constraint()` names the option. It holds nothing of the
text either, the media type refused included; a caller that wants that value reads the text with
`MediaTypeFormat.STANDARD`.
A minor version may add a constraint; a caller that matches every constraint keeps a default arm.

A format built with `refuseParameters(true)` reads a media type with no parameter alone, and refuses one with a
parameter as text of no media type of the format: a `MediaTypeSyntaxException` whose `reason()` is `PARAMETER`, and
whose `index()` is the parameter's first character, after the `;` and the spaces and tabs that follow it. It is
judged at the first parameter and before any fault of the parameter's own, so `text/html;a` is refused for
`PARAMETER` at 10 and not for `PARAMETER_NAME` at 11; a fault before it, in the type, the subtype or the separators, is
refused first, and a text's length before anything. An empty parameter is none: `text/html;` and `text/html; ;` are
read, as `text/html`. Unset, or given false, a format reads parameters as `STANDARD` does.

Both are a `MediaTypeParserException`, a sealed base that permits these two kinds and no other, and which extends
`IllegalArgumentException`. A caller catches the one base and switches over it with no `default`, or catches
`IllegalArgumentException`:

```java
try {
    return MediaTypeFormat.STANDARD.readMediaType(text);
} catch (MediaTypeParserException e) {
    throw switch (e) {
        case MediaTypeSyntaxException s -> new BadRequest("not a media type: " + s.reason());
        case MediaTypeConstraintException c -> new BadRequest("not admitted: " + c.constraint());
    };
}
```

A new kind of refusal, a new subtype the base permits, is a change a caller sees: it breaks a switch with no
`default`.

The base is the media type's alone. `FieldGrammar` refuses with a `FieldSyntaxException`, which is no
`MediaTypeParserException`, so a `catch` of the base does not catch it ([The field grammar](#the-field-grammar)).
`IllegalArgumentException` catches every refusal of the library.

## The bound on a text's length

Every read of a media type holds its text to a maximum length:

| What is read | Default `maxLength` | At most | What is counted |
|---|---|---|---|
| a media type, by every read and write of `MediaTypeFormat`, and by `HeldMediaTypes.parse` | 1,024 | 8,192 | code points of the text |
| the value of an `Accept` field, by every read and write of `AcceptFormat` | 1,024 | 8,192 | code points of the text |

The bound is this library's: the RFCs give a media type none, but for the 127 characters of a type and of a subtype,
which stand beside it. It is of the whole text as it is written, parameters, quotes and spaces included, or of the range
where one is read. A character beyond U+FFFF, two UTF-16 units, counts one, as does a lone surrogate. Every media type
is ASCII, a unit a code point.

A text past its bound is refused for that, whatever else is wrong with it. A bound of n code points is told from the
text's length in UTF-16 units wherever that settles it: a text of at most n units is within it and one of more than 2n
past it, each with none read. Only a text between is counted, and no more of it than the answer needs, so a bound of n
reads at most 2n units and the cost does not grow with the text. The refusal
is a `MediaTypeConstraintException` and no `MediaTypeSyntaxException`. Its `constraint()` is `MAX_LENGTH`, or `MIN_LENGTH`
where a caller has set a `minLength`; its `bound()` is that option's figure, 1,024 by default, which a caller reads to
tell which of its own settings refused the text, and its `count()` is the text's code points, those of the text read
or of the canonical text a write would have written. Its message states both, as
`the text has 1025 code points, more than maxLength, 1024`. A constraint judged on the media type has no figure and no
count, and its `bound()` and `count()` are -1.

**To tell a text too long from one that is no media type** where `tryReadMediaType` is empty or `isValid` false,
read the text and catch the one exception or the other, or build the format with a `ReadRefusal`
([below](#the-callers-functions)): it is called at `length` for the one and at `syntax` for the other, and answers
what is thrown.

**To raise it**, a caller makes a format:

```java
MediaTypeFormat longer = MediaTypeFormat.builder().maxLength(4_096).build();
longer.readMediaType("multipart/signed;micalg=\"" + "a".repeat(2_000) + "\"");   // STANDARD refuses it
```

The options are `maxLength`, from 1 to the table's At most, and `minLength`, which is 0 unless it is set. Each takes a
`long`, and each accessor answers the bound in force as a `long`: `maxLength()` 1,024 and `minLength()` 0 where none
was given. Any other `maxLength`, a negative `minLength`, or one greater than
`maxLength` is refused by `build()` with an `IllegalArgumentException`. There is no way to say no bound: a text longer
than 8,192 code points takes a reader of the caller's own. `maxLengthCeiling()` answers that greatest `maxLength`, a
`long`, of either format, and `build()` holds the option to the same figure. A `MAX_LENGTH` refusal whose `bound()` is
the format's `maxLengthCeiling()` cannot be moved by raising the option. **A value holds no bound**, so `toString()`
may give a text longer than a read takes. A format's write holds the text it would write to the format's bound, as its
read does, and `isWritable` says whether the write would take it.

`FieldGrammar` holds no text to a length, and each of its questions takes time linear in the text. A question that
answers whether, or an index, builds nothing and reads each character once at most, but the list's two:
`listElementStart` reads each comma it steps past, and the character it stops at, twice, and `listElementEnd` reads
back from the comma it ends at over the whitespace before it and the character before that. `tokenStart` and
`owsStart` read from the right. A
`parse` or `tryParse` form reads the text once and builds its value, a `String` no longer than the text, and reads a
quoted string that holds a `quoted-pair` a second time to unescape it. `tokenOrQuotedString` reads its value up to
three times and builds a text at most two characters longer than twice the value. A caller that reads a field bounds
the field.

An `Accept` value is held to its bound in the same way, by `AcceptFormat.builder().maxLength(n).build()`, and refused past it
with an `AcceptConstraintException` ([below](#accept)).

## Use

```java
MediaType type = MediaTypeFormat.STANDARD.readMediaType("Text/HTML; Charset=\"UTF-8\"");   // MediaTypeSyntaxException if not
type.type();                                                             // "text"
type.parameters();                                                       // {charset=utf-8}
type.toString();                                                         // "text/html;charset=utf-8"
MediaTypeFormat.STANDARD.readMediaType("application/ld+json").suffix();  // Optional[json]
Optional<MediaType> maybe = MediaTypeFormat.STANDARD.tryReadMediaType(text);   // empty if not
boolean isOne = MediaTypeFormat.STANDARD.isValid(text);
```

## The formats

`MediaTypeFormat` and `AcceptFormat` each read and write their values under one set of options, built once by
`builder()...build()`: an experiment of the design issue ltr8-io/ltr8-io-standards#99. The builder states what is
valid, and the two refusals, `readRefusal` and `writeRefusal`. `STANDARD` is the format of no option set. A list is the
set it holds: an unset `types` or `suffixes` admits every media type, and an empty one admits none, so `build()`
refuses it. A format is immutable, and as safe to share between threads as its refusals are; the library's own are.
A builder may be changed after it builds, and builds another format.

```java
MediaTypeFormat json = MediaTypeFormat.builder().refuseParameters(true).types("application").suffixes("json")
        .build();
MediaType read = json.readMediaType("Application/LD+JSON");             // MediaTypeConstraintException if refused
json.isValid("application/json;charset=utf-8");                         // false: PARAMETER, a syntax refusal
json.tryReadMediaType("application/xml");                               // Optional.empty(): no json suffix
json.readString("Application/LD+JSON");                                 // "Application/LD+JSON", judged and as given
json.readValue(text, HeldMediaTypes.COMMON);                            // the caller's value function, at the read
json.isValid(buffer, from, to);                                         // no exception made, no refusal called
StringBuilder sink = new StringBuilder();
json.write(sink, read);                                                 // "application/ld+json"
json.isWritable(MediaTypeFormat.STANDARD.readMediaType("text/html"));   // false: its type is not admitted
MediaTypeFormat.builder().maxLength(8_192).build();                     // a text longer than the default 1,024

Accept accept = AcceptFormat.STANDARD.readAccept("text/html,*/*;Q=0.8");
AcceptFormat.STANDARD.write(sink.append(' '), accept);                  // "text/html, */*;q=0.8"
AcceptFormat.STANDARD.readMediaRange("text/*;q=0.5");                   // one element alone
```

**A read** takes a whole text or a range `[from, to)` of one, and is named for what it answers: `readMediaType`,
`readAccept` and `readMediaRange`; `readString`, the text as given, judged by every option; and, on `MediaTypeFormat`,
`readValue(text, value)`, what the caller's `MediaTypeValue` makes of where the components stand. The value function is
given at the read and not on the builder: it is called once, after the text and the options are judged, and never for
a refused text. `tryRead` and each name answer empty in place of refusing; `isValid`, and `AcceptFormat`'s
`isValidMediaRange`, answer whether a read would succeed. Neither calls a refusal, and neither makes an exception, a
value or a range. No read takes octets: the library reads characters (the hub's `docs/differences.md`).

**A refusal** answers the exception to throw, and never a value. Each method is handed what was read or written
first, then the format that refused, so that it can read the options back, and then why. `ReadRefusal` is handed the
sequence and the range, with the parts of a media type the options refuse, and `throwing()` answers the library's own
exceptions. A read's refusal is handed the very sequence the read was given, the same reference, with the range. No
read takes octets, so none hands any. A refusal of the length is handed the count, the text's length in code points,
counted only for the refusal, and then the bound; each is a `long`.

A write's refusal, `WriteRefusal`, is text-only: it is handed the text of what the write was asked to write, and never
the value. The text is whole, with no range, and every index counts from its start. A write of a `String` hands the
caller's `String`, the same reference. A write by parts hands the caller's sequence where the range is all of it, the
same reference, and otherwise `text.subSequence(from, to)`, made only for the refusal: the sequence type's own, a
copy of a `String` or a `StringBuilder`, a view over the caller's buffer of a `CharBuffer`, and whatever a caller's own
type makes. A write
of a `MediaType` refused by `refuseParameters`, `types` or `suffixes` hands the text the write would have appended had
it not been refused: its canonical text, `toString()`, since no option of a format changes the spelling, spelled for
the refusal alone; of `types` and `suffixes` with the parts as a read of it would hand them, and of
`refuseParameters` to `syntax`, for `PARAMETER`, at the index of its first parameter, as a read of that text gives it. A
successful write and `isWritable` spell nothing. A refusal of the length is handed no text at all, since the text may be
long, but the format, the constraint, the count and the bound: of a value, its canonical text's length, counted and not
made. `AcceptFormat`'s only refusal of a value is its length, so a write of an `Accept` or a range spells nothing. The
library's own refusal ignores what it is handed, and its exception holds nothing of the text or the value. Of a write by
parts of a range it is not called for the syntax: the format throws its own exception, whose index counts from the start
of the sequence given, as a read of the range counts it, where a caller's refusal is handed the range's text and an
index from that text's start. No interface has a default or a factory of lambdas, so that each kind of refusal is
answered by the caller. Each format has its own pair, nested in it, since a media type's and `Accept`'s reasons and
constraints are of different types.

| Method | Reached by | What a caller does with it |
|---|---|---|
| `MediaTypeFormat.ReadRefusal.syntax(text, from, to, format, reason, index)` | every read of a text that is not a media type | words the fault from the text, `MediaTypeSyntaxException.detail`, or keeps the reason and the index |
| `MediaTypeFormat.ReadRefusal.length(text, from, to, format, constraint, count, bound)` | every read of a text of a length the options refuse | says how long the text was and what the bound is, without quoting a long text |
| `MediaTypeFormat.ReadRefusal.constraint(text, from, to, format, constraint, slash, subtypeEnd)` | a read of a media type `types` or `suffixes` refuse | names the type or the suffix it does not take, from the parts |
| `MediaTypeFormat.WriteRefusal.syntax(text, format, reason, index)` | a write of a `String` or by parts that is no media type; of a value, only one with a parameter under `refuseParameters`, for `PARAMETER` at its first parameter | the read's wording, of the caller's `String`, of the range written by parts, or of a value's canonical text; the index counts from the text's start |
| `MediaTypeFormat.WriteRefusal.length(format, constraint, count, bound)` | a write of a value, a `String` or parts of a length the options refuse | says the length and the bound; no text is handed, since a media type may be long |
| `MediaTypeFormat.WriteRefusal.constraint(text, format, constraint, slash, subtypeEnd)` | a write of a value, a `String` or parts that `types` or `suffixes` refuse | names the media type it would not write: the caller's `String`, the range written by parts, or of a value the text the write would have appended, its canonical text; the parts count from the text's start |
| `AcceptFormat.ReadRefusal.syntax(text, from, to, format, reason, index)` | every read of a text that is no field or range | keeps or words the reason and the index |
| `AcceptFormat.ReadRefusal.length(text, from, to, format, constraint, count, bound)` | every read of a text of a length the options refuse | says the length and the bound |
| `AcceptFormat.WriteRefusal.syntax(text, format, reason, index)` | a write of a `String` that is no field; never a value | the read's wording, of the caller's own text, the same reference; its range is the whole text, so none is handed |
| `AcceptFormat.WriteRefusal.length(format, constraint, count, bound)` | a write of an `Accept`, a range or a `String` of a length the options refuse | says the length and the bound; no text is handed, since a field may be long |

A media type's constraints are of two kinds, and each reaches one method: `MIN_LENGTH` and `MAX_LENGTH` arrive at
`length` alone, with their bound, and `TYPES` and `SUFFIXES`, which have no figure, at `constraint` alone.
`Accept`'s two constraints are both of the length.

Each format has exactly one read `(CharSequence)T`, one read of a range `(CharSequence,int,int)T` and one write
`(StringBuilder,T)void` of each type it reads, so a caller binds them by their shape alone: `MediaType` and `String` on
`MediaTypeFormat`, and `Accept`, `MediaRange` and `String` on `AcceptFormat`.

**A write** appends to a `StringBuilder` the text that the same format's read gives back as the same value, and
refuses where that read would refuse the text, appending nothing. Nothing is rounded or changed beyond the canonical
spelling. Its length is counted, not made, and judged as a read's: a value read under `maxLength(8_192)` and written
under the default bound is refused for its length if its text has more than 1,024 code points.

**A value a format reads is a value it writes, for every option but the bound on the length.** The bound judges the
text read; a write chooses one spelling, the canonical text, which may be shorter than `minLength` or longer than
`maxLength` though the text read was within them, and `isWritable` answers false of it. A media type's or a range's
canonical text is never longer than the text read, and can be shorter: `a/b ; c=d`, read under `minLength(9)`, writes
`a/b;c=d`. An `Accept`'s can be longer, by its `", "` joins: the hub's case `choice-accept-length.default.9`, 256
ranges joined by bare commas, is 1,024 code points and `STANDARD` reads it, and its canonical text is 1,279, which
`STANDARD` does not write ([below](#accept)). `readString` and `write(sink, String)` always go both ways.

| Write | Text | Refused for | The same value means |
|---|---|---|---|
| `MediaTypeFormat.write(sink, MediaType)` | the canonical text, `toString()` | its length, then a parameter under `refuseParameters`, for `PARAMETER`, then `types` and `suffixes` | `MediaType.equals` |
| `MediaTypeFormat.write(sink, text, from, to, slash, subtypeEnd)` | the range as given | what a read of the range refuses; parts a read would not hand are an `IllegalArgumentException` | the same text, so the same parts |
| `MediaTypeFormat.write(sink, String)` | the text as given | what `readString` refuses | the same text |
| `AcceptFormat.write(sink, Accept)` | the canonical text, `toString()` | its length | `Accept.equals` |
| `AcceptFormat.write(sink, MediaRange)` | the canonical text, `toString()` | its length | `MediaRange.equals` |
| `AcceptFormat.write(sink, String)` | the text as given | what `readString` refuses | the same text |

The canonical text of a media type chooses each spelling the value does not hold, and no option changes it: the type,
subtype and parameter names in lowercase; `charset`'s value in lowercase; the parameters in the order of their names;
each value a token where it is one and otherwise a quoted string, with a backslash before each `"` and `\` and before
nothing else; `;` with no whitespace either side; and no empty parameter. `Accept` joins its ranges with `", "`, as
RFC 9110 section 5.3 advises, and a range writes its weight last, as `;q=` and the fewest digits, and not at all where
it is 1. The text of a caller's own spelling is kept by the write of a `String` or of the parts.

`isWritable(value)`, `isWritable(text)` and `isWritable(text, from, to, slash, subtypeEnd)` of the parts are whether
the same format's write would take it: each calls no refusal and makes no exception, and allocates what the write's
own judging does. `isWritable(text)` is true exactly where `write(sink, text)` would write, which is what `isValid(text)`
answers. A caller who wants what a write breaks writes, and its refusal is handed it. A format's option accessors
answer what holds in it: `minLength()` and `maxLength()` the bounds in force, the defaults included, and
`refuseParameters()` its boolean, false unless it was given true; and, where an unset option is no restriction,
`types()` and `suffixes()` an `Optional` of the list, each empty where it was not set. `maxLengthCeiling()` answers
the greatest `maxLength` the builder takes, 8,192.

## The caller's functions

The library scans and judges; the caller can decide what is built, at the read, and what is thrown, on the builder.
`readValue(text, value)` takes a `MediaTypeValue<T>`, which makes the result from the text and the ranges of its
components (the type is `[from, slash)`, the subtype `[slash + 1, subtypeEnd)`, the parameters `[subtypeEnd, to)`),
and returns its `T`. A value function may not answer null: every read through it, `readValue` and `tryReadValue`
alike, throws a `NullPointerException` whose message is `the value function answered null`. The text and the options
are judged in place before the value function is called, so a refused media type is never built. `MediaType::of` is
one value function and `HeldMediaTypes` another ([below](#held-media-types)). `tryReadValue` answers a refusal empty,
and only a refusal. `AcceptFormat` takes no value function.

A `MediaTypeFormat.ReadRefusal`, given to the builder by `readRefusal`, answers the exception a read throws: for text
that is not a media type, with the reason and the index `MediaTypeSyntaxException` would carry; for text of a length the
options refuse, with the constraint, the count and the bound; and for a media type they refuse, with the same ranges and the
constraint. Each method is handed the text and the range given and the format, so a refusal that captures nothing serves
every call and every format it is given to. It answers no value, and has no default: every format has a bound on a
text's length, whatever its options, so a refusal that answered only `syntax` would be reached for a long text.
`tryRead` and `isValid` never call it. `MediaTypeSyntaxException.detail` words a refusal from the arguments `syntax`
receives, for a caller that leads with its own subject and builds no exception of the library's. `MediaType.of` judges
the components again as it builds, so no arguments a read would not give make a media type.

```java
// The caller's own exception: one exception per refusal, not two. Built once, immutable, and safe to share.
MediaTypeFormat request = MediaTypeFormat.builder().types("application").suffixes("json")
        .readRefusal(new MediaTypeFormat.ReadRefusal() {
            public RuntimeException syntax(CharSequence t, int from, int to, MediaTypeFormat format, Reason reason,
                    int index) {
                return new BadRequest("not a media type: it " + MediaTypeSyntaxException.detail(t, from, to, reason,
                        index));
            }

            public RuntimeException length(CharSequence t, int from, int to, MediaTypeFormat format,
                    Constraint constraint, long count, long bound) {
                return new BadRequest("a media type of " + count + " code points is past " + bound);
            }

            public RuntimeException constraint(CharSequence t, int from, int to, MediaTypeFormat format,
                    Constraint constraint, int slash, int subtypeEnd) {
                return new BadRequest("not a media type of " + format.types().orElseThrow());
            }
        })
        .build();
MediaType type = request.readMediaType(text);
MediaType read = request.readMediaType(buffer, from, to);
```

A refusal that keeps the reason and the index where the caller holds them, and answers one exception it holds with
no stack trace, makes a read that allocates nothing on either side ([below](#what-a-read-allocates)).

## What the parsers became

The formats replace the parsers. Each method removed, and what a caller writes in its place:

| Removed | In its place |
|---|---|
| `MediaType.parse(text)` | `MediaTypeFormat.STANDARD.readMediaType(text)` |
| `MediaType.tryParse(text)` | `MediaTypeFormat.STANDARD.tryReadMediaType(text)` |
| `MediaType.isValid(text)` | `MediaTypeFormat.STANDARD.isValid(text)` |
| `MediaType.parser()` | `MediaTypeFormat.builder()` |
| `MediaTypeParser.ANY` | `MediaTypeFormat.STANDARD` |
| `MediaTypeParser.parse(text)`, `parse(text, from, to)` | `MediaTypeFormat.readMediaType`, or `readValue(text, value)` of a value function |
| `MediaTypeParser.tryParse(text)` | `MediaTypeFormat.tryReadMediaType`, or `tryReadValue(text, value)` |
| `MediaTypeParser.isValid(text)` | `MediaTypeFormat.isValid(text)`, also over a range |
| `MediaTypeParser.violation(mediaType)` | `MediaTypeFormat.isWritable(mediaType)`, a boolean; what a write breaks is handed to its refusal |
| `MediaTypeParser.minLength()`, `maxLength()` | the same on `MediaTypeFormat`, each the `long` in force |
| `MediaTypeParser.types()`, `suffixes()` | the same on `MediaTypeFormat`, answering an `Optional` of the list, empty where unset |
| `MediaTypeParser.allowParameters()` | `MediaTypeFormat.refuseParameters()`, its negation |
| `MediaTypeParser.Builder`, its options | `MediaTypeFormat.Builder`, the same options under the same names, but `allowParameters(b)`, which is `refuseParameters(!b)` |
| `MediaTypeParser.Builder.reading(value, refusal)` | `readValue(text, value)` at the read, and `Builder.readRefusal(refusal)` |
| `MediaTypeRefusal<T>` | `MediaTypeFormat.ReadRefusal`, whose methods answer the exception to throw and no value |
| `MediaTypeRefusal.throwing()` | `MediaTypeFormat.ReadRefusal.throwing()` |
| `MediaTypeRefusal.of(syntax, length, constraint)`, `SyntaxFunction`, `LengthFunction`, `ConstraintFunction` | a `ReadRefusal` of the caller's, each method its own |
| `Accept.parse(text)` | `AcceptFormat.STANDARD.readAccept(text)` |
| `Accept.tryParse(text)` | `AcceptFormat.STANDARD.tryReadAccept(text)` |
| `Accept.isValid(text)` | `AcceptFormat.STANDARD.isValid(text)` |
| `Accept.parser()` | `AcceptFormat.builder()` |
| `MediaRange.parse(text)` | `AcceptFormat.STANDARD.readMediaRange(text)` |
| `MediaRange.tryParse(text)` | `AcceptFormat.STANDARD.tryReadMediaRange(text)` |
| `MediaRange.isValid(text)` | `AcceptFormat.STANDARD.isValidMediaRange(text)` |
| `AcceptParser.ANY` | `AcceptFormat.STANDARD` |
| `AcceptParser.parse`, `tryParse`, `isValid` | `AcceptFormat.readAccept`, `tryReadAccept`, `isValid` |
| `AcceptParser.parseRange`, `tryParseRange`, `isValidRange` | `AcceptFormat.readMediaRange`, `tryReadMediaRange`, `isValidMediaRange` |
| `AcceptParser.minLength()`, `maxLength()` | the same on `AcceptFormat`, each the `long` in force |
| `AcceptParser.Builder` | `AcceptFormat.Builder`, whose `minLength` and `maxLength` take a `long` |

A refusal function that answered a value, a sentinel or a `Boolean`, has no place: a read answers its value or
throws, and a caller that wants an answer with no exception asks `tryRead` or `isValid`. The exceptions, their
reasons and constraints, `MediaType.of`, `MediaType.isRestrictedName`, `MediaTypeValue`, `HeldMediaTypes` and
`FieldGrammar` are as they were.

## The field grammar

`FieldGrammar` asks of a text what RFC 9110 section 5 says of a field. Each question takes a whole
`CharSequence` or a range `[from, to)` of one, and an index counts UTF-16 units from the start of the
sequence given.

- **A `tchar`** is a letter, a digit or one of ``! # $ % & ' * + - . ^ _ ` | ~`` (section 5.6.2), and a
  **token** one or more of them: `isTchar(c)`, `isToken(text)`, and `tokenEnd(text, from, to)` and
  `tokenStart(text, from, end)`, where a run of them ends and begins. **A field name** is a token
  (section 5.1): `isFieldName(text)`.
- **A field's whitespace**, section 5.6.3's `OWS`, `RWS` and `BWS`, is a space and a tab and nothing else,
  and not what `Character.isWhitespace` takes: `isOwsChar(c)`, and `owsEnd(text, from, to)` and
  `owsStart(text, from, end)`, where a run of them ends and begins, the step past the whitespace about a
  list's `,` or a parameter's `;`.
- **A list**, section 5.6.1's, is a list-based field's value: elements separated by commas, with whitespace
  beside them, and empty elements, which a recipient ignores. `listElementStart(text, from, to)` is where
  the next element begins, past commas, whitespace and empty elements, and `listElementEnd(text, from, to)`
  where the element that begins there ends, before the whitespace before its comma. A comma in a quoted
  string separates nothing. The list is split and not judged: a quoted string never closed runs to the end,
  a control or a character beyond ASCII is its element's, and whitespace at either end of the field is
  handed over with the element beside it, each for the caller to judge by the element's grammar. It is
  RFC 9110's list, not RFC 9651's List, and a comment's parentheses delimit nothing in it. It is for a field
  whose elements are tokens, parameters and quoted strings, as `Accept`'s are, and not for one whose element
  may hold a `"` or a `\` that is no quoted string's: an entity-tag may end in `\` (section 8.8.3), so in
  `"abc\", "x"` it takes the `\` to escape the `"` and finds one element where `If-None-Match` holds two.
- **A quoted string** is `"`, characters and `quoted-pair`s, and `"` (section 5.6.4): a character in it
  is a tab, a space or visible ASCII but `"` and `\`, and a `quoted-pair` is `\` and a tab, a space or
  visible ASCII, standing for the character after the `\`. `parseQuotedString`, `tryParseQuotedString`
  and `isQuotedString` read one, the first two to the value it quotes. `tokenOrQuotedString(value)`
  writes a value as a media type writes a parameter's: as itself where it is a token, and otherwise
  quoted, with a `\` before each `"` and `\` and before nothing else.
- **A field value** is visible ASCII, with spaces and tabs between and none at either end (section 5.5);
  it may be empty. `parseFieldValue`, `tryParseFieldValue` and `isFieldValue` read one, the first two to
  the text as a `String`.

RFC 9651's structured fields have a Token and a String of their own, and neither is this grammar's: its
Token begins with a letter or `*` and may hold `:` and `/`, and its String admits no tab and escapes only
`"` and `\`. No question here reads a structured field.

Nothing beyond US-ASCII is read, in a quoted string or a field value, as the media type reads none.
RFC 9110 admits `obs-text`, the octets 0x80 to 0xFF, in both. A `CharSequence` is text, and a reader of
text cannot tell a field read one character an octet from one decoded as UTF-8, so every character from
U+0080 up is refused, U+0080 to U+00FF among them. A media type's parameters are read and written by
these same rules, so the two cannot part.

A refusal is a `FieldSyntaxException`, an `IllegalArgumentException`, whose `reason()` says what is wrong
and `index()` where. It holds nothing of the text, as every refusal of the library does. Faults are met
from the left: a field value's leading whitespace first, then each character, then trailing whitespace.

| Reason | What is wrong | `index` |
|---|---|---|
| `NO_OPENING_QUOTE` | the text does not begin with `"` | where the text begins |
| `UNCLOSED_QUOTE` | the quoted string has no closing `"` | the opening `"` |
| `QUOTED_PAIR` | a `\` not followed by a tab, a space or visible ASCII | the `\` |
| `QUOTED_CHARACTER` | a control, DEL or a character beyond ASCII in a quoted string, or in a value `tokenOrQuotedString` is given | that character |
| `AFTER_CLOSING_QUOTE` | the text goes on after the closing `"` | the character after it |
| `LEADING_WHITESPACE` | the field value begins with a space or a tab | where the text begins |
| `TRAILING_WHITESPACE` | the field value ends in spaces or tabs | the first of them |
| `CR_LF_OR_NUL` | a CR, an LF or a NUL in the field value, which RFC 9110 calls dangerous | that character |
| `CONTROL` | another control, or DEL, in the field value | that character |
| `BEYOND_ASCII` | a character beyond US-ASCII in the field value | that character |

A minor version may add a reason; a caller that matches every reason keeps a default arm. The field
grammar has this one kind of refusal, so it has no sealed base, and a `FieldSyntaxException` is not a
`MediaTypeParserException`, whose kinds are a media type's. So a `catch (MediaTypeParserException e)` does not catch a
refusal of the field grammar: a caller catches `FieldSyntaxException` for it, or `IllegalArgumentException`, which
every refusal of the library extends.

```java
FieldGrammar.isToken("no-cache");                                        // true
FieldGrammar.isFieldName("Content-Type");                                // true
FieldGrammar.parseQuotedString("\"a \\\"b\\\"\"");                       // a "b"
FieldGrammar.tokenOrQuotedString("utf-8");                               // utf-8
FieldGrammar.tokenOrQuotedString("a b");                                 // "a b"
FieldGrammar.isFieldValue("max-age=0, no-cache");                        // true
FieldGrammar.owsEnd("a, \tb", 2, 5);                                     // 4, where b begins
FieldGrammar.listElementStart(" , a, \"b,c\"", 0, 11);                  // 3, where a begins
FieldGrammar.listElementEnd(" , a, \"b,c\"", 6, 11);                    // 11: the comma is quoted
FieldGrammar.parseFieldValue("a\r\nb");                                  // FieldSyntaxException: CR_LF_OR_NUL at 1
FieldGrammar.parseFieldValue(line, colon + 2, line.length() - 2);        // a range of a larger text
```

## Held media types

A library reading the same few media types over and over need not build each one again. `HeldMediaTypes` is a
`MediaTypeValue<MediaType>` that holds a fixed set of media types: where the media type a text spells is equal to one
it holds, it returns that instance, compared in place and allocating nothing, and otherwise it builds the value as
`readMediaType` does.

```java
MediaType type = HeldMediaTypes.COMMON.parse("Application/JSON");       // the instance held, nothing allocated
HeldMediaTypes.COMMON.parse(buffer, from, to);                           // the same, over a range
HeldMediaTypes.COMMON.parse("application/hal+json");                     // held by none: what readMediaType returns

// Through a format's read it is a value function like any other.
MediaTypeFormat json = MediaTypeFormat.builder().types("application").suffixes("json").build();
MediaType held = json.readValue("Application/Problem+JSON", HeldMediaTypes.COMMON);

// The caller's own set, built once.
HeldMediaTypes mine = HeldMediaTypes.holding(MediaTypeFormat.STANDARD.readMediaType("application/vnd.example+json"),
        MediaTypeFormat.STANDARD.readMediaType("text/plain;format=flowed;charset=utf-8"));
```

**What matches.** A text matches a held media type exactly where `equals` would say so of the value a read builds
from it: the type, subtype and parameter names without case, the parameters as a map whatever their order, spacing
and empty separators, a quoted value as its token, and `charset`'s value without case. So
`text/plain; Charset="UTF-8"` returns the held `text/plain;charset=utf-8`, and `text/plain;format=flowed` does not.
A text with parameters can match, because `charset=utf-8` is the parameter HTTP's `Content-Type` most often carries,
and building a media type for `text/html; charset=utf-8` on every response is the cost this exists to remove. The
instance returned is equal to what a read returns, with the same `toString()`, components and hash, in every
respect but identity, since a media type holds no trace of how it was spelled.

**What is held.** `HeldMediaTypes.COMMON` holds the media types HTTP APIs and web servers exchange most, each
registered with [IANA](https://www.iana.org/assignments/media-types/) but for `text/event-stream`, which the HTML
standard defines and the registry does not list, and the `charset=utf-8` form of the three that servers commonly
send with it:

`application/atom+xml`, `application/cbor`, `application/x-www-form-urlencoded`, `application/gzip`,
`application/json`, `application/json;charset=utf-8`, `application/ld+json`, `application/octet-stream`,
`application/pdf`, `application/problem+json`, `application/problem+xml`, `application/protobuf`,
`application/xhtml+xml`, `application/xml`, `application/yaml`, `application/zip`, `font/woff2`, `image/avif`,
`image/gif`, `image/jpeg`, `image/png`, `image/svg+xml`, `image/webp`, `multipart/form-data`, `multipart/mixed`,
`multipart/related`, `text/css`, `text/csv`, `text/event-stream`, `text/html`, `text/html;charset=utf-8`,
`text/javascript`, `text/markdown`, `text/plain`, `text/plain;charset=utf-8`, `text/xml`.

A media type in wide use that IANA does not register, `application/x-ndjson` or `application/rss+xml`, is not
held; `holding` takes it.

A body's `multipart/form-data` carries its own `boundary`, so it matches nothing held and is built; the bare one held
is the value a caller names. `holding` takes the caller's own set, of any media types with up to 64 parameters; of
two equal, the first is held, and `mediaTypes()` lists them in the order given.

`HeldMediaTypes.parse` reads a held text without the format's judgement: a match is a media type by construction,
its type and subtype equal to names held and its parameters read by RFC 9110's grammar, and a text that matches
none goes to `MediaTypeFormat.STANDARD`. Given to a format's `readValue`, it is called after the judgement, as any
value function is, so the format's options are judged first.

## Accept

`AcceptFormat.STANDARD.readAccept(text)` reads the value of an `Accept` field (RFC 9110 §12.5.1): the media ranges it
lists, in the order it gives them, each with its weight. `accept.weight(mediaType)` is the weight the field gives a
media type.

```java
Accept accept = AcceptFormat.STANDARD.readAccept("text/html, application/xhtml+xml, application/xml;q=0.9, */*;q=0.8");
MediaTypeFormat types = MediaTypeFormat.STANDARD;
accept.weight(types.readMediaType("text/html"));                         // 1000: weight 1
accept.weight(types.readMediaType("application/xml"));                   // 900: weight 0.9
accept.weight(types.readMediaType("image/png"));                         // 800, by */*
accept.ranges().get(3).type();                                           // "*"
accept.toString();                                                       // "text/html, application/xhtml+xml, ..."
Optional<Accept> maybe = AcceptFormat.STANDARD.tryReadAccept(text);      // empty if not
boolean isOne = AcceptFormat.STANDARD.isValid(text);
```

**The text is the field's combined value.** A request may carry `Accept` on several field lines. Its value is the
lines' values in order, joined by commas (RFC 9110 §5.2, §5.3), so a caller with several lines joins them with `", "`
and reads the one text: the first line alone holds only part of what the request prefers. One line's value is the
combined value of one line.

**A media range** is `*/*`, every media type; `type/*`, every subtype of one type; or `type/subtype`, one media type;
each with parameters. It is a `MediaRange`, a type of its own: a range is a pattern over media types and not one, so
`MediaTypeFormat.readMediaType` refuses it, with the reason `MEDIA_RANGE`. Its type and subtype are RFC 6838 names, as a
media type's are, or `*`; `*/html` is no range. Its parameters are read and compared as a media type's are: names
without case, a quoted value equal to its token, only `charset`'s value folded, and a name repeated refused. A parameter
named `q`, in any case and wherever it stands among them, is the range's weight and no parameter of it, as RFC 9110
§12.5.1 has a recipient read it: `text/html;q=0.5;level=1` is `text/html;level=1` at 0.5. A second `q` is a repeated
parameter.

**A weight** is RFC 9110 §12.4.2's `qvalue`: `0` or `1`, then optionally `.` and up to three digits, all zero after a
`1`. It is read by that grammar and no reader of floating point, so `NaN`, `.5`, `1e0`, `0.1234`, `1.001`, `2` and
the quoted `"0.5"` are refused, and `0.` and `1.` are admitted, as the grammar admits them. `MediaRange.weight()` holds
it in thousandths, an `int` from 0 to 1,000, 1,000 where the range has no `q`: three decimal places are all a weight
has, so the `int` holds each exactly, as a `double` does not hold 0.001, and weights compare as integers.

**The list** is read by RFC 9110 §5.6.1's rule for a recipient: ranges separated by a comma with optional whitespace
around it, and empty elements, as in `text/html, , */*` or a trailing `, ` from joining an empty line, admitted and
counted for nothing, whitespace beside a comma among them. Section 5.5 says "A field value does not include leading
or trailing whitespace", and has the parser of a field line exclude it before evaluating the value, so a value handed
over has none. This library refuses whitespace at the ends of the text it is handed, beside no comma, as its reading
of a value already trimmed: `" text/html"` and `"text/html "` are refused, and `"text/html, "` and `" ,text/html"`,
whose whitespace is beside a comma, are read. A comma within a quoted parameter value
separates nothing.

**The weight of a media type** is that of the most specific range that matches it (§12.5.1). A range matches a media
type whose type is the range's, or the range's is `*`, whose subtype is the range's, or the range's is `*`, and which
has each of the range's parameters with the same value; it may have others. `type/subtype` is more specific than
`type/*`, which is more specific than `*/*`; of two of one kind, the one with more parameters is the more specific;
and of two as specific, the first in the field decides. A media type no range matches has the weight 0, not acceptable
(§12.4.3). RFC 9110's Table 5 is a test, with the weight of `text/html;level=3` as the RFC's verified erratum 7138
corrects it, 0.3.

**Present and empty, or absent.** The empty text, or one of empty elements alone such as `,`, is an `Accept` of no
range, and `ranges()` is empty: §12.5.1's grammar, `#( media-range [ weight ] )`, admits it. Every media type's weight
is then 0, by RFC 9110 §12.4.3: "If no wildcard is present, values that are not explicitly mentioned in the field are
considered unacceptable." So **a caller that serves only where `weight(...) > 0` answers every client that sends an
empty `Accept` with 406 (Not Acceptable).** §12.4.1 lets a server do that or disregard the field, when nothing it has is
acceptable: "the origin server can either honor the header field by sending a 406 (Not Acceptable) response or disregard
the header field by treating the response as if it is not subject to content negotiation for that request header field."
Which to do is the caller's; `accept.ranges().isEmpty()` tells it that it has this case. A request with no `Accept`
field has no preference (§12.4.1), which is no `Accept` value: a caller with no field treats every media type as
acceptable at weight 1, and reads no text. `AcceptFormat.STANDARD.readAccept("*/*")` gives every media type that weight.

`weight` answers one question; choosing what to send among what a server has is the caller's, which ranks its own
representations by the weights it is given. The library has no method that chooses.

**Refused** with an `AcceptSyntaxException`, whose `reason()` and `index()` are as a media type's: the reasons a
media type has keep their names, of the range they are found in, and `WEIGHT` is a `q` whose value is not a weight.
The ranges are judged from the left, each wholly before the next, and each as a media type is, its weight's value
last. An index counts UTF-16 units from the start of the sequence given. A text longer than its bound is refused
with an `AcceptConstraintException`, whose `constraint()` is `MAX_LENGTH`, or `MIN_LENGTH` where one is set, whose
`bound()` is the figure and whose `count()` is the text's code points, of the text read or of the canonical text a
write would have written. Both are an `AcceptParserException`, a sealed base of their own beside
`MediaTypeParserException` and not under it, which extends `IllegalArgumentException`; neither read throws the other's
kinds. A refusal holds nothing of the text: its message states the reason and the index, or the count and the bound.

**One media range alone.** `AcceptFormat`'s `readMediaRange(text)`, `tryReadMediaRange` and `isValidMediaRange` read
one element of an `Accept` list, the range and its weight, by the same code `readAccept` reads each element with, so a
caller that splits a list itself gets, for each element, the answer `readAccept` gives of it. A range alone holds no
comma outside a quoted string and no whitespace at either end, and the empty text is no range. It is held to the
format's `minLength` and `maxLength`, 1,024 code points by default, and `readMediaRange(text, from, to)` reads one over
a range of a larger text, its index counted from the text's start. Its refusals are `Accept`'s, with the same reasons.

```java
MediaRange range = AcceptFormat.STANDARD.readMediaRange("text/*;q=0.5");   // AcceptSyntaxException if not
range.weight();                                                          // 500
range.matches(MediaTypeFormat.STANDARD.readMediaType("text/plain"));     // true
```

**A lenient reading.** `readAccept` refuses the field for one malformed element, which is strict and the
library's way. A caller that would rather drop such an element and keep the client's other choices walks the list
with `FieldGrammar`'s list questions and reads each element alone. Over a field `readAccept` accepts it gives
exactly the ranges and weights `readAccept` gives; it holds no field to a length, and each element to 1,024 code
points:

```java
int n = text.length();
List<MediaRange> ranges = new ArrayList<>();
for (int from = FieldGrammar.listElementStart(text, 0, n), to; from < n;
        from = FieldGrammar.listElementStart(text, to, n)) {
    to = FieldGrammar.listElementEnd(text, from, n);
    AcceptFormat.STANDARD.tryReadMediaRange(text, from, to).ifPresent(ranges::add);
}
```

RFC 9110 section 2.4 lets a recipient do so: "Unless noted otherwise, a recipient MAY attempt to recover a usable
protocol element from an invalid construct." The ranges kept are a `List<MediaRange>` and not an `Accept`, and
the library makes no `Accept` of ranges a caller holds; a caller that wants `Accept.weight`'s answer over them reads
their canonical texts joined with `", "` by a format whose `maxLength` holds the text joined. That text may be longer
than the field: `readAccept` reads `a/b,a/b`, of 7 characters, and its canonical text, `a/b, a/b`, is 8, so a field
of 1,023 characters may write a text past the 1,024 that `STANDARD` takes, and `STANDARD.write` refuses it for its
length. An `Accept`, like a media type, holds no bound itself.

```java
AcceptFormat longer = AcceptFormat.builder().maxLength(8_192).build();
Accept many = longer.readAccept(text);                                   // up to 8,192 code points
Accept part = longer.readAccept(buffer, from, to);                       // a range of a larger text
MediaRange one = longer.readMediaRange(buffer, from, to);                // one element, to the same bound
```

The bound on the length bounds the number of ranges and of empty elements, and the read takes time linear in the
text, so no option counts them. A walk of the list reads each character at most three times: the whitespace before a
comma, the comma and each element's first character three times, an element's last character twice where whitespace
or a comma follows it, and every other character once. Each element is then read as a media type's text is, a fixed
number of times a character.

## What a read allocates

Bytes allocated per call, for the input named. **Beyond the value** is what a successful call allocates and drops:
its bytes less the bytes of building the same value directly, over fresh copies of the same strings and with the
empty map and the name `charset` that every value shares. A `tryRead`'s `Optional` (16 bytes) is counted beyond the
value. For a form that returns a `boolean`, the figure is everything it allocates. A thrown refusal is the exception,
its message and its stack trace, most of it the stack trace, which grows with the caller's stack: these were measured
with the read called from a frame 103 deep. `STANDARD` is `MediaTypeFormat.STANDARD`.

| Entry point | Returns | Beyond the value, on success | Refusal, throwing | Refusal, not throwing |
|---|---|---|---|---|
| `STANDARD.readMediaType` of `text/html;charset=utf-8` | `MediaType` (288) | 0 | 2,920, `text/html;charset` | |
| `STANDARD.readMediaType` of `application/json` | `MediaType` (128) | 0 | | |
| `STANDARD.readMediaType` of `text/html;charset="utf-8"` | `MediaType` (288) | 0 | | |
| `STANDARD.readMediaType` of `Text/HTML; Charset="UTF-8"` | `MediaType` (288) | 144: `Text`, `HTML` and `UTF-8` as read, each copied before it is folded | | |
| `STANDARD.readMediaType` of a `StringBuilder` holding `text/html;charset=utf-8` | `MediaType` (288) | 0 | | |
| `STANDARD.tryReadMediaType` | `Optional<MediaType>` | 16: the `Optional` | | 0 |
| `STANDARD.isValid` | `boolean` | 0 | | 0 |
| `STANDARD.isValid` of `text/plain;a=1;b=2` | `boolean` | 304: the names read, held to find a repeat | | 320, `text/plain;a=1;A=2` |
| no parameters, `types("application")`, `suffixes("json")`: `readMediaType` of `application/ld+json` | `MediaType` (128) | 0 | 2,912, `text/html;charset`, for `PARAMETER`; 2,928, `application/xml`, a `MediaTypeConstraintException` | |
| the same format, `tryReadMediaType` | `Optional<MediaType>` | 16 | | 0 |
| the same format, `isValid` | `boolean` | 0 | | 0 |

A format's `readValue` with the caller's functions, with no option set and with the configured format's, each
measured whole, ranged and over a `StringBuilder`; `application/xml` is the constraint refusal. A held value is a
`MediaType` the value function holds in a static field, a held exception one the refusal holds, made with no stack
trace, and the functions capture nothing. The value function is held in a field and the refusal by the format, so a
call captures nothing either: its `tryReadValue` allocates the `Optional` (16) beyond what the value function returns,
and nothing for a refusal.

| Functions | On success | Refusal of the text | Refusal by a constraint |
|---|---|---|---|
| `MediaType::of`, `ReadRefusal.throwing()` | the `MediaType`, nothing beyond | 2,920; 2,912 of the configured format, for `PARAMETER` | 2,928 |
| a value function returning a held `MediaType`, a refusal answering a held exception | 0 | 0; 320 for `text/plain;a=1;A=2` | 0 |

`HeldMediaTypes.COMMON`, through its own `parse` (whole, ranged and over a `StringBuilder`) and as the value function
of a format's `readValue`, with no option set and with the configured format's:

| Input | On success |
|---|---|
| a media type held, in any spelling: `application/json`, `Application/Problem+JSON`, `Text/HTML; Charset="UTF-8"` | 0 |
| a media type held by none: `application/hal+json`, `text/html;charset=iso-8859-1` | the `MediaType` (128, 296), nothing beyond |

A refusal costs what `readMediaType`'s does.

A text refused for its length, past 1,024 code points, allocates nothing but where it throws, and there 2,904.

`FieldGrammar`. The questions that answer a `boolean` or an index are measured whole, ranged and over a
`StringBuilder` among them; `parseQuotedString` of `"utf-8"`, `parseFieldValue` and `tryParseFieldValue` whole or
ranged, and over a `StringBuilder`; each other row whole:

| Entry point | Returns | Beyond the value, on success | Refusal, throwing | Refusal, not throwing |
|---|---|---|---|---|
| `isTchar`, `isToken`, `isFieldName`, `tokenEnd`, `tokenStart`, `isOwsChar`, `owsEnd`, `owsStart`, `listElementStart`, `listElementEnd`, `isQuotedString`, `isFieldValue` | `boolean`, `int` | 0 | | 0 |
| `parseQuotedString` of `"utf-8"` | `String` (48) | 0 | 2,904, `"utf-8` | |
| `parseQuotedString` of `"a\"b"` | `String` (48) | 24: the array it is built in | | |
| `tryParseQuotedString` | `Optional<String>` | 16: the `Optional` | | 0 |
| `parseFieldValue` of `max-age=0, no-cache` | `String` (64), none where the text is a whole `String` | 0 | 2,920, a CR and an LF within | |
| `tryParseFieldValue` | `Optional<String>` | 16 | | 0 |
| `tokenOrQuotedString` of a token | `String`, the one given where it is a `String` | 0 | | |

The other reads and the writes, `FormatParseAllocationTest`. A write is into a `StringBuilder` with room:

| Entry point | Allocates |
|---|---|
| `MediaTypeFormat.STANDARD.readMediaType` of `text/html;charset=utf-8` | the `MediaType` (288), nothing beyond |
| `readValue` with a function returning a held value; `readString` of a whole `String`; `isValid`, refused or not; `tryRead` refused | 0 |
| `tryReadValue` with a function returning a held value | 16: the `Optional` |
| `write` of `application/json`, configured or not; `write` of a `String`; `isWritable` of `application/json`, and of parts | 0 |
| `write` of `text/html;charset=utf-8` | 88: the walks of the map of parameters, to count the text and then to write it |
| a write refused, thrown, `text/html;charset=utf-8` under no parameters, for `PARAMETER` | 3,064 |
| the same write refused through a refusal that answers an exception it holds | 152: the walk of the map that counts the text, as `isWritable` makes it, and the canonical text spelled for the refusal, 80 |
| the same value refused for its length, `maxLength(10)`, through such a refusal | 72: the walk that counts it; no text is spelled |
| a write of a `String`, or by parts of all of a text, refused through such a refusal, for its syntax, its length or an option | 0 |
| a write by parts of a range of a larger text, `text/html` of `<text/html>`, refused through such a refusal for an option | 56: the range's `subSequence`, a `String` of nine, made for the refusal |
| an `Accept` write refused for its length through such a refusal: of the field above, of a range, of a `String`, of `a/b;q=2` | 32, the walk that counts the list; 0; 0; 24 |
| `AcceptFormat.STANDARD.isValid` of `text/html, application/xml;q=0.9, */*;q=0.8`, and `readString` and `write` of it as a `String` | 48: an array of two `int`s a range with parameters, where its weight stands |
| `isValid` refused, `text/html, application/xml;q=2`; `isValidMediaRange` of `application/xml;q=0.9` | 24 |
| `write` of the `Accept` of that text | 64: the walks of its list of ranges |
| `write` of a range of no parameter | 0 |
| `isWritable` of that `Accept`; of a range | 32, the walk that counts the list; 0 |

These rows were measured on JDK 21.0.12 (Oracle HotSpot, arm64) in the interpreter, in the layout below, and are held
as ceilings on JDK 21 and 27; the rows above them on JDK 25.0.2.

The text is read by index, judged in place, and copied only into the strings of the value built, so a whole text, a
range `[from, to)` and a `CharSequence` that is not a `String` cost the same. Text already in lowercase, quoted or
not, allocates nothing beyond the value. A type, a subtype, a parameter name other than `charset` or a `charset`
value with a capital in it is copied, then folded into the string kept by `String.toLowerCase`: folding it in an
array instead drops less, and makes the read slower. A quoted value with a `quoted-pair` is built in an array the
string is copied from. A media type with no parameters holds the one empty map every such value shares, and the name
`charset` is one string in any spelling, so a read builds neither. A media type with a second parameter holds the
names read so far, folded, so that a repeat is found without reading the parameters again.

Measured on JDK 25.0.2 (Oracle HotSpot, 64-bit, arm64), with compressed oops and class pointers and without compact
object headers, **in the interpreter** (`-Xint`). The interpreter allocates exactly what the bytecode does, the same
on every run; compiled code only allocates less, because C2 removes some objects at some call sites and not at
others. So each figure is the most a call allocates.

`MediaTypeParseAllocationTest` and `FormatParseAllocationTest` hold each figure here as a ceiling, which each call
reaches on JDKs 21 to 27: what a call allocates beyond its value, what a refusal that is not thrown allocates, and what
a thrown refusal does, its caller's stack made up to the same depth on every runner. A call fails the test only by
allocating more than its figure, since a figure guards against a regression and a JDK that allocates less has made none;
a figure of zero is held to zero. `./gradlew parseAllocation` runs the tests, in the layout above, and `test` runs them.
The size of a value (288, 128 and 296) is the JDK's layout of it: the test prints it and does not hold it.

## Speed

`HeldMediaTypes.parse` finds the slash and the end of the subtype in one pass, hashing the name without case, and
compares the held candidates in place; a text that matches none is then read, so it pays for that pass as well.
Given to a format's `readValue`, it is called after the format's own scan and judgement, so a match saves only the
building of the value, and a miss costs little more than the read.

Nanoseconds a call, each form in its own JVM, median of 7 timed runs in each of two JVMs, over a range of a larger
`String`, JDK 25.0.2, Apple M3 Max, JIT warmed. Beside them is the table a caller would otherwise write: a
`HashMap<String, MediaType>` of the same media types keyed on their canonical text, `get` of the range's substring,
and a read of it where that is null. These were measured through the parsers this library had before its formats,
`MediaTypeParser.ANY.parse` and a parser built with `reading(COMMON, throwing())`; a format reads by the same code,
and has not been measured again.

| Text | `STANDARD.readMediaType` | `HeldMediaTypes.COMMON.parse` | `STANDARD.readValue(text, COMMON)` | `HashMap`, then a read |
|---|---|---|---|---|
| `application/json` | 52 | 24 | 37 | 12 |
| `Application/JSON` | 66 | 21 | 40 | 71 |
| `text/plain;charset=utf-8` | 99 | 30 | 60 | 11 |
| `text/plain; charset=UTF-8` | 101 | 31 | 62 | 108 |
| `application/hal+json`, held by none | 70 | 82 | 81 | 83 |
| `text/html;charset=iso-8859-1`, held by none | 102 | 128 | 128 | 124 |

A match is two to three times quicker than a read, in every spelling. A text held by none costs 10 to 25 ns more
than a read through `HeldMediaTypes.parse`, which is the pass that found no match; through `readValue`, 10 ns more for
a text with no parameters and some 25 ns for one with a parameter whose subtype is held with other parameters. The
`HashMap` is quicker on the canonical spelling, even though each lookup allocates its substring, and slower than
a read on any other, which it does not hold: it compares text, and a media type's equality is not the text's.

## Building

```
scripts/fetch-suite.sh           # fetches the project's conformance suite, which the tests read
./gradlew build                  # compiles, generates the Javadoc and runs the tests
./gradlew publishToMavenLocal    # installs io.ltr8:ltr8-http, at the version build.gradle.kts names, in ~/.m2
```

The build compiles for Java 21 on whichever JDK runs it, 21 or later, and the tests run on that JDK. To test on
another, run the build with `JAVA_HOME` set to it.

The tests include the project's conformance suite, which `scripts/fetch-suite.sh` copies into `.suite/` at the hub
commit the file `SUITE_PIN` names: from a clone of the hub beside this repository, `../ltr8-http`, when it holds that
commit, and otherwise from GitHub. Without it the tests fail, saying to run the script. The suite at the pin is written
to version 3 of the ltr8-io case format, and the reader reads that version alone.

## Issues and contributions

Every port of the project answers the same questions, and the ports agree on a version's `MAJOR.MINOR`, which means the
same answers in each, but for the
[differences the hub lists](https://github.com/ltr8-io/ltr8-http/blob/main/docs/differences.md). The patch is each
port's own: a fix to that port alone, which changes no answer the suite asks for and moves no other port's number. The
hub keeps the project's conformance suite, texts and the answers every port must give, and this library passes every
case of it at the hub commit its file `SUITE_PIN` names, but those given as octets, which it does not read.
The suite at version `MAJOR.MINOR` is the hub at the tag `vMAJOR.MINOR.0`.

A problem with this library, or with the project, is reported at the hub's
[issues](https://github.com/ltr8-io/ltr8-http/issues), whichever port it concerns. Pull requests are not accepted
here: the ports must answer alike, so a change is made by the project across every port at once, from an issue at the
hub, which a pull request to one port cannot do. The hub's
[CONTRIBUTING.md](https://github.com/ltr8-io/ltr8-http/blob/main/CONTRIBUTING.md) gives the policy in full.

## Origin

ltr8-http is written for [TSON](https://tson.io) (Typed Schema Object Notation), whose values include media types. It
was developed as the module `ltr8-http` of TSON's Java implementation,
[litterat/ltr8-io-tson-java](https://github.com/litterat/ltr8-io-tson-java), and moved here because it knows nothing
of TSON and is useful without it.

## Licence

Copyright (c) 2026, [Litterat Pty Ltd](https://litterat.io).

Apache License 2.0; see [LICENSE](LICENSE).
