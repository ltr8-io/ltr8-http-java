# Changelog

What each version of `ltr8-http` changed. Its `MAJOR.MINOR` is the project's, the same in every port; its patch
is this port's own.

## 1.1.0 - YYYY-MM-DD

- `FieldGrammar`: RFC 9110 section 5's grammar of a field, as questions. `isTchar`, `isToken`, `tokenEnd` and
  `tokenStart` of a token; `isOwsChar`, `owsEnd` and `owsStart` of a field's whitespace, a space and a tab;
  `isFieldName`; `parseQuotedString`, `tryParseQuotedString` and `isQuotedString` of a quoted string, and
  `tokenOrQuotedString`, which writes a value as a token or quoted; `parseFieldValue`, `tryParseFieldValue` and
  `isFieldValue` of a field value, which is new. Each takes a whole text or a range of one. Nothing beyond US-ASCII
  is read, `obs-text` among it, as in a media type. A token and a quoted string are not RFC 9651's Token and String.
- `FieldSyntaxException`: the field grammar's refusal, an `IllegalArgumentException` with a `reason()` of ten and
  an `index()`, holding nothing of the text. It is not a `MediaTypeParserException`.
- A media type reads and writes its parameters by `FieldGrammar`'s rules, through the same code. No answer changes.
- `Accept`: the value of RFC 9110's `Accept` field, read by an `AcceptFormat`. It is the list of `MediaRange`s in
  the field's order, `ranges()`, read by RFC 9110 §5.6.1's list rule for a recipient, and `weight(mediaType)` is the
  weight it gives a media type by §12.5.1, 0 where no range matches. The text is the field's combined value: a caller
  with several lines joins them with `", "`.
- `FieldGrammar.listElementStart` and `listElementEnd`: RFC 9110 section 5.6.1's list, walked in place. The first is
  where the next element begins, past commas, whitespace and the empty elements a recipient ignores; the second where
  the element that begins there ends, a comma in a quoted string separating nothing. The list is split and not
  judged, and is not RFC 9651's List. `Accept` reads its list by them.
- `MediaRange`: `*/*`, `type/*` or `type/subtype` with parameters, and its weight, RFC 9110 §12.4.2's `qvalue` held in
  thousandths as an `int` from 0 to 1,000. `matches(mediaType)` says whether it covers a media type.
- The refusals of `Accept`: `AcceptParserException`, a sealed base beside `MediaTypeParserException` and an
  `IllegalArgumentException`, which permits `AcceptSyntaxException`, with a reason and an index, and
  `AcceptConstraintException`, with the constraint and its `bound()`, a `long`. A refusal holds nothing of the text.
- `MediaType` answers as it did: it refuses a media range with `MEDIA_RANGE`, and a parameter named `q` is its
  parameter like any other.
