package io.github.abdurazaaqmohammed.data.apk.extract;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Environment;

import com.reandroid.apk.APKLogger;
import com.reandroid.apk.ApkBundle;
import com.reandroid.apkeditor.Util;
import com.reandroid.archive.ArchiveEntry;
import com.reandroid.archive.ArchiveFile;
import com.reandroid.archive.InputSource;

import androidx.preference.PreferenceManager;

import org.apache.commons.collections4.Predicate;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import net.lingala.zip4j.model.enums.CompressionLevel;

import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;
import io.github.abdurazaaqmohammed.domain.apk.extract.ApkExtractPort;
import io.github.abdurazaaqmohammed.domain.apk.extract.ExtractedApkEntry;
import io.github.abdurazaaqmohammed.domain.apk.extract.ExtractedVersionMatch;
import io.github.abdurazaaqmohammed.domain.apk.extract.OperationProgress;
import io.github.abdurazaaqmohammed.feature.apk.ApkIconHelper;
import io.github.abdurazaaqmohammed.feature.apk.DocumentsProviderInjector;
import io.github.abdurazaaqmohammed.feature.apk.ExtractedApksIndex;
import io.github.abdurazaaqmohammed.feature.apk.ExtractorIconCache;
import io.github.abdurazaaqmohammed.feature.apk.MergeUtil;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.utils.LegacyUtils;

/** Data adapter implementing APK extraction, index, and icon cache operations. */
public final class ApkExtractImpl implements ApkExtractPort {

    /** Shared process-wide icon cache so separate port lookups share memory hits. */
    private static final ExtractorIconCache ICON_CACHE = new ExtractorIconCache();

    private final Context appContext;

    public ApkExtractImpl(Context context) {
        Context app = context != null ? context.getApplicationContext() : null;
        this.appContext = app != null ? app : context;
    }

    @Override
    public File getOutputFolder() {
        try {
            String custom = UiPrefs.apkExtractDir(appContext, null);
            if (custom != null && !custom.trim().isEmpty()) {
                File dir = new File(custom.trim());
                if (dir.exists() || dir.mkdirs()) return dir;
            }
            String base = UiPrefs.appPathDir(appContext,
                    new File(Environment.getExternalStorageDirectory(), "MP Manager").getAbsolutePath());
            File dir = new File(base, "Extracted APKs");
            if (dir.exists() || dir.mkdirs()) return dir;
        } catch (Exception ignored) {
        }
        File appFolder = new File(new File(Environment.getExternalStorageDirectory(), "MP Manager"),
                "Extracted APKs");
        return appFolder.exists() || appFolder.mkdirs()
                ? appFolder : new File(Environment.getExternalStorageDirectory(), "Download");
    }

    @Override
    public File unusedFile(File dir, String name) {
        return FileUtils.getUnusedFile(dir, name);
    }

    @Override
    public String buildExtractFileName(String appName, String packageName, String versionName,
                                       boolean isSplit, boolean antisplit, boolean saveWithPkgName) {
        String base = sanitizeComponent(saveWithPkgName ? packageName : appName);
        String version = sanitizeComponent(versionName);
        StringBuilder name = new StringBuilder(base).append(" v").append(version).append(".apk");
        if (LegacyUtils.aboveSdk20 && isSplit && !antisplit) name.append('s');
        return name.toString();
    }

    private static String sanitizeComponent(String raw) {
        if (raw == null || raw.isEmpty()) return "app";
        return raw.replace('/', '_').replace('\\', '_');
    }

