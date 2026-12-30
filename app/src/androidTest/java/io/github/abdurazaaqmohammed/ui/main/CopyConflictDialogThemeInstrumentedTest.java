package io.github.abdurazaaqmohammed.ui.main;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.core.graphics.ColorUtils;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleCallback;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.files.BottomBarButtonCatalog;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

/** Exercises copy-conflict prompts with synthetic conflicts and no copy operations. */
@SdkSuppress(minSdkVersion = 30)
public class CopyConflictDialogThemeInstrumentedTest {
    private static final String[] THEMES = {
            BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID, BuiltInThemes.BLACK_ID
    };
    private static final CopyConflictDialog.Conflict FIRST = new CopyConflictDialog.Conflict(
            new Object(), "alpha.txt", 1024, 0, "alpha.txt", 2048, 0, "alpha (1).txt");
    private static final CopyConflictDialog.Conflict SECOND = new CopyConflictDialog.Conflict(
            new Object(), "beta.jpg", 4096, 0, "beta.jpg", 8192, 0, "beta (1).jpg");

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainActivity activity;
    private Map<String, ?> defaultsBefore;
    private Map<String, ?> packsBefore;
    private Request activeRequest;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        defaultsBefore = new HashMap<>(defaults().getAll());
        packsBefore = new HashMap<>(packPrefs().getAll());
        setManageStorageAllowed();

