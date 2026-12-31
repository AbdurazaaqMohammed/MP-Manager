package io.github.abdurazaaqmohammed.domain.files;

import androidx.annotation.Nullable;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.util.archive.SplitArchiveUtil;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;

/**
 * Pure archive rules extracted from
 * feature/files/AxmlBulkReplaceEngine.java (card AXML-1b-1).
 * Rows: checkpoint :342-361, Counting :766-778, isSplitArchive :641-661,
 * stageChangedBytes :626-639, readBounded :740-753, replaceFile :755-764.
 */
public final class AxmlArchiveRules {

    private AxmlArchiveRules() {
    }

    /**
     * Extracted from feature/files/AxmlBulkReplaceEngine.java:342-361.
     */
    public static boolean checkpoint(@Nullable AxmlReplaceProgress progress, Counting counting) {
        if (progress == null) return false;
        try {
            progress.checkpoint();
        } catch (TransferCancelledException e) {
            counting.cancelled = true;
            return true;
        } catch (RuntimeException e) {
            if (TransferCancelledException.isCancellation(e)) {
                counting.cancelled = true;
                return true;
            }
            throw e;
        }
        if (progress.isCancelled()) {
            counting.cancelled = true;
            return true;
        }
        return false;
    }

    /**
     * Extracted from feature/files/AxmlBulkReplaceEngine.java:766-778.
     */
    public static final class Counting {
        public int scanned;
        public int changed;
        public int replacements;
        public int skipped;
        public boolean cancelled;
        public boolean failed;
        @Nullable public String error;

        public AxmlReplaceOutcome outcome() {
            return new AxmlReplaceOutcome(scanned, changed, replacements, skipped, cancelled, failed, error);
        }
    }

    /**
     * Extracted from feature/files/AxmlBulkReplaceEngine.java:641-661.
     */
    public static boolean isSplitArchive(File archive, List<FileHeader> headers) {
        String lower = archive.getName().toLowerCase(Locale.ROOT);
        if (lower.matches(".*\\.z\\d+$") || lower.endsWith(".zip.001")
                || lower.matches(".*\\.\\d{2,}$") || lower.matches(".*\\.part\\d+\\.[^.]+$")) {
            return true;
        }
        try {
            if (SplitArchiveUtil.getOrderedParts(archive).size() > 1) return true;
        } catch (RuntimeException ignored) {
        }
        for (FileHeader header : headers) {
            if (header.getDiskNumberStart() != 0) return true;
        }
        try (ZipFile zf = new ZipFile(archive)) {
            if (zf.isSplitArchive()) return true;
        } catch (Exception ignored) {
            // zip4j cannot open every method ZipCompat can list; the name,
            // sibling-part and disk-number checks above already ran.
        }
        return false;
    }

    /**
     * Extracted from feature/files/AxmlBulkReplaceEngine.java:626-639.
     */
    public static File stageChangedBytes(File archive, byte[] bytes) throws IOException {
        File parent = archive.getAbsoluteFile().getParentFile();
        File staged = parent != null
                ? File.createTempFile("axml_entry_", ".tmp", parent)
                : File.createTempFile("axml_entry_", ".tmp");
        try (FileOutputStream out = new FileOutputStream(staged)) {
            out.write(bytes);
        } catch (IOException | RuntimeException e) {
            //noinspection ResultOfMethodCallIgnored
            staged.delete();
            throw e;
        }
        return staged;
    }

    /**
     * Extracted from feature/files/AxmlBulkReplaceEngine.java:740-753.
     */
    @Nullable
    public static byte[] readBounded(InputStream is, int maxBytes) throws IOException {
        int initial = Math.max(1024, Math.min(Math.max(0, maxBytes), is.available()));
        ByteArrayOutputStream bos = new ByteArrayOutputStream(initial);
        byte[] buffer = new byte[64 * 1024];
        int total = 0;
        int read;
        while ((read = is.read(buffer)) > 0) {
            total += read;
            if (total > maxBytes) return null;
            bos.write(buffer, 0, read);
        }
        return bos.toByteArray();
    }

    /**
     * Extracted from feature/files/AxmlBulkReplaceEngine.java:755-764.
     */
    public static void replaceFile(File target, File temp) throws IOException {
        File backup = new File(target.getParentFile(), "." + target.getName() + ".axml.bak");
        if (backup.exists()) backup.delete();
        if (!target.renameTo(backup)) throw new IOException("cannot back up archive");
        if (!temp.renameTo(target)) {
            backup.renameTo(target);
            throw new IOException("cannot replace archive");
        }
        backup.delete();
    }
}