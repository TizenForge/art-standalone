import java.security.SecureRandom;
import java.util.Arrays;

/** Makes sure that a seed of the caller never makes the random data predictable. */
public class SecureRandomTest {
    static byte[] next(SecureRandom random) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return bytes;
    }

    static SecureRandom seeded(SecureRandom random) {
        random.setSeed(1234);
        return random;
    }

    static void check(String name, byte[] a, byte[] b) {
        if (Arrays.equals(a, b) || Arrays.equals(a, new byte[a.length])) throw new AssertionError(name + ": predictable data");
        System.out.println("PASS " + name);
    }

    public static void main(String[] args) throws Exception {
        SecureRandom random = new SecureRandom();
        System.out.println(random.getAlgorithm() + " " + random.getProvider());
        check("default", next(random), next(new SecureRandom()));
        check("setSeed", next(seeded(new SecureRandom())), next(seeded(new SecureRandom())));
        check("seed in constructor", next(new SecureRandom(new byte[] {1})), next(new SecureRandom(new byte[] {1})));
        check("SHA1PRNG", next(seeded(SecureRandom.getInstance("SHA1PRNG"))), next(seeded(SecureRandom.getInstance("SHA1PRNG"))));
        check("strong", next(seeded(SecureRandom.getInstanceStrong())), next(seeded(SecureRandom.getInstanceStrong())));
        check("generateSeed", random.generateSeed(20), random.generateSeed(20));

        random.nextBytes(new byte[0]);
        byte[] big = new byte[3 << 20];
        random.nextBytes(big);
        int[] counts = new int[256];
        for (byte b : big) counts[b & 255]++;
        for (int count : counts) if (Math.abs(count - 12288) > 1200) throw new AssertionError("uneven data: " + count);
        if (Arrays.equals(Arrays.copyOfRange(big, big.length - 64, big.length), new byte[64])) throw new AssertionError("short read");
        System.out.println("PASS large array");
    }
}