        String hostPath = context.getCacheDir().getAbsolutePath();
        instrumentation.runOnMainSync(() -> {
            ThemePacks.deactivate(context);
            assertTrue(defaults().edit().remove(ThemeRegistry.ACCENT_PREF_KEY)
                    .remove(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY).remove(AppFont.PREF_KEY)
                    .putString("working_mode", "non_root").putString("su_command", "")
                    .putString("home1", hostPath).putString("home2", hostPath).commit());
            AppFont.invalidate();
            BottomBarButtonCatalog.markLegacyResetPromptHandled(context);
        });
        openHost(THEMES[0]);
    }

    @After public void tearDown() throws Exception {
        try {
            cancelActiveRequestIfNeeded();
            closeHost();
        } finally {
            if (defaultsBefore != null) {
                restore(defaults(), defaultsBefore);
                restore(packPrefs(), packsBefore);
                ThemePacks.invalidateCachedSnapshot();
                instrumentation.runOnMainSync(() -> {
                    AppFont.invalidate();
                    ThemeRegistry.reload(context);
                });
            }
        }
    }

    @Test public void decisionsCancellationAndThemedContentAcrossBuiltInThemes() throws Exception {
        AtomicInteger emptyDismissals = new AtomicInteger();
        CopyConflictDialog.Decision empty = CopyConflictDialog.askConflict(activity, activity.dialogUtil,
                R.string.copy_conflict_title, R.string.copy_conflict_title_all,
                List.of(), emptyDismissals::incrementAndGet);
        assertDecision(CopyConflictDialog.ACTION_CANCEL, false, empty);
        assertEquals("Empty requests return before onDismissed", 0, emptyDismissals.get());

        Request single = begin(List.of(FIRST));
        View singleRoot = awaitDialog(R.string.copy_conflict_title);
        assertSingleContent(singleRoot, FIRST);
        assertThemedText(singleRoot);
        assertWorkerBlocked(single);
        finishWithButton(single, singleRoot, android.R.id.button1);
        assertCompleted(single, CopyConflictDialog.ACTION_REPLACE, false);

        closeHost();
        openHost(THEMES[1]);
        Request bulkKeep = begin(Arrays.asList(FIRST, SECOND));
        View bulkRoot = awaitDialog(R.string.copy_conflict_title_all);
        assertBulkContent(bulkRoot, Arrays.asList(FIRST, SECOND));
        assertThemedText(bulkRoot);
        setApplyToAll(bulkRoot, true);
        finishWithButton(bulkKeep, bulkRoot, android.R.id.button3);
        assertCompleted(bulkKeep, CopyConflictDialog.ACTION_KEEP_BOTH, true);

        Request bulkSkip = begin(Arrays.asList(FIRST, SECOND));
        bulkRoot = awaitDialog(R.string.copy_conflict_title_all);
        assertBulkContent(bulkRoot, Arrays.asList(FIRST, SECOND));
        setApplyToAll(bulkRoot, true);
        finishWithButton(bulkSkip, bulkRoot, android.R.id.button2);
        assertCompleted(bulkSkip, CopyConflictDialog.ACTION_SKIP, true);

        closeHost();
        openHost(THEMES[2]);
        Request cancelled = begin(Arrays.asList(FIRST, SECOND));
        View cancelRoot = awaitDialog(R.string.copy_conflict_title_all);
        assertBulkContent(cancelRoot, Arrays.asList(FIRST, SECOND));
        assertThemedText(cancelRoot);
        pressBack(cancelled);
        assertCompleted(cancelled, CopyConflictDialog.ACTION_CANCEL, false);
    }

    private Request begin(List<CopyConflictDialog.Conflict> conflicts) throws Exception {
        AtomicReference<CopyConflictDialog.Decision> result = new AtomicReference<>();
        AtomicInteger dismissed = new AtomicInteger();
        AtomicReference<Boolean> dismissedOnWorker = new AtomicReference<>(false);
        AtomicReference<Thread> workerIdentity = new AtomicReference<>();
        CountDownLatch completed = new CountDownLatch(1);
        Thread worker = new Thread(() -> {
            try {
                result.set(CopyConflictDialog.askConflict(activity, activity.dialogUtil,
                        R.string.copy_conflict_title, R.string.copy_conflict_title_all, conflicts,
                        () -> {
                            dismissed.incrementAndGet();
                            dismissedOnWorker.set(Thread.currentThread() == workerIdentity.get()
                                    && Looper.myLooper() != Looper.getMainLooper());
                        }));
            } finally {
                completed.countDown();
            }
        }, "copy-conflict-instrumented-worker");
        workerIdentity.set(worker);
        Request request = new Request(worker, result, dismissed, dismissedOnWorker, completed);
        activeRequest = request;
        worker.start();
        return request;
    }

    private View awaitDialog(int titleRes) throws Exception {
        long deadline = SystemClock.uptimeMillis() + TimeUnit.SECONDS.toMillis(10);
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.waitForIdleSync();
            AtomicReference<View> root = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> root.set(findDialog(titleRes)));
            if (root.get() != null) return root.get();
            SystemClock.sleep(50);
        }
        fail("Timed out waiting for dialog " + context.getString(titleRes));
        return null;
    }

    private View findDialog(int titleRes) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (activity != null && root == activity.getWindow().getDecorView()) continue;
            if (root.isShown() && root.isAttachedToWindow()
                    && root.findViewById(android.R.id.button1) != null
                    && findText(root, context.getString(titleRes)) != null) return root;
        }
        return null;
    }

    private void assertSingleContent(View root, CopyConflictDialog.Conflict conflict) {
        assertNotNull("Single conflict body is present", findText(root, describe(conflict)));
        assertNull("Single content does not contain a bulk row", findText(root, rowText(FIRST)));
        assertNull("Single content does not contain a second bulk row", findText(root, rowText(SECOND)));
        assertNotNull("Single prompt has apply-to-all control", checkbox(root));
    }

    private void assertBulkContent(View root, List<CopyConflictDialog.Conflict> conflicts) {
        assertFalse("Bulk content has a scroll view", all(root, ScrollView.class).isEmpty());
        List<TextView> rowViews = new ArrayList<>();
        for (TextView view : all(root, TextView.class)) {
            for (CopyConflictDialog.Conflict conflict : conflicts) {
                if (rowText(conflict).contentEquals(view.getText())) rowViews.add(view);
            }
        }
        assertEquals("One row is shown for each conflict", conflicts.size(), rowViews.size());
        for (int i = 0; i < conflicts.size(); i++) {
            assertEquals("Bulk conflict order is preserved", rowText(conflicts.get(i)),
                    rowViews.get(i).getText().toString());
        }
        assertNotNull("Bulk prompt has apply-to-all control", checkbox(root));
    }

    private void assertThemedText(View root) {
        List<TextView> customText = new ArrayList<>();
        for (TextView view : all(root, TextView.class)) {
            if (describe(FIRST).contentEquals(view.getText())
                    || rowText(FIRST).contentEquals(view.getText())
                    || rowText(SECOND).contentEquals(view.getText())) customText.add(view);
        }
        assertFalse("Custom dialog content is visible", customText.isEmpty());
        for (TextView text : customText) {
            assertTrue("Custom text is laid out", text.getLayout() != null);
            int textColor = text.getCurrentTextColor();
            int onSurface = MaterialColors.getColor(text,
                    com.google.android.material.R.attr.colorOnSurface);
            int onSurfaceVariant = MaterialColors.getColor(text,
                    com.google.android.material.R.attr.colorOnSurfaceVariant);
            assertTrue("Custom text uses a themed on-surface role",
                    textColor == onSurface || textColor == onSurfaceVariant);
            MaterialCheckBox check = checkbox(root);
            int surface = MaterialColors.getColor(check,
                    com.google.android.material.R.attr.colorSurface);
            assertTrue("Custom text remains readable against the themed surface",
                    ColorUtils.calculateContrast(textColor, surface) >= 4.5);
        }
        MaterialCheckBox check = checkbox(root);
        assertTrue("Apply control is visible and fully laid out", check.isShown() && check.getHeight() > 0);
        int checkColor = check.getCurrentTextColor();
        assertTrue("Apply label uses a themed on-surface role",
                checkColor == MaterialColors.getColor(check, com.google.android.material.R.attr.colorOnSurface)
                        || checkColor == MaterialColors.getColor(check,
                        com.google.android.material.R.attr.colorOnSurfaceVariant));
    }

    private void setApplyToAll(View root, boolean checked) throws Exception {
        MaterialCheckBox box = checkbox(root);
        instrumentation.runOnMainSync(() -> {
            if (box.isChecked() != checked) box.performClick();
            assertEquals(checked, box.isChecked());
        });
    }

    private void finishWithButton(Request request, View root, int buttonId) throws Exception {
        View dialogRoot = root;
        instrumentation.runOnMainSync(() -> {
            View button = dialogRoot.findViewById(buttonId);
            assertNotNull("Requested decision button exists", button);
            assertTrue("Decision button is shown", button.isShown());
            button.performClick();
        });
        awaitCompletion(request);
    }

    private void pressBack(Request request) throws Exception {
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
        awaitCompletion(request);
    }

    private void awaitCompletion(Request request) throws Exception {
        assertTrue("Dialog dismissal releases the waiting worker",
                request.completed.await(5, TimeUnit.SECONDS));
        request.worker.join(5000);
        assertFalse("Worker returned after dialog dismissal", request.worker.isAlive());
        activeRequest = null;
    }

    private void assertWorkerBlocked(Request request) {
        assertTrue("Worker remains blocked while dialog is shown", request.worker.isAlive());
        assertEquals(1L, request.completed.getCount());
    }

    private void assertCompleted(Request request, int action, boolean applyToAll) {
        assertDecision(action, applyToAll, request.result.get());
        assertEquals("onDismissed runs exactly once", 1, request.dismissed.get());
        assertTrue("onDismissed runs on the waiting worker",
                request.dismissedOnWorker.get());
    }

    private static void assertDecision(int action, boolean applyToAll,
                                       CopyConflictDialog.Decision decision) {
        assertNotNull(decision);
        assertEquals(action, decision.action);
        assertEquals(applyToAll, decision.applyToAll);
    }

    private MaterialCheckBox checkbox(View root) {
        for (MaterialCheckBox box : all(root, MaterialCheckBox.class)) {
            if (context.getString(R.string.all_checkbox).contentEquals(box.getText())) return box;
        }
        return null;
    }

    private String describe(CopyConflictDialog.Conflict conflict) {
        return context.getString(R.string.copy_conflict_source, conflict.sourceName,
                formatSize(conflict.sourceSize), "") + '\n'
                + context.getString(R.string.copy_conflict_arrow) + '\n'
                + context.getString(R.string.copy_conflict_existing, conflict.existingName,
                formatSize(conflict.existingSize), "") + '\n'
                + context.getString(R.string.copy_conflict_suggested, conflict.suggestedName);
    }

    private String rowText(CopyConflictDialog.Conflict conflict) {
        return context.getString(R.string.copy_conflict_row, conflict.sourceName,
                formatSize(conflict.sourceSize), conflict.existingName,
                formatSize(conflict.existingSize));
    }

    private String formatSize(long bytes) {
        return io.github.abdurazaaqmohammed.util.text.FileSize.getHumanReadableFileSize(bytes);
    }

    private TextView findText(View root, String value) {
        for (TextView text : all(root, TextView.class)) {
            if (value.contentEquals(text.getText())) return text;
        }
        return null;
    }

    private void openHost(String theme) throws Exception {
        instrumentation.runOnMainSync(() -> ThemeRegistry.setCurrentId(context, theme));
        activity = (MainActivity) instrumentation.startActivitySync(new Intent(context, MainActivity.class)
                .putExtra("locatePath", context.getCacheDir().getAbsolutePath())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        instrumentation.waitForIdleSync();
    }

    private void closeHost() throws Exception {
        if (activity == null) return;
        Activity closing = activity;
        CountDownLatch destroyed = new CountDownLatch(1);
        ActivityLifecycleCallback callback = (changed, stage) -> {
            if (changed == closing && stage == Stage.DESTROYED) destroyed.countDown();
        };
        instrumentation.runOnMainSync(() -> {
            ActivityLifecycleMonitorRegistry.getInstance().addLifecycleCallback(callback);
            if (closing.isDestroyed()) destroyed.countDown();
            else if (!closing.isFinishing()) closing.finish();
        });
        try {
            assertTrue("MainActivity host is destroyed", destroyed.await(10, TimeUnit.SECONDS));
            instrumentation.waitForIdleSync();
            activity = null;
        } finally {
            instrumentation.runOnMainSync(() -> ActivityLifecycleMonitorRegistry.getInstance()
                    .removeLifecycleCallback(callback));
        }
    }

    private void cancelActiveRequestIfNeeded() throws Exception {
        Request request = activeRequest;
        if (request == null) return;
        if (request.completed.getCount() != 0) {
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
            request.completed.await(5, TimeUnit.SECONDS);
        }
        request.worker.join(5000);
        activeRequest = null;
    }

    private void setManageStorageAllowed() throws Exception {
        try (ParcelFileDescriptor.AutoCloseInputStream stream = new ParcelFileDescriptor.AutoCloseInputStream(
                instrumentation.getUiAutomation().executeShellCommand("appops set "
                        + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow"))) {
            byte[] buffer = new byte[256];
            while (stream.read(buffer) != -1) { /* wait for the permission command */ }
        }
    }

    private SharedPreferences defaults() {
        return PreferenceManager.getDefaultSharedPreferences(context);
    }

    private SharedPreferences packPrefs() {
        return context.getSharedPreferences("theme_packs", Context.MODE_PRIVATE);
    }

    @SuppressWarnings("unchecked")
    private static void restore(SharedPreferences preferences, Map<String, ?> values) {
        SharedPreferences.Editor editor = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : values.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            if (value instanceof String) editor.putString(key, (String) value);
            else if (value instanceof Integer) editor.putInt(key, (Integer) value);
            else if (value instanceof Long) editor.putLong(key, (Long) value);
            else if (value instanceof Float) editor.putFloat(key, (Float) value);
            else if (value instanceof Boolean) editor.putBoolean(key, (Boolean) value);
            else if (value instanceof Set) editor.putStringSet(key, new HashSet<>((Set<String>) value));
        }
        assertTrue("Preferences restored", editor.commit());
    }

    private static <T extends View> List<T> all(View view, Class<T> type) {
        List<T> matches = new ArrayList<>();
        if (type.isInstance(view)) matches.add(type.cast(view));
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                matches.addAll(all(group.getChildAt(i), type));
            }
        }
        return matches;
    }

    private static final class Request {
        final Thread worker;
        final AtomicReference<CopyConflictDialog.Decision> result;
        final AtomicInteger dismissed;
        final AtomicReference<Boolean> dismissedOnWorker;
        final CountDownLatch completed;

        Request(Thread worker, AtomicReference<CopyConflictDialog.Decision> result,
                AtomicInteger dismissed, AtomicReference<Boolean> dismissedOnWorker,
                CountDownLatch completed) {
            this.worker = worker;
            this.result = result;
            this.dismissed = dismissed;
            this.dismissedOnWorker = dismissedOnWorker;
            this.completed = completed;
        }
    }
}
