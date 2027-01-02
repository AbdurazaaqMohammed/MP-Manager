package io.github.abdurazaaqmohammed.feature.system.linux;

import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructStat;

import org.cortex.terminal.pty.PtyNative;

import io.github.abdurazaaqmohammed.data.system.linux.TerminalHistoryFileAdapter;
import io.github.abdurazaaqmohammed.domain.system.linux.CortexRootfsPaths;
import io.github.abdurazaaqmohammed.domain.system.linux.TerminalHistory;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.GZIPInputStream;

/**
 * Backs the whole Cortex terminal environment up into a single {@code .tar.gz} document and
 * restores it again: the rootfs tree with everything the user installed, the command history
 * and the terminal preferences.
 *
 * <p>Backup streams the archive straight into the document the user picked through the storage
 * access framework, so no second copy of the rootfs is needed on the device. Restore gunzips the
 * picked document to a plain tar and hands it to {@code libcortex-pty.so}, the same extractor the
 * base image install uses, which keeps modes and symbolic links exactly consistent with a fresh
 * install. The current rootfs is parked in {@code rootfs.previous} during the swap and restored
 * when the new tree is rejected, mirroring the install's own safety pattern.
 */
public final class CortexBackupManager {

    /** Where a backup or restore currently is. */
    public enum Phase {
        /** Reading the rootfs into the archive; progress counts uncompressed bytes. */
        BACKING_UP,
        /** Gunzipping the picked document; progress counts bytes written to the plain tar. */
        RESTORING,
        /** Swapping the extracted tree into place and restoring metadata. */
        SWAPPING,
        /** Finished successfully. */
        DONE,
        /** Stopped with an error; {@link Status#detail} says why. */
        FAILED
    }

    /** One progress report. Delivered on the worker thread. */
    public static final class Status {
        public final Phase phase;
        public final long progress;
        public final long total;
        public final String detail;

        Status(Phase phase, long progress, long total, String detail) {
            this.phase = phase;
            this.progress = progress;
            this.total = total;
            this.detail = detail;
        }

        /** Percentage, or -1 when the total is not known yet. */
        public int percent() {
            if (total <= 0) return -1;
            return (int) Math.max(0, Math.min(100, progress * 100 / total));
        }
    }

    public interface Listener {
        void onStatus(Status status);
    }

    /** Terminal preference storage shared with the terminal screen. */
    private static final String PREFS_TERMINAL = "cortex_terminal";
    private static final String PREF_FONT_SIZE = "cortex_terminal_font_size";
    private static final String RESTORE_TAR_NAME = "cortex-restore.tar";
    /** Decompressed tree plus plain tar, a few times the picked archive's size. */
    private static final int RESTORE_HEADROOM_FACTOR = 5;
    private static final int BUFFER = 65536;

    /** One backup or restore at a time for the whole app. */
    private static final CortexBackupManager SHARED = new CortexBackupManager();

    public static CortexBackupManager shared() {
        return SHARED;
    }

    private final ExecutorService worker = AppExecutors.io();
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean cancelled = new AtomicBoolean(false);
    private volatile Listener listener;

    /** Replaces the progress listener without starting a new operation. */
    public void setListener(Listener newListener) {
        listener = newListener;
    }

    /** Clears the progress listener only when it is still the given one. */
    public void clearListener(Listener oldListener) {
        if (listener == oldListener) {
            listener = null;
        }
    }

    public boolean isRunning() {
        return running.get();
    }

    /** Asks a running backup or restore to stop between entries. */
    public void cancel() {
        cancelled.set(true);
    }

    /** Reads permissions and link targets through the OS; defaults on any failure. */
    private static final CortexBackupArchive.FileAttributes OS_ATTRIBUTES =
            new CortexBackupArchive.FileAttributes() {
                @Override
                public String symlinkTarget(File file) {
                    try {
                        StructStat stat = Os.lstat(file.getAbsolutePath());
                        if ((stat.st_mode & OsConstants.S_IFMT) != OsConstants.S_IFLNK) return null;
                        return Os.readlink(file.getAbsolutePath());
                    } catch (ErrnoException | RuntimeException error) {
                        return null;
                    }
                }

                @Override
                public int permissions(File file) {
                    try {
                        return Os.lstat(file.getAbsolutePath()).st_mode & 07777;
                    } catch (ErrnoException | RuntimeException error) {
                        return -1;
                    }
                }
            };

