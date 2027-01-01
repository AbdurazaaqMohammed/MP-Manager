package io.github.abdurazaaqmohammed.domain.crypto;

import java.security.MessageDigest;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public final class CryptoCiphers {

    private CryptoCiphers() {}

    /** Moved from FileCryptoEngine.java:568-581 (SB.md row 13). */
    public static byte[] des(byte[] data, byte[] key, byte[] iv, boolean encrypt, boolean cbc) throws Exception {
        byte[] k = normalize(key, 8, 8, 8);
        Cipher cipher;
        if (cbc) {
            cipher = Cipher.getInstance("DES/CBC/PKCS5Padding");
            cipher.init(encrypt ? Cipher.ENCRYPT_MODE : Cipher.DECRYPT_MODE,
                    new SecretKeySpec(k, "DES"), new IvParameterSpec(normalize(iv, 8)));
        } else {
            cipher = Cipher.getInstance("DES/ECB/PKCS5Padding");
            cipher.init(encrypt ? Cipher.ENCRYPT_MODE : Cipher.DECRYPT_MODE,
                    new SecretKeySpec(k, "DES"));
        }
        return cipher.doFinal(data);
    }

    /** Moved from FileCryptoEngine.java:583-596 (SB.md row 14). */
    public static byte[] desede(byte[] data, byte[] key, byte[] iv, boolean encrypt, boolean cbc) throws Exception {
        byte[] k = normalize(key, 24, 24, 24);
        Cipher cipher;
        if (cbc) {
            cipher = Cipher.getInstance("DESede/CBC/PKCS5Padding");
            cipher.init(encrypt ? Cipher.ENCRYPT_MODE : Cipher.DECRYPT_MODE,
                    new SecretKeySpec(k, "DESede"), new IvParameterSpec(normalize(iv, 8)));
        } else {
            cipher = Cipher.getInstance("DESede/ECB/PKCS5Padding");
            cipher.init(encrypt ? Cipher.ENCRYPT_MODE : Cipher.DECRYPT_MODE,
                    new SecretKeySpec(k, "DESede"));
        }
        return cipher.doFinal(data);
    }

    /** Moved from FileCryptoEngine.java:598-608 (SB.md row 15). */
    public static byte[] normalize(byte[] key, int... lengths) {
        int len = lengths[0];
        if (key != null) {
            for (int l : lengths) if (key.length == l) return key;
            for (int l : lengths) if (key.length <= l) { len = l; break; }
            if (key.length > lengths[lengths.length - 1]) len = lengths[lengths.length - 1];
        }
        byte[] out = new byte[len];
        if (key != null) System.arraycopy(key, 0, out, 0, Math.min(key.length, len));
        return out;
    }

    /** Moved from FileCryptoEngine.java:741-750 (SB.md row 19). */
    public static String sha256(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            StringBuilder sb = new StringBuilder();
            for (byte b : md.digest(data)) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    /** Moved from FileCryptoEngine.java:520-525 (SB.md row 9). */
    public static byte[] xor(byte[] data, byte[] key) {
        if (data == null || key == null || key.length == 0) return data;
        byte[] out = new byte[data.length];
        for (int i = 0; i < data.length; i++) out[i] = (byte) (data[i] ^ key[i % key.length]);
        return out;
    }

    /** Moved from FileCryptoEngine.java:527-545 (SB.md row 10). */
    public static byte[] rc4(byte[] data, byte[] key) {
        if (data == null || key == null || key.length == 0) return data;
        int[] s = new int[256];
        for (int i = 0; i < 256; i++) s[i] = i;
        int j = 0;
        for (int i = 0; i < 256; i++) {
            j = (j + s[i] + (key[i % key.length] & 0xFF)) & 0xFF;
            int t = s[i]; s[i] = s[j]; s[j] = t;
        }
        int i = 0; j = 0;
        byte[] out = new byte[data.length];
        for (int k = 0; k < data.length; k++) {
            i = (i + 1) & 0xFF;
            j = (j + s[i]) & 0xFF;
            int t = s[i]; s[i] = s[j]; s[j] = t;
            out[k] = (byte) (data[k] ^ s[(s[i] + s[j]) & 0xFF]);
        }
        return out;
    }

    /** Moved from FileCryptoEngine.java:547-560 (SB.md row 11). */
    public static byte[] aes(byte[] data, byte[] key, byte[] iv, boolean encrypt, boolean cbc) throws Exception {
        byte[] k = normalize(key, 16, 24, 32);
        Cipher cipher;
        if (cbc) {
            cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
            cipher.init(encrypt ? Cipher.ENCRYPT_MODE : Cipher.DECRYPT_MODE,
                    new SecretKeySpec(k, "AES"), new IvParameterSpec(normalize(iv, 16)));
        } else {
            cipher = Cipher.getInstance("AES/ECB/PKCS5Padding");
            cipher.init(encrypt ? Cipher.ENCRYPT_MODE : Cipher.DECRYPT_MODE,
                    new SecretKeySpec(k, "AES"));
        }
        return cipher.doFinal(data);
    }

    /** Moved from FileCryptoEngine.java:562-569 (SB.md row 12). */
    public static byte[] aesGcm(byte[] data, byte[] key, byte[] iv) throws Exception {
        byte[] k = normalize(key, 16, 24, 32);
        byte[] nonce = normalize(iv, 12);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(k, "AES"),
                new GCMParameterSpec(128, nonce));
        return cipher.doFinal(data);
    }
}