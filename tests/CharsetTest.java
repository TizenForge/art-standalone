import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.util.Map;

/** Opens each available charset by its name and checks an ASCII round trip. */
public class CharsetTest {
    public static void main(String[] args) {
        int count = 0, encoders = 0;
        for (Map.Entry<String, Charset> e : Charset.availableCharsets().entrySet()) {
            Charset c = Charset.forName(e.getKey());
            // Two ICU converters can share an alias, for example KSC_5601, so the name alone is not sufficient.
            if (!c.name().equals(e.getKey()) && !c.aliases().contains(e.getKey())) throw new AssertionError(e + " gives " + c);
            c.newDecoder();
            count++;
            if (c.canEncode() && c.contains(Charset.forName("US-ASCII"))) {
                ByteBuffer b = c.encode("abc 123");
                if (!c.decode(b).toString().equals("abc 123")) throw new AssertionError("round trip of " + c);
                encoders++;
            }
        }
        for (String name : new String[] {"UTF-8", "UTF-16", "UTF-16BE", "UTF-16LE", "US-ASCII", "ISO-8859-1", "Shift_JIS", "GBK", "EUC-KR", "Big5", "windows-1252"})
            if (!Charset.availableCharsets().containsKey(name)) throw new AssertionError("no " + name);
        System.out.println("PASS " + count + " charsets, " + encoders + " round trips");
    }
}
