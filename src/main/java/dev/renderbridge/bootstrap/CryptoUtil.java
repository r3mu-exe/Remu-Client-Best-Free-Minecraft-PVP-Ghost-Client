package dev.renderbridge.bootstrap;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;

public final class CryptoUtil {
    private static final int IV_LENGTH = 12;
    private static final int TAG_BITS = 128;

    private CryptoUtil() {}

    public static byte[] deriveKey(String token, String hwid) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        return md.digest((token + "|" + hwid).getBytes(StandardCharsets.UTF_8));
    }

    public static byte[] encrypt(byte[] key, byte[] plaintext) throws Exception {
        byte[] iv = new byte[IV_LENGTH];
        new SecureRandom().nextBytes(iv);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(TAG_BITS, iv));
        byte[] ciphertext = cipher.doFinal(plaintext);
        byte[] out = new byte[IV_LENGTH + ciphertext.length];
        System.arraycopy(iv, 0, out, 0, IV_LENGTH);
        System.arraycopy(ciphertext, 0, out, IV_LENGTH, ciphertext.length);
        return out;
    }

    public static byte[] decrypt(byte[] key, byte[] data) throws Exception {
        if (data.length < IV_LENGTH + 16) {
            throw new IllegalArgumentException("Encrypted core is too short");
        }
        byte[] iv = new byte[IV_LENGTH];
        System.arraycopy(data, 0, iv, 0, IV_LENGTH);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(TAG_BITS, iv));
        return cipher.doFinal(data, IV_LENGTH, data.length - IV_LENGTH);
    }
}
