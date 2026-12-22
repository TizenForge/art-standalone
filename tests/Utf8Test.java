import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Random;

/** Compares the native UTF-8 conversions of String with the rules of Android 12 in Java code. */
public class Utf8Test {
    static final Charset UTF_8 = StandardCharsets.UTF_8;

    static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    static String decode(byte[] d, int offset, int count) {
        StringBuilder out = new StringBuilder();
        int last = offset + count;
        for (int i = offset; i < last; ) {
            int b = d[i++] & 0xff;
            if (b < 0x80) { out.append((char) b); continue; }
            int extra = b < 0xc2 || b > 0xf4 ? 0 : b < 0xe0 ? 1 : b < 0xf0 ? 2 : 3;
            int lower = b == 0xe0 ? 0xa0 : b == 0xf0 ? 0x90 : 0x80;
            int upper = b == 0xed ? 0x9f : b == 0xf4 ? 0x8f : 0xbf;
            int value = b & (0x3f >> extra);
            int n = 0;
            while (n < extra && i < last && (d[i] & 0xff) >= lower && (d[i] & 0xff) <= upper) {
                value = value * 64 + (d[i++] & 0x3f);
                lower = 0x80;
                upper = 0xbf;
                n++;
            }
            if (extra == 0 || n < extra) out.append('\ufffd');
            else out.appendCodePoint(value);
        }
        return out.toString();
    }

    static byte[] encode(String s) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (int i = 0; i < s.length(); ) {
            int c = s.codePointAt(i);
            i += Character.charCount(c);
            if (c >= 0xd800 && c <= 0xdfff) c = '?';
            int extra = c < 0x80 ? 0 : c < 0x800 ? 1 : c < 0x10000 ? 2 : 3;
            if (extra == 0) { out.write(c); continue; }
            out.write((0xff00 >> (extra + 1)) | (c >> (6 * extra)));
            while (extra-- > 0) out.write(0x80 | ((c >> (6 * extra)) & 0x3f));
        }
        return out.toByteArray();
    }

    static void compare(byte[] data, int offset, int count) {
        String expected = decode(data, offset, count);
        String actual = new String(data, offset, count, UTF_8);
        if (!expected.equals(actual) || expected.hashCode() != actual.hashCode()
                || expected.compareTo(actual) != 0 || expected.intern() != actual.intern()) {
            throw new AssertionError(Arrays.toString(Arrays.copyOfRange(data, offset, offset + count)));
        }
        compare(actual);
    }

    static void compare(String s) {
        byte[] expected = encode(s), actual = s.getBytes(UTF_8);
        if (!Arrays.equals(expected, actual)) throw new AssertionError(Arrays.toString(s.toCharArray()));
    }

    public static void main(String[] args) throws Exception {
        for (int i = 0; i < 0x10000; i++) {
            compare(new byte[] {(byte) (i >> 8), (byte) i}, 0, 2);
            compare("a" + (char) i);
            compare((char) i + "\udc00");
        }
        System.out.println("PASS pairs");

        int[] edges = {0, 1, 0x7f, 0x80, 0x81, 0x8f, 0x90, 0x9f, 0xa0, 0xbf, 0xc0, 0xc1, 0xdf, 0xe0, 0xed,
                0xef, 0xf0, 0xf4, 0xf5, 0xf8, 0xfc, 0xfe, 0xff};
        for (int a : edges) for (int b : edges) for (int c : edges) for (int d : edges) {
            compare(new byte[] {(byte) a, (byte) b, (byte) c, (byte) d, (byte) 0x80, (byte) 0x80}, 0, 6);
        }
        System.out.println("PASS edges");

        Random random = new Random(5);
        for (int length = 0; length < 600; length++) {
            byte[] data = new byte[length + 3];
            for (int i = 0; i < data.length; i++) data[i] = (byte) (1 + random.nextInt(127));
            compare(data, 3, length);
            if (length > 0) {
                data[3 + random.nextInt(length)] = (byte) edges[random.nextInt(edges.length)];
                compare(data, 3, length);
            }
            random.nextBytes(data);
            compare(data, 3, length);
            int[] points = new int[length];
            for (int i = 0; i < length; i++) points[i] = random.nextInt(0x110000) >> random.nextInt(21);
            String text = new String(points, 0, length);
            compare(text);
            compare(text.getBytes(UTF_8), 0, text.getBytes(UTF_8).length);
        }
        System.out.println("PASS random");

        byte[] large = new byte[3 << 20];
        for (int i = 0; i < large.length; i += 3) {
            large[i] = (byte) 0xe2; large[i + 1] = (byte) 0x82; large[i + 2] = (byte) 0xac;
        }
        String euros = new String(large, UTF_8);
        check(euros.length() == 1 << 20 && euros.charAt(12345) == '\u20ac', "large text");
        check(Arrays.equals(large, euros.getBytes("UTF-8")), "large bytes");
        int[][] ranges = {{-1, 1}, {0, -1}, {0, 5}, {4, 1}, {Integer.MAX_VALUE, 1}};
        for (int[] r : ranges) {
            try {
                new String(new byte[4], r[0], r[1], UTF_8);
                throw new AssertionError("range " + Arrays.toString(r));
            } catch (StringIndexOutOfBoundsException expected) { }
        }
        try {
            new String((byte[]) null, UTF_8);
            throw new AssertionError("null array");
        } catch (NullPointerException expected) { }
        System.out.println("PASS sizes and ranges");
    }
}