    @Override
    public File extractApk(File baseApk, String packageName, boolean isSplit, boolean antisplit,
                           File outputFile, OperationProgress progress) throws Exception {
        if (baseApk == null || outputFile == null) {
            throw new IOException("Missing input APK or output file");
        }
        File apkDirectory = baseApk.getParentFile();
        boolean split = LegacyUtils.aboveSdk20 && isSplit;
        if (split && apkDirectory == null) {
            throw new IOException("Cannot list " + baseApk.getPath());
        }
        ensureParent(outputFile);
        if (split && antisplit) {
            File finalOutput = outputFile;
            File mergedOutput = FileUtils.getUnusedFile(getOutputFolder(),
                    (packageName == null || packageName.isEmpty() ? "app" : packageName) + ".apk");
            boolean completed = false;
            try {
                checkpoint(progress);
                try (ApkBundle bundle = new ApkBundle()) {
                    bundle.loadApkDirectory(apkDirectory, false);
                    MergeUtil.applyPreferredCompression(bundle, appContext);
                    if (progress != null) bundle.setAPKLogger(loggerFor(progress));
                    File merged = MergeUtil.mergeBundle(bundle, appContext);
                    mergedOutput = merged;
                    checkpoint(progress);
                    if (isCancelled(progress)) throw new TransferCancelledException();
                    if (!merged.renameTo(finalOutput)) {
                        throw new IOException("Cannot move merged APK to " + finalOutput);
                    }
                    completed = true;
                }
            } catch (Exception e) {
                if (!completed) {
                    finalOutput.delete();
                    if (mergedOutput != null) mergedOutput.delete();
                }
                throw e;
            }
            return finalOutput;
        }
        if (split) {
            try {
                File[] rawFiles = apkDirectory.listFiles();
                if (rawFiles == null) throw new IOException("Cannot list " + apkDirectory);
                List<File> apkFiles = new ArrayList<>();
                long totalBytes = 0L;
                for (File f : rawFiles) {
                    if (f != null && f.isFile() && f.getName().toLowerCase(Locale.ROOT).endsWith(".apk")) {
                        apkFiles.add(f);
                        totalBytes += Math.max(0L, f.length());
                    }
                }
                if (apkFiles.isEmpty()) throw new IOException("No APK files found in " + apkDirectory);
                apkFiles.sort(Comparator.comparing((File f) -> !"base.apk".equalsIgnoreCase(f.getName()))
                        .thenComparing(File::getName, String.CASE_INSENSITIVE_ORDER));
                // Re-deflating already-compressed APKs at DEFLATE level 6 wastes tens of seconds
                // for negligible savings. Use single-pass STORED unless the user explicitly chose
                // a compression level in settings.
                boolean hasExplicitLevel = appContext != null
                        && PreferenceManager.getDefaultSharedPreferences(appContext)
                        .contains(MergeUtil.APK_COMPRESS_LEVEL_KEY);
                CompressionLevel level = MergeUtil.getPreferredCompressionLevel(appContext);
                boolean useStored = !hasExplicitLevel || level == CompressionLevel.NO_COMPRESSION;
                if (progress != null && totalBytes > 0L) progress.update(0L, totalBytes);
                List<NamedFileSource> sources = new ArrayList<>(apkFiles.size());
                for (File f : apkFiles) {
                    sources.add(NamedFileSource.fromFile(f));
                }
                if (useStored && canWriteZip32Stored(sources)) {
                    writeStoredZip(sources, outputFile, totalBytes, progress);
                } else {
                    int deflaterLevel = useStored ? Deflater.NO_COMPRESSION : MergeUtil.toDeflaterLevel(level);
                    writeDeflatedZip(sources, outputFile, totalBytes, deflaterLevel, progress);
                }
            } catch (Exception e) {
                outputFile.delete();
                throw e;
            }
            return outputFile;
        }
        checkpoint(progress);
        try {
            FileUtils.copyFile(baseApk, outputFile, transferListenerFor(progress));
        } catch (Exception e) {
            outputFile.delete();
            throw e;
        }
        return outputFile;
    }

