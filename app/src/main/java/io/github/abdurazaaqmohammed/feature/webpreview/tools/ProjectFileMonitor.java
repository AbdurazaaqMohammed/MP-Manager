package io.github.abdurazaaqmohammed.feature.webpreview.tools;

import android.os.Build;
import android.os.FileObserver;
import android.os.Handler;

import java.io.File;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import io.github.abdurazaaqmohammed.feature.webpreview.detector.HtmlEntryPointResolver;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Monitors a web project directory for HTML, CSS, JS, and asset modifications
 * using FileObserver for top-level events plus lightweight debounced mtime polling
 * for nested subdirectories.
 */
public final class ProjectFileMonitor {

    public enum ChangeKind {
        CSS,
        HTML,
        JS,
        ASSET
    }

    public interface Listener {
        void onProjectFileChanged(String relativePath, ChangeKind kind);
    }

    private static final long POLL_INTERVAL_MS = 1200L;
    private static final long DEBOUNCE_MS = 300L;
    private static final int MAX_WATCHED_FILES = 1200;

    private final File rootDir;
    private final Listener listener;
    private final Handler mainHandler = AppExecutors.mainHandler();
    private final Map<String, Long> snapshotMtimes = new HashMap<>();

    private FileObserver rootObserver;
    private ScheduledExecutorService poller;
    private volatile boolean running;

    private String pendingRelPath;
    private ChangeKind pendingKind;
    private final Runnable dispatchPending = this::dispatchPendingChange;

    private void dispatchPendingChange() {
        String rel = pendingRelPath;
        ChangeKind kind = pendingKind;
        pendingRelPath = null;
        pendingKind = null;
        if (running && rel != null && kind != null && listener != null) {
            listener.onProjectFileChanged(rel, kind);
        }
    }

    public ProjectFileMonitor(File rootDir, Listener listener) {
        this.rootDir = rootDir;
        this.listener = listener;
    }

    public synchronized void start() {
        if (running || rootDir == null || !rootDir.isDirectory()) return;
        running = true;
        synchronized (snapshotMtimes) {
            snapshotMtimes.clear();
            scanMtimes(rootDir, "", 0, snapshotMtimes);
        }
        startObserver();
        // shortcut: fixed-delay scheduling needs a scheduled pool; AppExecutors
        // has none. Upgrade when AppExecutors adds a scheduled executor.
        poller = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "wp-file-monitor");
            t.setPriority(Thread.MIN_PRIORITY + 1);
            return t;
        });
        poller.scheduleWithFixedDelay(this::pollOnce, POLL_INTERVAL_MS, POLL_INTERVAL_MS, TimeUnit.MILLISECONDS);
    }

    public synchronized void stop() {
        running = false;
        mainHandler.removeCallbacks(dispatchPending);
        if (rootObserver != null) {
            try {
                rootObserver.stopWatching();
            } catch (Exception ignored) {
            }
            rootObserver = null;
        }
        if (poller != null) {
            poller.shutdownNow();
            poller = null;
        }
    }

    public boolean isRunning() {
        return running;
    }

    @SuppressWarnings("deprecation")
    private void startObserver() {
        int mask = FileObserver.CLOSE_WRITE | FileObserver.MODIFY | FileObserver.CREATE | FileObserver.DELETE | FileObserver.MOVED_TO;
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                rootObserver = new FileObserver(rootDir, mask) {
                    @Override
                    public void onEvent(int event, String path) {
                        handleObserverEvent(path);
                    }
                };
            } else {
                rootObserver = new FileObserver(rootDir.getAbsolutePath(), mask) {
                    @Override
                    public void onEvent(int event, String path) {
                        handleObserverEvent(path);
                    }
                };
            }
            rootObserver.startWatching();
        } catch (Exception ignored) {
            rootObserver = null;
        }
    }

    private void handleObserverEvent(String path) {
        if (!running || path == null || path.startsWith(".")) return;
        ChangeKind kind = classifyFile(path);
        if (kind == null) return;
        File f = new File(rootDir, path);
        if (f.isFile()) {
            synchronized (snapshotMtimes) {
                snapshotMtimes.put(path, f.lastModified() ^ (f.length() << 12));
            }
        }
        scheduleEvent(path, kind);
    }

    private void pollOnce() {
        if (!running) return;
        Map<String, Long> fresh = new HashMap<>();
        scanMtimes(rootDir, "", 0, fresh);

        String changedRel = null;
        ChangeKind changedKind = null;
        synchronized (snapshotMtimes) {
            for (Map.Entry<String, Long> e : fresh.entrySet()) {
                Long prev = snapshotMtimes.get(e.getKey());
                if (prev == null || !prev.equals(e.getValue())) {
                    ChangeKind k = classifyFile(e.getKey());
                    if (k != null) {
                        changedRel = e.getKey();
                        changedKind = k;
                        break;
                    }
                }
            }
            if (changedRel == null) {
                for (String oldKey : snapshotMtimes.keySet()) {
                    if (!fresh.containsKey(oldKey)) {
                        ChangeKind k = classifyFile(oldKey);
                        if (k != null) {
                            changedRel = oldKey;
                            changedKind = k;
                            break;
                        }
                    }
                }
            }
            snapshotMtimes.clear();
            snapshotMtimes.putAll(fresh);
        }
        if (changedRel != null) {
            scheduleEvent(changedRel, changedKind);
        }
    }

    private void scheduleEvent(String relPath, ChangeKind kind) {
        mainHandler.post(() -> {
            // Escalate pending kind if HTML/JS arrives during debounce alongside CSS
            if (pendingKind == null || pendingKind == ChangeKind.CSS) {
                pendingKind = kind;
                pendingRelPath = relPath;
            }
            mainHandler.removeCallbacks(dispatchPending);
            mainHandler.postDelayed(dispatchPending, DEBOUNCE_MS);
        });
    }

    private static void scanMtimes(File dir, String prefix, int depth, Map<String, Long> out) {
        if (depth > 5 || out.size() >= MAX_WATCHED_FILES) return;
        File[] children = dir.listFiles();
        if (children == null) return;
        for (File c : children) {
            if (out.size() >= MAX_WATCHED_FILES) break;
            String name = c.getName();
            if (name.startsWith(".")) continue;
            String rel = prefix.isEmpty() ? name : prefix + "/" + name;
            if (c.isDirectory()) {
                if ("node_modules".equals(name)) continue;
                scanMtimes(c, rel, depth + 1, out);
            } else if (classifyFile(rel) != null) {
                out.put(rel, c.lastModified() ^ (c.length() << 12));
            }
        }
    }

    public static ChangeKind classifyFile(String path) {
        String ext = HtmlEntryPointResolver.extensionOf(path).toLowerCase(Locale.ROOT);
        if ("css".equals(ext)) return ChangeKind.CSS;
        if ("html".equals(ext) || "htm".equals(ext)) return ChangeKind.HTML;
        if ("js".equals(ext) || "mjs".equals(ext)) return ChangeKind.JS;
        if ("svg".equals(ext) || "png".equals(ext) || "jpg".equals(ext)
                || "jpeg".equals(ext) || "webp".equals(ext) || "json".equals(ext)
                || "woff".equals(ext) || "woff2".equals(ext) || "ttf".equals(ext)) {
            return ChangeKind.ASSET;
        }
        return null;
    }
}
