package io.github.abdurazaaqmohammed.data.apk.tools;

import android.content.Context;

import io.github.abdurazaaqmohammed.domain.apk.tools.ApkArchiveWriteback;
import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBackupUtil;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingCommitter;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingSession;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingStore;
import io.github.abdurazaaqmohammed.util.archive.IncrementalZipUpdater;
import io.github.abdurazaaqmohammed.util.archive.ZipCompat;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;

import net.lingala.zip4j.ZipFile;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Non-UI archive change check, incremental update, and staged commit adapter. */
public final class ApkArchiveWritebackImpl implements ApkArchiveWriteback {

    private final Context appContext;

    public ApkArchiveWritebackImpl() {
        this(null);
    }

    public ApkArchiveWritebackImpl(Context context) {
        this.appContext = context != null && context.getApplicationContext() != null
                ? context.getApplicationContext() : context;
    }

    @Override
    public boolean isWritableArchive(File archive) {
        return archive != null && ArchiveBrowseUtil.isZipLike(archive);
    }

    @Override
    public boolean hasArchiveEntry(File zipFile, String entryPath) {
        if (zipFile == null || entryPath == null) return false;
        try {
            char[] pw = ArchiveBrowseUtil.getCachedPassword(zipFile);
            List<ArchiveBrowseUtil.RawEntry> entries = ArchiveBrowseUtil.listEntries(zipFile, pw);
            return hasBaseEntry(entries, entryPath);
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public boolean isEntryChanged(File zipFile, String entryPath, File candidate) throws IOException {
        if (zipFile == null || entryPath == null || candidate == null) return true;
        char[] pw = ArchiveBrowseUtil.getCachedPassword(zipFile);
        try (ZipFile zf = ZipCompat.openZip(zipFile, pw)) {
            return ArchiveBackupUtil.isEntryChanged(zf, entryPath, candidate);
        }
    }

    @Override
    public boolean isFileContentDifferent(File a, File b) throws IOException {
        if (a == null || b == null) return a != b;
        if (a.length() != b.length()) return true;
        return ArchiveBackupUtil.crc32Of(a) != ArchiveBackupUtil.crc32Of(b);
    }

    @Override
    public boolean tryIncrementalUpdate(File zipFile, Map<String, File> additions) throws IOException {
        if (zipFile == null || additions == null || additions.isEmpty()) return false;
        char[] pw = ArchiveBrowseUtil.getCachedPassword(zipFile);
        try (ZipFile zf = ZipCompat.openZip(zipFile, pw)) {
            if (zf.isEncrypted()) return false;
        } catch (IOException | RuntimeException e) {
            return false;
        }
        try {
            IncrementalZipUpdater updater = new IncrementalZipUpdater(zipFile);
            if (!updater.isSupported()) return false;
            for (Map.Entry<String, File> addition : additions.entrySet()) {
                String name = addition.getKey();
                if (name == null || addition.getValue() == null) continue;
                IncrementalZipUpdater.ZipEntryRecord existing = updater.getExistingEntries().get(name);
                boolean store = ApkZipAlignUtil.mustStore(name) || (existing != null && existing.method == 0);
                updater.addOrReplace(name, addition.getValue(), !store);
            }
            updater.commitTo(zipFile);
            ArchiveBrowseUtil.invalidateCache(zipFile);
            return true;
        } catch (IOException | RuntimeException e) {
            if (!zipFile.exists()) throw e;
            return false;
        }
    }

    @Override
    public List<String> stageArchiveEntry(File archiveFile, String entryPath, File replacement,
                                          String outerArchivePath, String outerEntryPath) throws IOException {
        if (appContext == null || archiveFile == null || replacement == null || !replacement.isFile()) {
            return Collections.emptyList();
        }
        String target = entryPath != null && !entryPath.isEmpty() ? entryPath : replacement.getName();
        ArchiveStagingSession session = ArchiveStagingStore.getOrCreateSession(
                appContext.getCacheDir(), archiveFile, outerArchivePath, outerEntryPath);
        char[] cachedPassword = ArchiveBrowseUtil.getCachedPassword(archiveFile);
        List<ArchiveBrowseUtil.RawEntry> baseEntries = ArchiveBrowseUtil.listEntries(archiveFile, cachedPassword);
        boolean changed;
        try (ZipFile zf = ZipCompat.openZip(archiveFile, cachedPassword)) {
            ArchiveStagingSession.ResolvedEntry resolved =
                    ArchiveStagingStore.resolveEntry(session, baseEntries, target);
            if (resolved != null && resolved.stagedPayloadFile() != null
                    && resolved.stagedPayloadFile().isFile()) {
                changed = isFileContentDifferent(resolved.stagedPayloadFile(), replacement);
            } else {
                String basePath = resolved != null && resolved.originBasePath() != null
                        ? resolved.originBasePath() : target;
                changed = ArchiveBackupUtil.isEntryChanged(zf, basePath, replacement);
            }
        }
        if (!changed) return Collections.emptyList();
        session.stageUpsertFile(target, replacement, hasBaseEntry(baseEntries, target), null);
        return List.of(target);
    }

    @Override
    public boolean commitStagedChanges(File archiveFile, String password) throws IOException {
        if (archiveFile == null) return false;
        ArchiveStagingSession session = ArchiveStagingStore.getSession(archiveFile);
        if (session == null || session.isEmpty()) return false;
        char[] pw = password != null ? password.toCharArray() : ArchiveBrowseUtil.getCachedPassword(archiveFile);
        boolean genBackup = appContext != null && UiPrefs.genBackup(appContext);
        ArchiveStagingCommitter.Result res = ArchiveStagingCommitter.commit(session, pw, genBackup);
        if (res == ArchiveStagingCommitter.Result.SAVED) {
            ArchiveBrowseUtil.invalidateCache(archiveFile);
            ArchiveStagingStore.discard(archiveFile);
            return true;
        }
        return false;
    }

    private static boolean hasBaseEntry(List<ArchiveBrowseUtil.RawEntry> baseEntries, String targetEntry) {
        String norm = ArchiveStagingSession.normalizePath(targetEntry, false);
        if (baseEntries == null) return false;
        for (ArchiveBrowseUtil.RawEntry entry : baseEntries) {
            if (entry != null && !entry.isDirectory()
                    && ArchiveStagingSession.normalizePath(entry.path(), false).equals(norm)) {
                return true;
            }
        }
        return false;
    }
}