    @Override
    public File extractArchiveEntry(File apkFile, String entryName, File destFile) throws Exception {
        if (apkFile == null || entryName == null || destFile == null) {
            throw new IOException("Missing archive entry parameters");
        }
        ensureParent(destFile);
        try (ArchiveFile zf = new ArchiveFile(apkFile)) {
            InputSource source = zf.getEntrySource(entryName);
            if (source == null) throw new IOException("Archive entry not found: " + entryName);
            source.write(destFile);
        } catch (Exception e) {
            destFile.delete();
            throw e;
        }
        return destFile;
    }

    @Override
    public File extractDexZip(File apkFile, File destZip, OperationProgress progress) throws Exception {
        if (apkFile == null || destZip == null) throw new IOException("Missing APK or output zip");
        ensureParent(destZip);
        try (java.util.zip.ZipFile izf = new java.util.zip.ZipFile(apkFile)) {
            List<ZipEntry> dexEntries = new ArrayList<>();
            long totalBytes = 0L;
            boolean allSizesKnown = true;
            for (int i = 1; ; i++) {
                checkpoint(progress);
                String entryName = i == 1 ? "classes.dex" : "classes" + i + ".dex";
                ZipEntry entry = izf.getEntry(entryName);
                if (entry == null) break;
                dexEntries.add(entry);
                long sz = entry.getSize();
                if (sz >= 0L) totalBytes += sz;
                else allSizesKnown = false;
            }
            if (!allSizesKnown) totalBytes = 0L;
            if (progress != null && totalBytes > 0L) progress.update(0L, totalBytes);
            // Use the split-APK default. Source DEX entries are already compressed.
            // Re-deflation wastes time unless the user picked a level explicitly.
            boolean hasExplicitLevel = appContext != null
                    && PreferenceManager.getDefaultSharedPreferences(appContext)
                    .contains(MergeUtil.APK_COMPRESS_LEVEL_KEY);
            CompressionLevel level = MergeUtil.getPreferredCompressionLevel(appContext);
            boolean useStored = !hasExplicitLevel || level == CompressionLevel.NO_COMPRESSION;
            List<NamedFileSource> sources = new ArrayList<>(dexEntries.size());
            for (ZipEntry entry : dexEntries) {
                sources.add(NamedFileSource.fromZipEntry(izf, entry));
            }
            if (useStored && canWriteZip32Stored(sources)) {
                writeStoredZip(sources, destZip, totalBytes, progress);
            } else {
                int deflaterLevel = useStored ? Deflater.NO_COMPRESSION : MergeUtil.toDeflaterLevel(level);
                writeDeflatedZip(sources, destZip, totalBytes, deflaterLevel, progress);
            }
            if (isCancelled(progress)) throw new TransferCancelledException();
        } catch (Exception e) {
            destZip.delete();
            throw e;
        }
        return destZip;
    }

    private static final int CHUNK_BYTES = 64 * 1024;
    private static final int IO_BUF_BYTES = 256 * 1024;
    private static final long ZIP32_MAX = 0xFFFFFFFFL;

    private interface NamedFileSource {
        String name();
        long knownSize();
        long lastModified();
        InputStream open() throws IOException;

        static NamedFileSource fromFile(File file) {
            return new NamedFileSource() {
                @Override public String name() { return file.getName(); }
                @Override public long knownSize() { return Math.max(0L, file.length()); }
                @Override public long lastModified() { return file.lastModified(); }
                @Override public InputStream open() throws IOException {
                    return new BufferedInputStream(new FileInputStream(file), IO_BUF_BYTES);
                }
            };
        }

        static NamedFileSource fromZipEntry(java.util.zip.ZipFile zip, ZipEntry entry) {
            return new NamedFileSource() {
                @Override public String name() { return entry.getName(); }
                @Override public long knownSize() { return Math.max(0L, entry.getSize()); }
                @Override public long lastModified() { return entry.getTime(); }
                @Override public InputStream open() throws IOException {
                    return new BufferedInputStream(zip.getInputStream(entry), IO_BUF_BYTES);
                }
            };
        }
    }

