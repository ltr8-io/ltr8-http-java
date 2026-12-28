package io.ltr8.http;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.CharBuffer;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * The count a refusal for a length carries: the code points of the text read, or of the text a write would have
 * written, a character beyond U+FFFF one and two UTF-16 units, through every read and write of both formats; and the
 * library's exception and a caller's refusal, handed the count and the bound, agree on both. A constraint on the value
 * has no count. Neither format reads octets.
 */
class LengthCountTest {

    private static final String PAIR = "\uD83D\uDE00";
    /** 1,025 code points, 2,050 UTF-16 units: past the default bound by its code points, and by its units twice over. */
    private static final String LONG = PAIR.repeat(1_025);
    /** {@link #LONG} inside text on each side, so that a ranged read is seen to count the range alone. */
    private static final String BUFFER = PAIR + "a/b" + LONG + ";x";
    private static final int FROM = PAIR.length() + 3;
    private static final int TO = FROM + LONG.length();

    /** What a caller's refusal was handed of a length: the constraint, the count and the bound. */
    private record Handed(String constraint, long count, long bound) {
    }

    private static final class HandedLength extends RuntimeException {
        final Handed handed;

        HandedLength(Handed handed) {
            super(null, null, false, false);
            this.handed = handed;
        }
    }

    private static final MediaTypeFormat.ReadRefusal MEDIA_TYPE_READ = new MediaTypeFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, MediaTypeFormat format,
                MediaTypeSyntaxException.Reason reason, int index) {
            return new IllegalStateException("a syntax refusal");
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, MediaTypeFormat format,
                MediaTypeConstraintException.Constraint constraint, long count, long bound) {
            return new HandedLength(new Handed(constraint.name(), count, bound));
        }

        @Override
        public RuntimeException constraint(CharSequence text, int from, int to, MediaTypeFormat format,
                MediaTypeConstraintException.Constraint constraint, int slash, int subtypeEnd) {
            return new IllegalStateException("a constraint refusal");
        }
    };

    private static final MediaTypeFormat.WriteRefusal MEDIA_TYPE_WRITE = new MediaTypeFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, MediaTypeFormat format,
                MediaTypeSyntaxException.Reason reason, int index) {
            return new IllegalStateException("a syntax refusal");
        }

        @Override
        public RuntimeException length(MediaTypeFormat format, MediaTypeConstraintException.Constraint constraint,
                long count, long bound) {
            return new HandedLength(new Handed(constraint.name(), count, bound));
        }

        @Override
        public RuntimeException constraint(CharSequence text, MediaTypeFormat format,
                MediaTypeConstraintException.Constraint constraint, int slash, int subtypeEnd) {
            return new IllegalStateException("a constraint refusal");
        }
    };

    private static final AcceptFormat.ReadRefusal ACCEPT_READ = new AcceptFormat.ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, AcceptFormat format,
                AcceptSyntaxException.Reason reason, int index) {
            return new IllegalStateException("a syntax refusal");
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, AcceptFormat format,
                AcceptConstraintException.Constraint constraint, long count, long bound) {
            return new HandedLength(new Handed(constraint.name(), count, bound));
        }
    };

    private static final AcceptFormat.WriteRefusal ACCEPT_WRITE = new AcceptFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, AcceptFormat format, AcceptSyntaxException.Reason reason,
                int index) {
            return new IllegalStateException("a syntax refusal");
        }

        @Override
        public RuntimeException length(AcceptFormat format, AcceptConstraintException.Constraint constraint,
                long count, long bound) {
            return new HandedLength(new Handed(constraint.name(), count, bound));
        }
    };

    private static Handed library(Executable call) {
        RuntimeException e = assertThrows(RuntimeException.class, call);
        if (e instanceof MediaTypeConstraintException m) {
            assertEquals("the text has " + m.count() + (m.constraint() == MediaTypeConstraintException.Constraint
                    .MIN_LENGTH ? " code points, fewer than minLength, " : " code points, more than maxLength, ")
                    + m.bound(), m.getMessage());
            return new Handed(m.constraint().name(), m.count(), m.bound());
        }
        AcceptConstraintException a = assertThrows(AcceptConstraintException.class, () -> {
            throw e;
        });
        assertEquals("the text has " + a.count() + (a.constraint() == AcceptConstraintException.Constraint.MIN_LENGTH
                ? " code points, fewer than minLength, " : " code points, more than maxLength, ") + a.bound(),
                a.getMessage());
        return new Handed(a.constraint().name(), a.count(), a.bound());
    }

    private static Handed caller(Executable call) {
        return assertThrows(HandedLength.class, call).handed;
    }

    /** Each read and write, of the library's refusal and a caller's, gives {@code expected}. */
    private static void each(Handed expected, List<Executable> library, List<Executable> caller) {
        for (Executable call : library) {
            assertEquals(expected, library(call));
        }
        for (Executable call : caller) {
            assertEquals(expected, caller(call));
        }
    }

    private static MediaTypeFormat mediaType(Function<MediaTypeFormat.Builder, MediaTypeFormat.Builder> options,
                                             boolean caller) {
        MediaTypeFormat.Builder builder = options.apply(MediaTypeFormat.builder());
        return (caller ? builder.readRefusal(MEDIA_TYPE_READ).writeRefusal(MEDIA_TYPE_WRITE) : builder).build();
    }

    private static AcceptFormat accept(Function<AcceptFormat.Builder, AcceptFormat.Builder> options, boolean caller) {
        AcceptFormat.Builder builder = options.apply(AcceptFormat.builder());
        return (caller ? builder.readRefusal(ACCEPT_READ).writeRefusal(ACCEPT_WRITE) : builder).build();
    }

    /** Every read and write of a text of a media type format, whole and over the range of {@link #BUFFER}. */
    private static List<Executable> mediaTypeTexts(MediaTypeFormat f, String text) {
        String buffer = PAIR + "a/b" + text + ";x";
        int from = PAIR.length() + 3;
        int to = from + text.length();
        StringBuilder sink = new StringBuilder();
        return List.of(() -> f.readMediaType(text), () -> f.readMediaType(new StringBuilder(buffer), from, to),
                () -> f.readValue(CharBuffer.wrap(text), MediaType::of),
                () -> f.readValue(buffer, from, to, HeldMediaTypes.COMMON), () -> f.readString(text),
                () -> f.readString(CharBuffer.wrap(buffer), from, to), () -> f.write(sink, text),
                () -> f.write(sink, buffer, from, to, to, to), () -> f.write(sink, text, 0, text.length(), 0, 0));
    }

    /** Every read and write of a text of an {@code Accept} format, whole and over a range. */
    private static List<Executable> acceptTexts(AcceptFormat f, String text) {
        String buffer = PAIR + "z" + text + "z";
        int from = PAIR.length() + 1;
        int to = from + text.length();
        StringBuilder sink = new StringBuilder();
        return List.of(() -> f.readAccept(text), () -> f.readAccept(new StringBuilder(buffer), from, to),
                () -> f.readMediaRange(CharBuffer.wrap(text)), () -> f.readMediaRange(buffer, from, to),
                () -> f.readString(text), () -> f.readString(new StringBuilder(buffer), from, to),
                () -> f.write(sink, text));
    }

    @Test
    void aMediaTypeTextBeyondItsBoundsCountsItsCodePoints() {
        each(new Handed("MAX_LENGTH", 1_025, 1_024), mediaTypeTexts(MediaTypeFormat.STANDARD, LONG),
                mediaTypeTexts(mediaType(b -> b, true), LONG));
        String three = PAIR.repeat(3);
        each(new Handed("MIN_LENGTH", 3, 5), mediaTypeTexts(mediaType(b -> b.minLength(5), false), three),
                mediaTypeTexts(mediaType(b -> b.minLength(5), true), three));
        each(new Handed("MAX_LENGTH", 4, 3), mediaTypeTexts(mediaType(b -> b.maxLength(3), false), PAIR.repeat(4)),
                mediaTypeTexts(mediaType(b -> b.maxLength(3), true), PAIR.repeat(4)));
    }

    @Test
    void anAcceptTextBeyondItsBoundsCountsItsCodePoints() {
        each(new Handed("MAX_LENGTH", 1_025, 1_024), acceptTexts(AcceptFormat.STANDARD, LONG),
                acceptTexts(accept(b -> b, true), LONG));
        String three = PAIR.repeat(3);
        each(new Handed("MIN_LENGTH", 3, 5), acceptTexts(accept(b -> b.minLength(5), false), three),
                acceptTexts(accept(b -> b.minLength(5), true), three));
        String eight = "a/b;c=" + PAIR + PAIR;
        each(new Handed("MAX_LENGTH", 8, 7), acceptTexts(accept(b -> b.maxLength(7), false), eight),
                acceptTexts(accept(b -> b.maxLength(7), true), eight));
    }

    /** A value's write counts its canonical text, which is ASCII: never the text it was read from. */
    @Test
    void aValuesWriteCountsItsCanonicalText() {
        MediaType html = MediaTypeFormat.STANDARD.readMediaType("Text/HTML ; Charset=\"UTF-8\"");
        StringBuilder sink = new StringBuilder();
        for (boolean byCaller : new boolean[] {false, true}) {
            Function<Executable, Handed> answer = byCaller ? LengthCountTest::caller : LengthCountTest::library;
            assertEquals(new Handed("MAX_LENGTH", 23, 22), answer.apply(() -> mediaType(b -> b.maxLength(22),
                    byCaller).write(sink, html)));
            assertEquals(new Handed("MIN_LENGTH", 23, 24), answer.apply(() -> mediaType(b -> b.minLength(24),
                    byCaller).write(sink, html)));
            String canonical = html.toString();
            assertEquals(new Handed("MAX_LENGTH", 23, 22), answer.apply(() -> mediaType(b -> b.maxLength(22),
                    byCaller).write(sink, canonical, 0, canonical.length(), 4, 9)));
            Accept field = AcceptFormat.STANDARD.readAccept("a/b;q=0.500,c/d");
            assertEquals(new Handed("MAX_LENGTH", 14, 13), answer.apply(() -> accept(b -> b.maxLength(13), byCaller)
                    .write(sink, field)));
            assertEquals(new Handed("MIN_LENGTH", 14, 15), answer.apply(() -> accept(b -> b.minLength(15), byCaller)
                    .write(sink, field)));
            MediaRange range = field.ranges().get(0);
            assertEquals(new Handed("MAX_LENGTH", 9, 8), answer.apply(() -> accept(b -> b.maxLength(8), byCaller)
                    .write(sink, range)));
            assertEquals(new Handed("MIN_LENGTH", 9, 10), answer.apply(() -> accept(b -> b.minLength(10), byCaller)
                    .write(sink, range)));
        }
        assertEquals(0, sink.length());
    }

    /** A constraint on a media type, of a read or a write, is no length and has no count and no bound. */
    @Test
    void aConstraintOnTheValueHasNoCount() {
        MediaTypeFormat json = MediaTypeFormat.builder().types("application").build();
        MediaType html = MediaTypeFormat.STANDARD.readMediaType("text/html");
        Consumer<MediaTypeConstraintException> none = e -> assertEquals(List.of(-1L, -1L), List.of(e.count(),
                e.bound()));
        none.accept(assertThrows(MediaTypeConstraintException.class, () -> json.readMediaType("text/html")));
        none.accept(assertThrows(MediaTypeConstraintException.class, () -> json.write(new StringBuilder(), html)));
        none.accept(assertThrows(MediaTypeConstraintException.class,
                () -> json.write(new StringBuilder(), "text/html")));
    }
}
