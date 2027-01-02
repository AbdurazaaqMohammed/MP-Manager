package io.github.abdurazaaqmohammed.feature.files;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.Button;
import android.widget.ListView;
import android.widget.TextView;

import androidx.core.content.FileProvider;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.text.MimeUtil;

/**
 * More-apps list behind the Open With grid (§8.67 residue, §8.85): builder-context
 * rows with app font and accessible names, long-press default set/clear through
 * the shared popup. Requires at least one default handler for text/plain on the
 * device; otherwise skipped by assumption.
 */
@SdkSuppress(minSdkVersion = 29)
public class OpenWithAppsListInstrumentedTest {

    private static final String FILE_NAME = "sample.txt";
    private static final String MIME = "text/plain";

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainActivity activity;
    private View activityDecor;
    private File fixture;
    private SharedPreferences defaultPrefs;
    private Map<String, ?> defaultBefore;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        defaultPrefs = PreferenceManager.getDefaultSharedPreferences(context);
        defaultBefore = new HashMap<>(defaultPrefs.getAll());

        fixture = new File(context.getCacheDir(), FILE_NAME);
        Files.write(fixture.toPath(), "hello".getBytes("UTF-8"));

        Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".provider", fixture);
        Assume.assumeTrue("Requires a default text/plain handler on the device",
                !context.getPackageManager().queryIntentActivities(
                        new Intent(Intent.ACTION_VIEW).setDataAndType(uri, MIME),
                        PackageManager.MATCH_DEFAULT_ONLY).isEmpty());

        instrumentation.runOnMainSync(() -> defaultPrefs.edit()
                .remove(MimeUtil.defaultAppKey(MIME))
                .remove("openwith_builtin_txt")
                .putBoolean("openwith_use_actual_mime", false)
                .commit());

        activity = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        instrumentation.runOnMainSync(
                () -> activityDecor = activity.getWindow().getDecorView());
    }

    @After public void tearDown() {
        try {
            MainActivity finishing = activity;
            if (finishing != null) {
                instrumentation.runOnMainSync(finishing::finish);
                instrumentation.waitForIdleSync();
            }
        } finally {
            if (defaultBefore != null) {
                instrumentation.runOnMainSync(() -> restore(defaultPrefs, defaultBefore));
                instrumentation.waitForIdleSync();
            }
            if (fixture != null && fixture.exists()) fixture.delete();
        }
    }

    @Test public void appsListDefaultsRoundTrip() throws Exception {
        FileOpener opener = new FileOpener(activity, new DialogUtil(activity), true,
                null, null, null);
        instrumentation.runOnMainSync(() -> opener.showOpenWithDialog(fixture, FILE_NAME));
        View grid = waitForWindowWithTitle(
                context.getString(R.string.open_with) + ": " + FILE_NAME, 30_000);
        assertNotNull("Open-with grid shown", grid);

        Button more = findButton(grid, context.getString(R.string.more));
        assertNotNull("More button present", more);
        instrumentation.runOnMainSync(more::performClick);

        View apps = waitForWindowWithTitleStartingWith(
                context.getString(R.string.open_with) + ": " + FILE_NAME + " (", 30_000);
        assertNotNull("Apps list dialog shown", apps);
        RecyclerView list = pollLoadedList(apps, 30_000);
        assertNotNull("Apps list loaded", list);

        AtomicReference<String> rowName = new AtomicReference<>();
        AtomicReference<String> rowDescription = new AtomicReference<>();
        AtomicInteger rowMinHeight = new AtomicInteger();
        instrumentation.runOnMainSync(() -> {
            View row = firstRow(list);
            assertNotNull("First app row laid out", row);
            rowName.set(rowText(row, 0));
            rowDescription.set(row.getContentDescription() == null
                    ? null : row.getContentDescription().toString());
            rowMinHeight.set(row.getMinimumHeight());
        });
        assertNotNull("Row label present", rowName.get());
        assertTrue("Row label non-empty", !rowName.get().isEmpty());
        assertNotNull("Row has an accessible name", rowDescription.get());
        assertTrue("Row name includes its label: " + rowDescription.get(),
                rowDescription.get().contains(rowName.get()));
        int min48 = (int) (48 * context.getResources().getDisplayMetrics().density + 0.5f);
        assertTrue("Row minimum height >= 48dp: " + rowMinHeight.get(),
                rowMinHeight.get() >= min48);

        // Long-press sets this app as the text/plain default.
        instrumentation.runOnMainSync(() -> firstRow(list).performLongClick());
        View popup = waitForPopup(context.getString(R.string.set_as_default), 30_000);
        assertNotNull("Set-as-default popup shown", popup);
        clickFirstListItem(popup);
        instrumentation.waitForIdleSync();
        assertNotNull("External default persisted",
                defaultPrefs.getString(MimeUtil.defaultAppKey(MIME), null));

        // Long-press again clears it.
        instrumentation.runOnMainSync(() -> firstRow(list).performLongClick());
        View clearPopup = waitForPopup(context.getString(R.string.clear_default), 30_000);
        assertNotNull("Clear-default popup shown", clearPopup);
        clickFirstListItem(clearPopup);
        instrumentation.waitForIdleSync();
        assertNull("External default cleared",
                defaultPrefs.getString(MimeUtil.defaultAppKey(MIME), null));

        awaitAppsInputFocus(apps, clearPopup);
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
        instrumentation.waitForIdleSync();
        assertTrue("Apps dialog dismissed by Back", pollAppsGone(10_000));
    }

    private void awaitAppsInputFocus(View apps, View popup) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        AtomicReference<String> state = new AtomicReference<>();
        while (true) {
            AtomicReference<Boolean> ready = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> {
                boolean attached = popup.isAttachedToWindow();
                boolean focused = apps.hasWindowFocus();
                state.set("popupAttached=" + attached + ", appsFocused=" + focused);
                ready.set(!attached && focused);
            });
            if (ready.get()) return;
            if (SystemClock.uptimeMillis() >= deadline) break;
            Thread.sleep(100);
        }
        assertTrue("Apps dialog regains input focus: " + state.get(), false);
    }

    private boolean pollAppsGone(long timeoutMs) throws InterruptedException {
        String prefix = context.getString(R.string.open_with) + ": " + FILE_NAME + " (";
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            if (waitForWindowWithTitleStartingWith(prefix, 0) == null) return true;
            Thread.sleep(200);
        }
        return waitForWindowWithTitleStartingWith(prefix, 0) == null;
    }

    private RecyclerView pollLoadedList(View appsDialog, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<RecyclerView> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                RecyclerView list = find(appsDialog, RecyclerView.class);
                if (list != null && list.getVisibility() == View.VISIBLE
                        && list.getAdapter() != null && list.getAdapter().getItemCount() > 0
                        && firstRow(list) != null) {
                    found.set(list);
                }
            });
            if (found.get() != null) return found.get();
            Thread.sleep(200);
        }
        return null;
    }

    private View waitForWindowWithTitle(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (root == activityDecor || ownerActivity(root) != activity) continue;
                if (findText(root, title) != null && find(root, RecyclerView.class) != null) {
                    return root;
                }
            }
            Thread.sleep(200);
        }
        return null;
    }

    private View waitForWindowWithTitleStartingWith(String prefix, long timeoutMs)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (true) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (root == activityDecor || ownerActivity(root) != activity) continue;
                if (findTextStartingWith(root, prefix) != null) return root;
            }
            if (timeoutMs <= 0 || SystemClock.uptimeMillis() >= deadline) return null;
            Thread.sleep(200);
        }
    }

    private View waitForPopup(String text, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (root == activityDecor || ownerActivity(root) != activity) continue;
                if (find(root, ListView.class) != null && findText(root, text) != null) {
                    return root;
                }
            }
            Thread.sleep(200);
        }
        return null;
    }

    private void clickFirstListItem(View popup) {
        instrumentation.runOnMainSync(() -> {
            ListView list = find(popup, ListView.class);
            assertNotNull("Popup list present", list);
            assertTrue("Popup has an item", list.getCount() > 0);
            list.performItemClick(list.getAdapter().getView(0, null, list), 0,
                    list.getAdapter().getItemId(0));
        });
    }

    private static View firstRow(RecyclerView list) {
        RecyclerView.ViewHolder holder = list.findViewHolderForAdapterPosition(0);
        return holder == null ? null : holder.itemView;
    }

    private static String rowText(View row, int textIndex) {
        if (!(row instanceof ViewGroup rowGroup) || rowGroup.getChildCount() < 2) return null;
        if (!(rowGroup.getChildAt(1) instanceof ViewGroup texts)
                || texts.getChildCount() <= textIndex) return null;
        return texts.getChildAt(textIndex) instanceof TextView textView
                ? textView.getText().toString() : null;
    }

    private static Button findButton(View view, String text) {
        if (view instanceof Button button && text.equals(button.getText().toString())) {
            return button;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                Button found = findButton(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static TextView findText(View view, String text) {
        if (view instanceof TextView textView && text.equals(textView.getText().toString())) {
            return textView;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static TextView findTextStartingWith(View view, String prefix) {
        if (view instanceof TextView textView && textView.getText() != null
                && textView.getText().toString().startsWith(prefix)) {
            return textView;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findTextStartingWith(group.getChildAt(i), prefix);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static <T extends View> T find(View view, Class<T> type) {
        if (type.isInstance(view)) return type.cast(view);
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                T found = find(group.getChildAt(i), type);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static Activity ownerActivity(View root) {
        Context c = root.getContext();
        while (c instanceof android.content.ContextWrapper wrapper) {
            if (c instanceof Activity activity) return activity;
            c = wrapper.getBaseContext();
        }
        return c instanceof Activity activity ? activity : null;
    }

    private static void restore(SharedPreferences prefs, Map<String, ?> snapshot) {
        SharedPreferences.Editor edit = prefs.edit().clear();
        for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Boolean) edit.putBoolean(entry.getKey(), (Boolean) value);
            else if (value instanceof Integer) edit.putInt(entry.getKey(), (Integer) value);
            else if (value instanceof Long) edit.putLong(entry.getKey(), (Long) value);
            else if (value instanceof Float) edit.putFloat(entry.getKey(), (Float) value);
            else if (value instanceof String) edit.putString(entry.getKey(), (String) value);
            else if (value instanceof Set) {
                @SuppressWarnings("unchecked")
                Set<String> strings = (Set<String>) value;
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        edit.commit();
    }
}
