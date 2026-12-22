import java.util.Random;

/** Prints checksums of float results from native code and compiled code, to compare builds and CPU types. Argument: passes. */
public class FloatTest {
    static long sum;

    static void add(double value) { sum = sum * 31 + Double.doubleToLongBits(value); }
    static void add(float value) { sum = sum * 31 + Float.floatToIntBits(value); }

    static void report(String name, long start, int n) {
        System.out.printf("%-12s checksum %016x%n", name, sum);
        System.err.printf("time %-12s %.0f ns per pass%n", name, (double) (System.nanoTime() - start) / n);
        sum = 0;
    }

    public static void main(String[] args) {
        int n = args.length > 0 ? Integer.parseInt(args[0]) : 20000;
        double[] special = {0.0, -0.0, 1, -1, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.MIN_VALUE, Double.MAX_VALUE, 1e-310, 2147483648.5, -9.3e18};
        double[] values = new double[1024];
        Random random = new Random(1);
        for (int i = 0; i < values.length; i++) values[i] = i < special.length ? special[i] : (random.nextDouble() - 0.5) * Math.scalb(1.0, random.nextInt(80) - 40);
        long start = System.nanoTime();
        for (int i = 0; i < n; i++) {
            double x = values[i & 1023];
            add(StrictMath.sin(x)); add(StrictMath.exp(x)); add(StrictMath.log(x)); add(StrictMath.pow(Math.abs(x), 0.7)); add(StrictMath.atan2(x, 3)); add(StrictMath.cbrt(x));
        }
        report("StrictMath", start, n);
        start = System.nanoTime();
        for (int i = 0; i < n; i++) {
            double x = values[i & 1023], y = values[(i * 7 + 3) & 1023];
            add(x + y); add(x * y); add(x - y); add(x / y); add(x % y); add((float) x / (float) y); add((float) x % (float) y); add(Math.sqrt(x));
            sum = sum * 31 + (long) x + (int) y + (long) (float) x + (int) (float) y; add((double) (sum >> 7)); add((float) sum);
            add(Math.floor(x)); add(Math.ceil(x)); add(Math.rint(x)); sum += Math.round(x) + Math.round((float) y) + Double.compare(x, y) + (x < y ? 1 : 2) + (x > y ? 4 : 8);
        }
        report("arithmetic", start, n);
        start = System.nanoTime();
        for (int i = 0; i < n / 10; i++) {
            double x = values[i & 1023];
            add(Double.parseDouble(Double.toString(x))); add(Float.parseFloat(Float.toString((float) x)));
            sum = sum * 31 + String.format("%.3f %e", x, x).hashCode();
        }
        report("text", start, n / 10);
    }
}
