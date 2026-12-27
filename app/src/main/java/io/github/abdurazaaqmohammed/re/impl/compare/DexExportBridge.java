package io.github.abdurazaaqmohammed.re.impl.compare;

import android.content.Context;

import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.function.BooleanSupplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import io.github.abdurazaaqmohammed.domain.compare.arsc.ArscCompareOptions;
import io.github.abdurazaaqmohammed.domain.compare.core.CompareProgress;
import io.github.abdurazaaqmohammed.domain.compare.core.EntryTextSource;
import io.github.abdurazaaqmohammed.domain.compare.dex.ComparedClass;
import io.github.abdurazaaqmohammed.domain.compare.dex.DexExportPort;
import io.github.abdurazaaqmohammed.domain.compare.dex.MtcrExportRequest;
import io.github.abdurazaaqmohammed.domain.compare.dex.MtcrSession;
import io.github.abdurazaaqmohammed.domain.compare.dex.PendingSaveExport;
import io.github.abdurazaaqmohammed.domain.files.FileSorting;
import io.github.abdurazaaqmohammed.re.dex.DexCompareEngine;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Bridge implementing export coordination, atomic moves, and MTCR archive IO. */
public class DexExportBridge implements DexExportPort {

    private static final int IO_BUFFER_SIZE = 131072;
    private static final long STALE_CACHE_MAX_AGE_MS = 3600_000L;

    public DexExportBridge() {
    }

    public DexExportBridge(Context context) {
    }

    @Override
    public void moveExportFile(File cacheFile, File targetFile) throws IOException {
        if (cacheFile == null || targetFile == null) {
            throw new IOException("Missing export path");
        }
        if (cacheFile.getAbsolutePath().equals(targetFile.getAbsolutePath())) return;
        File parent = targetFile.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        if (!targetFile.exists() && cacheFile.renameTo(targetFile)) return;

        File staging = new File(parent != null ? parent : cacheFile.getParentFile(),
                "." + targetFile.getName() + "." + System.nanoTime() + ".tmp");
        try (InputStream in = new BufferedInputStream(new FileInputStream(cacheFile), IO_BUFFER_SIZE);
             OutputStream out = new BufferedOutputStream(new FileOutputStream(staging), IO_BUFFER_SIZE)) {
            FileUtils.copyFile(in, out);
            out.flush();
        } catch (IOException e) {
            deleteQuietly(staging);
            throw e;
        }
        if (targetFile.exists() && !targetFile.delete()) {
            deleteQuietly(staging);
            throw new IOException("Cannot replace existing file: " + targetFile.getAbsolutePath());
        }
        if (!staging.renameTo(targetFile)) {
            deleteQuietly(staging);
            throw new IOException("Failed to finalize file: " + targetFile.getAbsolutePath());
        }
        deleteQuietly(cacheFile);
    }

    @Override
    public void cleanupStaleExportCache(File cacheDir) {
        if (cacheDir == null || !cacheDir.isDirectory()) return;
        File[] children = cacheDir.listFiles();
        if (children == null) return;
        long cutoff = System.currentTimeMillis() - STALE_CACHE_MAX_AGE_MS;
        for (File child : children) {
            if (child.isFile() && child.lastModified() < cutoff) {
                deleteQuietly(child);
            }
        }
    }

    @Override
    public void deleteQuietly(File f) {
        if (f != null && f.exists()) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
    }

    @Override
    public PendingSaveExport newPendingSave(File cacheFile) {
        return new PendingSaveHandle(cacheFile);
    }

