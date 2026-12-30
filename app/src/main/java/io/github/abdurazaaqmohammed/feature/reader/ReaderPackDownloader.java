package io.github.abdurazaaqmohammed.feature.reader;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import javax.net.ssl.HttpsURLConnection;


/**
 * Verified HTTPS download of optional reader engine packs, modeled on the
 * Rive/Database runtime-lib pattern: pinned size + SHA-256, .part staging,
 * atomic rename, extraction into private storage. Nothing here runs until
 * the user consents in the reader dialog.
 */
public final class ReaderPackDownloader {

    public interface Progress {
        void onProgress(long done, long total);
    }

    private ReaderPackDownloader() {}

    public static File packsDir(Context context) {
        return io.github.abdurazaaqmohammed.util.misc.AddonsDir.migrateDir(
                context, "reader-packs", new File(context.getFilesDir(), "reader-packs"));
    }

    public static boolean verify(File file, long expectedSize, String expectedSha256) {
        if (file == null || !file.isFile()) return false;
        if (expectedSize > 0 && file.length() != expectedSize) return false;
        try {
            return sha256(file).equalsIgnoreCase(expectedSha256);
        } catch (Exception e) {
            return false;
        }
    }

    public static String sha256(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(file)) {
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) > 0) digest.update(buffer, 0, read);
        }
        return ReaderStore.toHex(digest.digest());
    }

    /**
     * Download (or reuse) a pinned AAR into cacheDir/reader-packs.
     * HTTPS only; redirects stay on the original host; size + SHA-256 verified.
     */
    public static File downloadAar(Context context, String url, long expectedSize,
                                   String expectedSha256, String cacheName,
                                   Progress progress) throws IOException, InterruptedException {
        return downloadAar(context, url, expectedSize, expectedSha256, cacheName, progress, false);
    }

    /**
     * @param allowCrossHostRedirect permit HTTPS redirects to another host,
     *        for release URLs that redirect to a content host. The pinned
     *        SHA-256 still authenticates the bytes.
     */
    public static File downloadAar(Context context, String url, long expectedSize,
                                   String expectedSha256, String cacheName,
                                   Progress progress, boolean allowCrossHostRedirect)
            throws IOException, InterruptedException {
        File dir = new File(context.getCacheDir(), "reader-packs");
        if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) {
            throw new IOException("Cannot create pack cache");
        }
        File target = new File(dir, cacheName + ".aar");
        if (verify(target, expectedSize, expectedSha256)) return target;

        URL start = new URL(url);
        if (!"https".equalsIgnoreCase(start.getProtocol())) {
            throw new IOException("Pack URL must use HTTPS");
        }
        File part = new File(dir, cacheName + ".part");
        part.delete();
        IOException lastError = null;
        for (int attempt = 0; attempt < 2; attempt++) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
            try {
                downloadOnce(start, part, expectedSize, expectedSha256, progress,
                        allowCrossHostRedirect);
                if (part.renameTo(target)) return target;
                throw new IOException("Cannot publish pack");
            } catch (IOException e) {
                lastError = e;
                part.delete();
                if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
            }
        }
        throw lastError != null ? lastError : new IOException("Pack download failed");
    }

    private static void downloadOnce(URL start, File part, long expectedSize,
                                     String expectedSha256, Progress progress,
                                     boolean allowCrossHostRedirect) throws IOException {
        URL url = start;
        HttpURLConnection connection = null;
        for (int redirect = 0; redirect <= 5; redirect++) {
            connection = (HttpsURLConnection) url.openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(30_000);
            connection.setReadTimeout(60_000);
            connection.setRequestProperty("User-Agent", "MP-Manager-Reader");
            int code = connection.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String location = connection.getHeaderField("Location");
                connection.disconnect();
                if (location == null) throw new IOException("Pack redirect without location");
                URL next = new URL(url, location);
                if (!"https".equalsIgnoreCase(next.getProtocol())
                        || (!allowCrossHostRedirect
                        && !next.getHost().equalsIgnoreCase(start.getHost()))) {
                    throw new IOException("Pack redirect off host");
                }
                url = next;
                continue;
            }
            if (code != HttpURLConnection.HTTP_OK) {
                connection.disconnect();
                throw new IOException("Pack HTTP " + code);
            }
            break;
        }
        try (InputStream in = connection.getInputStream();
             OutputStream out = new FileOutputStream(part)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[64 * 1024];
            long total = 0;
            int read;
            while ((read = in.read(buffer)) > 0) {
                if (Thread.currentThread().isInterrupted()) throw new IOException("interrupted");
                digest.update(buffer, 0, read);
                out.write(buffer, 0, read);
                total += read;
                if (progress != null) progress.onProgress(total, expectedSize);
            }
            if (expectedSize > 0 && total != expectedSize) {
                throw new IOException("Pack size mismatch");
            }
            String actual = ReaderStore.toHex(digest.digest());
            if (!actual.equalsIgnoreCase(expectedSha256)) {
                throw new IOException("Pack integrity check failed");
            }
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException(e);
        } finally {
            connection.disconnect();
        }
    }

    /** Extract one ZIP entry to out (created fresh). Returns false when entry is absent. */
    public static boolean extractEntry(File zipFile, String entryName, File out) throws IOException {
        ZipFile zip = new ZipFile(zipFile);
        try {
            ZipEntry entry = zip.getEntry(entryName);
            if (entry == null) return false;
            File parent = out.getParentFile();
            if (parent != null && !parent.isDirectory()) parent.mkdirs();
            out.delete();
            try (InputStream in = zip.getInputStream(entry);
                 OutputStream os = new FileOutputStream(out)) {
                byte[] buffer = new byte[64 * 1024];
                int read;
                while ((read = in.read(buffer)) > 0) os.write(buffer, 0, read);
            }
            return true;
        } finally {
            zip.close();
        }
    }

    public static boolean hasFreeSpace(File dir, long neededBytes) {
        try {
            File parent = dir;
            while (parent != null && !parent.exists()) parent = parent.getParentFile();
            if (parent == null) return false;
            android.os.StatFs stat = new android.os.StatFs(parent.getAbsolutePath());
            return stat.getAvailableBytes() > neededBytes + 8L * 1024 * 1024;
        } catch (Exception e) {
            return false;
        }
    }
}
