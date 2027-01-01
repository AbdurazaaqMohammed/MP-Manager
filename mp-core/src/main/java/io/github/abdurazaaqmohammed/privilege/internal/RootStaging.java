package io.github.abdurazaaqmohammed.privilege.internal;

import io.github.abdurazaaqmohammed.privilege.internal.AccessManager;

import io.github.abdurazaaqmohammed.privilege.internal.RootManager;

import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.SafFs;
import io.github.abdurazaaqmohammed.util.io.PathGuards;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import io.github.abdurazaaqmohammed.domain.files.OriginPathRules;

/**
 * Staging layer that makes root-only files usable with regular
 * {@code java.io.File} APIs.
 *
 * <p>Why staging? Even on a rooted phone the app process keeps its own uid,
 * so {@code new File("/data/data/...").canRead()} stays false and
 * {@code FileInputStream} throws EACCES. The only thing root gives us is a
 * separate uid-0 process ({@code su}). This class copies bytes through that
 * process into the app's private cache, where normal File APIs work:
 *
 * <pre>
 *   root-only path --su cat--> cache/root_staging/... --> FileInputStream,
 *   BitmapFactory, zip4j, FileProvider, editors, ...
 * </pre>
 *
 * <p>Safety:
 * <ul>
 *   <li>Reads never modify the device (pure {@code cat}).</li>
 *   <li>Writes happen only via explicit {@link #writeBack} calls (Save
 *   buttons), go through {@link RootManager#streamToRoot} which blocks
 *   critical paths ({@code /, /system, /data, ...}).</li>
 *   <li>Staged files live in the app-private cache, mode-private. Reads are
 *   uncapped: a large source is simply copied, never rejected.</li>
 *   <li>Stale staged copies are best-effort cleaned by {@link #cleanup}.</li>
 * </ul>
 */
public final class RootStaging {

    private static final String STAGE_DIR = "root_staging";
    private static final String SAF_STAGE_DIR = "saf_staging";
    private static final String SHIZUKU_STAGE_DIR = "shizuku";
    private static final ConcurrentHashMap<String, String> STAGED_ORIGINS = new ConcurrentHashMap<>();

    private RootStaging() {
    }

    public static boolean needsStaging(Context context, File file) {
        if (context == null || file == null) return false;
        // Provider documents have no real path at all: always route them
        // through the staging copy the same way root-only files are.
        if (SafFs.isSaf(file)) return true;
        return AccessManager.needsElevated(context, file.getAbsolutePath());
    }

    public static boolean needsStaging(Context context, String absPath) {
        if (SafFs.isSafPath(absPath)) return true;
        return AccessManager.needsElevated(context, absPath);
    }

    public static File stageForRead(Context context, String srcAbsPath) throws IOException {
        File staged;
        if (SafFs.isSafPath(srcAbsPath)) {
            SafFs.init(context);
            staged = SafFs.materialize(context, SafFs.statWrap(srcAbsPath));
        } else {
            staged = AccessManager.stageForRead(context, srcAbsPath);
        }
        registerStaged(srcAbsPath, staged);
        return staged;
    }

    /**
     * Open a readable {@link InputStream} for any path: direct
     * {@code FileInputStream} when the app can read it, otherwise a stream
     * over a staged root copy. Caller closes the stream; the staged copy is
     * deleted when the stream closes.
     */
    public static InputStream openInputStream(Context context, File file) throws IOException {
        if (file == null) throw new IOException("Null file");
        try {
            if (file.exists() && file.canRead()) return FileUtils.getInputStream(file);
        } catch (IOException ignored) {
        }
        File staged = stageForRead(context, file.getAbsolutePath());
        return new StagedInputStream(staged);
    }

    public static void writeBack(Context context, File stagedCopy, String originalAbsPath) throws IOException {
        if (SafFs.isSafPath(originalAbsPath)) {
            // A provider document: stream the edited copy back through the
            // ContentResolver instead of an elevated shell copy.
            SafFs.init(context);
            SafFs.writeBack(stagedCopy, originalAbsPath);
            return;
        }
        AccessManager.writeBack(context, stagedCopy, originalAbsPath);
    }

    public static boolean needsWriteConfirm(String absPath) {
        return PathGuards.isPathInKeyDirectory(absPath);
    }

