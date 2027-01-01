package io.github.abdurazaaqmohammed.util.archive;

import io.github.abdurazaaqmohammed.util.io.FileUtils;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;

/**
 * Extracts tar entries including safe hard links and symbolic links. Links are
 * resolved only after their target entries are written, and every target must
 * stay inside the extraction root.
 */
final class TarLinkExtractor {

    private static final int BUFFER_SIZE = 64 * 1024;
    private static final int MAX_LINK_DEPTH = 16;

    private TarLinkExtractor() {
    }

    private static final class PendingLink {
        final File linkFile;
        final String targetName;
        final boolean symbolic;
        final long mtime;

        PendingLink(File linkFile, String targetName, boolean symbolic, long mtime) {
            this.linkFile = linkFile;
            this.targetName = targetName;
            this.symbolic = symbolic;
            this.mtime = mtime;
        }
    }

    static void extract(InputStream tarInput, File archive, File destDir, boolean preserveTime,
                        FileUtils.TransferListener listener) throws IOException {
        List<PendingLink> pending = new ArrayList<>();
        try (ArchiveBrowseUtil.MpTarArchiveInputStream tais =
                     new ArchiveBrowseUtil.MpTarArchiveInputStream(tarInput)) {
            TarArchiveEntry entry;
            while ((entry = tais.getNextTarEntry()) != null) {
                if (listener != null) listener.checkpoint();
                File out = ArchiveUtil.resolveDestFile(destDir, entry.getName());
                if (entry.isDirectory()) {
                    out.mkdirs();
                    applyTime(entry, out, preserveTime);
                } else if (entry.isLink() || entry.isSymbolicLink()) {
                    boolean symbolic = entry.isSymbolicLink();
                    String target = resolveLinkTarget(entry.getName(), entry.getLinkName(), symbolic);
                    if (target == null) {
                        throw new IOException("Blocked archive link target escaping the destination: "
                                + entry.getLinkName());
                    }
                    pending.add(new PendingLink(out, target, symbolic, mtimeOf(entry)));
                } else {
                    if (listener != null) {
                        listener.onFile(archive, out);
                        listener.onFileSize(entry.getSize());
                    }
                    File parent = out.getParentFile();
                    if (parent != null) parent.mkdirs();
                    try (OutputStream os = new BufferedOutputStream(new FileOutputStream(out))) {
                        copy(tais, os, listener);
                    } catch (IOException | RuntimeException ex) {
                        //noinspection ResultOfMethodCallIgnored
                        out.delete();
                        throw ex;
                    }
                    applyTime(entry, out, preserveTime);
                }
            }
        }
        resolvePending(pending, destDir, archive, preserveTime, listener);
    }

    private static void resolvePending(List<PendingLink> pending, File destDir, File archive,
                                       boolean preserveTime, FileUtils.TransferListener listener)
            throws IOException {
        // First create symbolic links, then hard links. Symbolic links may be
        // dangling until their target is written; hard links need a real file.
        List<PendingLink> hardLinks = new ArrayList<>();
        for (PendingLink link : pending) {
            if (!link.symbolic) {
                hardLinks.add(link);
                continue;
            }
            File target = resolveSafeTarget(destDir, link.targetName);
            createSymbolicLink(link.linkFile, target, destDir);
            applyTime(link.mtime, link.linkFile, preserveTime);
        }

        boolean progress = true;
        while (!hardLinks.isEmpty() && progress) {
            progress = false;
            Iterator<PendingLink> it = hardLinks.iterator();
            while (it.hasNext()) {
                PendingLink link = it.next();
                if (listener != null) listener.checkpoint();
                File target = resolveSafeTarget(destDir, link.targetName);
                if (!target.exists()) continue;
                if (!target.isFile()) {
                    throw new IOException("Hard link target is not a regular file: " + link.targetName);
                }
                if (listener != null) {
                    listener.onFile(archive, link.linkFile);
                    listener.onFileSize(target.length());
                }
                createHardLink(link.linkFile, target, listener);
                applyTime(link.mtime > 0 ? link.mtime : target.lastModified(), link.linkFile, preserveTime);
                it.remove();
                progress = true;
            }
        }
        if (!hardLinks.isEmpty()) {
            throw new IOException("Hard link target not found in archive: " + hardLinks.get(0).targetName);
        }
    }

