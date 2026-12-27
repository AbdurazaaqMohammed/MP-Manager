package io.github.abdurazaaqmohammed.feature.database.kv;

import io.github.abdurazaaqmohammed.ui.database.KeyValueViewerActivity;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.ListView;
import android.widget.TextView;

import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.iq80.leveldb.Options;
import org.iq80.leveldb.impl.Iq80DBFactory;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.MPManager.R;

/**
 * Key-value entry form (§8.180, #162 KV surface): shared BaseDialog
 * construction with MpFields outlined key/value fields and hex checkbox
 * in builder context. Drives the real viewer on a LevelDB fixture:
 * add-entry insert (empty-key error keeps the form open), then cell-click
 * edit updates the value — both verified in the database after write-back.
 */
@SdkSuppress(minSdkVersion = 29)
public class KeyValueEntryFormInstrumentedTest {

    private final Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private KeyValueViewerActivity host;
    private File fixture;
    private File fixtureDir;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        fixtureDir = new File(context.getCacheDir(), "kv-entry-form-fixture");
        deleteTree(fixtureDir);
        assertTrue(fixtureDir.mkdirs());
        fixture = new File(fixtureDir, "level");
        Options options = new Options().createIfMissing(true);
        try (org.iq80.leveldb.DB db = Iq80DBFactory.factory.open(fixture, options)) {
            db.put("alpha".getBytes(StandardCharsets.UTF_8),
                    "one".getBytes(StandardCharsets.UTF_8));
            db.put("beta".getBytes(StandardCharsets.UTF_8),
                    "two".getBytes(StandardCharsets.UTF_8));
        }

        Intent intent = new Intent(context, KeyValueViewerActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra(KeyValueViewerActivity.EXTRA_DB_PATH, fixture.getAbsolutePath())
                .putExtra(KeyValueViewerActivity.EXTRA_ORIGINAL_PATH, fixture.getAbsolutePath());
        host = (KeyValueViewerActivity) instrumentation.startActivitySync(intent);
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
        deleteTree(fixtureDir);
    }

