# Changelog

What each version of `ltr8-http` changed. The versions are the project's, the same in every port.

## Unreleased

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
  `MediaTypeConstraintException` for a text past the limit every parser has.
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