    /**
     * Streams a backup of the installed rootfs, its history and preferences into the picked
     * document. Fails cleanly when an install or another backup is already running.
     */
    public void backup(Context context, Uri destination, Listener newListener) {
        start(context, newListener, app -> runBackup(app, destination));
    }

    /** Restores a previously picked backup document, replacing the current environment. */
    public void restore(Context context, Uri source, Listener newListener) {
        start(context, newListener, app -> runRestore(app, source));
    }

    private interface Step {
        void run(Context app) throws IOException;
    }

    private void start(Context context, Listener newListener, Step step) {
        listener = newListener;
        if (!running.compareAndSet(false, true)) {
            report(new Status(Phase.FAILED, 0, 0, "a backup or restore is already running"));
            return;
        }
        if (CortexRootfsManager.shared().isRunning()) {
            running.set(false);
            report(new Status(Phase.FAILED, 0, 0, "the rootfs install is running"));
            return;
        }
        cancelled.set(false);
        Context app = context.getApplicationContext();
        worker.execute(() -> {
            try {
                step.run(app);
            } catch (Throwable error) {
                report(new Status(Phase.FAILED, 0, 0, message(error)));
            } finally {
                running.set(false);
            }
        });
    }

    private void runBackup(Context app, Uri destination) throws IOException {
        if (!CortexRuntime.isRootfsInstalled(app)) {
            throw new IOException("no rootfs is installed to back up");
        }
        ContentResolver resolver = app.getContentResolver();
        File rootfs = CortexRuntime.rootfsDir(app);
        File cortexDir = CortexRuntime.cortexDir(app);
        File history = new File(app.getFilesDir(), "cortex_terminal_history");

        long total = treeSize(rootfs) + (history.isFile() ? history.length() : 0);
        Properties manifest = new Properties();
        manifest.setProperty("format", String.valueOf(CortexBackupArchive.FORMAT_VERSION));
        manifest.setProperty("created", String.valueOf(System.currentTimeMillis()));
        manifest.setProperty("abi", CortexRuntime.preferredAbi());
        Properties prefs = new Properties();
        prefs.setProperty(PREF_FONT_SIZE, String.valueOf(terminalPrefs(app)
                .getInt(PREF_FONT_SIZE, 12)));

        report(new Status(Phase.BACKING_UP, 0, total, null));
        try (OutputStream out = new BufferedOutputStream(resolver.openOutputStream(destination), BUFFER)) {
            if (out == null) throw new IOException("cannot write to the picked location");
            CortexBackupArchive.build(rootfs, history, propertiesText(manifest),
                    propertiesText(prefs), OS_ATTRIBUTES, out, total,
                    (bytes, readTotal) -> report(new Status(Phase.BACKING_UP, bytes, readTotal, null)),
                    cancelled);
        } catch (IOException error) {
            // Leave no half-written document behind when the provider supports deleting it.
            try {
                android.provider.DocumentsContract.deleteDocument(resolver, destination);
            } catch (Exception ignored) {
                // Some providers refuse deletion; the user can discard the document manually.
            }
            throw error;
        }
        report(new Status(Phase.DONE, 0, 0, null));
    }

