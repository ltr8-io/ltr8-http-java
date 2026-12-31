package io.ltr8.http;

/**
 * The sealed base of what a {@link MediaTypeFormat}'s own refusals throw, of a read and of a write: a
 * {@link MediaTypeSyntaxException} where the text is not a media type, or a {@link MediaTypeConstraintException} where
 * the format's options do not admit it. A caller catches this one type and switches over it, and the switch needs no
 * {@code default}, as the permitted kinds are all there are:
 *
 * <pre>{@code
 * try {
 *     return MediaTypeFormat.STANDARD.readMediaType(text);
 * } catch (MediaTypeParserException e) {
 *     throw switch (e) {
 *         case MediaTypeSyntaxException s -> new BadRequest("not a media type: " + s.reason());
 *         case MediaTypeConstraintException c -> new BadRequest("not admitted: " + c.constraint());
 *     };
 * }
 * }</pre>
 *
 * A caller may catch {@link IllegalArgumentException} instead, which this extends. A new kind of refusal, a new
 * permitted subtype, is a change a caller sees: it breaks a switch with no {@code default}.
 *
 * <p>Refusals are not meant to be serialized; no serialized form is kept between versions.
 */
public sealed abstract class MediaTypeParserException extends IllegalArgumentException
        permits MediaTypeSyntaxException, MediaTypeConstraintException {

    MediaTypeParserException(String message) {
        super(message);
    }
}
