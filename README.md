# ltr8-http

ltr8-http is a Java library that reads the values an HTTP field carries, each to the RFC that defines it. The first is
the media type of [RFC 6838](https://www.rfc-editor.org/rfc/rfc6838), with the parameters of
[RFC 9110](https://www.rfc-editor.org/rfc/rfc9110) and the structured syntax suffix of
[RFC 6839](https://www.rfc-editor.org/rfc/rfc6839): a top-level type and a subtype, as in `text/html`, and parameters,
as in `charset=utf-8`.

It is the Java port of the ltr8-http project, one library in several languages, whose hub is
[ltr8-io/ltr8-http](https://github.com/ltr8-io/ltr8-http). The documentation of the ltr8 libraries is published at
https://ltr8.io.

It holds one value: `MediaType`, an RFC 6838 media type with its RFC 9110 parameters, such as
`text/html;charset=utf-8`.

It reads and writes the Structured Field Values of [RFC 9651](https://www.rfc-editor.org/rfc/rfc9651), in the package
`io.ltr8.http.structured` ([below](#structured-field-values)).

## Requirements

- Java 21 or later: the jar is compiled with `--release 21`.
- One runtime dependency, [ltr8-unicode-units](https://github.com/ltr8-io/ltr8-unicode-units) 1.0.0
  (`io.ltr8:ltr8-unicode-units`, module `io.ltr8.unicode.units`), which counts a text's and a name's code points and
  quotes an argument the caller gave, and none outside the ltr8 libraries.

The module is `io.ltr8.http`, exporting the packages `io.ltr8.http` and `io.ltr8.http.structured`.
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
code saying what is wrong, its `index()` where in the text, and both are the contract; `detail()` is a sentence for a
person, whose words may change.
A minor version may add a reason; a caller that matches every reason keeps a default arm.
`MediaType.isRestrictedName` judges a type, subtype or suffix on its own.

A refusal holds nothing of the text, and is safe to log: no character of it, no part of it and nothing made from it,
in its message, its accessors or a cause, of which it has none. Its message states the reason, the index and, where a
name's length is the reason, that length, as
`at index 0, the text has a type of 128 characters, and a type is 1 to 127 (RFC 6838 §4.2)`. A caller who wants to
show the text quotes it itself, with ltr8-unicode-units' `Quote.of`. An argument the caller gave, a type or suffix
listed to a parser's builder, is the caller's own and is quoted in the message that refuses it. Refusals are not
meant to be serialized; no serialized form is kept between versions.

A text of more than 1,024 code points is refused for its length, unless the caller sets another bound:
[below](#the-bound-on-a-texts-length).

A configured parser also refuses a media type its options do not admit: one with parameters, a top-level type not
listed, or a subtype that neither is nor ends `+` and a structured suffix listed. That refusal is a
`MediaTypeConstraintException`, a different type, whose `constraint()` names the option. It holds nothing of the
text either, the media type refused included; a caller that wants that value parses the text with
`MediaTypeParser.ANY`.
A minor version may add a constraint; a caller that matches every constraint keeps a default arm.

Both are a `MediaTypeParserException`, a sealed base that permits these two kinds and no other, and which extends
`IllegalArgumentException`. A caller catches the one base and switches over it with no `default`, or catches
`IllegalArgumentException`:

```java
try {
    return MediaType.parse(text);
} catch (MediaTypeParserException e) {
    throw switch (e) {
        case MediaTypeSyntaxException s -> new BadRequest("not a media type: " + s.reason());
        case MediaTypeConstraintException c -> new BadRequest("not admitted: " + c.constraint());
    };
}
```

A new kind of refusal, a new subtype the base permits, is a change a caller sees: it breaks a switch with no
`default`.

## The bound on a text's length

Every read holds its text to a maximum length:

| What is read | Default `maxLength` | At most | What is counted |
|---|---|---|---|
| a media type, by every read of `MediaType`, `MediaTypeParser` and `HeldMediaTypes` | 1,024 | 8,192 | code points of the text |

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
tell which of its own settings refused the text, and its message states it too, as
`the text is longer than maxLength, 1024 code points`. A constraint judged on the media type has no figure, and its
`bound()` is -1.

**To tell a text too long from one that is no media type** where `tryParse` is empty or `isValid` false, `parse` the text
and catch the one exception or the other, or build the parser with a `MediaTypeRefusal`
([below](#the-callers-functions)): it is called at `length` for the one and at `syntax` for the other, and nothing is
thrown.

**To raise it**, a caller makes a parser:

```java
MediaTypeParser<MediaType> longer = MediaType.parser().maxLength(4_096).build();
MediaType signed = longer.parse("multipart/signed;micalg=\"" + "a".repeat(2_000) + "\"");   // MediaType.parse refuses it
```

The options are `maxLength`, from 1 to the table's At most, and `minLength`, which is 0 unless it is set. Any
other `maxLength`, a negative `minLength`, or one greater than `maxLength` is refused by `build()` with an
`IllegalArgumentException`. There is no way to say no bound: a text longer than 8,192 code points takes a parser of the
caller's own. **A value is written whatever its length**, so `toString()` may give a text longer than a read takes, and
no `MediaType` a caller holds is refused by `violation` for a length.

## Use

```java
MediaType type = MediaType.parse("Text/HTML; Charset=\"UTF-8\"");       // MediaTypeSyntaxException if not
type.type();                                                             // "text"
type.parameters();                                                       // {charset=utf-8}
type.toString();                                                         // "text/html;charset=utf-8"
MediaType.parse("application/ld+json").suffix();                         // Optional[json]
Optional<MediaType> maybe = MediaType.tryParse(text);                    // empty if not
boolean isOne = MediaType.isValid(text);
```

A configured parser reads as `MediaType.parse` does and judges what it read against its options:

```java
MediaTypeParser<MediaType> json = MediaType.parser().allowParameters(false).types("application").suffixes("json")
        .build();
json.parse("application/ld+json");                                       // a MediaType
json.tryParse("application/xml");                                        // Optional.empty(): no json suffix
json.parse("text/html");                                                 // MediaTypeConstraintException: TYPES
json.violation(MediaType.parse("application/json;q=1"));                 // Optional[ALLOW_PARAMETERS]
MediaType.parser().maxLength(8_192).build();                             // a text longer than the default 1,024 code points
```

`MediaTypeParser.ANY` is the parser with no option set. A list is the set it holds: an unset `types` or `suffixes`
admits every media type, and an empty one admits none, so `build()` refuses it. A parser is immutable, and safe to share
between threads where its two functions are, as the library's own are.

## The caller's functions

The library scans and judges; the caller can decide what is built, once, on the parser's builder.
`reading(value, refusal)` takes a `MediaTypeValue<T>`, which makes the result from the text and the ranges of its
components (the type is `[from, slash)`, the subtype `[slash + 1, subtypeEnd)`, the parameters `[subtypeEnd, to)`), and
a `MediaTypeRefusal<T>`, which answers text that is not a media type (with the reason and the index
`MediaTypeSyntaxException` would carry), text of a length the options refuse (with the constraint and the bound), or a
media type they refuse (with the constraint and the same ranges), and `build()` gives a `MediaTypeParser<T>`. Its
`parse(text)` and `parse(text, from, to)` return a `T`. Each function receives the text and the range given, so a
function that captures nothing serves every call. A refusal returns the result or throws; what it returns is not
judged again. The text and the options are judged in place before the value function is called, so a refused media
type is never built.

A builder not given `reading` builds a `MediaTypeParser<MediaType>`, with `MediaType::of` and
`MediaTypeRefusal.throwing()`. `reading` returns a builder of its own, with the options set so far, and leaves the one
it is called on as it was. `tryParse` makes its value with the parser's value function and answers a refusal empty
itself, never calling the parser's refusal; `isValid` and `violation` call neither function, and state what the
options admit.

`MediaTypeRefusal` has three methods, each the caller's to answer and none throwing unless the caller's does: every
parser has a bound on a text's length, whatever its options, so a refusal that answered only `syntax` would be thrown
at for a long text. `MediaTypeRefusal.of(syntax, length, constraint)` makes one of three lambdas, one a kind.
`MediaTypeSyntaxException.detail`
words a refusal from the arguments `syntax` receives, for a caller that leads with its own subject and builds no
exception of the library's. `MediaType.of` judges the components again as it builds, so no arguments a parse would
not give make a media type.

```java
// The caller's own exception: one exception per refusal, not two. Built once, immutable, and safe to share where
// its functions are.
MediaTypeParser<MediaType> request = MediaType.parser().types("application").suffixes("json")
        .reading(MediaType::of, MediaTypeRefusal.of(
                (t, from, to, reason, index) -> {
                    throw new BadRequest("not a media type: it "
                            + MediaTypeSyntaxException.detail(t, from, to, reason, index));
                },
                (t, from, to, constraint, bound) -> {
                    throw new BadRequest("a media type is at most " + bound + " code points");
                },
                (t, from, to, constraint, slash, subtypeEnd) -> {
                    throw new BadRequest("not a JSON media type");
                }))
        .build();
MediaType type = request.parse(text);
MediaType read = request.parse(buffer, from, to);
```

What a parser returns is the caller's type, so a parser can also validate and say why. A `MediaTypeParser<Boolean>`
answers `Boolean.TRUE` where `isValid` answers true and `Boolean.FALSE` where it answers false, its refusal first
keeping the reason and the index where the caller holds them, which `isValid` does not give. Its functions return
instances held, so a valid text allocates nothing, whole or ranged: the table's row of a held value and a held
sentinel ([below](#what-a-parse-allocates)). Every refusal writes both of the holder's fields, a constraint's
index as -1 since it has none, so nothing is left from an earlier refusal, and the parser is one thread's.

```java
final class Why { Enum<?> code; int index = -1; }   // a MediaTypeSyntaxException.Reason, or a Constraint
Why why = new Why();
MediaTypeParser<Boolean> valid = MediaType.parser()
        .reading((t, from, to, slash, subtypeEnd) -> Boolean.TRUE, MediaTypeRefusal.of(
                (t, from, to, reason, index) -> {
                    why.code = reason;
                    why.index = index;
                    return Boolean.FALSE;
                },
                (t, from, to, constraint, bound) -> {
                    why.code = constraint;
                    why.index = -1;
                    return Boolean.FALSE;
                },
                (t, from, to, constraint, slash, subtypeEnd) -> {
                    why.code = constraint;
                    why.index = -1;
                    return Boolean.FALSE;
                }))
        .build();
if (!valid.parse(buffer, from, to)) {
    report(why.code, why.index);                                         // as MEDIA_RANGE at 6 for "<text/*>", 1, 7
}
```

## Held media types

A library reading the same few media types over and over need not build each one again. `HeldMediaTypes` is a
`MediaTypeValue<MediaType>` that holds a fixed set of media types: where the media type a text spells is equal to one
it holds, it returns that instance, compared in place and allocating nothing, and otherwise it builds the value as
`parse` does.

```java
MediaType type = HeldMediaTypes.COMMON.parse("Application/JSON");       // the instance held, nothing allocated
HeldMediaTypes.COMMON.parse(buffer, from, to);                           // the same, over a range
HeldMediaTypes.COMMON.parse("application/hal+json");                     // held by none: what parse returns

// Through a configured parser it is a value function like any other.
MediaTypeParser<MediaType> held = MediaType.parser().types("application").suffixes("json")
        .reading(HeldMediaTypes.COMMON, MediaTypeRefusal.throwing()).build();

// The caller's own set, built once.
HeldMediaTypes mine = HeldMediaTypes.holding(MediaType.parse("application/vnd.example+json"),
        MediaType.parse("text/plain;format=flowed;charset=utf-8"));
```

**What matches.** A text matches a held media type exactly where `equals` would say so of the value `parse` builds
from it: the type, subtype and parameter names without case, the parameters as a map whatever their order, spacing
and empty separators, a quoted value as its token, and `charset`'s value without case. So
`text/plain; Charset="UTF-8"` returns the held `text/plain;charset=utf-8`, and `text/plain;format=flowed` does not.
A text with parameters can match, because `charset=utf-8` is the parameter HTTP's `Content-Type` most often carries,
and building a media type for `text/html; charset=utf-8` on every response is the cost this exists to remove. The
instance returned is equal to what `parse` returns, with the same `toString()`, components and hash, in every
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

`HeldMediaTypes.parse` reads a held text without the parser's judgement: a match is a media type by construction,
its type and subtype equal to names held and its parameters read by RFC 9110's grammar, and a text that matches
none goes to the parser. Given to a parser as a value function, it is called after the judgement, as any value
function is, so a configured parser's options are judged first.

## What a parse allocates

Bytes allocated per call, for the input named. **Beyond the value** is what a successful call allocates and drops:
its bytes less the bytes of building the same value directly, over fresh copies of the same strings and with the
empty map and the name `charset` that every value shares. A `tryParse`'s `Optional` (16 bytes) is counted beyond the
value. For a form that returns a `boolean`, the figure is everything it allocates. A thrown refusal is the exception,
its message and its stack trace, most of it the stack trace, which grows with the caller's stack: these were measured
with the parse called from a frame 103 deep.

| Entry point | Returns | Beyond the value, on success | Refusal, throwing | Refusal, not throwing |
|---|---|---|---|---|
| `MediaType.parse` of `text/html;charset=utf-8` | `MediaType` (288) | 0 | 2,920, `text/html;charset` | |
| `MediaType.parse` of `application/json` | `MediaType` (128) | 0 | | |
| `MediaType.parse` of `text/html;charset="utf-8"` | `MediaType` (288) | 0 | | |
| `MediaType.parse` of `Text/HTML; Charset="UTF-8"` | `MediaType` (288) | 144: `Text`, `HTML` and `UTF-8` as read, each copied before it is folded | | |
| `MediaType.parse` of a `StringBuilder` holding `text/html;charset=utf-8` | `MediaType` (288) | 0 | | |
| `MediaType.tryParse` | `Optional<MediaType>` | 16: the `Optional` | | 0 |
| `MediaType.isValid` | `boolean` | 0 | | 0 |
| `MediaType.isValid` of `text/plain;a=1;b=2` | `boolean` | 304: the names read, held to find a repeat | | 320, `text/plain;a=1;A=2` |
| `MediaTypeParser.ANY.parse` | `MediaType` (288) | 0 | 2,920 | |
| `MediaTypeParser.ANY.tryParse` | `Optional<MediaType>` | 16 | | 0 |
| `MediaTypeParser.ANY.isValid` | `boolean` | 0 | | 0 |
| no parameters, `types("application")`, `suffixes("json")`: `.parse` of `application/ld+json` | `MediaType` (128) | 0 | 2,920, `text/html;charset`; 2,920, `application/xml`, a `MediaTypeConstraintException` | |
| the same parser, `.tryParse` | `Optional<MediaType>` | 16 | | 0 |
| the same parser, `.isValid` | `boolean` | 0 | | 0 |

A parser built with the caller's functions, `reading(value, refusal)`, with no option set and with the configured
parser's, each measured whole, ranged and over a `StringBuilder`; `application/xml` is the constraint refusal. A held
value or sentinel is a `MediaType` the function holds in a static field, and the functions capture nothing. The
parser holds them, so a call captures nothing either: its `tryParse` allocates the `Optional` (16) beyond what the
value function returns, and nothing for a refusal.

| Functions | On success | Refusal of the text | Refusal by a constraint |
|---|---|---|---|
| `MediaType::of`, `MediaTypeRefusal.throwing()` | the `MediaType`, nothing beyond | 2,920 | 2,920 |
| a value function returning a held `MediaType`, a refusal returning a held sentinel | 0 | 0; 320 for `text/plain;a=1;A=2` | 0 |

`HeldMediaTypes.COMMON`, through its own `parse` (whole, ranged and over a `StringBuilder`) and as the value function
of a parser built with `reading(HeldMediaTypes.COMMON, MediaTypeRefusal.throwing())`, with no option set and with the
configured parser's:

| Input | On success |
|---|---|
| a media type held, in any spelling: `application/json`, `Application/Problem+JSON`, `Text/HTML; Charset="UTF-8"` | 0 |
| a media type held by none: `application/hal+json`, `text/html;charset=iso-8859-1` | the `MediaType` (128, 296), nothing beyond |

A refusal costs what `parse`'s does.

A text refused for its length, past 1,024 code points, allocates nothing but where it throws, and there 2,896.

The text is read by index, judged in place, and copied only into the strings of the value built, so a whole text, a
range `[from, to)` and a `CharSequence` that is not a `String` cost the same. Text already in lowercase, quoted or
not, allocates nothing beyond the value. A type, a subtype, a parameter name other than `charset` or a `charset`
value with a capital in it is copied, then folded into the string kept by `String.toLowerCase`: folding it in an
array instead drops less, and makes the parse slower. A quoted value with a `quoted-pair` is built in an array the
string is copied from. A media type with no parameters holds the one empty map every such value shares, and the name
`charset` is one string in any spelling, so a parse builds neither. A media type with a second parameter holds the
names read so far, folded, so that a repeat is found without reading the parameters again.

Measured on JDK 25.0.2 (Oracle HotSpot, 64-bit, arm64), with compressed oops and class pointers and without compact
object headers, **in the interpreter** (`-Xint`). The interpreter allocates exactly what the bytecode does, the same
on every run; compiled code only allocates less, because C2 removes some objects at some call sites and not at
others. So each figure is the most a call allocates.

`MediaTypeParseAllocationTest` holds each figure here as a ceiling, which each call reaches on JDKs 21 to 27: what a
call allocates beyond its value, what a refusal that is not thrown allocates, and what a thrown refusal does, its
caller's stack made up to the same depth on every runner. A call fails the test only by allocating more than its
figure, since a figure guards against a regression and a JDK that allocates less has made none; a figure of zero is
held to zero. `./gradlew parseAllocation` runs the test, in the layout above, and `test` runs it. The size of a value
(288, 128 and 296) is the JDK's layout of it: the test prints it and does not hold it.

## Speed

`HeldMediaTypes.parse` finds the slash and the end of the subtype in one pass, hashing the name without case, and
compares the held candidates in place; a text that matches none is then parsed, so it pays for that pass as well.
Given to a parser as a value function, it is called after the parser's own scan and judgement, so a match saves only
the building of the value, and a miss costs little more than the parse.

Nanoseconds a call, each form in its own JVM, median of 7 timed runs in each of two JVMs, over a range of a larger
`String`, JDK 25.0.2, Apple M3 Max, JIT warmed. Beside them is the table a caller would otherwise write: a
`HashMap<String, MediaType>` of the same media types keyed on their canonical text, `get` of the range's substring,
and `MediaType.parse` of it where that is null.

| Text | `MediaTypeParser.ANY.parse` | `HeldMediaTypes.COMMON.parse` | a parser `reading(COMMON, throwing())` | `HashMap`, then `parse` |
|---|---|---|---|---|
| `application/json` | 52 | 24 | 37 | 12 |
| `Application/JSON` | 66 | 21 | 40 | 71 |
| `text/plain;charset=utf-8` | 99 | 30 | 60 | 11 |
| `text/plain; charset=UTF-8` | 101 | 31 | 62 | 108 |
| `application/hal+json`, held by none | 70 | 82 | 81 | 83 |
| `text/html;charset=iso-8859-1`, held by none | 102 | 128 | 128 | 124 |

A match is two to three times quicker than `parse`, in every spelling. A text held by none costs 10 to 25 ns more
than `parse` through `HeldMediaTypes.parse`, which is the pass that found no match; through a parser, 10 ns more for
a text with no parameters and some 25 ns for one with a parameter whose subtype is held with other parameters. The
`HashMap` is quicker on the canonical spelling, even though each lookup allocates its substring, and slower than
`parse` on any other, which it does not hold: it compares text, and a media type's equality is not the text's.

## Structured Field Values

The package `io.ltr8.http.structured` reads and writes the Structured Field Values of
[RFC 9651](https://www.rfc-editor.org/rfc/rfc9651): the types a field is defined as, as `Priority` (RFC 9218) is a
Dictionary and `Cache-Status` (RFC 9211) a List. It reads a text by the parsing algorithm of RFC 9651 §4.2, step for
step, and writes a value by the serializing algorithm of §4.1, as the one canonical text: a field read and written
again is that text. Where the RFC's ABNF and its algorithms part, the algorithms are followed, as the RFC says.

**A caller says which type the field is**, since a field's type is its definition and not its text (§4.2):
`SfItem.parse`, `SfList.parse` or `SfDictionary.parse`, each with `tryParse` and `isValid` beside it.

**A caller joins a field's lines first.** A field sent on several lines is one value: the caller joins its lines, in the
order they came, each after the first preceded by a comma and a space (`", "`), and reads the joined text, as §4.2
asks. A read of one line alone may refuse a value the joined lines spell, or give another value.

| RFC 9651 | Java |
|---|---|
| Item | `SfItem(BareItem bareItem, Parameters parameters)` |
| List | `SfList(List<Member> members)`, a `Member` an `SfItem` or an `InnerList` |
| Dictionary | `SfDictionary`, an ordered map of keys to `Member`s |
| Inner List | `InnerList(List<SfItem> items, Parameters parameters)` |
| Parameters | `Parameters`, an ordered map of keys to `BareItem`s |
| Integer | `SfInteger(long value)`, from -999,999,999,999,999 to 999,999,999,999,999 |
| Decimal | `SfDecimal(BigDecimal value)`, at most 12 digits before the point and 3 after |
| String | `SfString(String value)`, of the characters U+0020 to U+007E |
| Token | `SfToken(String value)` |
| Byte Sequence | `SfByteSequence(byte[] value)`, which copies the array in and out |
| Boolean | `SfBoolean(boolean value)` |
| Date | `SfDate(Instant value)`, whole seconds in the Integer's range |
| Display String | `SfDisplayString(String value)`, any Unicode scalar values |

`BareItem` is a sealed interface of the eight bare items, and `Member` one of the two members, so a `switch` over
either needs no `default`. A String and a Token are apart, as the RFC keeps them: `"a"` and `a` are not equal. A
Decimal is held exactly, rounded to three places as §4.1.5 writes it, the even digit where it is midway, so
`new SfDecimal(new BigDecimal("0.0025"))` is `0.002` and equals one made of `0.002`. Every value is immutable and is
judged as it is made: a key, a number, a String, a Token, a Date or a Display String that §4.1 could not write is
refused with a `StructuredFieldValueException` and its `reason()`. A Dictionary and Parameters keep their keys in
order and are equal only in the same order; a key given again keeps its place and takes the new value, as §4.2.2
reads it. `asMap()` gives either as an unmodifiable `SequencedMap`.

Reading a `Priority`, `u=3, i`, its urgency an Integer and its incremental flag a Boolean:

```java
SfDictionary priority = SfDictionary.parse("u=3, i");
long urgency = priority.get("u").orElse(null) instanceof SfItem(SfInteger(long u), Parameters p)
        && u >= 0 && u <= 7 ? u : 3;
boolean incremental = priority.get("i").orElse(null) instanceof SfItem(SfBoolean(boolean i), Parameters p) && i;
String written = SfDictionary.of().with("u", SfItem.of(new SfInteger(5)))
        .with("i", SfItem.of(new SfBoolean(true))).toString();   // u=5, i
```

Reading a `Cache-Status`, a List of caches, each a Token or a String with its parameters:

```java
SfList status = SfList.parse("ExampleCache; hit, Origin; fwd=uri-miss; stored, \"CDN Company\"; ttl=376");
for (Member member : status.members()) {
    if (member instanceof SfItem(BareItem cache, Parameters parameters)) {
        boolean hit = parameters.get("hit").orElse(null) instanceof SfBoolean(boolean b) && b;
        String forward = parameters.get("fwd").orElse(null) instanceof SfToken(String fwd) ? fwd : "-";
        System.out.println(cache + " " + hit + " " + forward);   // ExampleCache true -, and so on
    }
}
status.toString();   // ExampleCache;hit, Origin;fwd=uri-miss;stored, "CDN Company";ttl=376
```

A text that is no field of the type is refused with a `StructuredFieldSyntaxException`, whose `reason()` is one of 27
and whose `index()` is where the text breaks the rule, in UTF-16 units from the start of the sequence, a range's into
the caller's buffer. A text past its length bound is refused with a `StructuredFieldConstraintException`, before
anything else of it is read. Both are a `StructuredFieldParserException`, a sealed base of their own beside
`MediaTypeParserException`, and an `IllegalArgumentException`. A refusal holds nothing of the text.

| What is read as a structured field | Default `maxLength` | At most | What is counted |
|---|---|---|---|
| an Item, a List or a Dictionary, by every read of `SfItem`, `SfList`, `SfDictionary` and `StructuredFieldParser` | 32,768 | 262,144 | code points of the text |

The default is the least power of two that holds the largest value RFC 9651 §3 asks a parser to read, a Byte Sequence
of 16,384 octets, which is 21,850 characters. Each of the other least sizes fits within it taken alone, with short
members: a List or a Dictionary of 1,024 members, an Inner List or Parameters of 256, a key of 64 characters, a String
of 1,024 and a Token of 512. Taken all at once, they would make a field of some hundreds of thousands of characters,
which the default does not read. To read more, a caller builds a parser:

```java
StructuredFieldParser<SfList> longer = SfList.parser().maxLength(100_000).build();
```

The options are `maxLength`, from 1 to 262,144, and `minLength`, 0 unless it is set; `build()` refuses any other with
an `IllegalArgumentException`. A value is written whatever its length.

A Byte Sequence is read as §4.2.7 asks: a missing or short padding and pad bits that are not zero are accepted, and a
`=` beyond what completes the last group of four is refused (`BYTE_SEQUENCE_PADDING`). A Display String's octets are
judged as UTF-8 by ltr8-unicode-units, each ill-formed sequence refused at its first `%`.

The tests read the HTTP working group's tests of RFC 9651,
[httpwg/structured-field-tests](https://github.com/httpwg/structured-field-tests), every case of every file at the
commit `STRUCTURED_FIELD_TESTS_PIN` names, which `scripts/fetch-structured-field-tests.sh` fetches into
`.structured-field-tests/`. They are the IETF Trust's, under the BSD-style licence of their `LICENSE.md`, and are not
copied into this repository. Every case passes. Of the eight a parser may refuse, one is refused, the Byte Sequence
with a padding of more `=` than its last group takes, and seven are read.

## Building

```
scripts/fetch-suite.sh           # fetches the project's conformance suite, which the tests read
scripts/fetch-structured-field-tests.sh   # fetches the working group's tests of RFC 9651, which the tests read
./gradlew build                  # compiles, generates the Javadoc and runs the tests
./gradlew publishToMavenLocal    # installs io.ltr8:ltr8-http, at the version build.gradle.kts names, in ~/.m2
```

The build compiles for Java 21 on whichever JDK runs it, 21 or later, and the tests run on that JDK. To test on
another, run the build with `JAVA_HOME` set to it.

The tests include the project's conformance suite, which `scripts/fetch-suite.sh` copies into `.suite/` at the hub
commit the file `SUITE_PIN` names: from a clone of the hub beside this repository, `../ltr8-http`, when it holds that
commit, and otherwise from GitHub. Without it the tests fail, saying to run the script. The working group's tests of
RFC 9651 are fetched from GitHub into `.structured-field-tests/` at the commit `STRUCTURED_FIELD_TESTS_PIN` names, and
the tests fail without them in the same way.

## Issues and contributions

Every port of the project answers the same questions, and the ports agree on a version's `MAJOR.MINOR`, which means the
same answers in each, but for the
[differences the hub lists](https://github.com/ltr8-io/ltr8-http/blob/main/docs/differences.md). The patch is each
port's own: a fix to that port alone, which changes no answer the suite asks for and moves no other port's number. The
hub keeps the project's conformance suite, texts and the answers every port must give, and this library passes every
case of it at the hub commit its file `SUITE_PIN` names, but those of octets that are no UTF-8, which it does not read.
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