    private static void createSymbolicLink(File linkFile, File target, File destDir) throws IOException {
        File parent = linkFile.getParentFile();
        if (parent != null) parent.mkdirs();
        Files.deleteIfExists(linkFile.toPath());
        String relative = parent == null ? target.getName()
                : parent.toPath().relativize(target.toPath()).toString();
        if (relative.isEmpty()) relative = ".";
        try {
            Files.createSymbolicLink(linkFile.toPath(), java.nio.file.Paths.get(relative));
        } catch (UnsupportedOperationException | LinkageError e) {
            // Older Android file systems may not expose symlinks. Copy the
            // target when it exists so the extracted tree stays readable.
            if (target.isFile()) copyFile(target, linkFile, null);
            else linkFile.mkdirs();
        }
    }

    private static void createHardLink(File linkFile, File target,
                                       FileUtils.TransferListener listener) throws IOException {
        File parent = linkFile.getParentFile();
        if (parent != null) parent.mkdirs();
        Files.deleteIfExists(linkFile.toPath());
        try {
            Files.createLink(linkFile.toPath(), target.toPath());
        } catch (UnsupportedOperationException | LinkageError | IOException e) {
            // Some storage backends do not support hard links. A byte copy
            // preserves the archive contents on those file systems.
            Files.deleteIfExists(linkFile.toPath());
            copyFile(target, linkFile, listener);
        }
    }

    private static void copyFile(File source, File dest, FileUtils.TransferListener listener)
            throws IOException {
        File parent = dest.getParentFile();
        if (parent != null) parent.mkdirs();
        try (InputStream in = new java.io.FileInputStream(source);
             OutputStream out = new BufferedOutputStream(new FileOutputStream(dest))) {
            copy(in, out, listener);
        } catch (IOException | RuntimeException ex) {
            //noinspection ResultOfMethodCallIgnored
            dest.delete();
            throw ex;
        }
    }

    /**
     * Resolves a tar link name to a normalized path relative to the extraction
     * root, or returns null when the link would escape it.
     */
    static String resolveLinkTarget(String entryName, String linkName, boolean symbolic) {
        if (linkName == null) return null;
        String raw = linkName.replace('\\', '/').trim();
        if (raw.isEmpty() || raw.indexOf('\0') >= 0) return null;
        Deque<String> parts = new ArrayDeque<>();
        boolean absolute = raw.startsWith("/");
        if (symbolic && !absolute) {
            String entry = normalizeEntry(entryName);
            int slash = entry.lastIndexOf('/');
            if (slash > 0) {
                for (String part : entry.substring(0, slash).split("/")) {
                    if (!part.isEmpty()) parts.addLast(part);
                }
            }
        }
        // An absolute link is treated as root-relative inside the extraction
        // directory, never as a path on the host file system.
        while (raw.startsWith("/")) raw = raw.substring(1);
        for (String part : raw.split("/")) {
            if (part.isEmpty() || ".".equals(part)) continue;
            if ("..".equals(part)) {
                if (parts.isEmpty()) return null;
                parts.removeLast();
            } else {
                if (part.indexOf(':') >= 0) return null;
                parts.addLast(part);
            }
        }
        if (parts.isEmpty()) return null;
        return String.join("/", parts);
    }

    private static String normalizeEntry(String name) {
        String out = name == null ? "" : name.replace('\\', '/').trim();
        while (out.startsWith("./")) out = out.substring(2);
        while (out.startsWith("/")) out = out.substring(1);
        while (out.endsWith("/")) out = out.substring(0, out.length() - 1);
        return out;
    }

    private static File resolveSafeTarget(File destDir, String targetName) throws IOException {
        return ArchiveUtil.resolveDestFile(destDir, targetName);
    }

    private static long mtimeOf(TarArchiveEntry entry) {
        return entry.getLastModifiedDate() != null ? entry.getLastModifiedDate().getTime() : 0L;
    }

