/**
 * The Structured Field Values of RFC 9651, read and written: the field types an HTTP field is defined as, as
 * {@code Priority} is a Dictionary and {@code Cache-Status} a List, and the values they hold.
 *
 * <ul>
 *   <li>The three types a field is defined as: {@link io.ltr8.http.structured.SfItem},
 *       {@link io.ltr8.http.structured.SfList} and {@link io.ltr8.http.structured.SfDictionary}, each read by its own
 *       {@code parse}, {@code tryParse} and {@code isValid}, and by a
 *       {@link io.ltr8.http.structured.StructuredFieldParser} its {@code parser()} builds.</li>
 *   <li>What they hold: a {@link io.ltr8.http.structured.Member} of a List or a Dictionary, an Item or an
 *       {@link io.ltr8.http.structured.InnerList}; the {@link io.ltr8.http.structured.Parameters} of each; and a
 *       {@link io.ltr8.http.structured.BareItem}, one of eight types, from
 *       {@link io.ltr8.http.structured.SfInteger} to {@link io.ltr8.http.structured.SfDisplayString}.</li>
 *   <li>The refusals: {@link io.ltr8.http.structured.StructuredFieldParserException}, sealed over a
 *       {@link io.ltr8.http.structured.StructuredFieldSyntaxException} and a
 *       {@link io.ltr8.http.structured.StructuredFieldConstraintException}, for a text; and a
 *       {@link io.ltr8.http.structured.StructuredFieldValueException} for a value a caller builds that RFC 9651 could
 *       not write.</li>
 * </ul>
 *
 * <p>Every value is immutable, judged as it is made, and written by its {@code toString()} as the one canonical text
 * RFC 9651 §4.1 writes, so a field read and written again is that text.
 */
package io.ltr8.http.structured;