    private static boolean canWriteZip32Stored(List<NamedFileSource> sources) {
        if (sources.size() >= 0xFFFF) return false;
        long total = 0L;
        for (NamedFileSource s : sources) {
            long sz = s.knownSize();
            if (sz >= ZIP32_MAX) return false;
            total += sz + 128L + s.name().getBytes(StandardCharsets.UTF_8).length * 2L;
            if (total >= ZIP32_MAX) return false;
        }
        return true;
    }

    /**
     * Single-pass STORED ZIP32 writer with a 256 KB buffer, 64 KB pause/cancel checkpoints,
     * and live byte progress. Writes each entry once and seeks back to fill the CRC32 and
     * size fields in its local header so no extra pre-pass or data descriptor is needed.
     */
    private static void writeStoredZip(List<NamedFileSource> sources, File outFile,
                                       long totalBytes, OperationProgress progress) throws Exception {
        byte[] buf = new byte[CHUNK_BYTES];
        long done = 0L;
        List<CentralRecord> records = new ArrayList<>(sources.size());
        long offset = 0L;
        try (RandomAccessFile raf = new RandomAccessFile(outFile, "rw")) {
            raf.setLength(0L);
            for (NamedFileSource src : sources) {
                checkpoint(progress);
                if (progress != null) progress.onMessage(src.name());
                byte[] nameBytes = src.name().getBytes(StandardCharsets.UTF_8);
                int dosTime = toDosTime(src.lastModified());
                int dosDate = toDosDate(src.lastModified());
                long localHeaderOffset = offset;
                if (localHeaderOffset >= ZIP32_MAX) {
                    throw new IOException("ZIP32 offset limit exceeded for " + src.name());
                }
                // Local File Header (30 bytes + UTF-8 filename)
                byte[] lfh = new byte[30 + nameBytes.length];
                putIntLE(lfh, 0, 0x04034B50);
                putShortLE(lfh, 4, 20);          // version needed: 2.0
                putShortLE(lfh, 6, 0x0800);      // UTF-8 filename flag
                putShortLE(lfh, 8, 0);           // method: STORED
                putShortLE(lfh, 10, dosTime);
                putShortLE(lfh, 12, dosDate);
                // CRC32 (14), compressed size (18), uncompressed size (22) patched after copy
                putShortLE(lfh, 26, nameBytes.length);
                putShortLE(lfh, 28, 0);
                System.arraycopy(nameBytes, 0, lfh, 30, nameBytes.length);
                raf.write(lfh);
                offset += lfh.length;

                CRC32 crc = new CRC32();
                long entryBytes = 0L;
                try (InputStream in = src.open()) {
                    int n;
                    while (true) {
                        checkpoint(progress);
                        n = in.read(buf);
                        if (n == -1) break;
                        if (n == 0) continue;
                        crc.update(buf, 0, n);
                        raf.write(buf, 0, n);
                        entryBytes += n;
                        if (entryBytes >= ZIP32_MAX) {
                            throw new IOException("ZIP32 entry size limit exceeded for " + src.name());
                        }
                        done += n;
                        if (progress != null && totalBytes > 0L) {
                            progress.update(done, totalBytes);
                        }
                    }
                }
                long dataEnd = offset + entryBytes;
                int crcVal = (int) crc.getValue();
                byte[] patch = new byte[12];
                putIntLE(patch, 0, crcVal);
                putIntLE(patch, 4, (int) entryBytes);
                putIntLE(patch, 8, (int) entryBytes);
                raf.seek(localHeaderOffset + 14);
                raf.write(patch);
                raf.seek(dataEnd);
                offset = dataEnd;
                records.add(new CentralRecord(nameBytes, dosTime, dosDate, crcVal,
                        (int) entryBytes, (int) localHeaderOffset));
            }
            long cdOffset = offset;
            if (cdOffset >= ZIP32_MAX) throw new IOException("ZIP32 central directory offset exceeded");
            long cdSize = 0L;
            for (CentralRecord rec : records) {
                byte[] cdh = new byte[46 + rec.nameBytes.length];
                putIntLE(cdh, 0, 0x02014B50);
                putShortLE(cdh, 4, 20);          // version made by
                putShortLE(cdh, 6, 20);          // version needed
                putShortLE(cdh, 8, 0x0800);      // UTF-8 filename flag
                putShortLE(cdh, 10, 0);          // method: STORED
                putShortLE(cdh, 12, rec.dosTime);
                putShortLE(cdh, 14, rec.dosDate);
                putIntLE(cdh, 16, rec.crc);
                putIntLE(cdh, 20, rec.size);
                putIntLE(cdh, 24, rec.size);
                putShortLE(cdh, 28, rec.nameBytes.length);
                putIntLE(cdh, 42, rec.localHeaderOffset);
                System.arraycopy(rec.nameBytes, 0, cdh, 46, rec.nameBytes.length);
                raf.write(cdh);
                cdSize += cdh.length;
            }
            byte[] eocd = new byte[22];
            putIntLE(eocd, 0, 0x06054B50);
            putShortLE(eocd, 8, records.size());
            putShortLE(eocd, 10, records.size());
            putIntLE(eocd, 12, (int) cdSize);
            putIntLE(eocd, 16, (int) cdOffset);
            raf.write(eocd);
        }
    }

