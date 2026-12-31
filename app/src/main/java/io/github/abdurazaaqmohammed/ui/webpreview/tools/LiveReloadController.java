package io.github.abdurazaaqmohammed.ui.webpreview.tools;

import java.io.File;

import io.github.abdurazaaqmohammed.feature.webpreview.tools.ProjectFileMonitor;
import io.github.abdurazaaqmohammed.ui.webpreview.engine.WebViewEngine;

/**
 * Coordinates ProjectFileMonitor with WebViewEngine: performs zero-reload CSS hot swaps
 * when stylesheets change and scroll-state-preserving reloads when HTML/JS changes.
 */
public final class LiveReloadController implements ProjectFileMonitor.Listener {

    public enum ReloadMode {
        CSS_HOT_SWAP,
        FULL_STATE_PRESERVED
    }

    public interface StatusListener {
        void onLiveReloadStateChanged(boolean monitoring, int reloadCount, String lastFile, ReloadMode lastMode);
    }

    private final WebViewEngine engine;
    private final ProjectFileMonitor monitor;
    private StatusListener statusListener;

    private boolean autoMonitorEnabled = true;
    private int reloadCount = 0;
    private String lastChangedFile = "";
    private ReloadMode lastMode = null;

    public LiveReloadController(WebViewEngine engine, File watchRoot) {
        this.engine = engine;
        this.monitor = watchRoot != null ? new ProjectFileMonitor(watchRoot, this) : null;
    }

    public void setStatusListener(StatusListener listener) {
        this.statusListener = listener;
        emitState();
    }

    public void start() {
        if (autoMonitorEnabled && monitor != null) {
            monitor.start();
        }
        emitState();
    }

    public void stop() {
        if (monitor != null) {
            monitor.stop();
        }
        emitState();
    }

    public void setAutoMonitorEnabled(boolean enabled) {
        this.autoMonitorEnabled = enabled;
        if (monitor != null) {
            if (enabled) monitor.start();
            else monitor.stop();
        }
        emitState();
    }

    public boolean isAutoMonitorEnabled() {
        return autoMonitorEnabled;
    }

    public void triggerManualReload() {
        reloadCount++;
        lastMode = ReloadMode.FULL_STATE_PRESERVED;
        engine.reloadPreservingState();
        emitState();
    }

    @Override
    public void onProjectFileChanged(String relativePath, ProjectFileMonitor.ChangeKind kind) {
        if (!autoMonitorEnabled) return;
        reloadCount++;
        lastChangedFile = relativePath;
        if (kind == ProjectFileMonitor.ChangeKind.CSS) {
            lastMode = ReloadMode.CSS_HOT_SWAP;
            engine.hotReloadStylesheets(relativePath);
        } else {
            lastMode = ReloadMode.FULL_STATE_PRESERVED;
            engine.reloadPreservingState();
        }
        emitState();
    }

    private void emitState() {
        if (statusListener != null) {
            boolean active = autoMonitorEnabled && monitor != null && monitor.isRunning();
            statusListener.onLiveReloadStateChanged(active, reloadCount, lastChangedFile, lastMode);
        }
    }
}