    public static File stageDir(Context context) throws IOException {
        File dir = new File(context.getCacheDir(), STAGE_DIR);
        if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) {
            throw new IOException("Cannot create staging dir");
        }
        return dir;
    }

    public static boolean isStagingPath(Context context, String path) {
        if (context == null || path == null || path.isEmpty()) return false;
        return isStagingFile(context, new File(path));
    }

    public static boolean isStagingFile(Context context, File file) {
        if (context == null || file == null) return false;
        File cacheDir = context.getCacheDir();
        if (cacheDir == null) return false;
        String filePath = canonicalOrAbsolute(file);
        String rootPrefix = canonicalOrAbsolute(new File(cacheDir, STAGE_DIR)) + File.separator;
        String safPrefix = canonicalOrAbsolute(new File(cacheDir, SAF_STAGE_DIR)) + File.separator;
        return filePath.startsWith(rootPrefix) || filePath.startsWith(safPrefix);
    }

    /**
     * Canonical path, or the absolute path when canonicalization fails. The
     * broad catch also covers the pathological {@link SecurityException} so
     * every caller gets the same fallback.
     */
    static String canonicalOrAbsolute(File file) {
        try {
            return file.getCanonicalPath();
        } catch (Exception e) {
            return file.getAbsolutePath();
        }
    }

    public static String normalizeOriginPath(String path) {
        return OriginPathRules.defaultInstance.normalizeOriginPath(path);
    }

    public static String pathTag(String srcPath) {
        String normalized = normalizeOriginPath(srcPath);
        if (normalized == null) normalized = "";
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(normalized.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(12);
            for (int i = 0; i < 6 && i < digest.length; i++) {
                int b = digest[i] & 0xFF;
                if (b < 0x10) sb.append('0');
                sb.append(Integer.toHexString(b));
            }
            return sb.toString();
        } catch (Exception e) {
            return String.format(Locale.ROOT, "%08x", normalized.hashCode());
        }
    }

    public static String buildStagedFileName(String srcPath, String safeBaseName) {
        return System.currentTimeMillis() + "_" + pathTag(srcPath) + "_" + safeBaseName;
    }

    public static String buildStagedFileName(String srcPath, String safeBaseName, int dup) {
        return System.currentTimeMillis() + "_" + pathTag(srcPath) + "_" + dup + "_" + safeBaseName;
    }

    private static String extractPathTag(String fileName) {
        if (fileName == null) return null;
        int first = fileName.indexOf('_');
        if (first <= 0) return null;
        int second = fileName.indexOf('_', first + 1);
        if (second <= first + 1) return null;
        String tag = fileName.substring(first + 1, second);
        if (tag.length() != 12 && tag.length() != 8) return null;
        for (int i = 0; i < tag.length(); i++) {
            char c = tag.charAt(i);
            if (!((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f'))) return null;
        }
        return tag;
    }

    public static boolean canReadDirectly(File file) {
        if (file == null) return false;
        File plain = file.getClass() == File.class ? file : new File(file.getAbsolutePath());
        try {
            if (!plain.isFile() || !plain.canRead()) return false;
            try (FileInputStream in = new FileInputStream(plain)) {
                return true;
            }
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * True when a tool should work on a staged copy even if the app process
     * can open the source. Media extractors run in a stricter SELinux domain
     * and read-only elevated folders still need write-back through staging.
     */
    public static boolean needsReadableCopy(Context context, File file) {
        if (context == null || file == null) return false;
        if (isStagingFile(context, file)) return false;
        if (SafFs.isSaf(file)) return true;
        if (!canReadDirectly(file)) return true;
        if (ShizukuFile.isRestrictedAndroidDataPath(file)) return true;
        return needsStaging(context, file);
    }

    /**
     * Return a readable local file for a tool. Directly readable files stay
     * untouched. Staged copies stay in place. Anything else is staged through
     * the active elevated backend when one is granted.
     */
    public static File ensureReadable(Context context, File file) throws IOException {
        if (file == null) throw new IOException("Null file");
        if (context != null && isStagingFile(context, file)
                && file.isFile() && file.canRead()) {
            return file;
        }
        if (!needsReadableCopy(context, file) && canReadDirectly(file)) return file;
        if (context == null) throw new IOException("Cannot read file");
        if (SafFs.isSaf(file)) return stageForRead(context, file.getAbsolutePath());
        if (!AccessManager.fileOpsOn(context)) {
            throw new IOException("Permission denied");
        }
        return stageForRead(context, file.getAbsolutePath());
    }

    /**
     * Original device path of a staged copy, or null when the file was not
     * staged by this process. Tools use this to show the real name, find
     * sibling files and write edits back to the source.
     */
    public static String originOf(File stagedFile) {
        if (stagedFile == null) return null;
        return originOf(stagedFile.getAbsolutePath());
    }

    public static String originOf(String stagedPath) {
        if (stagedPath == null || stagedPath.isEmpty()) return null;
        String origin = STAGED_ORIGINS.get(stagedPath);
        if (origin != null) return origin;
        try {
            String canonical = canonicalOrAbsolute(new File(stagedPath));
            if (!canonical.equals(stagedPath)) return STAGED_ORIGINS.get(canonical);
        } catch (Exception ignored) {
        }
        return null;
    }

    public static void registerStaged(String srcPath, File stagedFile) {
        if (stagedFile == null) return;
        String norm = normalizeOriginPath(srcPath);
        if (norm == null) return;
        if (STAGED_ORIGINS.size() > 512) {
            for (String key : STAGED_ORIGINS.keySet()) {
                if (!new File(key).exists()) {
                    STAGED_ORIGINS.remove(key);
                }
            }
        }
        STAGED_ORIGINS.put(stagedFile.getAbsolutePath(), norm);
    }

    public static void purgeForDeletedPath(Context context, String deletedPath) {
        if (context == null || deletedPath == null || deletedPath.isEmpty()) return;
        purgeForDeletedPaths(context, Collections.singletonList(deletedPath));
    }

    public static void purgeForDeletedPaths(Context context, Collection<String> deletedPaths) {
        if (context == null || deletedPaths == null || deletedPaths.isEmpty()) return;
        final List<String> normalized = new ArrayList<>();
        for (String p : deletedPaths) {
            String n = normalizeOriginPath(p);
            if (n != null && !n.isEmpty()) normalized.add(n);
        }
        if (normalized.isEmpty()) return;
        final Context appCtx = context.getApplicationContext();
        AppExecutors.io().execute(() -> {
            Set<String> exactSet = new HashSet<>(normalized.size());
            List<String> dirPrefixes = new ArrayList<>(normalized.size());
            Set<String> targetTags = new HashSet<>(normalized.size());
            for (String p : normalized) {
                exactSet.add(p);
                dirPrefixes.add(p.equals("/") ? "/" : p + "/");
                targetTags.add(pathTag(p));
            }
            for (Map.Entry<String, String> entry : STAGED_ORIGINS.entrySet()) {
                String stagedPath = entry.getKey();
                if (!new File(stagedPath).exists()) {
                    STAGED_ORIGINS.remove(stagedPath);
                    continue;
                }
                String origin = entry.getValue();
                boolean match = exactSet.contains(origin);
                if (!match && origin != null) {
                    for (String prefix : dirPrefixes) {
                        if (origin.startsWith(prefix)) {
                            match = true;
                            break;
                        }
                    }
                }
                if (match) {
                    STAGED_ORIGINS.remove(stagedPath);
                    if (isStagingPath(appCtx, stagedPath)) {
                        deleteTreeQuietly(new File(stagedPath));
                    }
                }
            }
            File cacheDir = appCtx != null ? appCtx.getCacheDir() : null;
            if (cacheDir == null) return;
            purgeTaggedInDir(new File(cacheDir, STAGE_DIR), targetTags);
            purgeTaggedInDir(new File(cacheDir, SAF_STAGE_DIR), targetTags);
            File shizukuBase = new File(cacheDir, SHIZUKU_STAGE_DIR);
            for (String p : exactSet) {
                File shizukuScoped = new File(shizukuBase, Integer.toHexString(p.hashCode()));
                if (shizukuScoped.exists()) {
                    deleteTreeQuietly(shizukuScoped);
                }
            }
        });
    }

    private static void purgeTaggedInDir(File dir, Set<String> targetTags) {
        try {
            File[] kids = dir.listFiles();
            if (kids == null) return;
            for (File k : kids) {
                try {
                    String tag = extractPathTag(k.getName());
                    if (tag != null && targetTags.contains(tag)) {
                        STAGED_ORIGINS.remove(k.getAbsolutePath());
                        deleteTreeQuietly(k);
                    }
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ignored) {
        }
    }

    public static void cleanup(Context context, long maxAgeMs) {
        if (context == null) return;
        File cacheDir = context.getCacheDir();
        if (cacheDir == null) return;
        long now = System.currentTimeMillis();
        cleanupDir(new File(cacheDir, STAGE_DIR), maxAgeMs, now);
        cleanupDir(new File(cacheDir, SAF_STAGE_DIR), maxAgeMs, now);
    }

    private static void cleanupDir(File dir, long maxAgeMs, long now) {
        try {
            File[] kids = dir.listFiles();
            if (kids == null) return;
            for (File k : kids) {
                try {
                    if (maxAgeMs <= 0L || now - stagedTimestampMs(k, now) > maxAgeMs) {
                        STAGED_ORIGINS.remove(k.getAbsolutePath());
                        deleteTreeQuietly(k);
                    }
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static long stagedTimestampMs(File entry, long now) {
        String name = entry.getName();
        int sep = name.indexOf('_');
        if (sep > 0) {
            try {
                long prefixMs = Long.parseLong(name.substring(0, sep));
                if (prefixMs > 1_000_000_000_000L && prefixMs <= now + 60_000L) {
                    return Math.max(prefixMs, entry.lastModified());
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return entry.lastModified();
    }

    private static void deleteTreeQuietly(File target) {
        FileUtils.deleteTreeParallel(target, null);
    }

    /** FileInputStream that deletes its staged backing file on close. */
    private static class StagedInputStream extends FileInputStream {
        private final File staged;

        StagedInputStream(File staged) throws IOException {
            super(staged);
            this.staged = staged;
        }
        @Override
        public void close() throws IOException {
            try {
                super.close();
            } finally {
                try {
                    //noinspection ResultOfMethodCallIgnored
                    staged.delete();
                } catch (Exception ignored) {
                }
            }
        }
    }
}
