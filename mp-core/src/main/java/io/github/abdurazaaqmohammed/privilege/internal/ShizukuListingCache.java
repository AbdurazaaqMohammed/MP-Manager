package io.github.abdurazaaqmohammed.privilege.internal;

import java.io.File;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import io.github.abdurazaaqmohammed.util.io.PathGuards;

/**
 * Thread-safe, invalidation-aware LRU cache + single-flight request deduplicator for
 * Shizuku directory listings and metadata probes. Eliminates redundant Binder/shell
 * round trips during root and restricted-directory navigation while keeping writes and
 * manual refreshes coherent.
 */
public final class ShizukuListingCache {

    static final long DEFAULT_LISTING_TTL_MS = 15_000L;
    static final long TRAVERSABLE_LISTING_TTL_MS = 45_000L;
    static final long PACKAGE_ROOT_LISTING_TTL_MS = 120_000L;
    static final long STAT_TTL_MS = 10_000L;

    interface Clock {
        long nowMs();
    }

    static final class StatEntry {
        final boolean exists;
        final Boolean isDirectory;
        final long expiresAtMs;

        StatEntry(boolean exists, Boolean isDirectory, long expiresAtMs) {
            this.exists = exists;
            this.isDirectory = isDirectory;
            this.expiresAtMs = expiresAtMs;
        }
    }

    static final class FetchResult {
        final File[] files;
        final boolean traversableOnly;

        FetchResult(File[] files, boolean traversableOnly) {
            this.files = files;
            this.traversableOnly = traversableOnly;
        }
    }

    @FunctionalInterface
    interface ListingFetcher {
        FetchResult fetch();
    }

    private static final class DirEntry {
        final File[] files;
        final long expiresAtMs;

        DirEntry(File[] files, long expiresAtMs) {
            this.files = files;
            this.expiresAtMs = expiresAtMs;
        }
    }

    private static final class InFlight {
        final CountDownLatch latch = new CountDownLatch(1);
        volatile File[] result;
    }

    static final class Store {
        private static final int MAX_DIRS = 96;
        private static final int MAX_STATS = 512;

