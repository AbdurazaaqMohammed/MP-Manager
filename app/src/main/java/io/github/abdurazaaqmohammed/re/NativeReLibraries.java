package io.github.abdurazaaqmohammed.re;

import android.app.Activity;
import android.content.Context;
import android.os.Build;
import android.system.Os;
import android.util.Log;
import androidx.annotation.StringRes;

import androidx.appcompat.app.AlertDialog;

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
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.Future;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.re.decompile.GhidraDecompiler;
import io.github.abdurazaaqmohammed.re.disasm.CapstoneBridge;import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.hash.HashUtil;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.ui.viewer.rive.RiveViewerActivity;

/**
 * Runtime provisioning for the optional Capstone and Ghidra native libraries,
 * modelled on {@code RiveRuntimeLibs}.
 *
 * <p>Only the Java facades stay in the APK ({@code libmp_capstone_jni.so} and
 * {@code libmp_ghidra.so} are excluded in {@code app/build.gradle}, and the
 * AArch64 SLEIGH specs are no longer bundled as assets). On first use in the
 * native RE hub, after the user consents, the pinned per-ABI
 * {@code native-re-<abi>.zip} is downloaded from the {@code native-tools-v1}
 * GitHub release over HTTPS, verified against embedded SHA-256 digests (the
 * zip and every extracted file), cached read-only under
 * {@code noBackupFilesDir/native-re/<abi>/} and loaded from there.</p>
 *
 * <p>Dev builds that still bundle the libraries keep working: a
 * {@code System.loadLibrary} fast path per library reports
 * {@link LoadResult#LOADED_BUNDLED}. The Ghidra core exists only on the
 * 64-bit ABIs; on 32-bit ABIs {@link #ensureLoaded} still succeeds for
 * Capstone with {@link #isGhidraLoaded()} false, matching the previous
 * packaged behaviour.</p>
 *
 * <p>All disk, download and native-load operations must run off the main
 * thread. Callers that have no Android context (or simply check the loaded
 * flags) never trigger a download: the pure-Java decoder and the structural
 * pseudocode views remain the fallback, exactly as when the bundled libraries
 * were absent.</p>
 */
public final class NativeReLibraries {

    private static final String TAG = "NativeReLibraries";

    /** How the native libraries became available in this process. */
    public enum LoadResult {
        /** Loaded by name from the APK (bundled dev builds). */
        LOADED_BUNDLED,
        /** Loaded from the verified per-ABI download. */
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

    private static volatile boolean capstoneLoaded;
    private static volatile boolean ghidraLoaded;
    private static volatile LoadResult loadResult;
    // A failed native load cannot safely be replaced in this process (RiveRuntimeLibs model).
    private static Throwable capstoneLoadFailure;
    private static Throwable ghidraLoadFailure;

    private NativeReLibraries() {
    }

    /** True once the Capstone bridge library is loaded in this process. */
    public static boolean isLoaded() {
        return capstoneLoaded;
    }

    public static boolean isCapstoneLoaded() {
        return capstoneLoaded;
    }

    /** True once the Ghidra decompiler core is loaded (never on 32-bit ABIs). */
    public static boolean isGhidraLoaded() {
        return ghidraLoaded;
    }

    /** Alias of {@link #isGhidraLoaded()} for call-site readability. */
    public static boolean ghidraAvailable() {
        return ghidraLoaded;
    }

    private static String deviceAbi() {
        return NativeReFiles.chooseAbi(Build.SUPPORTED_ABIS);
    }

    /**
     * Cheap existence hint only (no hash re-verification, like
     * {@code RiveRuntimeLibs.isInstalled}); {@link #ensureLoaded} always
     * verifies the downloaded files before loading them.
     */
    public static boolean isInstalled(Context context) {
        if (context == null) return false;
        String abi = deviceAbi();
        if (abi == null) return false;
        if (!capstoneLibraryFile(context.getApplicationContext(), abi).isFile()) return false;
        if (!NativeReFiles.supportsGhidra(abi)) return true;
        if (!ghidraLibraryFile(context.getApplicationContext(), abi).isFile()) return false;
        File specs = ghidraSpecsDirectory(context.getApplicationContext(), abi);
        for (String name : NativeReFiles.SPEC_FILES) {
            if (!new File(specs, name).isFile()) return false;
        }
        return true;
    }

    public static LoadResult ensureLoaded(Context context, boolean allowDownload)
            throws IOException {
        return ensureLoaded(context, allowDownload, null);
    }