    @Override
    public MtcrSession openMtcr(File file, boolean initialArscMode,
                                String currentName1, String currentName2) throws IOException {
        ZipFile zip = new ZipFile(file);
        try {
            boolean arsc = initialArscMode;
            ArscCompareOptions arscOptions = null;
            String names1 = currentName1 == null ? "" : currentName1;
            String names2 = currentName2 == null ? "" : currentName2;

            ZipEntry infoEntry = zip.getEntry("info.json");
            if (infoEntry != null) {
                try (InputStream in = zip.getInputStream(infoEntry)) {
                    String jsonStr = new String(readAllBytes(in), StandardCharsets.UTF_8);
                    JSONObject obj = new JSONObject(jsonStr);
                    String mtcrType = obj.optString("type", "dex");
                    if ("arsc".equalsIgnoreCase(mtcrType)) {
                        arsc = true;
                        arscOptions = new ArscCompareOptions(
                                obj.optBoolean("ignoreResourceIds", true),
                                obj.optBoolean("includeTypeInfo", true),
                                obj.optBoolean("includeStringPool", false));
                    }
                    String f1 = obj.optString("file1", "");
                    String f2 = obj.optString("file2", "");
                    String n1 = obj.optString("name1", "");
                    String n2 = obj.optString("name2", "");
                    names1 = n1 != null && !n1.isEmpty() ? n1 : new File(f1 == null ? "" : f1).getName();
                    names2 = n2 != null && !n2.isEmpty() ? n2 : new File(f2 == null ? "" : f2).getName();
                } catch (Exception ignored) {
                }
            }
            if (names1 == null || names1.isEmpty()) names1 = file.getName();
            if (names2 == null) names2 = "";

            Set<String> aSet = new HashSet<>();
            Set<String> bSet = new HashSet<>();
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry ze = entries.nextElement();
                String name = ze.getName();
                if (name.startsWith("a/") && name.length() > 2) {
                    aSet.add(name.substring(2));
                } else if (name.startsWith("b/") && name.length() > 2) {
                    bSet.add(name.substring(2));
                }
            }

            Set<String> allPaths = new TreeSet<>(aSet);
            allPaths.addAll(bSet);
            List<ComparedClass> list = new ArrayList<>();
            for (String p : allPaths) {
                String type = arsc ? p : ("L" + p + ";");
                boolean inA = aSet.contains(p);
                boolean inB = bSet.contains(p);
                ComparedClass.Status status;
                if (inA && inB) status = ComparedClass.Status.CHANGED;
                else if (inA) status = ComparedClass.Status.REMOVED;
                else status = ComparedClass.Status.ADDED;
                list.add(new ComparedClass(type, status));
            }
            final boolean sortArsc = arsc;
            list.sort((c1, c2) -> FileSorting.compareNaturalIgnoreCase(
                    entryDisplayName(c1.type, sortArsc), entryDisplayName(c2.type, sortArsc)));

            return new MtcrSessionHandle(zip, arsc, names1, names2, arscOptions, list);
        } catch (RuntimeException e) {
            try {
                zip.close();
            } catch (Exception ignored) {
            }
            throw e;
        }
    }

    @Override
    public void writeMtcr(MtcrExportRequest request, EntryTextSource source,
                          BooleanSupplier cancelled, CompareProgress progress) throws Exception {
        if (request == null || request.outFile == null) {
            throw new IOException("Missing export target");
        }
        File outFile = request.outFile;
        File parentDir = outFile.getParentFile();
        if (parentDir != null && !parentDir.exists()) parentDir.mkdirs();

        final boolean arsc = request.arscMode;
        final List<ComparedClass> snapshot = request.entries;
        int threads = Math.min(6, Math.max(2, Runtime.getRuntime().availableProcessors()));
        ExecutorService pool = AppExecutors.cpu();
        List<Future<byte[][]>> futures = new ArrayList<>(64);
        try (ZipOutputStream zos = new ZipOutputStream(
                new BufferedOutputStream(new FileOutputStream(outFile), 131072))) {
            zos.setLevel(1);
            JSONObject info = new JSONObject();
            List<String> paths1 = request.paths1;
            List<String> paths2 = request.paths2;
            info.put("file1", paths1 != null && !paths1.isEmpty() ? paths1.get(0) : request.name1);
            info.put("file2", paths2 != null && !paths2.isEmpty() ? paths2.get(0) : request.name2);
            if (!request.name1.isEmpty()) info.put("name1", request.name1);
            if (!request.name2.isEmpty()) info.put("name2", request.name2);
            if (arsc) {
                info.put("ignoreResourceIds", request.arscOptions.ignoreResourceIds);
                info.put("includeTypeInfo", request.arscOptions.includeTypeInfo);
                info.put("includeStringPool", request.arscOptions.includeStringPool);
                info.put("type", "arsc");
            } else {
                info.put("ignoreDebugInfo", request.dexOptions.ignoreDebugInfo);
                info.put("ignoreNopInstruction", request.dexOptions.ignoreNopInstructions);
                info.put("ignoreOptimize", request.dexOptions.ignoreOptimizations);
                info.put("ignoreRegister", request.dexOptions.ignoreRegisterCount);
                info.put("type", "dex");
            }
            info.put("versionCode", 24011893);

            zos.putNextEntry(new ZipEntry("info.json"));
            zos.write(info.toString().getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();

            final int total = snapshot.size();
            final int batchSize = 64;
            for (int start = 0; start < total; start += batchSize) {
                if (isCancelled(cancelled) || Thread.currentThread().isInterrupted()) {
                    throw new IOException("Export cancelled");
                }
                int end = Math.min(total, start + batchSize);
                futures.clear();
                for (int i = start; i < end; i++) {
                    final ComparedClass cc = snapshot.get(i);
                    futures.add(pool.submit(() -> {
                        if (isCancelled(cancelled)) return new byte[][]{null, null};
                        byte[] leftBytes = null;
                        byte[] rightBytes = null;
                        if (cc.status == ComparedClass.Status.CHANGED
                                || cc.status == ComparedClass.Status.REMOVED) {
                            String leftText = source != null ? source.leftText(cc.type) : "";
                            if (leftText != null && !leftText.isEmpty()) {
                                leftBytes = leftText.getBytes(StandardCharsets.UTF_8);
                            }
                        }
                        if (cc.status == ComparedClass.Status.CHANGED
                                || cc.status == ComparedClass.Status.ADDED) {
                            String rightText = source != null ? source.rightText(cc.type) : "";
                            if (rightText != null && !rightText.isEmpty()) {
                                rightBytes = rightText.getBytes(StandardCharsets.UTF_8);
                            }
                        }
                        return new byte[][]{leftBytes, rightBytes};
                    }));
                }
                for (int i = start; i < end; i++) {
                    if (isCancelled(cancelled)) {
                        throw new IOException("Export cancelled");
                    }
                    ComparedClass cc = snapshot.get(i);
                    byte[][] pair = futures.get(i - start).get();
                    String inner = arsc ? cc.type : entryPathForClass(cc.type);
                    if (pair[0] != null) {
                        zos.putNextEntry(new ZipEntry("a/" + inner));
                        zos.write(pair[0]);
                        zos.closeEntry();
                    }
                    if (pair[1] != null) {
                        zos.putNextEntry(new ZipEntry("b/" + inner));
                        zos.write(pair[1]);
                        zos.closeEntry();
                    }
                }
                if (progress != null && (end == total || (end % 256) == 0)) {
                    progress.onProgress(end, total);
                }
            }
        } finally {
            for (Future<byte[][]> future : futures) future.cancel(true);
        }
    }

    private static boolean isCancelled(BooleanSupplier cancelled) {
        return cancelled != null && cancelled.getAsBoolean();
    }

    private static String entryDisplayName(String type, boolean arscMode) {
        if (type == null) return "";
        return arscMode ? type : DexCompareEngine.displayName(type);
    }

    private static String entryPathForClass(String type) {
        if (type == null) return "";
        return type.startsWith("L") && type.endsWith(";")
                ? type.substring(1, type.length() - 1)
                : type;
    }

    private static String readZipEntryText(ZipFile zf, String entryName) {
        if (zf == null) return "";
        ZipEntry ze = zf.getEntry(entryName);
        if (ze == null) return "";
        try (InputStream in = zf.getInputStream(ze)) {
            return new String(readAllBytes(in), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    private static byte[] readAllBytes(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        FileUtils.copyFile(in, out);
        return out.toByteArray();
    }

    private static final class PendingSaveHandle implements PendingSaveExport {
        private final File cacheFile;
        private boolean generationDone;
        private boolean cancelled;
        private boolean finalized;
        private File chosenTarget;
        private Throwable error;
        private Runnable dismissWaitingUi;

        PendingSaveHandle(File cacheFile) {
            this.cacheFile = cacheFile;
        }

        @Override
        public File getCacheFile() {
            return cacheFile;
        }

        @Override
        public synchronized boolean isCancelled() {
            return cancelled;
        }

        @Override
        public synchronized Action onCacheGenerated(Throwable error) {
            this.generationDone = true;
            this.error = error;
            if (cancelled) {
                finalized = true;
                return Action.CLEANUP_CACHE;
            }
            if (finalized || chosenTarget == null) return Action.NONE;
            finalized = true;
            return error != null ? Action.SHOW_ERROR : Action.MOVE_TO_TARGET;
        }

        @Override
        public synchronized Action onTargetChosen(File target) {
            if (cancelled) return Action.NONE;
            this.chosenTarget = target;
            if (!generationDone) return Action.WAIT_FOR_CACHE;
            if (finalized) return Action.NONE;
            finalized = true;
            return error != null ? Action.SHOW_ERROR : Action.MOVE_TO_TARGET;
        }

        @Override
        public synchronized Action onUserCancelled() {
            if (cancelled || chosenTarget != null || finalized) return Action.NONE;
            cancelled = true;
            if (generationDone) {
                finalized = true;
                return Action.CLEANUP_CACHE;
            }
            return Action.NONE;
        }

        @Override
        public synchronized Action onWaitingCancelled() {
            if (cancelled || finalized) return Action.NONE;
            cancelled = true;
            dismissWaitingUi = null;
            if (generationDone) {
                finalized = true;
                return Action.CLEANUP_CACHE;
            }
            return Action.NONE;
        }

        @Override
        public synchronized boolean attachWaitingDismiss(Runnable dismissCallback) {
            if (generationDone || cancelled || finalized) return false;
            this.dismissWaitingUi = dismissCallback;
            return true;
        }

        @Override
        public void dismissWaiting() {
            Runnable callback;
            synchronized (this) {
                callback = dismissWaitingUi;
                dismissWaitingUi = null;
            }
            if (callback != null) {
                try {
                    callback.run();
                } catch (Exception ignored) {
                }
            }
        }

        @Override
        public synchronized File getChosenTarget() {
            return chosenTarget;
        }

        @Override
        public synchronized Throwable getError() {
            return error;
        }
    }

    private static final class MtcrSessionHandle implements MtcrSession {
        private final ZipFile zip;
        private final boolean arsc;
        private final String label1;
        private final String label2;
        private final ArscCompareOptions arscOptions;
        private final List<ComparedClass> differences;

        MtcrSessionHandle(ZipFile zip, boolean arsc, String label1, String label2,
                          ArscCompareOptions arscOptions, List<ComparedClass> differences) {
            this.zip = zip;
            this.arsc = arsc;
            this.label1 = label1 == null ? "" : label1;
            this.label2 = label2 == null ? "" : label2;
            this.arscOptions = arscOptions;
            this.differences = new ArrayList<>(differences);
        }

        @Override
        public boolean isArscMode() {
            return arsc;
        }

        @Override
        public String getLabel1() {
            return label1;
        }

        @Override
        public String getLabel2() {
            return label2;
        }

        @Override
        public ArscCompareOptions getArscOptions() {
            return arscOptions;
        }

        @Override
        public List<ComparedClass> differences() {
            return new ArrayList<>(differences);
        }

        @Override
        public String leftText(String type) {
            String inner = arsc ? type : entryPathForClass(type);
            return readZipEntryText(zip, "a/" + inner);
        }

        @Override
        public String rightText(String type) {
            String inner = arsc ? type : entryPathForClass(type);
            return readZipEntryText(zip, "b/" + inner);
        }

        @Override
        public void close() {
            try {
                zip.close();
            } catch (Exception ignored) {
            }
        }
    }
}
