package io.ltr8.http;

/**
 * The sealed base of what an {@link AcceptFormat}'s own refusals throw, of a read and of a write: an
 * {@link AcceptSyntaxException} where the text is not an {@code Accept} value, or an {@link AcceptConstraintException}
 * where the format's options do not admit its length. A caller catches this one type and switches over it, and the
 * switch needs no {@code default}, as the permitted kinds are all there are:
 *
 * <pre>{@code
 * try {
 *     return AcceptFormat.STANDARD.readAccept(text);
 * } catch (AcceptParserException e) {
 *     throw switch (e) {
 *         case AcceptSyntaxException s -> new BadRequest("not an Accept value: " + s.reason());
 *         case AcceptConstraintException c -> new BadRequest("an Accept value is at most " + c.bound());
 *     };
 * }
 * }</pre>
 *
 * It is a base of its own, beside {@link MediaTypeParserException} and not under it, since an {@code AcceptFormat}
 * throws neither of the media type's kinds and a {@code MediaTypeFormat} throws neither of these. A caller may catch
 * {@link IllegalArgumentException} instead, which this extends. A new kind of refusal, a new permitted subtype, is a
 * change a caller sees: it breaks a switch with no {@code default}.
 *
 * <p>Refusals are not meant to be serialized; no serialized form is kept between versions.
 */
public sealed abstract class AcceptParserException extends IllegalArgumentException
        permits AcceptSyntaxException, AcceptConstraintException {

    AcceptParserException(String message) {
        super(message);
    }
}