    /**
     * Ensures the Capstone library (and, on 64-bit ABIs, the Ghidra core) is
     * loaded in this process. Success is defined by Capstone loading; a Ghidra
     * load failure is recorded and leaves {@link #isGhidraLoaded()} false so
     * callers keep using the structural pseudocode fallback.
     *
     * @return how the Capstone library became available in this process
     * @throws UnavailableException with a user-readable message and a
     *         {@link UnavailableException.Reason} when Capstone is unavailable
     * @throws InterruptedIOException when the calling thread is interrupted
     *         (download cancellation); the interrupt flag is preserved
     */
    public static synchronized LoadResult ensureLoaded(Context context, boolean allowDownload,
                                                       Progress progress) throws IOException {
        checkCancelled();
        if (capstoneLoaded) return currentResult();
        if (capstoneLoadFailure != null) {
            throw new UnavailableException(UnavailableException.Reason.LOAD,
                    "Native RE libraries could not load. Restart the app before retrying.",
                    capstoneLoadFailure);
        }

        // Bundled fast path (dev builds whose APK still carries the libraries).
        try {
            System.loadLibrary("mp_capstone_jni");
            if (CapstoneBridge.initAfterLoad()) {
                capstoneLoaded = true;
                loadResult = LoadResult.LOADED_BUNDLED;
            }
        } catch (UnsatisfiedLinkError | SecurityException bundled) {
            // Not packaged (the normal case) - provision below.
        }
        String abi = deviceAbi();
        if (abi != null && NativeReFiles.supportsGhidra(abi) && !ghidraLoaded
                && ghidraLoadFailure == null) {
            try {
                System.loadLibrary("mp_ghidra");
                if (GhidraDecompiler.initAfterLoad()) ghidraLoaded = true;
            } catch (UnsatisfiedLinkError | SecurityException bundled) {
                // Not packaged - provision below.
            }
        }
        if (capstoneLoaded) {
            // Bundled Capstone is the success criterion. On a 64-bit dev build
            // whose bundled Ghidra core is missing, a download is still worth
            // doing when the caller allows it, so the decompiler comes along.
            boolean ghidraMissing = abi != null && NativeReFiles.supportsGhidra(abi)
                    && !ghidraLoaded && ghidraLoadFailure == null;
            if (!ghidraMissing || !allowDownload || context == null) {
                return currentResult();
            }
        }

        if (context == null) {
            throw new UnavailableException(UnavailableException.Reason.NOT_DOWNLOADED,
                    "Native RE libraries are not downloaded yet and cannot be downloaded "
                            + "without an application context.");
        }
        Context app = context.getApplicationContext();
        Map<String, String> expected = abi == null ? null : NativeReFiles.expectedEntries(abi);
        if (abi == null || expected == null) {
            throw new UnavailableException(UnavailableException.Reason.UNSUPPORTED_ABI,
                    "Native RE libraries are not available for this device's CPU architecture ("
                            + joinAbis(Build.SUPPORTED_ABIS) + ").");
        }
        if (!verifiedInstalled(app, abi, expected)) {
            if (!allowDownload) {
                // Discard a corrupt/stale Capstone file so isInstalled() stops
                // claiming success-by-existence and the next entry prompts again.
                deleteQuietly(capstoneLibraryFile(app, abi));
                throw new UnavailableException(UnavailableException.Reason.NOT_DOWNLOADED,
                        "Native RE libraries are not downloaded yet.");
            }
            install(app, abi, expected, progress);
        }
        loadFromDisk(app, abi);
        return currentResult();
    }

    private static LoadResult currentResult() {
        LoadResult result = loadResult;
        return result != null ? result : LoadResult.LOADED_BUNDLED;
    }

