package io.github.abdurazaaqmohammed.feature.re.elf;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * File-level facts shown in the inspector overview: MD5, SHA-1, SHA-256 and
 * byte entropy. One streaming pass, fixed memory, safe for large files.
 */
public final class FileFacts {

    private static final char[] HEX = "0123456789abcdef".toCharArray();

    public final long size;
    public final String md5;
    public final String sha1;
    public final String sha256;
    public final double entropy;

    private FileFacts(long size, String md5, String sha1, String sha256, double entropy) {
        this.size = size;
        this.md5 = md5;
        this.sha1 = sha1;
        this.sha256 = sha256;
        this.entropy = entropy;
    }

    public static FileFacts compute(File file) throws IOException {
        MessageDigest md5;
        MessageDigest sha1;
        MessageDigest sha256;
        try {
            md5 = MessageDigest.getInstance("MD5");
            sha1 = MessageDigest.getInstance("SHA-1");
            sha256 = MessageDigest.getInstance("SHA-256");
        } catch (Exception e) {
            throw new IOException("Digest unavailable", e);
        }
        long[] counts = new long[256];
        long total = 0;
        byte[] buffer = new byte[64 * 1024];
        try (FileInputStream in = new FileInputStream(file)) {
            int n;
            while ((n = in.read(buffer)) > 0) {
                md5.update(buffer, 0, n);
                sha1.update(buffer, 0, n);
                sha256.update(buffer, 0, n);
                for (int i = 0; i < n; i++) counts[buffer[i] & 0xFF]++;
                total += n;
            }
        }
        double entropy = 0.0;
        if (total > 0) {
            for (long count : counts) {
                if (count == 0) continue;
                double p = (double) count / (double) total;
                entropy -= p * (Math.log(p) / Math.log(2.0));
            }
        }
        return new FileFacts(total, hex(md5.digest()), hex(sha1.digest()),
                hex(sha256.digest()), entropy);
    }

    public String entropyText() {
        return String.format(Locale.US, "%.3f bits/byte (of 8)", entropy);
    }

    private static String hex(byte[] bytes) {
        char[] out = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int v = bytes[i] & 0xFF;
            out[i * 2] = HEX[v >>> 4];
            out[i * 2 + 1] = HEX[v & 0x0F];
        }
        return new String(out);
    }
}