    @Test public void entryFormInsertEmptyKeyErrorAndEdit() throws Exception {
        pollTextInDecor("alpha", 30_000);

        // --- Insert ---
        View addButton = pollByContentDescription(
                context.getString(R.string.database_add_entry), 30_000);
        assertNotNull("Add-entry button present", addButton);
        instrumentation.runOnMainSync(addButton::performClick);
        instrumentation.waitForIdleSync();

        View dialog = pollDialog(context.getString(R.string.database_add_entry), 30_000);
        assertNotNull("Add-entry dialog shown", dialog);
        TextInputLayout keyLayout = findLayoutByHint(dialog,
                context.getString(R.string.database_key));
        TextInputLayout valueLayout = findLayoutByHint(dialog,
                context.getString(R.string.database_value));
        assertNotNull("Key outlined field present", keyLayout);
        assertNotNull("Value outlined field present", valueLayout);
        assertEquals("Key field outlined",
                TextInputLayout.BOX_BACKGROUND_OUTLINE,
                keyLayout.getBoxBackgroundMode());
        TextInputEditText valueInput = (TextInputEditText) valueLayout.getEditText();
        assertSame("Monospace value input", Typeface.MONOSPACE, valueInput.getTypeface());
        assertTrue("Value min lines preserved: " + valueInput.getMinLines(),
                valueInput.getMinLines() >= 3);

        MaterialCheckBox hexBox = findCheckBoxByText(dialog,
                context.getString(R.string.database_hex));
        assertNotNull("Hex checkbox present", hexBox);
        int min48 = Math.round(48 * host.getResources().getDisplayMetrics().density);
        pollHeightAtLeast(hexBox, min48, 10_000);

        // Empty key: error dialog over the still-open form.
        clickButton(dialog, android.R.id.button1);
        View error = pollDialog(context.getString(R.string.database_kv_title), 30_000);
        assertNotNull("Empty-key error dialog shown", error);
        clickButton(error, android.R.id.button1);
        assertTrue("Error dialog dismissed on OK",
                pollDialog(context.getString(R.string.database_kv_title), 5_000) == null);
        assertNotNull("Entry form still open after empty-key error",
                pollDialog(context.getString(R.string.database_add_entry), 10_000));

        instrumentation.runOnMainSync(() -> {
            keyLayout.getEditText().setText("delta");
            valueInput.setText("four");
        });
        clickButton(dialog, android.R.id.button1);
        assertTrue("Add-entry dialog dismissed on save",
                pollDialog(context.getString(R.string.database_add_entry), 5_000) == null);
        clickSaveButton();
        // Verify via the grid, not an engine read of the fixture: opening
        // the original read-write between saves mutates its bytes and
        // trips the next save's fingerprint check (cf. §8.168).
        pollTextInDecor("delta", 30_000);
        pollTextInDecor("four", 15_000);
        dismissSavedDialogIfPresent();

        // --- Edit via cell click (listener is on the row) ---
        TextView betaCell = pollTextView("beta", 15_000);
        assertNotNull("Beta cell rendered", betaCell);
        instrumentation.runOnMainSync(() -> {
            View current = betaCell;
            while (current != null && !(current instanceof android.widget.TableRow)) {
                current = current.getParent() instanceof View parent ? parent : null;
            }
            assertNotNull("Beta row ancestor", current);
            current.performClick();
        });
        instrumentation.waitForIdleSync();
        View editDialog = pollDialog(context.getString(R.string.database_edit_entry), 30_000);
        if (editDialog == null) {
            throw new AssertionError("Edit-entry dialog shown; windows: " + dumpWindowTitles());
        }
        TextInputLayout editValue = findLayoutByHint(editDialog,
                context.getString(R.string.database_value));
        assertNotNull("Edit value field present", editValue);
        assertEquals("Value seeded from cell", "two",
                editValue.getEditText().getText().toString());
        instrumentation.runOnMainSync(() -> editValue.getEditText().setText("dos"));
        clickButton(editDialog, android.R.id.button1);
        assertTrue("Edit dialog dismissed on save",
                pollDialog(context.getString(R.string.database_edit_entry), 5_000) == null);
        clickSaveButton();
        // Wait for the Saved confirmation before reading the fixture back:
        // polling during the write-back races the LevelDB lock/swap.
        dismissSavedDialogIfPresent();
        pollDatabaseEntry("beta", "dos", 30_000);
    }

    private String dumpWindowMessages() {
        StringBuilder out = new StringBuilder();
        for (View root : WindowInspector.getGlobalWindowViews()) {
            View messageView = root.findViewById(android.R.id.message);
            if (messageView instanceof TextView textView) {
                out.append(" [message=").append(textView.getText()).append("]");
            }
        }
        return out.toString();
    }

    private String dumpWindowTitles() {
        StringBuilder out = new StringBuilder();
        for (View root : WindowInspector.getGlobalWindowViews()) {
            View titleView = root.findViewById(androidx.appcompat.R.id.alertTitle);
            out.append("[title=")
                    .append(titleView instanceof TextView t ? t.getText() : null)
                    .append(" owner=").append(ownerActivity(root)).append("] ");
        }
        return out.toString();
    }

    private void dismissSavedDialogIfPresent() throws Exception {
        View saved = pollDialog(context.getString(R.string.database_saved), 5_000);
        if (saved != null) {
            clickButton(saved, android.R.id.button1);
            assertTrue("Saved dialog dismissed on OK",
                    pollDialog(context.getString(R.string.database_saved), 5_000) == null);
        }
    }

    /**
     * Search field (§8.181): MpFields outlined construction preserves hint,
     * start search icon and clear-text end icon; typing filters by key
     * prefix (no-match hides all rows) and clearing restores them.
     */
    @Test public void searchFieldFiltersByPrefixAndPreservesIcons() throws Exception {
        TextInputLayout search = pollSearchLayout(30_000);
        assertNotNull("Search field present", search);
        assertEquals("Search hint",
                context.getString(R.string.database_prefix_hint),
                search.getHint() == null ? null : search.getHint().toString());
        assertEquals("Search field outlined",
                TextInputLayout.BOX_BACKGROUND_OUTLINE,
                search.getBoxBackgroundMode());
        assertNotNull("Search start icon preserved", search.getStartIconDrawable());
        assertEquals("Clear-text end icon preserved",
                TextInputLayout.END_ICON_CLEAR_TEXT, search.getEndIconMode());
        assertTrue("Search edit is TextInputEditText",
                search.getEditText() instanceof TextInputEditText);

        pollTextInDecor("alpha", 15_000);
        pollTextInDecor("beta", 15_000);

        instrumentation.runOnMainSync(() -> search.getEditText().setText("alp"));
        pollTextInDecor("alpha", 15_000);
        pollTextAbsentInDecor("beta", 15_000);

        instrumentation.runOnMainSync(() -> search.getEditText().setText("zzz-no-match"));
        pollTextAbsentInDecor("alpha", 15_000);

        instrumentation.runOnMainSync(() -> search.getEditText().setText(""));
        pollTextInDecor("alpha", 15_000);
        pollTextInDecor("beta", 15_000);
    }

