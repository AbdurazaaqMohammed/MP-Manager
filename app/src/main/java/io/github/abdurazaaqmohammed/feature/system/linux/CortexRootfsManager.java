package io.github.abdurazaaqmohammed.feature.system.linux;

import android.content.Context;
import android.os.StatFs;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream;
import org.cortex.terminal.pty.PtyNative;

import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FilterInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.GZIPInputStream;

/**
 * Downloads and unpacks the Ubuntu base rootfs Cortex needs, once, on first use.
 *
 * <p>The rootfs is deliberately not shipped in the APK: the compressed archive is ~29 MB and
 * ~100 MB unpacked, far more than the runtime libraries themselves (~1 MB). Everything lands in
 * {@code getFilesDir()}, because Cortex refuses a rootfs on shared storage.
 *
 * <p>The archive is gunzipped here and then unpacked by {@code libcortex-pty.so}, which keeps the
 * symbolic links glibc needs, turns hard links into copies or links, refuses entries that lead out
 * of the directory, and restores the file modes. Doing that in Java would mean re-implementing all
 * of it, so the native side owns it. The archive is unpacked into a staging directory and only
 * moved into place once {@code /etc/os-release}, {@code /bin/sh} and {@code /usr/bin/apt} are
 * there, so a failed download never leaves a half rootfs behind.
 */
public final class CortexRootfsManager {

    /** Where the install currently is. */
    public enum Phase {
        /** Nothing started yet. */
        IDLE,
        /** Fetching the archive; {@link Status#progress} counts bytes. */
        DOWNLOADING,
        /** Checking the archive against the pinned SHA-256. */
        VERIFYING,
        /** Gunzipping and unpacking; {@link Status#progress} counts bytes written. */
        UNPACKING,
        /** Writing apt configuration and preparing the rootfs. */
        CONFIGURING,
        /** A usable rootfs is in place. */
        READY,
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

        /** Download percentage, or -1 when the server did not send a length. */
        public int percent() {
            if (total <= 0) {
                return -1;
            }
            long value = progress * 100 / total;
            return (int) Math.max(0, Math.min(100, value));
        }
    }

    public interface Listener {
        void onStatus(Status status);
    }

    /** Ubuntu base release this build is pinned to. */
    private static final String BASE_URL =
            "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/";

    private static final class Image {
        final String abi;
        final String archive;
        final String sha256;
        final long size;

        Image(String abi, String archive, String sha256, long size) {
            this.abi = abi;
            this.archive = archive;
            this.sha256 = sha256;
            this.size = size;
        }

        String url() {
            return BASE_URL + archive;
        }
    }

    private static final Image ARM64 = new Image(
            "arm64-v8a",
            "ubuntu-base-24.04.5-base-arm64.tar.gz",
            "a91d5a93010193712d346d761372b7c9db6dfcf093893161c64ca107f05914f2",
            29936675L);

    private static final Image ARMHF = new Image(
            "armeabi-v7a",
            "ubuntu-base-24.04.5-base-armhf.tar.gz",
            "4fcee4d278f1c5232e085a021a85e4c6cef3853557a88d98ff380b5e5d5841bb",
            27120839L);

    /**
     * Free space the unpack needs on top of the downloaded archive: the gunzipped tar and the tree
     * the extractor builds from it are ~96 MB each, plus room for the old rootfs during the swap.
     */
    private static final long UNPACK_HEADROOM = 224L * 1024 * 1024;

    /**
     * One install at a time for the whole app. The activity that started it can be recreated or
     * left behind while the download keeps running, so the state cannot live in the activity.
     */
    private static final CortexRootfsManager SHARED = new CortexRootfsManager();

    public static CortexRootfsManager shared() {
        return SHARED;
    }

    private final ExecutorService worker = AppExecutors.io();

    private final AtomicBoolean running = new AtomicBoolean(false);
    private volatile boolean cancelled;
    /** Last status handed out, so a recreated UI can pick the install up where it is. */
    private volatile Status lastStatus;
    /** Current screen that receives progress updates. */
    private volatile Listener listener;

    public boolean isRunning() {
        return running.get();
    }

    /** Last status of the current install, or null when nothing has run yet. */
    public Status lastStatus() {
        return lastStatus;
    }

