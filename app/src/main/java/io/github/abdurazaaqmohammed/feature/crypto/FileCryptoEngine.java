package io.github.abdurazaaqmohammed.feature.crypto;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import net.lingala.zip4j.model.FileHeader;

import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.domain.crypto.CryptoAnalysis;
import io.github.abdurazaaqmohammed.domain.crypto.CryptoAnalysis.Finding;
import io.github.abdurazaaqmohammed.domain.crypto.CryptoAnalysis.Status;
import io.github.abdurazaaqmohammed.domain.crypto.CryptoAnalysis.Progress;
import io.github.abdurazaaqmohammed.domain.crypto.CryptoAnalysis.Kind;
import io.github.abdurazaaqmohammed.domain.crypto.CryptoAnalysis.Result;
import io.github.abdurazaaqmohammed.domain.crypto.CryptoBytes;
import io.github.abdurazaaqmohammed.domain.crypto.CryptoCiphers;
import io.github.abdurazaaqmohammed.domain.crypto.CryptoDecoders;
import io.github.abdurazaaqmohammed.domain.crypto.CryptoDetectors;
import io.github.abdurazaaqmohammed.domain.crypto.CryptoPipeline;

/** Real content analysis for encoded, compressed and encrypted files. */
public final class FileCryptoEngine {

    public static final int MAX_SCAN_BYTES = CryptoAnalysis.MAX_SCAN_BYTES;
    public static final int MAX_DECRYPT_BYTES = CryptoAnalysis.MAX_DECRYPT_BYTES;
    private static final int MAX_ENTRIES = 5000;
    private static final int MAX_FILES = 3000;

    private FileCryptoEngine() {}

    // ---------------------------------------------------------------- scanning

    public static List<Finding> scan(File source, boolean includeAll, Progress progress) {
        List<Finding> out = new ArrayList<>();
        if (source == null || !source.exists()) return out;
        if (source.isDirectory()) {
            walk(source, 0, includeAll, out, progress);
        } else if (isZip(source)) {
            scanArchive(source, includeAll, out, progress);
        } else {
            Finding f = analyzeFile(source, "");
            if (f != null) out.add(f);
        }
        return out;
    }

    private static void walk(File dir, int depth, boolean includeAll,
                             List<Finding> out, Progress progress) {
        if (depth > 12 || out.size() >= MAX_FILES) return;
        File[] children = dir.listFiles();
        if (children == null) return;
        Arrays.sort(children, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        for (File child : children) {
            if (out.size() >= MAX_FILES) return;
            if (child.isDirectory()) {
                walk(child, depth + 1, includeAll, out, progress);
            } else if (child.isFile()) {
                if (progress != null) progress.onProgress("Scanning " + child.getName(), out.size(), -1);
                if (isZip(child)) {
                    scanArchive(child, includeAll, out, progress);
                } else {
                    Finding f = analyzeFile(child, "");
                    if (f != null && (includeAll || f.interesting())) out.add(f);
                }
            }
        }
    }

    private static void scanArchive(File archive, boolean includeAll,
                                    List<Finding> out, Progress progress) {
        Map<String, Boolean> encrypted = new HashMap<>();
        try {
            net.lingala.zip4j.ZipFile z = new net.lingala.zip4j.ZipFile(archive);
            for (FileHeader h : z.getFileHeaders()) {
                if (!h.isDirectory()) encrypted.put(h.getFileName(), h.isEncrypted());
            }
        } catch (Exception ignored) {
        }
        try (ZipFile zip = new ZipFile(archive)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            int count = 0;
            while (entries.hasMoreElements() && count++ < MAX_ENTRIES) {
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory()) continue;
                String entryName = entry.getName();
                boolean zipEnc = Boolean.TRUE.equals(encrypted.get(entryName));
                Finding f = new Finding();
                f.path = archive.getAbsolutePath() + "!" + entryName;
                f.name = baseName(entryName);
                f.entryName = entryName;
                f.archivePath = archive.getAbsolutePath();
                f.container = archive.getName();
                f.size = entry.getSize();
                f.zipEncrypted = zipEnc;
                if (zipEnc) {
                    f.kind = Kind.ENCRYPTION;
                    f.type = "Encrypted ZIP";
                    f.encrypted = true;
                    f.needsKey = true;
                    f.status = Status.ENCRYPTED_ZIP_PASSWORD;
                    f.detail = "Encrypted compressed archive entry. Requires valid password.";
                    f.confidence = 100;
                    out.add(f);
                    continue;
                }
                if (entry.getSize() > MAX_SCAN_BYTES) {
                    f.tooLarge = true;
                    f.type = "Large entry";
                    f.status = Status.SCAN_LIMIT_EXCEEDED;
                    f.detail = "Size: " + formatSize(entry.getSize()) + "; header inspected.";
                    if (includeAll) out.add(f);
                    continue;
                }
                try (InputStream in = zip.getInputStream(entry)) {
                    byte[] data = readLimited(in, MAX_SCAN_BYTES);
                    Finding analyzed = analyzeBytes(data, f.name, f.path, f.container);
                    analyzed.archivePath = f.archivePath;
                    analyzed.entryName = entryName;
                    analyzed.size = entry.getSize();
                    if (includeAll || analyzed.interesting()) out.add(analyzed);
                } catch (Exception e) {
                    f.kind = Kind.ENCRYPTION;
                    f.type = "Unreadable entry";
                    f.status = Status.ENTRY_READ_FAILED;
                    f.detail = Exceptions.briefMessage(e);
                    f.encrypted = true;
                    f.needsKey = true;
                    out.add(f);
                }
                if (progress != null && count % 20 == 0) {
                    progress.onProgress("Scanning " + entryName, count, -1);
                }
            }
        } catch (Exception e) {
            Finding f = new Finding();
            f.path = archive.getAbsolutePath();
            f.name = archive.getName();
            f.type = "Archive";
            f.status = Status.ARCHIVE_OPEN_FAILED;
            f.detail = Exceptions.briefMessage(e);
            out.add(f);
        }
    }