    private static void writeDeflatedZip(List<NamedFileSource> sources, File outFile,
                                         long totalBytes, int deflaterLevel,
                                         OperationProgress progress) throws Exception {
        byte[] buf = new byte[CHUNK_BYTES];
        long done = 0L;
        try (ZipOutputStream zos = new ZipOutputStream(
                new BufferedOutputStream(new FileOutputStream(outFile), IO_BUF_BYTES))) {
            zos.setLevel(deflaterLevel);
            for (NamedFileSource src : sources) {
                checkpoint(progress);
                if (progress != null) progress.onMessage(src.name());
                ZipEntry entry = new ZipEntry(src.name());
                long mtime = src.lastModified();
                if (mtime > 0L) entry.setTime(mtime);
                zos.putNextEntry(entry);
                try (InputStream in = src.open()) {
                    int n;
                    while (true) {
                        checkpoint(progress);
                        n = in.read(buf);
                        if (n == -1) break;
                        if (n == 0) continue;
                        zos.write(buf, 0, n);
                        done += n;
                        if (progress != null && totalBytes > 0L) {
                            progress.update(done, totalBytes);
                        }
                    }
                }
                zos.closeEntry();
            }
        }
    }

    private record CentralRecord(byte[] nameBytes, int dosTime, int dosDate,
                                 int crc, int size, int localHeaderOffset) {
    }

    private static void putShortLE(byte[] buf, int off, int val) {
        buf[off] = (byte) (val & 0xFF);
        buf[off + 1] = (byte) ((val >>> 8) & 0xFF);
    }

    private static void putIntLE(byte[] buf, int off, int val) {
        buf[off] = (byte) (val & 0xFF);
        buf[off + 1] = (byte) ((val >>> 8) & 0xFF);
        buf[off + 2] = (byte) ((val >>> 16) & 0xFF);
        buf[off + 3] = (byte) ((val >>> 24) & 0xFF);
    }

    private static int toDosTime(long millis) {
        java.util.Calendar c = java.util.Calendar.getInstance();
        if (millis > 0L) c.setTimeInMillis(millis);
        return ((c.get(java.util.Calendar.HOUR_OF_DAY) & 0x1F) << 11)
                | ((c.get(java.util.Calendar.MINUTE) & 0x3F) << 5)
                | ((c.get(java.util.Calendar.SECOND) / 2) & 0x1F);
    }

