# Changelog

What each version of `ltr8-http` changed. Its `MAJOR.MINOR` is the project's, the same in every port; its patch
is this port's own.

## Unreleased

- `FieldGrammar`: RFC 9110 section 5's grammar of a field, as questions. `isTchar`, `isToken`, `tokenEnd` and
  `tokenStart` of a token; `isOwsChar`, `owsEnd` and `owsStart` of a field's whitespace, a space and a tab;
  `isFieldName`; `parseQuotedString`, `tryParseQuotedString` and `isQuotedString` of a quoted string, and
  `tokenOrQuotedString`, which writes a value as a token or quoted; `parseFieldValue`, `tryParseFieldValue` and
  `isFieldValue` of a field value, which is new. Each takes a whole text or a range of one. Nothing beyond US-ASCII
  is read, `obs-text` among it, as in a media type. A token and a quoted string are not RFC 9651's Token and String.
- `FieldSyntaxException`: the field grammar's refusal, an `IllegalArgumentException` with a `reason()` of ten and
  an `index()`, holding nothing of the text. It is not a `MediaTypeParserException`.
- A media type reads and writes its parameters by `FieldGrammar`'s rules, through the same code. No answer changes.
- `Accept`: the value of RFC 9110's `Accept` field, read by an `AcceptFormat`, `STANDARD` or built with `minLength`
  and `maxLength`, whole or over a range. It is the list of
  `MediaRange`s in the field's order, read by RFC 9110 §5.6.1's list rule for a recipient, and `weight(mediaType)` is
  the weight it gives a media type by §12.5.1, 0 where no range matches. The text is the field's combined value: a
  caller with several lines joins them with `", "`.
- `FieldGrammar.listElementStart` and `listElementEnd`: RFC 9110 section 5.6.1's list, walked in place. The first is
  where the next element begins, past commas, whitespace and the empty elements a recipient ignores; the second where
  the element that begins there ends, a comma in a quoted string separating nothing. The list is split and not
  judged, and is not RFC 9651's List. `Accept` reads its list by them.
- `MediaRange`: `*/*`, `type/*` or `type/subtype` with parameters, and its weight, RFC 9110 §12.4.2's `qvalue` held in
  thousandths as an `int` from 0 to 1,000. `matches(mediaType)` says whether it covers a media type.
  `AcceptFormat`'s `readMediaRange`, `tryReadMediaRange` and `isValidMediaRange` read one alone, as one element of a
  list is read, whole or over a range.
- An `Accept` value is at most 1,024 code points unless `maxLength` is set, and 8,192 at most.
- The refusals of `Accept`: `AcceptParserException`, a sealed base beside `MediaTypeParserException` and an
  `IllegalArgumentException`, which permits `AcceptSyntaxException`, with a reason and an index, and
  `AcceptConstraintException`, with the constraint and its `bound()`. A refusal holds nothing of the text.
- `MediaType` answers as it did: it refuses a media range with `MEDIA_RANGE`, and a parameter named `q` is its
  parameter like any other.
- `MediaTypeFormat` and `AcceptFormat`, an experiment of ltr8-io/ltr8-io-standards#99: one immutable object a type,
  built by `builder()` with the parsers' options and a `readRefusal` and a `writeRefusal`, that reads and writes.
  `readMediaType`, `readAccept`, `readMediaRange`, `readString` and `MediaTypeFormat.readValue(text, value)`, each whole
  or over a range, with `tryRead` beside each and `isValid`; `write(sink, value)` of a `MediaType`, an `Accept`, a
  `MediaRange`, a `String` and the parts a `MediaTypeValue` is handed; and `isWritable` of a value and of the parts,
  whether the same format's write takes it, and `isWritable(text)` of a `String`'s. `STANDARD` has no option set. A
  refusal answers the exception to throw, and no value. Each of its methods is handed what was read or written first,
  then the format that refused, then why; a read's is handed the very sequence the read was given. A refusal of the
  length is handed the count of code points and the bound, each a `long`. A write's refusal is text-only and whole,
  with no range, each index counted from the text's start: it is handed the caller's `String`, the range written by
  parts (the caller's sequence where the range is all of it, and otherwise its characters copied), and a
  `MediaType`'s canonical text, spelled only where an option refuses it, and never the value; a write's refusal of the
  length is handed no text. A refusal's constraint comes before the parts it is handed. The library's own
  exceptions hold nothing of it. A value function's null makes `readValue` and `tryReadValue` throw a
  `NullPointerException` naming it.
- Breaking: the formats replace the parsers. `MediaTypeParser`, its `Builder` and `reading(value, refusal)`,
  `MediaTypeRefusal` and its functions, and `MediaType.parse`, `tryParse`, `isValid` and `parser()` are removed, as
  are the unreleased `AcceptParser`, `Accept.parse`, `tryParse`, `isValid` and `parser()`, and `MediaRange.parse`,
  `tryParse` and `isValid`. The README's table, What the parsers became, gives each one's replacement.
- Breaking: `MediaTypeParser.violation`, which answered an `Optional` of the constraint broken, has no counterpart:
  `isWritable` answers whether, and a write's refusal is handed what.
- Breaking: `minLength()` and `maxLength()` answer a `long`, the bound in force, in place of an `int`; `types()` and
  `suffixes()` an `Optional` of the list, in place of an empty list. The builder's `minLength` and `maxLength` take a
  `long`.
- A value a format reads is a value it writes, for every option but the bound on the length: the canonical text may
  be shorter than `minLength`, or, of an `Accept`, longer than `maxLength`, though the text read was within them.
- Breaking: `MediaTypeConstraintException.bound()` and the unreleased `AcceptConstraintException.bound()` answer a
  `long`, in place of an `int`.
- Breaking: a value function that returns null is refused with a `NullPointerException`, where the parser's read
  returned the null and its `tryParse` answered empty.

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
