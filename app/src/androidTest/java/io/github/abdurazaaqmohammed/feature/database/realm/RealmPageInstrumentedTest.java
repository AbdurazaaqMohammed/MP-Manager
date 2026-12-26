package io.github.abdurazaaqmohammed.feature.database.realm;

import io.github.abdurazaaqmohammed.ui.database.RealmViewerActivity;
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
import android.view.inspector.WindowInspector;
import android.widget.ListView;
import android.widget.TextView;

import androidx.appcompat.view.WindowCallbackWrapper;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputEditText;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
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
import io.github.abdurazaaqmohammed.feature.database.DatabaseRuntimeLibs;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.realm.DynamicRealm;
import io.realm.RealmConfiguration;
import io.realm.RealmQuery;

/**
 * Realm viewer page chrome and saved-state restoration on a synthetic fixture
 * (Aardvark sorts first; Person has 105 rows over two pages plus a draft
 * inserted through the real row form). Covers themes/fonts chrome, class
 * picker selection, recreation restoring class, page index, horizontal /
 * vertical scroll and dirty draft rows in the working copy, then saves
 * through the real flow and verifies write-back in the fixture Realm. No row
 * or class is deleted from the saved store.
 */
@SdkSuppress(minSdkVersion = 29)
public class RealmPageInstrumentedTest {

    private static final int PERSON_COUNT = 105;
    private static final String DRAFT_NAME = "draft-name-999-abcdefghijklmnopqrstuv";

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private RealmViewerActivity host;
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

