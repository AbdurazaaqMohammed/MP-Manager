package io.github.abdurazaaqmohammed.feature.files;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Locale;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Password based file container used by the Tools sheet.
 *
 * <p>Layout: {@code "MPE1"} magic, version byte, PBKDF2 iteration count,
 * 16-byte salt, 12-byte GCM IV, then the AES-256/GCM ciphertext and tag.
 * PBKDF2-HMAC-SHA1 is deliberate: it is the strongest KDF available from
 * API 23 without pulling in a crypto provider.
 */
public final class FileEncryptionTool {

    public static final String EXTENSION = ".mpe";

    private static final byte[] MAGIC = "MPE1".getBytes(StandardCharsets.US_ASCII);
    private static final int VERSION = 1;
    private static final int ITERATIONS = 210_000;
    private static final int SALT_BYTES = 16;
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final int KEY_BITS = 256;
    private static final int BUFFER = 64 * 1024;

    private FileEncryptionTool() {
    }

    public static boolean looksEncrypted(File file) {
        return file != null && file.isFile()
                && file.getName().toLowerCase(Locale.ROOT).endsWith(EXTENSION);
    }

    /** {@code report.pdf} becomes {@code report.pdf.mpe}. */
    public static File defaultEncryptedFile(File source) {
        return new File(source.getParentFile(), source.getName() + EXTENSION);
    }

    /** {@code report.pdf.mpe} becomes {@code report.pdf}. */
    public static File defaultDecryptedFile(File source) {
        String name = source.getName();
        if (!name.toLowerCase(Locale.ROOT).endsWith(EXTENSION)) {
            return new File(source.getParentFile(), name + ".decrypted");
        }
        return new File(source.getParentFile(), name.substring(0, name.length() - EXTENSION.length()));
    }

    public static void encrypt(File source, File target, char[] password) throws IOException {
        if (source == null || !source.isFile()) throw new IOException("Source file is missing");
        if (target == null) throw new IOException("No target file");
        if (password == null || password.length == 0) throw new IOException("Empty password");
        SecureRandom random = new SecureRandom();
        byte[] salt = new byte[SALT_BYTES];
        byte[] iv = new byte[IV_BYTES];
        random.nextBytes(salt);
        random.nextBytes(iv);
        SecretKeySpec key = derive(password, salt, ITERATIONS);
        File staged = stagedFile(target);
        boolean ok = false;
        try (DataOutputStream out = new DataOutputStream(
                new BufferedOutputStream(new FileOutputStream(staged)))) {
            out.write(MAGIC);
            out.writeByte(VERSION);
            out.writeInt(ITERATIONS);
            out.write(salt);
            out.write(iv);
            Cipher cipher = cipher(Cipher.ENCRYPT_MODE, key, iv);
            try (BufferedInputStream in = new BufferedInputStream(new FileInputStream(source))) {
                byte[] buffer = new byte[BUFFER];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    byte[] chunk = cipher.update(buffer, 0, read);
                    if (chunk != null && chunk.length > 0) out.write(chunk);
                }
                byte[] tail = cipher.doFinal();
                if (tail != null && tail.length > 0) out.write(tail);
            } catch (GeneralSecurityException e) {
                throw new IOException("Could not encrypt: " + e.getMessage(), e);
            }
            ok = true;
        } finally {
            if (!ok) staged.delete();
        }
        commit(staged, target);
    }

    public static void decrypt(File source, File target, char[] password) throws IOException {
        if (source == null || !source.isFile()) throw new IOException("Source file is missing");
        if (target == null) throw new IOException("No target file");
        if (password == null || password.length == 0) throw new IOException("Empty password");
        File staged = stagedFile(target);
        boolean ok = false;
        try (DataInputStream in = new DataInputStream(
                new BufferedInputStream(new FileInputStream(source)))) {
            byte[] magic = new byte[MAGIC.length];
            in.readFully(magic);
            if (!Arrays.equals(MAGIC, magic)) throw new IOException("Not an encrypted file");
            int version = in.readUnsignedByte();
            if (version != VERSION) throw new IOException("Unsupported format version " + version);
            int iterations = in.readInt();
            if (iterations < 10_000 || iterations > 1_000_000) {
                throw new IOException("Invalid KDF parameters");
            }
            byte[] salt = new byte[SALT_BYTES];
            byte[] iv = new byte[IV_BYTES];
            in.readFully(salt);
            in.readFully(iv);
            SecretKeySpec key = derive(password, salt, iterations);
            Cipher cipher = cipher(Cipher.DECRYPT_MODE, key, iv);
            try (BufferedOutputStream out = new BufferedOutputStream(new FileOutputStream(staged))) {
                byte[] buffer = new byte[BUFFER];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    byte[] chunk = cipher.update(buffer, 0, read);
                    if (chunk != null && chunk.length > 0) out.write(chunk);
                }
                byte[] tail = cipher.doFinal();
                if (tail != null && tail.length > 0) out.write(tail);
            } catch (AEADBadTagException e) {
                throw new IOException("Wrong password or damaged file", e);
            } catch (GeneralSecurityException e) {
                throw new IOException("Could not decrypt: " + e.getMessage(), e);
            }
            ok = true;
        } finally {
            if (!ok) staged.delete();
        }
        commit(staged, target);
    }

    /** Unique sibling name so a tool run never silently replaces another file. */
    public static File uniqueTarget(File wanted) {
        if (wanted == null || !wanted.exists()) return wanted;
        String name = wanted.getName();
        String base = name;
        String ext = "";
        int dot = name.lastIndexOf('.');
        if (dot > 0) {
            base = name.substring(0, dot);
            ext = name.substring(dot);
        }
        for (int i = 2; i < 10_000; i++) {
            File candidate = new File(wanted.getParentFile(), base + " (" + i + ")" + ext);
            if (!candidate.exists()) return candidate;
        }
        return wanted;
    }

    private static SecretKeySpec derive(char[] password, byte[] salt, int iterations) throws IOException {
        try {
            PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, KEY_BITS);
            try {
                byte[] key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1")
                        .generateSecret(spec).getEncoded();
                try {
                    return new SecretKeySpec(key, "AES");
                } finally {
                    Arrays.fill(key, (byte) 0);
                }
            } finally {
                spec.clearPassword();
            }
        } catch (GeneralSecurityException e) {
            throw new IOException("Key derivation failed", e);
        }
    }

    private static Cipher cipher(int mode, SecretKeySpec key, byte[] iv) throws IOException {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode, key, new GCMParameterSpec(TAG_BITS, iv));
            return cipher;
        } catch (GeneralSecurityException e) {
            throw new IOException("AES-GCM unavailable", e);
        }
    }

    private static File stagedFile(File target) {
        File parent = target.getAbsoluteFile().getParentFile();
        if (parent == null) parent = new File(".");
        if (!parent.exists()) parent.mkdirs();
        return new File(parent, "." + target.getName() + ".part");
    }

    private static void commit(File staged, File target) throws IOException {
        File parent = target.getAbsoluteFile().getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        if (target.exists() && !target.delete()) {
            staged.delete();
            throw new IOException("Target is in use: " + target.getName());
        }
        if (!staged.renameTo(target)) {
            staged.delete();
            throw new IOException("Could not write " + target.getName());
        }
    }
}