- `MediaTypeFormat` and `AcceptFormat` (ltr8-io/ltr8-io-standards#99): one immutable object a type,
  `STANDARD` or built by `builder()` with `minLength` and `maxLength`, a `long` each, and of a media type
  `refuseParameters`, `types` and `suffixes`, and with a `readRefusal` and a `writeRefusal`. It reads and writes.
  - Reads, each whole or over a range: `readMediaType`, `readValue(text, value)` and `readString` of a media type;
    `readAccept`, `readMediaRange` and `readString` of `Accept`; `tryRead` beside each, and `isValid` and
    `isValidMediaRange`. An `Accept` is at most 1,024 code points unless `maxLength` is set, and 8,192 at most.
  - Writes: `write(sink, value)` of a `MediaType`, an `Accept` and a `MediaRange`, its canonical text; of a `String`,
    as given; and of the parts a `MediaTypeValue` is handed. `isWritable` of each answers whether the write takes it.
    A value a format reads is a value it writes, for every option but the bound on the length: the canonical text may
    be shorter than `minLength`, or, of an `Accept`, longer than `maxLength`, though the text read was within them.
  - Accessors: `minLength()` and `maxLength()` the bounds in force, a `long`; `maxLengthCeiling()`, a `long`, the
    greatest `maxLength` the builder takes, 8,192, so that a `MAX_LENGTH` refusal whose `bound()` is the format's
    `maxLengthCeiling()` is told as one that cannot be moved by raising the option; `refuseParameters()`; `types()`
    and `suffixes()` an `Optional` of the list, empty where unset.
  - The refusals, nested in each format, `ReadRefusal` and `WriteRefusal`, with `throwing()`, answer the exception
    to throw. A read's is handed the very sequence the read was given, with the range. A length's is handed the count
    of code points and the bound, a `long` each. A write's is text-only and whole, each index from the text's start:
    the caller's `String`, the range written by parts, or a refused `MediaType`'s canonical text, and never the value;
    a write's refusal of the length is handed no text. The library's own exceptions hold nothing of the text. Of a
    write by parts of a range, the library's own exception counts its index from the start of the sequence given, as a
    read of the range does, and a caller's refusal is handed the range's text, with its index from that text's start.
- Breaking: the formats replace the parser. `MediaTypeParser`, with `ANY`, its `Builder` and
  `reading(value, refusal)`, and `MediaTypeRefusal`, with `of`, `throwing` and its three function interfaces, are
  removed, as are `MediaType.parse`, `tryParse`, `isValid` and `parser()`. Each removed, and what a caller writes in
  its place:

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
  | `MediaTypeParser.violation(mediaType)`, an `Optional` of the constraint broken | `MediaTypeFormat.isWritable(mediaType)`, a boolean; what a write breaks is handed to its refusal |
  | `MediaTypeParser.minLength()`, `maxLength()` | the same on `MediaTypeFormat`, each the `long` in force |
  | `MediaTypeParser.types()`, `suffixes()` | the same on `MediaTypeFormat`, answering an `Optional` of the list, empty where unset |
  | `MediaTypeParser.allowParameters()` | `MediaTypeFormat.refuseParameters()`, its negation |
  | `MediaTypeParser.Builder`, its options | `MediaTypeFormat.Builder`, the same options under the same names, each length a `long`, but `allowParameters(b)`, which is `refuseParameters(!b)` |
  | `MediaTypeParser.Builder.reading(value, refusal)` | `readValue(text, value)` at the read, and `Builder.readRefusal(refusal)` |
  | `MediaTypeRefusal<T>` | `MediaTypeFormat.ReadRefusal`, whose methods answer the exception to throw and no value |
  | `MediaTypeRefusal.throwing()` | `MediaTypeFormat.ReadRefusal.throwing()` |
  | `MediaTypeRefusal.of(syntax, length, constraint)`, `SyntaxFunction`, `LengthFunction`, `ConstraintFunction` | a `ReadRefusal` of the caller's, each method its own |

  A refusal function that answered a value, a sentinel or a `Boolean`, has no place: a read answers its value or
  throws, and a caller that wants an answer with no exception asks `tryRead` or `isValid`. `MediaType.of`,
  `MediaType.isRestrictedName`, `MediaTypeValue` and `HeldMediaTypes` keep their signatures, and the exceptions their
  names; what changed of the exceptions, and of a value function that answers null, is in the entries below.
- Breaking: `MediaTypeConstraintException.bound()` answers a `long`, in place of an `int`.
- `MediaTypeConstraintException.count()` and `AcceptConstraintException.count()`, a `long`: the code points of the text
  a length was held to, of the text read or of the canonical text a write would have written, and -1 where the
  constraint is on the media type. The message of a refusal for a length states the count beside the bound.
- Breaking: a value function may not answer null: every read through it, `readValue` and `tryReadValue` alike, throws
  a `NullPointerException` whose message is `the value function answered null`, where the parser's read returned the
  null and its `tryParse` answered empty. So an empty `tryReadValue` is always a refusal. `AcceptFormat` takes no
  value function.
- Breaking: the option `allowParameters`, true where unset, is removed with no alias, and in its place is
  `refuseParameters(boolean)`, false where unset, with its accessor `refuseParameters()` (ltr8-io/ltr8-http#56). Under
  true, a media type with a parameter is no text of the format: a `MediaTypeSyntaxException` for the new reason
  `PARAMETER`, at the parameter's first character, after the `;` and the spaces and tabs that follow it, judged at the
  first parameter and before any fault of its own. An empty parameter is none, so `text/html;` is read. A fault of the
  type or the subtype, and the text's length, come first. A write of a `MediaType` with a parameter is refused for
  `PARAMETER` after its length and before `types` and `suffixes`, through `WriteRefusal.syntax`, handed the canonical
  text and the index of its first parameter, as a read of that text gives it; a write of a `String` or by parts, as its
  read refuses it. `PARAMETER` joins `MediaTypeSyntaxException.Reason`, and the constraint `ALLOW_PARAMETERS` is removed
  from `MediaTypeConstraintException.Constraint`. A caller that set `allowParameters(false)` sets
  `refuseParameters(true)`, and one that caught the `MediaTypeConstraintException` of `ALLOW_PARAMETERS` catches the
  `MediaTypeSyntaxException` and matches `PARAMETER`. A format built without the option, or with it false, answers as
  before.

## 1.0.0 - 2026-12-17

The first release. It reads the media type of RFC 6838, with the parameters of RFC 9110 and the structured syntax suffix
of RFC 6839, and writes it as one canonical text.

- `MediaType`: the type, the subtype, the parameters by name and the suffix, compared whatever the spelling. It is
  read by `MediaType.parse`, `tryParse` and `isValid`, and made from where its parts stand in a text by `MediaType.of`.
  `MediaType.isRestrictedName` judges a name alone.
- `MediaTypeParser<T>`, built by `MediaType.parser()`: the options `minLength`, `maxLength`, `allowParameters`,
  `types` and `suffixes`, and `violation`, which judges a media type by them. `MediaTypeParser.ANY` has no option set.
  `Builder.reading(value, refusal)` binds the function that makes the value and the one that answers a refusal, so
  that a parse returns the caller's own value; `MediaTypeValue` is the first, and `MediaTypeRefusal` the second, made
  by `MediaTypeRefusal.of(syntax, length, constraint)` or `MediaTypeRefusal.throwing()`. `parse(text, from, to)` reads
  a range.
- `HeldMediaTypes`: a value that is one of a fixed set of media types where it equals one.
- A text's length and a name's are counted in code points. A text is at most 1,024 code points unless `maxLength` is
  set, and 8,192 at most.
- The refusals: `MediaTypeParserException`, a sealed base and an `IllegalArgumentException`, which permits
  `MediaTypeSyntaxException`, with a reason and an index, and `MediaTypeConstraintException`, with the constraint and,
  for a length, its `bound()`. A caller switches over the base with no `default`. A new kind of refusal is a change a
  caller sees.
- A refusal holds nothing of the text, and is safe to log: its message states the reason, the index and, of a name too
  long, its length. Refusals are not meant to be serialized, and no serialized form is kept between versions.
- It depends on ltr8-unicode-units 1.0.0, by which it counts code points and quotes an argument the caller gave in a
  message refusing it.
