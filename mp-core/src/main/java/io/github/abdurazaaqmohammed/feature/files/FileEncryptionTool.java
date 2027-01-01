package io.github.abdurazaaqmohammed.feature.files;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;

import io.github.abdurazaaqmohammed.util.io.FileUtils;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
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
    /** Version 1 buffered the whole ciphertext in one GCM stream; version 2
     *  encrypts fixed-size chunks so memory stays flat for any file size. */
    private static final int VERSION = 2;
    private static final int LEGACY_VERSION = 1;
    private static final int ITERATIONS = 210_000;
    private static final int SALT_BYTES = 16;
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final int KEY_BITS = 256;
    private static final int BUFFER = 64 * 1024;
    /** Plaintext bytes per GCM chunk; ciphertext grows by the 16-byte tag. */
    private static final int CHUNK_BYTES = 1 << 20;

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
        long length = source.length();
        byte[] header = headerBytes(ITERATIONS, salt, iv, length);
        File staged = stagedFile(target);
        boolean ok = false;
        try (DataOutputStream out = new DataOutputStream(
                new BufferedOutputStream(new FileOutputStream(staged)));
             BufferedInputStream in = new BufferedInputStream(new FileInputStream(source))) {
            out.write(header);
            long index = 0;
            long remaining = length;
            while (remaining > 0) {
                int chunkLength = (int) Math.min(CHUNK_BYTES, remaining);
                byte[] plain = new byte[chunkLength];
                readFully(in, plain, chunkLength);
                byte[] sealed = sealChunk(key, iv, header, index, plain);
                out.write(sealed);
                remaining -= chunkLength;
                index++;
            }
            ok = true;
        } catch (GeneralSecurityException e) {
            throw new IOException("Could not encrypt: " + e.getMessage(), e);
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
            if (version != LEGACY_VERSION && version != VERSION) {
                throw new IOException("Unsupported format version " + version);
            }
            int iterations = in.readInt();
            if (iterations < 10_000 || iterations > 1_000_000) {
                throw new IOException("Invalid KDF parameters");
            }
            byte[] salt = new byte[SALT_BYTES];
            byte[] iv = new byte[IV_BYTES];
            in.readFully(salt);
            in.readFully(iv);
            SecretKeySpec key = derive(password, salt, iterations);
            try (BufferedOutputStream out = new BufferedOutputStream(new FileOutputStream(staged))) {
                if (version == LEGACY_VERSION) {
                    decryptLegacy(in, out, key, iv);
                } else {
                    long length = in.readLong();
                    if (length < 0) throw new IOException("Invalid payload length");
                    byte[] header = headerBytes(iterations, salt, iv, length);
                    decryptChunks(in, out, key, iv, header, length);
                }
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

    /** Version 1 payload: one GCM stream, kept so old containers still open. */
    private static void decryptLegacy(DataInputStream in, BufferedOutputStream out,
                                      SecretKeySpec key, byte[] iv)
            throws IOException, GeneralSecurityException {
        Cipher cipher = cipher(Cipher.DECRYPT_MODE, key, iv);
        byte[] buffer = new byte[BUFFER];
        int read;
        while ((read = in.read(buffer)) != -1) {
            byte[] chunk = cipher.update(buffer, 0, read);
            if (chunk != null && chunk.length > 0) out.write(chunk);
        }
        byte[] tail = cipher.doFinal();
        if (tail != null && tail.length > 0) out.write(tail);
    }

    private static void decryptChunks(DataInputStream in, BufferedOutputStream out,
                                      SecretKeySpec key, byte[] iv, byte[] header, long length)
            throws IOException, GeneralSecurityException {
        long index = 0;
        long remaining = length;
        while (remaining > 0) {
            int chunkLength = (int) Math.min(CHUNK_BYTES, remaining);
            byte[] sealed = new byte[chunkLength + TAG_BITS / 8];
            in.readFully(sealed);
            byte[] plain = openChunk(key, iv, header, index, sealed);
            out.write(plain);
            remaining -= chunkLength;
            index++;
        }
    }

    private static byte[] headerBytes(int iterations, byte[] salt, byte[] iv, long length)
            throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(buffer)) {
            out.write(MAGIC);
            out.writeByte(VERSION);
            out.writeInt(iterations);
            out.write(salt);
            out.write(iv);
            out.writeLong(length);
        }
        return buffer.toByteArray();
    }

    private static byte[] sealChunk(SecretKeySpec key, byte[] iv, byte[] header,
                                    long index, byte[] plain)
            throws GeneralSecurityException, IOException {
        Cipher cipher = chunkCipher(Cipher.ENCRYPT_MODE, key, iv, header, index);
        return cipher.doFinal(plain);
    }

    private static byte[] openChunk(SecretKeySpec key, byte[] iv, byte[] header,
                                    long index, byte[] sealed)
            throws GeneralSecurityException, IOException {
        Cipher cipher = chunkCipher(Cipher.DECRYPT_MODE, key, iv, header, index);
        return cipher.doFinal(sealed);
    }

    private static Cipher chunkCipher(int mode, SecretKeySpec key, byte[] iv,
                                      byte[] header, long index)
            throws GeneralSecurityException, IOException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, key, new GCMParameterSpec(TAG_BITS, nonceFor(iv, index)));
        // Binding the header and the chunk number stops chunk reordering and
        // cross-file splicing from decrypting into valid plaintext.
        cipher.updateAAD(header);
        cipher.updateAAD(ByteBuffer.allocate(8).putLong(index).array());
        return cipher;
    }

    /** Base IV with the chunk counter XORed into its tail. */
    private static byte[] nonceFor(byte[] baseIv, long index) {
        byte[] nonce = baseIv.clone();
        for (int i = 0; i < 8; i++) {
            nonce[nonce.length - 1 - i] ^= (byte) (index >>> (8 * i));
        }
        return nonce;
    }

    private static void readFully(InputStream in, byte[] buffer, int length) throws IOException {
        int offset = 0;
        while (offset < length) {
            int read = in.read(buffer, offset, length - offset);
            if (read < 0) throw new IOException("Source changed while encrypting");
            offset += read;
        }
    }

    /** Unique sibling name so a tool run never silently replaces another file. */
    public static File uniqueTarget(File wanted) {
        return uniqueTarget(wanted, FileUtils.ConflictStyle.UNDERSCORE);
    }

    /** Same as {@link #uniqueTarget(File)} with an explicit naming style. */
    public static File uniqueTarget(File wanted, io.github.abdurazaaqmohammed.util.io.FileUtils.ConflictStyle style) {
        if (wanted == null || !wanted.exists()) return wanted;
        String name = wanted.getName();
        String unique = FileUtils.getUnusedName(name, style, candidate ->
                new File(wanted.getParentFile(), candidate).exists());
        return new File(wanted.getParentFile(), unique);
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
