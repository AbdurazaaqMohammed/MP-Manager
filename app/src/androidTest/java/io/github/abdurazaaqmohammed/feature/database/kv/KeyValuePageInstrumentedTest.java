package io.github.abdurazaaqmohammed.feature.database.kv;

import io.github.abdurazaaqmohammed.ui.database.KeyValueViewerActivity;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Application;
import android.app.Dialog;
import android.app.Instrumentation;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.appcompat.view.WindowCallbackWrapper;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputLayout;

import org.iq80.leveldb.Options;
import org.iq80.leveldb.impl.Iq80DBFactory;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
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
import java.util.stream.Stream;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

/**
 * Key-value viewer page chrome and saved-state restoration on a synthetic
 * LevelDB fixture (105 entries, two pages). Covers toolbar/search/save/row
 * chrome across themes and fonts, dialog font chrome (entry form, its error,
 * entry actions, delete confirmation, leave confirmation, saved result), and
 * recreation restoring page index, search prefix, dirty draft entries in the
 * working copy, and horizontal/vertical scroll positions. The draft is then
 * saved through the real save flow and verified in the fixture database.
 * No entry is deleted and no other store is touched.
 */
@SdkSuppress(minSdkVersion = 29)
public class KeyValuePageInstrumentedTest {

    private static final int ENTRY_COUNT = 105;

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private KeyValueViewerActivity host;
    private SharedPreferences prefs;
    private SharedPreferences packPrefs;
    private Map<String, ?> defaultsBefore;
    private Map<String, ?> packsBefore;
    private File fixtureDirectory;
    private File fixture;
    private File fontFile;
    private final List<File> ownedFiles = new ArrayList<>();

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        packPrefs = context.getSharedPreferences("theme_packs", Context.MODE_PRIVATE);
        defaultsBefore = new HashMap<>(prefs.getAll());
        packsBefore = new HashMap<>(packPrefs.getAll());

