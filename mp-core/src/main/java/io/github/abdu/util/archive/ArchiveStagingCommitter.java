package io.github.abdu.util.archive;

import android.os.Build;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import io.github.abdu.util.archive.ArchiveStagingSession.CommitPlan;
import io.github.abdu.util.archive.ArchiveStagingSession.PendingUpsert;
import io.github.abdu.util.io.FileUtils;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.CompressionLevel;
import net.lingala.zip4j.model.enums.CompressionMethod;
import net.lingala.zip4j.model.enums.EncryptionMethod;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;

/**
 * Commits an {@link ArchiveStagingSession} back to its target ZIP/APK in one
 * consolidated pass, using {@link IncrementalZipUpdater} when supported and
 * falling back to legacy streams or Zip4j for encrypted / ZIP64 archives.
 */
public final class ArchiveStagingCommitter {

    public enum Result {
        SAVED,
        UNCHANGED
    }

    private ArchiveStagingCommitter() {
    }

    public static Result commit(
            @NonNull ArchiveStagingSession session,
            @Nullable char[] password,
            boolean genBackup) throws IOException {
        File zipFile = session.archiveFile();
        if (!zipFile.isFile()) {
            throw new IOException("Archive no longer exists: " + zipFile);
        }
        List<ArchiveBrowseUtil.RawEntry> baseEntries = ArchiveBrowseUtil.listEntries(zipFile, password);
        CommitPlan plan = ArchiveStagingStore.buildCommitPlan(session, baseEntries);
        if (plan.isEmpty()) {
            return Result.UNCHANGED;
        }
        if (genBackup) {
            FileUtils.backupOnce(zipFile);
        }

        File commitTmp = new File(session.sessionDir(), "commit_tmp");
        try {
            ArchiveStagingSession.deleteRecursive(commitTmp);
            Set<String> effectiveDeletes = new LinkedHashSet<>(plan.deletes());
            Map<String, String> effectiveRenames = new LinkedHashMap<>(plan.renames());
            Map<String, PendingUpsert> effectiveUpserts = new LinkedHashMap<>(plan.upserts());
            List<String> effectiveEmptyDirs = new ArrayList<>(plan.emptyDirs());

            resolveCollidingRenames(
                    zipFile, password, baseEntries, commitTmp,
                    effectiveDeletes, effectiveRenames, effectiveUpserts, effectiveEmptyDirs);

            if (!tryIncrementalCommit(zipFile, password, effectiveDeletes, effectiveRenames,
                    effectiveUpserts, effectiveEmptyDirs)) {
                boolean encrypted = ArchiveBrowseUtil.hasEncryptedEntries(zipFile);
                if (!encrypted && isLegacyApiLevel()) {
                    commitLegacy(zipFile, effectiveDeletes, effectiveRenames,
                            effectiveUpserts, effectiveEmptyDirs, commitTmp);
                } else {
                    commitWithZip4j(zipFile, password, effectiveDeletes, effectiveRenames,
                            effectiveUpserts, effectiveEmptyDirs, commitTmp);
                }
            }
            ArchiveBrowseUtil.invalidateCache(zipFile);
            return Result.SAVED;
        } finally {
            ArchiveStagingSession.deleteRecursive(commitTmp);
        }
    }

