import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Random;
import javax.crypto.Cipher;
import javax.crypto.ShortBufferException;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Compares long runs of the AES-CBC of BouncyCastle with an independent chain of AES-ECB blocks. */
public class AesCbcTest {
    static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    static byte[] reference(byte[] key, byte[] iv, byte[] padded) throws Exception {
        Cipher ecb = Cipher.getInstance("AES/ECB/NoPadding");
        ecb.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"));
        byte[] out = new byte[padded.length];
        byte[] chain = iv.clone();
        for (int i = 0; i < padded.length; i += 16) {
            for (int j = 0; j < 16; j++) chain[j] ^= padded[i + j];
            chain = ecb.doFinal(chain);
            System.arraycopy(chain, 0, out, i, 16);
        }
        return out;
    }

    static byte[] pad(byte[] data) {
        int count = 16 - data.length % 16;
        byte[] out = Arrays.copyOf(data, data.length + count);
        Arrays.fill(out, data.length, out.length, (byte) count);
        return out;
    }

    /** Sends data in pieces of random length from a shifted array to a shifted array. */
    static byte[] pieces(Cipher c, byte[] data, Random r, int limit) throws Exception {
        byte[] out = new byte[c.getOutputSize(data.length) + 3];
        int done = 3;
        int pos = 0;
        while (pos < data.length) {
            int count = Math.min(data.length - pos, 1 + r.nextInt(limit));
            byte[] in = new byte[count + 5];
            System.arraycopy(data, pos, in, 5, count);
            done += c.update(in, 5, count, out, done);
            pos += count;
        }
        done += c.doFinal(out, done);
        return Arrays.copyOfRange(out, 3, done);
    }

    public static void main(String[] args) throws Exception {
        // Without the native code, the Java code of BouncyCastle gives the same results.
        Field available = Class.forName("com.android.org.bouncycastle.crypto.modes.NativeAesCbc")
                .getDeclaredField("AVAILABLE");
        available.setAccessible(true);
        check(available.getBoolean(null), "the native code is not available");

        Random r = new Random(7);
        for (int keySize = 16; keySize <= 32; keySize += 8) {
            for (int round = 0; round < 60; round++) {
                byte[] key = new byte[keySize];
                byte[] iv = new byte[16];
                byte[] data = new byte[round < 40 ? r.nextInt(400) : r.nextInt(20000)];
                r.nextBytes(key);
                r.nextBytes(iv);
                r.nextBytes(data);
                SecretKeySpec k = new SecretKeySpec(key, "AES");
                IvParameterSpec v = new IvParameterSpec(iv);
                byte[] expected = reference(key, iv, pad(data));

                Cipher c = Cipher.getInstance("AES/CBC/PKCS7Padding", "BC");
                c.init(Cipher.ENCRYPT_MODE, k, v);
                check(Arrays.equals(expected, c.doFinal(data)), "encrypt " + data.length);
                check(Arrays.equals(expected, pieces(c, data, r, 900)), "encrypt pieces");
                c.init(Cipher.DECRYPT_MODE, k, v);
                check(Arrays.equals(data, c.doFinal(expected)), "decrypt " + data.length);
                check(Arrays.equals(data, pieces(c, expected, r, 900)), "decrypt pieces");

                c = Cipher.getInstance("AES/CBC/NoPadding", "BC");
                c.init(Cipher.DECRYPT_MODE, k, v);
                check(Arrays.equals(pad(data), pieces(c, expected, r, 9000)), "no padding");
                byte[] same = expected.clone();
                check(c.doFinal(same, 0, same.length, same, 0) == same.length, "in place size");
                check(Arrays.equals(pad(data), same), "in place decrypt");
                c.init(Cipher.ENCRYPT_MODE, k, v);
                c.doFinal(same, 0, same.length, same, 0);
                check(Arrays.equals(expected, same), "in place encrypt");
            }
        }
        System.out.println("PASS data");

        Cipher c = Cipher.getInstance("AES/CBC/NoPadding", "BC");
        c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(new byte[16], "AES"),
                new IvParameterSpec(new byte[16]));
        try {
            c.update(new byte[1024], 0, 1024, new byte[1000], 0);
            check(false, "a short buffer must fail");
        } catch (ShortBufferException expected) {
        }
        System.out.println("PASS bounds");
    }
}
