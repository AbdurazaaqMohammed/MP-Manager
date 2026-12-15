package io.github.abdurazaaqmohammed.feature.sqlite;

import android.content.Context;
import android.os.Build;
import android.system.Os;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

/**
 * Runtime provisioning for the optional SQLCipher native library.
 *
 * <p>The SQLCipher Java API stays in the APK (a few hundred KB), but its per-ABI
 * {@code libsqlcipher.so} is not packaged. When an encrypted database is opened
 * for the first time, this class downloads the exact pinned SQLCipher release
 * from Maven Central, verifies the AAR and the extracted library against
 * embedded SHA-256 digests, caches it under the app's private files directory
 * and loads that copy with {@link System#load(String)}.
 *
 * <p>Plain databases never touch this code path: they use the platform
 * {@code android.database.sqlite} API. No code is fetched over plain HTTP, no
 * arbitrary URL is accepted, and a failed verification always discards the
 * artifact instead of loading it.
 */
public final class SqlCipherLibraries {

    /** SQLCipher Community release this build is pinned to. */
    public static final String VERSION = "4.21.0";

    private static final String TAG = "SqlCipherLibraries";
    private static final String AAR_NAME = "sqlcipher-android-" + VERSION + ".aar";
    private static final String AAR_URL = "https://repo1.maven.org/maven2/net/zetetic/"
            + "sqlcipher-android/" + VERSION + "/" + AAR_NAME;
    /** SHA-256 published by Maven Central for the pinned AAR. */
    private static final String AAR_SHA256 =
            "ad958083ba8b8151a5323cea38ebe965537264fe86de744320760910dda4cc9a";
    private static final long MAX_ARTIFACT_BYTES = 64L * 1024 * 1024;
    private static final Object LOCK = new Object();

    private static final Map<String, String> ABI_SHA256 = new LinkedHashMap<>();

    static {
        // Digests of jni/<abi>/libsqlcipher.so inside the pinned AAR.
        ABI_SHA256.put("arm64-v8a",
                "26a256f3b14f1290c4a07a6949adfe927d14d3999fb67363f85f50e8749690a2");
        ABI_SHA256.put("armeabi-v7a",
                "d0c76742a0d781831d6d1e9a466a318bb81e878d4763e46bc957765e5387b552");
        ABI_SHA256.put("x86",
                "1131cbc3f3dbe0aeffb556dccf1603aa82f0af8b97fa9d71366e1002dcef8cb3");
        ABI_SHA256.put("x86_64",
                "a532a6b1b6d603a6abfae41bcba1c0a629e47719bb678777eccd3433dec57b30");
    }

    private static volatile boolean loaded;

    private SqlCipherLibraries() {
    }

    /** Download/prepare progress, always delivered on the calling worker thread. */
    public interface Progress {
        void onStatus(String status);

        /** @param total zero when the server did not send a length. */
        void onProgress(long bytes, long total);
    }

    public static final class UnavailableException extends IllegalStateException {
        public enum Reason {
            OFFLINE, DOWNLOAD, INTEGRITY, UNSUPPORTED_ABI, STORAGE, LOAD
        }

        public final Reason reason;

        UnavailableException(Reason reason, String message, Throwable cause) {
            super(message, cause);
            this.reason = reason;
        }

        public boolean retryable() {
            return reason != Reason.UNSUPPORTED_ABI;
        }
    }

    public static boolean isLoaded() {
        return loaded;
    }

    public static String libraryPath(Context context) {
        String abi = currentAbi();
        if (abi == null) return "";
        return libraryFile(context, abi).getAbsolutePath();
    }

    /**
     * Ensures the pinned SQLCipher library for this ABI is present, verified and
     * loaded. Safe to call repeatedly; the work happens once per process.
     *
     * @param progress optional progress sink; called on the current thread
     * @throws UnavailableException with a user-readable message when the library
     *                              cannot be provisioned or loaded
     */
    public static void ensureLoaded(Context context, Progress progress) {
        ensureLoaded(context, progress, null);
    }