    private static boolean isLegacyApiLevel() {
        try {
            return Build.VERSION.SDK_INT > 0 && Build.VERSION.SDK_INT < Build.VERSION_CODES.O;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * Converts any rename whose source path is also the target of an upsert, mkdir,
     * or another rename (e.g. rename(a->b) + upsert(a), or swap cycles a<->b) into
     * extracted upserts so both {@link IncrementalZipUpdater} and Zip4j handle it cleanly.
     */
    private static void resolveCollidingRenames(
            File zipFile,
            @Nullable char[] password,
            List<ArchiveBrowseUtil.RawEntry> baseEntries,
            File commitTmp,
            Set<String> deletes,
            Map<String, String> renames,
            Map<String, PendingUpsert> upserts,
            List<String> emptyDirs) throws IOException {
        if (renames.isEmpty()) return;

        Set<String> emptyDirSet = new HashSet<>(emptyDirs);
        Set<String> renameTargets = new HashSet<>();
        for (String target : renames.values()) {
            renameTargets.add(ArchiveStagingSession.normalizePath(target, target.endsWith("/")));
        }

        List<String> collidingOldPaths = new ArrayList<>();
        for (Map.Entry<String, String> r : renames.entrySet()) {
            String oldRaw = r.getKey();
            boolean isDir = oldRaw.endsWith("/");
            String oldNorm = ArchiveStagingSession.normalizePath(oldRaw, isDir);
            if (upserts.containsKey(oldNorm)
                    || emptyDirSet.contains(oldNorm)
                    || renameTargets.contains(oldNorm)) {
                collidingOldPaths.add(oldRaw);
            }
        }
        if (collidingOldPaths.isEmpty()) return;

        Map<String, Integer> storedMethods = readStoredMethodMap(zipFile);
        if (!commitTmp.isDirectory() && !commitTmp.mkdirs()) {
            throw new IOException("Could not create temp dir: " + commitTmp);
        }
        int counter = 0;
        for (String oldRaw : collidingOldPaths) {
            String newTarget = renames.remove(oldRaw);
            if (newTarget == null) continue;
            boolean isDir = oldRaw.endsWith("/");
            if (isDir) {
                String normDir = ArchiveStagingSession.normalizePath(newTarget, true);
                if (!emptyDirSet.contains(normDir)) {
                    emptyDirs.add(newTarget);
                    emptyDirSet.add(normDir);
                }
            } else {
                File extracted = new File(commitTmp, "ren_" + (counter++) + ".bin");
                ArchiveBrowseUtil.extractEntry(zipFile, oldRaw, extracted, password);
                Integer m = storedMethods.get(oldRaw);
                Boolean storeOverride = m != null ? (m == 0) : null;
                upserts.put(newTarget, new PendingUpsert(newTarget, extracted, storeOverride));
            }
        }
        for (String oldRaw : collidingOldPaths) {
            boolean isDir = oldRaw.endsWith("/");
            String oldNorm = ArchiveStagingSession.normalizePath(oldRaw, isDir);
            if (!upserts.containsKey(oldNorm) && !emptyDirSet.contains(oldNorm)) {
                deletes.add(oldRaw);
            }
        }
        deletes.removeIf(d -> {
            String norm = ArchiveStagingSession.normalizePath(d, d.endsWith("/"));
            return upserts.containsKey(norm) || emptyDirSet.contains(norm);
        });
    }

    private static Map<String, Integer> readStoredMethodMap(File zipFile) {
        Map<String, Integer> methods = new HashMap<>();
        try {
            IncrementalZipUpdater probe = new IncrementalZipUpdater(zipFile);
            for (Map.Entry<String, IncrementalZipUpdater.ZipEntryRecord> e : probe.getExistingEntries().entrySet()) {
                methods.put(e.getKey(), e.getValue().method);
            }
        } catch (Exception ignored) {
        }
        return methods;
    }

    private static boolean tryIncrementalCommit(
            File zipFile,
            @Nullable char[] password,
            Set<String> deletes,
            Map<String, String> renames,
            Map<String, PendingUpsert> upserts,
            List<String> emptyDirs) throws IOException {
        if (ArchiveBrowseUtil.hasEncryptedEntries(zipFile)) return false;
        if (password != null && password.length > 0) {
            try (ZipFile zf = ZipCompat.openZip(zipFile, password)) {
                if (zf.isEncrypted()) return false;
            } catch (Exception ignored) {
            }
        }
        try {
            IncrementalZipUpdater updater = new IncrementalZipUpdater(zipFile);
            if (!updater.isSupported()) return false;
            Map<String, IncrementalZipUpdater.ZipEntryRecord> existing = updater.getExistingEntries();
            for (String del : deletes) {
                if (!existing.containsKey(del)) return false;
            }
            for (String renOld : renames.keySet()) {
                if (!existing.containsKey(renOld)) return false;
            }

            for (String del : deletes) {
                updater.delete(del);
            }
            for (Map.Entry<String, String> r : renames.entrySet()) {
                updater.rename(r.getKey(), r.getValue());
            }
            for (PendingUpsert u : upserts.values()) {
                String name = u.entryPath();
                IncrementalZipUpdater.ZipEntryRecord rec = existing.get(name);
                boolean store = u.storeOverride() != null
                        ? u.storeOverride()
                        : (ApkZipAlignUtil.mustStore(name) || (rec != null && rec.method == 0));
                updater.addOrReplace(name, u.payloadFile(), !store);
            }
            for (String emptyDir : emptyDirs) {
                updater.addOrReplace(emptyDir, new byte[0], false);
            }

            if (!updater.isSupported()) return false;
            updater.commitTo(zipFile);
            return true;
        } catch (IOException | RuntimeException e) {
            if (!zipFile.isFile()) throw new IOException(e);
            return false;
        }
    }

    private static void commitWithZip4j(
            File zipFile,
            @Nullable char[] password,
            Set<String> deletes,
            Map<String, String> renames,
            Map<String, PendingUpsert> upserts,
            List<String> emptyDirs,
            File commitTmp) throws IOException {
        try (ZipFile zf = ZipCompat.openZip(zipFile, password)) {
            Map<String, String> zip4jNamesByKey = new HashMap<>();
            Map<String, String> normToZip4j = new HashMap<>();
            for (FileHeader fh : zf.getFileHeaders()) {
                zip4jNamesByKey.put(
                        ZipCompat.offsetKey(fh.getDiskNumberStart(), fh.getOffsetLocalHeader()),
                        fh.getFileName());
                normToZip4j.put(
                        ArchiveStagingSession.normalizePath(fh.getFileName(), fh.isDirectory()),
                        fh.getFileName());
            }
            Map<String, String> ourKeyByRaw = new HashMap<>();
            Map<String, FileHeader> headerByRaw = new HashMap<>();
            for (FileHeader fh : ZipCompat.listHeaders(zipFile)) {
                String key = ZipCompat.offsetKey(fh.getDiskNumberStart(), fh.getOffsetLocalHeader());
                ourKeyByRaw.put(fh.getFileName(), key);
                headerByRaw.put(fh.getFileName(), fh);
            }

            Set<String> effectiveDeletes = new LinkedHashSet<>(deletes);
            Map<String, String> fileRenames = new LinkedHashMap<>();
            List<String> effectiveEmptyDirs = new ArrayList<>(emptyDirs);
            if (!renames.isEmpty()) {
                for (Map.Entry<String, String> r : renames.entrySet()) {
                    String oldRaw = r.getKey();
                    String newTarget = r.getValue();
                    if (oldRaw.endsWith("/")) {
                        effectiveDeletes.add(oldRaw);
                        String newPrefix = ArchiveStagingSession.normalizePath(newTarget, true);
                        boolean hasChild = false;
                        for (String uPath : upserts.keySet()) {
                            if (uPath.startsWith(newPrefix)) {
                                hasChild = true;
                                break;
                            }
                        }
                        if (!hasChild) {
                            for (String rTarget : renames.values()) {
                                String rNorm = ArchiveStagingSession.normalizePath(rTarget, rTarget.endsWith("/"));
                                if (!rNorm.equals(newPrefix) && rNorm.startsWith(newPrefix)) {
                                    hasChild = true;
                                    break;
                                }
                            }
                        }
                        if (!hasChild && !effectiveEmptyDirs.contains(newTarget)) {
                            effectiveEmptyDirs.add(newTarget);
                        }
                    } else {
                        fileRenames.put(oldRaw, newTarget);
                    }
                }
            }

            if (!effectiveDeletes.isEmpty()) {
                List<String> toRemove = new ArrayList<>();
                for (String raw : effectiveDeletes) {
                    String key = ourKeyByRaw.get(raw);
                    String mapped = key == null ? null : zip4jNamesByKey.get(key);
                    String target = mapped != null ? mapped : normToZip4j.get(
                            ArchiveStagingSession.normalizePath(raw, raw.endsWith("/")));
                    if (target != null) toRemove.add(target);
                }
                if (!toRemove.isEmpty()) {
                    zf.removeFiles(toRemove);
                }
            }

            if (!fileRenames.isEmpty()) {
                Map<String, String> oldToTemp = new LinkedHashMap<>();
                Map<String, String> tempToFinal = new LinkedHashMap<>();
                int idx = 0;
                for (Map.Entry<String, String> r : fileRenames.entrySet()) {
                    String oldRaw = r.getKey();
                    String key = ourKeyByRaw.get(oldRaw);
                    String zip4jOld = key != null ? zip4jNamesByKey.getOrDefault(key, oldRaw) : oldRaw;
                    String tmpName = "__MP_STAGE_REN_" + (idx++) + "_";
                    oldToTemp.put(zip4jOld, tmpName);
                    tempToFinal.put(tmpName, r.getValue());
                }
                zf.renameFiles(oldToTemp);
                zf.renameFiles(tempToFinal);
            }

            if (!upserts.isEmpty()) {
                List<String> overwriteTargets = new ArrayList<>();
                for (FileHeader fh : zf.getFileHeaders()) {
                    String norm = ArchiveStagingSession.normalizePath(fh.getFileName(), fh.isDirectory());
                    if (upserts.containsKey(norm)) {
                        overwriteTargets.add(fh.getFileName());
                    }
                }
                if (!overwriteTargets.isEmpty()) {
                    zf.removeFiles(overwriteTargets);
                }
                for (PendingUpsert u : upserts.values()) {
                    String target = u.entryPath();
                    FileHeader orig = headerByRaw.get(target);
                    boolean store = u.storeOverride() != null
                            ? u.storeOverride()
                            : (ApkZipAlignUtil.mustStore(target)
                            || (orig != null && orig.getCompressionMethod() == CompressionMethod.STORE));
                    ZipParameters zp = new ZipParameters();
                    zp.setFileNameInZip(target);
                    zp.setCompressionMethod(store ? CompressionMethod.STORE : CompressionMethod.DEFLATE);
                    if (!store) {
                        zp.setCompressionLevel(CompressionLevel.ULTRA);
                    }
                    if (password != null && password.length > 0
                            && ((orig != null && orig.isEncrypted()) || zf.isEncrypted())) {
                        zp.setEncryptFiles(true);
                        EncryptionMethod em = orig != null ? orig.getEncryptionMethod() : EncryptionMethod.AES;
                        zp.setEncryptionMethod(em != null && em != EncryptionMethod.NONE ? em : EncryptionMethod.AES);
                    }
                    zf.addFile(u.payloadFile(), zp);
                }
            }

            if (!effectiveEmptyDirs.isEmpty()) {
                addEmptyDirsZip4j(commitTmp, zf, effectiveEmptyDirs);
            }
        }
    }

    private static void addEmptyDirsZip4j(File commitTmp, ZipFile zf, List<String> emptyDirs) {
        if (!commitTmp.isDirectory()) //noinspection ResultOfMethodCallIgnored
            commitTmp.mkdirs();
        int n = 0;
        for (String dir : emptyDirs) {
            String clean = ArchiveStagingSession.stripTrailingSlashes(dir);
            if (clean.isEmpty()) continue;
            int cut = clean.lastIndexOf('/');
            String leaf = cut >= 0 ? clean.substring(cut + 1) : clean;
            if (leaf.isEmpty()) continue;
            try {
                File holder = new File(commitTmp, "empty_" + (n++));
                File targetDir = new File(holder, leaf);
                if (!targetDir.mkdirs()) continue;
                ZipParameters params = new ZipParameters();
                if (cut > 0) params.setRootFolderNameInZip(clean.substring(0, cut));
                zf.addFolder(targetDir, params);
            } catch (Exception ignored) {
            }
        }
    }

    private static void commitLegacy(
            File zipFile,
            Set<String> deletes,
            Map<String, String> renames,
            Map<String, PendingUpsert> upserts,
            List<String> emptyDirs,
            File commitTmp) throws IOException {
        if (!commitTmp.isDirectory() && !commitTmp.mkdirs()) {
            throw new IOException("Could not create temp dir: " + commitTmp);
        }
        File tempZip = File.createTempFile(zipFile.getName() + "_", ".legacy.tmp", zipFile.getParentFile());
        boolean committed = false;
        try {
            try (ZipInputStream in = new ZipInputStream(new FileInputStream(zipFile));
                 ZipOutputStream out = new ZipOutputStream(new FileOutputStream(tempZip))) {
                out.setLevel(Deflater.BEST_SPEED);
                byte[] buf = new byte[32768];
                Set<String> written = new HashSet<>();
                ZipEntry inEntry;
                while ((inEntry = in.getNextEntry()) != null) {
                    String rawName = inEntry.getName();
                    if (deletes.contains(rawName)) continue;
                    String effectiveName = renames.getOrDefault(rawName, rawName);
                    String norm = ArchiveStagingSession.normalizePath(effectiveName, inEntry.isDirectory());
                    if (upserts.containsKey(norm)) continue;
                    written.add(effectiveName);
                    ZipEntry outEntry = new ZipEntry(effectiveName);
                    outEntry.setTime(inEntry.getTime());
                    out.putNextEntry(outEntry);
                    int r;
                    while ((r = in.read(buf)) != -1) {
                        out.write(buf, 0, r);
                    }
                    out.closeEntry();
                }
                for (PendingUpsert u : upserts.values()) {
                    if (!written.add(u.entryPath())) continue;
                    ZipEntry ze = new ZipEntry(u.entryPath());
                    ze.setTime(u.payloadFile().lastModified());
                    out.putNextEntry(ze);
                    try (InputStream fis = new FileInputStream(u.payloadFile())) {
                        int r;
                        while ((r = fis.read(buf)) != -1) out.write(buf, 0, r);
                    }
                    out.closeEntry();
                }
                for (String dir : emptyDirs) {
                    String dirName = dir.endsWith("/") ? dir : dir + "/";
                    if (!written.add(dirName)) continue;
                    ZipEntry ze = new ZipEntry(dirName);
                    out.putNextEntry(ze);
                    out.closeEntry();
                }
            }
            File bak = File.createTempFile(zipFile.getName() + "_", ".swap", zipFile.getParentFile());
            //noinspection ResultOfMethodCallIgnored
            bak.delete();
            if (!zipFile.renameTo(bak)) {
                throw new IOException("Could not move aside existing archive: " + zipFile);
            }
            if (!tempZip.renameTo(zipFile)) {
                //noinspection ResultOfMethodCallIgnored
                bak.renameTo(zipFile);
                throw new IOException("Could not replace archive: " + zipFile);
            }
            //noinspection ResultOfMethodCallIgnored
            bak.delete();
            committed = true;
        } finally {
            if (!committed && tempZip.exists()) {
                //noinspection ResultOfMethodCallIgnored
                tempZip.delete();
            }
        }
    }
}