    private static void applyTime(TarArchiveEntry entry, File file, boolean preserveTime) {
        applyTime(mtimeOf(entry), file, preserveTime);
    }

    private static void applyTime(long mtime, File file, boolean preserveTime) {
        if (preserveTime && mtime > 0) {
            //noinspection ResultOfMethodCallIgnored
            file.setLastModified(mtime);
        }
    }

    private static void copy(InputStream in, OutputStream out,
                             FileUtils.TransferListener listener) throws IOException {
        byte[] buffer = new byte[BUFFER_SIZE];
        int n;
        while ((n = in.read(buffer)) > 0) {
            if (listener != null) listener.checkpoint();
            out.write(buffer, 0, n);
            if (listener != null) listener.onBytes(n);
        }
    }

    /** Extracts one linked entry through the browse API by resolving its target. */
    static boolean extractLinkedEntry(File archive, ArchiveBrowseUtil.ArchiveType wrapper,
                                      TarArchiveEntry first, File outFile) throws IOException {
        String current = resolveLinkTarget(first.getName(), first.getLinkName(), first.isSymbolicLink());
        for (int depth = 0; depth < MAX_LINK_DEPTH && current != null; depth++) {
            try (ArchiveBrowseUtil.MpTarArchiveInputStream tar =
                         new ArchiveBrowseUtil.MpTarArchiveInputStream(ArchiveBrowseUtil.openTar(archive, wrapper))) {
                TarArchiveEntry e;
                while ((e = tar.getNextTarEntry()) != null) {
                    if (!strip(normalizeEntry(e.getName())).equals(current)) continue;
                    if (e.isDirectory()) {
                        //noinspection ResultOfMethodCallIgnored
                        outFile.mkdirs();
                        return true;
                    }
                    if (e.isLink() || e.isSymbolicLink()) {
                        current = resolveLinkTarget(e.getName(), e.getLinkName(), e.isSymbolicLink());
                        break;
                    }
                    File parent = outFile.getParentFile();
                    if (parent != null) parent.mkdirs();
                    try (OutputStream os = new FileOutputStream(outFile)) {
                        copy(tar, os, null);
                    }
                    if (e.getLastModifiedDate() != null) outFile.setLastModified(e.getLastModifiedDate().getTime());
                    return true;
                }
            }
        }
        if (current == null) throw new IOException("Blocked or cyclic TAR link target");
        throw new IOException("TAR link target not found: " + first.getLinkName());
    }

    /** Opens one linked entry for browsing, following link chains safely. */
    static InputStream openLinkedEntry(File archive, ArchiveBrowseUtil.ArchiveType wrapper,
                                       TarArchiveEntry first, String originalPath) throws IOException {
        String current = resolveLinkTarget(first.getName(), first.getLinkName(), first.isSymbolicLink());
        for (int depth = 0; depth < MAX_LINK_DEPTH && current != null; depth++) {
            ArchiveBrowseUtil.MpTarArchiveInputStream tar =
                    new ArchiveBrowseUtil.MpTarArchiveInputStream(ArchiveBrowseUtil.openTar(archive, wrapper));
            boolean followed = false;
            try {
                TarArchiveEntry e;
                while ((e = tar.getNextTarEntry()) != null) {
                    if (!strip(normalizeEntry(e.getName())).equals(current)) continue;
                    if (e.isDirectory()) break;
                    if (e.isLink() || e.isSymbolicLink()) {
                        current = resolveLinkTarget(e.getName(), e.getLinkName(), e.isSymbolicLink());
                        followed = true;
                        break;
                    }
                    return tar;
                }
            } catch (IOException | RuntimeException ex) {
                closeQuietly(tar);
                throw ex;
            }
            closeQuietly(tar);
            if (!followed) break;
        }
        throw new IOException("Entry not found: " + originalPath);
    }

    private static String strip(String path) {
        String out = path;
        while (out.endsWith("/")) out = out.substring(0, out.length() - 1);
        return out;
    }

    private static void closeQuietly(InputStream in) {
        try {
            in.close();
        } catch (IOException ignored) {
        }
    }
}
