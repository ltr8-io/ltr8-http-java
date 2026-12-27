/**
 * The values an HTTP field carries, each to its RFC.
 *
 * <ul>
 *   <li>{@link io.ltr8.http.MediaType} -- an RFC 6838 media type with RFC 9110 parameters, read and written by
 *       {@link io.ltr8.http.MediaTypeFormat}, which narrows it by parameters, top-level type and RFC 6839 suffix, and
 *       reads to the caller's {@link io.ltr8.http.MediaTypeValue}; {@link io.ltr8.http.HeldMediaTypes} is the value
 *       function returning the instance it holds.</li>
 *   <li>{@link io.ltr8.http.FieldGrammar} -- RFC 9110 section 5's grammar of a field: a token, a field name, a
 *       quoted string and a field value, refused with a {@link io.ltr8.http.FieldSyntaxException}.</li>
 *   <li>{@link io.ltr8.http.Accept} -- the value of RFC 9110's {@code Accept} field, a list of
 *       {@link io.ltr8.http.MediaRange}s each with its weight, and the weight it gives a media type; read by
 *       {@link io.ltr8.http.AcceptFormat}.</li>
 * </ul>
 */
package io.ltr8.http;
