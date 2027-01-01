package io.github.abdurazaaqmohammed.feature.rive;

import android.content.Context;
import android.os.Build;
import android.system.Os;
import android.util.Log;

import java.io.BufferedInputStream;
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
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import app.rive.runtime.kotlin.core.Rive;

import io.github.abdurazaaqmohammed.util.hash.HashUtil;
import io.github.abdurazaaqmohammed.util.misc.FileNameMatcher;
import static io.github.abdurazaaqmohammed.util.io.FileUtils.deleteQuietly;

/**
 * Runtime provisioning for the optional Rive native library, modelled on
 * {@code CodecPackManager} and {@code DatabaseRuntimeLibs}.
 *
 * <p>Only the Rive Java/Kotlin classes stay in the APK
 * ({@code librive-android.so} is excluded in {@code app/build.gradle}).
 * On first use in the viewer, after the user consents, the pinned
 * {@code rive-android} AAR is downloaded from Maven Central over HTTPS,
 * verified against embedded SHA-256 digests (the AAR and the extracted
 * library), cached read-only under {@code noBackupFilesDir/rive/} and
 * loaded from there. The vendored, bundled {@code libc++_shared.so} is
 * preloaded first, then the downloaded library is loaded by absolute path
 * and the Rive C++ environment is initialised via
 * {@code Rive.initializeCppEnvironment} (the documented manual-load path).</p>
 *
 * <p>Dev builds that still bundle {@code librive-android.so} keep working:
 * a {@code System.loadLibrary("rive-android")} fast path reports
 * {@link LoadResult#LOADED_BUNDLED} and {@link RiveRuntime} then runs the
 * usual {@code Rive.init}.</p>
 *
 * <p>All disk, download and native-load operations must run off the main
 * thread (the thumbnail renderer is the one deliberate exception for the
 * already-downloaded case, matching its previous UI-thread init).</p>
 */
public final class RiveRuntimeLibs {

    private static final String TAG = "RiveRuntimeLibs";

    /** How the native library became available in this process. */
    public enum LoadResult {
        /** Loaded by name from the APK (bundled dev builds); Rive.init still to run. */
        LOADED_BUNDLED,
        /** Loaded from the verified download; C++ environment already initialised here. */
        LOADED_DOWNLOADED
    }

    /** A runtime library could not be provisioned; carries a machine-readable reason. */
    public static final class UnavailableException extends IOException {
        public enum Reason {
            NOT_DOWNLOADED, DOWNLOAD, INTEGRITY, UNSUPPORTED_ABI, STORAGE, LOAD
        }

        public final Reason reason;

        public UnavailableException(Reason reason, String message) {
            super(message);
            this.reason = reason;
        }

        public UnavailableException(Reason reason, String message, Throwable cause) {
            super(message, cause);
            this.reason = reason;
        }
    }

    /** Download progress, always delivered on the calling (worker) thread. */
    public interface Progress {
        void update(long done, long total);
    }

    private static volatile boolean loaded;
    private static volatile LoadResult loadResult;
    // A failed native load cannot safely be replaced in this process (CodecPackManager model).
    private static Throwable loadFailure;

    private RiveRuntimeLibs() {
    }

    public static boolean isLoaded() {
        return loaded;
    }

    /**
     * Cheap existence hint only (no hash re-verification, like
     * {@code CodecPackManager.isInstalled}); {@link #ensureLoaded} always
     * verifies the downloaded library before executing it.
     */
    public static boolean isInstalled(Context context) {
        if (context == null) return false;
        String abi = RiveRuntimeFiles.chooseAbi(Build.SUPPORTED_ABIS);
        if (abi == null) return false;
        return libraryFile(context, abi).isFile();
    }

    public static LoadResult ensureLoaded(Context context, boolean allowDownload)
            throws IOException {
        return ensureLoaded(context, allowDownload, null);
    }

