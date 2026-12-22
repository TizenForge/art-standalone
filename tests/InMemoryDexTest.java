import dalvik.system.InMemoryDexClassLoader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.zip.ZipFile;

/** Loads the dex file of this test from memory with each type of buffer. */
public class InMemoryDexTest {
    public static class Payload {
        public static String hello() { return "hello " + (Payload.class.getClassLoader() instanceof InMemoryDexClassLoader); }
    }

    static void check(String name, ByteBuffer... buffers) throws Exception {
        int position = buffers[0].position(), limit = buffers[0].limit();
        ClassLoader loader = new InMemoryDexClassLoader(buffers, Object.class.getClassLoader());
        Class<?> c = loader.loadClass("InMemoryDexTest$Payload");
        if (c == Payload.class) throw new AssertionError(name + ": class of the parent");
        Object text = c.getMethod("hello").invoke(null);
        if (!"hello true".equals(text)) throw new AssertionError(name + ": " + text);
        if (buffers[0].position() != position || buffers[0].limit() != limit) throw new AssertionError(name + ": buffer changed");
        System.gc();
        System.out.println("PASS " + name);
    }

    static void checkBad(String name, ByteBuffer buffer) {
        try {
            new InMemoryDexClassLoader(buffer, null).loadClass("InMemoryDexTest$Payload");
        } catch (ClassNotFoundException expected) {
            System.out.println("PASS " + name);
            return;
        }
        throw new AssertionError(name + ": no exception");
    }

    public static void main(String[] args) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipFile zip = new ZipFile(System.getProperty("java.class.path")); InputStream in = zip.getInputStream(zip.getEntry("classes.dex"))) {
            byte[] block = new byte[4096];
            for (int n; (n = in.read(block)) > 0; ) out.write(block, 0, n);
        }
        byte[] dex = out.toByteArray(), padded = new byte[dex.length + 64];
        System.arraycopy(dex, 0, padded, 24, dex.length);
        ByteBuffer direct = ByteBuffer.allocateDirect(padded.length);
        direct.put(padded);
        direct.position(24).limit(24 + dex.length);

        check("array", ByteBuffer.wrap(dex));
        check("array with position", ByteBuffer.wrap(padded, 24, dex.length));
        check("array slice", ByteBuffer.wrap(padded, 24, dex.length).slice());
        check("read-only array", ByteBuffer.wrap(padded, 24, dex.length).asReadOnlyBuffer());
        check("direct with position", direct);
        check("direct slice", direct.slice());
        check("two buffers", ByteBuffer.wrap(dex), direct);
        checkBad("damaged file", ByteBuffer.wrap(padded));
        checkBad("empty buffer", ByteBuffer.allocate(0));
    }
}
