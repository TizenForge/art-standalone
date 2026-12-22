import java.util.Random;

/** Compares conversions from double and float to long with a reference that uses the bits of the value. */
public class LongConversionTest {
    static long count;

    static long reference(double value) {
        if (value != value) return 0;
        long bits = Double.doubleToRawLongBits(value);
        int exponent = (int) (bits >>> 52 & 0x7ff) - 1075;
        long mantissa = bits & 0xfffffffffffffL | 1L << 52;
        if (exponent < -52) return 0;
        if (exponent > 10) return bits < 0 ? Long.MIN_VALUE : Long.MAX_VALUE;
        long result = exponent < 0 ? mantissa >>> -exponent : mantissa << exponent;
        return bits < 0 ? -result : result;
    }

    static void check(double d, float f) {
        count++;
        if ((long) d != reference(d)) throw new AssertionError(d + " gives " + (long) d + ", expected " + reference(d));
        if ((long) f != reference(f)) throw new AssertionError(f + "f gives " + (long) f + ", expected " + reference(f));
    }

    public static void main(String[] args) {
        int rounds = args.length > 0 ? Integer.parseInt(args[0]) : 300000;
        double[] special = {0, -0.0, Double.MIN_VALUE, Double.MAX_VALUE, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY};
        for (double v : special) { check(v, (float) v); check(-v, (float) -v); }
        for (int e = -3; e < 70; e++) for (int i = -2; i <= 2; i++) {
            long bits = Double.doubleToRawLongBits(Math.pow(2, e)) + i;
            int bits32 = Float.floatToRawIntBits((float) Math.pow(2, e)) + i;
            check(Double.longBitsToDouble(bits), Float.intBitsToFloat(bits32));
            check(-Double.longBitsToDouble(bits), -Float.intBitsToFloat(bits32));
        }
        Random random = new Random(1);
        for (int i = 0; i < rounds; i++) {
            check(Double.longBitsToDouble(random.nextLong()), Float.intBitsToFloat(random.nextInt()));
            double scaled = (random.nextDouble() - 0.5) * Math.pow(2, random.nextInt(67));
            check(scaled, (float) scaled);
        }
        System.out.println("PASS " + count + " conversions");
    }
}
