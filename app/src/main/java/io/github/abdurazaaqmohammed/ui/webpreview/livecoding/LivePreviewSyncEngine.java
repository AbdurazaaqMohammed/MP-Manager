package io.github.abdurazaaqmohammed.ui.webpreview.livecoding;

import android.os.Handler;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.abdurazaaqmohammed.domain.viewer.web.HtmlEntryPointResolver;
import io.github.abdurazaaqmohammed.ui.webpreview.engine.WebViewEngine;
import io.github.abdurazaaqmohammed.domain.viewer.web.ConsoleLogEntry;
import io.github.abdurazaaqmohammed.domain.viewer.web.JavaScriptConsole;
import io.github.abdurazaaqmohammed.domain.viewer.web.WorkspaceStateManager;
import io.github.abdurazaaqmohammed.domain.viewer.web.HtmlCursorMapper;
import io.github.abdurazaaqmohammed.ui.webpreview.tools.LiveReloadController;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Coordinates real-time preview synchronization between in-memory code buffers,
 * disk file monitoring, WebView rendering, and runtime JavaScript/resource error capture.
 */
public final class LivePreviewSyncEngine implements JavaScriptConsole.Listener {

    public static final class PreviewIssue {
        public final String message;
        public final String sourceRelPath;
        public final int lineNumber;

        public PreviewIssue(String message, String sourceRelPath, int lineNumber) {
            this.message = message;
            this.sourceRelPath = sourceRelPath;
            this.lineNumber = lineNumber;
        }
    }

    public interface SyncListener {
        void onSyncStatusChanged(String statusLabel, boolean hasPendingSync);
        void onPreviewIssueDetected(PreviewIssue issue);
        void onExternalDiskFileUpdated(String relPath, String diskText);
    }

    private final WorkspaceStateManager stateManager;
    private final WebViewEngine engine;
    private final PreviewElementHighlighter highlighter;
    private final JavaScriptConsole console;
    private final Handler mainHandler = AppExecutors.mainHandler();
    private final Map<String, String> lastRenderedHtmlByPath = new HashMap<>();
    private final Map<String, Long> internalSaveSuppressedUntilMs = new HashMap<>();

    private LiveReloadController diskMonitorController;
    private SyncListener syncListener;
    private Runnable pendingDebounceTask;
    private long lastReportedConsoleId = 0L;

    public LivePreviewSyncEngine(WorkspaceStateManager stateManager,
                                 WebViewEngine engine,
                                 PreviewElementHighlighter highlighter) {
        this.stateManager = stateManager;
        this.engine = engine;
        this.highlighter = highlighter;
        this.console = engine.getConsole();
        this.console.addListener(this);

        // Stream unsaved editor buffers into the WebView without clobbering disk files
        this.engine.setContentOverride(relPath -> {
            String clean = HtmlEntryPointResolver.normalizeRelativePath(relPath);
            WorkspaceStateManager.FileBufferState buf = stateManager.getBuffer(clean);
            if (buf == null) return null;
            return new ByteArrayInputStream(buf.content.getBytes(StandardCharsets.UTF_8));
        });
    }

    public void setSyncListener(SyncListener listener) {
        this.syncListener = listener;
    }

    public void startDiskMonitor(File diskRoot) {
        stopDiskMonitor();
        if (diskRoot == null || !diskRoot.isDirectory()) return;
        diskMonitorController = new LiveReloadController(engine, diskRoot);
        diskMonitorController.setStatusListener((monitoring, count, lastFile, lastMode) -> {
            if (lastFile != null && !lastFile.isEmpty()) {
                Long until = internalSaveSuppressedUntilMs.get(lastFile);
                if (until != null && System.currentTimeMillis() < until) {
                    return;
                }
                WorkspaceStateManager.FileBufferState buf = stateManager.getBuffer(lastFile);
                if (buf != null && !buf.dirty) {
                    String reloaded = readDiskText(diskRoot, lastFile);
                    if (reloaded != null && !reloaded.equals(buf.content)) {
                        stateManager.replaceCleanBufferFromDisk(lastFile, reloaded);
                        mainHandler.post(() -> {
                            if (syncListener != null) {
                                syncListener.onExternalDiskFileUpdated(lastFile, reloaded);
                            }
                        });
                    }
                }
            }
        });
        diskMonitorController.setAutoMonitorEnabled(stateManager.isLiveSyncEnabled());
        diskMonitorController.start();
    }

