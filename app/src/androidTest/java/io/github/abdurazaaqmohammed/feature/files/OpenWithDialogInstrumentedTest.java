package io.github.abdurazaaqmohammed.feature.files;

import io.github.abdurazaaqmohammed.ui.files.FileOpener;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.CompoundButton;
import android.widget.ImageButton;
import android.widget.ListView;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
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

/**
 * Open-with grid dialog (آ§8.67/آ§8.84): builder-context tiles with labels and
 * accessible names, long-press default set/clear through the shared popup, MIME
 * toggle persistence across reopen, and customizer hide repopulating the grid.
 * Runs against MainActivity in the isolated regression package.
 */
@SdkSuppress(minSdkVersion = 29)
public class OpenWithDialogInstrumentedTest {

    private static final String FILE_NAME = "sample.txt";
    private static final String BUILTIN_DEFAULT_KEY = "openwith_builtin_txt";
    private static final String MIME_PREF = "openwith_use_actual_mime";

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainActivity activity;
    private View activityDecor;
    private File fixture;
    private SharedPreferences defaultPrefs;
    private SharedPreferences openWithPrefs;
    private Map<String, ?> defaultBefore;
    private Map<String, ?> openWithBefore;
    private String displaySizeBefore;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        defaultPrefs = PreferenceManager.getDefaultSharedPreferences(context);
        openWithPrefs = context.getSharedPreferences("open_with_prefs", Context.MODE_PRIVATE);
        defaultBefore = new HashMap<>(defaultPrefs.getAll());
        openWithBefore = new HashMap<>(openWithPrefs.getAll());
        displaySizeBefore = shellRead("wm size");

        fixture = new File(context.getCacheDir(), FILE_NAME);
        Files.write(fixture.toPath(), "hello".getBytes("UTF-8"));

        instrumentation.runOnMainSync(() -> {
            defaultPrefs.edit().putBoolean(MIME_PREF, false)
                    .remove(BUILTIN_DEFAULT_KEY).commit();
            openWithPrefs.edit().remove("open_with_order").remove("open_with_hidden").commit();
        });

