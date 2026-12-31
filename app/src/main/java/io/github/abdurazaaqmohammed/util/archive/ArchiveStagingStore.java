package io.github.abdurazaaqmohammed.util.archive;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingSession.CommitPlan;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingSession.EntrySnapshot;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingSession.OpenPanesSnapshot;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingSession.ResolvedEntry;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Process-wide registry and cache-backed persistence store for deferred archive edits.
 */
public final class ArchiveStagingStore {

    public record OpenPanesState(
            @Nullable File pane1Archive,
            @Nullable String pane1ZipPath,
            @Nullable File pane2Archive,
            @Nullable String pane2ZipPath,
            int activePane) {
    }

    public static final String STAGING_DIR_NAME = "archive_staging";
    private static final Map<String, ArchiveStagingSession> SESSIONS = new ConcurrentHashMap<>();
    private static volatile File stagingRootDir;
    private static final java.util.concurrent.Executor PANE_WRITES = AppExecutors.dedicatedWorker();

    private ArchiveStagingStore() {
    }

    public static void init(@NonNull File cacheDir) {
        stagingRootDir = rootFor(cacheDir);
    }

    public static File rootFor(@NonNull File cacheDir) {
        return new File(cacheDir, STAGING_DIR_NAME);
    }

    /** True when the container format is ZIP-family and directly writable on disk. */
    public static boolean isWritableEditableArchive(@Nullable File zipFile) {
        return zipFile != null
                && zipFile.isFile()
                && ArchiveBrowseUtil.isZipLike(zipFile)
                && zipFile.canWrite();
    }

    /** True when user pref enables deferred save AND {@code zipFile} is editable and writable. */
    public static boolean isEligible(@Nullable Context context, @Nullable File zipFile) {
        return context != null
                && ServiceLocator.get().appSettingsPrefs().deferredArchiveSave()
                && isWritableEditableArchive(zipFile);
    }

    /**
     * True when mutations on {@code zipFile} should be staged rather than written
     * immediately. Never returns true for read-only or non-ZIP containers.
     */
    public static boolean shouldStage(@Nullable Context context, @Nullable File zipFile) {
        if (!isWritableEditableArchive(zipFile)) return false;
        return isEligible(context, zipFile) || hasPendingChanges(zipFile);
    }

    @NonNull
    public static List<EntrySnapshot> toSnapshots(@Nullable List<ArchiveBrowseUtil.RawEntry> raw) {
        if (raw == null || raw.isEmpty()) return Collections.emptyList();
        List<EntrySnapshot> out = new ArrayList<>(raw.size());
        for (ArchiveBrowseUtil.RawEntry re : raw) {
            if (re != null) {
                out.add(new EntrySnapshot(re.path(), re.isDirectory(), re.size(), re.lastModified()));
            }
        }
        return out;
    }

    @NonNull
    public static List<ArchiveBrowseUtil.RawEntry> applyOverlay(
            @NonNull ArchiveStagingSession session,
            @Nullable List<ArchiveBrowseUtil.RawEntry> raw) {
        List<EntrySnapshot> overlaid = session.applyOverlay(toSnapshots(raw));
        List<ArchiveBrowseUtil.RawEntry> out = new ArrayList<>(overlaid.size());
        for (EntrySnapshot s : overlaid) {
            out.add(new ArchiveBrowseUtil.RawEntry(s.path(), s.isDirectory(), s.size(), s.lastModified()));
        }
        return out;
    }

    @Nullable
    public static ResolvedEntry resolveEntry(
            @NonNull ArchiveStagingSession session,
            @Nullable List<ArchiveBrowseUtil.RawEntry> raw,
            @Nullable String virtualPath) {
        return session.resolveEntry(toSnapshots(raw), virtualPath);
    }

    @NonNull
    public static CommitPlan buildCommitPlan(
            @NonNull ArchiveStagingSession session,
            @Nullable List<ArchiveBrowseUtil.RawEntry> raw) {
        return session.buildCommitPlan(toSnapshots(raw));
    }

    @Nullable
    public static ArchiveStagingSession getSession(@Nullable File zipFile) {
        if (zipFile == null) return null;
        String key = canonicalKey(zipFile);
        ArchiveStagingSession session = SESSIONS.get(key);
        if (session == null) return null;
        if (session.isEmpty()) return null;
        if (!session.archiveFile().isFile() || !session.verifyPayloadsExist()) {
            SESSIONS.remove(key, session);
            session.clearAll();
            return null;
        }
        return session;
    }

