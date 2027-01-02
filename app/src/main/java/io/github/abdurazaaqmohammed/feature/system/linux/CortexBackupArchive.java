package io.github.abdurazaaqmohammed.feature.system.linux;

import io.github.abdurazaaqmohammed.domain.system.linux.CortexRootfsPaths;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream;
import org.apache.commons.compress.archivers.tar.TarConstants;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Comparator;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.GZIPOutputStream;

/**
 * Builds and reads the Cortex backup archive: a gzip-compressed tar holding the whole rootfs
 * tree plus small metadata entries (manifest, command history, terminal preferences).
 *
 * <p>Pure Java on purpose: the entry layout, the link rewriting and the metadata scanning can
 * be unit tested without a device. Symbolic links are stored as link entries with the same
 * relative-target rewriting the base image install uses, so the native extractor accepts them
 * again on restore.
 */
final class CortexBackupArchive {

    static final String MANIFEST_ENTRY = "meta/manifest";
    static final String HISTORY_ENTRY = "meta/history";
    static final String PREFS_ENTRY = "meta/prefs";
    /** Directory inside the archive that holds the rootfs tree. */
    static final String ROOTFS_ENTRY = "rootfs";
    static final String ROOTFS_PREFIX = ROOTFS_ENTRY + "/";
    /**
     * Archive format version; restore refuses anything it does not understand.
     * Version 2 is the first one whose link entries carry a real symlink type flag and
     * whose files keep their executable bits, so version 1 archives must not be restored.
     */
    static final int FORMAT_VERSION = 2;

    /** File metadata the archive needs; the production implementation asks the OS. */
    interface FileAttributes {
        /** Link target when the file is a symbolic link, or null otherwise. */
        String symlinkTarget(File file);

        /** Unix permission bits (for example 0755), or -1 to use the type default. */
        int permissions(File file);
    }

    /** Reports cumulative uncompressed bytes written into the archive. */
    interface Progress {
        void onProgress(long bytes, long total);
    }

    private static final int BUFFER = 65536;

    private CortexBackupArchive() {
    }

