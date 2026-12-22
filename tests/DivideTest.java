import java.util.Random;

/** Compares int and long division with a reference that uses only shifts and subtractions. */
public class DivideTest {
    static final long[] EDGES = {0, 1, 2, 3, 7, 10, 1000, 0xffff, 0x10000, 0x10001, 1000000, 0x7fffffffL, 0x80000000L, 0x80000001L, 0xffffffffL,
        0x100000000L, 0x100000001L, 0x1ffffffffL, 1000000000000L, 0x7fffffff00000000L, 0x7fffffffffffffffL, Long.MIN_VALUE, Long.MIN_VALUE + 1};
    static long count;

    static void fail(String text) { throw new AssertionError(text); }

    static void checkLong(long n, long d) {
        count++;
        if (d == 0) {
            try { fail("no exception, quotient " + n / d); } catch (ArithmeticException expected) { }
            try { fail("no exception, remainder " + n % d); } catch (ArithmeticException expected) { }
            return;
        }
        long a = Math.abs(n), b = Math.abs(d), q = 0, r = 0;
        for (int i = 63; i >= 0; i--) {
            boolean carry = r < 0;
            r = r << 1 | a >>> i & 1;
            if (carry || r + Long.MIN_VALUE >= b + Long.MIN_VALUE) { r -= b; q |= 1L << i; }
        }
        if ((n ^ d) < 0) q = -q;
        if (n < 0) r = -r;
        if (n / d != q || n % d != r) fail(n + " / " + d + " gives " + n / d + " and " + n % d + ", expected " + q + " and " + r);
    }

    static void checkInt(int n, int d) {
        count++;
        if (d == 0) {
            try { fail("no exception, quotient " + n / d); } catch (ArithmeticException expected) { }
            try { fail("no exception, remainder " + n % d); } catch (ArithmeticException expected) { }
            return;
        }
        long a = Math.abs((long) n), b = Math.abs((long) d), q = 0, r = 0;
        for (int i = 31; i >= 0; i--) {
            r = r << 1 | a >>> i & 1;
            if (r >= b) { r -= b; q |= 1L << i; }
        }
        if ((n ^ d) < 0) q = -q;
        if (n < 0) r = -r;
        if (n / d != (int) q || n % d != (int) r) fail(n + " / " + d + " gives " + n / d + " and " + n % d + ", expected " + (int) q + " and " + (int) r);
    }

    public static void main(String[] args) {
        int rounds = args.length > 0 ? Integer.parseInt(args[0]) : 200000;
        for (long x : EDGES) for (long y : EDGES) for (int i = 0; i < 4; i++) {
            long n = (i & 1) == 0 ? x : -x, d = (i & 2) == 0 ? y : -y;
            checkLong(n, d);
            checkInt((int) n, (int) d);
        }
        Random random = new Random(1);
        for (int i = 0; i < rounds; i++) {
            long n = random.nextLong() >> random.nextInt(64), d = random.nextLong() >> random.nextInt(64);
            checkLong(n, d);
            checkLong(n / (d | 1) * d + random.nextInt(3) - 1, d);
            checkInt((int) n, (int) d);
        }
        System.out.println("PASS " + count + " divisions");
    }
}
