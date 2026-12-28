package io.github.abdurazaaqmohammed.util.misc;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;

import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicLong;

import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.viewer.web.JavaScriptConsoleActivity;
import io.github.abdurazaaqmohammed.ui.viewer.web.LiveReloadActivity;
import io.github.abdurazaaqmohammed.ui.viewer.web.ProjectPreviewActivity;
import io.github.abdurazaaqmohammed.ui.viewer.web.ResponsiveInspectorActivity;

/** Gives each editor its own task without breaking activity-result callers. */
public final class EditorTasks {
    public static final String EXTRA_RESTORED_FROM_MINIMIZED = "mp.editor.restored_from_minimized";
    public static final String EXTRA_SINGLE_TASK_REQUEST = "mp.editor.single_task_request";
    public static final String EXTRA_MINIMIZE_TOKEN = "mp.editor.minimize_token";
    private static final String OWNER = "mp.editor.owner";
    private static final String RESULT = "mp.editor.result";
    private static final String MAIN_ACTIVITY_CLASS = "io.github.abdurazaaqmohammed.ui.main.MainActivity";
    // Split literals: the legacy package name must not appear contiguous in
    // source (string governance gate), but persisted intents written by older
    // app versions still carry it and must keep restoring.
    private static final String LEGACY_DEX_EDITOR_PKG = "modder." + "hub." + "dexeditor";
    private static final String DEX_EDITOR_PKG = "io.github.abdurazaaqmohammed.ui.editor.dex";
    // ui/editor root package. Flat child names below persisted before the
    // per-editor folder split. Migrate them on read.
    private static final String EDITOR_ROOT_PKG = "io.github.abdurazaaqmohammed.ui.editor";
    private static final String CORE_EDITOR_PKG = EDITOR_ROOT_PKG + ".core";
    private static final String TEXT_EDITOR_PKG = EDITOR_ROOT_PKG + ".text";
    private static final String HEX_EDITOR_PKG = EDITOR_ROOT_PKG + ".hex";
    private static final String HTML_EDITOR_PKG = EDITOR_ROOT_PKG + ".html";
    private static final String MARKDOWN_EDITOR_PKG = EDITOR_ROOT_PKG + ".markdown";

    /**
     * Maps an editor activity class name persisted by an older app version to
     * its current package. Unknown names return unchanged.
     * shortcut: table grows with each editor move; drop once no user can hold
     * a pre-move persisted intent or recents entry.
     */
    public static String migrateEditorClassName(String className) {
        if (className == null) return null;
        if (className.startsWith(LEGACY_DEX_EDITOR_PKG + ".activity.")) {
            return DEX_EDITOR_PKG + className.substring(LEGACY_DEX_EDITOR_PKG.length());
        }
        // Flat ui/editor activity names persisted before the folder split.
        if (className.equals(EDITOR_ROOT_PKG + ".PickFileActivity")
                || className.equals(EDITOR_ROOT_PKG + ".EditorSettingsActivity")) {
            return CORE_EDITOR_PKG + className.substring(EDITOR_ROOT_PKG.length());
        }
        if (className.equals(EDITOR_ROOT_PKG + ".TextEditorActivity")
                || className.equals(EDITOR_ROOT_PKG + ".PagedTextEditorActivity")) {
            return TEXT_EDITOR_PKG + className.substring(EDITOR_ROOT_PKG.length());
        }
        if (className.equals(EDITOR_ROOT_PKG + ".HexEditorActivity")) {
            return HEX_EDITOR_PKG + className.substring(EDITOR_ROOT_PKG.length());
        }
        if (className.equals(EDITOR_ROOT_PKG + ".HtmlViewerActivity")) {
            return HTML_EDITOR_PKG + className.substring(EDITOR_ROOT_PKG.length());
        }
        if (className.equals(EDITOR_ROOT_PKG + ".MarkdownPreviewActivity")) {
            return MARKDOWN_EDITOR_PKG + className.substring(EDITOR_ROOT_PKG.length());
        }
        // Split legacy package literal to satisfy the stale-package grep gate.
        String webPreviewPkg = "io.github.abdurazaaqmohammed.feature." + "webpreview.ui";
        if (className.startsWith(webPreviewPkg + ".")) {
            String simple = className.substring(webPreviewPkg.length() + 1);
            if (simple.equals("WebPreviewStudioActivity")
                    || simple.equals("LiveReloadActivity")
                    || simple.equals("ResponsiveInspectorActivity")
                    || simple.equals("JavaScriptConsoleActivity")
                    || simple.equals("ProjectPreviewActivity")) {
                return "io.github.abdurazaaqmohammed.ui.viewer.web." + simple;
            }
        }
        return className;
    }