    /**
     * Streams a gzipped tar of the metadata entries and the rootfs tree into {@code out}.
     *
     * @param total expected uncompressed size, for the progress callback
     * @return the bytes actually read from the tree
     */
    static long build(File rootfs, File historyFile, String manifest, String prefs,
                      FileAttributes attributes, OutputStream out, long total,
                      Progress progress, AtomicBoolean cancelled) throws IOException {
        GZIPOutputStream gzip = new GZIPOutputStream(out, BUFFER);
        try (TarArchiveOutputStream archive = new TarArchiveOutputStream(gzip, BUFFER)) {
            archive.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX);
            archive.setBigNumberMode(TarArchiveOutputStream.BIGNUMBER_POSIX);
            archive.setAddPaxHeadersForNonAsciiNames(true);
            byte[] buffer = new byte[BUFFER];
            long written = 0;
            written += putText(archive, MANIFEST_ENTRY, manifest);
            written += putText(archive, PREFS_ENTRY, prefs);
            if (historyFile != null && historyFile.isFile()) {
                written += putFile(archive, HISTORY_ENTRY, historyFile,
                        TarArchiveEntry.DEFAULT_FILE_MODE, buffer);
            }
            written += putTree(archive, ROOTFS_PREFIX, rootfs, rootfs, attributes, buffer,
                    cancelled, progress, total);
            archive.finish();
            return written;
        }
    }

    private static long putTree(TarArchiveOutputStream archive, String namePrefix, File root,
                                File dir, FileAttributes attributes, byte[] buffer,
                                AtomicBoolean cancelled, Progress progress, long total)
            throws IOException {
        File[] children = dir.listFiles();
        if (children == null) return 0;
        Arrays.sort(children, Comparator.comparing(File::getName));
        long written = 0;
        for (File child : children) {
            if (cancelled.get()) throw new IOException("cancelled");
            String name = namePrefix + child.getName();
            String link = attributes.symlinkTarget(child);
            if (link != null) {
                putEntry(archive, name, 0, entryMode(child, attributes, true), link, null);
                continue;
            }
            if (child.isDirectory()) {
                putEntry(archive, name + "/", 0, entryMode(child, attributes, true), null, null);
                written += putTree(archive, name + "/", root, child, attributes, buffer,
                        cancelled, progress, total);
                continue;
            }
            if (!child.isFile()) continue; // Devices and sockets are not portable in a tar.
            // The real permission bits must travel with the file: apt-installed binaries
            // would otherwise come back 0644 and stop being runnable after a restore.
            written += putFile(archive, name, child, entryMode(child, attributes, false), buffer);
            if (progress != null) progress.onProgress(written, total);
        }
        return written;
    }

    private static long putFile(TarArchiveOutputStream archive, String name, File file, int mode,
                                byte[] buffer) throws IOException {
        try (InputStream in = new FileInputStream(file)) {
            putEntry(archive, name, file.length(), mode, null, in, buffer);
        }
        return file.length();
    }

    private static long putText(TarArchiveOutputStream archive, String name, String content)
            throws IOException {
        if (content == null) return 0;
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        putEntry(archive, name, bytes.length, TarArchiveEntry.DEFAULT_FILE_MODE, null,
                new java.io.ByteArrayInputStream(bytes));
        return bytes.length;
    }

    private static void putEntry(TarArchiveOutputStream archive, String name, long size, int mode,
                                 String linkName, InputStream content) throws IOException {
        putEntry(archive, name, size, mode, linkName, content, null);
    }

    private static void putEntry(TarArchiveOutputStream archive, String name, long size, int mode,
                                 String linkName, InputStream content, byte[] buffer)
            throws IOException {
        // The entry type must be spelled out: an entry built from just a name defaults to a
        // regular file, so a link entry would carry the wrong type flag and the extractor
        // would create empty files instead of the links the rootfs needs.
        byte linkFlag = linkName != null ? TarConstants.LF_SYMLINK
                : name.endsWith("/") ? TarConstants.LF_DIR : TarConstants.LF_NORMAL;
        TarArchiveEntry entry = new TarArchiveEntry(name, linkFlag, true);
        entry.setSize(size);
        entry.setMode(mode);
        if (linkName != null) {
            // The native extractor's guard rejects link targets outside the rootfs; absolute
            // targets are spelled relative exactly like the base image install does. The
            // computation expects a rootfs-relative entry name, so the archive prefix is
            // stripped first: it is a namespace, not a directory level of the tree.
            String treeName = name.startsWith(ROOTFS_PREFIX)
                    ? name.substring(ROOTFS_PREFIX.length()) : name;
            entry.setLinkName(CortexRootfsPaths.relativeLink(treeName, linkName));
        }
        archive.putArchiveEntry(entry);
        if (content != null) {
            byte[] chunk = buffer != null ? buffer : new byte[BUFFER];
            int read;
            while ((read = content.read(chunk, 0, chunk.length)) != -1) {
                archive.write(chunk, 0, read);
            }
        }
        archive.closeArchiveEntry();
    }

    private static int entryMode(File file, FileAttributes attributes, boolean directory) {
        int mode = attributes.permissions(file);
        if (mode >= 0) return mode;
        return directory ? TarArchiveEntry.DEFAULT_DIR_MODE : TarArchiveEntry.DEFAULT_FILE_MODE;
    }

    /**
     * Reads one metadata entry from an already gunzipped tar file.
     *
     * @return the entry text, or null when the archive does not contain it
     */
    static String readMetaEntry(File tar, String entryName) throws IOException {
        try (InputStream in = new BufferedInputStream(new FileInputStream(tar), BUFFER);
             TarArchiveInputStream entries = new TarArchiveInputStream(in)) {
            byte[] buffer = new byte[BUFFER];
            TarArchiveEntry entry;
            while ((entry = entries.getNextEntry()) != null) {
                if (entryName.equals(entry.getName())) {
                    StringBuilder text = new StringBuilder();
                    int read;
                    while ((read = entries.read(buffer, 0, buffer.length)) != -1) {
                        text.append(new String(buffer, 0, read, StandardCharsets.UTF_8));
                    }
                    return text.toString();
                }
                // Skip the payload of every other entry to reach the next header.
                while (entries.read(buffer, 0, buffer.length) != -1) { /* drain */ }
            }
        }
        return null;
    }
}