        fixtureDirectory = new File(context.getCacheDir(), "kv-page-fixture-" + UUID.randomUUID());
        assertTrue("Fixture directory created", fixtureDirectory.mkdirs());
        fixture = new File(fixtureDirectory, "level");
        Options options = new Options().createIfMissing(true);
        try (org.iq80.leveldb.DB db = Iq80DBFactory.factory.open(fixture, options)) {
            for (int i = 0; i < ENTRY_COUNT; i++) {
                db.put(String.format("key-%03d", i).getBytes(StandardCharsets.UTF_8),
                        String.format("v%03d", i).getBytes(StandardCharsets.UTF_8));
            }
        }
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
        Throwable failure = null;
        try {
            finishHost();
        } catch (Throwable cleanupFailure) {
            failure = appendFailure(failure, cleanupFailure);
        }
        if (defaultsBefore != null) {
            try {
                restorePreferences(prefs, defaultsBefore);
                restorePreferences(packPrefs, packsBefore);
            } catch (Throwable cleanupFailure) {
                failure = appendFailure(failure, cleanupFailure);
            }
            try {
                instrumentation.runOnMainSync(() -> {
                    ThemePacks.invalidateCachedSnapshot();
                    AppFont.invalidate();
                    ThemeRegistry.reload(context);
                });
            } catch (Throwable cleanupFailure) {
                failure = appendFailure(failure, cleanupFailure);
            }
        }
        try {
            deleteTree(fixtureDirectory);
        } catch (Throwable cleanupFailure) {
            failure = appendFailure(failure, cleanupFailure);
        }
        if (failure instanceof InterruptedException) Thread.currentThread().interrupt();
        if (failure instanceof Exception exception) throw exception;
        if (failure instanceof Error error) throw error;
        if (failure != null) throw new AssertionError("Cleanup failed", failure);
    }

    @Test public void pageChromeAcrossThemesAndFonts() throws Exception {
        String[] themes = {BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID, BuiltInThemes.BLACK_ID};
        Map<String, Integer> defaultStyles = new HashMap<>();
        for (String theme : themes) {
            for (boolean customFont : new boolean[]{false, true}) {
                configureAppearance(theme, customFont);
                launch();
                awaitLoaded(1, 2);
                assertPageChrome(theme, customFont, defaultStyles);
                finishHost();
            }
        }
    }

    @Test public void recreationRestoresPageScrollDraftAndSaveWritesBack() throws Exception {
        configureAppearance(BuiltInThemes.LIGHT_ID, false);
        launch();
        awaitLoaded(1, 2);

        // Scroll both axes on page one (header syncs with the data grid).
        instrumentation.runOnMainSync(() -> {
            try {
                ((View) field("dataScroll").get(host)).scrollTo(120, 0);
                ((View) field("verticalScroll").get(host)).scrollTo(0, 400);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        await("Scroll positions did not apply", () -> {
            try {
                return ((View) field("dataScroll").get(host)).getScrollX() == 120
                        && ((View) field("verticalScroll").get(host)).getScrollY() == 400;
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });

        insertDraftThroughForm();
        assertEquals("Draft insert marks the store dirty", true, booleanField("dirty"));

        // Go to page two, where the draft entry lands.
        clickFieldButton("nextButton");
        awaitLoaded(2, 2);
        awaitRowWithKeyText("key-999-draft");

        assertDeleteConfirmationCancels();
        assertLeaveDialogKeepsEditing();

        int expectedPage = intField("pageIndex");
        int expectedScrollX = scrollField("dataScroll", true);
        int expectedScrollY = scrollField("verticalScroll", false);
        assertEquals("On page two before recreation", 1, expectedPage);

        recreateAndAdopt();
        awaitLoaded(2, 2);
        await("Restored page index", () -> intField("pageIndex") == expectedPage);
        await("Restored draft row", () -> findRowWithKeyText("key-999-draft") != null);
        AtomicReference<String> scrollDiag = new AtomicReference<>("no scroll state");
        try {
            await("Restored horizontal scroll", () -> {
                int dataX = scrollField("dataScroll", true);
                int headerX = scrollField("headerScroll", true);
                scrollDiag.set("expectedX=" + expectedScrollX + " dataX=" + dataX
                        + " headerX=" + headerX + " expectedY=" + expectedScrollY
                        + " verticalY=" + scrollField("verticalScroll", false));
                return dataX == expectedScrollX && headerX == expectedScrollX;
            });
        } catch (AssertionError timeout) {
            throw new AssertionError("Restored horizontal scroll; state: " + scrollDiag.get(), timeout);
        }
        await("Restored vertical scroll", () -> scrollField("verticalScroll", false) == expectedScrollY);
        assertEquals("Restored dirty state", true, booleanField("dirty"));
        assertEquals("Restored search prefix", "", searchText());
        instrumentation.runOnMainSync(() -> {
            try {
                MaterialButton save = (MaterialButton) field("saveButton").get(host);
                assertTrue("Save button re-enabled for the restored draft", save.isEnabled());
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });

        // Save through the real flow and verify write-back into the fixture.
        instrumentation.runOnMainSync(() -> {
            try {
                MaterialButton save = (MaterialButton) field("saveButton").get(host);
                assertTrue("Save click handled", save.performClick());
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        View saved = requireDialog(context.getString(R.string.database_saved));
        instrumentation.runOnMainSync(() -> {
            TextView title = saved.findViewById(androidx.appcompat.R.id.alertTitle);
            TextView message = saved.findViewById(android.R.id.message);
            TextView ok = saved.findViewById(android.R.id.button1);
            assertEquals("Saved dialog title", context.getString(R.string.database_saved),
                    title.getText().toString());
            assertNotNull("Saved message present", message);
            assertFalse("Saved message non-empty", message.getText().toString().isEmpty());
            assertNotNull("Saved title font", title.getTypeface());
            assertNotNull("Saved message font", message.getText().toString().isEmpty() ? null : message.getTypeface());
            assertNotNull("Saved OK font", ok.getTypeface());
        });
        clickButton(saved, android.R.id.button1);
        await("Dirty cleared after save", () -> !booleanField("dirty"));
        byte[] stored;
        try (org.iq80.leveldb.DB db = Iq80DBFactory.factory.open(fixture, new Options().createIfMissing(false))) {
            stored = db.get("key-999-draft".getBytes(StandardCharsets.UTF_8));
        }
        assertNotNull("Draft written back to the fixture store", stored);
        assertEquals("Draft value written back", "draft value", new String(stored, StandardCharsets.UTF_8));
    }

    // ---------- page chrome ----------

    private void assertPageChrome(String theme, boolean customFont,
                                  Map<String, Integer> defaultStyles) throws Exception {
        instrumentation.runOnMainSync(() -> {
            try {
                assertEquals("Requested built-in theme applied", theme, ThemeRegistry.appliedBaseId(host));
                assertEquals("Requested light/dark configuration applied",
                        BuiltInThemes.LIGHT_ID.equals(theme) ? Configuration.UI_MODE_NIGHT_NO
                                : Configuration.UI_MODE_NIGHT_YES,
                        host.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK);
                Typeface selectedFont = AppFont.typeface(host);
                if (customFont) {
                    assertNotNull("Bundled app font loaded", selectedFont);
                } else {
                    assertNull("Default app font has no custom override", selectedFont);
                }
                String prefix = theme + "/";
                int onText = MaterialColors.getColor(host, android.R.attr.textColorPrimary, Color.WHITE);

                TextView title = null;
                TextView subtitle = null;
                ViewGroup toolbar = (ViewGroup) field("toolbar").get(host);
                for (int i = 0; i < toolbar.getChildCount(); i++) {
                    if (toolbar.getChildAt(i) instanceof TextView text) {
                        if ("level".contentEquals(text.getText())) title = text;
                        else subtitle = text;
                    }
                }
                assertNotNull("Toolbar title present", title);
                assertNotNull("Toolbar subtitle present", subtitle);
                assertTrue("Subtitle carries the fixture folder name",
                        subtitle.getText().toString().contains(fixtureDirectory.getName()));
                assertFont(title, prefix + "title", customFont, selectedFont, defaultStyles);
                assertFont(subtitle, prefix + "subtitle", customFont, selectedFont, defaultStyles);

                TextInputLayout searchLayout = (TextInputLayout) field("searchLayout").get(host);
                assertEquals("Search field is outlined", TextInputLayout.BOX_BACKGROUND_OUTLINE,
                        searchLayout.getBoxBackgroundMode());
                assertEquals("Search label preserved", context.getString(R.string.database_prefix_hint),
                        String.valueOf(searchLayout.getHint()));
                assertTrue("Search field meets the 48dp target height", searchLayout.getHeight() >= dp(48));
                assertFont((TextView) field("searchInput").get(host), prefix + "search",
                        customFont, selectedFont, defaultStyles);

                TextView info = (TextView) field("infoView").get(host);
                assertTrue("Info text reports both pages",
                        info.getText().toString().startsWith(
                                context.getString(R.string.database_entries_info, ENTRY_COUNT, 1, 2)));
                assertFont(info, prefix + "info", customFont, selectedFont, defaultStyles);

                MaterialButton save = (MaterialButton) field("saveButton").get(host);
                assertEquals("Save button text", context.getString(R.string.save), save.getText().toString());
                assertFalse("Save disabled before any edit", save.isEnabled());
                assertTrue("Save button is at least 48dp high", save.getHeight() >= dp(48));
                assertTrue("Save button minimum height is 48dp", save.getMinimumHeight() >= dp(48));
                assertFont(save, prefix + "save", customFont, selectedFont, defaultStyles);

                MaterialButton previous = (MaterialButton) field("previousButton").get(host);
                MaterialButton next = (MaterialButton) field("nextButton").get(host);
                MaterialButton add = (MaterialButton) field("addButton").get(host);
                assertEquals("Previous description", context.getString(R.string.previous),
                        String.valueOf(previous.getContentDescription()));
                assertEquals("Next description", context.getString(R.string.next),
                        String.valueOf(next.getContentDescription()));
                assertEquals("Add description", context.getString(R.string.database_add_entry),
                        String.valueOf(add.getContentDescription()));
                assertFalse("Previous disabled on page one", previous.isEnabled());
                assertTrue("Next enabled on page one", next.isEnabled());
                assertTrue("Add enabled after load", add.isEnabled());

                TextView pageView = (TextView) field("pageView").get(host);
                assertEquals("Page readout", context.getString(R.string.sqlite_page_info, 1, 2),
                        pageView.getText().toString());
                assertEquals("Page readout keeps monospace data style", Typeface.NORMAL,
                        pageView.getTypeface().getStyle());

                assertEquals("Read-only banner hidden for a writable copy", View.GONE,
                        ((View) field("readonlyView").get(host)).getVisibility());
                assertEquals("Empty view hidden with entries", View.GONE,
                        ((View) field("emptyView").get(host)).getVisibility());

                View headerTable = (View) field("headerTable").get(host);
                ViewGroup headerRow = (ViewGroup) ((ViewGroup) headerTable).getChildAt(0);
                TextView keyHeader = (TextView) headerRow.getChildAt(0);
                TextView valueHeader = (TextView) headerRow.getChildAt(1);
                assertEquals("Key header text", context.getString(R.string.database_key),
                        keyHeader.getText().toString());
                assertEquals("Value header text", context.getString(R.string.database_value),
                        valueHeader.getText().toString());
                assertEquals("Key header bold", Typeface.BOLD, keyHeader.getTypeface().getStyle());
                assertEquals("Key header color", onText, keyHeader.getCurrentTextColor());
                assertEquals("Value header color", onText, valueHeader.getCurrentTextColor());
                assertFont(keyHeader, prefix + "key-header", customFont, selectedFont, defaultStyles);
                assertFont(valueHeader, prefix + "value-header", customFont, selectedFont, defaultStyles);

                View dataTable = (View) field("dataTable").get(host);
                View row = ((ViewGroup) dataTable).getChildAt(0);
                TextView keyCell = (TextView) ((ViewGroup) row).getChildAt(0);
                TextView valueCell = (TextView) ((ViewGroup) row).getChildAt(1);
                assertEquals("First key cell", "key-000", keyCell.getText().toString());
                assertEquals("First value cell", "v000", valueCell.getText().toString());
                assertEquals("Key cell monospace style", Typeface.NORMAL, keyCell.getTypeface().getStyle());
                assertEquals("Key cell color", onText, keyCell.getCurrentTextColor());
                assertEquals("Value cell color", onText, valueCell.getCurrentTextColor());
                assertTrue("Data row is focusable", row.isFocusable());
                assertEquals("Row accessible description", "key-000, v000",
                        String.valueOf(row.getContentDescription()));
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    private void assertFont(TextView text, String role, boolean customFont,
                            Typeface selectedFont, Map<String, Integer> defaultStyles) {
        assertNotNull("Typeface present: " + role, text.getTypeface());
        if (customFont) {
            Integer originalStyle = defaultStyles.get(role);
            assertNotNull("Default-font emphasis captured: " + role, originalStyle);
            assertEquals("Bundled font preserves original emphasis: " + role,
                    originalStyle.intValue(), text.getTypeface().getStyle());
            assertEquals("Chrome uses bundled app font: " + role,
                    Typeface.create(selectedFont, originalStyle), text.getTypeface());
        } else {
            defaultStyles.put(role, text.getTypeface().getStyle());
        }
    }

    // ---------- restoration flow ----------

    private void insertDraftThroughForm() throws Exception {
        clickFieldButton("addButton");
        View form = requireDialog(context.getString(R.string.database_add_entry));
        instrumentation.runOnMainSync(() -> {
            TextView title = form.findViewById(androidx.appcompat.R.id.alertTitle);
            assertEquals("Add form title", context.getString(R.string.database_add_entry),
                    title.getText().toString());
            assertNotNull("Add form title font present", title.getTypeface());
        });
        // Empty key: the positive action keeps the form open and shows the error.
        instrumentation.runOnMainSync(() -> {
            View save = form.findViewById(android.R.id.button1);
            assertNotNull("Form save action present", save);
            assertTrue("Form save click handled", save.performClick());
        });
        instrumentation.waitForIdleSync();
        View error = requireDialog(context.getString(R.string.database_kv_title));
        instrumentation.runOnMainSync(() -> {
            TextView message = error.findViewById(android.R.id.message);
            assertEquals("Empty-key error message",
                    context.getString(R.string.database_required_value,
                            context.getString(R.string.database_key)),
                    message.getText().toString());
            assertNotNull("Error message font present", message.getTypeface());
        });
        clickButton(error, android.R.id.button1);
        assertDialogOpen(context.getString(R.string.database_add_entry));

        TextInputLayout keyLayout = findLayoutByHint(form, context.getString(R.string.database_key));
        TextInputLayout valueLayout = findLayoutByHint(form, context.getString(R.string.database_value));
        assertNotNull("Key field present", keyLayout);
        assertNotNull("Value field present", valueLayout);
        instrumentation.runOnMainSync(() -> {
            keyLayout.getEditText().setText("key-999-draft");
            valueLayout.getEditText().setText("draft value");
        });
        clickButton(form, android.R.id.button1);
        await("Draft insert did not schedule a reload", () -> !booleanField("busy"));
    }

    private void assertDeleteConfirmationCancels() throws Exception {
        View row = awaitRowWithKeyText("key-999-draft");
        instrumentation.runOnMainSync(() -> assertTrue("Row long-press handled", row.performLongClick()));
        View menu = requireDialog(context.getString(R.string.database_entry_actions));
        instrumentation.runOnMainSync(() -> {
            TextView title = menu.findViewById(androidx.appcompat.R.id.alertTitle);
            assertEquals("Entry actions title", context.getString(R.string.database_entry_actions),
                    title.getText().toString());
            assertNotNull("Entry actions title font", title.getTypeface());
        });
        clickItem(menu, 1);
        View confirm = requireDialog(context.getString(R.string.database_delete_entry_title));
        instrumentation.runOnMainSync(() -> {
            TextView message = confirm.findViewById(android.R.id.message);
            assertTrue("Delete confirmation names the draft key",
                    message.getText().toString().contains("key-999-draft"));
            assertNotNull("Delete message font", message.getTypeface());
            TextView positive = confirm.findViewById(android.R.id.button1);
            assertEquals("Delete action text", context.getString(R.string.database_delete_entry),
                    positive.getText().toString());
            assertNotNull("Delete action font", positive.getTypeface());
        });
        clickButton(confirm, android.R.id.button2);
        awaitRowWithKeyText("key-999-draft");
    }

    private void assertLeaveDialogKeepsEditing() throws Exception {
        instrumentation.runOnMainSync(() -> {
            try {
                ViewGroup toolbar = (ViewGroup) field("toolbar").get(host);
                java.util.List<android.widget.ImageButton> navButtons =
                        all(toolbar, android.widget.ImageButton.class);
                View nav = navButtons.isEmpty() ? null : navButtons.get(0);
                assertNotNull("Toolbar navigation present", nav);
                assertTrue("Navigation click handled", nav.performClick());
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        View leave = requireDialog(context.getString(R.string.sqlite_leave_title));
        instrumentation.runOnMainSync(() -> {
            TextView message = leave.findViewById(android.R.id.message);
            assertEquals("Leave message", context.getString(R.string.sqlite_leave_message),
                    message.getText().toString());
            assertNotNull("Leave message font", message.getTypeface());
            TextView neutral = leave.findViewById(android.R.id.button3);
            assertEquals("Keep-editing action", context.getString(R.string.sqlite_keep_editing),
                    neutral.getText().toString());
            assertNotNull("Keep-editing font", neutral.getTypeface());
        });
        clickButton(leave, android.R.id.button3);
        instrumentation.waitForIdleSync();
        assertFalse("Host survives Keep editing", host.isDestroyed());
    }

    private void recreateAndAdopt() throws Exception {
        AtomicReference<KeyValueViewerActivity> recreated = new AtomicReference<>();
        KeyValueViewerActivity previous = host;
        Application.ActivityLifecycleCallbacks callback = new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
                if (activity instanceof KeyValueViewerActivity created && created != previous) {
                    recreated.set(created);
                }
            }
            @Override public void onActivityStarted(Activity activity) { }
            @Override public void onActivityResumed(Activity activity) { }
            @Override public void onActivityPaused(Activity activity) { }
            @Override public void onActivityStopped(Activity activity) { }
            @Override public void onActivitySaveInstanceState(Activity activity, Bundle outState) { }
            @Override public void onActivityDestroyed(Activity activity) { }
        };
        previous.getApplication().registerActivityLifecycleCallbacks(callback);
        try {
            instrumentation.runOnMainSync(previous::recreate);
            await("Recreated host did not appear", () -> recreated.get() != null
                    && !recreated.get().isDestroyed() && recreated.get().hasWindowFocus());
            host = recreated.get();
        } finally {
            previous.getApplication().unregisterActivityLifecycleCallbacks(callback);
        }
    }

    // ---------- harness ----------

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
        assertTrue("Appearance preferences saved", edit.commit());
        instrumentation.runOnMainSync(() -> {
            AppFont.invalidate();
            ThemeRegistry.reload(context);
        });
    }

    private void launch() {
        Intent intent = new Intent(context, KeyValueViewerActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra(KeyValueViewerActivity.EXTRA_DB_PATH, fixture.getAbsolutePath())
                .putExtra(KeyValueViewerActivity.EXTRA_ORIGINAL_PATH, fixture.getAbsolutePath());
        host = (KeyValueViewerActivity) instrumentation.startActivitySync(intent);
        instrumentation.waitForIdleSync();
    }

    private void finishHost() throws InterruptedException {
        KeyValueViewerActivity closing = host;
        if (closing == null) return;
        if (!closing.isDestroyed()) {
            instrumentation.runOnMainSync(() -> {
                dismissHostDialogs(closing);
                closing.finishAndRemoveTask();
            });
            await("KV host did not finish destroying", closing::isDestroyed);
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    private void dismissHostDialogs(KeyValueViewerActivity closing) {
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

    private void awaitLoaded(int page, int pages) throws Exception {
        String expected = context.getString(R.string.sqlite_page_info, page, pages);
        AtomicReference<String> diag = new AtomicReference<>("no state");
        try {
            await("Viewer did not load page " + page, () -> {
                try {
                    TextView pageView = (TextView) field("pageView").get(host);
                    diag.set("pageView='" + pageView.getText() + "' pageIndex=" + intField("pageIndex")
                            + " busy=" + booleanField("busy") + " prefix='" + searchText() + "'");
                    return expected.contentEquals(pageView.getText()) && !booleanField("busy");
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError(e);
                }
            });
        } catch (AssertionError timeout) {
            throw new AssertionError("Viewer did not load page " + page + "; state: " + diag.get(), timeout);
        }
    }

    private View requireDialog(String title) throws Exception {
        AtomicReference<View> found = new AtomicReference<>();
        AtomicReference<String> diag = new AtomicReference<>("no windows");
        try {
            await("Dialog did not appear: " + title, () -> {
                View root = findDialog(title);
                if (root == null) {
                    StringBuilder summary = new StringBuilder();
                    for (View windowRoot : WindowInspector.getGlobalWindowViews()) {
                        Activity owner = ownerActivity(windowRoot);
                        TextView alertTitle = windowRoot.findViewById(androidx.appcompat.R.id.alertTitle);
                        summary.append('[')
                                .append(owner == null ? "null" : owner.getClass().getSimpleName())
                                .append(" shown=").append(windowRoot.isShown())
                                .append(" focus=").append(windowRoot.hasWindowFocus())
                                .append(" title=").append(alertTitle == null ? "null" : alertTitle.getText())
                                .append(']');
                    }
                    diag.set(summary.toString());
                    return false;
                }
                if (!root.isLaidOut() || root.isLayoutRequested()) {
                    diag.set("root laid=" + root.isLaidOut()
                            + " requested=" + root.isLayoutRequested());
                    return false;
                }
                View positive = root.findViewById(android.R.id.button1);
                if (positive != null && positive.getVisibility() == View.VISIBLE
                        && (!positive.isLaidOut() || positive.isLayoutRequested())) return false;
                found.set(root);
                return true;
            });
        } catch (AssertionError timeout) {
            throw new AssertionError("Dialog did not appear: " + title + "; windows: " + diag.get(), timeout);
        }
        return found.get();
    }

    private View findDialog(String title) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != host || !root.isShown() || root == host.getWindow().peekDecorView()) continue;
            TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
            if (candidate != null && title.contentEquals(candidate.getText())) return root;
        }
        return null;
    }

    private void assertDialogOpen(String title) throws Exception {
        await("Dialog not open: " + title, () -> findDialog(title) != null);
    }

    private void clickButton(View dialog, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Dialog button present", button);
            assertTrue("Dialog button handled", button.performClick());
        });
        await("Dialog did not dismiss", () -> !dialog.isAttachedToWindow() || !dialog.isShown());
    }

    private void clickItem(View dialog, int position) throws Exception {
        AtomicReference<android.widget.ListView> found = new AtomicReference<>();
        await("Dialog list did not appear", () -> {
            for (android.widget.ListView list : all(dialog, android.widget.ListView.class)) {
                if (list.isShown() && list.getAdapter() != null && list.getAdapter().getCount() > position) {
                    found.set(list);
                    return true;
                }
            }
            return false;
        });
        await("Dialog item did not lay out", () -> {
            android.widget.ListView list = found.get();
            View row = list.getChildAt(position - list.getFirstVisiblePosition());
            return row != null && row.isLaidOut() && !row.isLayoutRequested();
        });
        instrumentation.runOnMainSync(() -> {
            android.widget.ListView list = found.get();
            View row = list.getChildAt(position - list.getFirstVisiblePosition());
            assertTrue("Dialog item click handled",
                    list.performItemClick(row, position, list.getAdapter().getItemId(position)));
        });
        instrumentation.waitForIdleSync();
    }

    private TextInputLayout findLayoutByHint(View dialog, String hint) {
        for (TextInputLayout layout : all(dialog, TextInputLayout.class)) {
            if (hint.contentEquals(layout.getHint())) return layout;
        }
        return null;
    }

    private View awaitRowWithKeyText(String key) throws Exception {
        AtomicReference<View> found = new AtomicReference<>();
        await("Row did not lay out: " + key, () -> {
            View row = findRowWithKeyText(key);
            if (row == null || !row.isLaidOut() || row.isLayoutRequested() || !row.isShown()) return false;
            found.set(row);
            return true;
        });
        return found.get();
    }

    private View findRowWithKeyText(String key) {
        if (Looper.myLooper() == Looper.getMainLooper()) return findRowWithKeyTextOnMain(key);
        AtomicReference<View> ref = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> ref.set(findRowWithKeyTextOnMain(key)));
        return ref.get();
    }

    private View findRowWithKeyTextOnMain(String key) {
        try {
            View dataTable = (View) field("dataTable").get(host);
            for (int i = 0; i < ((ViewGroup) dataTable).getChildCount(); i++) {
                View row = ((ViewGroup) dataTable).getChildAt(i);
                for (TextView text : all(row, TextView.class)) {
                    if (key.contentEquals(text.getText())) return row;
                }
            }
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
        return null;
    }

    private void clickFieldButton(String fieldName) throws Exception {
        instrumentation.runOnMainSync(() -> {
            try {
                MaterialButton button = (MaterialButton) field(fieldName).get(host);
                assertTrue("Button click handled: " + fieldName, button.performClick());
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        instrumentation.waitForIdleSync();
    }

    private String searchText() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            try {
                return ((TextView) field("searchInput").get(host)).getText().toString();
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
        AtomicReference<String> ref = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> ref.set(searchText()));
        return ref.get();
    }

    private int intField(String name) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            try {
                return field(name).getInt(host);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
        AtomicReference<Integer> ref = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> ref.set(intField(name)));
        return ref.get();
    }

    private boolean booleanField(String name) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            try {
                return field(name).getBoolean(host);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
        AtomicReference<Boolean> ref = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> ref.set(booleanField(name)));
        return ref.get();
    }

    private int scrollField(String name, boolean horizontal) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            try {
                View scroll = (View) field(name).get(host);
                return horizontal ? scroll.getScrollX() : scroll.getScrollY();
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
        AtomicReference<Integer> ref = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> ref.set(scrollField(name, horizontal)));
        return ref.get();
    }

    private Field field(String name) throws NoSuchFieldException {
        Field field = KeyValueViewerActivity.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private int dp(int value) {
        return Math.round(value * host.getResources().getDisplayMetrics().density);
    }

    private void await(String description, BooleanSupplier condition) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicBoolean ready = new AtomicBoolean();
            instrumentation.runOnMainSync(() -> ready.set(condition.getAsBoolean()));
            if (ready.get()) return;
            Thread.sleep(50);
        }
        throw new AssertionError(description);
    }

    private static <T extends View> List<T> all(View root, Class<T> type) {
        List<T> out = new ArrayList<>();
        collect(root, type, out);
        return out;
    }

    private static <T extends View> void collect(View view, Class<T> type, List<T> out) {
        if (type.isInstance(view)) out.add(type.cast(view));
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) collect(group.getChildAt(i), type, out);
        }
    }

    private static void deleteTree(File root) throws Exception {
        if (root == null || !root.exists()) return;
        try (Stream<java.nio.file.Path> stream = Files.walk(root.toPath())) {
            stream.sorted((a, b) -> b.compareTo(a)).forEach(path -> path.toFile().delete());
        }
    }

    private static Throwable appendFailure(Throwable previous, Throwable next) {
        if (previous == null) return next;
        previous.addSuppressed(next);
        return previous;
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
}