    @NonNull
    public static ArchiveStagingSession getOrCreateSession(
            @NonNull File cacheDir,
            @NonNull File zipFile,
            @Nullable String outerArchivePath,
            @Nullable String outerEntryPath) {
        init(cacheDir);
        String key = canonicalKey(zipFile);
        return SESSIONS.compute(key, (k, prev) -> {
            if (prev != null && (prev.isEmpty() || prev.verifyPayloadsExist())) {
                prev.updateOuterParent(outerArchivePath, outerEntryPath);
                return prev;
            }
            File canonical = canonicalFile(zipFile);
            File root = rootFor(cacheDir);
            File dir = new File(root, sessionFolderId(k));
            return new ArchiveStagingSession(
                    canonical,
                    dir,
                    canonical.length(),
                    canonical.lastModified(),
                    outerArchivePath,
                    outerEntryPath);
        });
    }

    private static ArchiveStagingSession lookup(@Nullable File file) {
        if (file == null) return null;
        ArchiveStagingSession exact = SESSIONS.get(file.getAbsolutePath());
        return exact != null || SESSIONS.isEmpty() ? exact : SESSIONS.get(canonicalKey(file));
    }

    public static boolean hasPendingChanges(@Nullable File zipFile) {
        ArchiveStagingSession s = lookup(zipFile);
        return s != null && !s.isEmpty();
    }

    public static int pendingCount(@Nullable File zipFile) {
        ArchiveStagingSession s = lookup(zipFile);
        return s == null ? 0 : s.pendingCount();
    }

    public static long revisionOf(@Nullable File zipFile) {
        ArchiveStagingSession s = lookup(zipFile);
        return s == null ? 0L : s.revision();
    }

    public static boolean hasAnyDirtySession() {
        for (ArchiveStagingSession s : SESSIONS.values()) {
            if (!s.isEmpty()) return true;
        }
        return false;
    }

    @NonNull
    public static List<File> allDirtyArchives() {
        pruneMissingFromDisk();
        List<File> out = new ArrayList<>();
        for (ArchiveStagingSession s : SESSIONS.values()) {
            if (!s.isEmpty() && s.archiveFile().isFile()) {
                out.add(s.archiveFile());
            }
        }
        return out;
    }

    public static void discard(@Nullable File zipFile) {
        if (zipFile == null) return;
        String key = canonicalKey(zipFile);
        ArchiveStagingSession removed = SESSIONS.remove(key);
        if (removed != null) {
            removed.clearAll();
        } else if (stagingRootDir != null) {
            ArchiveStagingSession.deleteRecursive(new File(stagingRootDir, sessionFolderId(key)));
        }
        cleanupOpenPanesIfClean();
    }

    public static void clearAllSessions() {
        for (ArchiveStagingSession s : SESSIONS.values()) {
            s.clearAll();
        }
        SESSIONS.clear();
        if (stagingRootDir != null) {
            ArchiveStagingSession.deleteRecursive(stagingRootDir);
        }
    }

    /** Removes in-memory sessions whose cache backing was deleted externally. */
    public static void pruneMissingFromDisk() {
        List<String> stale = new ArrayList<>();
        for (Map.Entry<String, ArchiveStagingSession> e : SESSIONS.entrySet()) {
            ArchiveStagingSession s = e.getValue();
            if (s.isEmpty()) continue;
            if (!s.archiveFile().isFile() || !s.verifyPayloadsExist()) {
                stale.add(e.getKey());
            }
        }
        for (String key : stale) {
            ArchiveStagingSession s = SESSIONS.remove(key);
            if (s != null) {
                s.clearAll();
            }
        }
        cleanupOpenPanesIfClean();
    }