    public static void ensureLoaded(Context context, Progress progress, TransferControl control) {
        if (loaded) return;
        if (control != null) control.checkpoint();
        if (context == null) {
            throw new UnavailableException(UnavailableException.Reason.LOAD,
                    "SQLCipher cannot be prepared without an application context.", null);
        }
        Context app = context.getApplicationContext();
        Progress sink = progress == null ? new Progress() {
            @Override public void onStatus(String status) { }
            @Override public void onProgress(long bytes, long total) { }
        } : progress;

        synchronized (LOCK) {
            if (loaded) return;
            if (control != null) control.checkpoint();
            String abi = currentAbi();
            if (abi == null) {
                throw new UnavailableException(UnavailableException.Reason.UNSUPPORTED_ABI,
                        "SQLCipher is not available for this device's CPU architecture ("
                                + android.text.TextUtils.join(", ", Build.SUPPORTED_ABIS) + ").", null);
            }
            String expected = ABI_SHA256.get(abi);
            File library = libraryFile(app, abi);

            if (!isValidLibrary(library, expected)) {
                deleteQuietly(library);
                sink.onStatus("Preparing SQLCipher " + VERSION + " (" + abi + ")…");
                File aar = aarFile(app);
                if (!isFileWithHash(aar, AAR_SHA256)) {
                    deleteQuietly(aar);
                    downloadAar(app, aar, sink, control);
                }
                if (control != null) control.checkpoint();
                extractLibrary(aar, abi, library, expected, sink);
            }

            if (control != null) control.checkpoint();
            sink.onStatus("Loading SQLCipher…");
            File readOnly = makeReadOnly(library);
            try {
                System.load(readOnly.getAbsolutePath());
            } catch (UnsatisfiedLinkError | SecurityException e) {
                deleteQuietly(readOnly);
                loaded = false;
                throw new UnavailableException(UnavailableException.Reason.LOAD,
                        "SQLCipher was downloaded and verified but could not be loaded on this device. "
                                + "The file was discarded; retrying will fetch it again.", e);
            }
            loaded = true;
            Log.i(TAG, "SQLCipher " + VERSION + " loaded from " + readOnly.getAbsolutePath());
        }
    }

    // ------------------------------------------------------------ provisioning

