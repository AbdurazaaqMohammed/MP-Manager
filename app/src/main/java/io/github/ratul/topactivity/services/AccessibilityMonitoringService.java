/*
 *   Copyright (C) 2022 Ratul Hasan
 *
 *   This program is free software: you can redistribute it and/or modify
 *   it under the terms of the GNU General Public License as published by
 *   the Free Software Foundation, either version 3 of the License, or
 *   (at your option) any later version.
 *
 *   This program is distributed in the hope that it will be useful,
 *   but WITHOUT ANY WARRANTY; without even the implied warranty of
 *   MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *   GNU General Public License for more details.
 *
 *   You should have received a copy of the GNU General Public License
 *   along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package io.github.ratul.topactivity.services;

import android.accessibilityservice.AccessibilityService;
import android.annotation.SuppressLint;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Build;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.LruCache;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.List;

import io.github.ratul.topactivity.analysis.AndroidUiCapture;
import io.github.ratul.topactivity.analysis.UiEventLog;
import io.github.ratul.topactivity.analysis.UiSnapshot;
import io.github.ratul.topactivity.extensions.GenericExtensions;
import io.github.ratul.topactivity.repository.DataRepository;

@SuppressLint("AccessibilityPolicy")
public class AccessibilityMonitoringService extends AccessibilityService {

    private static final String TAG = "UiAnalysis";
    private static AccessibilityMonitoringService instance;

    /**
     * Monotonic counter bumped on every window state/content change. The
     * layout-inspector overlay polls this (a plain field read) and only
     * re-walks the accessibility tree when it actually changed, instead of
     * re-traversing the whole tree (one Binder call per node property) on
     * every poll tick.
     */
    private volatile long contentVersion;
    private final UiEventLog announcementLog = new UiEventLog(UiEventLog.DEFAULT_CAPACITY);

    public long getContentVersion() {
        return contentVersion;
    }

    public UiEventLog getAnnouncementLog() {
        return announcementLog;
    }

    /**
     * Capture the active window into an immutable UI snapshot.
     * Call this method from a worker thread.
     */
    public UiSnapshot captureUiSnapshot() {
        long captureVersion = contentVersion;
        AccessibilityNodeInfo root = getCaptureRoot();
        if (root == null) {
            Log.w(TAG, "Capture skipped: no inspectable window root");
            return null;
        }
        try {
            DisplayMetrics metrics = getResources().getDisplayMetrics();
            int width = metrics.widthPixels;
            int height = metrics.heightPixels;
            float density = metrics.density;
            int orientation = getResources().getConfiguration().orientation;
            WindowManager windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
            if (windowManager != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Rect bounds = windowManager.getCurrentWindowMetrics().getBounds();
                    width = bounds.width();
                    height = bounds.height();
                } else {
                    DisplayMetrics real = new DisplayMetrics();
                    windowManager.getDefaultDisplay().getRealMetrics(real);
                    width = real.widthPixels;
                    height = real.heightPixels;
                    if (real.density > 0f) density = real.density;
                }
            }
            UiSnapshot snapshot = AndroidUiCapture.capture(root, width, height, density,
                    orientation, captureVersion);
            if (snapshot == null) {
                Log.w(TAG, "Capture failed: accessibility tree walk returned no snapshot");
            }
            return snapshot;
        } catch (RuntimeException e) {
            Log.w(TAG, "Capture failed", e);
            return null;
        } finally {
            recycleNode(root);
        }
    }

    private boolean isOwnPackage(CharSequence packageName) {
        return packageName != null && getPackageName().contentEquals(packageName);
    }

    private boolean isOwnOverlayRoot(AccessibilityNodeInfo root) {
        if (root == null || !isOwnPackage(root.getPackageName())) return false;
        int windowId = root.getWindowId();
        try {
            List<AccessibilityWindowInfo> windows = getWindows();
            if (windows != null) {
                for (AccessibilityWindowInfo window : windows) {
                    if (window.getId() != windowId) continue;
                    // Our own activity window is a valid inspection target.
                    // Overlay and dialog windows are not.
                    return window.getType() != AccessibilityWindowInfo.TYPE_APPLICATION;
                }
            }
        } catch (RuntimeException ignored) {
        }
        return true;
    }

    private AccessibilityNodeInfo getCaptureRoot() {
        AccessibilityNodeInfo active = null;
        try {
            active = getRootInActiveWindow();
        } catch (RuntimeException ignored) {
        }
        if (active != null && !isOwnOverlayRoot(active)) {
            return active;
        }
        int excludeWindowId = active == null ? -1 : active.getWindowId();
        AccessibilityNodeInfo target = findTargetApplicationRoot(excludeWindowId);
        recycleNode(active);
        return target;
    }

    private AccessibilityNodeInfo findTargetApplicationRoot(int excludeWindowId) {
        AccessibilityNodeInfo firstRoot = null;
        try {
            List<AccessibilityWindowInfo> windows = getWindows();
            if (windows == null) return null;
            for (AccessibilityWindowInfo window : windows) {
                if (window.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
                if (window.getId() == excludeWindowId) continue;
                AccessibilityNodeInfo root = null;
                try {
                    root = window.getRoot();
                } catch (RuntimeException e) {
                    Log.w(TAG, "Capture root: getRoot failed for window " + window.getId(), e);
                }
                if (root == null) {
                    Log.w(TAG, "Capture root: application window " + window.getId()
                            + " has no accessible root");
                    continue;
                }
                if (window.isActive() || window.isFocused()) {
                    recycleNode(firstRoot);
                    return root;
                }
                if (firstRoot == null) firstRoot = root;
                else recycleNode(root);
            }
            if (firstRoot == null) {
                Log.w(TAG, "Capture root: no accessible application window (excluded="
                        + excludeWindowId + ")");
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Capture root: window search failed", e);
        }
        return firstRoot;
    }

    private static void recycleNode(AccessibilityNodeInfo node) {
        if (node == null) return;
        try {
            node.recycle();
        } catch (RuntimeException ignored) {
        }
    }

    private final LruCache<String, Boolean> activityCache = new LruCache<>(500);

    public static AccessibilityMonitoringService getInstance() {
        return instance;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        int eventType = event.getEventType();
        if (eventType == AccessibilityEvent.TYPE_ANNOUNCEMENT) {
            recordAnnouncement(event);
        }
        if ((eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                || eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED)
                && !isOwnPackage(event.getPackageName())) {
            contentVersion++;
        }
        if (!DataRepository.getInstance().getAppState().isRunning()) return;

        if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            handleWindowStateChange(event);
        }
    }

    private void recordAnnouncement(AccessibilityEvent event) {
        CharSequence pkgSeq = event.getPackageName();
        String pkg = pkgSeq == null ? "" : pkgSeq.toString();
        if (getPackageName().contentEquals(pkg)) return;
        StringBuilder text = new StringBuilder();
        List<CharSequence> parts = event.getText();
        if (parts != null) {
            for (CharSequence part : parts) {
                if (part == null) continue;
                if (text.length() > 0) text.append(' ');
                text.append(part);
            }
        }
        if (text.length() == 0) {
            CharSequence desc = event.getContentDescription();
            if (desc != null) text.append(desc);
        }
        CharSequence clsSeq = event.getClassName();
        announcementLog.addAnnouncement(System.currentTimeMillis(), pkg,
                clsSeq == null ? "" : clsSeq.toString(), text);
    }

    private void handleWindowStateChange(AccessibilityEvent event) {
        CharSequence pkgSeq = event.getPackageName();
        CharSequence clsSeq = event.getClassName();
        if (pkgSeq == null || clsSeq == null) return;

        String pkg = pkgSeq.toString();
        String cls = clsSeq.toString();
        String cacheKey = pkg + "/" + cls;

        Boolean isCachedActivity = activityCache.get(cacheKey);
        if (isCachedActivity != null) {
            if (isCachedActivity) DataRepository.getInstance().updateData(pkg, cls);
            return;
        }

        boolean isActivity = GenericExtensions.isActivity(getPackageManager(), pkg, cls);
        activityCache.put(cacheKey, isActivity);

        if (isActivity) DataRepository.getInstance().updateData(pkg, cls);
    }

    private void dismissOverlaySession() {
        DataRepository.getInstance().updateStatus(false);
    }

    @Override
    public void onInterrupt() {
        dismissOverlaySession();
    }

    @Override
    public void onServiceConnected() {
        instance = this;
        super.onServiceConnected();
    }

    @Override
    public void onRebind(Intent intent) {
        instance = this;
        super.onRebind(intent);
    }

    @Override
    public boolean onUnbind(Intent intent) {
        dismissOverlaySession();
        instance = null;
        return true;
    }

    @Override
    public void onDestroy() {
        dismissOverlaySession();
        announcementLog.clear();
        instance = null;
        super.onDestroy();
    }

}