        DatabaseRuntimeLibs.ensureRealmLoaded(context);
        io.realm.Realm.init(context);
        fixtureDirectory = new File(context.getCacheDir(), "realm-page-fixture-" + UUID.randomUUID());
        assertTrue("Fixture directory created", fixtureDirectory.mkdirs());
        fixture = new File(fixtureDirectory, "people.realm");
        RealmConfiguration config = realmConfig();
        try (DynamicRealm realm = DynamicRealm.getInstance(config)) {
            realm.executeTransaction(r -> {
                r.getSchema().create("Aardvark")
                        .addField("id", Long.class)
                        .addField("name", String.class)
                        .addPrimaryKey("id");
                r.createObject("Aardvark", 1L).set("name", "aardvark-row");
                r.getSchema().create("Person")
                        .addField("id", Long.class)
                        .addField("name", String.class)
                        .addField("note", String.class)
                        .addField("score", Double.class)
                        .addPrimaryKey("id");
                for (int i = 1; i <= PERSON_COUNT; i++) {
                    io.realm.DynamicRealmObject person = r.createObject("Person", (long) i);
                    person.set("name", nameValue(i));
                    person.set("note", noteValue(i));
                    person.set("score", i + 0.5);
                }
            });
        }
        assertTrue("Realm fixture created", fixture.isFile());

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
                awaitAnyLoaded();
                if (!"Person".equals(classButtonText())) {
                    selectClass("Person", theme, customFont, defaultStyles);
                }
                awaitLoaded(1, 2);
                assertPageChrome(theme, customFont, defaultStyles);
                finishHost();
            }
        }
    }

    @Test public void recreationRestoresClassPageScrollDraftAndSaveWritesBack() throws Exception {
        configureAppearance(BuiltInThemes.LIGHT_ID, false);
        launch();
        awaitAnyLoaded();
        if (!"Person".equals(classButtonText())) {
            selectClass("Person", null, false, null);
        }
        awaitLoaded(1, 2);

        instrumentation.runOnMainSync(() -> {
            try {
                ((View) field("dataScroll").get(host)).scrollTo(120, 0);
                ((View) field("verticalScroll").get(host)).scrollTo(0, 400);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        await("Scroll positions did not apply", () -> scrollField("dataScroll", true) == 120
                && scrollField("headerScroll", true) == 120
                && scrollField("verticalScroll", false) == 400);

        insertDraftThroughForm();
        assertEquals("Draft insert marks the store dirty", true, booleanField("dirty"));
        assertLeaveDialogKeepsEditing();

        int expectedX = scrollField("dataScroll", true);
        int expectedY = scrollField("verticalScroll", false);
        recreateAndAdopt();
        awaitLoaded(1, 2);
        await("Restored class selection", () -> "Person".equals(classButtonText()));
        await("Restored page index", () -> intField("pageIndex") == 0);
        await("Restored horizontal scroll", () -> scrollField("dataScroll", true) == expectedX
                && scrollField("headerScroll", true) == expectedX);
        await("Restored vertical scroll", () -> scrollField("verticalScroll", false) == expectedY);
        assertEquals("Restored dirty state", true, booleanField("dirty"));
        instrumentation.runOnMainSync(() -> {
            try {
                MaterialButton save = (MaterialButton) field("saveButton").get(host);
                assertTrue("Save re-enabled for the restored draft", save.isEnabled());
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });

        clickFieldButton("nextButton");
        awaitLoaded(2, 2);
        awaitRowWithCellText(DRAFT_NAME);
        assertDeleteConfirmationCancels();

        recreateAndAdopt();
        awaitLoaded(2, 2);
        await("Restored class on page two", () -> "Person".equals(classButtonText())
                && intField("pageIndex") == 1);
        awaitRowWithCellText(DRAFT_NAME);
        assertEquals("Restored dirty state on page two", true, booleanField("dirty"));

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
            assertEquals("Saved dialog title", context.getString(R.string.database_saved),
                    title.getText().toString());
            assertFalse("Saved message non-empty", message.getText().toString().isEmpty());
            assertNotNull("Saved title font", title.getTypeface());
            assertNotNull("Saved message font", message.getTypeface());
        });
        clickButton(saved, android.R.id.button1);
        await("Dirty cleared after save", () -> !booleanField("dirty"));

        String storedName;
        try (DynamicRealm realm = DynamicRealm.getInstance(realmConfig())) {
            RealmQuery<io.realm.DynamicRealmObject> query = realm.where("Person").equalTo("id", 999L);
            io.realm.DynamicRealmObject draft = query.findFirst();
            assertNotNull("Draft row present in the fixture Realm", draft);
            storedName = draft.getString("name");
        }
        assertEquals("Draft written back to the fixture Realm", DRAFT_NAME, storedName);
    }

    private RealmConfiguration realmConfig() {
        return new RealmConfiguration.Builder()
                .directory(fixtureDirectory)
                .name("people.realm")
                .schemaVersion(1)
                .allowWritesOnUiThread(true)
                .build();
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
                        if ("people.realm".contentEquals(text.getText())) title = text;
                        else subtitle = text;
                    }
                }
                assertNotNull("Toolbar title present", title);
                assertNotNull("Toolbar subtitle present", subtitle);
                assertTrue("Subtitle carries the fixture folder",
                        subtitle.getText().toString().contains(fixtureDirectory.getName()));
                assertFont(title, prefix + "title", customFont, selectedFont, defaultStyles);
                assertFont(subtitle, prefix + "subtitle", customFont, selectedFont, defaultStyles);

                MaterialButton classButton = (MaterialButton) field("classButton").get(host);
                assertEquals("Class button shows Person", "Person", classButton.getText().toString());
                assertTrue("Class button is at least 48dp high", classButton.getHeight() >= dp(48));
                assertTrue("Class button minimum height is 48dp", classButton.getMinimumHeight() >= dp(48));
                assertFont(classButton, prefix + "class-button", customFont, selectedFont, defaultStyles);

                View schemaButton = findByContentDescription(context.getString(R.string.database_schema_action));
                assertNotNull("Schema button present by description", schemaButton);

                TextView info = (TextView) field("infoView").get(host);
                assertTrue("Info text reports both pages",
                        info.getText().toString().startsWith(
                                context.getString(R.string.database_objects_info, PERSON_COUNT, 1, 2)));
                assertFont(info, prefix + "info", customFont, selectedFont, defaultStyles);

                MaterialButton save = (MaterialButton) field("saveButton").get(host);
                assertEquals("Save button text", context.getString(R.string.save), save.getText().toString());
                assertFalse("Save disabled before any edit", save.isEnabled());
                assertTrue("Save button is at least 48dp high", save.getHeight() >= dp(48));
                assertFont(save, prefix + "save", customFont, selectedFont, defaultStyles);

                MaterialButton previous = (MaterialButton) field("previousButton").get(host);
                MaterialButton next = (MaterialButton) field("nextButton").get(host);
                MaterialButton add = (MaterialButton) field("addButton").get(host);
                assertEquals("Previous description", context.getString(R.string.previous),
                        String.valueOf(previous.getContentDescription()));
                assertEquals("Next description", context.getString(R.string.next),
                        String.valueOf(next.getContentDescription()));
                assertEquals("Add description", context.getString(R.string.sqlite_add_row),
                        String.valueOf(add.getContentDescription()));
                assertFalse("Previous disabled on page one", previous.isEnabled());
                assertTrue("Next enabled on page one", next.isEnabled());
                assertTrue("Add enabled after load", add.isEnabled());

                TextView pageView = (TextView) field("pageView").get(host);
                assertEquals("Page readout", context.getString(R.string.sqlite_page_info, 1, 2),
                        pageView.getText().toString());
                assertEquals("Empty view hidden with rows", View.GONE,
                        ((View) field("emptyView").get(host)).getVisibility());

                View headerTable = (View) field("headerTable").get(host);
                ViewGroup headerRow = (ViewGroup) ((ViewGroup) headerTable).getChildAt(0);
                TextView nameHeader = (TextView) headerRow.getChildAt(1);
                assertEquals("Name header text", "name", nameHeader.getText().toString());
                assertEquals("Name header bold", Typeface.BOLD, nameHeader.getTypeface().getStyle());
                assertEquals("Name header color", onText, nameHeader.getCurrentTextColor());
                assertFont(nameHeader, prefix + "name-header", customFont, selectedFont, defaultStyles);

                View dataTable = (View) field("dataTable").get(host);
                View row = ((ViewGroup) dataTable).getChildAt(0);
                TextView idCell = (TextView) ((ViewGroup) row).getChildAt(0);
                TextView nameCell = (TextView) ((ViewGroup) row).getChildAt(1);
                TextView scoreCell = (TextView) ((ViewGroup) row).getChildAt(3);
                assertEquals("First id cell", "1", idCell.getText().toString());
                assertEquals("First name cell", nameValue(1), nameCell.getText().toString());
                assertEquals("First score cell", "1.5", scoreCell.getText().toString());
                assertEquals("Id cell monospace style", Typeface.NORMAL, idCell.getTypeface().getStyle());
                assertEquals("Id cell color", onText, idCell.getCurrentTextColor());
                assertTrue("Data row is focusable", row.isFocusable());
                assertEquals("Row accessible description",
                        "1, " + nameValue(1) + ", " + noteValue(1) + ", 1.5",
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

    // ---------- flows ----------

    private void selectClass(String label, String theme, boolean customFont,
                             Map<String, Integer> defaultStyles) throws Exception {
        clickFieldButton("classButton");
        View picker = requireDialog(context.getString(R.string.sqlite_choose_table));
        if (theme != null) {
            instrumentation.runOnMainSync(() -> {
                TextView title = picker.findViewById(androidx.appcompat.R.id.alertTitle);
                assertEquals("Picker title", context.getString(R.string.sqlite_choose_table),
                        title.getText().toString());
                assertFont(title, theme + "/class-picker/title", customFont,
                        AppFont.typeface(host), defaultStyles);
            });
        }
        clickItemByText(picker, label);
        await("Class button did not follow selection", () -> label.equals(classButtonText()));
    }

    private void insertDraftThroughForm() throws Exception {
        clickFieldButton("addButton");
        View form = requireDialog(context.getString(R.string.sqlite_add_row));
        instrumentation.runOnMainSync(() -> {
            TextView title = form.findViewById(androidx.appcompat.R.id.alertTitle);
            assertEquals("Add row title", context.getString(R.string.sqlite_add_row),
                    title.getText().toString());
            assertNotNull("Add row title font", title.getTypeface());
        });
        List<TextInputEditText> inputs = all(form, TextInputEditText.class);
        assertEquals("One input per field", 4, inputs.size());
        instrumentation.runOnMainSync(() -> {
            inputs.get(0).setText("999");
            inputs.get(1).setText(DRAFT_NAME);
            inputs.get(2).setText("draft note");
            inputs.get(3).setText("9.5");
        });
        clickButton(form, android.R.id.button1);
        await("Draft insert did not finish", () -> !booleanField("busy") && booleanField("dirty"));
    }

    private void assertDeleteConfirmationCancels() throws Exception {
        View row = awaitRowWithCellText(DRAFT_NAME);
        instrumentation.runOnMainSync(() -> assertTrue("Row long-press handled", row.performLongClick()));
        View menu = requireDialog(context.getString(R.string.database_row_actions));
        instrumentation.runOnMainSync(() -> {
            TextView title = menu.findViewById(androidx.appcompat.R.id.alertTitle);
            assertEquals("Row actions title", context.getString(R.string.database_row_actions),
                    title.getText().toString());
            assertNotNull("Row actions title font", title.getTypeface());
        });
        clickItem(menu, 1);
        View confirm = requireDialog(context.getString(R.string.database_delete_row_title));
        instrumentation.runOnMainSync(() -> {
            TextView message = confirm.findViewById(android.R.id.message);
            assertEquals("Delete row message", context.getString(R.string.database_delete_row_message),
                    message.getText().toString());
            assertNotNull("Delete message font", message.getTypeface());
            TextView positive = confirm.findViewById(android.R.id.button1);
            assertEquals("Delete action text", context.getString(R.string.database_delete_row),
                    positive.getText().toString());
            assertNotNull("Delete action font", positive.getTypeface());
        });
        clickButton(confirm, android.R.id.button2);
        awaitRowWithCellText(DRAFT_NAME);
    }

    private void assertLeaveDialogKeepsEditing() throws Exception {
        instrumentation.runOnMainSync(() -> {
            try {
                ViewGroup toolbar = (ViewGroup) field("toolbar").get(host);
                java.util.List<android.widget.ImageButton> navButtons =
                        all(toolbar, android.widget.ImageButton.class);
                assertFalse("Toolbar navigation present", navButtons.isEmpty());
                assertTrue("Navigation click handled", navButtons.get(0).performClick());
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
        AtomicReference<RealmViewerActivity> recreated = new AtomicReference<>();
        RealmViewerActivity previous = host;
        Application.ActivityLifecycleCallbacks callback = new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
                if (activity instanceof RealmViewerActivity created && created != previous) {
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
        Intent intent = new Intent(context, RealmViewerActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra(RealmViewerActivity.EXTRA_DB_PATH, fixture.getAbsolutePath())
                .putExtra(RealmViewerActivity.EXTRA_ORIGINAL_PATH, fixture.getAbsolutePath());
        host = (RealmViewerActivity) instrumentation.startActivitySync(intent);
        instrumentation.waitForIdleSync();
    }

    private void finishHost() throws InterruptedException {
        RealmViewerActivity closing = host;
        if (closing == null) return;
        if (!closing.isDestroyed()) {
            instrumentation.runOnMainSync(() -> {
                dismissHostDialogs(closing);
                closing.finishAndRemoveTask();
            });
            await("Realm host did not finish destroying", closing::isDestroyed);
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    private void dismissHostDialogs(RealmViewerActivity closing) {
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

    private void awaitAnyLoaded() throws Exception {
        await("Viewer did not load its first page", () -> {
            try {
                TextView pageView = (TextView) field("pageView").get(host);
                return pageView.getText() != null && !pageView.getText().toString().isEmpty()
                        && !booleanField("busy");
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    private void awaitLoaded(int page, int pages) throws Exception {
        String expected = context.getString(R.string.sqlite_page_info, page, pages);
        AtomicReference<String> diag = new AtomicReference<>("no state");
        try {
            await("Viewer did not load page " + page, () -> {
                try {
                    TextView pageView = (TextView) field("pageView").get(host);
                    diag.set("pageView='" + pageView.getText() + "' pageIndex=" + intField("pageIndex")
                            + " busy=" + booleanField("busy") + " class=" + classButtonText());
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
        await("Dialog did not appear: " + title, () -> {
            View root = findDialog(title);
            if (root == null || !root.isLaidOut() || root.isLayoutRequested()) return false;
            found.set(root);
            return true;
        });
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

    private void clickButton(View dialog, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Dialog button present", button);
            assertTrue("Dialog button handled", button.performClick());
        });
        await("Dialog did not dismiss", () -> !dialog.isAttachedToWindow() || !dialog.isShown());
    }

    private void clickItem(View dialog, int position) throws Exception {
        AtomicReference<ListView> found = new AtomicReference<>();
        await("Dialog list did not appear", () -> {
            for (ListView list : all(dialog, ListView.class)) {
                if (list.isShown() && list.getAdapter() != null && list.getAdapter().getCount() > position) {
                    found.set(list);
                    return true;
                }
            }
            return false;
        });
        await("Dialog item did not lay out", () -> {
            ListView list = found.get();
            View row = list.getChildAt(position - list.getFirstVisiblePosition());
            return row != null && row.isLaidOut() && !row.isLayoutRequested();
        });
        instrumentation.runOnMainSync(() -> {
            ListView list = found.get();
            View row = list.getChildAt(position - list.getFirstVisiblePosition());
            assertTrue("Dialog item click handled",
                    list.performItemClick(row, position, list.getAdapter().getItemId(position)));
        });
        instrumentation.waitForIdleSync();
    }

    private void clickItemByText(View dialog, String text) throws Exception {
        AtomicReference<ListView> found = new AtomicReference<>();
        AtomicReference<Integer> positionRef = new AtomicReference<>();
        await("Dialog item did not appear: " + text, () -> {
            for (ListView list : all(dialog, ListView.class)) {
                if (list.getAdapter() == null) continue;
                for (int i = 0; i < list.getAdapter().getCount(); i++) {
                    if (text.equals(String.valueOf(list.getAdapter().getItem(i)))) {
                        found.set(list);
                        positionRef.set(i);
                        return true;
                    }
                }
            }
            return false;
        });
        int position = positionRef.get();
        await("Dialog item did not lay out: " + text, () -> {
            ListView list = found.get();
            View row = list.getChildAt(position - list.getFirstVisiblePosition());
            return row != null && row.isLaidOut() && !row.isLayoutRequested();
        });
        instrumentation.runOnMainSync(() -> {
            ListView list = found.get();
            View row = list.getChildAt(position - list.getFirstVisiblePosition());
            assertTrue("Dialog item click handled",
                    list.performItemClick(row, position, list.getAdapter().getItemId(position)));
        });
        instrumentation.waitForIdleSync();
    }

    private View findByContentDescription(String description) {
        for (View candidate : all(host.getWindow().getDecorView(), View.class)) {
            CharSequence candidateDescription = candidate.getContentDescription();
            if (candidateDescription != null && description.contentEquals(candidateDescription)) {
                return candidate;
            }
        }
        return null;
    }

    private View awaitRowWithCellText(String text) throws Exception {
        AtomicReference<View> found = new AtomicReference<>();
        await("Row did not lay out: " + text, () -> {
            View row = findRowWithCellText(text);
            if (row == null || !row.isLaidOut() || row.isLayoutRequested() || !row.isShown()) return false;
            found.set(row);
            return true;
        });
        return found.get();
    }

    private View findRowWithCellText(String text) {
        if (Looper.myLooper() == Looper.getMainLooper()) return findRowWithCellTextOnMain(text);
        AtomicReference<View> ref = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> ref.set(findRowWithCellTextOnMain(text)));
        return ref.get();
    }

    private View findRowWithCellTextOnMain(String text) {
        try {
            View dataTable = (View) field("dataTable").get(host);
            for (int i = 0; i < ((ViewGroup) dataTable).getChildCount(); i++) {
                View row = ((ViewGroup) dataTable).getChildAt(i);
                for (TextView cell : all(row, TextView.class)) {
                    if (text.contentEquals(cell.getText())) return row;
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

    private String classButtonText() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            try {
                return ((TextView) field("classButton").get(host)).getText().toString();
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        }
        AtomicReference<String> ref = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> ref.set(classButtonText()));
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
        Field field = RealmViewerActivity.class.getDeclaredField(name);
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

    private static String nameValue(int i) {
        return String.format("name-%03d-abcdefghijklmnopqrstuv", i);
    }

    private static String noteValue(int i) {
        return String.format("note-%03d-abcdefghijklmnopqrstuv", i);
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
