package io.github.abdu.ui.system.linux;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import android.app.Instrumentation;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.PopupMenu;
import androidx.test.platform.app.InstrumentationRegistry;
import io.github.abdurazaaqmohammed.MPManager.R;
import org.junit.Before;
import org.junit.Test;
import java.lang.reflect.Field;
import io.github.abdu.ui.system.linux.CortexShellActivity;
import io.github.abdu.ui.system.linux.CortexTerminalStore;

/** Tests terminal controls without installing Linux or sending shell commands. */
public class CortexShellUiInstrumentedTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;

    @Before public void isolatedPackageOnly() {
        context = instrumentation.getTargetContext();
        assertTrue(context.getPackageName().endsWith(".editorregression"));
    }

    private HostSession launch() {
        HostSession scenario = new HostSession((CortexShellActivity) instrumentation.startActivitySync(
                new Intent(context, CortexShellActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
        instrumentation.waitForIdleSync();
        scenario.onActivity(this::dismissInstall);
        return scenario;
    }

    private final class HostSession implements AutoCloseable {
        private CortexShellActivity activity;

        HostSession(CortexShellActivity activity) { this.activity = activity; }

        void onActivity(java.util.function.Consumer<CortexShellActivity> action) {
            instrumentation.runOnMainSync(() -> action.accept(activity));
        }

        void recreate() {
            Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                    CortexShellActivity.class.getName(), null, false);
            try {
                instrumentation.runOnMainSync(() -> activity.recreate());
                android.app.Activity restored = monitor.waitForActivityWithTimeout(15000);
                assertNotNull("Recreated terminal did not launch", restored);
                activity = (CortexShellActivity) restored;
                instrumentation.waitForIdleSync();
            } finally {
                instrumentation.removeMonitor(monitor);
            }
        }

        @Override public void close() {
            instrumentation.runOnMainSync(() -> activity.finish());
            instrumentation.waitForIdleSync();
        }
    }

    private void dismissInstall(CortexShellActivity host) {
        AlertDialog dialog = field(host, "installPrompt");
        if (dialog != null) dialog.dismiss();
        assertFalse(host.isFinishing());
    }

    @Test public void draftAndSelectionSurviveRecreation() {
        try (HostSession scenario = launch()) {
            scenario.onActivity(host -> {
                EditText input = host.findViewById(R.id.cortex_command);
                input.setText("unsent draft");
                input.setSelection(2, 6);
            });
            scenario.recreate();
            scenario.onActivity(host -> {
                dismissInstall(host);
                EditText input = host.findViewById(R.id.cortex_command);
                assertEquals("unsent draft", input.getText().toString());
                assertEquals(2, input.getSelectionStart());
                assertEquals(6, input.getSelectionEnd());
            });
        }
    }

    @Test public void menuClearAndInputClearHaveSeparateEffects() {
        try (HostSession scenario = launch()) {
            scenario.onActivity(host -> {
                EditText input = host.findViewById(R.id.cortex_command);
                input.setEnabled(true);
                input.setText("keep draft");
                CortexTerminalStore.get().appendText("terminal output\n");
                host.onOutputReady();
                host.showTopMenu();
                PopupMenu menu = field(host, "menuPopup");
                assertTrue(menu.getMenu().performIdentifierAction(3, 0));
                assertEquals("keep draft", input.getText().toString());
                assertEquals("", ((TextView) host.findViewById(R.id.cortex_output)).getText().toString());
                host.findViewById(R.id.cortex_clear).performClick();
                assertEquals("", input.getText().toString());
                assertEquals("", CortexTerminalStore.get().terminal().draft);
            });
        }
    }

    @Test public void clipboardReplacesSelectionAndBlockNeedsConfirmation() {
        try (HostSession scenario = launch()) {
            scenario.onActivity(host -> {
                EditText input = host.findViewById(R.id.cortex_command);
                input.setText("abcXYZdef");
                input.setSelection(3, 6);
                ClipboardManager clipboard = (ClipboardManager) host.getSystemService(Context.CLIPBOARD_SERVICE);
                ClipData previous = clipboard.getPrimaryClip();
                try {
                    clipboard.setPrimaryClip(ClipData.newPlainText("test", "replacement\n"));
                    host.findViewById(R.id.cortex_paste).performClick();
                    assertEquals("abcreplacementdef", input.getText().toString());
                    clipboard.setPrimaryClip(ClipData.newPlainText("test", "first\r\nsecond\n"));
                    host.findViewById(R.id.cortex_paste).performClick();
                    AlertDialog dialog = field(host, "pastePrompt");
                    assertNotNull(dialog);
                    assertTrue(dialog.isShowing());
                    assertEquals("abcreplacementdef", input.getText().toString());
                    dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
                } finally {
                    clipboard.setPrimaryClip(previous == null ? ClipData.newPlainText("", "") : previous);
                }
            });
            instrumentation.waitForIdleSync();
            scenario.onActivity(host -> assertNull(field(host, "pendingPaste")));
        }
    }

    @Test public void repeatStopsOnTouchCancelAndTargetsMeetMinimum() {
        try (HostSession scenario = launch()) {
            scenario.onActivity(host -> {
                EditText input = host.findViewById(R.id.cortex_command);
                input.setEnabled(true);
                input.setText("abcdef");
                input.setSelection(6);
                View key = host.findViewById(R.id.cortex_key_left);
                key.performLongClick();
                assertEquals(5, input.getSelectionStart());
                MotionEvent event = MotionEvent.obtain(0, 0, MotionEvent.ACTION_CANCEL, 1, 1, 0);
                key.dispatchTouchEvent(event);
                event.recycle();
                int minimum = Math.round(48 * host.getResources().getDisplayMetrics().density);
                int[] ids = {R.id.cortex_back, R.id.cortex_menu_more, R.id.cortex_send, R.id.cortex_key_left};
                for (int id : ids) assertTrue(host.findViewById(id).getHeight() >= minimum);
            });
            instrumentation.waitForIdleSync();
            scenario.onActivity(host -> assertEquals(5,
                    ((EditText) host.findViewById(R.id.cortex_command)).getSelectionStart()));
        }
    }

    @Test public void fontPreviewDismissAndCommitPreservePreference() {
        android.content.SharedPreferences prefs = context.getSharedPreferences("cortex_terminal", 0);
        String key = "cortex_terminal_font_size";
        boolean had = prefs.contains(key);
        int previous = prefs.getInt(key, 12);
        prefs.edit().putInt(key, 12).commit();
        try (HostSession scenario = launch()) {
            scenario.onActivity(host -> {
                host.showTopMenu();
                PopupMenu menu = field(host, "menuPopup");
                menu.getMenu().performIdentifierAction(4, 0);
                AlertDialog dialog = field(host, "fontPrompt");
                android.view.ViewGroup slot = dialog.findViewById(R.id.cortex_font_slider);
                com.google.android.material.slider.Slider slider =
                        (com.google.android.material.slider.Slider) slot.getChildAt(0);
                moveSlider(slider, 18);
                assertEquals(18, (int) field(host, "fontSizeSp"));
                assertEquals(12, prefs.getInt(key, 0));
                dialog.cancel();
            });
            instrumentation.waitForIdleSync();
            scenario.onActivity(host -> {
                assertEquals(12, (int) field(host, "fontSizeSp"));
                host.showTopMenu();
                PopupMenu menu = field(host, "menuPopup");
                menu.getMenu().performIdentifierAction(4, 0);
                AlertDialog dialog = field(host, "fontPrompt");
                android.view.ViewGroup slot = dialog.findViewById(R.id.cortex_font_slider);
                moveSlider((com.google.android.material.slider.Slider) slot.getChildAt(0), 16);
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            });
            scenario.recreate();
            scenario.onActivity(host -> {
                dismissInstall(host);
                assertEquals(16, (int) field(host, "fontSizeSp"));
                assertEquals(16, prefs.getInt(key, 0));
            });
        } finally {
            if (had) prefs.edit().putInt(key, previous).commit();
            else prefs.edit().remove(key).commit();
        }
    }

    @Test public void finalOutputRendersWhileReadingScrollback() {
        try (HostSession scenario = launch()) {
            scenario.onActivity(host -> {
                CortexTerminalStore store = CortexTerminalStore.get();
                store.clear();
                StringBuilder lines = new StringBuilder();
                for (int i = 0; i < 100; i++) lines.append("row ").append(i).append('\n');
                store.terminal().consume(lines, '\u0001');
                host.onOutputReady();
            });
            instrumentation.waitForIdleSync();
            scenario.onActivity(host -> {
                androidx.core.widget.NestedScrollView scroll = host.findViewById(R.id.cortex_output_scroll);
                scroll.scrollTo(0, 0);
                TextView output = host.findViewById(R.id.cortex_output);
                assertTrue(output.getHeight() > scroll.getHeight() * 2);
                CortexTerminalStore.get().terminal().consume("FINAL_OUTPUT", '\u0001');
                host.onOutputReady();
                assertTrue(output.getText().toString().endsWith("FINAL_OUTPUT"));
                assertEquals(0, scroll.getScrollY());
            });
        }
    }

    private static void moveSlider(com.google.android.material.slider.Slider slider, int value) {
        slider.setValue(value - 1);
        slider.setFocusedThumbIndex(0);
        slider.onKeyDown(android.view.KeyEvent.KEYCODE_DPAD_RIGHT,
                new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN,
                        android.view.KeyEvent.KEYCODE_DPAD_RIGHT));
    }

    @SuppressWarnings("unchecked") private static <T> T field(Object object, String name) {
        try {
            Field field = object.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return (T) field.get(object);
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
}
