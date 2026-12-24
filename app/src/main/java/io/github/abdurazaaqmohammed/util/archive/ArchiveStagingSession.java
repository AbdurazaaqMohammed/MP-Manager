package io.github.abdurazaaqmohammed.util.archive;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Per-archive staging session holding deferred edits, additions, deletions,
 * renames, and empty folders inside a cache-backed session directory.
 *
 * <p>Uses pure Java I/O and a line-delimited escaped manifest format so every
 * operation can be unit-tested on the JVM without Android framework stubs and
 * survives process death as long as the cache directory remains intact.</p>
 */
public final class ArchiveStagingSession {

    public enum OpType {
        UPSERT_FILE,
        MKDIR,
        DELETE,
        RENAME
    }

    public record EntrySnapshot(
            String path,
            boolean isDirectory,
            long size,
            long lastModified) {
    }

    public record OpenPanesSnapshot(
            String pane1ArchivePath,
            String pane1ZipPath,
            String pane2ArchivePath,
            String pane2ZipPath,
            int activePane) {
    }

    public record StagedOp(
            String id,
            OpType type,
            String path,
            String targetPath,
            boolean isDirectory,
            boolean existedInBase,
            String payloadRelPath,
            long size,
            long lastModified,
            Boolean storeOverride,
            long timestampMs) {
    }

    public record ResolvedEntry(
            String virtualPath,
            String originBasePath,
            File stagedPayloadFile,
            boolean isDirectory,
            long size,
            long lastModified,
            Boolean storeOverride) {
    }

    public record PendingUpsert(
            String entryPath,
            File payloadFile,
            Boolean storeOverride) {
    }

    public record CommitPlan(
            Set<String> deletes,
            Map<String, String> renames,
            Map<String, PendingUpsert> upserts,
            List<String> emptyDirs) {
        public boolean isEmpty() {
            return deletes.isEmpty() && renames.isEmpty() && upserts.isEmpty() && emptyDirs.isEmpty();
        }
    }

    private static final String MANIFEST_NAME = "session.manifest";
    private static final String OPEN_PANES_FILE = "open_panes.state";
    private static final String FILES_DIR = "files";
    private static final int FORMAT_VERSION = 1;

    private final File archiveFile;
    private final File sessionDir;
    private final long baseLength;
    private final long baseLastModified;
    private String outerArchivePath;
    private String outerEntryPath;
    private long revision;
    private final List<StagedOp> ops = new ArrayList<>();

    public ArchiveStagingSession(
            File archiveFile,
            File sessionDir,
            long baseLength,
            long baseLastModified,
            String outerArchivePath,
            String outerEntryPath) {
        this.archiveFile = archiveFile;
        this.sessionDir = sessionDir;
        this.baseLength = baseLength;
        this.baseLastModified = baseLastModified;
        this.outerArchivePath = emptyToNull(outerArchivePath);
        this.outerEntryPath = emptyToNull(outerEntryPath);
    }

    public File archiveFile() {
        return archiveFile;
    }

    public File sessionDir() {
        return sessionDir;
    }

    public long baseLength() {
        return baseLength;
    }

    public long baseLastModified() {
        return baseLastModified;
    }

    public synchronized String outerArchivePath() {
        return outerArchivePath;
    }

    public synchronized String outerEntryPath() {
        return outerEntryPath;
    }

    public synchronized void updateOuterParent(String outerArchivePath, String outerEntryPath) {
        String a = emptyToNull(outerArchivePath);
        String e = emptyToNull(outerEntryPath);
        boolean changed = false;
        if (a != null && !a.equals(this.outerArchivePath)) {
            this.outerArchivePath = a;
            changed = true;
        }
        if (e != null && !e.equals(this.outerEntryPath)) {
            this.outerEntryPath = e;
            changed = true;
        }
        if (changed && !ops.isEmpty()) {
            try {
                writeManifestLocked();
            } catch (IOException ignored) {
            }
        }
    }

    public synchronized long revision() {
        return revision;
    }

    public synchronized int pendingCount() {
        return ops.size();
    }

    public synchronized boolean isEmpty() {
        return ops.isEmpty();
    }

