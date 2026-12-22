package org.bouncycastle.crypto.modes;

/**
 * AES-CBC of the BoringSSL in libjavacrypto, for runs of blocks.
 */
final class NativeAesCbc
{
    // The native call sets up the key each time, so a shorter run is faster in Java.
    static final int MIN_BLOCKS = 4;

    static final boolean AVAILABLE = load();

    private NativeAesCbc()
    {
    }

    private static boolean load()
    {
        try
        {
            System.loadLibrary("javacrypto");
            return process(true, new byte[16], new byte[16], new byte[16], 0, new byte[16], 0, 16);
        }
        catch (UnsatisfiedLinkError e)
        {
            return false;
        }
    }

    /**
     * Process length bytes and store the next chaining value in iv. The caller checks the ranges.
     *
     * @return false if BoringSSL refuses the key. The arrays are then unchanged.
     */
    static native boolean process(boolean encrypt, byte[] key, byte[] iv, byte[] in, int inOff,
        byte[] out, int outOff, int length);
}
