package io.github.abdurazaaqmohammed.domain.crypto;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;

/** Byte and file helpers moved from feature/crypto/FileCryptoEngine.java (SB.md rows 37-39). */
public final class CryptoBytes {

    private CryptoBytes() {
    }

    public static final int MAX_DECRYPT_BYTES = CryptoAnalysis.MAX_DECRYPT_BYTES;

    /** Moved from FileCryptoEngine.java:1049-1053. */
    public static String baseName(String path) {
        if (path == null) return "";
        int slash = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        return slash >= 0 ? path.substring(slash + 1) : path;
    }

    /** Moved from FileCryptoEngine.java:1055-1066. */
    public static byte[] readLimited(InputStream in, int max) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        int total = 0;
        while ((n = in.read(buf)) > 0 && total < max) {
            int take = Math.min(n, max - total);
            out.write(buf, 0, take);
            total += take;
        }
        return out.toByteArray();
    }

    /** Moved from FileCryptoEngine.java:1067-1074. */
    public static byte[] readFile(File file) throws IOException {
        if (file.length() > MAX_DECRYPT_BYTES) {
            throw new IOException("File is larger than " + formatSize(MAX_DECRYPT_BYTES));
        }
        try (InputStream in = new FileInputStream(file)) {
            return readLimited(in, MAX_DECRYPT_BYTES);
        }
    }

    /** Moved from FileCryptoEngine.java:917-926 (SB.md row 27). */
    public static boolean isZip(File file) {
        try (InputStream in = new FileInputStream(file)) {
            byte[] head = new byte[4];
            int n = in.read(head);
            return n == 4 && head[0] == 'P' && head[1] == 'K'
                    && (head[2] == 3 || head[2] == 5 || head[2] == 7);
        } catch (Exception e) {
            return false;
        }
    }

    /** Moved from FileCryptoEngine.java:1044-1047 (SB.md row 36). */
    public static String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
    }
}
