package io.github.abdurazaaqmohammed.util.io;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellProgress;
import io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort;
import io.github.abdurazaaqmohammed.util.misc.CorePortsHolder;
import io.github.abdurazaaqmohammed.domain.recyclebin.RecycleBinItem;
import io.github.abdurazaaqmohammed.util.text.AppGson;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import android.content.Context;
import android.content.SharedPreferences;
import androidx.preference.PreferenceManager;
import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;
import com.google.gson.reflect.TypeToken;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
/**
 * Recycle bin for plain files: deleting through the file manager moves items
 * here (per the user's Ask/Never/Always choice) instead of removing them from
 * disk, so an accidental delete is recoverable.
 *
 * <p>Trashed items sit directly in the bin directory under their own name;
 * where they came from and when they were deleted is tracked in one metadata
 * file ({@link #META_FILE}) next to them, so the visible layout stays clean.
 * Entries older than the retention period are purged automatically.
 */
public final class RecycleBin {

    public static final String META_FILE = ".recycle_bin_meta.json";
    public static final String MODE_ASK = "ask";
    public static final String MODE_NEVER = "never";
    public static final String MODE_ALWAYS = "always";

    private RecycleBin() {
    }

    /** ask / never / always. Default ask; the delete dialog remembers the
     * last checkbox choice for the ask mode via {@link #lastChoiceEnabled}. */
    public static String mode(Context context) {
        try {
            String m = PreferenceManager.getDefaultSharedPreferences(context)
                    .getString("recycle_bin_mode", MODE_ASK);
            if (m != null) {
                switch (m) {
                    case MODE_NEVER:
                    case MODE_ALWAYS:
                        return m;
                }
            }
        } catch (Exception ignored) {
        }
        return MODE_ASK;
    }

