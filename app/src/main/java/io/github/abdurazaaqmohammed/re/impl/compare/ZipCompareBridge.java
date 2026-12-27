package io.github.abdurazaaqmohammed.re.impl.compare;

import android.content.Context;

import net.lingala.zip4j.model.FileHeader;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.abdurazaaqmohammed.domain.compare.core.CompareProgress;
import io.github.abdurazaaqmohammed.domain.compare.core.FilePair;
import io.github.abdurazaaqmohammed.domain.compare.rules.CompareRules;
import io.github.abdurazaaqmohammed.domain.compare.zip.ZipComparePort;
import io.github.abdurazaaqmohammed.domain.compare.zip.ZipDiffItem;
import io.github.abdurazaaqmohammed.domain.compare.zip.ZipDiffResult;
import io.github.abdurazaaqmohammed.util.archive.ZipCompat;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

/** Bridge for archive header comparison, entry extraction, sniffing, and temp cleanup. */
public class ZipCompareBridge implements ZipComparePort {

    private static final int SNIFF_BYTES = 4096;

    public ZipCompareBridge() {
    }

    public ZipCompareBridge(Context context) {
    }

    @Override
    public ZipDiffResult compareArchives(File zip1, File zip2, TransferControl control,
                                         CompareProgress progress) throws Exception {
        List<ZipDiffItem> items = new ArrayList<>();
        int modCount = 0;
        int addCount = 0;
        int remCount = 0;

        checkpoint(control);
        List<FileHeader> headers1 = ZipCompat.listHeaders(zip1);
        notifyProgress(progress, 15, 100);
        Map<String, FileHeader> entries1 = new HashMap<>();
        int total1 = Math.max(1, headers1.size());
        for (int i = 0; i < headers1.size(); i++) {
            checkpoint(control);
            FileHeader fh = headers1.get(i);
            if (fh != null && !fh.isDirectory()) {
                entries1.put(fh.getFileName(), fh);
            }
            if ((i & 127) == 127 || i + 1 == headers1.size()) {
                notifyScaled(progress, i + 1, total1, 15, 45);
            }
        }

        List<FileHeader> headers2 = ZipCompat.listHeaders(zip2);
        notifyProgress(progress, 55, 100);
        Map<String, FileHeader> entries2 = new HashMap<>();
        int total2 = Math.max(1, headers2.size());
        for (int i = 0; i < headers2.size(); i++) {
            checkpoint(control);
            FileHeader fh = headers2.get(i);
            if (fh != null && !fh.isDirectory()) {
                entries2.put(fh.getFileName(), fh);
            }
            if ((i & 127) == 127 || i + 1 == headers2.size()) {
                notifyScaled(progress, i + 1, total2, 55, 75);
            }
        }

        int totalDiff = Math.max(1, entries1.size());
        int diffIdx = 0;
        for (Map.Entry<String, FileHeader> e : entries1.entrySet()) {
            checkpoint(control);
            String name = e.getKey();
            FileHeader ze1 = e.getValue();
            FileHeader ze2 = entries2.remove(name);
            if (ze2 == null) {
                remCount++;
                items.add(new ZipDiffItem(name, ZipDiffItem.Status.REMOVED,
                        ze1.getUncompressedSize(), -1L));
            } else if (ze1.getCrc() != ze2.getCrc()
                    || ze1.getUncompressedSize() != ze2.getUncompressedSize()) {
                modCount++;
                items.add(new ZipDiffItem(name, ZipDiffItem.Status.MODIFIED,
                        ze1.getUncompressedSize(), ze2.getUncompressedSize()));
            }
            diffIdx++;
            if ((diffIdx & 127) == 127 || diffIdx == totalDiff) {
                notifyScaled(progress, diffIdx, totalDiff, 75, 95);
            }
        }

        for (Map.Entry<String, FileHeader> e : entries2.entrySet()) {
            addCount++;
            items.add(new ZipDiffItem(e.getKey(), ZipDiffItem.Status.ADDED,
                    -1L, e.getValue().getUncompressedSize()));
        }

        items.sort(Comparator.comparingInt((ZipDiffItem d) -> d.status.order)
                .thenComparing(d -> d.fileName.toLowerCase(Locale.ROOT)));
        notifyProgress(progress, 100, 100);
        return new ZipDiffResult(items, modCount, addCount, remCount);
    }

