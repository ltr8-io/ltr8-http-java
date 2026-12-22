# Changelog

What each version of `ltr8-http` changed. Its `MAJOR.MINOR` is the project's, the same in every port; its patch
is this port's own.

## Unreleased

- The package `io.ltr8.http.structured`, which the module now exports, reads and writes the Structured Field Values
  of RFC 9651: an Item, a List and a Dictionary, read as §4.2 reads them and written as the one canonical text of
  §4.1, with Inner Lists, Parameters and the eight bare items. A text is refused with a
  `StructuredFieldSyntaxException`, of 27 reasons and an index, or, past its length bound of 32,768 code points by
  default, with a `StructuredFieldConstraintException`; both are a `StructuredFieldParserException`. A value a caller
  makes that RFC 9651 could not write is refused with a `StructuredFieldValueException`.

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