    public synchronized List<StagedOp> opsSnapshot() {
        return Collections.unmodifiableList(new ArrayList<>(ops));
    }

    public boolean isExternallyModified() {
        if (!archiveFile.isFile()) return true;
        return archiveFile.length() != baseLength || archiveFile.lastModified() != baseLastModified;
    }

    /**
     * Stages adding or replacing a single file entry, copying {@code sourceFile} into
     * this session's private payload directory so callers can recycle workspaces safely.
     */
    public synchronized StagedOp stageUpsertFile(
            String entryPath,
            File sourceFile,
            boolean existedInBase,
            Boolean storeOverride) throws IOException {
        if (sourceFile == null || !sourceFile.isFile()) {
            throw new IOException("Staged source does not exist: " + sourceFile);
        }
        String norm = normalizePath(entryPath, false);
        if (norm.isEmpty()) {
            throw new IOException("Empty archive entry path");
        }
        ensureDirs();

        int replaceIndex = findReusableUpsertIndexLocked(norm);
        String id = replaceIndex >= 0 ? ops.get(replaceIndex).id() : nextId();
        boolean effectiveExistedInBase = replaceIndex >= 0 ? ops.get(replaceIndex).existedInBase() : existedInBase;
        Boolean effectiveStore = storeOverride != null ? storeOverride
                : (replaceIndex >= 0 ? ops.get(replaceIndex).storeOverride() : null);

        String relPath = FILES_DIR + "/" + id + ".bin";
        File dest = new File(sessionDir, relPath);
        File tmp = new File(sessionDir, relPath + ".tmp");
        copyFile(sourceFile, tmp);
        if (dest.exists() && !dest.delete()) {
            throw new IOException("Could not replace staged payload: " + dest);
        }
        if (!tmp.renameTo(dest)) {
            throw new IOException("Could not finalize staged payload: " + dest);
        }

        long size = dest.length();
        long mtime = sourceFile.lastModified() > 0 ? sourceFile.lastModified() : System.currentTimeMillis();
        StagedOp op = new StagedOp(
                id,
                OpType.UPSERT_FILE,
                norm,
                null,
                false,
                effectiveExistedInBase,
                relPath,
                size,
                mtime,
                effectiveStore,
                System.currentTimeMillis());

        if (replaceIndex >= 0) {
            ops.set(replaceIndex, op);
        } else {
            ops.add(op);
        }
        revision++;
        writeManifestLocked();
        return op;
    }

    public synchronized StagedOp stageMkdir(String dirPath) throws IOException {
        String norm = normalizePath(dirPath, true);
        if (norm.isEmpty()) {
            throw new IOException("Empty directory path");
        }
        ensureDirs();
        if (!ops.isEmpty()) {
            StagedOp last = ops.get(ops.size() - 1);
            if (last.type() == OpType.MKDIR && norm.equals(last.path())) {
                return last;
            }
        }
        StagedOp op = new StagedOp(
                nextId(),
                OpType.MKDIR,
                norm,
                null,
                true,
                false,
                null,
                0L,
                System.currentTimeMillis(),
                null,
                System.currentTimeMillis());
        ops.add(op);
        revision++;
        writeManifestLocked();
        return op;
    }

    public synchronized StagedOp stageDelete(String targetPath, boolean isDirectory) throws IOException {
        String norm = normalizePath(targetPath, isDirectory);
        if (norm.isEmpty()) {
            throw new IOException("Empty delete path");
        }
        ensureDirs();
        StagedOp op = new StagedOp(
                nextId(),
                OpType.DELETE,
                norm,
                null,
                isDirectory,
                true,
                null,
                0L,
                0L,
                null,
                System.currentTimeMillis());
        ops.add(op);
        revision++;
        writeManifestLocked();
        return op;
    }