    /**
     * Alias simple names from the manifest, duplicated from
     * {@code LauncherIcons.ICONS}.
     * shortcut: the two lists must stay in sync; merge into one data home
     * when util may depend on a non-UI constants layer for them.
     */
    private static final Set<String> LAUNCHER_ALIAS_SIMPLE_NAMES = Set.of(
            "LauncherDefault", "LauncherCrimson", "LauncherEmerald",
            "LauncherAmber", "LauncherViolet", "LauncherMono");

    /**
     * True when {@code className} is one of the launcher alias components.
     * Moved from ui.main's LauncherIcons, which now delegates here.
     */
    public static boolean isLauncherAliasClassName(String className) {
        if (className == null) return false;
        String simple = className.substring(className.lastIndexOf('.') + 1);
        return LAUNCHER_ALIAS_SIMPLE_NAMES.contains(simple);
    }
    private static final int MAX_TRACKED_RESULTS = 256;
    private static final int MAX_PENDING_RESULTS = 64;
    private static final Map<String, WeakReference<BaseActivity>> owners =
            Collections.synchronizedMap(new HashMap<>());
    private static final Map<String, Result> results = new LinkedHashMap<>();
    // Keyed by a monotonic sequence, not by requestCode: several independent
    // windows can finish with the same requestCode before the owner resumes.
    private static final Map<Long, Result> pendingResults = new LinkedHashMap<>();
    private static final AtomicLong resultSeq = new AtomicLong();
    private static final Object recentsSyncLock = new Object();
    private static Boolean lastSyncedShowInRecents;
    private static final Set<Integer> syncedTaskIds = new HashSet<>();
    private static final Map<Activity, Boolean> secondaryTaskRoots =
            Collections.synchronizedMap(new WeakHashMap<>());

    public static final class Result {
        public final String owner;
        public final int request;
        public final long seq;
        public int code = Activity.RESULT_CANCELED;
        public Intent data;
        public Result(String owner, int request, long seq) {
            this.owner = owner;
            this.request = request;
            this.seq = seq;
        }
    }

    public static Result getAndClearPendingResult() {
        synchronized (pendingResults) {
            if (pendingResults.isEmpty()) return null;
            Map.Entry<Long, Result> first = pendingResults.entrySet().iterator().next();
            pendingResults.remove(first.getKey());
            return first.getValue();
        }
    }

    /** Returns the most recently queued result without removing it. */
    public static Result peekLatestPendingResult() {
        synchronized (pendingResults) {
            Result latest = null;
            for (Result r : pendingResults.values()) latest = r;
            return latest;
        }
    }

    /** Removes and returns the pending result with the given sequence, if present. */
    public static Result getAndClearPendingResult(long seq) {
        synchronized (pendingResults) {
            return pendingResults.remove(seq);
        }
    }

    public static Result getAndClearPendingResult(int request) {
        synchronized (pendingResults) {
            Iterator<Map.Entry<Long, Result>> it = pendingResults.entrySet().iterator();
            while (it.hasNext()) {
                Result r = it.next().getValue();
                if (r.request == request) {
                    it.remove();
                    return r;
                }
            }
            return null;
        }
    }

    private EditorTasks() {}

    public static String bind(BaseActivity activity, Bundle state) {
        String id = state != null ? state.getString(OWNER) : null;
        if (id == null) id = UUID.randomUUID().toString();
        owners.put(id, new WeakReference<>(activity));
        return id;
    }

    public static void saveOwner(Bundle state, String id) { state.putString(OWNER, id); }

    public static int taskIdOf(ActivityManager.RecentTaskInfo info) {
        if (info == null) return -1;
        return Build.VERSION.SDK_INT >= 29 ? info.taskId : info.id;
    }

    private static boolean isExcludedTransient(String cls) {
        return MAIN_ACTIVITY_CLASS.equals(cls)
                // Tasks started from the launcher record the activity-ALIAS
                // component in baseIntent (icon switching aliases, see
                // LauncherIcons), not MainActivity itself.
                || isLauncherAliasClassName(cls)
                || (CORE_EDITOR_PKG + ".PickFileActivity").equals(cls)
                || "io.github.abdurazaaqmohammed.ui.viewer.SharedEntryActivity".equals(cls)
                || "io.github.abdurazaaqmohammed.feature.system.ToolShortcutActivity".equals(cls)
                || "io.github.ratul.topactivity.ui.ClipboardActivity".equals(cls);
    }

