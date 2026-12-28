package io.github.abdurazaaqmohammed.feature.apk;

import android.content.Context;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.ConnectException;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.settings.main.UiPrefsPort;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;

/**
 * Android framework APKs extracted under {@link UiPrefsPort#frameworkDir()}.
 *
 * <p>The 14 framework APKs used to be bundled under {@code res/raw} and copied
 * out on startup. They now ship as one pinned release asset
 * ({@link FrameworkFiles#ZIP_URL}, verified by size and SHA-256 while
 * streaming) which is downloaded once on first use — callers prompt before
 * decompiling and call {@link #downloadFrameworks(Context, Progress)} — then
 * extracted into the same directory existing installs already use, with every
 * entry verified against its pinned SHA-256. {@link #ensureFrameworkExtracted}
 * performs no network I/O: it returns the cached file when present and valid,
 * and otherwise fails so the caller can offer the download.</p>
 */
public final class FrameworkExtractor {

    public static final int MIN_API = FrameworkFiles.MIN_API;
    public static final int MAX_API = FrameworkFiles.MAX_API;

    public static final String ZIP_URL = FrameworkFiles.ZIP_URL;
    public static final String ZIP_SHA256 = FrameworkFiles.ZIP_SHA256;
    public static final long ZIP_SIZE = FrameworkFiles.ZIP_SIZE;

    /** Progress reports for {@link #downloadFrameworks}; called on the download thread. */
    public interface Progress {
        void update(long done, long total);

        /**
         * Safe point between chunks. Implementations wired to a
         * {@code ProgressManager} delegate to its transfer control, so pause
         * parks and cancel unwinds the download.
         */
        default void checkpoint() throws IOException {
        }
    }

    /** A framework download or a downloaded file could not be used; the message is user-readable. */
    public static final class UnavailableException extends IOException {
        public UnavailableException(String message) {
            super(message);
        }

        public UnavailableException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /** The requested framework APK is not (validly) downloaded yet. */
    public static final class FrameworkNotDownloadedException extends IOException {
        public FrameworkNotDownloadedException(String message) {
            super(message);
        }
    }

    private FrameworkExtractor() {
    }

    public static boolean isSupportedApi(int apiLevel) {
        return FrameworkFiles.isSupportedApi(apiLevel);
    }

    public static String entryNameForApi(int apiLevel) {
        return FrameworkFiles.entryNameForApi(apiLevel);
    }

    /**
     * Presence hint only: the extracted file exists in the frameworks
     * directory. Integrity is verified on the {@link #ensureFrameworkExtracted}
     * path, not here, so this stays cheap enough for the UI thread.
     */
    public static boolean isFrameworkAvailable(Context context, int apiLevel) {
        if (context == null) return false;
        try {
            int clamped = FrameworkFiles.clampApiLevel(apiLevel);
            File out = new File(uiPrefs().frameworkDir(), FrameworkFiles.entryNameForApi(clamped));
            return out.isFile() && out.length() > 0;
        } catch (Exception ignored) {
            return false;
        }
    }

    /**
     * Returns the extracted {@code android_<apiLevel>.apk} when it is present
     * and matches its pinned SHA-256. A present-but-corrupt file is deleted.
     * Throws {@link FrameworkNotDownloadedException} when the framework has
     * not been downloaded yet — this path never touches the network, so
     * callers must offer {@link #downloadFrameworks} first.
     */
    public static synchronized File ensureFrameworkExtracted(Context context, int apiLevel) throws IOException {
        if (context == null) {
            throw new FrameworkNotDownloadedException(
                    "Framework resources are not downloaded and cannot be downloaded "
                            + "without an application context.");
        }
        File frameworks = uiPrefs().frameworkDir();
        if (!frameworks.exists() && !frameworks.mkdirs() && !frameworks.isDirectory()) {
            throw new IOException("Cannot create frameworks directory: " + frameworks);
        }
        int clamped = FrameworkFiles.clampApiLevel(apiLevel);
        File out = new File(frameworks, FrameworkFiles.entryNameForApi(clamped));
        if (out.isFile() && out.length() > 0) {
            if (isFileWithHash(out, FrameworkFiles.sha256ForApi(clamped))) {
                return out;
            }
            deleteQuietly(out);
        }
        throw new FrameworkNotDownloadedException(
                "Framework resources for Android API " + clamped + " are not downloaded. "
                        + "Download them and try again.");
    }