    public synchronized StagedOp stageRename(
            String oldPath,
            String newPath,
            boolean isDirectory) throws IOException {
        String normOld = normalizePath(oldPath, isDirectory);
        String normNew = normalizePath(newPath, isDirectory);
        if (normOld.isEmpty() || normNew.isEmpty()) {
            throw new IOException("Empty rename path");
        }
        if (normOld.equals(normNew)) return null;
        ensureDirs();
        StagedOp op = new StagedOp(
                nextId(),
                OpType.RENAME,
                normOld,
                normNew,
                isDirectory,
                true,
                null,
                0L,
                System.currentTimeMillis(),
                null,
                System.currentTimeMillis());
        ops.add(op);
        revision++;
        writeManifestLocked();
        return op;
    }

    public synchronized boolean removeOpById(String opId) throws IOException {
        int idx = -1;
        for (int i = 0; i < ops.size(); i++) {
            if (opId != null && opId.equals(ops.get(i).id())) {
                idx = i;
                break;
            }
        }
        if (idx < 0) return false;
        StagedOp removed = ops.remove(idx);
        deleteUnusedPayloadLocked(removed);
        revision++;
        if (ops.isEmpty()) {
            deleteRecursive(sessionDir);
        } else {
            writeManifestLocked();
        }
        return true;
    }

    public synchronized int removeOpsByIds(Collection<String> opIds) throws IOException {
        if (opIds == null || opIds.isEmpty()) return 0;
        Set<String> targetIds = new HashSet<>();
        for (String id : opIds) {
            if (id != null) targetIds.add(id);
        }
        if (targetIds.isEmpty()) return 0;
        List<StagedOp> removed = new ArrayList<>();
        for (int i = ops.size() - 1; i >= 0; i--) {
            StagedOp op = ops.get(i);
            if (targetIds.contains(op.id())) {
                removed.add(ops.remove(i));
            }
        }
        if (removed.isEmpty()) return 0;
        for (StagedOp op : removed) {
            deleteUnusedPayloadLocked(op);
        }
        revision++;
        if (ops.isEmpty()) {
            deleteRecursive(sessionDir);
        } else {
            writeManifestLocked();
        }
        return removed.size();
    }

    public synchronized void clearAll() {
        ops.clear();
        revision++;
        deleteRecursive(sessionDir);
    }

    public synchronized boolean verifyPayloadsExist() {
        if (!sessionDir.isDirectory()) return false;
        File manifest = new File(sessionDir, MANIFEST_NAME);
        if (!manifest.isFile()) return false;
        for (StagedOp op : ops) {
            if (op.type() == OpType.UPSERT_FILE) {
                File payload = payloadFile(op);
                if (payload == null || !payload.isFile()) return false;
            }
        }
        return true;
    }

    public File payloadFile(StagedOp op) {
        if (op == null || op.payloadRelPath() == null || op.payloadRelPath().isEmpty()) return null;
        return new File(sessionDir, op.payloadRelPath());
    }

    /** Applies all staged operations over {@code baseEntries} for pane listing/reading. */
    public synchronized List<EntrySnapshot> applyOverlay(List<EntrySnapshot> baseEntries) {
        LinkedHashMap<String, ResolvedEntry> state = replayLocked(baseEntries);
        List<EntrySnapshot> out = new ArrayList<>(state.size());
        for (ResolvedEntry e : state.values()) {
            out.add(new EntrySnapshot(e.virtualPath(), e.isDirectory(), e.size(), e.lastModified()));
        }
        return out;
    }

    /** Resolves one virtual archive path to either its staged payload or base origin path. */
    public synchronized ResolvedEntry resolveEntry(List<EntrySnapshot> baseEntries, String virtualPath) {
        if (virtualPath == null || virtualPath.isEmpty()) return null;
        LinkedHashMap<String, ResolvedEntry> state = replayLocked(baseEntries);
        String asFile = normalizePath(virtualPath, false);
        ResolvedEntry hit = state.get(asFile);
        if (hit != null) return hit;
        String asDir = normalizePath(virtualPath, true);
        return state.get(asDir);
    }