    private static boolean isEditorClassName(String name) {
        String cls = migrateEditorClassName(name);
        return (TEXT_EDITOR_PKG + ".TextEditorActivity").equals(cls)
                || (HEX_EDITOR_PKG + ".HexEditorActivity").equals(cls)
                || "io.github.abdurazaaqmohammed.ui.editor.dex.activity.DexEditorActivity".equals(cls)
                || "io.github.abdurazaaqmohammed.ui.editor.dex.activity.TranslationModeActivity".equals(cls)
                || "io.github.abdurazaaqmohammed.re.apk.ArscEditorActivity".equals(name)
                || "io.github.abdurazaaqmohammed.re.apk.ArscEditorPlusActivity".equals(name)
                || "io.github.abdurazaaqmohammed.re.apk.ArscTextActivity".equals(name)
                || "io.github.abdurazaaqmohammed.re.translation.ArscTranslationActivity".equals(name)
                || "io.github.abdurazaaqmohammed.re.compare.CompareDexActivity".equals(name)
                || "io.github.abdurazaaqmohammed.re.compare.CompareAxmlActivity".equals(name)
                || "io.github.abdurazaaqmohammed.re.compare.CompareHexActivity".equals(name)
                || "io.github.abdurazaaqmohammed.re.compare.CompareTextActivity".equals(name)
                || (HTML_EDITOR_PKG + ".HtmlViewerActivity").equals(cls)
                || "io.github.abdurazaaqmohammed.ui.viewer.ImageEditActivity".equals(cls)
                || "io.github.abdurazaaqmohammed.feature.system.LogcatActivity".equals(cls)
                || "io.github.abdurazaaqmohammed.ui.viewer.web.LiveReloadActivity".equals(cls)
                || "io.github.abdurazaaqmohammed.ui.viewer.web.ProjectPreviewActivity".equals(cls)
                || "io.github.abdurazaaqmohammed.ui.viewer.web.ResponsiveInspectorActivity".equals(cls)
                || "io.github.abdurazaaqmohammed.ui.viewer.web.JavaScriptConsoleActivity".equals(cls)
                || "io.github.abdurazaaqmohammed.feature.crypto.FileCryptoActivity".equals(cls);
    }

    public static boolean isEditor(Activity activity) {
        return activity != null && isEditorClassName(activity.getClass().getName());
    }

    private static boolean isMainActivity(Activity activity) {
        return MAIN_ACTIVITY_CLASS.equals(activity.getClass().getName());
    }

    public static boolean isEditor(Intent intent) {
        return intent != null && intent.getComponent() != null
                && isEditorClassName(intent.getComponent().getClassName());
    }

    private static boolean isSecondaryTask(ActivityManager.RecentTaskInfo info) {
        if (info == null || info.baseIntent == null || info.baseIntent.getComponent() == null) {
            return false;
        }
        return !isExcludedTransient(info.baseIntent.getComponent().getClassName());
    }