    /**
     * Ensures {@code librive-android.so} is loaded in this process.
     *
     * @return {@link LoadResult#LOADED_BUNDLED} when the bundled library was
     *         loaded by name (the caller still runs {@code Rive.init}), or
     *         {@link LoadResult#LOADED_DOWNLOADED} when the verified download
     *         was loaded and the C++ environment already initialised here
     * @throws UnavailableException with a user-readable message and a
     *         {@link UnavailableException.Reason} when unavailable
     * @throws InterruptedIOException when the calling thread is interrupted
     *         (download cancellation); the interrupt flag is preserved
     */
    public static synchronized LoadResult ensureLoaded(Context context, boolean allowDownload,
                                                       Progress progress) throws IOException {
        checkCancelled("Rive");
        if (loaded) return loadResult;
        if (loadFailure != null) {
            throw new UnavailableException(UnavailableException.Reason.LOAD,
                    "Rive runtime could not load. Restart the app before retrying.",
                    loadFailure);
        }

        // Bundled fast path (dev builds whose APK still carries the library).
        boolean cxxLoaded = false;
        try {
            System.loadLibrary("c++_shared");
            cxxLoaded = true;
            System.loadLibrary("rive-android");
            loaded = true;
            loadResult = LoadResult.LOADED_BUNDLED;
            Log.i(TAG, "Rive " + RiveRuntimeFiles.VERSION + " loaded from bundled library");
            return loadResult;
        } catch (UnsatisfiedLinkError | SecurityException bundled) {
            // Not packaged (the normal case) - provision below.
        }

        if (context == null) {
            throw new UnavailableException(UnavailableException.Reason.NOT_DOWNLOADED,
                    "Rive runtime is not downloaded yet and cannot be downloaded "
                            + "without an application context.");
        }
        Context app = context.getApplicationContext();
        String abi = RiveRuntimeFiles.chooseAbi(Build.SUPPORTED_ABIS);
        String expected = abi == null ? null : RiveRuntimeFiles.sha256ForAbi(abi);
        if (abi == null || expected == null) {
            throw new UnavailableException(UnavailableException.Reason.UNSUPPORTED_ABI,
                    "Rive runtime is not available for this device's CPU architecture ("
                            + (Build.SUPPORTED_ABIS == null
                                    ? "" : String.join(", ", Build.SUPPORTED_ABIS)) + ").");
        }
        File library = libraryFile(app, abi);
        if (!FileNameMatcher.matches(library, expected)
                || !RiveRuntimeFiles.looksLikeElf(library)) {
            if (!allowDownload) {
                // Discard a corrupt/stale file so isInstalled() stops claiming
                // success-by-existence and the next viewer open prompts again.
                deleteQuietly(library);
                throw new UnavailableException(UnavailableException.Reason.NOT_DOWNLOADED,
                        "Rive runtime is not downloaded yet.");
            }
            install(app, abi, expected, progress);
        }
        makeReadOnly(library, "Rive");
        checkCancelled("Rive");
        try {
            if (!cxxLoaded) System.loadLibrary("c++_shared");
            System.load(library.getAbsolutePath());
            Rive.initializeCppEnvironment(app);
        } catch (UnsatisfiedLinkError | RuntimeException e) {
            loadFailure = e;
            throw new UnavailableException(UnavailableException.Reason.LOAD,
                    "Rive runtime was downloaded and verified but could not be loaded "
                            + "on this device. Restart the app before retrying.", e);
        }
        loaded = true;
        loadResult = LoadResult.LOADED_DOWNLOADED;
        Log.i(TAG, "Rive " + RiveRuntimeFiles.VERSION + " loaded from " + library.getAbsolutePath());
        return loadResult;
    }

    // ------------------------------------------------------------ install

