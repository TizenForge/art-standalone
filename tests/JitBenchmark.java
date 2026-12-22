import java.util.concurrent.atomic.AtomicLong;

/** Measures JIT code for int division, volatile long fields, and rounding. Prints a checksum to compare builds. */
public class JitBenchmark {
    static volatile long shared;
    static final AtomicLong counter = new AtomicLong();

    interface Work { long run(int n); }

    static long divide(int n) {
        long sum = 0;
        for (int i = 1; i <= n; i++) sum += (0x7fffffff - i) / (i & 0x3ff | 1) + (-i) % (i & 0xff | 1);
        return sum + Integer.MIN_VALUE / divisor(-1) + Integer.MIN_VALUE % divisor(-1);
    }

    static int divisor(int value) { return value; }

    static long volatileLong(int n) {
        long sum = 0;
        for (int i = 0; i < n; i++) { shared = sum ^ 0x100000001L * i; sum += shared; }
        return sum;
    }

    static long atomicLong(int n) {
        counter.set(0);
        for (int i = 0; i < n; i++) counter.addAndGet(0x100000001L + counter.get() % 3);
        return counter.get();
    }

    static long rounding(int n) {
        long sum = 0;
        for (int i = 0; i < n; i++) {
            double value = (i - n / 2) * 0.37;
            sum += (long) Math.floor(value) + 3 * (long) Math.ceil(value) + 5 * (long) Math.rint(value) + 7 * Math.round((float) value);
        }
        return sum + Math.round(Float.NaN) + Math.round(1e20f) + Math.round(-0.5f) + Math.round(2.5f);
    }

    static void measure(String name, Work work, int n) {
        for (int i = 0; i < 2000; i++) work.run(100);
        long checksum = 0, best = Long.MAX_VALUE;
        for (int i = 0; i < 10; i++) {
            long start = System.nanoTime();
            checksum = work.run(n);
            best = Math.min(best, System.nanoTime() - start);
        }
        System.out.printf("%-12s %8.2f ns per pass, checksum %d%n", name, (double) best / n, checksum);
    }

    public static void main(String[] args) {
        int n = args.length > 0 ? Integer.parseInt(args[0]) : 1000000;
        measure("divide", JitBenchmark::divide, n);
        measure("volatileLong", JitBenchmark::volatileLong, n);
        measure("atomicLong", JitBenchmark::atomicLong, n);
        measure("rounding", JitBenchmark::rounding, n);
        try {
            System.out.println(1 / divisor(0));
        } catch (ArithmeticException expected) {
            System.out.println("divide by zero: " + expected.getMessage());
        }
    }
}