    /** Reduces the staged sequence into a minimal net commit plan against {@code baseEntries}. */
    public synchronized CommitPlan buildCommitPlan(List<EntrySnapshot> baseEntries) {
        List<EntrySnapshot> safeBase = baseEntries == null ? Collections.emptyList() : baseEntries;
        LinkedHashMap<String, ResolvedEntry> finalState = replayLocked(safeBase);

        Set<String> survivingOrigins = new HashSet<>();
        Map<String, String> renames = new LinkedHashMap<>();
        Map<String, PendingUpsert> upserts = new LinkedHashMap<>();
        List<String> rawEmptyDirs = new ArrayList<>();
        Set<String> allFinalPaths = finalState.keySet();

        for (ResolvedEntry e : finalState.values()) {
            if (e.originBasePath() != null) {
                survivingOrigins.add(e.originBasePath());
            }
            if (e.stagedPayloadFile() != null) {
                upserts.put(e.virtualPath(), new PendingUpsert(
                        e.virtualPath(), e.stagedPayloadFile(), e.storeOverride()));
            } else if (e.isDirectory() && e.originBasePath() == null) {
                rawEmptyDirs.add(e.virtualPath());
            } else if (e.originBasePath() != null) {
                String origNorm = normalizePath(e.originBasePath(), e.isDirectory());
                if (!origNorm.equals(e.virtualPath())) {
                    renames.put(e.originBasePath(), e.virtualPath());
                }
            }
        }

        List<String> emptyDirs = new ArrayList<>();
        for (String dir : rawEmptyDirs) {
            boolean hasChild = false;
            for (String p : allFinalPaths) {
                if (!p.equals(dir) && p.startsWith(dir)) {
                    hasChild = true;
                    break;
                }
            }
            if (!hasChild) {
                emptyDirs.add(dir);
            }
        }

        Set<String> deletes = new LinkedHashSet<>();
        for (EntrySnapshot base : safeBase) {
            String rawPath = base.path();
            if (survivingOrigins.contains(rawPath)) continue;
            String norm = normalizePath(rawPath, base.isDirectory());
            if (upserts.containsKey(norm)) continue;
            deletes.add(rawPath);
        }

        return new CommitPlan(deletes, renames, upserts, emptyDirs);
    }

    private LinkedHashMap<String, ResolvedEntry> replayLocked(List<EntrySnapshot> baseEntries) {
        LinkedHashMap<String, ResolvedEntry> map = new LinkedHashMap<>();
        if (baseEntries != null) {
            for (EntrySnapshot re : baseEntries) {
                if (re == null || re.path() == null) continue;
                String norm = normalizePath(re.path(), re.isDirectory());
                if (norm.isEmpty()) continue;
                map.put(norm, new ResolvedEntry(
                        norm,
                        re.path(),
                        null,
                        re.isDirectory(),
                        re.size(),
                        re.lastModified(),
                        null));
            }
        }
        for (StagedOp op : ops) {
            switch (op.type()) {
                case UPSERT_FILE -> {
                    String path = normalizePath(op.path(), false);
                    if (!path.isEmpty()) {
                        map.put(path, new ResolvedEntry(
                                path,
                                null,
                                payloadFile(op),
                                false,
                                op.size(),
                                op.lastModified(),
                                op.storeOverride()));
                    }
                }
                case MKDIR -> {
                    String dir = normalizePath(op.path(), true);
                    if (!dir.isEmpty()) {
                        map.put(dir, new ResolvedEntry(
                                dir,
                                null,
                                null,
                                true,
                                0L,
                                op.lastModified(),
                                null));
                    }
                }
                case DELETE -> applyDelete(map, op.path(), op.isDirectory());
                case RENAME -> applyRename(map, op.path(), op.targetPath(), op.isDirectory());
            }
        }
        return map;
    }

    private static void applyDelete(LinkedHashMap<String, ResolvedEntry> map, String rawPath, boolean isDirectory) {
        if (!isDirectory) {
            map.remove(normalizePath(rawPath, false));
            return;
        }
        String prefix = normalizePath(rawPath, true);
        if (prefix.isEmpty()) return;
        String bare = stripTrailingSlashes(prefix);
        map.entrySet().removeIf(e -> {
            String k = e.getKey();
            return k.equals(prefix) || k.equals(bare) || k.startsWith(prefix);
        });
    }