    private static int toDosDate(long millis) {
        java.util.Calendar c = java.util.Calendar.getInstance();
        if (millis > 0L) c.setTimeInMillis(millis);
        int year = Math.min(127, Math.max(0, c.get(java.util.Calendar.YEAR) - 1980));
        return (year << 9)
                | (((c.get(java.util.Calendar.MONTH) + 1) & 0x0F) << 5)
                | (c.get(java.util.Calendar.DAY_OF_MONTH) & 0x1F);
    }

    @Override
    public File extractNativeLibs(File baseApk, File destDir, OperationProgress progress) throws Exception {
        if (baseApk == null || destDir == null) throw new IOException("Missing base APK or output dir");
        File[] files = baseApk.getParentFile() != null ? baseApk.getParentFile().listFiles() : null;
        if (files == null) return destDir;
        if (!destDir.isDirectory()) destDir.mkdirs();
        for (File f : files) {
            checkpoint(progress);
            if (f.isFile() && f.getName().toLowerCase(Locale.ROOT).endsWith(".apk")) {
                try (ArchiveFile zf = new ArchiveFile(f)) {
                    Predicate<ArchiveEntry> libOnly = entry -> entry.getName().startsWith("lib/");
                    APKLogger logger = loggerFor(progress);
                    if (logger != null) zf.extractAll(destDir, libOnly, logger);
                    else zf.extractAll(destDir, libOnly);
                }
            }
        }
        return destDir;
    }

    @Override
    public List<File> collectShareFiles(File baseApk, boolean isSplit, boolean antisplit,
                                        OperationProgress progress) throws Exception {
        List<File> out = new ArrayList<>();
        if (baseApk == null) return out;
        checkpoint(progress);
        if (isSplit && antisplit) {
            File apkDir = baseApk.getParentFile();
            File merged = null;
            try (ApkBundle bundle = new ApkBundle()) {
                bundle.loadApkDirectory(apkDir);
                MergeUtil.applyPreferredCompression(bundle, appContext);
                if (progress != null) bundle.setAPKLogger(loggerFor(progress));
                merged = MergeUtil.mergeBundle(bundle, appContext);
                if (isCancelled(progress)) {
                    if (merged != null) merged.delete();
                    throw new TransferCancelledException();
                }
            } catch (Exception e) {
                if (isCancelled(progress) && merged != null) merged.delete();
                throw e;
            }
            if (merged != null) out.add(merged);
            return out;
        }
        if (isSplit) {
            File[] files = baseApk.getParentFile() != null ? baseApk.getParentFile().listFiles() : null;
            if (files != null) {
                for (File f : files) {
                    checkpoint(progress);
                    if (f.isFile() && f.getName().toLowerCase(Locale.ROOT).endsWith(".apk")) {
                        out.add(f);
                    }
                }
            }
            if (out.isEmpty()) out.add(baseApk);
            return out;
        }
        out.add(baseApk);
        return out;
    }

    @Override
    public void deleteDirectory(File dir) {
        if (dir != null) Util.deleteDir(dir);
    }