    private static void downloadAar(Context context, File aar, Progress sink,
                                    TransferControl control) throws UnavailableException {
        File dir = aar.getParentFile();
        if (dir == null || (!dir.isDirectory() && !dir.mkdirs())) {
            throw new UnavailableException(UnavailableException.Reason.STORAGE,
                    "Cannot create the SQLCipher cache directory.", null);
        }
        File partial = new File(dir, AAR_NAME + ".part");
        final java.util.concurrent.atomic.AtomicReference<HttpURLConnection> activeConn =
                new java.util.concurrent.atomic.AtomicReference<>();
        TransferControl.Listener cancelListener = new TransferControl.Listener() {
            @Override
            public void onCancel() {
                HttpURLConnection conn = activeConn.get();
                if (conn != null) {
                    try {
                        conn.disconnect();
                    } catch (Exception ignored) {
                    }
                }
            }
        };
        if (control != null) control.addListener(cancelListener);
        HttpURLConnection connection = null;
        IOException last = null;
        try {
            for (int attempt = 1; attempt <= 2; attempt++) {
                if (control != null) control.checkpoint();
                sink.onStatus(attempt == 1
                        ? "Downloading SQLCipher " + VERSION + "…"
                        : "Retrying SQLCipher download…");
                try {
                    URL url = new URL(AAR_URL);
                    for (int redirect = 0; redirect <= 5; redirect++) {
                        if (control != null) control.checkpoint();
                        if (!"https".equalsIgnoreCase(url.getProtocol())) {
                            throw new IOException("SQLCipher download requires HTTPS");
                        }
                        connection = (HttpURLConnection) url.openConnection();
                        activeConn.set(connection);
                        connection.setConnectTimeout(15000);
                        connection.setReadTimeout(30000);
                        connection.setInstanceFollowRedirects(false);
                        connection.setRequestProperty("Accept-Encoding", "identity");
                        int status = connection.getResponseCode();
                        if (status == 301 || status == 302 || status == 303
                                || status == 307 || status == 308) {
                            String location = connection.getHeaderField("Location");
                            connection.disconnect();
                            connection = null;
                            activeConn.set(null);
                            if (location == null || redirect == 5) {
                                throw new IOException("Too many SQLCipher download redirects");
                            }
                            URL next = new URL(url, location);
                            if (!"https".equalsIgnoreCase(next.getProtocol())
                                    || !isMavenHost(next.getHost())) {
                                throw new IOException("SQLCipher download redirected to an untrusted host");
                            }
                            url = next;
                            continue;
                        }
                        if (status != 200) throw new IOException("Server returned HTTP " + status);
                        break;
                    }
                    long total = connection.getContentLength();
                    if (total > MAX_ARTIFACT_BYTES) {
                        throw new IOException("SQLCipher package is larger than expected");
                    }
                    if (total > 0 && dir.getUsableSpace() < total + 2L * 1024 * 1024) {
                        throw new UnavailableException(UnavailableException.Reason.STORAGE,
                                "Not enough free storage to download SQLCipher.", null);
                    }
                    MessageDigest digest = sha256();
                    long bytes = 0;
                    long lastUpdate = 0;
                    try (InputStream in = connection.getInputStream();
                         FileOutputStream out = new FileOutputStream(partial)) {
                        byte[] buffer = new byte[64 * 1024];
                        int read;
                        while ((read = in.read(buffer)) != -1) {
                            if (control != null) control.checkpoint();
                            bytes += read;
                            if (bytes > MAX_ARTIFACT_BYTES) {
                                throw new IOException("SQLCipher package is larger than expected");
                            }
                            out.write(buffer, 0, read);
                            digest.update(buffer, 0, read);
                            long now = System.nanoTime();
                            if (now - lastUpdate > 150_000_000L) {
                                sink.onProgress(bytes, total);
                                lastUpdate = now;
                            }
                        }
                        if (control != null) control.checkpoint();
                        out.getFD().sync();
                    }
                    sink.onProgress(bytes, total);
                    if (bytes == 0 || (total > 0 && bytes != total)) {
                        throw new IOException("SQLCipher download was incomplete");
                    }
                    if (!AAR_SHA256.equals(hex(digest.digest()))) {
                        throw new UnavailableException(UnavailableException.Reason.INTEGRITY,
                                "The downloaded SQLCipher package failed its integrity check and was discarded.",
                                null);
                    }
                    try {
                        Os.rename(partial.getAbsolutePath(), aar.getAbsolutePath());
                    } catch (android.system.ErrnoException e) {
                        throw new IOException("Could not store the SQLCipher package", e);
                    }
                    return;
                } catch (TransferCancelledException cancelled) {
                    deleteQuietly(partial);
                    throw cancelled;
                } catch (UnavailableException e) {
                    throw e;
                } catch (UnknownHostException | java.net.ConnectException e) {
                    if (control != null && control.isCancelled()) {
                        deleteQuietly(partial);
                        throw new TransferCancelledException("SQLCipher download cancelled");
                    }
                    last = e;
                    if (attempt == 2) {
                        throw new UnavailableException(UnavailableException.Reason.OFFLINE,
                                "SQLCipher is needed for encrypted databases and is not downloaded yet. "
                                        + "No network connection is available; connect and try again.", e);
                    }
                } catch (SocketTimeoutException e) {
                    if (control != null && control.isCancelled()) {
                        deleteQuietly(partial);
                        throw new TransferCancelledException("SQLCipher download cancelled");
                    }
                    last = e;
                    if (attempt == 2) {
                        throw new UnavailableException(UnavailableException.Reason.DOWNLOAD,
                                "The SQLCipher download timed out. Check the connection and try again.", e);
                    }
                } catch (InterruptedIOException e) {
                    deleteQuietly(partial);
                    if (control != null && control.isCancelled()) {
                        throw new TransferCancelledException("SQLCipher download cancelled");
                    }
                    last = e;
                    if (attempt == 2) {
                        throw new UnavailableException(UnavailableException.Reason.DOWNLOAD,
                                "Could not download SQLCipher: " + e.getMessage()
                                        + ". Check the connection and try again.", e);
                    }
                } catch (IOException e) {
                    if (control != null && control.isCancelled()) {
                        deleteQuietly(partial);
                        throw new TransferCancelledException("SQLCipher download cancelled");
                    }
                    last = e;
                    if (attempt == 2) {
                        throw new UnavailableException(UnavailableException.Reason.DOWNLOAD,
                                "Could not download SQLCipher: " + e.getMessage()
                                        + ". Check the connection and try again.", e);
                    }
                } finally {
                    activeConn.set(null);
                    if (connection != null) {
                        connection.disconnect();
                        connection = null;
                    }
                    if (attempt == 2) deleteQuietly(partial);
                }
            }
            throw new UnavailableException(UnavailableException.Reason.DOWNLOAD,
                    "Could not download SQLCipher.", last);
        } finally {
            if (control != null) control.removeListener(cancelListener);
        }
    }