    public static Finding analyzeFile(File file, String container) {
        if (file == null || !file.isFile()) return null;
        try {
            long size = file.length();
            byte[] data;
            if (size > MAX_SCAN_BYTES) {
                try (InputStream in = new FileInputStream(file)) {
                    data = readLimited(in, MAX_SCAN_BYTES);
                }
            } else {
                try (InputStream in = new FileInputStream(file)) {
                    data = readLimited(in, MAX_SCAN_BYTES);
                }
            }
            Finding f = analyzeBytes(data, file.getName(), file.getAbsolutePath(), container);
            f.size = size;
            f.tooLarge = size > MAX_SCAN_BYTES;
            if (f.tooLarge) f.detail += "\nInspected first " + formatSize(MAX_SCAN_BYTES)
                    + " of " + formatSize(size) + ".";
            return f;
        } catch (Exception e) {
            Finding f = new Finding();
            f.path = file.getAbsolutePath();
            f.name = file.getName();
            f.status = Status.SCAN_FAILED;
            f.detail = Exceptions.briefMessage(e);
            return f;
        }
    }

    // ---------------------------------------------------------------- analysis

    /** Moved to CryptoPipeline (SB.md row 3). */
    public static Finding analyzeBytes(byte[] data, String name, String path, String container) {
        return CryptoPipeline.analyzeBytes(data, name, path, container);
    }

    // ---------------------------------------------------------------- decryption

    /** Moved to CryptoPipeline (SB.md row 4). */
    public static Result decrypt(Finding f, byte[] data, String password, String keyText, String ivText) {
        return CryptoPipeline.decrypt(f, data, password, keyText, ivText);
    }

    /** Moved to CryptoPipeline (SB.md row 8). */
    public static Result decryptZipEntry(Finding f, String password) {
        return CryptoPipeline.decryptZipEntry(f, password);
    }

    // ---------------------------------------------------------------- primitives

    /** Moved to CryptoCiphers (SB.md row 9). */
    public static byte[] xor(byte[] data, byte[] key) {
        return CryptoCiphers.xor(data, key);
    }

    /** Moved to CryptoCiphers (SB.md row 11). */
    public static byte[] aes(byte[] data, byte[] key, byte[] iv, boolean encrypt, boolean cbc) throws Exception {
        return CryptoCiphers.aes(data, key, iv, encrypt, cbc);
    }


    /** Moved to CryptoDecoders (SB.md row 16). */
    public static byte[] parseKey(String text) {
        return CryptoDecoders.parseKey(text);
    }

    /** Moved to CryptoDecoders (SB.md row 18). */
    public static byte[] hexToBytes(String hex) {
        return CryptoDecoders.hexToBytes(hex);
    }

    /** Moved to CryptoCiphers (SB.md row 19). */
    public static String sha256(byte[] data) {
        return CryptoCiphers.sha256(data);
    }

    // ---------------------------------------------------------------- detection

    /** Moved to CryptoDetectors (SB.md row 25). */
    public static String detectType(byte[] data, String name) {
        return CryptoDetectors.detectType(data, name);
    }

    /** Moved to CryptoBytes (SB.md row 27). */
    public static boolean isZip(File file) {
        return CryptoBytes.isZip(file);
    }

    // ---------------------------------------------------------------- text utils

    /** Moved to CryptoDetectors (SB.md row 30). */
    public static boolean isPlainText(byte[] data) {
        return CryptoDetectors.isPlainText(data);
    }

    /** Moved to CryptoDetectors (SB.md row 33). */
    public static String previewText(byte[] data, int max) {
        return CryptoDetectors.previewText(data, max);
    }

    /** Moved to CryptoDetectors (SB.md row 34). */
    public static String hexDump(byte[] data, int maxBytes) {
        return CryptoDetectors.hexDump(data, maxBytes);
    }

    /** Moved to CryptoDetectors (SB.md row 35). */
    public static double entropy(byte[] data) {
        return CryptoDetectors.entropy(data);
    }

    /** Moved to CryptoBytes (SB.md row 36). */
    public static String formatSize(long bytes) {
        return CryptoBytes.formatSize(bytes);
    }

    /** Moved to domain/crypto/CryptoBytes (SB.md row 37); delegator kept for CryptoFilePortAdapter. */
    public static String baseName(String path) {
        return CryptoBytes.baseName(path);
    }

    /** Moved to domain/crypto/CryptoBytes (SB.md row 38); delegator kept for CryptoFilePortAdapter. */
    public static byte[] readLimited(InputStream in, int max) throws IOException {
        return CryptoBytes.readLimited(in, max);
    }
    /** Moved to domain/crypto/CryptoBytes (SB.md row 39); delegator kept for CryptoFilePortAdapter. */
    public static byte[] readFile(File file) throws IOException {
        return CryptoBytes.readFile(file);
    }
}