    private static void applyRename(
            LinkedHashMap<String, ResolvedEntry> map,
            String oldRaw,
            String newRaw,
            boolean isDirectory) {
        if (newRaw == null) return;
        if (!isDirectory) {
            String oldKey = normalizePath(oldRaw, false);
            String newKey = normalizePath(newRaw, false);
            if (oldKey.isEmpty() || newKey.isEmpty() || oldKey.equals(newKey)) return;
            ResolvedEntry existing = map.remove(oldKey);
            if (existing != null) {
                map.put(newKey, new ResolvedEntry(
                        newKey,
                        existing.originBasePath(),
                        existing.stagedPayloadFile(),
                        false,
                        existing.size(),
                        existing.lastModified(),
                        existing.storeOverride()));
            }
            return;
        }
        String oldPrefix = normalizePath(oldRaw, true);
        String newPrefix = normalizePath(newRaw, true);
        if (oldPrefix.isEmpty() || newPrefix.isEmpty() || oldPrefix.equals(newPrefix)) return;
        List<Map.Entry<String, ResolvedEntry>> moved = new ArrayList<>();
        for (Map.Entry<String, ResolvedEntry> e : map.entrySet()) {
            String k = e.getKey();
            if (k.equals(oldPrefix) || k.startsWith(oldPrefix)) {
                moved.add(e);
            }
        }
        if (moved.isEmpty()) return;
        for (Map.Entry<String, ResolvedEntry> e : moved) {
            map.remove(e.getKey());
        }
        for (Map.Entry<String, ResolvedEntry> e : moved) {
            String suffix = e.getKey().substring(oldPrefix.length());
            String updatedKey = newPrefix + suffix;
            ResolvedEntry v = e.getValue();
            map.put(updatedKey, new ResolvedEntry(
                    updatedKey,
                    v.originBasePath(),
                    v.stagedPayloadFile(),
                    v.isDirectory(),
                    v.size(),
                    v.lastModified(),
                    v.storeOverride()));
        }
    }

    private int findReusableUpsertIndexLocked(String entryPath) {
        for (int i = ops.size() - 1; i >= 0; i--) {
            StagedOp op = ops.get(i);
            if (op.type() == OpType.UPSERT_FILE && entryPath.equals(op.path())) {
                return i;
            }
            if (touchesPathOrAncestor(op, entryPath)) {
                return -1;
            }
        }
        return -1;
    }

    private static boolean touchesPathOrAncestor(StagedOp op, String entryPath) {
        String p = op.path();
        if (p != null) {
            if (op.isDirectory()) {
                String dirPrefix = normalizePath(p, true);
                if (entryPath.equals(stripTrailingSlashes(dirPrefix)) || entryPath.startsWith(dirPrefix)) return true;
            } else if (entryPath.equals(p)) {
                return true;
            }
        }
        String t = op.targetPath();
        if (t != null) {
            if (op.isDirectory()) {
                String dirPrefix = normalizePath(t, true);
                if (entryPath.equals(stripTrailingSlashes(dirPrefix)) || entryPath.startsWith(dirPrefix)) return true;
            } else if (entryPath.equals(t)) {
                return true;
            }
        }
        return false;
    }

    private void deleteUnusedPayloadLocked(StagedOp removed) {
        String rel = removed.payloadRelPath();
        if (rel == null || rel.isEmpty()) return;
        for (StagedOp other : ops) {
            if (rel.equals(other.payloadRelPath())) return;
        }
        File f = new File(sessionDir, rel);
        if (f.exists()) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
    }

    private void ensureDirs() throws IOException {
        if (!sessionDir.isDirectory() && !sessionDir.mkdirs()) {
            throw new IOException("Could not create staging dir: " + sessionDir);
        }
        File filesDir = new File(sessionDir, FILES_DIR);
        if (!filesDir.isDirectory() && !filesDir.mkdirs()) {
            throw new IOException("Could not create staging files dir: " + filesDir);
        }
    }