    /**
     * Downloads the pinned framework archive to a cache staging file,
     * verifies its exact size and SHA-256 while streaming, then extracts
     * every allowlisted framework into the frameworks directory (staging file
     * per entry, verified, then renamed into place). Must run off the main
     * thread. The staging archive is always deleted afterwards.
     */
    public static synchronized void downloadFrameworks(Context context, Progress progress) throws IOException {
        if (context == null) {
            throw new UnavailableException(
                    "Framework resources are needed to decompile but cannot be downloaded "
                            + "without an application context.");
        }
        Context app = context.getApplicationContext();
        if (app == null) app = context;
        File frameworks = uiPrefs().frameworkDir();
        if (!frameworks.isDirectory() && !frameworks.mkdirs() && !frameworks.isDirectory()) {
            throw new UnavailableException("Cannot create the frameworks directory.");
        }
        File cacheDir = app.getCacheDir();
        if (cacheDir == null || (!cacheDir.isDirectory() && !cacheDir.mkdirs() && !cacheDir.isDirectory())) {
            throw new UnavailableException("Cannot create the framework download cache directory.");
        }
        File partial = new File(cacheDir, "framework-apks.zip.part");
        try {
            downloadZip(partial, progress);
            checkCancelled(progress);
            extractFrameworks(partial, frameworks, progress);
        } catch (TransferCancelledException e) {
            InterruptedIOException cancelled = new InterruptedIOException("Framework download cancelled");
            cancelled.initCause(e);
            throw cancelled;
        } catch (SocketTimeoutException e) {
            throw new UnavailableException(
                    "The framework download timed out. Check the connection and try again.", e);
        } catch (UnknownHostException | ConnectException e) {
            throw new UnavailableException(
                    "Framework resources are needed to decompile and are not downloaded yet. "
                            + "No network connection is available; connect and try again.", e);
        } finally {
            deleteQuietly(partial);
        }
    }

