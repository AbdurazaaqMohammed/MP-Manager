package io.github.abdurazaaqmohammed.feature.system;
import io.github.abdurazaaqmohammed.ui.system.CacheCleaner;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Dialog;
import android.app.Instrumentation;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inspector.WindowInspector;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.appcompat.view.WindowCallbackWrapper;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.color.MaterialColors;

import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.util.text.FileSize;
import io.github.abdurazaaqmohammed.ui.system.StorageManagerActivity;

/**
 * Exercises only StorageManager's file-delete confirmation dialogs with private,
 * synthetic cache fixtures. Neither confirmation's positive Delete action is
 * invoked; scanner, filesystem deletion, root, and accessibility paths stay idle.
 */
@SdkSuppress(minSdkVersion = 29)
public class StorageManagerDeleteDialogsInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private StorageManagerActivity host;
    private SharedPreferences prefs;
    private SharedPreferences packPrefs;
    private Map<String, ?> defaultsBefore;
    private Map<String, ?> packsBefore;
    private File fixtureDirectory;
    private File fontFile;
    private final List<File> ownedFiles = new ArrayList<>();

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));

        AtomicBoolean cleanerRunning = new AtomicBoolean();
        instrumentation.runOnMainSync(() -> cleanerRunning.set(CacheCleaner.isRunning()));
        Assume.assumeFalse("Leave an existing CacheCleaner session untouched", cleanerRunning.get());

        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        packPrefs = context.getSharedPreferences("theme_packs", Context.MODE_PRIVATE);
        defaultsBefore = new HashMap<>(prefs.getAll());
        packsBefore = new HashMap<>(packPrefs.getAll());

        fixtureDirectory = new File(context.getCacheDir(), "storage-delete-dialogs-" + UUID.randomUUID());
        assertTrue("Private cache fixture directory created", fixtureDirectory.mkdir());
        fontFile = new File(fixtureDirectory, "bundled-app-font.ttf");
        ownedFiles.add(fontFile);
        try (InputStream input = context.getAssets().open("fonts/mono.ttf");
             FileOutputStream output = new FileOutputStream(fontFile)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
        }

        instrumentation.runOnMainSync(() -> {
            ThemePacks.deactivate(context);
            ThemeRegistry.reload(context);
        });
    }

    @After public void tearDown() throws Exception {
        // Each cleanup stage runs even if closing the host or an earlier restore fails.
        Throwable failure = null;
        try {
            finishHost();
        } catch (Throwable cleanupFailure) {
            failure = appendFailure(failure, cleanupFailure);
        }

        if (defaultsBefore != null) {
            try {
                restorePreferences(prefs, defaultsBefore);
            } catch (Throwable cleanupFailure) {
                failure = appendFailure(failure, cleanupFailure);
            }
            try {
                restorePreferences(packPrefs, packsBefore);
            } catch (Throwable cleanupFailure) {
                failure = appendFailure(failure, cleanupFailure);
            }
            try {
                ThemePacks.invalidateCachedSnapshot();
            } catch (Throwable cleanupFailure) {
                failure = appendFailure(failure, cleanupFailure);
            }
            try {
                instrumentation.runOnMainSync(() -> {
                    AppFont.invalidate();
                    ThemeRegistry.reload(context);
                });
            } catch (Throwable cleanupFailure) {
                failure = appendFailure(failure, cleanupFailure);
            }
        }

        for (File file : ownedFiles) {
            try {
                if (file.exists() && !file.delete()) {
                    throw new AssertionError("Owned fixture removed: " + file.getName());
                }
            } catch (Throwable cleanupFailure) {
                failure = appendFailure(failure, cleanupFailure);
            }
        }
        try {
            if (fixtureDirectory != null && fixtureDirectory.exists() && !fixtureDirectory.delete()) {
                throw new AssertionError("Private fixture directory removed");
            }
        } catch (Throwable cleanupFailure) {
            failure = appendFailure(failure, cleanupFailure);
        }

        if (failure instanceof InterruptedException) Thread.currentThread().interrupt();
        if (failure instanceof Exception exception) throw exception;
        if (failure instanceof Error error) throw error;
        if (failure != null) throw new AssertionError("Cleanup failed", failure);
    }

    @Test public void emptyVisibleSelectionHasNoDialogAndCancelOrBackPreservesSnapshot() throws Exception {
        configureAppearance(BuiltInThemes.LIGHT_ID, false);
        launchHost();
        FixtureSet fixtures = createBatchFixtures();
        installRows(fixtures);

        // The only checked row is present in largeFiles but absent from largeVisible.
        assertBatchState(fixtures, false);
        assertDeleteSelectedButtonEnabled(false);
        invokeSelectedConfirmation();
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> assertNull("Empty visible selection opens no confirmation",
                findAnyOwnedDialog()));
        assertBatchState(fixtures, false);

        setVisibleSelection(fixtures, true);
        View cancelDialog = openSelectedConfirmation(fixtures);
        cancelDialog(cancelDialog);
        assertBatchState(fixtures, true);

        View backDialog = openSelectedConfirmation(fixtures);
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
        await("Back dismisses selected-file confirmation", () -> !backDialog.isAttachedToWindow());
        assertBatchState(fixtures, true);
    }

    @Test public void selectedAndSingleFileDialogsHonorContractsAcrossThemesAndFonts() throws Exception {
        String[] themes = {BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID, BuiltInThemes.BLACK_ID};
        Map<String, Integer> defaultStyles = new HashMap<>();

        for (String theme : themes) {
            for (boolean customFont : new boolean[]{false, true}) {
                configureAppearance(theme, customFont);
                launchHost();

                FixtureSet fixtures = createBatchFixtures();
                installRows(fixtures);
                setVisibleSelection(fixtures, true);

                assertTrue("Delete Selected click opens the batch confirmation", invokeSelectedConfirmation());
                View batch = requireDialog(context.getString(R.string.storage_delete_n_files, 2));
                assertBatchContract(batch, fixtures, theme, customFont, defaultStyles);
                cancelDialog(batch);
                assertBatchState(fixtures, true);

                invokeSingleConfirmation(fixtures.visibleCheckedA.file);
                View single = requireDialog(context.getString(R.string.delete));
                assertSingleContract(single, fixtures.visibleCheckedA, theme, customFont, defaultStyles);
                cancelDialog(single);
                assertBatchState(fixtures, true);

                finishHost();
            }
        }
    }

    private void configureAppearance(String theme, boolean customFont) throws InterruptedException {
        finishHost();
        SharedPreferences.Editor edit = prefs.edit()
                .putString(ThemeRegistry.PREF_KEY, theme)
                .remove(ThemeRegistry.ACCENT_PREF_KEY)
                .remove(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY)
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .putString("working_mode", "non_root");
        if (customFont) edit.putString(AppFont.PREF_KEY, fontFile.getAbsolutePath());
        else edit.remove(AppFont.PREF_KEY);
        assertTrue("Appearance and non-root startup preferences saved", edit.commit());
        instrumentation.runOnMainSync(() -> {
            AppFont.invalidate();
            ThemeRegistry.reload(context);
        });
    }

    private void launchHost() throws InterruptedException {
        assertTrue("Only the isolated regression package is used",
                context.getPackageName().endsWith(".editorregression"));
        host = (StorageManagerActivity) instrumentation.startActivitySync(new Intent(context,
                        StorageManagerActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        await("StorageManager host did not become foreground", () -> !host.isDestroyed() && host.hasWindowFocus());
    }

    private void finishHost() throws InterruptedException {
        StorageManagerActivity closing = host;
        if (closing == null) return;
        if (!closing.isDestroyed()) {
            instrumentation.runOnMainSync(() -> {
                dismissOwnedDialogs(closing);
                closing.finishAndRemoveTask();
            });
            await("StorageManager host did not finish", closing::isDestroyed);
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    private FixtureSet createBatchFixtures() throws Exception {
        return new FixtureSet(
                createFixture("visible-checked-a.bin", 1024, (byte) 0x31),
                createFixture("visible-unchecked.bin", 513, (byte) 0x52),
                createFixture("visible-checked-b.bin", 2048, (byte) 0x73),
                createFixture("large-files-only-checked.bin", 4096, (byte) 0x24));
    }

    private Fixture createFixture(String name, int size, byte seed) throws Exception {
        File file = new File(fixtureDirectory, UUID.randomUUID() + "-" + name);
        ownedFiles.add(file);
        byte[] contents = new byte[size];
        for (int index = 0; index < contents.length; index++) contents[index] = (byte) (seed + index % 31);
        try (FileOutputStream output = new FileOutputStream(file)) {
            output.write(contents);
        }
        assertEquals("Known synthetic fixture size", size, file.length());
        return new Fixture(file, contents);
    }

    private void installRows(FixtureSet fixtures) throws Exception {
        Class<?> rowClass = Class.forName(StorageManagerActivity.class.getName() + "$FileRow");
        Constructor<?> constructor = rowClass.getDeclaredConstructor(File.class, long.class, String.class);
        constructor.setAccessible(true);
        Field checkedField = rowClass.getDeclaredField("checked");
        checkedField.setAccessible(true);

        for (Fixture fixture : fixtures.allRows()) {
            fixture.row = constructor.newInstance(fixture.file, fixture.contents.length, "Other");
            fixture.checked = fixture == fixtures.hiddenChecked;
            checkedField.setBoolean(fixture.row, fixture.checked);
        }
        instrumentation.runOnMainSync(() -> {
            try {
                @SuppressWarnings("unchecked") List<Object> largeFiles =
                        (List<Object>) storageRowsField("largeFiles").get(host);
                @SuppressWarnings("unchecked") List<Object> largeVisible =
                        (List<Object>) storageRowsField("largeVisible").get(host);
                largeFiles.clear();
                largeFiles.addAll(rowObjects(fixtures.allRows()));
                largeVisible.clear();
                largeVisible.addAll(rowObjects(fixtures.visibleRows()));
                ListView list = (ListView) storageRowsField("largeList").get(host);
                list.setVisibility(View.VISIBLE);
                ((BaseAdapter) list.getAdapter()).notifyDataSetChanged();
                View deleteButton = (View) storageRowsField("deleteSelectedBtn").get(host);
                deleteButton.setVisibility(View.VISIBLE);
                invokePrivate("updateDeleteSelectedBtn", new Class<?>[0]);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError("Cannot install synthetic StorageManager rows", e);
            }
        });
    }

    private static Field storageRowsField(String name) throws NoSuchFieldException {
        Field field = StorageManagerActivity.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static List<Object> rowObjects(List<Fixture> fixtures) {
        List<Object> rows = new ArrayList<>();
        for (Fixture fixture : fixtures) rows.add(fixture.row);
        return rows;
    }

    private void setVisibleSelection(FixtureSet fixtures, boolean checked) throws Exception {
        Field checkedField = fixtures.visibleCheckedA.row.getClass().getDeclaredField("checked");
        checkedField.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                checkedField.setBoolean(fixtures.visibleCheckedA.row, checked);
                checkedField.setBoolean(fixtures.visibleCheckedB.row, checked);
                invokePrivate("updateDeleteSelectedBtn", new Class<?>[0]);
            } catch (IllegalAccessException e) {
                throw new AssertionError("Cannot update synthetic row selection", e);
            }
        });
        fixtures.visibleCheckedA.checked = checked;
        fixtures.visibleCheckedB.checked = checked;
    }

    private void assertBatchState(FixtureSet fixtures, boolean visibleSelected) throws Exception {
        List<?> largeFiles = readRows("largeFiles");
        List<?> largeVisible = readRows("largeVisible");
        assertEquals("All synthetic rows remain in largeFiles", rowObjects(fixtures.allRows()), largeFiles);
        assertEquals("Only the three visible rows remain in largeVisible",
                rowObjects(fixtures.visibleRows()), largeVisible);
        assertEquals("First visible row keeps its checked state", visibleSelected, checked(fixtures.visibleCheckedA));
        assertFalse("Unchecked visible row stays unchecked", checked(fixtures.visibleUnchecked));
        assertEquals("Second visible row keeps its checked state", visibleSelected, checked(fixtures.visibleCheckedB));
        assertTrue("Checked largeFiles-only row remains checked", checked(fixtures.hiddenChecked));
        for (Fixture fixture : fixtures.allRows()) {
            assertTrue("Fixture remains present: " + fixture.file.getName(), fixture.file.isFile());
            assertArrayEquals("Cancel preserves exact bytes: " + fixture.file.getName(), fixture.contents,
                    readBytes(fixture.file));
        }
    }

    private static boolean checked(Fixture fixture) throws ReflectiveOperationException {
        Field field = fixture.row.getClass().getDeclaredField("checked");
        field.setAccessible(true);
        return field.getBoolean(fixture.row);
    }

    private List<?> readRows(String name) throws Exception {
        AtomicReference<List<?>> rows = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            try {
                rows.set(new ArrayList<>((List<?>) storageRowsField(name).get(host)));
            } catch (ReflectiveOperationException e) {
                throw new AssertionError("Cannot inspect StorageManager rows", e);
            }
        });
        return rows.get();
    }

    private boolean invokeSelectedConfirmation() {
        AtomicBoolean clicked = new AtomicBoolean();
        instrumentation.runOnMainSync(() -> {
            try {
                View deleteButton = (View) storageRowsField("deleteSelectedBtn").get(host);
                clicked.set(deleteButton.performClick());
            } catch (ReflectiveOperationException e) {
                throw new AssertionError("Cannot click Delete Selected", e);
            }
        });
        return clicked.get();
    }

    private void assertDeleteSelectedButtonEnabled(boolean expected) {
        instrumentation.runOnMainSync(() -> {
            try {
                View deleteButton = (View) storageRowsField("deleteSelectedBtn").get(host);
                assertEquals("Delete Selected reflects visible checked rows", expected, deleteButton.isEnabled());
            } catch (ReflectiveOperationException e) {
                throw new AssertionError("Cannot inspect Delete Selected", e);
            }
        });
    }

    private void invokeSingleConfirmation(File file) {
        AtomicBoolean handled = new AtomicBoolean();
        instrumentation.runOnMainSync(() -> {
            try {
                ListView list = (ListView) storageRowsField("largeList").get(host);
                int position = -1;
                for (int index = 0; index < list.getAdapter().getCount(); index++) {
                    Object row = list.getAdapter().getItem(index);
                    Field rowFile = row.getClass().getDeclaredField("file");
                    rowFile.setAccessible(true);
                    if (file.equals(rowFile.get(row))) {
                        position = index;
                        break;
                    }
                }
                assertTrue("Requested fixture appears in the visible list", position >= 0);
                AdapterView.OnItemLongClickListener listener = list.getOnItemLongClickListener();
                assertNotNull("File list long-click listener is installed", listener);
                View rowView = list.getAdapter().getView(position, null, list);
                handled.set(listener.onItemLongClick(list, rowView, position,
                        list.getAdapter().getItemId(position)));
            } catch (ReflectiveOperationException e) {
                throw new AssertionError("Cannot dispatch file-row long click", e);
            }
        });
        assertTrue("File-row long click is handled", handled.get());
    }

    private void invokePrivate(String name, Class<?>[] parameterTypes, Object... arguments) {
        try {
            Method method = StorageManagerActivity.class.getDeclaredMethod(name, parameterTypes);
            method.setAccessible(true);
            method.invoke(host, arguments);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Cannot invoke real " + name + " confirmation", e);
        }
    }

    private static Throwable appendFailure(Throwable previous, Throwable next) {
        if (previous == null) return next;
        previous.addSuppressed(next);
        return previous;
    }

    private View openSelectedConfirmation(FixtureSet fixtures) throws InterruptedException {
        assertTrue("Delete Selected click opens the batch confirmation", invokeSelectedConfirmation());
        View dialog = requireDialog(context.getString(R.string.storage_delete_n_files, 2));
        assertBatchContract(dialog, fixtures, BuiltInThemes.LIGHT_ID, false, new HashMap<>());
        return dialog;
    }

    private void assertBatchContract(View dialog, FixtureSet fixtures, String theme,
                                     boolean customFont, Map<String, Integer> defaultStyles) {
        long visibleCheckedBytes = fixtures.visibleCheckedA.contents.length
                + (long) fixtures.visibleCheckedB.contents.length;
        assertDialogContract(dialog,
                host.getString(R.string.storage_delete_n_files, 2),
                host.getString(R.string.storage_will_be_freed,
                        FileSize.getHumanReadableFileSize(visibleCheckedBytes)),
                "batch", theme, customFont, defaultStyles);
    }

    private void assertSingleContract(View dialog, Fixture file, String theme,
                                      boolean customFont, Map<String, Integer> defaultStyles) {
        assertDialogContract(dialog, host.getString(R.string.delete),
                file.file.getAbsolutePath() + "\n" + FileSize.getHumanReadableFileSize(file.file.length()),
                "single", theme, customFont, defaultStyles);
    }

    private void assertDialogContract(View dialog, String expectedTitle, String expectedMessage,
                                      String dialogKind, String theme, boolean customFont,
                                      Map<String, Integer> defaultStyles) {
        instrumentation.runOnMainSync(() -> {
            assertEquals("Requested built-in theme applied", theme, ThemeRegistry.appliedBaseId(host));
            assertEquals("Requested light/dark configuration applied",
                    BuiltInThemes.LIGHT_ID.equals(theme) ? Configuration.UI_MODE_NIGHT_NO
                                    : Configuration.UI_MODE_NIGHT_YES,
                    host.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK);
            if (BuiltInThemes.BLACK_ID.equals(theme)) {
                assertEquals("Black theme retains a black dialog surface", Color.BLACK,
                        MaterialColors.getColor(dialog, com.google.android.material.R.attr.colorSurface, Color.WHITE));
            }

            TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
            TextView message = dialog.findViewById(android.R.id.message);
            TextView positive = dialog.findViewById(android.R.id.button1);
            TextView negative = dialog.findViewById(android.R.id.button2);
            assertNotNull("Dialog title is present", title);
            assertNotNull("Dialog message is present", message);
            assertNotNull("Positive Delete action is present", positive);
            assertNotNull("Cancel action is present", negative);
            assertEquals("Exact confirmation title", expectedTitle, title.getText().toString());
            assertEquals("Exact confirmation message", expectedMessage, message.getText().toString());
            assertEquals("Positive action remains Delete", host.getString(R.string.delete), positive.getText().toString());
            assertEquals("Negative action remains Cancel", host.getString(android.R.string.cancel), negative.getText().toString());
            assertTrue("Actions share a button bar", positive.getParent() instanceof LinearLayout);
            assertEquals("Actions share the same button bar", positive.getParent(), negative.getParent());
            assertEquals("Dialog helper keeps actions horizontal", LinearLayout.HORIZONTAL,
                    ((LinearLayout) positive.getParent()).getOrientation());

            Typeface selectedFont = AppFont.typeface(host);
            if (customFont) {
                assertNotNull("Bundled app font loaded", selectedFont);
                assertFalse("Bundled app font differs from default", Typeface.DEFAULT.equals(selectedFont));
                assertFalse("Bundled app font differs from intentional monospace data font",
                        Typeface.MONOSPACE.equals(selectedFont));
            } else {
                assertNull("Default app font has no custom override", selectedFont);
            }

            String prefix = theme + "/" + dialogKind + "/";
            assertChromeText(title, "title", prefix, customFont, selectedFont, defaultStyles, false);
            assertChromeText(message, "message", prefix, customFont, selectedFont, defaultStyles, false);
            assertChromeText(positive, "positive", prefix, customFont, selectedFont, defaultStyles, true);
            assertChromeText(negative, "negative", prefix, customFont, selectedFont, defaultStyles, true);
        });
    }

    private void assertChromeText(TextView text, String role, String keyPrefix, boolean customFont,
                                 Typeface selectedFont, Map<String, Integer> defaultStyles,
                                 boolean action) {
        String key = keyPrefix + role;
        assertTrue("Dialog text is visible: " + key, text.isShown());
        assertTrue("Dialog text is fully laid out: " + key, text.isLaidOut());
        assertTextFits(text, key);
        assertAccessibleText(text, key, action);
        if (action) assertTargetFits(text, key);

        Typeface actual = text.getTypeface();
        assertNotNull("Typeface is present: " + key, actual);
        if (customFont) {
            Integer originalStyle = defaultStyles.get(key);
            assertNotNull("Default-font emphasis captured: " + key, originalStyle);
            assertEquals("Bundled font preserves original emphasis: " + key,
                    originalStyle.intValue(), actual.getStyle());
            assertEquals("Dialog chrome uses bundled app font: " + key,
                    Typeface.create(selectedFont, originalStyle), actual);
        } else {
            defaultStyles.put(key, actual.getStyle());
        }
    }

    private void assertTextFits(TextView text, String name) {
        assertNotNull("Text layout exists: " + name, text.getLayout());
        for (int line = 0; line < text.getLineCount(); line++) {
            assertEquals("Text is not ellipsized: " + name, 0, text.getLayout().getEllipsisCount(line));
        }
        assertTrue("All text lines fit vertically: " + name,
                text.getLayout().getHeight()
                        <= text.getHeight() - text.getCompoundPaddingTop() - text.getCompoundPaddingBottom());
        Rect visible = new Rect();
        assertTrue("Text is visible within its window: " + name, text.getGlobalVisibleRect(visible));
        assertEquals("Text is not clipped horizontally: " + name, text.getWidth(), visible.width());
        assertEquals("Text is not clipped vertically: " + name, text.getHeight(), visible.height());
    }

    private void assertTargetFits(View target, String name) {
        int minimum = Math.round(48 * host.getResources().getDisplayMetrics().density);
        assertTrue("Action target is at least 48dp wide: " + name, target.getWidth() >= minimum);
        assertTrue("Action target is at least 48dp high: " + name, target.getHeight() >= minimum);
        assertTrue("Action is visible: " + name, target.getVisibility() == View.VISIBLE && target.isShown());
    }

    private void assertAccessibleText(TextView text, String name, boolean clickable) {
        AccessibilityNodeInfo node = text.createAccessibilityNodeInfo();
        try {
            assertTrue("Text is exposed to accessibility: " + name, node.isVisibleToUser());
            assertEquals("Accessible text is exact: " + name, text.getText().toString(),
                    node.getText() == null ? null : node.getText().toString());
            if (clickable) {
                assertTrue("Action is accessibility-clickable: " + name, node.isClickable());
                assertTrue("Action is accessibility-enabled: " + name, node.isEnabled());
            }
        } finally {
            node.recycle();
        }
    }

    /** Clicks only the negative Cancel action; the positive Delete action is never invoked. */
    private void cancelDialog(View dialog) throws InterruptedException {
        instrumentation.runOnMainSync(() -> {
            View cancel = dialog.findViewById(android.R.id.button2);
            assertNotNull("Cancel button exists", cancel);
            assertTrue("Cancel action handled", cancel.performClick());
        });
        await("Cancel did not dismiss confirmation", () -> !dialog.isAttachedToWindow() || !dialog.isShown());
    }

    private View requireDialog(String title) throws InterruptedException {
        AtomicReference<View> found = new AtomicReference<>();
        AtomicReference<List<Rect>> previousBounds = new AtomicReference<>();
        long[] stableSince = {0};
        await("Dialog did not settle: " + title, () -> {
            View root = findDialog(title);
            if (root == null || !root.hasWindowFocus() || !root.isLaidOut() || root.isLayoutRequested()) {
                previousBounds.set(null);
                stableSince[0] = 0;
                return false;
            }
            TextView dialogTitle = root.findViewById(androidx.appcompat.R.id.alertTitle);
            TextView message = root.findViewById(android.R.id.message);
            View positive = root.findViewById(android.R.id.button1);
            View negative = root.findViewById(android.R.id.button2);
            List<Rect> bounds = new ArrayList<>();
            for (View target : new View[]{dialogTitle, message, positive, negative}) {
                Rect visible = new Rect();
                if (target == null || !target.isShown() || !target.isLaidOut() || target.isLayoutRequested()
                        || target.getWidth() <= 0 || target.getHeight() <= 0
                        || !target.getGlobalVisibleRect(visible)
                        || visible.width() != target.getWidth() || visible.height() != target.getHeight()) {
                    previousBounds.set(null);
                    stableSince[0] = 0;
                    return false;
                }
                bounds.add(visible);
            }
            if (!bounds.equals(previousBounds.get())) {
                previousBounds.set(bounds);
                stableSince[0] = SystemClock.uptimeMillis();
                return false;
            }
            if (SystemClock.uptimeMillis() - stableSince[0] < 150) return false;
            found.set(root);
            return true;
        });
        return found.get();
    }

    private View findDialog(String title) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != host || !root.isShown()) continue;
            TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
            if (candidate != null && title.contentEquals(candidate.getText())) return root;
        }
        return null;
    }

    private View findAnyOwnedDialog() {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != host || root == host.getWindow().peekDecorView() || !root.isShown()) continue;
            if (root.findViewById(androidx.appcompat.R.id.alertTitle) != null) return root;
        }
        return null;
    }

    private void await(String description, BooleanSupplier condition) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicBoolean ready = new AtomicBoolean();
            instrumentation.runOnMainSync(() -> ready.set(condition.getAsBoolean()));
            if (ready.get()) return;
            Thread.sleep(50);
        }
        throw new AssertionError(description);
    }

    private void dismissOwnedDialogs(StorageManagerActivity closing) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != closing || root == closing.getWindow().peekDecorView()) continue;
            try {
                Field field = root.getClass().getDeclaredField("mWindow");
                field.setAccessible(true);
                if (!(field.get(root) instanceof Window window)) continue;
                Window.Callback callback = window.getCallback();
                while (callback instanceof WindowCallbackWrapper wrapper) callback = wrapper.getWrapped();
                if (callback instanceof Dialog dialog) dialog.dismiss();
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // Activity destruction below remains the final owned-window cleanup.
            }
        }
    }

    private static Activity ownerActivity(View root) {
        Context current = root.getContext();
        while (current instanceof ContextWrapper wrapper) {
            if (current instanceof Activity activity) return activity;
            current = wrapper.getBaseContext();
        }
        return current instanceof Activity activity ? activity : null;
    }

    private static byte[] readBytes(File file) throws Exception {
        try (FileInputStream input = new FileInputStream(file);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[1024];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
            return output.toByteArray();
        }
    }

    private static void restorePreferences(SharedPreferences preferences, Map<String, ?> snapshot) {
        SharedPreferences.Editor edit = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
            Object value = entry.getValue();
            String key = entry.getKey();
            if (value instanceof String text) edit.putString(key, text);
            else if (value instanceof Boolean flag) edit.putBoolean(key, flag);
            else if (value instanceof Integer number) edit.putInt(key, number);
            else if (value instanceof Long number) edit.putLong(key, number);
            else if (value instanceof Float number) edit.putFloat(key, number);
            else if (value instanceof Set<?> set) {
                Set<String> strings = new HashSet<>();
                for (Object item : set) strings.add((String) item);
                edit.putStringSet(key, strings);
            }
        }
        assertTrue("Original preferences restored", edit.commit());
    }

    private static final class Fixture {
        final File file;
        final byte[] contents;
        Object row;
        boolean checked;

        Fixture(File file, byte[] contents) {
            this.file = file;
            this.contents = contents;
        }
    }

    private static final class FixtureSet {
        final Fixture visibleCheckedA;
        final Fixture visibleUnchecked;
        final Fixture visibleCheckedB;
        final Fixture hiddenChecked;

        FixtureSet(Fixture visibleCheckedA, Fixture visibleUnchecked,
                   Fixture visibleCheckedB, Fixture hiddenChecked) {
            this.visibleCheckedA = visibleCheckedA;
            this.visibleUnchecked = visibleUnchecked;
            this.visibleCheckedB = visibleCheckedB;
            this.hiddenChecked = hiddenChecked;
        }

        List<Fixture> allRows() {
            return List.of(visibleCheckedA, visibleUnchecked, visibleCheckedB, hiddenChecked);
        }

        List<Fixture> visibleRows() {
            return List.of(visibleCheckedA, visibleUnchecked, visibleCheckedB);
        }
    }
}
