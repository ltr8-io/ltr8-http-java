package io.ltr8.http.structured;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * Any value a caller can make is written as a text that reads back to an equal value and is written again the same,
 * as §4.1 and §4.2 together promise: drawn at random from a fixed seed, over every bare item and every shape.
 */
class RoundTripTest {

    private static final String KEY_FIRST = "abcdefghijklmnopqrstuvwxyz*";
    private static final String KEY = KEY_FIRST + "0123456789_-.";
    private static final String TOKEN_FIRST = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ*";
    private static final String TOKEN = TOKEN_FIRST + "0123456789!#$%&'+-.^_`|~:/";

    private final Random random = new Random(9651);

    @Test
    void everyValueReadsBackFromItsText() {
        for (int i = 0; i < 2_000; i++) {
            SfItem item = item();
            assertEquals(item, SfItem.parse(item.toString()), item::toString);
            assertEquals(item.toString(), SfItem.parse(item.toString()).toString());

            List<Member> members = new ArrayList<>();
            for (int m = random.nextInt(4); m > 0; m--) {
                members.add(member());
            }
            SfList list = new SfList(members);
            assertEquals(list, SfList.parse(list.toString()), list::toString);
            assertEquals(list.toString(), SfList.parse(list.toString()).toString());

            LinkedHashMap<String, Member> entries = new LinkedHashMap<>();
            for (int m = random.nextInt(4); m > 0; m--) {
                entries.put(key(), member());
            }
            SfDictionary dictionary = SfDictionary.of(entries);
            assertEquals(dictionary, SfDictionary.parse(dictionary.toString()), dictionary::toString);
            assertEquals(dictionary.toString(), SfDictionary.parse(dictionary.toString()).toString());
        }
    }

    private Member member() {
        if (random.nextInt(3) > 0) {
            return item();
        }
        List<SfItem> items = new ArrayList<>();
        for (int i = random.nextInt(4); i > 0; i--) {
            items.add(item());
        }
        return new InnerList(items, parameters());
    }

    private SfItem item() {
        return new SfItem(bareItem(), parameters());
    }

    private Parameters parameters() {
        LinkedHashMap<String, BareItem> parameters = new LinkedHashMap<>();
        for (int i = random.nextInt(3); i > 0; i--) {
            parameters.put(key(), bareItem());
        }
        return Parameters.of(parameters);
    }

    private BareItem bareItem() {
        return switch (random.nextInt(8)) {
            case 0 -> new SfInteger(random.nextLong(-999_999_999_999_999L, 1_000_000_000_000_000L));
            case 1 -> new SfDecimal(BigDecimal.valueOf(random.nextLong(-999_999_999_999_999L,
                    1_000_000_000_000_000L), random.nextInt(3, 9)));
            case 2 -> new SfString(text(0x20, 0x7F));
            case 3 -> new SfToken(chosen(TOKEN_FIRST, 1) + chosen(TOKEN, random.nextInt(6)));
            case 4 -> {
                byte[] octets = new byte[random.nextInt(8)];
                random.nextBytes(octets);
                yield new SfByteSequence(octets);
            }
            case 5 -> new SfBoolean(random.nextBoolean());
            case 6 -> new SfDate(Instant.ofEpochSecond(random.nextLong(-999_999_999_999_999L,
                    1_000_000_000_000_000L)));
            default -> new SfDisplayString(displayed());
        };
    }

    private String key() {
        return chosen(KEY_FIRST, 1) + chosen(KEY, random.nextInt(4));
    }

    private String chosen(String from, int length) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < length; i++) {
            out.append(from.charAt(random.nextInt(from.length())));
        }
        return out.toString();
    }

    private String text(int from, int to) {
        StringBuilder out = new StringBuilder();
        for (int i = random.nextInt(6); i > 0; i--) {
            out.append((char) random.nextInt(from, to));
        }
        return out.toString();
    }

    /** Scalar values of each length of UTF-8, the characters a Display String escapes among them. */
    private String displayed() {
        StringBuilder out = new StringBuilder();
        for (int i = random.nextInt(6); i > 0; i--) {
            int codePoint = switch (random.nextInt(5)) {
                case 0 -> random.nextInt(0, 0x80);
                case 1 -> random.nextInt(0x80, 0x800);
                case 2 -> random.nextBoolean() ? random.nextInt(0x800, 0xD800) : random.nextInt(0xE000, 0x10000);
                case 3 -> random.nextInt(0x10000, 0x110000);
                default -> "%\"\\".charAt(random.nextInt(3));
            };
            out.appendCodePoint(codePoint);
        }
        return out.toString();
    }
}