    private static void extractLibrary(File aar, String abi, File destination,
                                       String expectedSha, Progress sink)
            throws UnavailableException {
        sink.onStatus("Verifying SQLCipher…");
        File dir = destination.getParentFile();
        if (dir == null || (!dir.isDirectory() && !dir.mkdirs())) {
            throw new UnavailableException(UnavailableException.Reason.STORAGE,
                    "Cannot create the SQLCipher library directory.", null);
        }
        File staging = new File(dir, "libsqlcipher.so.part");
        String entryPath = "jni/" + abi + "/libsqlcipher.so";
        boolean found = false;
        try (ZipInputStream zip = new ZipInputStream(new FileInputStream(aar))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (!entryPath.equals(entry.getName())) continue;
                found = true;
                MessageDigest digest = sha256();
                try (FileOutputStream out = new FileOutputStream(staging)) {
                    byte[] buffer = new byte[64 * 1024];
                    int read;
                    while ((read = zip.read(buffer)) != -1) {
                        out.write(buffer, 0, read);
                        digest.update(buffer, 0, read);
                    }
                    out.getFD().sync();
                }
                if (!expectedSha.equals(hex(digest.digest()))) {
                    throw new UnavailableException(UnavailableException.Reason.INTEGRITY,
                            "The SQLCipher library failed its integrity check and was discarded.", null);
                }
                break;
            }
        } catch (UnavailableException e) {
            deleteQuietly(staging);
            deleteQuietly(aar);
            throw e;
        } catch (IOException e) {
            deleteQuietly(staging);
            deleteQuietly(aar);
            throw new UnavailableException(UnavailableException.Reason.INTEGRITY,
                    "The SQLCipher package is corrupted and was discarded. Try again.", e);
        }
        if (!found) {
            deleteQuietly(staging);
            throw new UnavailableException(UnavailableException.Reason.UNSUPPORTED_ABI,
                    "The SQLCipher package does not contain a library for this device (" + abi + ").",
                    null);
        }
        if (!looksLikeElf(staging)) {
            deleteQuietly(staging);
            throw new UnavailableException(UnavailableException.Reason.INTEGRITY,
                    "The SQLCipher library is not a valid ELF object and was discarded.", null);
        }
        deleteQuietly(destination);
        if (!staging.renameTo(destination)) {
            deleteQuietly(staging);
            throw new UnavailableException(UnavailableException.Reason.STORAGE,
                    "Could not store the SQLCipher library in app storage.", null);
        }
    }

    // ---------------------------------------------------------------- helpers

    private static File aarFile(Context context) {
        return new File(new File(context.getCacheDir(), "runtime-libs"), AAR_NAME);
    }

    private static File libraryFile(Context context, String abi) {
        return new File(new File(context.getFilesDir(),
                "runtime-libs/sqlcipher/" + VERSION + "/" + abi), "libsqlcipher.so");
    }

    static String currentAbi() {
        for (String abi : Build.SUPPORTED_ABIS) {
            if (ABI_SHA256.containsKey(abi)) return abi;
        }
        return null;
    }

    private static boolean isValidLibrary(File file, String expectedSha) {
        return isFileWithHash(file, expectedSha) && looksLikeElf(file);
    }

    private static boolean isFileWithHash(File file, String expectedSha) {
        if (file == null || !file.isFile() || file.length() <= 0) return false;
        try {
            return expectedSha.equals(sha256(file));
        } catch (Exception e) {
            return false;
        }
    }

    static String sha256(File file) throws IOException {
        MessageDigest digest = sha256();
        try (InputStream in = new FileInputStream(file)) {
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) digest.update(buffer, 0, read);
        }
        return hex(digest.digest());
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    /** ELF magic check; the loader would reject anything else anyway. */
    static boolean looksLikeElf(File file) {
        try (InputStream in = new FileInputStream(file)) {
            byte[] magic = new byte[4];
            if (in.read(magic) != 4) return false;
            return magic[0] == 0x7F && magic[1] == 'E' && magic[2] == 'L' && magic[3] == 'F';
        } catch (IOException e) {
            return false;
        }
    }

    private static File makeReadOnly(File file) throws UnavailableException {
        // Android 14+ only allows dynamically loaded code that is read-only;
        // apply both the Java flag and a POSIX mode change (0444).
        try {
            Os.chmod(file.getAbsolutePath(), 0444);
        } catch (Exception ignored) {
            // Fall back to File#setReadOnly below.
        }
        if (file.canWrite() && !file.setReadOnly()) {
            throw new UnavailableException(UnavailableException.Reason.STORAGE,
                    "Cannot mark the SQLCipher library read-only before loading it.", null);
        }
        if (file.canWrite()) {
            throw new UnavailableException(UnavailableException.Reason.STORAGE,
                    "The SQLCipher library is still writable; refusing to load it.", null);
        }
        return file;
    }

    private static boolean isMavenHost(String host) {
        return "repo1.maven.org".equalsIgnoreCase(host)
                || "repo.maven.apache.org".equalsIgnoreCase(host);
    }

    private static String hex(byte[] bytes) {
        StringBuilder result = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) result.append(String.format(Locale.ROOT, "%02x", value & 0xFF));
        return result.toString();
    }

    private static void deleteQuietly(File file) {
        if (file != null && file.exists() && !file.delete()) {
            file.deleteOnExit();
        }
    }
}