    private void runRestore(Context app, Uri source) throws IOException {
        if (!CortexRuntime.isSupported() || !CortexRuntime.isRuntimeShipped(app)) {
            throw new IOException("this device cannot run Cortex's runtime");
        }
        ContentResolver resolver = app.getContentResolver();
        requireRestoreSpace(app, resolver, source);

        File cortexDir = CortexRuntime.cortexDir(app);
        if (!cortexDir.isDirectory() && !cortexDir.mkdirs() && !cortexDir.isDirectory()) {
            throw new IOException("cannot create " + cortexDir);
        }
        File tar = new File(cortexDir, RESTORE_TAR_NAME);
        File staging = CortexRootfsPaths.resolveInside(cortexDir, CortexRootfsPaths.STAGING_DIR_NAME);
        report(new Status(Phase.RESTORING, 0, 0, null));
        try {
            gunzip(resolver.openInputStream(source), tar);

            String manifest = CortexBackupArchive.readMetaEntry(tar, CortexBackupArchive.MANIFEST_ENTRY);
            if (manifest == null) {
                throw new IOException("the picked file is not a Cortex terminal backup");
            }
            Properties meta = new Properties();
            meta.load(new StringReader(manifest));
            String format = meta.getProperty("format");
            if (!String.valueOf(CortexBackupArchive.FORMAT_VERSION).equals(format)) {
                throw new IOException("backup format " + format
                        + " is not supported; make a fresh backup with this version");
            }
            String prefsText = CortexBackupArchive.readMetaEntry(tar, CortexBackupArchive.PREFS_ENTRY);
            String historyText = CortexBackupArchive.readMetaEntry(tar, CortexBackupArchive.HISTORY_ENTRY);

            deleteTree(staging);
            if (!staging.mkdirs() && !staging.isDirectory()) {
                throw new IOException("cannot create " + staging);
            }
            int status;
            try {
                status = PtyNative.extractTar(tar.getAbsolutePath(), staging.getAbsolutePath());
            } catch (LinkageError error) {
                throw new IOException("libcortex-pty.so could not be loaded", error);
            }
            if (status != 0) {
                throw new IOException("the backup archive was rejected by the extractor"
                        + " (status " + status + ")");
            }
            // The extractor only strips leading "/" and "./", so the archive's rootfs/ prefix
            // stays as a directory under staging; the tree to install is that child.
            File stagedRootfs = CortexRootfsPaths.resolveInside(staging, CortexBackupArchive.ROOTFS_ENTRY);
            if (!stagedRootfs.isDirectory()) {
                throw new IOException("the backup has no rootfs tree");
            }
            verify(stagedRootfs);

            report(new Status(Phase.SWAPPING, 0, 0, null));
            File target = CortexRuntime.rootfsDir(app);
            File previous = CortexRootfsPaths.resolveInside(cortexDir, CortexRootfsPaths.PREVIOUS_DIR_NAME);
            deleteTree(previous);
            boolean parked = false;
            if (target.exists() || CortexRuntime.isSymlink(target)) {
                if (!target.renameTo(previous)) throw new IOException("cannot move the old rootfs aside");
                parked = true;
            }
            if (!stagedRootfs.renameTo(target)) {
                if (parked) previous.renameTo(target);
                throw new IOException("cannot move the restored tree into place");
            }
            try {
                deleteTree(previous);
            } catch (IOException ignored) {
                // A leftover previous tree costs space; it does not break the restore.
            }
            restoreMetadata(app, historyText, prefsText);
        } finally {
            // A restore of a large environment leaves a large plain tar behind; drop it always,
            // including when validation rejects the archive.
            tar.delete();
            try {
                deleteTree(staging);
            } catch (IOException ignored) {
                // Failed attempts leave the staging tree behind; it costs space only.
            }
        }
        report(new Status(Phase.DONE, 0, 0, null));
    }

    /** Unpack safety: the restored tree must look like a rootfs Cortex can start. */
    private static void verify(File rootfs) throws IOException {
        if (!CortexRootfsPaths.resolveInside(rootfs, CortexRootfsPaths.OS_RELEASE_PATH).isFile()) {
            throw new IOException("the backup has no /etc/os-release");
        }
        if (!CortexRootfsPaths.resolveInside(rootfs, CortexRootfsPaths.SHELL_PATH).exists()) {
            throw new IOException("the backup has no /bin/sh");
        }
        if (!CortexRootfsPaths.resolveInside(rootfs, CortexRootfsPaths.APT_PATH).isFile()) {
            throw new IOException("the backup has no /usr/bin/apt");
        }
        for (String path : CortexRootfsPaths.executablePaths()) {
            File file = CortexRootfsPaths.resolveInside(rootfs, path);
            if (file.isFile() && !file.canExecute()) CortexRuntime.chmod(file, 0755);
        }
    }