    private synchronized void writeManifestLocked() throws IOException {
        ensureDirs();
        File target = new File(sessionDir, MANIFEST_NAME);
        File tmp = new File(sessionDir, MANIFEST_NAME + ".tmp");
        try (BufferedWriter w = new BufferedWriter(new OutputStreamWriter(
                new FileOutputStream(tmp), StandardCharsets.UTF_8))) {
            w.write("HEADER\t" + FORMAT_VERSION + "\t"
                    + escape(archiveFile.getAbsolutePath()) + "\t"
                    + baseLength + "\t"
                    + baseLastModified + "\t"
                    + escape(nullToEmpty(outerArchivePath)) + "\t"
                    + escape(nullToEmpty(outerEntryPath)) + "\t"
                    + revision);
            w.newLine();
            for (StagedOp op : ops) {
                w.write("OP\t"
                        + escape(op.id()) + "\t"
                        + op.type().name() + "\t"
                        + escape(op.path()) + "\t"
                        + escape(nullToEmpty(op.targetPath())) + "\t"
                        + (op.isDirectory() ? "1" : "0") + "\t"
                        + (op.existedInBase() ? "1" : "0") + "\t"
                        + escape(nullToEmpty(op.payloadRelPath())) + "\t"
                        + op.size() + "\t"
                        + op.lastModified() + "\t"
                        + (op.storeOverride() == null ? "" : (op.storeOverride() ? "1" : "0")) + "\t"
                        + op.timestampMs());
                w.newLine();
            }
        }
        if (target.exists() && !target.delete()) {
            throw new IOException("Could not replace session manifest: " + target);
        }
        if (!tmp.renameTo(target)) {
            throw new IOException("Could not finalize session manifest: " + target);
        }
    }