    private static void downloadZip(File partial, Progress progress) throws IOException {
        URL url = new URL(FrameworkFiles.ZIP_URL);
        HttpURLConnection connection = null;
        try {
            for (int redirect = 0; redirect <= 5; redirect++) {
                requireTrustedUrl(url);
                connection = (HttpURLConnection) url.openConnection();
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(60000);
                connection.setInstanceFollowRedirects(false);
                connection.setRequestProperty("Accept-Encoding", "identity");
                int status = connection.getResponseCode();
                if (status == 301 || status == 302 || status == 303
                        || status == 307 || status == 308) {
                    String location = connection.getHeaderField("Location");
                    connection.disconnect();
                    connection = null;
                    if (location == null || redirect == 5) {
                        throw new IOException("Too many framework download redirects");
                    }
                    URL next = new URL(url, location);
                    requireTrustedUrl(next);
                    url = next;
                    continue;
                }
                if (status != 200) {
                    throw new IOException("Framework download failed: server returned HTTP " + status);
                }
                break;
            }
            if (connection == null) {
                throw new IOException("Too many framework download redirects");
            }
            // getContentLengthLong requires API 24; the pinned archive fits an int.
            long announced = connection.getContentLength();
            if (announced >= 0 && announced != FrameworkFiles.ZIP_SIZE) {
                throw new IOException("Framework download has an unexpected size");
            }
            if (progress != null) progress.update(0, FrameworkFiles.ZIP_SIZE);
            MessageDigest digest = newSha256();
            long bytes = 0;
            try (InputStream in = new BufferedInputStream(connection.getInputStream());
                 FileOutputStream out = new FileOutputStream(partial)) {
                byte[] buffer = new byte[64 * 1024];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    checkCancelled(progress);
                    bytes += read;
                    if (bytes > FrameworkFiles.ZIP_SIZE) {
                        throw new IOException("Framework package is larger than expected");
                    }
                    out.write(buffer, 0, read);
                    digest.update(buffer, 0, read);
                    if (progress != null) progress.update(bytes, FrameworkFiles.ZIP_SIZE);
                }
                out.getFD().sync();
            }
            if (bytes != FrameworkFiles.ZIP_SIZE) {
                throw new IOException("Framework download was incomplete");
            }
            if (!FrameworkFiles.ZIP_SHA256.equals(hex(digest.digest()))) {
                deleteQuietly(partial);
                throw new UnavailableException("The downloaded framework package "
                        + "failed its integrity check and was discarded.");
            }
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static void extractFrameworks(File zipFile, File destDir, Progress progress) throws IOException {
        Set<String> seen = new HashSet<>();
        List<File> stagingFiles = new ArrayList<>();
        try {
            try (ZipInputStream zip = new ZipInputStream(
                    new BufferedInputStream(new FileInputStream(zipFile)))) {
                ZipEntry entry;
                byte[] buffer = new byte[64 * 1024];
                while ((entry = zip.getNextEntry()) != null) {
                    checkCancelled(progress);
                    String name = entry.getName();
                    String expectedSha = FrameworkFiles.sha256ForEntry(name);
                    if (expectedSha == null) {
                        continue;
                    }
                    // Zip-slip safe: name is an exact allowlisted file name,
                    // so no directories or traversal can reach the filesystem.
                    File dest = new File(destDir, name);
                    File staging = new File(destDir, name + ".part");
                    stagingFiles.add(staging);
                    MessageDigest digest = newSha256();
                    long bytes = 0;
                    try (FileOutputStream out = new FileOutputStream(staging)) {
                        int read;
                        while ((read = zip.read(buffer)) != -1) {
                            checkCancelled(progress);
                            out.write(buffer, 0, read);
                            digest.update(buffer, 0, read);
                            bytes += read;
                        }
                        out.getFD().sync();
                    }
                    if (bytes == 0 || !expectedSha.equals(hex(digest.digest()))) {
                        deleteQuietly(staging);
                        throw new UnavailableException("The downloaded framework "
                                + name + " failed its integrity check and was discarded.");
                    }
                    if (!staging.renameTo(dest)) {
                        deleteQuietly(dest);
                        if (!staging.renameTo(dest)) {
                            deleteQuietly(staging);
                            throw new UnavailableException("Could not store the downloaded "
                                    + name + " in app storage.");
                        }
                    }
                    stagingFiles.remove(staging);
                    seen.add(name);
                    zip.closeEntry();
                    if (progress != null) progress.update(FrameworkFiles.ZIP_SIZE, FrameworkFiles.ZIP_SIZE);
                }
            }
        } catch (UnavailableException | InterruptedIOException | TransferCancelledException e) {
            throw e;
        } catch (IOException e) {
            throw new UnavailableException("The downloaded framework package is corrupted "
                    + "and was discarded. Try again.", e);
        } finally {
            for (File staging : stagingFiles) deleteQuietly(staging);
        }
        if (seen.size() != FrameworkFiles.ENTRY_SHA256.size()) {
            throw new UnavailableException("The downloaded framework package does not "
                    + "contain every framework APK.");
        }
    }

    private static void requireTrustedUrl(URL url) throws IOException {
        if (!"https".equalsIgnoreCase(url.getProtocol()) || !isDownloadHost(url.getHost())) {
            throw new UnavailableException("Framework download redirected to an untrusted host");
        }
    }

    private static boolean isDownloadHost(String host) {
        return "github.com".equalsIgnoreCase(host)
                || "objects.githubusercontent.com".equalsIgnoreCase(host)
                || "release-assets.githubusercontent.com".equalsIgnoreCase(host);
    }

    private static void checkCancelled(Progress progress) throws IOException {
        if (Thread.currentThread().isInterrupted()) {
            throw new InterruptedIOException("Framework download cancelled");
        }
        if (progress != null) progress.checkpoint();
    }

    private static boolean isFileWithHash(File file, String expectedSha) {
        if (file == null || expectedSha == null || !file.isFile() || file.length() <= 0) {
            return false;
        }
        try {
            return expectedSha.equals(sha256(file));
        } catch (Exception e) {
            return false;
        }
    }

    static String sha256(File file) throws IOException {
        MessageDigest digest = newSha256();
        try (InputStream in = new FileInputStream(file)) {
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) digest.update(buffer, 0, read);
        }
        return hex(digest.digest());
    }

    private static MessageDigest newSha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    static String hex(byte[] bytes) {
        StringBuilder result = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) result.append(String.format(Locale.ROOT, "%02x", value & 0xFF));
        return result.toString();
    }

    private static void deleteQuietly(File file) {
        if (file != null && file.exists() && !file.delete()) {
            file.deleteOnExit();
        }
    }

    private static UiPrefsPort uiPrefs() {
        return ServiceLocator.get().uiPrefs();
    }
}