    private static void ensureParent(File file) {
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory()) parent.mkdirs();
    }

    private static boolean isCancelled(OperationProgress progress) {
        return progress != null && (progress.isCancelled() || Thread.currentThread().isInterrupted());
    }

    private static void checkpoint(OperationProgress progress) throws Exception {
        if (isCancelled(progress)) throw new TransferCancelledException();
        if (progress != null) progress.checkpoint();
    }

    private static FileUtils.TransferListener transferListenerFor(OperationProgress progress) {
        if (progress == null) return null;
        return new FileUtils.TransferListener() {
            private long fileTotal = -1L;
            private long bytesDone = 0L;

            @Override
            public void onFile(File source, File destination) {
                bytesDone = 0L;
                fileTotal = source != null ? source.length() : -1L;
                progress.onMessage(destination != null ? destination.getName()
                        : (source != null ? source.getName() : ""));
                if (fileTotal > 0L) progress.update(0L, fileTotal);
            }

            @Override
            public void onFileSize(long totalBytes) {
                if (totalBytes > 0L) {
                    fileTotal = totalBytes;
                    progress.update(bytesDone, fileTotal);
                }
            }

            @Override
            public void onBytes(long count) {
                if (count <= 0L) return;
                bytesDone += count;
                if (fileTotal > 0L) progress.update(bytesDone, fileTotal);
            }

            @Override
            public void checkpoint() {
                if (isCancelled(progress)) throw new TransferCancelledException();
                try {
                    progress.checkpoint();
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            }
        };
    }

    private static APKLogger loggerFor(OperationProgress progress) {
        if (progress == null) return null;
        return new APKLogger() {
            @Override
            public void logMessage(String s) {
                progress.onMessage(s);
            }

            @Override
            public void logError(String s, Throwable t) {
            }

            @Override
            public void logVerbose(String s) {
                progress.onMessage(s);
            }

            @Override
            public void checkCancelled() {
                if (ApkExtractImpl.isCancelled(progress)) throw new TransferCancelledException();
                try {
                    progress.checkpoint();
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            }

            @Override
            public boolean isCancelled() {
                return ApkExtractImpl.isCancelled(progress);
            }

            @Override
            public void close() {
            }
        };
    }

    // ---- Extracted APKs index ----

    @Override
    public String normalizeExtractKey(String raw) {
        return ExtractedApksIndex.normalizeKey(raw);
    }

    @Override
    public int compareVersions(String v1, String v2) {
        return ExtractedApksIndex.compareVersions(v1, v2);
    }

    @Override
    public Map<String, List<ExtractedApkEntry>> scanExtractedIndex() {
        Map<String, List<ExtractedApksIndex.Entry>> raw = ExtractedApksIndex.scanExtractedFolder(appContext);
        Map<String, List<ExtractedApkEntry>> out = new HashMap<>();
        if (raw != null) {
            for (Map.Entry<String, List<ExtractedApksIndex.Entry>> e : raw.entrySet()) {
                List<ExtractedApkEntry> list = new ArrayList<>();
                if (e.getValue() != null) {
                    for (ExtractedApksIndex.Entry entry : e.getValue()) {
                        if (entry != null) list.add(new ExtractedApkEntry(entry.file, entry.version));
                    }
                }
                out.put(e.getKey(), list);
            }
        }
        return out;
    }

    @Override
    public List<ExtractedApkEntry> entriesForApp(Map<String, List<ExtractedApkEntry>> index,
                                                 String appName, String packageName) {
        if (index == null || index.isEmpty()) return Collections.emptyList();
        List<ExtractedApkEntry> list = null;
        if (appName != null) list = index.get(normalizeExtractKey(appName));
        if ((list == null || list.isEmpty()) && packageName != null) {
            list = index.get(normalizeExtractKey(packageName));
        }
        return list != null ? list : Collections.emptyList();
    }

    @Override
    public ExtractedVersionMatch findExtractedMatch(Map<String, List<ExtractedApkEntry>> index,
                                                    String appName, String packageName,
                                                    String installedVersionName) {
        List<ExtractedApkEntry> entries = entriesForApp(index, appName, packageName);
        if (entries.isEmpty()) return null;
        ExtractedApkEntry newest = null;
        for (ExtractedApkEntry e : entries) {
            if (e == null) continue;
            if (newest == null || compareVersions(e.version, newest.version) > 0) newest = e;
        }
        if (newest == null) return null;
        String installedVer = installedVersionName != null ? installedVersionName.trim() : "";
        int cmp = compareVersions(newest.version, installedVer);
        int status = cmp == 0 ? ExtractedVersionMatch.STATUS_SAME
                : (cmp > 0 ? ExtractedVersionMatch.STATUS_NEWER : ExtractedVersionMatch.STATUS_OLDER);
        return new ExtractedVersionMatch(newest.file, newest.version, status);
    }

    // ---- Icon cache ----

    @Override
    public Bitmap getMemoryIcon(String packageName, int versionCode) {
        Drawable d = ICON_CACHE.getMemory(packageName, versionCode);
        return d != null ? ExtractorIconCache.toBitmap(d) : null;
    }

    @Override
    public Bitmap getDiskIcon(String packageName, int versionCode) {
        Drawable d = ICON_CACHE.getDisk(appContext, packageName, versionCode);
        return d != null ? ExtractorIconCache.toBitmap(d) : null;
    }

    @Override
    public void cacheIcon(String packageName, int versionCode, Bitmap icon) {
        if (icon == null || packageName == null || appContext == null) return;
        ICON_CACHE.put(appContext, packageName, versionCode,
                new BitmapDrawable(appContext.getResources(), icon));
    }

    @Override
    public Bitmap loadAppIcon(String packageName) {
        if (packageName == null || appContext == null) return null;
        try {
            PackageManager pm = appContext.getPackageManager();
            PackageInfo pi = pm.getPackageInfo(packageName, 0);
            if (pi == null || pi.applicationInfo == null) return null;
            Drawable d = pi.applicationInfo.loadIcon(pm);
            Bitmap bm = ExtractorIconCache.toBitmap(d);
            if (bm != null) cacheIcon(packageName, pi.versionCode, bm);
            return bm;
        } catch (Exception ignored) {
            return null;
        }
    }

    @Override
    public Bitmap getCachedOrLoadIcon(String packageName, int versionCode) {
        Bitmap bm = getMemoryIcon(packageName, versionCode);
        if (bm == null) bm = getDiskIcon(packageName, versionCode);
        if (bm == null) bm = loadAppIcon(packageName);
        return bm;
    }

    @Override
    public Bitmap loadArchiveIcon(String path) {
        try {
            Drawable d = ApkIconHelper.getApkIcon(appContext, path);
            return d != null ? ExtractorIconCache.toBitmap(d) : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    @Override
    public boolean writeAppIconPng(String packageName, File outFile) {
        if (packageName == null || outFile == null || appContext == null) return false;
        try {
            ensureParent(outFile);
            PackageManager pm = appContext.getPackageManager();
            PackageInfo pi = pm.getPackageInfo(packageName, 0);
            ApplicationInfo info = pi != null ? pi.applicationInfo : null;
            if (info == null) return false;
            Bitmap bm = ExtractorIconCache.toBitmap(info.loadIcon(pm));
            if (bm == null) return false;
            try (OutputStream os = new FileOutputStream(outFile)) {
                return bm.compress(Bitmap.CompressFormat.PNG, 100, os);
            }
        } catch (Exception e) {
            outFile.delete();
            return false;
        }
    }

    // ---- Documents-provider repack helpers ----

    @Override
    public String providerAuthorityFor(String packageName) {
        return DocumentsProviderInjector.authorityFor(packageName);
    }

    @Override
    public boolean hasDocumentsProvider(File apkFile, String authority) {
        return DocumentsProviderInjector.hasProvider(apkFile, authority);
    }

    @Override
    public File buildDocumentsProviderDex(File workDir) throws IOException {
        return DocumentsProviderInjector.buildProviderDex(appContext, workDir);
    }

    @Override
    public File buildDocumentsProviderDexFrom(File sourceApk, File workDir) throws IOException {
        return DocumentsProviderInjector.buildProviderDex(sourceApk, workDir);
    }

    @Override
    public File patchDocumentsProviderManifest(File apkFile, String authority, File outFile) throws IOException {
        return DocumentsProviderInjector.patchManifest(apkFile, authority, outFile);
    }

    @Override
    public String nextDexEntryName(File apkFile) throws IOException {
        return DocumentsProviderInjector.nextDexName(apkFile);
    }

    @Override
    public String documentsProviderClassName() {
        return DocumentsProviderInjector.PROVIDER_CLASS;
    }
}