    private static void loadFromDisk(Context app, String abi) throws IOException {
        if (!capstoneLoaded) {
            File capstone = capstoneLibraryFile(app, abi);
            makeReadOnly(capstone);
            checkCancelled();
            try {
                System.load(capstone.getAbsolutePath());
                if (!CapstoneBridge.initAfterLoad()) {
                    throw new UnsatisfiedLinkError(
                            "libmp_capstone_jni.so does not export the expected JNI methods");
                }
            } catch (UnsatisfiedLinkError | SecurityException e) {
                capstoneLoadFailure = e;
                throw new UnavailableException(UnavailableException.Reason.LOAD,
                        "Native RE libraries were downloaded and verified but Capstone "
                                + "could not be loaded on this device. "
                                + "Restart the app before retrying.", e);
            }
            capstoneLoaded = true;
            loadResult = LoadResult.LOADED_DOWNLOADED;
            Log.i(TAG, "Capstone loaded from " + capstone.getAbsolutePath());
        }
        if (NativeReFiles.supportsGhidra(abi) && !ghidraLoaded && ghidraLoadFailure == null) {
            File ghidra = ghidraLibraryFile(app, abi);
            try {
                makeReadOnly(ghidra);
                checkCancelled();
                System.load(ghidra.getAbsolutePath());
                if (GhidraDecompiler.initAfterLoad()) {
                    ghidraLoaded = true;
                    Log.i(TAG, "Ghidra core loaded from " + ghidra.getAbsolutePath());
                } else {
                    ghidraLoadFailure = new UnsatisfiedLinkError(
                            "libmp_ghidra.so reports an unsupported API version");
                    Log.e(TAG, "Ghidra core loaded but reports an unsupported API version");
                }
            } catch (InterruptedIOException e) {
                throw e;
            } catch (Exception | LinkageError e) {
                // Best effort: Capstone already loaded, so the entry flow still
                // succeeds and decompilation keeps its pseudocode fallback.
                ghidraLoadFailure = e;
                Log.e(TAG, "Ghidra core could not be loaded; decompilation will fall back", e);
            }
        }
        if (loadResult == null) loadResult = LoadResult.LOADED_DOWNLOADED;
    }

    // ------------------------------------------------------------ install

    private static void install(Context app, String abi, Map<String, String> expected,
                                Progress progress) throws IOException {
        File dir = installDirectory(app, abi);
        if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) {
            throw new UnavailableException(UnavailableException.Reason.STORAGE,
                    "Cannot create the native RE libraries directory.");
        }
        File cacheDir = new File(app.getCacheDir(), "native-re");
        if (!cacheDir.isDirectory() && !cacheDir.mkdirs() && !cacheDir.isDirectory()) {
            throw new UnavailableException(UnavailableException.Reason.STORAGE,
                    "Cannot create the native RE download cache directory.");
        }
        File archive = new File(cacheDir, NativeReFiles.zipFileNameForAbi(abi));
        try {
            downloadVerifiedZip(cacheDir, archive, abi, progress);
            checkCancelled();
            extractEntries(archive, abi, dir, expected);
        } finally {
            deleteQuietly(archive);
        }
    }