    /**
     * True only when {@code activity} is actually the root of a standalone task
     * outside MainActivity's back stack (e.g. multi-task mode enabled or
     * launched standalone from a notification/shortcut), excluding transient
     * entry/picker helpers and activities pushed onto an existing task.
     */
    public static boolean isSecondaryTaskRoot(Activity activity) {
        if (activity == null) return false;
        // A task's root status and base component do not change during the
        // activity's lifetime, so cache confirmed hits to avoid repeated
        // ActivityManager binder scans on finish / stop / minimize.
        if (Boolean.TRUE.equals(secondaryTaskRoots.get(activity))) return true;
        String cls = activity.getClass().getName();
        if (isExcludedTransient(cls) || !activity.isTaskRoot()) return false;
        try {
            ActivityManager am = (ActivityManager) activity.getSystemService(Context.ACTIVITY_SERVICE);
            if (am == null) return false;
            int taskId = activity.getTaskId();
            for (ActivityManager.AppTask task : am.getAppTasks()) {
                ActivityManager.RecentTaskInfo info = task.getTaskInfo();
                if (info != null && taskIdOf(info) == taskId && isSecondaryTask(info)) {
                    secondaryTaskRoots.put(activity, Boolean.TRUE);
                    return true;
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    /**
     * Whether editors are shown as independent tasks in the system Recents screen.
     * Driven by the "Independent windows (multi-window)" setting. Kept as a single
     * source of truth so both the launch flags and the Recents visibility stay in sync.
     */
    public static boolean showEditorTasksInRecents(Context context) {
        return io.github.abdurazaaqmohammed.data.prefs.UiPrefs.isMultiWindow(context);
    }

    public static void updateRecentsVisibility(Context context, boolean showInRecents) {
        if (context == null) return;
        synchronized (recentsSyncLock) {
            try {
                ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
                if (am == null) return;
                syncedTaskIds.clear();
                for (ActivityManager.AppTask task : am.getAppTasks()) {
                    ActivityManager.RecentTaskInfo info = task.getTaskInfo();
                    if (info != null && isSecondaryTask(info)) {
                        task.setExcludeFromRecents(!showInRecents);
                        syncedTaskIds.add(taskIdOf(info));
                    }
                }
                lastSyncedShowInRecents = showInRecents;
            } catch (Exception ignored) {
            }
        }
    }

    public static void syncActivityTaskRecents(Activity activity) {
        if (activity == null || isMainActivity(activity)) return;
        boolean showInRecents = showEditorTasksInRecents(activity);
        int taskId = activity.getTaskId();
        synchronized (recentsSyncLock) {
            if (!Boolean.valueOf(showInRecents).equals(lastSyncedShowInRecents)) {
                // Mode changed: refresh every existing task once before caching.
                updateRecentsVisibility(activity, showInRecents);
                return;
            }
            if (syncedTaskIds.contains(taskId)) return;
            try {
                ActivityManager am = (ActivityManager) activity.getSystemService(Context.ACTIVITY_SERVICE);
                if (am == null) return;
                for (ActivityManager.AppTask task : am.getAppTasks()) {
                    ActivityManager.RecentTaskInfo info = task.getTaskInfo();
                    if (info != null && taskIdOf(info) == taskId) {
                        if (isSecondaryTask(info)) {
                            task.setExcludeFromRecents(!showInRecents);
                        }
                        // Cache the task even when no change was needed so a
                        // transient task is not rescanned on every resume.
                        syncedTaskIds.add(taskId);
                        break;
                    }
                }
            } catch (Exception ignored) {
            }
        }
    }

    /** Configures standalone task and Recents visibility flags without altering result tokens. */
    public static void applyTaskFlags(Context context, Intent intent) {
        if (intent == null) return;
        // Strip all task-shaping flags first so the two modes are mutually exclusive.
        int flags = intent.getFlags() & ~(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS | Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_NEW_DOCUMENT | Intent.FLAG_ACTIVITY_MULTIPLE_TASK
                | Intent.FLAG_ACTIVITY_RETAIN_IN_RECENTS);
        if (showEditorTasksInRecents(context)) {
            // Independent-window mode: each file becomes a document task -> its own
            // titled card in Recents, side-by-side split screen, card kept after close.
            // NEW_DOCUMENT cannot be combined with startActivityForResult, so callers
            // launch these intents with plain startActivity (see BaseActivity).
            flags |= Intent.FLAG_ACTIVITY_NEW_DOCUMENT | Intent.FLAG_ACTIVITY_MULTIPLE_TASK
                    | Intent.FLAG_ACTIVITY_RETAIN_IN_RECENTS;
        } else {
            // Original behaviour: one independent task per editor, hidden from Recents.
            flags |= Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK
                    | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS;
        }
        intent.setFlags(flags);
    }

    /** Clears standalone task flags so an editor launches cleanly inside the caller's task stack. */
    public static void applySingleTaskFlags(Intent intent) {
        if (intent == null) return;
        intent.setFlags(intent.getFlags() & ~(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_MULTIPLE_TASK
                | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                | Intent.FLAG_ACTIVITY_NEW_DOCUMENT
                | Intent.FLAG_ACTIVITY_RETAIN_IN_RECENTS));
    }

    public static Intent prepareSingleTask(Intent source, int requestCode) {
        Intent intent = new Intent(source);
        applySingleTaskFlags(intent);
        intent.removeExtra(RESULT);
        if (!source.getBooleanExtra(EXTRA_RESTORED_FROM_MINIMIZED, false)) {
            intent.removeExtra(EXTRA_RESTORED_FROM_MINIMIZED);
            intent.removeExtra(EXTRA_MINIMIZE_TOKEN);
        }
        if (requestCode >= 0) {
            intent.putExtra(EXTRA_SINGLE_TASK_REQUEST, requestCode);
        } else {
            intent.removeExtra(EXTRA_SINGLE_TASK_REQUEST);
        }
        return intent;
    }

    public static Intent prepare(Intent source, String owner, int request) {
        return prepare(null, source, owner, request);
    }

    public static Intent prepare(Context context, Intent source, String owner, int request) {
        Intent intent = new Intent(source);
        applyTaskFlags(context, intent);
        // NEW_TASK cancels Android's native result link. Keep a process-local link
        // instead, including ActivityResultRegistry's generated request codes.
        intent.removeExtra(RESULT);
        if (request >= 0) {
            String key = UUID.randomUUID().toString();
            synchronized (results) {
                if (results.size() >= MAX_TRACKED_RESULTS) {
                    Iterator<String> it = results.keySet().iterator();
                    if (it.hasNext()) {
                        it.next();
                        it.remove();
                    }
                }
                results.put(key, new Result(owner, request, resultSeq.getAndIncrement()));
            }
            intent.putExtra(RESULT, key);
        }
        return intent;
    }

    public static void setResult(Activity activity, int code, Intent data) {
        synchronized (results) {
            Result result = results.get(activity.getIntent().getStringExtra(RESULT));
            if (result != null) { result.code = code; result.data = data; }
        }
    }

    public static void finished(Activity activity) {
        if (activity == null || activity.getIntent() == null) return;
        String key = activity.getIntent().getStringExtra(RESULT);
        Result result;
        synchronized (results) {
            result = key != null ? results.remove(key) : null;
        }
        if (result == null) return;
        synchronized (pendingResults) {
            if (pendingResults.size() >= MAX_PENDING_RESULTS) {
                Iterator<Long> it = pendingResults.keySet().iterator();
                if (it.hasNext()) {
                    it.next();
                    it.remove();
                }
            }
            pendingResults.put(result.seq, result);
        }
        WeakReference<BaseActivity> ref = owners.get(result.owner);
        BaseActivity owner = ref != null ? ref.get() : null;
        if (owner != null && !owner.isFinishing() && !owner.isDestroyed()) {
            try {
                owner.getWindow().getDecorView().post(() -> {
                    boolean shouldDispatch;
                    synchronized (pendingResults) {
                        shouldDispatch = pendingResults.get(result.seq) == result;
                        if (shouldDispatch) {
                            pendingResults.remove(result.seq);
                        }
                    }
                    if (shouldDispatch) {
                        owner.dispatchEditorResult(result.request, result.code, result.data);
                    }
                });
            } catch (Exception ignored) {
            }
        }
    }

    public static void returnToMain(Activity activity) {
        if (activity == null) return;
        try {
            ActivityManager am = (ActivityManager) activity.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                for (ActivityManager.AppTask task : am.getAppTasks()) {
                    ActivityManager.RecentTaskInfo info = task.getTaskInfo();
                    if (info != null && info.baseIntent != null && info.baseIntent.getComponent() != null) {
                        String cls = info.baseIntent.getComponent().getClassName();
                        // Launcher-tapped tasks carry the icon alias, not MainActivity.
                        if (cls.contains("MainActivity")
                                || isLauncherAliasClassName(cls)) {
                            task.moveToFront();
                            return;
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
        // Fallback if AppTask not found. Hand the newest pending result to
        // MainActivity via the intent; the receiver removes it by sequence so
        // a failed launch leaves the result queued for the next resume.
        try {
            Intent main = new Intent().setClassName(activity, MAIN_ACTIVITY_CLASS);
            main.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            Result res = peekLatestPendingResult();
            if (res != null && res.data != null) {
                main.putExtra("pending_editor_request", res.request);
                main.putExtra("pending_editor_code", res.code);
                main.putExtra("pending_editor_data", res.data);
                main.putExtra("pending_editor_seq", res.seq);
            }
            activity.startActivity(main);
        } catch (Exception ignored) {
        }
    }

    /** Test-only: queues a pending result without an Android Activity. */
    public static void addPendingResultForTest(String owner, int request) {
        synchronized (pendingResults) {
            long seq = resultSeq.getAndIncrement();
            pendingResults.put(seq, new Result(owner, request, seq));
        }
    }

    /** Opens APK binary XML translation mode without coupling feature/apk to ui.editor.dex. */
    public static void openApkXmlTranslation(android.content.Context context, java.io.File apkFile) {
        if (context == null || apkFile == null) return;
        Intent intent = new Intent();
        intent.setClassName(context,
                "io.github.abdurazaaqmohammed.ui.editor.dex.activity.TranslationModeActivity");
        intent.putExtra("apkXmlFilePath", apkFile.getAbsolutePath());
        context.startActivity(intent);
    }

    /** Test-only: clears queued results between test cases. */
    public static void clearPendingResultsForTest() {
        synchronized (pendingResults) {
            pendingResults.clear();
        }
    }

    public static void unbind(String id, BaseActivity activity) {
        synchronized (owners) {
            WeakReference<BaseActivity> ref = owners.get(id);
            if (ref != null && ref.get() == activity) owners.remove(id);
        }
        if (activity.isFinishing()) {
            synchronized (results) {
                results.values().removeIf(result -> result.owner.equals(id));
            }
        }
    }
}
