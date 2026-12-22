package io.ltr8.http.structured;

/**
 * A refusal of a text by a read of a structured field: a {@link StructuredFieldSyntaxException} where the text is not
 * the field's type, or a {@link StructuredFieldConstraintException} where its length is one the parser's options
 * refuse. A caller catches this one type and switches over it, and the switch needs no {@code default}, as the
 * permitted kinds are all there are:
 *
 * <pre>{@code
 * try {
 *     return SfDictionary.parse(text);
 * } catch (StructuredFieldParserException e) {
 *     throw switch (e) {
 *         case StructuredFieldSyntaxException s -> new BadRequest("not a Dictionary: " + s.reason());
 *         case StructuredFieldConstraintException c -> new BadRequest("too long: " + c.constraint());
 *     };
 * }
 * }</pre>
 *
 * A caller may catch {@link IllegalArgumentException} instead, which this extends. A new kind of refusal, a new
 * permitted subtype, is a change a caller sees: it breaks a switch with no {@code default}.
 *
 * <p>Refusals are not meant to be serialized; no serialized form is kept between versions.
 */
public sealed abstract class StructuredFieldParserException extends IllegalArgumentException
        permits StructuredFieldSyntaxException, StructuredFieldConstraintException {

    StructuredFieldParserException(String message) {
        super(message);
    }
}