    private static void install(Context app, String abi, String expectedSha,
                                Progress progress) throws IOException {
        File dir = libraryDirectory(app, abi);
        if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) {
            throw new UnavailableException(UnavailableException.Reason.STORAGE,
                    "Cannot create the Rive runtime directory.");
        }
        File cacheDir = new File(app.getCacheDir(), "rive-runtime");
        if (!cacheDir.isDirectory() && !cacheDir.mkdirs() && !cacheDir.isDirectory()) {
            throw new UnavailableException(UnavailableException.Reason.STORAGE,
                    "Cannot create the Rive download cache directory.");
        }
        File archive = new File(cacheDir,
                "rive-android-" + RiveRuntimeFiles.VERSION + ".aar");
        try {
            downloadVerifiedAar(cacheDir, archive, progress);
            checkCancelled("Rive");
            extractLibrary(archive, abi, dir, expectedSha);
        } finally {
            deleteQuietly(archive);
        }
    }

    private static void downloadVerifiedAar(File dir, File dest, Progress progress)
            throws IOException {
        File partial = new File(dir, dest.getName() + ".part");
        IOException last = null;
        for (int attempt = 1; attempt <= 2; attempt++) {
            HttpURLConnection connection = null;
            try {
                checkCancelled("Rive");
                URL url = new URL(RiveRuntimeFiles.AAR_URL);
                for (int redirect = 0; redirect <= 5; redirect++) {
                    if (!"https".equalsIgnoreCase(url.getProtocol())) {
                        throw new IOException("Rive download requires HTTPS");
                    }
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
                            throw new IOException("Too many Rive download redirects");
                        }
                        URL next = new URL(url, location);
                        if (!"https".equalsIgnoreCase(next.getProtocol())
                                || !isMavenHost(next.getHost())) {
                            throw new IOException("Rive download redirected to an untrusted host");
                        }
                        url = next;
                        continue;
                    }
                    if (status != 200) throw new IOException("Server returned HTTP " + status);
                    break;
                }
                // getContentLengthLong requires API 24; the pinned AAR fits an int.
                long announced = connection.getContentLength();
                if (announced >= 0 && announced != RiveRuntimeFiles.AAR_SIZE) {
                    throw new IOException("Unexpected Rive download size");
                }
                if (announced > 0 && dir.getUsableSpace() < announced + 2L * 1024 * 1024) {
                    throw new UnavailableException(UnavailableException.Reason.STORAGE,
                            "Not enough free storage to download the Rive runtime.");
                }
                MessageDigest digest = HashUtil.newSha256();
                long bytes = 0;
                try (InputStream in = new BufferedInputStream(connection.getInputStream());
                     FileOutputStream out = new FileOutputStream(partial)) {
                    byte[] buffer = new byte[64 * 1024];
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        checkCancelled("Rive");
                        bytes += read;
                        if (bytes > RiveRuntimeFiles.AAR_SIZE) {
                            throw new IOException("Rive download exceeds size limit");
                        }
                        out.write(buffer, 0, read);
                        digest.update(buffer, 0, read);
                        if (progress != null) {
                            progress.update(bytes, RiveRuntimeFiles.AAR_SIZE);
                        }
                    }
                    out.getFD().sync();
                }
                if (bytes != RiveRuntimeFiles.AAR_SIZE) {
                    throw new IOException("Rive download was incomplete");
                }
                if (!RiveRuntimeFiles.AAR_SHA256.equals(HashUtil.toHex(digest.digest()))) {
                    deleteQuietly(partial);
                    throw new UnavailableException(UnavailableException.Reason.INTEGRITY,
                            "The downloaded Rive package failed its integrity check "
                                    + "and was discarded.");
                }
                deleteQuietly(dest);
                if (!partial.renameTo(dest)) {
                    throw new IOException("Could not store the Rive package");
                }
                return;
            } catch (SocketTimeoutException e) {
                // Subclass of InterruptedIOException: must precede it. A
                // timeout is retryable; a true interrupt (below) is not.
                last = e;
                if (attempt == 2) {
                    throw new UnavailableException(UnavailableException.Reason.DOWNLOAD,
                            "The Rive runtime download timed out. "
                                    + "Check the connection and try again.", e);
                }
            } catch (InterruptedIOException e) {
                deleteQuietly(partial);
                throw e;
            } catch (UnavailableException e) {
                deleteQuietly(partial);
                throw e;
            } catch (UnknownHostException | java.net.ConnectException e) {
                last = e;
                if (attempt == 2) {
                    throw new UnavailableException(UnavailableException.Reason.DOWNLOAD,
                            "Rive runtime is needed to play this file and is not downloaded "
                                    + "yet. No network connection is available; "
                                    + "connect and try again.", e);
                }
            } catch (IOException e) {
                last = e;
                if (attempt == 2) {
                    throw new UnavailableException(UnavailableException.Reason.DOWNLOAD,
                            "Could not download the Rive runtime: " + e.getMessage()
                                    + ". Check the connection and try again.", e);
                }
            } finally {
                if (connection != null) connection.disconnect();
                if (attempt == 2) deleteQuietly(partial);
            }
        }
        throw new UnavailableException(UnavailableException.Reason.DOWNLOAD,
                "Could not download the Rive runtime.", last);
    }

    private static void extractLibrary(File archive, String abi, File destDir,
                                       String expectedSha) throws IOException {
        String entryPath = RiveRuntimeFiles.aarEntryForAbi(abi);
        File dest = new File(destDir, RiveRuntimeFiles.LIB_NAME);
        // Staging in the destination directory so the final rename is atomic.
        File staging = new File(destDir, RiveRuntimeFiles.LIB_NAME + ".part");
        boolean found = false;
        try (ZipInputStream zip = new ZipInputStream(
                new BufferedInputStream(new FileInputStream(archive)))) {
            ZipEntry entry;
            byte[] buffer = new byte[64 * 1024];
            while ((entry = zip.getNextEntry()) != null) {
                // Exact allowlist: never use an archive-supplied path as an output path.
                if (!entryPath.equals(entry.getName())) continue;
                if (found || entry.isDirectory()) {
                    deleteQuietly(staging);
                    throw new UnavailableException(UnavailableException.Reason.INTEGRITY,
                            "The Rive package contains a duplicate or invalid library.");
                }
                found = true;
                MessageDigest digest = HashUtil.newSha256();
                long bytes = 0;
                try (FileOutputStream out = new FileOutputStream(staging)) {
                    int read;
                    while ((read = zip.read(buffer)) != -1) {
                        checkCancelled("Rive");
                        bytes += read;
                        if (bytes > 64L * 1024 * 1024) {
                            throw new IOException("Rive library exceeds size limit");
                        }
                        out.write(buffer, 0, read);
                        digest.update(buffer, 0, read);
                    }
                    out.getFD().sync();
                }
                if (bytes == 0 || !expectedSha.equals(HashUtil.toHex(digest.digest()))) {
                    deleteQuietly(staging);
                    throw new UnavailableException(UnavailableException.Reason.INTEGRITY,
                            "The Rive library failed its integrity check and was discarded.");
                }
                break;
            }
        } catch (UnavailableException e) {
            deleteQuietly(staging);
            throw e;
        } catch (InterruptedIOException e) {
            deleteQuietly(staging);
            throw e;
        } catch (IOException e) {
            deleteQuietly(staging);
            throw new UnavailableException(UnavailableException.Reason.INTEGRITY,
                    "The Rive package is corrupted and was discarded. Try again.", e);
        }
        if (!found) {
            throw new UnavailableException(UnavailableException.Reason.UNSUPPORTED_ABI,
                    "The Rive package does not contain a library for this device (" + abi + ").");
        }
        if (!RiveRuntimeFiles.looksLikeElf(staging)) {
            deleteQuietly(staging);
            throw new UnavailableException(UnavailableException.Reason.INTEGRITY,
                    "The Rive library is not a valid ELF object and was discarded.");
        }
        deleteQuietly(dest);
        if (!staging.renameTo(dest)) {
            deleteQuietly(staging);
            throw new UnavailableException(UnavailableException.Reason.STORAGE,
                    "Could not store the Rive library in app storage.");
        }
    }

    // ------------------------------------------------------------ helpers

    static File libraryDirectory(Context context, String abi) {
        return new File(new File(new File(context.getNoBackupFilesDir(), "rive"),
                RiveRuntimeFiles.VERSION), abi);
    }

    static File libraryFile(Context context, String abi) {
        return new File(libraryDirectory(context, abi), RiveRuntimeFiles.LIB_NAME);
    }

    public static File makeReadOnly(File file, String libraryKind) throws IOException {
        // Android 14+ only allows dynamically loaded code that is read-only.
        try {
            Os.chmod(file.getAbsolutePath(), 0444);
        } catch (Exception ignored) {
            // Fall back to File#setReadOnly below.
        }
        if (file.canWrite() && !file.setReadOnly()) {
            throw new UnavailableException(UnavailableException.Reason.STORAGE,
                    "Cannot mark the downloaded " + libraryKind
                            + " library read-only before loading it.");
        }
        if (file.canWrite()) {
            throw new UnavailableException(UnavailableException.Reason.STORAGE,
                    "The downloaded " + libraryKind
                            + " library is still writable; refusing to load it.");
        }
        return file;
    }

    private static boolean isMavenHost(String host) {
        return "repo1.maven.org".equalsIgnoreCase(host)
                || "repo.maven.apache.org".equalsIgnoreCase(host);
    }

    public static void checkCancelled(String label) throws InterruptedIOException {
        // isInterrupted (not Thread.interrupted) preserves the flag for callers.
        if (Thread.currentThread().isInterrupted()) {
            throw new InterruptedIOException(label + " download cancelled");
        }
    }

}
