import dalvik.system.VMDebug;
import java.io.BufferedReader;
import java.io.FileReader;
import java.util.regex.Pattern;
import java.util.zip.Deflater;

/** Drops Deflater objects without end(). The GC must see their native memory. Arguments: count, milliseconds between two objects. */
public class NativeGcTest {
    static String status(String key) throws Exception {
        try (BufferedReader in = new BufferedReader(new FileReader("/proc/self/status"))) {
            for (String line; (line = in.readLine()) != null; ) if (line.startsWith(key)) return line.replaceAll("\\s+", " ");
        }
        return "";
    }

    public static void main(String[] args) throws Exception {
        int count = args.length > 0 ? Integer.parseInt(args[0]) : 2000;
        int pause = args.length > 1 ? Integer.parseInt(args[1]) : 1;
        byte[] in = new byte[1000], out = new byte[1000];
        Pattern pattern = Pattern.compile("a+b");
        for (int i = 0; i < count; i++) {
            Deflater deflater = new Deflater();
            deflater.setInput(in);
            deflater.finish();
            if (deflater.deflate(out) <= 0) throw new AssertionError();
            // Each matcher notifies the GC about a native allocation.
            for (int j = 0; j < 16; j++) if (!pattern.matcher("xxaab").find()) throw new AssertionError();
            Thread.sleep(pause);
        }
        System.out.println("GC runs " + VMDebug.getRuntimeStat("art.gc.gc-count") + ", " + status("VmHWM") + ", " + status("VmRSS"));
    }
}