    public void stopDiskMonitor() {
        if (diskMonitorController != null) {
            diskMonitorController.stop();
            diskMonitorController = null;
        }
    }

    public void detachDiskMonitor() {
        stopDiskMonitor();
    }

    public void setLiveSyncEnabled(boolean enabled) {
        stateManager.setLiveSyncEnabled(enabled);
        if (diskMonitorController != null) {
            diskMonitorController.setAutoMonitorEnabled(enabled);
        }
        if (enabled) {
            WorkspaceStateManager.FileBufferState active = stateManager.getActiveBuffer();
            if (active != null && active.dirty) {
                scheduleLiveSync(active.relativePath);
            }
        }
    }

    public void snapshotInitialHtml(String relPath, String content) {
        if (relPath != null && content != null) {
            lastRenderedHtmlByPath.put(HtmlEntryPointResolver.normalizeRelativePath(relPath), content);
        }
    }

    public void onEditorContentChanged(String relPath) {
        if (!stateManager.isLiveSyncEnabled()) {
            if (syncListener != null) syncListener.onSyncStatusChanged(relPath, true);
            return;
        }
        scheduleLiveSync(relPath);
    }

    private void scheduleLiveSync(String rawRelPath) {
        String relPath = HtmlEntryPointResolver.normalizeRelativePath(rawRelPath);
        if (pendingDebounceTask != null) {
            mainHandler.removeCallbacks(pendingDebounceTask);
        }
        WorkspaceStateManager.LangType lang = WorkspaceStateManager.detectLanguage(relPath);
        long delayMs = (lang == WorkspaceStateManager.LangType.CSS) ? 180L : 260L;

        pendingDebounceTask = () -> applySyncNow(relPath);
        mainHandler.postDelayed(pendingDebounceTask, delayMs);
    }

    private void applySyncNow(String relPath) {
        pendingDebounceTask = null;
        WorkspaceStateManager.FileBufferState buf = stateManager.getBuffer(relPath);
        if (buf == null) return;
        WorkspaceStateManager.LangType lang = WorkspaceStateManager.detectLanguage(relPath);

        if (lang == WorkspaceStateManager.LangType.CSS) {
            engine.hotReloadStylesheets(relPath);
            if (syncListener != null) syncListener.onSyncStatusChanged(relPath, false);
            return;
        }

        if (lang == WorkspaceStateManager.LangType.HTML) {
            String prevHtml = lastRenderedHtmlByPath.get(relPath);
            String currentEntry = HtmlEntryPointResolver.normalizeRelativePath(engine.getCurrentRelativePath());
            if (prevHtml != null && relPath.equals(currentEntry)) {
                List<String> inlineStyleBodies =
                        HtmlCursorMapper.extractInlineStylesIfOnlyStyleContentChanged(prevHtml, buf.content);
                if (inlineStyleBodies != null) {
                    highlighter.applyInlineStyleBodies(inlineStyleBodies);
                    lastRenderedHtmlByPath.put(relPath, buf.content);
                    if (syncListener != null) syncListener.onSyncStatusChanged(relPath, false);
                    return;
                }
            }
            lastRenderedHtmlByPath.put(relPath, buf.content);
        }

        console.clear();
        lastReportedConsoleId = 0L;
        engine.reloadPreservingState();
        if (syncListener != null) syncListener.onSyncStatusChanged(relPath, false);
    }

    public void forceRefreshPreview() {
        if (pendingDebounceTask != null) {
            mainHandler.removeCallbacks(pendingDebounceTask);
            pendingDebounceTask = null;
        }
        WorkspaceStateManager.FileBufferState active = stateManager.getActiveBuffer();
        if (active != null && WorkspaceStateManager.detectLanguage(active.relativePath) == WorkspaceStateManager.LangType.HTML) {
            lastRenderedHtmlByPath.put(active.relativePath, active.content);
        }
        console.clear();
        lastReportedConsoleId = 0L;
        engine.reloadPreservingState();
    }