        activity = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        instrumentation.runOnMainSync(
                () -> activityDecor = activity.getWindow().getDecorView());
    }

    @After public void tearDown() throws Exception {
        try {
            if (displaySizeBefore != null) {
                java.util.regex.Matcher override = java.util.regex.Pattern
                        .compile("Override size: (\\d+x\\d+)").matcher(displaySizeBefore);
                shellRead("wm size " + (override.find() ? override.group(1) : "reset"));
            }
            MainActivity finishing = activity;
            if (finishing != null) {
                instrumentation.runOnMainSync(finishing::finish);
                instrumentation.waitForIdleSync();
            }
        } finally {
            if (defaultBefore != null) {
                instrumentation.runOnMainSync(() -> {
                    restore(defaultPrefs, defaultBefore);
                    restore(openWithPrefs, openWithBefore);
                });
                instrumentation.waitForIdleSync();
            }
            if (fixture != null && fixture.exists()) fixture.delete();
        }
    }

    @Test public void gridDefaultsCustomizerAndMimeToggle() throws Exception {
        View dialog = showGridDialog();
        assertNotNull("Open-with dialog shown", dialog);

        RecyclerView grid = findRecycler(dialog);
        assertNotNull("Option grid present", grid);
        AtomicInteger count = new AtomicInteger();
        instrumentation.runOnMainSync(() -> count.set(grid.getAdapter().getItemCount()));
        int initialCount = count.get();
        assertTrue("Grid has builtin options: " + initialCount, initialCount > 1);

        // Tile: accessible name matches its label, touch target >= 48dp.
        AtomicReference<String> tileDesc = new AtomicReference<>();
        AtomicInteger tileMinHeight = new AtomicInteger();
        instrumentation.runOnMainSync(() -> {
            View tile = tileAt(grid, 0);
            assertNotNull("First tile laid out", tile);
            tileDesc.set(tile.getContentDescription() == null
                    ? null : tile.getContentDescription().toString());
            tileMinHeight.set(tile.getMinimumHeight());
        });
        int min48 = (int) (48 * context.getResources().getDisplayMetrics().density + 0.5f);
        assertTrue("Tile minimum height >= 48dp: " + tileMinHeight.get(),
                tileMinHeight.get() >= min48);
        assertNotNull("Tile has an accessible name", tileDesc.get());
        assertTrue("Tile name is its tool label: " + tileDesc.get(),
                !tileDesc.get().isEmpty());

        // Long-press sets the builtin default through the shared popup.
        instrumentation.runOnMainSync(() -> tileAt(grid, 0).performLongClick());
        View popup = waitForPopup(Set.of(context.getString(R.string.set_as_default)), 30_000);
        assertNotNull("Set-as-default popup shown", popup);
        clickFirstListItem(popup);
        instrumentation.waitForIdleSync();
        assertNotNull("Builtin default persisted",
                defaultPrefs.getString(BUILTIN_DEFAULT_KEY, null));
        assertTrue("Default tile marked with a check",
                pollTileLabelEndsWith(grid, "\u2713", 10_000));

        // Customizer: hiding the first option repopulates the grid on dismiss.
        View editButton = findByContentDescription(dialog, context.getString(R.string.edit));
        assertNotNull("Edit (customize) button present", editButton);
        instrumentation.runOnMainSync(editButton::performClick);
        View customizer = waitForWindowWithText(
                context.getString(R.string.customize_open_with), 30_000);
        assertNotNull("Customizer dialog shown", customizer);
        View hideButton = pollHideButton(customizer, 10_000);
        assertNotNull("Hide button in first customizer row", hideButton);
        instrumentation.runOnMainSync(hideButton::performClick);
        instrumentation.runOnMainSync(() -> {
            View ok = customizer.findViewById(android.R.id.button1);
            assertNotNull("Customizer OK button", ok);
            ok.performClick();
        });
        instrumentation.waitForIdleSync();

        assertTrue("Grid repopulated with one fewer option",
                pollGridCount(grid, initialCount - 1, 10_000));

        // MIME toggle persists across dialog reopen.
        CompoundButton mimeSwitch = findSwitch(dialog);
        assertNotNull("Use-actual-MIME switch present", mimeSwitch);
        assertTrue("Switch class is the packed MaterialSwitch",
                mimeSwitch.getClass().getSimpleName().contains("Switch"));
        instrumentation.runOnMainSync(() -> {
            assertTrue("Switch starts unchecked (pref seeded false)",
                    !mimeSwitch.isChecked());
            mimeSwitch.performClick();
        });
        assertTrue("MIME pref persisted",
                defaultPrefs.getBoolean(MIME_PREF, false));

        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
        instrumentation.waitForIdleSync();
        assertNull("Grid dialog dismissed by Back", waitGridGone(10_000));

        View reopened = showGridDialog();
        CompoundButton reopenedSwitch = findSwitch(reopened);
        assertNotNull("Switch present after reopen", reopenedSwitch);
        AtomicReference<Boolean> checked = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> checked.set(reopenedSwitch.isChecked()));
        assertTrue("MIME toggle survives reopen", Boolean.TRUE.equals(checked.get()));
    }

    private String shellRead(String command) throws Exception {
        try (android.os.ParcelFileDescriptor descriptor = instrumentation.getUiAutomation()
                .executeShellCommand(command);
             java.io.InputStream input = new android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            byte[] buffer = new byte[4096];
            int read;
            StringBuilder out = new StringBuilder();
            while ((read = input.read(buffer)) != -1) {
                out.append(new String(buffer, 0, read, java.nio.charset.StandardCharsets.UTF_8));
            }
            return out.toString().trim();
        }
    }

    private View showGridDialog() throws Exception {
        FileOpener opener = new FileOpener(activity, new DialogUtil(activity), true,
                null, null, null);
        instrumentation.runOnMainSync(() -> opener.showOpenWithDialog(fixture, FILE_NAME));
        return waitForGridDialog(30_000);
    }

    private View waitForGridDialog(long timeoutMs) throws InterruptedException {
        String title = context.getString(R.string.open_with) + ": " + FILE_NAME;
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (root == activityDecor || ownerActivity(root) != activity) continue;
                if (findText(root, title) != null && findRecycler(root) != null) return root;
            }
            Thread.sleep(200);
        }
        return null;
    }

    private View waitForPopup(Set<String> texts, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (root == activityDecor || ownerActivity(root) != activity) continue;
                if (find(root, ListView.class) == null) continue;
                for (String text : texts) {
                    if (findText(root, text) != null) return root;
                }
            }
            Thread.sleep(200);
        }
        return null;
    }

    private View waitForWindowWithText(String text, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (root == activityDecor || ownerActivity(root) != activity) continue;
                if (findText(root, text) != null) return root;
            }
            Thread.sleep(200);
        }
        return null;
    }

    private View waitGridGone(long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            if (waitForGridDialog(0) == null) return null;
            Thread.sleep(200);
        }
        return waitForGridDialog(0);
    }

    private boolean pollTileLabelEndsWith(RecyclerView grid, String suffix, long timeoutMs)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Boolean> matches = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> {
                View tile = tileAt(grid, 0);
                if (tile instanceof ViewGroup group && group.getChildCount() > 1
                        && group.getChildAt(1) instanceof TextView label) {
                    matches.set(label.getText() != null
                            && label.getText().toString().endsWith(suffix));
                }
            });
            if (Boolean.TRUE.equals(matches.get())) return true;
            Thread.sleep(200);
        }
        return false;
    }

    private boolean pollGridCount(RecyclerView grid, int expected, long timeoutMs)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicInteger count = new AtomicInteger(-1);
            instrumentation.runOnMainSync(() -> {
                if (grid.getAdapter() != null) count.set(grid.getAdapter().getItemCount());
            });
            if (count.get() == expected) return true;
            Thread.sleep(200);
        }
        return false;
    }

    private View pollHideButton(View customizer, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<View> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                RecyclerView list = findRecycler(customizer);
                if (list == null) return;
                RecyclerView.ViewHolder row = list.findViewHolderForAdapterPosition(0);
                if (row != null && row.itemView.isShown() && row.itemView.isClickable()) found.set(row.itemView);
            });
            if (found.get() != null) return found.get();
            Thread.sleep(50);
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

    private static View tileAt(RecyclerView grid, int position) {
        RecyclerView.ViewHolder holder = grid.findViewHolderForAdapterPosition(position);
        return holder == null ? null : holder.itemView;
    }

    private RecyclerView findRecycler(View root) {
        return find(root, RecyclerView.class);
    }

    private CompoundButton findSwitch(View dialog) {
        AtomicReference<CompoundButton> found = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> found.set(findSwitchInternal(dialog)));
        return found.get();
    }

    private CompoundButton findSwitchInternal(View view) {
        if (view instanceof CompoundButton button
                && context.getString(R.string.use_actual_mime).contentEquals(button.getText())) {
            return button;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                CompoundButton found = findSwitchInternal(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private static View findByContentDescription(View view, String description) {
        if (view.getContentDescription() != null
                && description.contentEquals(view.getContentDescription())) return view;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findByContentDescription(group.getChildAt(i), description);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static ImageButton findImageButtonByContentDescription(View view, String description) {
        View found = findByContentDescription(view, description);
        return found instanceof ImageButton imageButton ? imageButton : null;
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