        private final Clock clock;
        private final AtomicLong mutationEpoch = new AtomicLong(0L);
        private final Map<String, DirEntry> dirCache = new LinkedHashMap<String, DirEntry>(64, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, DirEntry> eldest) {
                return size() > MAX_DIRS;
            }
        };
        private final Map<String, StatEntry> statCache = new LinkedHashMap<String, StatEntry>(128, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, StatEntry> eldest) {
                return size() > MAX_STATS;
            }
        };
        private final ConcurrentHashMap<String, InFlight> inFlight = new ConcurrentHashMap<>();

        Store(Clock clock) {
            this.clock = clock;
        }

        File[] getDirectory(String dirPath, boolean asShizukuFile) {
            String norm = normalizeKeyPath(dirPath);
            if (norm == null) return null;
            String key = dirKey(norm, asShizukuFile);
            long now = clock.nowMs();
            synchronized (this) {
                DirEntry entry = dirCache.get(key);
                if (entry == null) return null;
                if (now >= entry.expiresAtMs) {
                    dirCache.remove(key);
                    return null;
                }
                return entry.files.clone();
            }
        }

        void putDirectory(String dirPath, File[] files,
                          boolean asShizukuFile, boolean traversableOnly) {
            if (files == null) return;
            String norm = normalizeKeyPath(dirPath);
            if (norm == null) return;
            long now = clock.nowMs();
            long ttl = traversableOnly
                    ? TRAVERSABLE_LISTING_TTL_MS
                    : (isPackageRootDir(norm) ? PACKAGE_ROOT_LISTING_TTL_MS : DEFAULT_LISTING_TTL_MS);
            String key = dirKey(norm, asShizukuFile);
            File[] snapshot = files.clone();
            synchronized (this) {
                dirCache.put(key, new DirEntry(snapshot, now + ttl));
                long statExp = now + STAT_TTL_MS;
                statCache.put(norm, new StatEntry(true, true, statExp));
                for (File child : snapshot) {
                    if (child == null) continue;
                    String childNorm = normalizeKeyPath(child.getAbsolutePath());
                    if (childNorm != null) {
                        statCache.put(childNorm, new StatEntry(true, child.isDirectory(), statExp));
                    }
                }
            }
        }

        File[] getOrFetchDirectory(String dirPath, boolean asShizukuFile,
                                   ListingFetcher fetcher) {
            File[] cached = getDirectory(dirPath, asShizukuFile);
            if (cached != null) return cached;
            String norm = normalizeKeyPath(dirPath);
            if (norm == null) return null;

            String key = dirKey(norm, asShizukuFile);
            InFlight created = new InFlight();
            InFlight existing = inFlight.putIfAbsent(key, created);
            if (existing != null) {
                try {
                    existing.latch.await(15, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                File[] res = existing.result;
                if (res != null) return res.clone();
                return getDirectory(norm, asShizukuFile);
            }

            long epochBefore = mutationEpoch.get();
            try {
                FetchResult fetched = fetcher.fetch();
                File[] files = fetched != null ? fetched.files : null;
                if (files != null && mutationEpoch.get() == epochBefore) {
                    putDirectory(norm, files, asShizukuFile, fetched.traversableOnly);
                }
                created.result = files;
                return files != null ? files.clone() : null;
            } finally {
                created.latch.countDown();
                inFlight.remove(key, created);
            }
        }

        StatEntry getStatIfFresh(String path) {
            String norm = normalizeKeyPath(path);
            if (norm == null) return null;
            long now = clock.nowMs();
            synchronized (this) {
                StatEntry entry = statCache.get(norm);
                if (entry == null) return null;
                if (now >= entry.expiresAtMs) {
                    statCache.remove(norm);
                    return null;
                }
                return entry;
            }
        }

        void putStat(String path, boolean exists, Boolean isDirectory) {
            String norm = normalizeKeyPath(path);
            if (norm == null) return;
            long now = clock.nowMs();
            synchronized (this) {
                StatEntry prev = statCache.get(norm);
                Boolean resolvedDir = isDirectory != null ? isDirectory : (exists && prev != null ? prev.isDirectory : Boolean.FALSE);
                if (!exists) resolvedDir = Boolean.FALSE;
                statCache.put(norm, new StatEntry(exists, resolvedDir, now + STAT_TTL_MS));
            }
        }

        void invalidatePath(String path) {
            String norm = normalizeKeyPath(path);
            if (norm == null) return;
            mutationEpoch.incrementAndGet();
            String parent = parentOf(norm);
            synchronized (this) {
                removeDirKeys(norm);
                statCache.remove(norm);
                if (parent != null) {
                    removeDirKeys(parent);
                    statCache.remove(parent);
                }
            }
        }

        void invalidateTree(String path) {
            String norm = normalizeKeyPath(path);
            if (norm == null) return;
            mutationEpoch.incrementAndGet();
            String prefix = "/".equals(norm) ? "/" : norm + "/";
            String parent = parentOf(norm);
            synchronized (this) {
                removeMatchingDirs(norm, prefix, parent);
                removeMatchingStats(norm, prefix, parent);
            }
        }

        void clearAll() {
            mutationEpoch.incrementAndGet();
            synchronized (this) {
                dirCache.clear();
                statCache.clear();
            }
        }

        private void removeDirKeys(String norm) {
            dirCache.remove(dirKey(norm, true));
            dirCache.remove(dirKey(norm, false));
        }

        private void removeMatchingDirs(String norm, String prefix, String parent) {
            Iterator<Map.Entry<String, DirEntry>> it = dirCache.entrySet().iterator();
            while (it.hasNext()) {
                String key = it.next().getKey();
                String pathPart = key.length() > 2 ? key.substring(2) : key;
                if (pathPart.equals(norm) || pathPart.startsWith(prefix) || pathPart.equals(parent)) {
                    it.remove();
                }
            }
        }

        private void removeMatchingStats(String norm, String prefix, String parent) {
            Iterator<Map.Entry<String, StatEntry>> it = statCache.entrySet().iterator();
            while (it.hasNext()) {
                String pathPart = it.next().getKey();
                if (pathPart.equals(norm) || pathPart.startsWith(prefix) || pathPart.equals(parent)) {
                    it.remove();
                }
            }
        }

        private static String dirKey(String norm, boolean asShizukuFile) {
            return (asShizukuFile ? "S:" : "R:") + norm;
        }
    }

    private static final Store DEFAULT = new Store(System::currentTimeMillis);

    private ShizukuListingCache() {
    }

    static File[] getDirectory(String dirPath, boolean asShizukuFile) {
        return DEFAULT.getDirectory(dirPath, asShizukuFile);
    }

    static void putDirectory(String dirPath, File[] files,
                             boolean asShizukuFile, boolean traversableOnly) {
        DEFAULT.putDirectory(dirPath, files, asShizukuFile, traversableOnly);
    }

    static File[] getOrFetchDirectory(String dirPath, boolean asShizukuFile,
                                      ListingFetcher fetcher) {
        return DEFAULT.getOrFetchDirectory(dirPath, asShizukuFile, fetcher);
    }

    static StatEntry getStatIfFresh(String path) {
        return DEFAULT.getStatIfFresh(path);
    }

    static void putStat(String path, boolean exists, Boolean isDirectory) {
        DEFAULT.putStat(path, exists, isDirectory);
    }

    public static void invalidatePath(String path) {
        DEFAULT.invalidatePath(path);
    }

    public static void invalidateTree(String path) {
        DEFAULT.invalidateTree(path);
    }

    public static void clearAll() {
        DEFAULT.clearAll();
    }

    private static boolean isPackageRootDir(String norm) {
        if (norm == null) return false;
        return norm.equals("/sdcard/Android/data") || norm.equals("/sdcard/Android/obb")
                || norm.matches("^/storage/emulated/\\d+/Android/(?:data|obb)$");
    }

    private static String normalizeKeyPath(String path) {
        if (path == null || path.isEmpty()) return null;
        String norm = PathGuards.normalizePath(path);
        return norm.isEmpty() ? null : norm;
    }

    private static String parentOf(String norm) {
        if ("/".equals(norm)) return null;
        int last = norm.lastIndexOf('/');
        if (last <= 0) return "/";
        return norm.substring(0, last);
    }
}
