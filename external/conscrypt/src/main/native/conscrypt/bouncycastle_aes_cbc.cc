#include <jni.h>
#include <openssl/aes.h>
#include <openssl/mem.h>

// The build renames the Java package org.bouncycastle to com.android.org.bouncycastle.
extern "C" JNIEXPORT jboolean JNICALL
Java_com_android_org_bouncycastle_crypto_modes_NativeAesCbc_process(
        JNIEnv* env, jclass, jboolean encrypt, jbyteArray key, jbyteArray iv, jbyteArray in,
        jint inOff, jbyteArray out, jint outOff, jint length) {
    uint8_t keyBytes[32];
    uint8_t ivBytes[AES_BLOCK_SIZE];
    uint8_t block[4096];
    AES_KEY aes;
    jsize keyLength = env->GetArrayLength(key);

    if (keyLength > static_cast<jsize>(sizeof(keyBytes))) {
        return JNI_FALSE;
    }
    env->GetByteArrayRegion(iv, 0, sizeof(ivBytes), reinterpret_cast<jbyte*>(ivBytes));
    if (env->ExceptionCheck()) {
        return JNI_FALSE;
    }
    env->GetByteArrayRegion(key, 0, keyLength, reinterpret_cast<jbyte*>(keyBytes));
    int refused = encrypt ? AES_set_encrypt_key(keyBytes, keyLength * 8, &aes)
                          : AES_set_decrypt_key(keyBytes, keyLength * 8, &aes);
    OPENSSL_cleanse(keyBytes, sizeof(keyBytes));
    if (refused != 0) {
        return JNI_FALSE;
    }

    while (length > 0) {
        jint count = length < static_cast<jint>(sizeof(block)) ? length
                                                               : static_cast<jint>(sizeof(block));
        env->GetByteArrayRegion(in, inOff, count, reinterpret_cast<jbyte*>(block));
        if (env->ExceptionCheck()) {
            break;
        }
        AES_cbc_encrypt(block, block, count, &aes, ivBytes, encrypt ? AES_ENCRYPT : AES_DECRYPT);
        env->SetByteArrayRegion(out, outOff, count, reinterpret_cast<const jbyte*>(block));
        if (env->ExceptionCheck()) {
            break;
        }
        inOff += count;
        outOff += count;
        length -= count;
    }
    if (!env->ExceptionCheck()) {
        env->SetByteArrayRegion(iv, 0, sizeof(ivBytes), reinterpret_cast<const jbyte*>(ivBytes));
    }
    OPENSSL_cleanse(&aes, sizeof(aes));
    OPENSSL_cleanse(block, sizeof(block));
    return JNI_TRUE;
}