    /** Replaces the progress listener without starting a new install. */
    public void setListener(Listener newListener) {
        listener = newListener;
    }

    /** Clears the progress listener only when it is still the given one. */
    public void clearListener(Listener oldListener) {
        if (listener == oldListener) {
            listener = null;
        }
    }

    /**
     * Asks the install to stop. Download and gunzip react between reads; the unpack of an archive
     * that is already written out runs to its end inside the native library.
     */
    public void cancel() {
        cancelled = true;
    }

    /**
     * Installs the rootfs unless a usable one is already there. Safe to call repeatedly: a second
     * call while an install is running only reports that one is running.
     */
    public void install(Context context, Listener newListener) {
        this.listener = newListener;
        if (!running.compareAndSet(false, true)) {
            // An install already owns the rootfs; it reports its own progress. Replaying the last
            // status keeps a recreated screen in sync instead of showing a bogus failure.
            Status current = lastStatus;
            if (current != null) {
                report(current);
            }
            return;
        }
        cancelled = false;
        Context app = context.getApplicationContext();
        worker.execute(() -> {
            try {
                runInstall(app);
            } catch (Throwable error) {
                report(new Status(Phase.FAILED, 0, 0, message(error)));
            } finally {
                running.set(false);
            }
        });
    }

    private void runInstall(Context context) throws IOException {
        if (!CortexRuntime.isSupported()) {
            throw new IOException("this device cannot run Cortex's runtime");
        }
        if (!CortexRuntime.isRuntimeShipped(context)) {
            throw new IOException("Cortex runtime libraries are missing from the APK");
        }
        if (CortexRuntime.isRootfsInstalled(context)) {
            if (!CortexRuntime.isAptConfigured(context)) {
                configureRootfs(context);
            }
            // No detail: the UI then shows the normal "ready" wording, not a failure.
            report(new Status(Phase.READY, 0, 0, null));
            return;
        }
        String abi = CortexRuntime.preferredAbi();
        Image image = imageFor(abi);
        if (image == null) {
            throw new IOException("no rootfs image for " + abi);
        }

        File archive = new File(CortexRuntime.downloadDir(context), image.archive);
        if (!archive.isFile() || !image.sha256.equalsIgnoreCase(sha256(archive))) {
            report(new Status(Phase.DOWNLOADING, 0, image.size, image.url()));
            download(image.url(), archive);
        }

        report(new Status(Phase.VERIFYING, 0, 0, archive.getName()));
        String actual = sha256(archive);
        if (!image.sha256.equalsIgnoreCase(actual)) {
            throw new IOException("SHA-256 mismatch for " + archive.getName() + ": " + actual);
        }

        File staging = new File(context.getFilesDir(), "rootfs.staging");
        requireFreeSpace(context.getFilesDir(), UNPACK_HEADROOM + archive.length());
        unpack(archive, staging);
        verify(staging);

        // Swap rather than delete-then-rename: if the rename fails the device would be left
        // without any rootfs at all, so the old tree is parked and restored on failure.
        File target = CortexRuntime.rootfsDir(context);
        File previous = new File(context.getFilesDir(), "rootfs.previous");
        deleteTree(previous);
        if (target.exists() || CortexRuntime.isSymlink(target)) {
            if (!target.renameTo(previous)) {
                throw new IOException("cannot move " + target + " aside");
            }
        }
        if (!staging.renameTo(target)) {
            if (previous.exists()) {
                previous.renameTo(target);
            }
            throw new IOException("cannot move " + staging + " to " + target);
        }
        try {
            deleteTree(previous);
        } catch (IOException ignored) {
            // A leftover previous tree costs space; it does not break the new install.
        }

        configureRootfs(context);
        report(new Status(Phase.READY, 0, 0, null));
    }

    /** Applies the apt configuration and prepares an installed rootfs. */
    private void configureRootfs(Context context) throws IOException {
        report(new Status(Phase.CONFIGURING, 0, 0, null));
        CortexRuntime.applyAptConfig(context);
        int prepared = CortexRuntime.prepareRootfs(context);
        if (prepared != 0) {
            throw new IOException("the rootfs could not be prepared (exit code " + prepared + ")");
        }
        try {
            CortexRuntime.holdLibcPackages(context);
        } catch (IOException ignored) {
            // apt-mark is best effort here: apt still works, it is only not protected against
            // a libc upgrade that would stop Cortex's loader from starting the programs.
        }
        CortexRuntime.markAptConfigured(context);
    }

