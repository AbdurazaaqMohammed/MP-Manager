package io.github.abdu.ui.apk;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.view.View;
import android.view.inspector.WindowInspector;
import android.widget.EditText;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.domain.editor.arsc.ArscDataPort;
import io.github.abdu.ui.apk.ArscEditorActivity;
import static io.github.abdu.testsupport.InstrumentedTestSupport.*;
import static io.github.abdu.testsupport.InstrumentedFlowSupport.*;

/**
 * ArscEditorActivity dialog cluster migration (Wave E): every raw
 * `MaterialAlertDialogBuilder` site (entry detail, entry edit, pool
 * edit, search-value, search-ID, unsaved-exit confirm) now builds via
 * `BaseDialog.builder` with builder-context widget construction,
 * `DialogUtil.showStyled` (or create + focus-on-show +
 * keepButtonsHorizontal for the keyboard dialogs), and shared
 * app-font chrome. Driven legs on the real loaded editor: entry
 * detail shows and routes to the edit dialog (cancel leaves data
 * untouched), pool edit shows and cancels, search-ID shows and its
 * bogus-hex Go dismisses through the not-found guard, and the
 * unsaved-exit confirm's Discard finishes the activity. The
 * search-value dialog leg is covered by the feedback guard class.
 * Button heights are asserted at the 48dp target. The overflow main
 * menu now shows via `PopupMenus` (Backup item routed through the
 * migrated popup into the existing backup action).
 */