    public static ArchiveStagingSession readManifest(File sessionDir) {
        if (sessionDir == null || !sessionDir.isDirectory()) return null;
        File manifest = new File(sessionDir, MANIFEST_NAME);
        if (!manifest.isFile()) return null;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                new BufferedInputStream(new FileInputStream(manifest)), StandardCharsets.UTF_8))) {
            String headerLine = r.readLine();
            if (headerLine == null) return null;
            String[] hp = splitTabs(headerLine, 8);
            if (hp == null || !"HEADER".equals(hp[0])) return null;
            int version = Integer.parseInt(hp[1]);
            if (version != FORMAT_VERSION) return null;
            File archive = new File(unescape(hp[2]));
            if (!archive.isFile()) return null;
            long baseLen = Long.parseLong(hp[3]);
            long baseMod = Long.parseLong(hp[4]);
            String outerArchive = unescape(hp[5]);
            String outerEntry = unescape(hp[6]);
            long rev = Long.parseLong(hp[7]);

            ArchiveStagingSession session = new ArchiveStagingSession(
                    archive, sessionDir, baseLen, baseMod, outerArchive, outerEntry);
            session.revision = rev;

            String line;
            while ((line = r.readLine()) != null) {
                if (line.isEmpty()) continue;
                String[] parts = splitTabs(line, 12);
                if (parts == null || !"OP".equals(parts[0])) return null;
                String id = unescape(parts[1]);
                OpType type = OpType.valueOf(parts[2]);
                String path = unescape(parts[3]);
                String targetPath = emptyToNull(unescape(parts[4]));
                boolean isDir = "1".equals(parts[5]);
                boolean existedInBase = "1".equals(parts[6]);
                String payloadRel = emptyToNull(unescape(parts[7]));
                long size = Long.parseLong(parts[8]);
                long lastMod = Long.parseLong(parts[9]);
                Boolean storeOverride = parts[10].isEmpty() ? null : "1".equals(parts[10]);
                long ts = Long.parseLong(parts[11]);

                if (type == OpType.UPSERT_FILE) {
                    if (payloadRel == null) return null;
                    File payload = new File(sessionDir, payloadRel);
                    if (!payload.isFile()) return null;
                }
                session.ops.add(new StagedOp(
                        id, type, path, targetPath, isDir, existedInBase,
                        payloadRel, size, lastMod, storeOverride, ts));
            }
            if (session.ops.isEmpty()) return null;
            return session;
        } catch (Exception e) {
            return null;
        }
    }

    public static void writeOpenPanes(File rootDir, OpenPanesSnapshot snapshot) {
        if (rootDir == null) return;
        File stateFile = new File(rootDir, OPEN_PANES_FILE);
        if (snapshot == null
                || ((snapshot.pane1ArchivePath() == null || snapshot.pane1ArchivePath().isEmpty())
                && (snapshot.pane2ArchivePath() == null || snapshot.pane2ArchivePath().isEmpty()))) {
            if (stateFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                stateFile.delete();
            }
            return;
        }
        if (!rootDir.isDirectory() && !rootDir.mkdirs()) return;
        File tmp = new File(rootDir, OPEN_PANES_FILE + ".tmp");
        try (BufferedWriter w = new BufferedWriter(new OutputStreamWriter(
                new FileOutputStream(tmp), StandardCharsets.UTF_8))) {
            w.write("1\t" + snapshot.activePane() + "\t"
                    + escape(nullToEmpty(snapshot.pane1ArchivePath())) + "\t"
                    + escape(nullToEmpty(snapshot.pane1ZipPath())) + "\t"
                    + escape(nullToEmpty(snapshot.pane2ArchivePath())) + "\t"
                    + escape(nullToEmpty(snapshot.pane2ZipPath())));
            w.newLine();
        } catch (IOException e) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            return;
        }
        if (stateFile.exists()) {
            //noinspection ResultOfMethodCallIgnored
            stateFile.delete();
        }
        //noinspection ResultOfMethodCallIgnored
        tmp.renameTo(stateFile);
    }

    public static OpenPanesSnapshot readOpenPanes(File rootDir) {
        if (rootDir == null) return null;
        File stateFile = new File(rootDir, OPEN_PANES_FILE);
        if (!stateFile.isFile()) return null;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                new FileInputStream(stateFile), StandardCharsets.UTF_8))) {
            String line = r.readLine();
            if (line == null) return null;
            String[] p = splitTabs(line, 6);
            if (p == null || !"1".equals(p[0])) return null;
            int active = "2".equals(p[1]) ? 2 : 1;
            return new OpenPanesSnapshot(
                    emptyToNull(unescape(p[2])),
                    unescape(p[3]),
                    emptyToNull(unescape(p[4])),
                    unescape(p[5]),
                    active);
        } catch (Exception e) {
            return null;
        }
    }

    public static void deleteOpenPanesFile(File rootDir) {
        if (rootDir == null) return;
        File stateFile = new File(rootDir, OPEN_PANES_FILE);
        if (stateFile.exists()) {
            //noinspection ResultOfMethodCallIgnored
            stateFile.delete();
        }
    }

    public static String normalizePath(String raw, boolean isDirectory) {
        if (raw == null || raw.isEmpty()) return "";
        String p = raw.replace('\\', '/');
        while (p.startsWith("/")) p = p.substring(1);
        p = stripTrailingSlashes(p);
        if (p.isEmpty()) return "";
        return isDirectory ? p + "/" : p;
    }

    public static String stripTrailingSlashes(String s) {
        int end = s.length();
        while (end > 0 && s.charAt(end - 1) == '/') end--;
        return end == s.length() ? s : s.substring(0, end);
    }

    static String escape(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '\\' -> sb.append("\\\\");
                case '\t' -> sb.append("\\t");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    static String unescape(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char next = s.charAt(++i);
                switch (next) {
                    case '\\' -> sb.append('\\');
                    case 't' -> sb.append('\t');
                    case 'n' -> sb.append('\n');
                    case 'r' -> sb.append('\r');
                    default -> sb.append(next);
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    static String[] splitTabs(String line, int expectedColumns) {
        String[] parts = new String[expectedColumns];
        int col = 0;
        int start = 0;
        int len = line.length();
        for (int i = 0; i <= len; i++) {
            if (i == len || line.charAt(i) == '\t') {
                if (col >= expectedColumns) return null;
                parts[col++] = line.substring(start, i);
                start = i + 1;
            }
        }
        return col == expectedColumns ? parts : null;
    }

    static void copyFile(File src, File dst) throws IOException {
        File parent = dst.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("Could not create dir: " + parent);
        }
        try (InputStream in = new FileInputStream(src);
             OutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
        }
    }

    static void deleteRecursive(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) {
            for (File c : children) deleteRecursive(c);
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }

    private static String nextId() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private static String emptyToNull(String s) {
        return s == null || s.isEmpty() ? null : s;
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}