    /**
     * Restores persisted staged sessions from {@code cacheDir/archive_staging}.
     * Invalid, empty, or cache-truncated directories are cleaned automatically.
     */
    @NonNull
    public static List<ArchiveStagingSession> restoreFromDisk(@NonNull File cacheDir) {
        File root = rootFor(cacheDir);
        stagingRootDir = root;
        if (!root.isDirectory()) {
            return Collections.emptyList();
        }
        List<ArchiveStagingSession> restored = new ArrayList<>();
        File[] children = root.listFiles();
        if (children == null) return Collections.emptyList();
        Map<File, ArchiveStagingSession> live = new java.util.HashMap<>();
        for (ArchiveStagingSession session : SESSIONS.values()) live.put(session.sessionDir(), session);
        for (File child : children) {
            ArchiveStagingSession existing = live.get(child);
            if (existing != null) {
                if (!existing.isEmpty()) restored.add(existing);
                continue;
            }
            if (!child.isDirectory()) {
                if (child.getName().startsWith(".stage_") && child.getName().endsWith(".tmp")
                        && !child.getName().startsWith(ArchiveStagingIoHelper.COPY_PREFIX)) {
                    //noinspection ResultOfMethodCallIgnored
                    child.delete();
                }
                continue;
            }
            ArchiveStagingSession session = ArchiveStagingSession.readManifest(child);
            if (session == null || session.isEmpty() || !session.verifyPayloadsExist()) {
                ArchiveStagingSession.deleteRecursive(child);
                continue;
            }
            String key = canonicalKey(session.archiveFile());
            SESSIONS.put(key, session);
            restored.add(session);
        }
        if (restored.isEmpty()) {
            ArchiveStagingSession.deleteOpenPanesFile(root);
        }
        return restored;
    }

    public static void scheduleOpenPanes(File cache, File first, String firstPath, File second,
                                         String secondPath, int active) {
        PANE_WRITES.execute(() -> persistOpenPanes(cache, first, firstPath, second, secondPath, active));
    }

    public static void persistOpenPanes(
            @NonNull File cacheDir,
            @Nullable File pane1Archive,
            @Nullable String pane1ZipPath,
            @Nullable File pane2Archive,
            @Nullable String pane2ZipPath,
            int activePane) {
        synchronized (ArchiveStagingStore.class) {
            File root = rootFor(cacheDir);
            stagingRootDir = root;
            boolean p1Dirty = pane1Archive != null && hasPendingChanges(pane1Archive);
            boolean p2Dirty = pane2Archive != null && hasPendingChanges(pane2Archive);
            if (!p1Dirty && !p2Dirty) {
                ArchiveStagingSession.deleteOpenPanesFile(root);
                return;
            }
            ArchiveStagingSession.writeOpenPanes(root, new OpenPanesSnapshot(
                    p1Dirty ? canonicalKey(pane1Archive) : null,
                    p1Dirty && pane1ZipPath != null ? pane1ZipPath : "",
                    p2Dirty ? canonicalKey(pane2Archive) : null,
                    p2Dirty && pane2ZipPath != null ? pane2ZipPath : "",
                    activePane));
        }
    }

    @Nullable
    public static OpenPanesState readOpenPanes(@NonNull File cacheDir) {
        OpenPanesSnapshot snap = ArchiveStagingSession.readOpenPanes(rootFor(cacheDir));
        if (snap == null) return null;
        File f1 = snap.pane1ArchivePath() == null ? null : new File(snap.pane1ArchivePath());
        File f2 = snap.pane2ArchivePath() == null ? null : new File(snap.pane2ArchivePath());
        if (f1 != null && !hasPendingChanges(f1)) f1 = null;
        if (f2 != null && !hasPendingChanges(f2)) f2 = null;
        if (f1 == null && f2 == null) return null;
        return new OpenPanesState(
                f1,
                f1 == null ? null : snap.pane1ZipPath(),
                f2,
                f2 == null ? null : snap.pane2ZipPath(),
                snap.activePane());
    }

    private static void cleanupOpenPanesIfClean() {
        if (stagingRootDir == null) return;
        for (ArchiveStagingSession s : SESSIONS.values()) {
            if (!s.isEmpty()) return;
        }
        ArchiveStagingSession.deleteOpenPanesFile(stagingRootDir);
    }

    @NonNull
    public static String canonicalKey(@NonNull File file) {
        return canonicalFile(file).getAbsolutePath();
    }

    @NonNull
    private static File canonicalFile(@NonNull File file) {
        try {
            return file.getCanonicalFile();
        } catch (IOException e) {
            return file.getAbsoluteFile();
        }
    }

    @NonNull
    private static String sessionFolderId(@NonNull String canonicalPath) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(canonicalPath.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(16);
            for (int i = 0; i < 8; i++) {
                sb.append(String.format("%02x", digest[i] & 0xFF));
            }
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(canonicalPath.hashCode());
        }
    }
}