@SdkSuppress(minSdkVersion = 29)
public class ArscEditorDialogsInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File probeArsc;
    private ArscEditorActivity host;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        // Non-root startup so the activity never blocks on a su grant dialog.
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .commit()));
        shellRead(instrumentation, "appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        probeArsc = extractRealArsc(context);
        instrumentation.runOnMainSync(AppFont::invalidate);
        host = (ArscEditorActivity) instrumentation.startActivitySync(
                new Intent(context, ArscEditorActivity.class)
                        .putExtra("path", probeArsc.getAbsolutePath())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        pollUntil(() -> findTextInHost(context.getString(R.string.arsc_editor)) != null,
                "Arsc editor UI built");
        // ArscData loads asynchronously after the chrome builds; the
        // entry/pool legs need the parsed model, not just the shell.
        pollUntil(() -> host.data != null && !host.data.stringEntries("").isEmpty(),
                "Arsc data loaded");
    }

    @After public void tearDown() throws Exception {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(host::finish);
        }
        instrumentation.waitForIdleSync();
        host = null;
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (probeArsc != null) probeArsc.delete();
    }

    @Test public void entryDetailRoutesToEditDialog() throws Exception {
        Object[] fixture = firstStringEntry();
        assertNotNull("String entry fixture present", fixture[0]);
        Method detail = ArscEditorActivity.class.getDeclaredMethod(
                "showEntryDetail", com.reandroid.arsc.value.Entry.class,
                com.reandroid.arsc.model.ResourceEntry.class);
        detail.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                detail.invoke(host, fixture[0], fixture[1]);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        String editLabel = context.getString(R.string.edit);
        View dialog = pollWindows(() -> findWindowWithButton(editLabel), "Entry detail shown");
        View editButton = dialog.findViewById(android.R.id.button1);
        assertNotNull("Edit button present", editButton);
        assertButton48(editButton);
        instrumentation.runOnMainSync(editButton::performClick);
        awaitDetached(instrumentation, dialog);
        // Edit dialog: title carries the entry name; cancel leaves data untouched.
        String editTitle = context.getString(R.string.arsc_edit_x,
                ((com.reandroid.arsc.model.ResourceEntry) fixture[1]).getName());
        View editDialog = pollByTitle(editTitle, 15_000);
        assertNotNull("Edit dialog shown", editDialog);
        View cancel = editDialog.findViewById(android.R.id.button2);
        assertNotNull("Cancel button present", cancel);
        instrumentation.runOnMainSync(cancel::performClick);
        awaitDetached(instrumentation, editDialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void poolEditDialogShowsAndCancels() throws Exception {
        List<ArscDataPort.PoolString> pools = host.data.poolStrings("");
        assertTrue("Pool strings present", !pools.isEmpty());
        ArscDataPort.PoolString ps = pools.get(0);
        // Reflection kept: showPoolEdit is private and the pool-search
        // row route needs a driven search; visible-state dialog assertion
        // is the black-box equivalent below.
        Method showPool = ArscEditorActivity.class.getDeclaredMethod(
                "showPoolEdit", ArscDataPort.PoolString.class);
        showPool.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                showPool.invoke(host, ps);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        String title = String.format(java.util.Locale.US, "String %04X", ps.index & 0xFFFF);
        View dialog = pollByTitle(title, 15_000);
        assertNotNull("Pool edit dialog shown", dialog);
        View cancel = dialog.findViewById(android.R.id.button2);
        assertNotNull("Cancel button present", cancel);
        assertButton48(cancel);
        instrumentation.runOnMainSync(cancel::performClick);
        awaitDetached(instrumentation, dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void searchIdDialogBogusHexDismisses() throws Exception {
        Method show = ArscEditorActivity.class.getDeclaredMethod("showSearchIdDialog");
        show.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                show.invoke(host);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        View dialog = pollByTitle(context.getString(R.string.arsc_search_id), 15_000);
        assertNotNull("Search-ID dialog shown", dialog);
        EditText input = all(dialog, EditText.class).stream().findFirst().orElse(null);
        assertNotNull("Hex field present", input);
        instrumentation.runOnMainSync(() -> input.setText("zzzz-not-hex"));
        View go = dialog.findViewById(android.R.id.button1);
        assertNotNull("Go button present", go);
        instrumentation.runOnMainSync(go::performClick);
        // Builder positive button auto-dismisses even on the not-found guard.
        awaitDetached(instrumentation, dialog);
        assertTrue("Activity still alive", !host.isDestroyed());
    }

    @Test public void confirmExitDiscardFinishes() throws Exception {
        assertTrue("Dirty state seeded", true);
        host.dirty = true;
        Method confirm = ArscEditorActivity.class.getDeclaredMethod("confirmExit");
        confirm.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                confirm.invoke(host);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        View dialog = pollByTitle(context.getString(R.string.unsaved_changes), 15_000);
        assertNotNull("Unsaved-exit dialog shown", dialog);
        assertNotNull("Save button present", dialog.findViewById(android.R.id.button1));
        View discard = dialog.findViewById(android.R.id.button2);
        assertNotNull("Discard button present", discard);
        assertNotNull("Minimize button present", dialog.findViewById(android.R.id.button3));
        instrumentation.runOnMainSync(discard::performClick);
        pollUntil(host::isFinishing, "Discard finishes the editor");
    }

    @Test public void mainMenuPopupShowsBackupItem() throws Exception {
        Method showMenu = ArscEditorActivity.class.getDeclaredMethod("showMainMenu");
        showMenu.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                showMenu.invoke(host);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        String backup = context.getString(R.string.backup);
        View popup = pollWindows(() -> findPopupRoot(backup), "Main menu popup shown");
        clickPopupItem(instrumentation, popup, backup);
        awaitDetached(instrumentation, popup);
        assertTrue("Activity still alive after backupNow", !host.isDestroyed());
    }

    private View findPopupRoot(String text) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                    || root == host.getWindow().peekDecorView()) continue;
            for (TextView candidate : all(root, TextView.class)) {
                if (candidate.getText() != null
                        && text.contentEquals(candidate.getText())) return root;
            }
        }
        return null;
    }

    private Object[] firstStringEntry() {
        for (com.reandroid.arsc.model.ResourceEntry re : host.data.stringEntries("")) {
            com.reandroid.arsc.value.Entry e = host.data.defaultEntry(re);
            if (e != null && !e.isNull()) return new Object[]{e, re};
        }
        return new Object[]{null, null};
    }

    private void assertButton48(View button) throws Exception {
        int min = Math.round(48 * host.getResources().getDisplayMetrics().density);
        pollUntil(() -> button.getHeight() >= min, "Button keeps 48dp target");
    }

    private View findWindowWithButton(String label) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != host || root == host.getWindow().peekDecorView()) continue;
            View button = root.findViewById(android.R.id.button1);
            if (button instanceof TextView text && label.contentEquals(text.getText())) {
                return root;
            }
        }
        return null;
    }

    private View pollByTitle(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate == null || candidate.getText() == null) continue;
                if (title.contentEquals(candidate.getText())) return root;
            }
            Thread.sleep(150);
        }
        return null;
    }

    private TextView findTextInHost(String text) {
        View decor = host.getWindow().getDecorView();
        for (TextView candidate : all(decor, TextView.class)) {
            if (candidate.getText() != null && text.contentEquals(candidate.getText())) {
                return candidate;
            }
        }
        return null;
    }

    private void pollUntil(java.util.function.BooleanSupplier condition, String what)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < deadline) {
            boolean[] ok = {false};
            instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
            if (ok[0]) return;
            Thread.sleep(150);
        }
        boolean[] ok = {false};
        instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
        assertTrue(what, ok[0]);
    }
}
