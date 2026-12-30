package io.github.abdurazaaqmohammed.ui.system.linux;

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

    @SuppressWarnings("unchecked") private static <T> T field(Object object, String name) {
        try {
            Field field = object.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return (T) field.get(object);
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
}