    private static void restoreMetadata(Context app, String historyText, String prefsText) {
        if (historyText != null) {
            List<String> lines = new ArrayList<>();
            for (String line : historyText.split("\n")) {
                if (!line.isEmpty()) lines.add(line);
                if (lines.size() > TerminalHistory.MAX_HISTORY) lines.remove(0);
            }
            new TerminalHistoryFileAdapter(app.getFilesDir()).save(lines);
        }
        if (prefsText != null) {
            try {
                Properties prefs = new Properties();
                prefs.load(new StringReader(prefsText));
                String font = prefs.getProperty(PREF_FONT_SIZE);
                if (font != null) {
                    terminalPrefs(app).edit().putInt(PREF_FONT_SIZE, parseClamped(font)).apply();
                }
            } catch (Exception ignored) {
                // Preferences are optional in a backup; the terminal keeps its defaults.
            }
        }
    }

    private static int parseClamped(String value) {
        try {
            return Math.max(10, Math.min(18, Integer.parseInt(value.trim())));
        } catch (NumberFormatException error) {
            return 12;
        }
    }

    private static SharedPreferences terminalPrefs(Context app) {
        return app.getSharedPreferences(PREFS_TERMINAL, Context.MODE_PRIVATE);
    }

    private void gunzip(InputStream source, File tar) throws IOException {
        if (source == null) throw new IOException("cannot read the picked file");
        try (InputStream in = new BufferedInputStream(source, BUFFER);
             GZIPInputStream gzip = new GZIPInputStream(in, BUFFER);
             OutputStream out = new BufferedOutputStream(new FileOutputStream(tar), BUFFER)) {
            byte[] buffer = new byte[BUFFER];
            long written = 0;
            int read;
            while ((read = gzip.read(buffer, 0, buffer.length)) != -1) {
                if (cancelled.get()) throw new IOException("cancelled");
                out.write(buffer, 0, read);
                written += read;
                if (written % (32L * 1024 * 1024) < read) {
                    report(new Status(Phase.RESTORING, written, 0, null));
                }
            }
        } catch (IOException error) {
            tar.delete();
            throw cancelled.get() ? error : new IOException(
                    "the backup could not be decompressed: " + message(error), error);
        }
    }

    /** Fails early instead of dying inside the extract when space runs out mid-restore. */
    private static void requireRestoreSpace(Context app, ContentResolver resolver, Uri source)
            throws IOException {
        long archiveSize = 0;
        try (ParcelFileDescriptor fd = resolver.openFileDescriptor(source, "r")) {
            if (fd != null) archiveSize = fd.getStatSize();
        } catch (Exception ignored) {
            // Providers without a size report skip the check; the extract still reports failure.
        }
        if (archiveSize <= 0) return;
        long needed = archiveSize * RESTORE_HEADROOM_FACTOR;
        long available;
        try {
            available = new android.os.StatFs(
                    CortexRuntime.cortexDir(app).getAbsolutePath()).getAvailableBytes();
        } catch (RuntimeException ignored) {
            return;
        }
        if (available < needed) {
            throw new IOException("the restore needs about " + megabytes(needed)
                    + " MB free but only " + megabytes(available) + " MB is available");
        }
    }

    private static long treeSize(File dir) {
        File[] children = dir.listFiles();
        if (children == null) return 0;
        long total = 0;
        for (File child : children) {
            if (child.isDirectory() && !CortexRuntime.isSymlink(child)) total += treeSize(child);
            else if (child.isFile()) total += child.length();
        }
        return total;
    }

    private static void deleteTree(File file) throws IOException {
        if (file == null) return;
        if (CortexRuntime.isSymlink(file)) {
            CortexRuntime.deleteIfPresent(file);
            return;
        }
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) deleteTree(child);
        }
        if ((file.exists() || CortexRuntime.isSymlink(file)) && !file.delete()) {
            throw new IOException("cannot delete " + file);
        }
    }

    private static String propertiesText(Properties properties) {
        StringBuilder text = new StringBuilder();
        for (String name : properties.stringPropertyNames()) {
            text.append(name).append('=').append(properties.getProperty(name)).append('\n');
        }
        return text.toString();
    }

    private static long megabytes(long bytes) {
        return bytes / (1024L * 1024L);
    }

    private void report(Status status) {
        Listener current = listener;
        if (current != null) current.onStatus(status);
    }

    private static String message(Throwable error) {
        String text = error.getMessage();
        if (text == null || text.isEmpty()) return error.getClass().getSimpleName();
        return text;
    }
}
