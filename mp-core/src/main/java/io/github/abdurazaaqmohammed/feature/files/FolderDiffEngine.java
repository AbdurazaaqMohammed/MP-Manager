package io.github.abdurazaaqmohammed.feature.files;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.CRC32;

import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

/**
 * Compares two directories (Base pane vs Target pane).
 * Matches files by relative path, classifies their status:
 * ADDED (in target but not base), MODIFIED (different size or CRC32), IDENTICAL.
 */
public final class FolderDiffEngine {

    public interface ProgressListener {
        void onProgress(int done, int total, String currentName);
    }

    public enum DiffStatus {
        IDENTICAL,
        MODIFIED,
        ADDED
    }

    public static class DiffResult {
        public final Map<String, DiffStatus> statusByName = new HashMap<>();
        public int countAdded = 0;
        public int countModified = 0;
        public int countIdentical = 0;
    }

    private FolderDiffEngine() {}

    public static DiffResult compare(File baseFolder, File targetFolder) {
        return compare(baseFolder, targetFolder, null, null);
    }

    public static DiffResult compare(File baseFolder, File targetFolder,
                                     TransferControl control, ProgressListener progress) {
        DiffResult result = new DiffResult();
        if (targetFolder == null || !targetFolder.exists()) return result;

        Map<String, FileInfo> baseFiles = new HashMap<>();
        if (baseFolder != null && baseFolder.exists()) {
            File[] files = baseFolder.listFiles();
            if (files != null) {
                for (File f : files) {
                    if (control != null) control.checkpoint();
                    if (f != null && !f.getName().equals(".") && !f.getName().equals("..")) {
                        baseFiles.put(f.getName(), new FileInfo(f.isDirectory(), f.length()));
                    }
                }
            }
        }

        File[] targetFiles = targetFolder.listFiles();
        if (targetFiles != null) {
            int total = targetFiles.length;
            int done = 0;
            for (File tf : targetFiles) {
                if (control != null) control.checkpoint();
                done++;
                if (tf == null || tf.getName().equals(".") || tf.getName().equals("..")) {
                    if (progress != null) progress.onProgress(done, total, null);
                    continue;
                }
                String name = tf.getName();
                if (progress != null) progress.onProgress(done - 1, total, name);
                FileInfo baseInfo = baseFiles.get(name);
                if (baseInfo == null) {
                    result.statusByName.put(name, DiffStatus.ADDED);
                    result.countAdded++;
                } else if (baseInfo.isDirectory != tf.isDirectory()) {
                    result.statusByName.put(name, DiffStatus.MODIFIED);
                    result.countModified++;
                } else if (!tf.isDirectory()) {
                    if (baseInfo.length != tf.length()) {
                        result.statusByName.put(name, DiffStatus.MODIFIED);
                        result.countModified++;
                    } else {
                        // Same size: verify fast CRC32 if size > 0 and size < 50MB
                        File baseFile = new File(baseFolder, name);
                        if (isContentIdentical(baseFile, tf, control)) {
                            result.statusByName.put(name, DiffStatus.IDENTICAL);
                            result.countIdentical++;
                        } else {
                            result.statusByName.put(name, DiffStatus.MODIFIED);
                            result.countModified++;
                        }
                    }
                } else {
                    // Both directories: quick shallow check if counts match
                    File baseDir = new File(baseFolder, name);
                    String[] bList = baseDir.list();
                    String[] tList = tf.list();
                    int bCount = bList != null ? bList.length : 0;
                    int tCount = tList != null ? tList.length : 0;
                    if (bCount != tCount) {
                        result.statusByName.put(name, DiffStatus.MODIFIED);
                        result.countModified++;
                    } else {
                        result.statusByName.put(name, DiffStatus.IDENTICAL);
                        result.countIdentical++;
                    }
                }
                if (progress != null) progress.onProgress(done, total, name);
            }
        }

        return result;
    }

    private static boolean isContentIdentical(File f1, File f2, TransferControl control) {
        if (f1 == null || f2 == null || !f1.exists() || !f2.exists()) return false;
        long len1 = f1.length();
        long len2 = f2.length();
        if (len1 != len2) return false;
        if (len1 == 0) return true;
        // Avoid calculating CRC on files larger than 50MB to remain responsive
        if (len1 > 50L * 1024L * 1024L) return true;

        try {
            long crc1 = calculateCRC32(f1, control);
            long crc2 = calculateCRC32(f2, control);
            return crc1 == crc2;
        } catch (TransferCancelledException e) {
            throw e;
        } catch (Exception e) {
            return false;
        }
    }

    private static long calculateCRC32(File file, TransferControl control) {
        CRC32 crc = new CRC32();
        byte[] buffer = new byte[64 * 1024];
        try (InputStream is = new FileInputStream(file)) {
            int read;
            while ((read = is.read(buffer)) != -1) {
                if (control != null) control.checkpoint();
                crc.update(buffer, 0, read);
            }
            return crc.getValue();
        } catch (TransferCancelledException e) {
            throw e;
        } catch (Exception e) {
            return -1L;
        }
    }

    private record FileInfo(boolean isDirectory, long length) {}
}