    private TextInputLayout pollSearchLayout(long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        String hint = context.getString(R.string.database_prefix_hint);
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<TextInputLayout> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                View decor = host.getWindow().getDecorView();
                found.set(findLayoutByHint(decor, hint));
            });
            if (found.get() != null) return found.get();
            Thread.sleep(250);
        }
        return null;
    }

    private static TextInputLayout findLayoutByHint(View view, String hint) {
        if (view instanceof TextInputLayout layout && layout.getHint() != null
                && hint.contentEquals(layout.getHint())) {
            return layout;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextInputLayout found = findLayoutByHint(group.getChildAt(i), hint);
                if (found != null) return found;
            }
        }
        return null;
    }

    private void pollTextAbsentInDecor(String text, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Boolean> present = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() -> {
                View decor = host.getWindow().getDecorView();
                TextView candidate = findTextViewContaining(decor, text);
                present.set(candidate != null && candidate.isShown());
            });
            if (Boolean.FALSE.equals(present.get())) return;
            Thread.sleep(250);
        }
        throw new AssertionError("Text still rendered: " + text);
    }

    /**
     * Entry context menu (§8.182): shared construction, exact item set,
     * Edit dispatch into the §8.180 entry form, Delete dispatch into the
     * migrated confirmation — Cancel keeps the entry, confirming deletes
     * it and the toolbar Save write-back persists the deletion.
     */
    @Test public void entryMenuEditAndDeleteDispatch() throws Exception {
        // Edit dispatch: menu → Edit entry → form → Cancel.
        View menu = openEntryMenu("beta");
        ListView menuList = find(menu, ListView.class);
        assertNotNull("Entry menu list present", menuList);
        java.util.List<String> items = new java.util.ArrayList<>();
        instrumentation.runOnMainSync(() -> {
            for (int i = 0; i < menuList.getAdapter().getCount(); i++) {
                items.add(String.valueOf(menuList.getAdapter().getItem(i)));
            }
        });
        assertEquals("Entry menu items",
                java.util.Arrays.asList(
                        context.getString(R.string.database_edit_entry),
                        context.getString(R.string.database_delete_entry)),
                items);
        clickListItem(menuList, 0);
        View editDialog = pollDialog(
                context.getString(R.string.database_edit_entry), 30_000);
        assertNotNull("Edit-entry form opened via menu dispatch", editDialog);
        clickButton(editDialog, android.R.id.button2);
        assertTrue("Edit form dismissed on Cancel",
                pollDialog(context.getString(R.string.database_edit_entry), 5_000) == null);

        // Delete dispatch → confirmation → Cancel keeps the entry.
        View confirm = openDeleteConfirmation();
        TextView message = confirm.findViewById(android.R.id.message);
        assertNotNull("Delete confirmation message present", message);
        assertTrue("Delete message names the key: " + message.getText(),
                message.getText().toString().contains("beta"));
        clickButton(confirm, android.R.id.button2);
        assertTrue("Confirmation dismissed on Cancel",
                pollDialog(context.getString(R.string.database_delete_entry_title), 5_000) == null);
        pollTextInDecor("beta", 10_000);

        // Delete dispatch → confirm → entry gone, write-back persists.
        View confirm2 = openDeleteConfirmation();
        View deleteButton = confirm2.findViewById(android.R.id.button1);
        assertNotNull("Delete button present", deleteButton);
        assertEquals("Delete button label",
                context.getString(R.string.database_delete_entry),
                ((TextView) deleteButton).getText().toString());
        clickButton(confirm2, android.R.id.button1);
        assertTrue("Confirmation dismissed on Delete",
                pollDialog(context.getString(R.string.database_delete_entry_title), 5_000) == null);
        pollTextAbsentInDecor("beta", 15_000);
        clickSaveButton();
        // Wait for the Saved confirmation before reading the fixture back:
        // polling during write-back races the LevelDB lock/swap and can
        // trip the save fingerprint check (cf. §8.168).
        View saved = pollDialog(context.getString(R.string.database_saved), 30_000);
        assertNotNull("Saved dialog shown after delete save", saved);
        clickButton(saved, android.R.id.button1);
        assertTrue("Saved dialog dismissed on OK",
                pollDialog(context.getString(R.string.database_saved), 5_000) == null);
        pollDatabaseEntryAbsent("beta", 30_000);
        pollDatabaseEntry("alpha", "one", 15_000);
    }

    /**
     * Save-flow dialogs (§8.183): dirty via an entry edit, toolbar Save
     * shows the non-cancelable saving dialog (collector thread polls for
     * its title during the fast save) then the migrated Saved dialog;
     * write-back verified in DB. A second dirty edit + toolbar back shows
     * the leave confirmation — Keep editing retains dirty state, Discard
     * initiates finish.
     */
    @Test public void saveFlowProgressSavedAndDiscardConfirmation() throws Exception {
        editBetaValue("dos");

        java.util.concurrent.atomic.AtomicBoolean seenSaving =
                new java.util.concurrent.atomic.AtomicBoolean(false);
        java.util.concurrent.atomic.AtomicBoolean stop =
                new java.util.concurrent.atomic.AtomicBoolean(false);
        String savingTitle = context.getString(R.string.database_saving);
        Thread collector = new Thread(() -> {
            while (!stop.get()) {
                for (View root : WindowInspector.getGlobalWindowViews()) {
                    if (ownerActivity(root) != host) continue;
                    if (containsText(root, savingTitle)) {
                        seenSaving.set(true);
                    }
                }
                try {
                    Thread.sleep(25);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }, "kv-saving-collector");
        collector.start();
        try {
            clickSaveButton();
            View saved = pollDialog(context.getString(R.string.database_saved), 30_000);
            assertNotNull("Saved dialog shown", saved);
            TextView savedMessage = saved.findViewById(android.R.id.message);
            assertNotNull("Saved message present", savedMessage);
            assertTrue("Saved message non-empty",
                    savedMessage.getText().length() > 0);
            clickButton(saved, android.R.id.button1);
            assertTrue("Saved dialog dismissed on OK",
                    pollDialog(context.getString(R.string.database_saved), 5_000) == null);
        } finally {
            stop.set(true);
            collector.join(5_000);
        }
        assertTrue("Saving progress dialog appeared during save", seenSaving.get());
        pollDatabaseEntry("beta", "dos", 15_000);

        // Dirty again → leave confirmation → Keep editing retains dirty.
        editBetaValue("tres");
        assertTrue("Dirty save enabled after second edit", pollSaveEnabled(15_000));
        clickToolbarBack();
        View leave = pollDialog(context.getString(R.string.sqlite_leave_title), 30_000);
        assertNotNull("Leave confirmation shown", leave);
        TextView leaveMessage = leave.findViewById(android.R.id.message);
        assertNotNull("Leave message present", leaveMessage);
        assertEquals("Leave message",
                context.getString(R.string.sqlite_leave_message),
                leaveMessage.getText().toString());
        clickButton(leave, android.R.id.button3);
        assertTrue("Leave dialog dismissed on Keep editing",
                pollDialog(context.getString(R.string.sqlite_leave_title), 5_000) == null);
        assertTrue("Still dirty (save enabled) after Keep editing",
                pollSaveEnabled(10_000));

        // Back again → Discard → finish initiated.
        clickToolbarBack();
        View leave2 = pollDialog(context.getString(R.string.sqlite_leave_title), 30_000);
        assertNotNull("Leave confirmation shown again", leave2);
        clickButton(leave2, android.R.id.button2);
        pollFinishingOrDestroyed(15_000);
    }

    /**
     * Open-failure + shared error dialog (§8.184): a missing store folder
     * lands on the migrated open-failure dialog (OK initiates finish);
     * the entry-form empty-key error (§8.180 test, same class) exercises
     * the migrated {@code showError} construction.
     */
    @Test public void openFailureDialogFinishesOnOk() throws Exception {
        instrumentation.runOnMainSync(() -> host.finish());
        instrumentation.waitForIdleSync();
        pollFinishingOrDestroyed(15_000);
        File missing = new File(fixtureDir, "missing-level");
        Intent intent = new Intent(context, KeyValueViewerActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra(KeyValueViewerActivity.EXTRA_DB_PATH, missing.getAbsolutePath())
                .putExtra(KeyValueViewerActivity.EXTRA_ORIGINAL_PATH, missing.getAbsolutePath());
        host = (KeyValueViewerActivity) instrumentation.startActivitySync(intent);
        instrumentation.waitForIdleSync();

        View dialog = pollDialog(context.getString(R.string.database_kv_title), 30_000);
        assertNotNull("Open-failure dialog shown", dialog);
        TextView message = dialog.findViewById(android.R.id.message);
        assertNotNull("Open-failure message present", message);
        assertTrue("Open-failure message names the missing folder: " + message.getText(),
                message.getText().toString().contains("Store folder not found"));
        clickButton(dialog, android.R.id.button1);
        pollFinishingOrDestroyed(15_000);
    }

    /**
     * Programmatic chrome text (§8.185): the viewer's info/readonly/empty
     * status views and key/value headers are created in Java and bypass
     * the app-font inflater factory, so they take the app font via
     * {@code AppFont.applyTo} (bold headers keep their style; pager digits
     * and data cells intentionally stay monospace). With no custom app
     * font the views keep the system default; with one selected they
     * take it (host relaunched per phase, pref cleared afterwards).
     */
    @Test public void programmaticChromeTextUsesAppFont() throws Exception {
        androidx.preference.PreferenceManager.getDefaultSharedPreferences(context)
                .edit().remove(io.github.abdurazaaqmohammed.ui.common.util.AppFont.PREF_KEY)
                .commit();
        relaunchFixtureHost();
        pollTextInDecor("alpha", 30_000);
        assertSame("Info view default typeface without custom font",
                Typeface.DEFAULT, textViewField("infoView").getTypeface());
        assertSame("Readonly view default typeface without custom font",
                Typeface.DEFAULT, textViewField("readonlyView").getTypeface());
        assertSame("Empty view default typeface without custom font",
                Typeface.DEFAULT, textViewField("emptyView").getTypeface());
        assertSame("Key header keeps default bold without custom font",
                Typeface.DEFAULT_BOLD, headerTextView(0).getTypeface());

        File fontFile = new File(fixtureDir, "chrome-font.ttf");
        try (java.io.InputStream in = context.getAssets().open("fonts/mono.ttf");
             java.io.OutputStream out = java.nio.file.Files.newOutputStream(fontFile.toPath())) {
            in.transferTo(out);
        }
        androidx.preference.PreferenceManager.getDefaultSharedPreferences(context)
                .edit().putString(
                        io.github.abdurazaaqmohammed.ui.common.util.AppFont.PREF_KEY,
                        fontFile.getAbsolutePath())
                .commit();
        try {
            relaunchFixtureHost();
            pollTextInDecor("alpha", 30_000);
            assertTrue("Info view uses custom app font",
                    textViewField("infoView").getTypeface() != Typeface.DEFAULT);
            assertTrue("Readonly view uses custom app font",
                    textViewField("readonlyView").getTypeface() != Typeface.DEFAULT);
            assertTrue("Empty view uses custom app font",
                    textViewField("emptyView").getTypeface() != Typeface.DEFAULT);
            TextView keyHeader = headerTextView(0);
            assertEquals("Key header keeps bold style with custom font",
                    Typeface.BOLD, keyHeader.getTypeface().getStyle());
            assertTrue("Key header uses custom app font",
                    keyHeader.getTypeface() != Typeface.DEFAULT_BOLD);
            TextView valueHeader = headerTextView(1);
            assertEquals("Value header keeps bold style with custom font",
                    Typeface.BOLD, valueHeader.getTypeface().getStyle());
            assertTrue("Value header uses custom app font",
                    valueHeader.getTypeface() != Typeface.DEFAULT_BOLD);
        } finally {
            androidx.preference.PreferenceManager.getDefaultSharedPreferences(context)
                    .edit().remove(
                            io.github.abdurazaaqmohammed.ui.common.util.AppFont.PREF_KEY)
                    .commit();
            fontFile.delete();
        }
    }

    private void relaunchFixtureHost() throws Exception {
        instrumentation.runOnMainSync(() -> host.finish());
        instrumentation.waitForIdleSync();
        pollFinishingOrDestroyed(15_000);
        Intent intent = new Intent(context, KeyValueViewerActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra(KeyValueViewerActivity.EXTRA_DB_PATH, fixture.getAbsolutePath())
                .putExtra(KeyValueViewerActivity.EXTRA_ORIGINAL_PATH, fixture.getAbsolutePath());
        host = (KeyValueViewerActivity) instrumentation.startActivitySync(intent);
        instrumentation.waitForIdleSync();
    }

    private TextView textViewField(String name) throws Exception {
        AtomicReference<TextView> value = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            try {
                java.lang.reflect.Field field =
                        KeyValueViewerActivity.class.getDeclaredField(name);
                field.setAccessible(true);
                value.set((TextView) field.get(host));
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        return value.get();
    }

    private TextView headerTextView(int index) throws Exception {
        AtomicReference<TextView> value = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            try {
                java.lang.reflect.Field field =
                        KeyValueViewerActivity.class.getDeclaredField("headerTable");
                field.setAccessible(true);
                ViewGroup table = (ViewGroup) field.get(host);
                ViewGroup row = (ViewGroup) table.getChildAt(0);
                value.set((TextView) row.getChildAt(index));
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
        return value.get();
    }

    private void editBetaValue(String newValue) throws Exception {
        TextView betaCell = pollTextView("beta", 30_000);
        assertNotNull("Beta cell rendered", betaCell);
        instrumentation.runOnMainSync(() -> {
            View current = betaCell;
            while (current != null && !(current instanceof android.widget.TableRow)) {
                current = current.getParent() instanceof View parent ? parent : null;
            }
            assertNotNull("Beta row ancestor", current);
            current.performClick();
        });
        instrumentation.waitForIdleSync();
        View editDialog = pollDialog(context.getString(R.string.database_edit_entry), 30_000);
        assertNotNull("Edit-entry dialog shown", editDialog);
        TextInputLayout editValue = findLayoutByHint(editDialog,
                context.getString(R.string.database_value));
        assertNotNull("Edit value field present", editValue);
        instrumentation.runOnMainSync(() -> editValue.getEditText().setText(newValue));
        clickButton(editDialog, android.R.id.button1);
        assertTrue("Edit dialog dismissed on save",
                pollDialog(context.getString(R.string.database_edit_entry), 5_000) == null);
    }

    private void clickToolbarBack() throws Exception {
        long deadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<View> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                View decor = host.getWindow().getDecorView();
                com.google.android.material.appbar.MaterialToolbar toolbar =
                        find(decor, com.google.android.material.appbar.MaterialToolbar.class);
                if (toolbar != null) {
                    found.set(find(toolbar, android.widget.ImageButton.class));
                }
            });
            if (found.get() != null) {
                instrumentation.runOnMainSync(() -> found.get().performClick());
                instrumentation.waitForIdleSync();
                return;
            }
            Thread.sleep(250);
        }
        throw new AssertionError("Toolbar back affordance not found");
    }

    private boolean pollSaveEnabled(long timeoutMs) throws Exception {
        String saveLabel = context.getString(R.string.save);
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<View> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                View decor = host.getWindow().getDecorView();
                View button = findSaveButton(decor, saveLabel);
                if (button != null && button.isEnabled()) found.set(button);
            });
            if (found.get() != null) return true;
            Thread.sleep(250);
        }
        return false;
    }

    private void pollFinishingOrDestroyed(long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Boolean> done = new AtomicReference<>(false);
            instrumentation.runOnMainSync(() ->
                    done.set(host.isFinishing() || host.isDestroyed()));
            if (Boolean.TRUE.equals(done.get())) return;
            Thread.sleep(250);
        }
        throw new AssertionError("Activity did not begin finishing after Discard");
    }

    private View openDeleteConfirmation() throws Exception {
        View menu = openEntryMenu("beta");
        ListView list = find(menu, ListView.class);
        assertNotNull("Entry menu list present", list);
        clickListItem(list, 1);
        View confirm = pollDialog(
                context.getString(R.string.database_delete_entry_title), 30_000);
        assertNotNull("Delete confirmation shown", confirm);
        return confirm;
    }

    private View openEntryMenu(String cellText) throws Exception {
        TextView cell = pollTextView(cellText, 30_000);
        assertNotNull("Cell rendered: " + cellText, cell);
        AtomicReference<Boolean> longClicked = new AtomicReference<>(false);
        instrumentation.runOnMainSync(() -> {
            View current = cell;
            while (current != null && !longClicked.get()) {
                if (current instanceof android.widget.TableRow) {
                    longClicked.set(current.performLongClick());
                }
                current = current.getParent() instanceof View parent ? parent : null;
            }
        });
        assertTrue("Row long-click dispatched", Boolean.TRUE.equals(longClicked.get()));
        instrumentation.waitForIdleSync();
        View menu = pollDialog(context.getString(R.string.database_entry_actions), 30_000);
        assertNotNull("Entry menu shown", menu);
        return menu;
    }

    private void clickListItem(ListView list, int position) throws Exception {
        instrumentation.runOnMainSync(() -> list.performItemClick(
                list.getAdapter().getView(position, null, list), position,
                list.getAdapter().getItemId(position)));
        instrumentation.waitForIdleSync();
    }

    private void pollDatabaseEntryAbsent(String key, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            try {
                Boolean found = callOffMain(() -> {
                    KeyValueEditor editor = new KeyValueEditor(
                            context, fixture, KeyValueEditor.Engine.LEVELDB);
                    editor.open();
                    try {
                        for (KeyValueEditor.Entry entry : editor.loadPage(0).entries) {
                            if (key.equals(new String(entry.key, StandardCharsets.UTF_8))) {
                                return true;
                            }
                        }
                        return false;
                    } finally {
                        editor.close();
                    }
                });
                if (Boolean.FALSE.equals(found)) return;
            } catch (Exception ignored) {
                // Write-back still in flight; keep polling.
            }
            Thread.sleep(500);
        }
        throw new AssertionError("Entry still in DB: " + key);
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

    private void pollDatabaseEntry(String key, String value, long timeoutMs)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            try {
                Boolean found = callOffMain(() -> {
                    KeyValueEditor editor = new KeyValueEditor(
                            context, fixture, KeyValueEditor.Engine.LEVELDB);
                    editor.open();
                    try {
                        for (KeyValueEditor.Entry entry : editor.loadPage(0).entries) {
                            if (key.equals(new String(entry.key, StandardCharsets.UTF_8))
                                    && value.equals(new String(
                                            entry.value, StandardCharsets.UTF_8))) {
                                return true;
                            }
                        }
                        return false;
                    } finally {
                        editor.close();
                    }
                });
                if (Boolean.TRUE.equals(found)) return;
            } catch (Exception ignored) {
                // Write-back still in flight; keep polling.
            }
            Thread.sleep(500);
        }
        String dump;
        try {
            dump = callOffMain(() -> {
                KeyValueEditor editor = new KeyValueEditor(
                        context, fixture, KeyValueEditor.Engine.LEVELDB);
                editor.open();
                try {
                    StringBuilder out = new StringBuilder();
                    for (KeyValueEditor.Entry entry : editor.loadPage(0).entries) {
                        out.append('[')
                                .append(new String(entry.key, StandardCharsets.UTF_8))
                                .append('=')
                                .append(new String(entry.value, StandardCharsets.UTF_8))
                                .append("] ");
                    }
                    return out.toString();
                } finally {
                    editor.close();
                }
            });
        } catch (Exception e) {
            dump = "dump failed: " + e;
        }
        throw new AssertionError("Entry not found in DB: " + key + "=" + value
                + "; actual: " + dump + "; windows: " + dumpWindowTitles()
                + dumpWindowMessages());
    }

    private void clickSaveButton() throws Exception {
        String saveLabel = context.getString(R.string.save);
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<View> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                View decor = host.getWindow().getDecorView();
                View button = findSaveButton(decor, saveLabel);
                if (button != null && button.isEnabled()) found.set(button);
            });
            if (found.get() != null) {
                instrumentation.runOnMainSync(() -> found.get().performClick());
                instrumentation.waitForIdleSync();
                return;
            }
            Thread.sleep(250);
        }
        throw new AssertionError("Save button never enabled");
    }

    private static View findSaveButton(View view, String saveLabel) {
        if (view instanceof android.widget.Button
                && (saveLabel.equals(view.getContentDescription() == null
                        ? "" : view.getContentDescription().toString())
                        || (view instanceof TextView textView
                                && saveLabel.equals(textView.getText().toString())))) {
            return view;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findSaveButton(group.getChildAt(i), saveLabel);
                if (found != null) return found;
            }
        }
        return null;
    }

    private void pollHeightAtLeast(View view, int minPx, long timeoutMs)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        int seen = 0;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Integer> current = new AtomicReference<>(0);
            instrumentation.runOnMainSync(() -> current.set(view.getHeight()));
            seen = current.get();
            if (seen >= minPx) return;
            Thread.sleep(200);
        }
        throw new AssertionError("Height " + seen + " < " + minPx);
    }

    private void clickButton(View dialog, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Button present: " + id, button);
            button.performClick();
        });
        instrumentation.waitForIdleSync();
    }

    private View pollByContentDescription(String description, long timeoutMs)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<View> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                View decor = host.getWindow().getDecorView();
                found.set(findByContentDescription(decor, description));
            });
            if (found.get() != null) return found.get();
            Thread.sleep(250);
        }
        return null;
    }

    private static View findByContentDescription(View view, String description) {
        if (description.contentEquals(
                view.getContentDescription() == null ? "" : view.getContentDescription())) {
            return view;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findByContentDescription(group.getChildAt(i), description);
                if (found != null) return found;
            }
        }
        return null;
    }

    private TextView pollTextView(String text, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<TextView> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                View decor = host.getWindow().getDecorView();
                TextView candidate = findTextViewContaining(decor, text);
                if (candidate != null && candidate.isShown()) found.set(candidate);
            });
            if (found.get() != null) return found.get();
            Thread.sleep(250);
        }
        return null;
    }

    private void pollTextInDecor(String text, long timeoutMs) throws Exception {
        assertNotNull("Text rendered: " + text, pollTextView(text, timeoutMs));
    }

    private View pollDialog(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host) continue;
                View titleView = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (titleView instanceof TextView textView
                        && title.equals(textView.getText().toString())) {
                    return root;
                }
            }
            Thread.sleep(200);
        }
        return null;
    }


    private static MaterialCheckBox findCheckBoxByText(View view, String text) {
        if (view instanceof MaterialCheckBox box && box.getText() != null
                && text.contentEquals(box.getText())) {
            return box;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                MaterialCheckBox found = findCheckBoxByText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static TextView findTextViewContaining(View view, String needle) {
        if (view instanceof TextView textView && textView.getText() != null
                && textView.getText().toString().contains(needle)) {
            return textView;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findTextViewContaining(group.getChildAt(i), needle);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static android.app.Activity ownerActivity(View root) {
        Context c = root.getContext();
        while (c instanceof android.content.ContextWrapper wrapper) {
            if (c instanceof android.app.Activity activity) return activity;
            c = wrapper.getBaseContext();
        }
        return c instanceof android.app.Activity activity ? activity : null;
    }

    private <T> T callOffMain(java.util.concurrent.Callable<T> task) throws Exception {
        FutureTask<T> future = new FutureTask<>(task);
        Thread thread = new Thread(future, "kv-entry-form-io");
        thread.start();
        return future.get(30, TimeUnit.SECONDS);
    }

    private static void deleteTree(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) deleteTree(child);
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }

    private static boolean containsText(View view, String text) {
        if (view instanceof TextView tv && text.equals(tv.getText().toString())) return true;
        if (view instanceof android.view.ViewGroup vg) {
            for (int i = 0; i < vg.getChildCount(); i++) {
                if (containsText(vg.getChildAt(i), text)) return true;
            }
        }
        return false;
    }
}
