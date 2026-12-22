import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** Checks the regex methods of String, which free their native memory, and prints the memory that a load needs. */
public class RegexTest {
    static void check(String name, Object actual, Object expected) {
        if (!expected.equals(actual)) throw new AssertionError(name + ": " + actual + " != " + expected);
    }

    static void checkThrows(String name, Class<?> type, Runnable code) {
        try {
            code.run();
        } catch (RuntimeException e) {
            if (type.isInstance(e)) return;
            throw e;
        }
        throw new AssertionError(name + ": no exception");
    }

    static void results() {
        check("replaceAll", "a1b22c".replaceAll("[0-9]+", "<$0>"), "a<1>b<22>c");
        check("replaceFirst", "a1b22c".replaceFirst("[0-9]+", "-"), "a-b22c");
        check("replace none", "abc".replaceAll("[0-9]+", "-"), "abc");
        check("matches", "2026-12-18".matches("\\d{4}-\\d\\d-\\d\\d"), true);
        check("matches part", "x2026".matches("\\d{4}"), false);
        check("split", Arrays.toString("a1b22c3".split("[0-9]+")), "[a, b, c]");
        check("split limit", Arrays.toString("a1b22c3".split("[0-9]+", 2)), "[a, b22c3]");
        check("split rest", Arrays.toString("a1b22c3".split("[0-9]+", -1)), "[a, b, c, ]");
        check("split none", Arrays.toString("abc".split("[0-9]+")), "[abc]");
        checkThrows("bad regex", PatternSyntaxException.class, () -> "a".replaceAll("(", ""));
        checkThrows("bad group", IndexOutOfBoundsException.class, () -> "a".replaceAll("a", "$1"));
        checkThrows("null input", NullPointerException.class, () -> Pattern.matches("a", null));
    }

    static void reuse() throws Exception {
        Pattern p = Pattern.compile("[,;]+");
        for (int i = 0; i < 3; i++) check("reuse", Arrays.toString(p.split("a,;b;c")), "[a, b, c]");
        Matcher m = p.matcher("a,b");
        check("find", m.find(), true);
        m.usePattern(Pattern.compile("b"));
        check("usePattern", m.find(), true);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        new ObjectOutputStream(out).writeObject(p);
        Pattern copy = (Pattern) new ObjectInputStream(new ByteArrayInputStream(out.toByteArray())).readObject();
        check("serialized", copy.matcher(",").matches(), true);
    }

    /** More expressions than cache slots, so some patterns stay in the cache and some are freed after each call. */
    static void manyExpressions() {
        char[] suffix = new char[300];
        Arrays.fill(suffix, 'z');
        String longSuffix = new String(suffix);
        for (int round = 0; round < 3; round++) {
            for (int i = 0; i < 300; i++) {
                String regex = "k" + i + "[a-c]+";
                check("many matches", ("k" + i + "abc").matches(regex), true);
                check("many mismatches", ("k" + (i + 1) + "abc").matches(regex), false);
                check("many replace", ("k" + i + "ab-").replaceAll(regex, "x"), "x-");
                check("many split", Arrays.toString(("1k" + i + "a2").split(regex)), "[1, 2]");
                check("long expression", "kx".matches(regex + longSuffix), false);
            }
        }
    }

    static long residentMb() throws Exception {
        return Long.parseLong(new String(Files.readAllBytes(Paths.get("/proc/self/statm")), "UTF-8").split(" ")[1]) * 4096 >> 20;
    }

    public static void main(String[] args) throws Exception {
        results();
        reuse();
        manyExpressions();
        System.out.println("PASS results");
        int count = args.length > 0 ? Integer.parseInt(args[0]) : 2000;
        long before = residentMb(), start = System.nanoTime();
        Throwable[] failure = new Throwable[1];
        Thread[] threads = new Thread[4];
        for (int t = 0; t < threads.length; t++) {
            threads[t] = new Thread(() -> {
                try {
                    for (int i = 0; i < count; i++) results();
                    for (int i = 0; i < 10; i++) manyExpressions();
                } catch (Throwable e) {
                    failure[0] = e;
                }
            });
            threads[t].start();
        }
        for (Thread t : threads) t.join();
        if (failure[0] != null) throw new AssertionError(failure[0]);
        System.out.println("PASS threads");
        System.out.println("time " + (System.nanoTime() - start) / 1000000 + " ms, memory " + before + " to " + residentMb() + " MB");
    }
}