    public static void setMode(Context context, String mode) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putString("recycle_bin_mode", mode).apply();
    }

    /** Last checkbox state shown in the delete dialog (ask mode). */
    public static boolean lastChoiceEnabled(Context context) {
        try {
            return PreferenceManager.getDefaultSharedPreferences(context)
                    .getBoolean("recycle_bin_last", true);
        } catch (Exception e) {
            return true;
        }
    }

    public static void setLastChoice(Context context, boolean enabled) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putBoolean("recycle_bin_last", enabled).apply();
    }

    /** Retention in days; 0 keeps entries until emptied manually. */
    public static int retentionDays(Context context) {
        try {
            return PreferenceManager.getDefaultSharedPreferences(context).getInt("recycle_bin_days", 30);
        } catch (Exception e) {
            return 30;
        }
    }

    public static void setRetentionDays(Context context, int days) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putInt("recycle_bin_days", Math.max(0, days)).apply();
    }

    public static final String PREF_FLOATING = "recycle_bin_floating";

    /** Open the recycle bin as a floating dialog instead of a full-screen activity. */
    public static boolean isFloating(Context context) {
        try {
            return PreferenceManager.getDefaultSharedPreferences(context)
                    .getBoolean(PREF_FLOATING, false);
        } catch (Exception e) {
            return false;
        }
    }

    public static void setFloating(Context context, boolean floating) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putBoolean(PREF_FLOATING, floating).apply();
    }

    /** Side-effect-free bin directory path (custom location or {@code <app dir>/Recycle Bin}). */
    public static File binDirPath(Context context) {
        if (context == null) return null;
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        String custom = prefs.getString("recycle_bin_dir", "");
        if (custom != null && !custom.trim().isEmpty()) return new File(custom.trim());
        AppSettingsPrefsPort appPrefs = CorePortsHolder.settings();
        return new File(appPrefs.appPathDir(appPrefs.defaultAppDir()), "Recycle Bin");
    }

    /** Custom bin location, or {@code <app dir>/Recycle Bin} by default (ensuring it exists). */
    public static File binDir(Context context) {
        File dir = binDirPath(context);
        if (dir == null) return null;
        try {
            if (!dir.isDirectory()) //noinspection ResultOfMethodCallIgnored
                dir.mkdirs();
            File nomedia = new File(dir, ".nomedia");
            if (!nomedia.exists()) {
                //noinspection ResultOfMethodCallIgnored
                nomedia.createNewFile();
            }
        } catch (Exception ignored) {
        }
        return dir;
    }

    public static void setBinDir(Context context, String path) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putString("recycle_bin_dir", path == null ? "" : path).apply();
    }

    private static String normalizePath(String path) {
        if (path == null) return "";
        String p = path.trim();
        if (p.startsWith("/sdcard")) {
            p = "/storage/emulated/0" + p.substring("/sdcard".length());
        }
        while (p.endsWith("/") && p.length() > 1) {
            p = p.substring(0, p.length() - 1);
        }
        return p;
    }

    private static boolean isSameOrDescendant(File ancestor, File candidate) {
        if (ancestor == null || candidate == null) return false;
        String ancAbs = normalizePath(ancestor.getAbsolutePath());
        String candAbs = normalizePath(candidate.getAbsolutePath());
        if (!ancAbs.isEmpty() && !candAbs.isEmpty()) {
            if (candAbs.equals(ancAbs) || candAbs.startsWith(ancAbs + "/")) return true;
        }
        try {
            String ancCanon = normalizePath(ancestor.getCanonicalPath());
            String candCanon = normalizePath(candidate.getCanonicalPath());
            if (!ancCanon.isEmpty() && !candCanon.isEmpty()) {
                if (candCanon.equals(ancCanon) || candCanon.startsWith(ancCanon + "/")) return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    public static boolean isInsideBin(Context context, File file) {
        if (file == null || context == null) return false;
        return isSameOrDescendant(binDirPath(context), file);
    }

    /** True when {@code file} IS the recycle bin or an ancestor containing it. */
    public static boolean containsBin(Context context, File file) {
        if (file == null || context == null) return false;
        return isSameOrDescendant(file, binDirPath(context));
    }

    /** True when moving {@code file} to the recycle bin would self-delete or self-nest. */
    public static boolean cannotMoveToBin(Context context, File file) {
        return isInsideBin(context, file) || containsBin(context, file);
    }

    public static final class RestoreResult {
        public final File restoredFile;
        public final boolean wasRenamed;

        public RestoreResult(File restoredFile, boolean wasRenamed) {
            this.restoredFile = restoredFile;
            this.wasRenamed = wasRenamed;
        }
    }

    /** One trashed item: the binned file plus where it came from. */
    public static final class Entry implements RecycleBinItem {
        public final File file;
        public final String originPath;
        public final long deletedAt;
        public final String reason;
        public final long lastModified;

        public Entry(File file, String originPath, long deletedAt, String reason, long lastModified) {
            this.file = file;
            this.originPath = originPath;
            this.deletedAt = deletedAt;
            this.reason = reason != null ? reason : "delete";
            this.lastModified = lastModified;
        }

        @Override public File file() { return file; }
        @Override public String path() { return file != null ? file.getAbsolutePath() : ""; }
        @Override public String key() { return file != null ? file.getAbsolutePath() : displayName(); }
        @Override public String displayName() { return file != null ? file.getName() : ""; }
        @Override public String originPath() { return originPath; }
        @Override public long deletedAt() { return deletedAt; }
        @Override public long lastModified() { return lastModified; }
        @Override public String reason() { return reason; }
        @Override public boolean isDirectory() { return file != null && file.isDirectory(); }
        @Override public long size() { return file != null && file.isFile() ? file.length() : -1L; }
    }

    public static List<Entry> entries(Context context) {
        List<Entry> out = new ArrayList<>();
        File root = binDir(context);
        File[] kids = root.listFiles();
        if (kids == null) return out;
        Map<String, Meta> meta = loadMeta(root);
        Arrays.sort(kids, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        for (File k : kids) {
            if (k.getName().equals(META_FILE) || ".nomedia".equals(k.getName())) continue;
            Meta m = meta.get(k.getName());
            out.add(new Entry(k, m == null ? null : m.origin,
                    m == null || m.time <= 0 ? k.lastModified() : m.time,
                    m == null ? "delete" : m.reason,
                    m == null ? k.lastModified() : m.lastModified));
        }
        return out;
    }

    private static File metaFile(File binDir) {
        return new File(binDir, META_FILE);
    }

    private static Map<String, Meta> loadMeta(File binDir) {
        try (FileReader r = new FileReader(metaFile(binDir))) {
            Type t = new TypeToken<Map<String, Meta>>() {
            }.getType();
            Map<String, Meta> m = AppGsonHolder.GSON.fromJson(r, t);
            return m == null ? new HashMap<>() : m;
        } catch (Exception e) {
            return new HashMap<>();
        }
    }

    private static void saveMeta(File binDir, Map<String, Meta> meta) {
        try (FileWriter w = new FileWriter(metaFile(binDir))) {
            AppGsonHolder.GSON.toJson(meta, w);
        } catch (Exception ignored) {
        }
    }

    private static final class AppGsonHolder {
        static final Gson GSON = AppGson.get();
    }

    public static final class Meta {
        @SerializedName("o")
        public String origin;
        @SerializedName("t")
        public long time;
        @SerializedName("r")
        public String reason;
        @SerializedName("lm")
        public long lastModified;
    }

    public static boolean moveToBin(Context context, File file) {
        return moveToBin(context, file, "delete");
    }

    /**
     * Moves {@code file} into the bin under its own name. Works over the
     * elevated backend too (root/Shizuku) when a plain move is impossible.
     * Returns true when the item ended up in the bin.
     */
    public static boolean moveToBin(Context context, File file, String reason) {
        if (file == null || !fileExists(context, file) || cannotMoveToBin(context, file)) return false;
        long origLastMod = file.lastModified();
        boolean elevatedOn = PrivilegeManager.Files.fileOpsOn(context);
        if (origLastMod <= 0 && elevatedOn) {
            try {
                origLastMod = PrivilegeManager.Files.getMtime(context, file.getAbsolutePath());
            } catch (Exception ignored) {
            }
        }
        File target = freeName(binDir(context), file.getName());
        if (isSameOrDescendant(file, target)) return false;
        boolean isDir = isDir(context, file);
        try {
            if (file.renameTo(target)) {
                target.setLastModified(origLastMod);
                return record(context, file, target, reason, origLastMod);
            }
            if (canAppReadForCopy(file) && copyTree(file, target) && deleteFile(context, file)) {
                target.setLastModified(origLastMod);
                return record(context, file, target, reason, origLastMod);
            }
            deleteTree(target);
            // Plain I/O failed (root/Shizuku-only path): move or stage through the elevated backend.
            if (elevatedOn) {
                String srcAbs = file.getAbsolutePath();
                String dstAbs = target.getAbsolutePath();
                try {
                    PrivilegeManager.Files.move(context, srcAbs, dstAbs, true);
                    if (target.exists() && !PrivilegeManager.Files.exists(context, srcAbs)) {
                        target.setLastModified(origLastMod);
                        return record(context, file, target, reason, origLastMod);
                    }
                } catch (Exception ignored) {
                }
                deleteTree(target);

                if (PrivilegeManager.Files.fileBackend(context) == PrivilegeManager.Backend.SHIZUKU) {
                    try {
                        if (isDir) {
                            PrivilegeManager.Files.stageTree(context, srcAbs, target);
                        } else {
                            PrivilegeManager.Files.stageFile(context, srcAbs, target);
                        }
                        if (target.exists()) {
                            PrivilegeManager.Files.delete(context, srcAbs, true);
                            target.setLastModified(origLastMod);
                            return record(context, file, target, reason, origLastMod);
                        }
                    } catch (Exception ignored) {
                        deleteTree(target);
                    }
                }

                try {
                    if (isDir) {
                        PrivilegeManager.Files.copyDir(context, srcAbs, dstAbs, true);
                    } else {
                        PrivilegeManager.Files.copyFile(context, srcAbs, dstAbs, true);
                    }
                    PrivilegeManager.Files.delete(context, srcAbs, true);
                    target.setLastModified(origLastMod);
                    return record(context, file, target, reason, origLastMod);
                } catch (Exception ignored) {
                    try {
                        deleteFile(context, target);
                    } catch (Exception ignored2) {
                    }
                }
            }
        } catch (Exception ignored) {
            try {
                deleteFile(context, target);
            } catch (Exception ignored2) {
            }
        }
        return false;
    }

    private static boolean canAppReadForCopy(File file) {
        if (file == null) return false;
        File plain = new File(file.getAbsolutePath());
        if (!plain.canRead()) return false;
        return !plain.isDirectory() || plain.listFiles() != null;
    }

    private static boolean record(Context context, File original, File target, String reason, long lastModified) {
        boolean isSaf = SafFs.isSaf(original);
        String originPath = isSaf ? original.getPath() : original.getAbsolutePath();
        if (!isSaf && context != null) {
            PrivilegeManager.Root.invalidateTree(context, originPath);
            PrivilegeManager.Shizuku.invalidateListingTree(originPath);
        }
        File root = target.getParentFile();
        if (root == null) return true;
        if (context != null) {
            String binPath = root.getAbsolutePath();
            PrivilegeManager.Root.invalidatePath(context, binPath);
            PrivilegeManager.Shizuku.invalidateListingTree(binPath);
        }
        Map<String, Meta> meta = loadMeta(root);
        Meta m = new Meta();
        m.origin = original.getAbsolutePath();
        m.time = System.currentTimeMillis();
        m.reason = reason != null ? reason : "delete";
        m.lastModified = lastModified > 0 ? lastModified : original.lastModified();
        meta.put(target.getName(), m);
        saveMeta(root, meta);
        PrivilegeManager.Staging.purgeForDeletedPath(context, originPath);
        return true;
    }

    /** "name.ext", then "name (2).ext", "name (3).ext", ... inside binDir. */
    private static File freeName(File binDir, String name) {
        File f = new File(binDir, name);
        if (!f.exists()) return f;
        int dot = name.lastIndexOf('.');
        String stem = dot <= 0 ? name : name.substring(0, dot);
        String ext = dot <= 0 ? "" : name.substring(dot);
        for (int n = 2; ; n++) {
            f = new File(binDir, stem + " (" + n + ")" + ext);
            if (!f.exists()) return f;
        }
    }

    /**
     * Moves a binned item back to its original location (elevated backend as
     * fallback). When the original already exists, the restored item gets a
     * numbered suffix. Returns the restored file, or null on failure.
     */
    public static RestoreResult restoreEntry(Context context, Entry entry) {
        if (entry == null || entry.file == null || !entry.file.exists()) return null;
        String originPath = entry.originPath;
        if (originPath == null || originPath.isEmpty()) return null;
        File original = new File(originPath);
        File parent = original.getParentFile();
        if (parent == null) return null;
        boolean elevatedOn = PrivilegeManager.Files.fileOpsOn(context);
        try {
            if (!isDir(context, parent) && !parent.mkdirs()) {
                if (elevatedOn) {
                    PrivilegeManager.Files.mkdir(context, parent.getAbsolutePath(), true);
                }
                if (!isDir(context, parent)) return null;
            }
        } catch (Exception ignored) {
            if (!isDir(context, parent)) return null;
        }
        File target = original;
        String baseName = original.getName();
        int dot = baseName.lastIndexOf('.');
        String stem = dot <= 0 ? baseName : baseName.substring(0, dot);
        String ext = dot <= 0 ? "" : baseName.substring(dot);
        int n = 1;
        boolean wasRenamed = false;
        while (fileExists(context, target)) {
            wasRenamed = true;
            target = new File(parent, stem + " (" + (++n) + ")" + ext);
        }
        long restoreTime = entry.lastModified > 0 ? entry.lastModified : entry.file.lastModified();
        boolean isDir = isDir(context, entry.file);
        try {
            if (entry.file.renameTo(target)) {
                target.setLastModified(restoreTime);
                forget(context, entry, target);
                return new RestoreResult(target, wasRenamed);
            }
            if (entry.file.canRead() && parent.canWrite() && copyTree(entry.file, target) && deleteFile(context, entry.file)) {
                target.setLastModified(restoreTime);
                forget(context, entry, target);
                return new RestoreResult(target, wasRenamed);
            }
            if (elevatedOn) {
                String srcAbs = entry.file.getAbsolutePath();
                String dstAbs = target.getAbsolutePath();
                try {
                    PrivilegeManager.Files.move(context, srcAbs, dstAbs, true);
                    if (fileExists(context, target) && !entry.file.exists()) {
                        if (!target.setLastModified(restoreTime) && restoreTime > 0) {
                            PrivilegeManager.Files.touchMtime(context, dstAbs, restoreTime);
                        }
                        forget(context, entry, target);
                        return new RestoreResult(target, wasRenamed);
                    }
                } catch (Exception ignored) {
                }
                try {
                    deleteFile(context, target);
                } catch (Exception ignored) {
                }

                if (PrivilegeManager.Files.fileBackend(context) == PrivilegeManager.Backend.SHIZUKU) {
                    try {
                        uploadTreeToElevated(context, entry.file, dstAbs, isDir);
                        if (fileExists(context, target)) {
                            deleteFile(context, entry.file);
                            if (restoreTime > 0) {
                                PrivilegeManager.Files.touchMtime(context, dstAbs, restoreTime);
                            }
                            forget(context, entry, target);
                            return new RestoreResult(target, wasRenamed);
                        }
                    } catch (Exception ignored) {
                        try {
                            deleteFile(context, target);
                        } catch (Exception ignored2) {
                        }
                    }
                }

                try {
                    if (isDir) {
                        PrivilegeManager.Files.copyDir(context, srcAbs, dstAbs, true);
                    } else {
                        PrivilegeManager.Files.copyFile(context, srcAbs, dstAbs, true);
                    }
                    PrivilegeManager.Files.delete(context, srcAbs, true);
                    if (!target.setLastModified(restoreTime) && restoreTime > 0) {
                        PrivilegeManager.Files.touchMtime(context, dstAbs, restoreTime);
                    }
                    forget(context, entry, target);
                    return new RestoreResult(target, wasRenamed);
                } catch (Exception ignored) {
                    try {
                        deleteFile(context, target);
                    } catch (Exception ignored2) {
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static void uploadTreeToElevated(Context context, File src, String dstAbs, boolean isDir)
            throws Exception {
        if (isDir) {
            PrivilegeManager.Files.mkdir(context, dstAbs, true);
            File[] kids = src.listFiles();
            if (kids != null) {
                String base = dstAbs.endsWith("/") ? dstAbs.substring(0, dstAbs.length() - 1) : dstAbs;
                for (File k : kids) {
                    uploadTreeToElevated(context, k, base + "/" + k.getName(), k.isDirectory());
                }
            }
            long lm = src.lastModified();
            if (lm > 0) PrivilegeManager.Files.touchMtime(context, dstAbs, lm);
        } else {
            PrivilegeManager.Files.uploadFile(context, src, dstAbs);
            long lm = src.lastModified();
            if (lm > 0) PrivilegeManager.Files.touchMtime(context, dstAbs, lm);
        }
    }

    /** Restores newly binned files matching their original paths and batch timestamp. */
    public static int restoreByOrigins(Context context, java.util.Collection<String> originPaths, long minDeletedAt) {
        if (originPaths == null || originPaths.isEmpty()) return 0;
        java.util.Set<String> pending = new java.util.HashSet<>(originPaths);
        int restored = 0;
        for (Entry entry : entries(context)) {
            if (entry.deletedAt >= minDeletedAt && entry.originPath != null && pending.remove(entry.originPath)) {
                if (restoreEntry(context, entry) != null) restored++;
                if (pending.isEmpty()) break;
            }
        }
        return restored;
    }

    public static boolean renameEntry(Context context, Entry entry, String newName) {
        if (entry == null || entry.file == null || newName == null || newName.trim().isEmpty()) return false;
        File root = entry.file.getParentFile();
        if (root == null) return false;
        File target = new File(root, newName.trim());
        if (target.exists()) return false;
        if (entry.file.renameTo(target)) {
            Map<String, Meta> meta = loadMeta(root);
            Meta m = meta.remove(entry.file.getName());
            if (m != null) {
                meta.put(target.getName(), m);
                saveMeta(root, meta);
            }
            return true;
        }
        return false;
    }

    private static File forget(Context context, Entry entry, File restored) {
        File root = entry.file.getParentFile();
        if (root != null) {
            Map<String, Meta> meta = loadMeta(root);
            if (meta.remove(entry.file.getName()) != null) saveMeta(root, meta);
        }
        return restored;
    }

    /** Permanently removes one binned item. */
    public static boolean deleteEntry(Context context, Entry entry) {
        if (entry == null || entry.file == null) return false;
        return deleteEntries(context, Collections.singletonList(entry)) > 0;
    }

    /** Permanently removes binned items in a single batch without a UI progress dialog. */
    public static int deleteEntries(Context context, List<Entry> entries) {
        return deleteEntries(context, entries, null, null);
    }

    /**
     * Permanently removes binned items in a single batch using the same native / parallel
     * deletion path as permanent delete, pruning bin metadata once per bin directory.
     */
    public static int deleteEntries(Context context, List<Entry> entries,
                                    ShellProgress.Listener progress, TransferControl control) {
        if (context == null || entries == null || entries.isEmpty()) return 0;
        List<Entry> valid = new ArrayList<>(entries.size());
        List<String> paths = new ArrayList<>(entries.size());
        for (Entry e : entries) {
            if (e != null && e.file != null) {
                valid.add(e);
                paths.add(e.file.getAbsolutePath());
            }
        }
        if (valid.isEmpty()) return 0;

        boolean elevatedOn = PrivilegeManager.Files.fileOpsOn(context);
        try {
            try {
                PrivilegeManager.Files.deleteTree(context, paths, elevatedOn, progress, control);
            } catch (TransferCancelledException cancelled) {
                throw cancelled;
            } catch (Exception batchFailed) {
                // Partial batch failure falls back per entry so removable items still clear.
                for (Entry e : valid) {
                    if (control != null) control.checkpoint();
                    deleteFile(context, e.file);
                }
            }
        } finally {
            Map<File, List<Entry>> byRoot = new LinkedHashMap<>();
            for (Entry e : valid) {
                File root = e.file.getParentFile();
                if (root == null) continue;
                List<Entry> group = byRoot.get(root);
                if (group == null) {
                    group = new ArrayList<>();
                    byRoot.put(root, group);
                }
                group.add(e);
            }
            for (Map.Entry<File, List<Entry>> group : byRoot.entrySet()) {
                File root = group.getKey();
                Map<String, Meta> meta = loadMeta(root);
                boolean dirty = false;
                for (Entry e : group.getValue()) {
                    if (!fileExists(context, e.file) && meta.remove(e.file.getName()) != null) {
                        dirty = true;
                    }
                }
                if (dirty) saveMeta(root, meta);
            }
        }

        int deleted = 0;
        for (Entry e : valid) {
            if (!fileExists(context, e.file)) deleted++;
        }
        return deleted;
    }

    /** Permanently removes everything in the bin. */
    public static void emptyBin(Context context) {
        deleteEntries(context, entries(context));
    }

    /** Removes entries older than the retention period. 0 days = keep all. */
    public static int purgeExpired(Context context) {
        int days = retentionDays(context);
        if (days <= 0) return 0;
        long cutoff = System.currentTimeMillis() - days * 24L * 60L * 60L * 1000L;
        List<Entry> expired = new ArrayList<>();
        for (Entry e : entries(context)) {
            if (e.deletedAt > 0 && e.deletedAt < cutoff) expired.add(e);
        }
        return expired.isEmpty() ? 0 : deleteEntries(context, expired);
    }

    /** Delete that uses the same native/parallel engine as permanent delete. */
    private static boolean deleteFile(Context context, File f) {
        if (f == null) return true;
        boolean elevatedOn = PrivilegeManager.Files.fileOpsOn(context);
        try {
            PrivilegeManager.Files.deleteTree(context,
                    Collections.singletonList(f.getAbsolutePath()), elevatedOn, null, null);
            return elevatedOn
                    ? !PrivilegeManager.Files.exists(context, f.getAbsolutePath())
                    : !f.exists();
        } catch (Exception ignored) {
        }
        try {
            if (FileUtils.deleteTreeParallel(f, null)) return true;
        } catch (Exception ignored) {
        }
        return !f.exists();
    }

    private static boolean isDir(Context context, File f) {
        if (f == null) return false;
        if (f.isDirectory()) return true;
        try {
            if (PrivilegeManager.Files.fileOpsOn(context)) {
                return PrivilegeManager.Files.isDirectory(context, f.getAbsolutePath());
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private static boolean fileExists(Context context, File f) {
        if (f == null) return false;
        if (f.exists()) return true;
        try {
            if (PrivilegeManager.Files.fileOpsOn(context)) {
                return PrivilegeManager.Files.exists(context, f.getAbsolutePath());
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private static boolean copyTree(File src, File dst) {
        return copyTree(src, dst, 0);
    }

    private static boolean copyTree(File src, File dst, int depth) {
        try {
            if (depth > 128 || isSameOrDescendant(src, dst)) return false;
            if (Files.isSymbolicLink(src.toPath())) {
                File parent = dst.getParentFile();
                if (parent != null && !parent.isDirectory() && !parent.mkdirs()) return false;
                Files.createSymbolicLink(dst.toPath(), Files.readSymbolicLink(src.toPath()));
                return true;
            }
            if (src.isDirectory()) {
                File[] kids = src.listFiles();
                if (kids == null) return false;
                if (!dst.isDirectory() && !dst.mkdirs()) return false;
                for (File k : kids) {
                    if (!copyTree(k, new File(dst, k.getName()), depth + 1)) return false;
                }
                return true;
            }
            File parent = dst.getParentFile();
            if (parent != null && !parent.isDirectory() && !parent.mkdirs()) return false;
            FileUtils.copyFile(src, dst);
            dst.setLastModified(src.lastModified());
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean deleteTree(File f) {
        return FileUtils.deleteTreeParallel(f, null);
    }
}
