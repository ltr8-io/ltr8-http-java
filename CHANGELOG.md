# Changelog

What each version of `ltr8-http` changed. Its `MAJOR.MINOR` is the project's, the same in every port; its patch
is this port's own.

## Unreleased

- Added (ltr8-io/ltr8-http#42): `MediaTypeParserException`, a sealed base over `MediaTypeSyntaxException` and
  `MediaTypeConstraintException`, which now extend it and through it `IllegalArgumentException`, so a caller catches
  the one base and switches over its kinds with no `default`. A new kind is a change a caller sees.
- Added (ltr8-io/ltr8-http#42): `MediaTypeConstraintException.bound()`, the `minLength` or `maxLength` a text was
  held to, as data where it was only in the message; -1 for a constraint judged on the media type. The figure is a
  bound, since a limit is a kind of refusal of its own (ltr8-io-standards `docs/limits.md`), and the parameter of
  `MediaTypeRefusal.length` that receives it is named `bound` too.
- Changed (ltr8-io/ltr8-io-standards#77): no refusal declares a `serialVersionUID`. Refusals are not meant to be
  serialized; no serialized form is kept between versions.

**What breaks** (ltr8-io/ltr8-http#38): a parser's builder binds the value function and the refusal, and a parser
takes them nowhere else. `MediaTypeParser<T>` is generic in what it returns; `MediaType.parser()` is a
`MediaTypeParser.Builder<MediaType>`, and `reading(value, refusal)` makes it a `Builder<U>`. A caller that passed the
two functions to a parse, or bound them in a reader, builds a parser with them once and parses with it:

```java
T t = parser.parse(text, value, refusal);       // or: parser.reader(value, refusal).read(text)
T t = MediaType.parser()/* options */.reading(value, refusal).build().parse(text);
```

- Removed: `MediaTypeParser.parse(CharSequence, MediaTypeValue, MediaTypeRefusal)` and
  `parse(CharSequence, int, int, MediaTypeValue, MediaTypeRefusal)`.
- Removed: `MediaTypeParser.reader(MediaTypeValue, MediaTypeRefusal)` and `MediaTypeReader`.
- Added: `MediaTypeParser.Builder.reading(MediaTypeValue, MediaTypeRefusal)`, and
  `MediaTypeParser.parse(CharSequence, int, int)`, which reads a range through the bound pair.
- Changed: `parse` returns `T`, and `tryParse` an `Optional<T>`: it makes its value with the bound value function, and
  answers a refusal empty without calling the bound refusal. `MediaTypeParser.ANY` is a `MediaTypeParser<MediaType>`,
  and `MediaType.parse`, `tryParse` and `isValid` are unchanged.

**What breaks** (ltr8-io/ltr8-http#31): a refusal holds nothing of the text, and every method of a refusal is
required. Compile again; where a lambda was given as a `MediaTypeRefusal`, give
`MediaTypeRefusal.of(syntax, length, constraint)`, which takes one function for each kind; a class that implements
`MediaTypeRefusal` implements all three methods. A caller that showed the refused text from the exception quotes the
text it passed itself, with ltr8-unicode-units' `Quote.of`.

- Removed: `MediaTypeSyntaxException.text()`, the refused text.
- Removed: `MediaTypeConstraintException.mediaType()`, the media type the options refused; a caller that wants it
  parses the text with `MediaTypeParser.ANY`.
- Changed: `MediaTypeRefusal.length` and `MediaTypeRefusal.constraint` have no default, which threw, and
  `MediaTypeRefusal` is no longer a functional interface, since a lambda of `syntax` alone threw
  `MediaTypeConstraintException` for a text past the bound every parser has.
- Added: `MediaTypeRefusal.of`, `MediaTypeRefusal.SyntaxFunction`, `MediaTypeRefusal.LengthFunction` and
  `MediaTypeRefusal.ConstraintFunction`.
- Changed: no message quotes the text, a part of it or a character of it, or names a character by its `U+` name;
  `MediaTypeSyntaxException.detail` words a refusal by its reason and, for a name's length, that length. A message
  states the reason, the index and a name's length. `MediaType.of`'s refusal of components that are no media type
  states their ranges. Only an argument the caller gave, a type or suffix listed to a parser's builder, is quoted.

The first release. It reads the media type of RFC 6838, with the parameters of RFC 9110 and the
structured syntax suffix of RFC 6839. A text's length and a name's are counted in code points. It
depends on ltr8-unicode-units 1.0.0, by which it counts them and quotes an argument the caller gave in a
message refusing it. A refusal holds nothing of the text, and is safe to log.
