import java.util.Random;

/**
 * Measures the garbage collector with a constant live heap and a constant allocation rate.
 * Arguments: live heap in MB, allocated MB, allocation rate in MB/s (0 for no limit).
 * The flag -XX:DumpGCPerformanceOnShutdown prints the collector times at the end.
 */
public class GcBenchmark {
    static class Node {
        Node left;
        Node right;
        byte[] data;
    }

    static Object sink;

    public static void main(String[] args) throws Exception {
        int liveMb = Integer.parseInt(args[0]);
        int totalMb = Integer.parseInt(args[1]);
        int rate = Integer.parseInt(args[2]);
        // One node with its array has about 150 bytes.
        Node[] live = new Node[liveMb * 7000];
        Random random = new Random(1);
        for (int i = 0; i < live.length; i++) {
            live[i] = node(live, random);
        }
        long begin = System.nanoTime();
        long longest = 0;
        long cpu = cpuMs();
        for (int mb = 0; mb < totalMb; mb++) {
            long start = System.nanoTime();
            for (int i = 0; i < 7000; i++) {
                Node n = node(live, random);
                if (i % 50 == 0) {
                    live[random.nextInt(live.length)] = n;
                }
                sink = n;
            }
            longest = Math.max(longest, System.nanoTime() - start);
            if (rate > 0) {
                long wait = begin + (mb + 1) * 1000000000L / rate - System.nanoTime();
                if (wait > 0) {
                    Thread.sleep(wait / 1000000, (int) (wait % 1000000));
                }
            }
        }
        long ms = (System.nanoTime() - begin) / 1000000;
        Runtime r = Runtime.getRuntime();
        System.out.println("live " + liveMb + " MB, allocated " + totalMb + " MB, time " + ms + " ms, process CPU "
                + (cpuMs() - cpu) + " ms, longest MB " + longest / 1000 + " us, GC count "
                + dalvik.system.VMDebug.getRuntimeStat("art.gc.gc-count") + ", blocking GC "
                + dalvik.system.VMDebug.getRuntimeStat("art.gc.blocking-gc-count") + ", GC time "
                + dalvik.system.VMDebug.getRuntimeStat("art.gc.gc-time") + " ms, heap " + (r.totalMemory() >> 20) + " MB");
    }

    static Node node(Node[] live, Random random) {
        Node n = new Node();
        Node other = live[random.nextInt(live.length)];
        if (other != null) {
            n.left = other.left == null ? other : null;
        }
        n.data = new byte[100];
        return n;
    }

    /** The user and system time of all threads, from /proc/self/stat with 100 ticks for each second. */
    static long cpuMs() throws Exception {
        String stat = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("/proc/self/stat")));
        String[] fields = stat.substring(stat.lastIndexOf(')') + 2).split(" ");
        return (Long.parseLong(fields[11]) + Long.parseLong(fields[12])) * 10;
    }
}