    private static Image imageFor(String abi) {
        if ("arm64-v8a".equals(abi)) {
            return ARM64;
        }
        if ("armeabi-v7a".equals(abi)) {
            return ARMHF;
        }
        return null;
    }

    private void download(String url, File destination) throws IOException {
        File parent = destination.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs() && !parent.isDirectory()) {
            throw new IOException("cannot create " + parent);
        }
        File part = new File(parent, destination.getName() + ".part");
        long[] total = {-1};
        long written = 0;
        boolean complete = false;
        try (InputStream in = openStream(url, total);
             OutputStream out = new FileOutputStream(part, false)) {
            byte[] buffer = new byte[65536];
            int read;
            while ((read = in.read(buffer)) != -1) {
                if (cancelled) {
                    throw new IOException("cancelled");
                }
                out.write(buffer, 0, read);
                written += read;
                report(new Status(Phase.DOWNLOADING, written, total[0], null));
            }
            complete = true;
        } finally {
            if (!complete) {
                // ~29 MB would otherwise sit in files/ forever after a cancel or a dropped link.
                part.delete();
            }
        }
        if (destination.exists() && !destination.delete()) {
            throw new IOException("cannot replace " + destination);
        }
        if (!part.renameTo(destination)) {
            throw new IOException("cannot move " + part + " to " + destination);
        }
    }

    /** Opens the URL, following the redirects the mirror chain uses, and reports the length. */
    private InputStream openStream(String url, long[] totalOut) throws IOException {
        String current = url;
        for (int hop = 0; hop < 6; hop++) {
            HttpURLConnection connection = (HttpURLConnection) new URL(current).openConnection();
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(30000);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("User-Agent", "MP-Manager-cortex-rootfs");
            int code = connection.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String location = connection.getHeaderField("Location");
                connection.disconnect();
                if (location == null) {
                    throw new IOException("redirect without Location from " + current);
                }
                current = new URL(new URL(current), location).toString();
                continue;
            }
            if (code != 200) {
                connection.disconnect();
                throw new IOException("HTTP " + code + " for " + current);
            }
            totalOut[0] = parseLong(connection.getHeaderField("Content-Length"));
            return new DisconnectingStream(connection.getInputStream(), connection);
        }
        throw new IOException("too many redirects for " + url);
    }

    /**
     * Gunzips the archive next to it and unpacks the plain tar with the runtime's own extractor.
     * The gunzipped tar is ~100 MB, so it is deleted as soon as the unpack returns.
     */
    private void unpack(File archive, File rootfs) throws IOException {
        deleteTree(rootfs);
        if (!rootfs.mkdirs() && !rootfs.isDirectory()) {
            throw new IOException("cannot create " + rootfs);
        }
        File parent = archive.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs() && !parent.isDirectory()) {
            throw new IOException("cannot create " + parent);
        }
        File tar = new File(parent, "rootfs.tar");
        if (tar.exists() && !tar.delete()) {
            throw new IOException("cannot replace " + tar);
        }

        report(new Status(Phase.UNPACKING, 0, 0, "gunzip"));
        long written = 0;
        try (InputStream raw = new BufferedInputStream(new FileInputStream(archive), 65536);
             GZIPInputStream gzip = new GZIPInputStream(raw, 65536);
             TarArchiveInputStream entries = new TarArchiveInputStream(gzip);
             TarArchiveOutputStream out = new TarArchiveOutputStream(
                     new BufferedOutputStream(new FileOutputStream(tar), 65536))) {
            // The base image fits in the plain ustar limits, but a long name must not abort an
            // install, so let the writer fall back to the portable way of storing one.
            out.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX);
            out.setBigNumberMode(TarArchiveOutputStream.BIGNUMBER_POSIX);
            out.setAddPaxHeadersForNonAsciiNames(true);
            byte[] buffer = new byte[65536];
            long nextReport = 4L * 1024 * 1024;
            TarArchiveEntry entry;
            while ((entry = entries.getNextEntry()) != null) {
                if (cancelled) {
                    throw new IOException("cancelled");
                }
                if (entry.isSymbolicLink()) {
                    // libcortex-pty.so's Tar-Slip guard rejects a link whose target leaves the
                    // rootfs, and Ubuntu's base image stores ~20 links as absolute paths (/run,
                    // /etc/alternatives/awk, ...), which made the whole unpack fail with a bare
                    // status. Spell the same target relatively so the links and the guard agree.
                    entry.setLinkName(relativeLink(entry.getName(), entry.getLinkName()));
                }
                out.putArchiveEntry(entry);
                int read;
                while ((read = entries.read(buffer, 0, buffer.length)) != -1) {
                    out.write(buffer, 0, read);
                }
                out.closeArchiveEntry();
                written = entries.getBytesRead();
                if (written >= nextReport) {
                    report(new Status(Phase.UNPACKING, written, 0, "gunzip"));
                    nextReport = written + 4L * 1024 * 1024;
                }
            }
            out.finish();
        } catch (IOException error) {
            if (cancelled) {
                throw error;
            }
            // This half is plain Java, so a broken download can be named properly instead of
            // showing up later as the extractor's bare status.
            throw new IOException(
                    "the rootfs archive could not be decompressed: " + message(error), error);
        }

        report(new Status(Phase.UNPACKING, written, 0, "untar"));
        int status;
        try {
            status = PtyNative.extractTar(tar.getAbsolutePath(), rootfs.getAbsolutePath());
        } catch (LinkageError error) {
            // System.loadLibrary in PtyNative's static block surfaces as
            // ExceptionInInitializerError, which is a LinkageError but not an
            // UnsatisfiedLinkError, so the narrower catch would let it escape.
            throw new IOException("libcortex-pty.so could not be loaded", error);
        } finally {
            // ~100 MB unpacked tar, and deleteOnExit() is a no-op on Android: delete it here.
            tar.delete();
        }
        if (status != 0) {
            throw new IOException("the rootfs archive was rejected by the native extractor"
                    + " (status " + status + "); the symbolic links in " + tar.getName()
                    + " were rewritten to relative targets before unpacking");
        }
        report(new Status(Phase.UNPACKING, written, 0, null));
    }

    /**
     * Spells a symbolic link target relative to the link's own directory.
     *
     * <p>Ubuntu's base image keeps about twenty links absolute ({@code /run}, {@code /var/run},
     * {@code /etc/alternatives/awk}, ...). {@code libcortex-pty.so} rejects any entry that would
     * lead out of the rootfs, and an absolute target always does, so the extractor gave up on the
     * whole archive. A relative path that resolves to the same place inside the rootfs is accepted
     * and behaves identically, because the rootfs becomes {@code /} for everything running in it.
     *
     * <p>Relative targets are returned untouched: they already resolve inside the rootfs.
     */
    static String relativeLink(String entryName, String linkName) {
        if (linkName == null || !linkName.startsWith("/")) {
            return linkName;
        }
        List<String> parents = components(entryName);
        if (!parents.isEmpty()) {
            parents.remove(parents.size() - 1);
        }
        List<String> target = components(linkName);
        int common = 0;
        while (common < parents.size() && common < target.size()
                && parents.get(common).equals(target.get(common))) {
            common++;
        }
        StringBuilder relative = new StringBuilder();
        for (int i = common; i < parents.size(); i++) {
            relative.append("../");
        }
        for (int i = common; i < target.size(); i++) {
            if (i > common) {
                relative.append('/');
            }
            relative.append(target.get(i));
        }
        return relative.length() == 0 ? "." : relative.toString();
    }

    /** Splits a tar entry name into its parts, dropping ".", ".." and empty segments. */
    private static List<String> components(String path) {
        List<String> parts = new ArrayList<>();
        for (String part : path.split("/")) {
            if (part.isEmpty() || ".".equals(part)) {
                continue;
            }
            if ("..".equals(part)) {
                if (!parts.isEmpty()) {
                    parts.remove(parts.size() - 1);
                }
                continue;
            }
            parts.add(part);
        }
        return parts;
    }

    /**
     * Fails with a readable reason when the unpack cannot fit. The tree the extractor builds is
     * about the same size as the tar it reads, so a device that is short of space would otherwise
     * fail deep inside the native side, after minutes of copying.
     */
    private static void requireFreeSpace(File dir, long needed) throws IOException {
        File probe = dir;
        while (probe != null && !probe.exists()) {
            probe = probe.getParentFile();
        }
        if (probe == null) {
            return;
        }
        long available;
        try {
            available = new StatFs(probe.getAbsolutePath()).getAvailableBytes();
        } catch (RuntimeException ignored) {
            // A filesystem that will not report its size is not a reason to refuse the install;
            // the extractor still reports its own failure.
            return;
        }
        if (available < needed) {
            throw new IOException("the unpack needs " + megabytes(needed) + " MB free but only "
                    + megabytes(available) + " MB is available");
        }
    }

    private static long megabytes(long bytes) {
        return bytes / (1024L * 1024L);
    }

    /** Fails early instead of leaving a rootfs Cortex would refuse to start. */
    private void verify(File rootfs) throws IOException {
        File osRelease = new File(rootfs, "etc/os-release");
        File shell = new File(rootfs, "bin/sh");
        File apt = new File(rootfs, "usr/bin/apt");
        if (!osRelease.isFile()) {
            throw new IOException("the archive has no /etc/os-release");
        }
        if (!shell.exists()) {
            throw new IOException("the archive has no /bin/sh");
        }
        if (!apt.isFile()) {
            throw new IOException("the archive has no /usr/bin/apt");
        }
        // The extractor restores the modes; this only covers an archive that lost them.
        ensureExecutable(new File(rootfs, "bin/dash"));
        ensureExecutable(new File(rootfs, "usr/bin/dash"));
        ensureExecutable(apt);
        ensureExecutable(new File(rootfs, "usr/bin/apt-get"));
        ensureExecutable(new File(rootfs, "usr/bin/dpkg"));
        report(new Status(Phase.UNPACKING, 0, 0, "verified"));
    }

    private static void ensureExecutable(File file) {
        if (file.isFile() && !file.canExecute()) {
            CortexRuntime.chmod(file, 0755);
        }
    }

    /** Removes a directory tree this class created itself (staging rootfs, stale download). */
    private static void deleteTree(File file) throws IOException {
        if (file == null) {
            return;
        }
        if (CortexRuntime.isSymlink(file)) {
            CortexRuntime.deleteIfPresent(file);
            return;
        }
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) {
                deleteTree(child);
            }
        }
        if ((file.exists() || CortexRuntime.isSymlink(file)) && !file.delete()) {
            throw new IOException("cannot delete " + file);
        }
    }

    static String sha256(File file) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IOException("SHA-256 is not available", e);
        }
        byte[] buffer = new byte[65536];
        try (InputStream in = new FileInputStream(file)) {
            int read;
            while ((read = in.read(buffer)) != -1) {
                digest.update(buffer, 0, read);
            }
        }
        byte[] hash = digest.digest();
        StringBuilder text = new StringBuilder(hash.length * 2);
        for (byte value : hash) {
            text.append(Character.forDigit((value >> 4) & 0xF, 16));
            text.append(Character.forDigit(value & 0xF, 16));
        }
        return text.toString();
    }

    private static long parseLong(String value) {
        if (value == null || value.isEmpty()) {
            return -1L;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            return -1L;
        }
    }

    /** Closes the connection together with the stream, so the socket is released at once. */
    private static final class DisconnectingStream extends FilterInputStream {

        private final HttpURLConnection connection;

        DisconnectingStream(InputStream in, HttpURLConnection connection) {
            super(in);
            this.connection = connection;
        }

        @Override
        public void close() throws IOException {
            try {
                super.close();
            } finally {
                connection.disconnect();
            }
        }
    }

    private void report(Status status) {
        lastStatus = status;
        Listener current = listener;
        if (current != null) {
            current.onStatus(status);
        }
    }

    private static String message(Throwable error) {
        String text = error.getMessage();
        if (text == null || text.isEmpty()) {
            return error.getClass().getSimpleName();
        }
        return text;
    }

    /** The archive this build downloads for an ABI, for the unit test. */
    static String expectedArchive(String abi) {
        Image image = imageFor(abi);
        return image == null ? null : image.archive;
    }

    /** The digest the download is checked against, for the unit test. */
    static String expectedSha256(String abi) {
        Image image = imageFor(abi);
        return image == null ? null : image.sha256;
    }
}