    private static void downloadVerifiedZip(File dir, File dest, String abi, Progress progress)
            throws IOException {
        String expectedSha = NativeReFiles.zipSha256ForAbi(abi);
        long expectedSize = NativeReFiles.zipSizeForAbi(abi);
        String urlText = NativeReFiles.zipUrlForAbi(abi);
        File partial = new File(dir, dest.getName() + ".part");
        IOException last = null;
        for (int attempt = 1; attempt <= 2; attempt++) {
            HttpURLConnection connection = null;
            try {
                checkCancelled();
                URL url = new URL(urlText);
                for (int redirect = 0; redirect <= 5; redirect++) {
                    if (!"https".equalsIgnoreCase(url.getProtocol())) {
                        throw new IOException("Native RE download requires HTTPS");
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
                            throw new IOException("Too many native RE download redirects");
                        }
                        URL next = new URL(url, location);
                        if (!"https".equalsIgnoreCase(next.getProtocol())
                                || !isTrustedDownloadHost(next.getHost())) {
                            throw new IOException(
                                    "Native RE download redirected to an untrusted host");
                        }
                        url = next;
                        continue;
                    }
                    if (status != 200) throw new IOException("Server returned HTTP " + status);
                    break;
                }
                // getContentLengthLong requires API 24; the pinned zips fit an int.
                long announced = connection.getContentLength();
                if (announced >= 0 && announced != expectedSize) {
                    throw new IOException("Unexpected native RE download size");
                }
                if (announced > 0 && dir.getUsableSpace() < announced + 2L * 1024 * 1024) {
                    throw new UnavailableException(UnavailableException.Reason.STORAGE,
                            "Not enough free storage to download the native RE libraries.");
                }
                MessageDigest digest = newSha256();
                long bytes = 0;
                try (InputStream in = new BufferedInputStream(connection.getInputStream());
                     FileOutputStream out = new FileOutputStream(partial)) {
                    byte[] buffer = new byte[64 * 1024];
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        checkCancelled();
                        bytes += read;
                        if (bytes > expectedSize) {
                            throw new IOException("Native RE download exceeds size limit");
                        }
                        out.write(buffer, 0, read);
                        digest.update(buffer, 0, read);
                        if (progress != null) progress.update(bytes, expectedSize);
                    }
                    out.getFD().sync();
                }
                if (bytes != expectedSize) {
                    throw new IOException("Native RE download was incomplete");
                }
                if (!expectedSha.equals(HashUtil.toHex(digest.digest()))) {
                    deleteQuietly(partial);
                    throw new UnavailableException(UnavailableException.Reason.INTEGRITY,
                            "The downloaded native RE package failed its integrity check "
                                    + "and was discarded.");
                }
                deleteQuietly(dest);
                if (!partial.renameTo(dest)) {
                    throw new IOException("Could not store the native RE package");
                }
                return;
            } catch (SocketTimeoutException e) {
                // Subclass of InterruptedIOException: must precede it. A
                // timeout is retryable; a true interrupt (below) is not.
                last = e;
                if (attempt == 2) {
                    throw new UnavailableException(UnavailableException.Reason.DOWNLOAD,
                            "The native RE library download timed out. "
                                    + "Check the connection and try again.", e);
                }
            } catch (TransferCancelledException e) {
                deleteQuietly(partial);
                Thread.currentThread().interrupt();
                InterruptedIOException cancelled = new InterruptedIOException(
                        "Native RE download cancelled");
                cancelled.initCause(e);
                throw cancelled;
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
                            "Native RE libraries are needed for full-speed disassembly "
                                    + "and are not downloaded yet. No network connection "
                                    + "is available; connect and try again.", e);
                }
            } catch (IOException e) {
                last = e;
                if (attempt == 2) {
                    throw new UnavailableException(UnavailableException.Reason.DOWNLOAD,
                            "Could not download the native RE libraries: " + e.getMessage()
                                    + ". Check the connection and try again.", e);
                }
            } finally {
                if (connection != null) connection.disconnect();
                if (attempt == 2) deleteQuietly(partial);
            }
        }
        throw new UnavailableException(UnavailableException.Reason.DOWNLOAD,
                "Could not download the native RE libraries.", last);
    }

    private static void extractEntries(File archive, String abi, File destDir,
                                       Map<String, String> expected) throws IOException {
        Set<String> found = new java.util.HashSet<>();
        try (ZipInputStream zip = new ZipInputStream(
                new BufferedInputStream(new FileInputStream(archive)))) {
            ZipEntry entry;
            byte[] buffer = new byte[64 * 1024];
            while ((entry = zip.getNextEntry()) != null) {
                // Exact allowlist: never use an archive-supplied path as an output path.
                String entryName = entry.getName();
                String expectedSha = expected.get(entryName);
                if (expectedSha == null) continue;
                if (entry.isDirectory() || !found.add(entryName)) {
                    throw new UnavailableException(UnavailableException.Reason.INTEGRITY,
                            "The native RE package contains a duplicate or invalid entry.");
                }
                File dest = new File(destDir, entryName);
                File parent = dest.getParentFile();
                if (parent != null && !parent.isDirectory()
                        && !parent.mkdirs() && !parent.isDirectory()) {
                    throw new UnavailableException(UnavailableException.Reason.STORAGE,
                            "Could not create the native RE libraries directory.");
                }
                // Staging in the destination directory so the final rename is atomic.
                File staging = new File(parent, dest.getName() + ".part");
                try {
                    MessageDigest digest = newSha256();
                    long bytes = 0;
                    try (FileOutputStream out = new FileOutputStream(staging)) {
                        int read;
                        while ((read = zip.read(buffer)) != -1) {
                            checkCancelled();
                            bytes += read;
                            if (bytes > 64L * 1024 * 1024) {
                                throw new IOException("Native RE entry exceeds size limit");
                            }
                            out.write(buffer, 0, read);
                            digest.update(buffer, 0, read);
                        }
                        out.getFD().sync();
                    }
                    if (bytes == 0 || !expectedSha.equals(HashUtil.toHex(digest.digest()))) {
                        deleteQuietly(staging);
                        throw new UnavailableException(UnavailableException.Reason.INTEGRITY,
                                "A file in the native RE package failed its integrity "
                                        + "check and was discarded.");
                    }
                    if (entryName.endsWith(".so")
                            && !NativeReFiles.looksLikeElf(staging)) {
                        deleteQuietly(staging);
                        throw new UnavailableException(UnavailableException.Reason.INTEGRITY,
                                "A library in the native RE package is not a valid ELF "
                                        + "object and was discarded.");
                    }
                    deleteQuietly(dest);
                    if (!staging.renameTo(dest)) {
                        deleteQuietly(staging);
                        throw new UnavailableException(UnavailableException.Reason.STORAGE,
                                "Could not store a file from the native RE package.");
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
                            "The native RE package is corrupted and was discarded. "
                                    + "Try again.", e);
                }
            }
        } catch (UnavailableException e) {
            throw e;
        } catch (InterruptedIOException e) {
            throw e;
        } catch (IOException e) {
            throw new UnavailableException(UnavailableException.Reason.INTEGRITY,
                    "The native RE package is corrupted and was discarded. Try again.", e);
        }
        if (!found.equals(expected.keySet())) {
            throw new UnavailableException(UnavailableException.Reason.INTEGRITY,
                    "The native RE package does not contain the expected files for this "
                            + "device (" + abi + ").");
        }
    }

    private static boolean verifiedInstalled(Context app, String abi,
                                             Map<String, String> expected) {
        File dir = installDirectory(app, abi);
        for (Map.Entry<String, String> entry : expected.entrySet()) {
            File file = new File(dir, entry.getKey());
            if (!NativeReFiles.matches(file, entry.getValue())) return false;
            if (entry.getKey().endsWith(".so") && !NativeReFiles.looksLikeElf(file)) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------ entry prompt

    /**
     * First-use gate for the native RE hub (the single prompt entry point):
     * runs {@code proceed} immediately when Capstone is already loaded, loads
     * an already-downloaded copy silently on IO when installed-but-not-loaded,
     * otherwise asks for download consent first. Declining, cancelling or a
     * failed download all run {@code proceed} so the caller continues with
     * the pure-Java decoder / structural pseudocode fallback.
     *
     * <p>The caller is responsible for invoking this once per entry (the hub
     * activity guards re-analysis etc. with its own once-per-instance flag),
     * so a decline never re-prompts mid-session.</p>
     */
    // Anchored at the host bottom bar when the host has one; hosts
    // without one fall through to MpFeedback's unanchored path.
    private static void feedback(Activity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private static void feedback(Activity activity, @StringRes int messageRes) {
        feedback(activity, activity.getString(messageRes));
    }

    public static void ensureAtEntry(Activity activity, Runnable proceed) {
        if (proceed == null) return;
        if (activity == null || activity.isFinishing() || activity.isDestroyed()
                || capstoneLoaded) {
            proceed.run();
            return;
        }
        String abi = deviceAbi();
        if (abi == null) {
            proceed.run();
            return;
        }
        if (isInstalled(activity)) {
            Context app = activity.getApplicationContext();
            AppExecutors.io().execute(() -> {
                try {
                    ensureLoaded(app, false, null);
                } catch (Exception | LinkageError ignored) {
                    // Fallback path in the caller handles the missing library.
                }
                AppExecutors.runOnUiIfAlive(activity, proceed);
            });
            return;
        }
        long size = NativeReFiles.zipSizeForAbi(abi);
        String sizeLabel = String.format(Locale.US, "%.1f", size / (1024.0 * 1024.0));
        AtomicBoolean proceeded = new AtomicBoolean(false);
        Runnable proceedOnce = () -> {
            if (proceeded.compareAndSet(false, true)) proceed.run();
        };
        Runnable showConsent = () -> {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                    .setTitle(activity.getString(R.string.re_native_download_title))
                    .setMessage(activity.getString(R.string.re_native_download_message, sizeLabel))
                    .setNegativeButton(activity.getString(R.string.re_native_continue_without),
                            (d, which) -> proceedOnce.run())
                    .setPositiveButton(activity.getString(R.string.download),
                            (d, which) -> downloadAtEntry(activity, proceedOnce)));
            dialog.setOnCancelListener(d -> proceedOnce.run());
            AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
            AppFont.applyTo(dialog.findViewById(android.R.id.message));
            AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
            AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        };
        // The hub calls this from onCreate (via openPath); post until the
        // window is attached instead of showing the dialog during create
        // (same pattern as RiveViewerActivity.load()).
        if (activity.getWindow() != null && activity.getWindow().getDecorView() != null) {
            activity.getWindow().getDecorView().post(showConsent);
        } else {
            showConsent.run();
        }
    }

    private static void downloadAtEntry(Activity activity, Runnable proceedOnce) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            proceedOnce.run();
            return;
        }
        Context app = activity.getApplicationContext();
        String abi = deviceAbi();
        long total = abi == null ? 0L : NativeReFiles.zipSizeForAbi(abi);
        ProgressManager progress = new ProgressManager(activity, false);
        progress.setControllable(true);
        progress.setConfirmCancel(false);
        progress.setText(activity.getString(R.string.re_native_download_title));
        if (total > 0) progress.setBytes(0, total);
        AtomicReference<Thread> worker = new AtomicReference<>();
        // ProgressManager cancellation only flips its TransferControl flag, so
        // bridge it to a thread interrupt that ensureLoaded polls per chunk;
        // pausing is honoured by checkpoint() in the progress callback below.
        progress.control().addListener(new TransferControl.Listener() {
            @Override
            public void onCancel() {
                Thread thread = worker.get();
                if (thread != null) thread.interrupt();
            }
        });
        progress.show();
        Future<?> future = AppExecutors.io().submit(() -> {
            worker.set(Thread.currentThread());
            boolean cancelled = false;
            boolean failed = false;
            try {
                ensureLoaded(app, true, (done, tot) -> {
                    progress.setBytes(done, tot);
                    try {
                        progress.control().checkpoint();
                    } catch (TransferCancelledException e) {
                        Thread.currentThread().interrupt();
                        throw e;
                    }
                });
            } catch (InterruptedIOException e) {
                cancelled = true;
            } catch (Exception | LinkageError e) {
                cancelled = Thread.currentThread().isInterrupted();
                failed = !cancelled;
            } finally {
                progress.onFinished();
                progress.dismiss();
            }
            final boolean wasCancelled = cancelled;
            final boolean downloadFailed = failed;
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (downloadFailed && !wasCancelled) {
                    feedback(activity, R.string.re_native_download_failed);
                }
                proceedOnce.run();
            });
        });
        progress.bindFuture(future);
    }

    // ------------------------------------------------------------ helpers

    public static File installDirectory(Context context, String abi) {
        return new File(new File(context.getNoBackupFilesDir(), "native-re"), abi);
    }

    public static File capstoneLibraryFile(Context context, String abi) {
        return new File(installDirectory(context, abi), NativeReFiles.CAPSTONE_LIB_NAME);
    }

    public static File ghidraLibraryFile(Context context, String abi) {
        return new File(installDirectory(context, abi), NativeReFiles.GHIDRA_LIB_NAME);
    }

    /** Directory holding the four downloaded SLEIGH spec files for an ABI. */
    public static File ghidraSpecsDirectory(Context context, String abi) {
        return new File(installDirectory(context, abi), "ghidra");
    }

    /** Specs directory for this device's ABI, or null when the ABI is unsupported. */
    public static File ghidraSpecsDirectory(Context context) {
        if (context == null) return null;
        String abi = deviceAbi();
        return abi == null ? null
                : ghidraSpecsDirectory(context.getApplicationContext(), abi);
    }

    private static File makeReadOnly(File file) throws IOException {
        // Android 14+ only allows dynamically loaded code that is read-only.
        try {
            Os.chmod(file.getAbsolutePath(), 0444);
        } catch (Exception ignored) {
            // Fall back to File#setReadOnly below.
        }
        if (file.canWrite() && !file.setReadOnly()) {
            throw new UnavailableException(UnavailableException.Reason.STORAGE,
                    "Cannot mark the downloaded native library read-only before loading it.");
        }
        if (file.canWrite()) {
            throw new UnavailableException(UnavailableException.Reason.STORAGE,
                    "The downloaded native library is still writable; refusing to load it.");
        }
        return file;
    }

    private static boolean isTrustedDownloadHost(String host) {
        return "github.com".equalsIgnoreCase(host)
                || "objects.githubusercontent.com".equalsIgnoreCase(host)
                || "release-assets.githubusercontent.com".equalsIgnoreCase(host);
    }

    private static String joinAbis(String[] abis) {
        StringBuilder sb = new StringBuilder();
        if (abis != null) {
            for (String abi : abis) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(abi);
            }
        }
        return sb.toString();
    }

    private static MessageDigest newSha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static void checkCancelled() throws InterruptedIOException {
        // isInterrupted (not Thread.interrupted) preserves the flag for callers.
        if (Thread.currentThread().isInterrupted()) {
            throw new InterruptedIOException("Native RE download cancelled");
        }
    }

    private static void deleteQuietly(File file) {
        if (file != null && file.exists() && !file.delete()) {
            file.deleteOnExit();
        }
    }
}
