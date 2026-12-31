package io.github.abdurazaaqmohammed.ui.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.ListView;
import android.widget.TextView;

import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.lang.reflect.Field;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.apk.ApkEditorSwitchTargets;
import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;

/**
 * Multi-DEX picker (§8.61/§8.104): the shared UiButtons multi-choice panel
 * (counter header, select-all/invert toggle) drives switchArscToDex, empty
 * selection resets the in-flight guard, and Cancel re-arms the switcher.
 */
@SdkSuppress(minSdkVersion = 29)
public class MultiDexPickerInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private ComponentGalleryActivity host;
    private ApkEditorSwitchTargets.Target target;

    @Before public void setUp() {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        host = (ComponentGalleryActivity) instrumentation.startActivitySync(
                new Intent(context, ComponentGalleryActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        target = new ApkEditorSwitchTargets.Target(
                new File(context.getCacheDir(), "fixture.apk"), null,
                List.of("classes.dex", "classes2.dex"),
                "apk:/cache/fixture.apk", "fixture.apk");
    }

    @After public void tearDown() {
        if (host != null) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
    }

    @Test public void panelCounterToggleEmptyAndCancel() throws Exception {
        showPicker();
        View dialog = pollDialog(30_000);
        assertNotNull("Multi-DEX picker shown", dialog);

        ListView list = find(dialog, ListView.class);
        assertNotNull("Panel list present", list);
        assertEquals("Counter starts at 2 / 2", "2 / 2", counterText(dialog));
        assertTrue("Header action starts as Select all",
                findButton(dialog, context.getString(R.string.menu_select_all)) != null);
        assertTrue("First row checked initially", rowChecked(dialog, "classes.dex"));
        assertTrue("Second row checked initially", rowChecked(dialog, "classes2.dex"));

        // Uncheck first row via list click: counter follows.
        clickListRow(list, 0);
        assertEquals("1 / 2", counterText(dialog));

        // Header action (Select all) re-checks everything and flips to Invert.
        MaterialButton headerAction = findButton(dialog, context.getString(R.string.menu_select_all));
        assertNotNull("Select-all header action present", headerAction);
        instrumentation.runOnMainSync(headerAction::performClick);
        instrumentation.waitForIdleSync();
        assertEquals("2 / 2", counterText(dialog));
        assertEquals("Header flips to Invert after select-all",
                context.getString(R.string.invert_selection),
                headerAction.getText().toString());

        // Invert unchecks everything; OK with empty selection resets the guard.
        instrumentation.runOnMainSync(headerAction::performClick);
        instrumentation.waitForIdleSync();
        assertEquals("0 / 2", counterText(dialog));
        clickButton(dialog, android.R.id.button1);
        assertNull("Dialog dismissed after empty-selection OK",
                pollDialog(10_000));
        assertTrue("Switch guard reset after empty selection", !switchInFlight());

        // Picker re-arms: show again and Cancel; guard resets via dismiss.
        showPicker();
        View reopened = pollDialog(30_000);
        assertNotNull("Picker re-shown after empty-selection reset", reopened);
        clickButton(reopened, android.R.id.button2);
        assertNull("Dialog dismissed by Cancel", pollDialog(10_000));
        assertTrue("Switch guard reset after Cancel", !switchInFlight());
    }

    private void showPicker() {
        instrumentation.runOnMainSync(() -> ApkEditorSwitcher.switchArscToDex(host, target));
    }

    private boolean switchInFlight() {
        try {
            Field field = ApkEditorSwitcher.class.getDeclaredField("SWITCH_IN_FLIGHT");
            field.setAccessible(true);
            return ((java.util.concurrent.atomic.AtomicBoolean) field.get(null)).get();
        } catch (Exception e) {
            throw new AssertionError("Cannot read SWITCH_IN_FLIGHT", e);
        }
    }

    private View pollDialog(long timeoutMs) throws InterruptedException {
        String title = context.getString(R.string.dex_editor_plus);
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (true) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host) continue;
                View titleView = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (titleView instanceof TextView textView
                        && title.equals(textView.getText().toString())
                        && find(root, ListView.class) != null) {
                    return root;
                }
            }
            if (timeoutMs <= 0 || SystemClock.uptimeMillis() >= deadline) return null;
            Thread.sleep(200);
        }
    }

    private String counterText(View dialog) {
        AtomicReference<String> text = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            TextView counter = findCounter(dialog);
            text.set(counter == null ? null : counter.getText().toString());
        });
        return text.get();
    }

    private TextView findCounter(View view) {
        if (view instanceof TextView textView && textView.getText() != null
                && textView.getText().toString().matches("\\d+ / \\d+")) {
            return textView;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findCounter(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private boolean rowChecked(View dialog, String label) {
        AtomicReference<Boolean> checked = new AtomicReference<>(false);
        instrumentation.runOnMainSync(() -> {
            View row = findRowByLabel(dialog, label);
            if (row != null) {
                MaterialCheckBox box = find(row, MaterialCheckBox.class);
                checked.set(box != null && box.isChecked());
            }
        });
        return Boolean.TRUE.equals(checked.get());
    }

    private void clickListRow(ListView list, int position) {
        instrumentation.runOnMainSync(() -> list.performItemClick(
                list.getAdapter().getView(position, null, list), position,
                list.getAdapter().getItemId(position)));
        instrumentation.waitForIdleSync();
    }

    private void clickButton(View dialog, int buttonId) {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(buttonId);
            assertNotNull("Dialog button present: " + buttonId, button);
            button.performClick();
        });
        instrumentation.waitForIdleSync();
    }

    private View findRowByLabel(View view, String label) {
        if (view instanceof TextView textView && label.equals(textView.getText().toString())) {
            return (View) textView.getParent();
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findRowByLabel(group.getChildAt(i), label);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static MaterialButton findButton(View view, String text) {
        if (view instanceof MaterialButton button && text.contentEquals(button.getText())) {
            return button;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                MaterialButton found = findButton(group.getChildAt(i), text);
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
}