    @Override
    public FilePair extractPairToTemp(File appCacheDir, File zip1, File zip2, String entryName,
                                      TransferControl control, CompareProgress progress) throws Exception {
        File baseCache = appCacheDir != null ? appCacheDir : new File(".");
        File cacheRoot = new File(baseCache, "cmp_zip_tmp");
        if (!cacheRoot.exists()) cacheRoot.mkdirs();
        String leaf = new File(entryName).getName();
        if (leaf.isEmpty()) leaf = "entry";
        long stamp = System.nanoTime();
        File tmp1 = new File(cacheRoot, stamp + "_1_" + leaf);
        File tmp2 = new File(cacheRoot, stamp + "_2_" + leaf);
        try {
            long size1 = findEntrySize(zip1, entryName);
            long size2 = findEntrySize(zip2, entryName);
            long totalBytes = (size1 > 0 && size2 > 0) ? (size1 + size2) : -1L;
            if (totalBytes > 0) notifyBytes(progress, 0L, totalBytes);
            long[] copied = {0L};
            extractEntryWithProgress(zip1, entryName, tmp1, control, progress, copied, totalBytes);
            if (totalBytes <= 0) notifyProgress(progress, 1, 2);
            extractEntryWithProgress(zip2, entryName, tmp2, control, progress, copied, totalBytes);
            if (totalBytes > 0) notifyBytes(progress, totalBytes, totalBytes);
            else notifyProgress(progress, 2, 2);
            return new FilePair(tmp1, tmp2);
        } catch (Exception e) {
            deleteQuietly(tmp1);
            deleteQuietly(tmp2);
            throw e;
        }
    }

    @Override
    public boolean looksBinary(File file) {
        if (file == null || !file.isFile() || file.length() == 0) return false;
        byte[] buf = new byte[SNIFF_BYTES];
        int n;
        try (InputStream in = new FileInputStream(file)) {
            n = in.read(buf);
        } catch (Exception e) {
            return true;
        }
        if (n <= 0) return false;
        return CompareRules.defaultInstance().looksBinaryBytes(buf, n);
    }

    @Override
    public boolean pairLooksBinary(FilePair pair) {
        if (pair == null) return false;
        return looksBinary(pair.leftFile) || looksBinary(pair.rightFile);
    }

    @Override
    public boolean isCmpZipTemp(File appCacheDir, File f) {
        if (f == null || appCacheDir == null) return false;
        try {
            String root = new File(appCacheDir, "cmp_zip_tmp").getCanonicalPath();
            return f.getCanonicalPath().startsWith(root + File.separator);
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public void deleteOwnedTemp(File appCacheDir, File file) {
        if (isCmpZipTemp(appCacheDir, file)) deleteQuietly(file);
    }

    @Override
    public void deleteQuietly(File f) {
        if (f == null) return;
        try {
            if (f.exists()) f.delete();
        } catch (Exception ignored) {
        }
    }

    private static long findEntrySize(File zip, String entryName) {
        try {
            for (FileHeader fh : ZipCompat.listHeaders(zip)) {
                if (fh != null && entryName.equals(fh.getFileName())) {
                    return Math.max(0L, fh.getUncompressedSize());
                }
            }
        } catch (Exception ignored) {
        }
        return -1L;
    }

    private static void extractEntryWithProgress(File zip, String entryName, File outFile,
                                                 TransferControl control, CompareProgress progress,
                                                 long[] copied, long totalBytes) throws Exception {
        try (InputStream in = ZipCompat.openEntry(zip, entryName);
             FileOutputStream out = new FileOutputStream(outFile)) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) != -1) {
                checkpoint(control);
                out.write(buf, 0, n);
                copied[0] += n;
                if (totalBytes > 0) notifyBytes(progress, copied[0], totalBytes);
            }
        }
    }

    private static void checkpoint(TransferControl control) {
        if (control != null) {
            control.checkpoint();
        } else if (Thread.currentThread().isInterrupted()) {
            throw new TransferCancelledException();
        }
    }

    private static void notifyProgress(CompareProgress progress, int done, int total) {
        if (progress != null) progress.onProgress(done, total);
    }

    private static void notifyScaled(CompareProgress progress, int done, int total,
                                     int startPct, int endPct) {
        if (progress != null) progress.onScaledProgress(done, total, startPct, endPct);
    }

    private static void notifyBytes(CompareProgress progress, long done, long total) {
        if (progress != null) progress.onBytes(done, total);
    }
}