    public void saveBufferToDisk(String rawRelPath) throws IOException {
        String relPath = HtmlEntryPointResolver.normalizeRelativePath(rawRelPath);
        WorkspaceStateManager.FileBufferState buf = stateManager.getBuffer(relPath);
        if (buf == null) return;
        File root = stateManager.getDiskRoot();
        if (root == null || stateManager.isReadOnlyProject()) {
            throw new IOException("Read-only workspace");
        }
        File target = resolveCanonicalChild(root, relPath);
        File parent = target.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IOException("Could not create parent folder");
        }
        internalSaveSuppressedUntilMs.put(relPath, System.currentTimeMillis() + 1500L);
        try (FileOutputStream fos = new FileOutputStream(target, false)) {
            fos.write(buf.content.getBytes(StandardCharsets.UTF_8));
            fos.flush();
        }
        stateManager.markSaved(relPath, buf.content);
    }

    public int saveAllDirtyBuffers() throws IOException {
        int count = 0;
        for (WorkspaceStateManager.FileBufferState b : stateManager.getDirtyBuffers()) {
            saveBufferToDisk(b.relativePath);
            count++;
        }
        return count;
    }

    public void createNewProjectFile(String rawRelPath, String initialContent) throws IOException {
        String relPath = HtmlEntryPointResolver.normalizeRelativePath(rawRelPath);
        if (relPath.isEmpty() || relPath.contains("..") || relPath.endsWith("/")) {
            throw new IOException("Invalid relative file path");
        }
        File root = stateManager.getDiskRoot();
        if (root == null || stateManager.isReadOnlyProject()) {
            throw new IOException("Read-only workspace");
        }
        File target = resolveCanonicalChild(root, relPath);
        if (target.exists()) {
            throw new IOException("File already exists");
        }
        File parent = target.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IOException("Unable to create folder");
        }
        String text = initialContent != null ? initialContent : "";
        internalSaveSuppressedUntilMs.put(relPath, System.currentTimeMillis() + 1500L);
        try (FileOutputStream fos = new FileOutputStream(target, false)) {
            fos.write(text.getBytes(StandardCharsets.UTF_8));
            fos.flush();
        }
    }

    public static File resolveCanonicalChild(File root, String relPath) throws IOException {
        File canonicalRoot = root.getCanonicalFile();
        File candidate = new File(canonicalRoot, relPath).getCanonicalFile();
        String rootStr = canonicalRoot.getPath();
        String candStr = candidate.getPath();
        if (!candStr.equals(rootStr) && !candStr.startsWith(rootStr + File.separator)) {
            throw new IOException("Path outside project boundary");
        }
        return candidate;
    }

    public static String readDiskText(File root, String relPath) {
        if (root == null || relPath == null) return null;
        try {
            File target = resolveCanonicalChild(root, relPath);
            if (!target.isFile()) return null;
            return readStreamUtf8(new java.io.FileInputStream(target));
        } catch (Exception ignored) {
            return null;
        }
    }

    public static String readStreamUtf8(InputStream in) throws IOException {
        if (in == null) return "";
        try (InputStream stream = in) {
            byte[] buf = new byte[8192];
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            int n;
            while ((n = stream.read(buf)) != -1) {
                bos.write(buf, 0, n);
            }
            return bos.toString(StandardCharsets.UTF_8.name());
        }
    }

    @Override
    public void onConsoleChanged() {
        List<ConsoleLogEntry> snapshot = console.snapshot();
        ConsoleLogEntry latestIssue = null;
        for (int i = snapshot.size() - 1; i >= 0; i--) {
            ConsoleLogEntry e = snapshot.get(i);
            if (e.id <= lastReportedConsoleId) break;
            if (e.level == ConsoleLogEntry.LogLevel.ERROR || e.level == ConsoleLogEntry.LogLevel.NETWORK) {
                latestIssue = e;
                break;
            }
        }
        if (latestIssue == null) return;
        lastReportedConsoleId = latestIssue.id;
        final ConsoleLogEntry captured = latestIssue;
        String src = captured.sourceUrl == null ? "" : HtmlEntryPointResolver.normalizeRelativePath(captured.sourceUrl);
        String msg = captured.message == null ? "" : captured.message;
        if (captured.lineNumber > 0) {
            msg = msg + String.format(Locale.US, " (Ln %d)", captured.lineNumber);
        }
        final PreviewIssue issue = new PreviewIssue(msg, src, captured.lineNumber);
        mainHandler.post(() -> {
            if (syncListener != null) {
                syncListener.onPreviewIssueDetected(issue);
            }
        });
    }

    public void destroy() {
        if (pendingDebounceTask != null) {
            mainHandler.removeCallbacks(pendingDebounceTask);
            pendingDebounceTask = null;
        }
        stopDiskMonitor();
        console.removeListener(this);
        engine.setContentOverride(null);
    }
}
