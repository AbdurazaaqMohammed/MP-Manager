package io.github.abdurazaaqmohammed.ui.editor.arsc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.ListView;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.appbar.MaterialToolbar;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.ui.editor.dex.activity.TranslationModeActivity;
import io.github.abdurazaaqmohammed.re.translation.TranslationBottomBarShortcuts;

/**
 * TranslationMode bottom-bar customize dialogs (Wave E, guarded modder
 * tree, two related dialogs): shared construction through
 * {@code BaseDialog} via {@code DialogUtil.showHorizontal} with explicit
 * app-font chrome ({@code applyChrome} plus posted {@code AppFont} on the
 * visible list rows), preserving row composition (slot label, newline,
 * arrow, current action label), Reset (resetAll + toast + reopen), Close,
 * single-choice checked position, pick (setAction + dismiss + reopen
 * slots) and Cancel (reopen slots) listeners from the raw
 * {@code MaterialAlertDialogBuilder} constructions.
 * <p>
 * Row fonts for scrolled-off rows rely on the dialog-context inflater;
 * only visible rows are asserted here. The remaining editor chrome,
 * draft retention, large-font behavior and real TalkBack acceptance
 * remain open.
 */
@SdkSuppress(minSdkVersion = 29)
public class TranslationBottomBarDialogInstrumentedTest {

    private static final String FIXTURE_JSON =
            "{\"w01\":\"Apple\",\"w02\":\"Banana\",\"w03\":\"Cherry\","
                    + "\"w04\":\"Delta\",\"w05\":\"Eagle\",\"w06\":\"Forest\","
                    + "\"w07\":\"Garden\",\"w08\":\"Harbor\",\"w09\":\"Island\","
                    + "\"w10\":\"Jungle\",\"w11\":\"Kite\",\"w12\":\"Lemon\","
                    + "\"w13\":\"Mango\",\"w14\":\"Night\",\"w15\":\"Ocean\","
                    + "\"w16\":\"Panda\",\"w17\":\"Queen\",\"w18\":\"River\","
                    + "\"w19\":\"Solar\",\"w20\":\"Tiger\",\"w21\":\"Umber\","
                    + "\"w22\":\"Violet\",\"w23\":\"Window\",\"w24\":\"Yellow\","
                    + "\"w25\":\"Zebra\",\"w26\":\"Anchor\",\"w27\":\"Beacon\","
                    + "\"w28\":\"Cedar\",\"w29\":\"Desert\",\"w30\":\"Ember\"}";

    private final Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private SharedPreferences hintPrefs;
    private boolean hintHad;
    private boolean hintBefore;
    private SharedPreferences translationPrefs;
    private Map<String, ?> translationPrefsBefore;
    private SharedPreferences bottomBarPrefs;
    private Map<String, ?> bottomBarPrefsBefore;
    private TranslationModeActivity host;
    private File fixtureDir;
    private File fixtureFile;
    private File fontFile;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        fixtureDir = new File(context.getFilesDir(), "translation-bottombar-fixture");
        fixtureFile = new File(fixtureDir, "strings.json");
        fontFile = new File(context.getFilesDir(), "translation-bottombar-font.ttf");
        if (fontFile.exists()) fontFile.delete();
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath());
        }
        // BaseActivity may redirect to the All-files-access settings page
        // without this grant, detaching any dialog shown from it.
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();
        // Suppress the post-load long-press hint dialog so it cannot mask the
        // bottom-bar dialogs; restore the previous value in tearDown.
        hintPrefs = context.getSharedPreferences(
                EditorLongPressHints.PREFS_NAME, Context.MODE_PRIVATE);
        String hintKey = EditorLongPressHints.prefKey("translation_mode");
        hintHad = hintPrefs.contains(hintKey);
        hintBefore = hintPrefs.getBoolean(hintKey, false);
        instrumentation.runOnMainSync(() -> assertTrue(hintPrefs.edit()
                .putBoolean(hintKey, true).commit()));
        // Snapshot both whole preference files, then ensure the noise
        // filter defaults on; both files are restored whole-file in
        // tearDown.
        translationPrefs = context.getSharedPreferences("translation_prefs", Context.MODE_PRIVATE);
        translationPrefsBefore = new HashMap<>(translationPrefs.getAll());
        bottomBarPrefs = context.getSharedPreferences(
                "translation_bottom_bar_lp", Context.MODE_PRIVATE);
        bottomBarPrefsBefore = new HashMap<>(bottomBarPrefs.getAll());
        instrumentation.runOnMainSync(() -> assertTrue(translationPrefs.edit()
                .remove("translation_filter_non_translatable")
                .remove("translation_last_filter").commit()));
        resetFixture();
    }

    @After public void tearDown() throws Exception {
        closeHost();
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (hintPrefs != null) {
            String hintKey = EditorLongPressHints.prefKey("translation_mode");
            SharedPreferences.Editor edit = hintPrefs.edit();
            if (hintHad) edit.putBoolean(hintKey, hintBefore);
            else edit.remove(hintKey);
            edit.commit();
        }
        if (translationPrefs != null && translationPrefsBefore != null) {
            Map<String, ?> snapshot = translationPrefsBefore;
            instrumentation.runOnMainSync(() -> restore(translationPrefs, snapshot));
        }
        if (bottomBarPrefs != null && bottomBarPrefsBefore != null) {
            Map<String, ?> snapshot = bottomBarPrefsBefore;
            instrumentation.runOnMainSync(() -> restore(bottomBarPrefs, snapshot));
        }
        deleteTree(fixtureDir);
        if (fontFile != null) fontFile.delete();
    }

    @Test public void customizeChromeAcrossThemes() throws Exception {
        byte[] fixtureBefore = Files.readAllBytes(fixtureFile.toPath());
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            clearBottomBarPrefs();
            openHost(theme);
            pollLoaded();

            View dialog = openSlots();
            String[] row0Text = {null};
            instrumentation.runOnMainSync(() -> {
                assertEquals("Requested theme applied", theme,
                        ThemeRegistry.appliedBaseId(host));
                ListView list = onlyList(dialog);
                assertEquals("Slot rows listed",
                        TranslationBottomBarShortcuts.allSlots().size(),
                        list.getAdapter().getCount());

                row0Text[0] = captureRowText(dialog, 0);
                assertTrue("First row composes slot and action labels",
                        row0Text[0].contains("\n\u21B3 "));
                assertTrue("First row shows the current action arrow",
                        row0Text[0].contains("\u21B3"));

                TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
                assertNotNull("Customize title", title);
                assertEquals("Customize title text",
                        host.getString(R.string.translation_customize_long_press),
                        title.getText().toString());
                assertAppFont(title, "customize title");

                TextView reset = dialog.findViewById(android.R.id.button3);
                assertNotNull("Reset neutral present", reset);
                assertEquals("Reset button text", host.getString(R.string.reset),
                        reset.getText().toString());
                assertAppFont(reset, "reset button");

                TextView close = dialog.findViewById(android.R.id.button1);
                assertNotNull("Close positive present", close);
                assertEquals("Close button text", host.getString(R.string.close),
                        close.getText().toString());
                assertAppFont(close, "close button");
            });
            // Production posts list row font application; poll until the
            // visible first row carries the app font.
            pollRowAppFont(dialog, 0);
            instrumentation.waitForIdleSync();
            assertButton48(dialog, android.R.id.button3);
            assertButton48(dialog, android.R.id.button1);

            clickButton(dialog, android.R.id.button1);
            awaitDetached(dialog);

            closeHost();
            assertTrue("Fixture JSON bytes unchanged for " + theme,
                    Arrays.equals(fixtureBefore, Files.readAllBytes(fixtureFile.toPath())));
        }
        assertTrue("Fixture JSON bytes unchanged after all themes",
                Arrays.equals(fixtureBefore, Files.readAllBytes(fixtureFile.toPath())));
    }

    @Test public void pickActionResetAndRecreation() throws Exception {
        byte[] fixtureBefore = Files.readAllBytes(fixtureFile.toPath());
        clearBottomBarPrefs();
        openHost(BuiltInThemes.DARK_ID);
        pollLoaded();

        String slot0 = TranslationBottomBarShortcuts.allSlots().get(0);
        String defaultAction = getActionOnMain(slot0);

        View slots = openSlots();
        String rowBefore = captureRowTextOnMain(slots, 0);
        clickListItem(slots, 0);
        View pick = pollPickDialog(15_000);
        assertNotNull("Pick dialog shown", pick);

        int expectedChecked = TranslationBottomBarShortcuts.allActions().indexOf(defaultAction);
        int[] checkedCapture = {-1};
        instrumentation.runOnMainSync(() -> {
            ListView list = onlyList(pick);
            assertEquals("All actions listed",
                    TranslationBottomBarShortcuts.allActions().size(),
                    list.getAdapter().getCount());
            TextView title = pick.findViewById(androidx.appcompat.R.id.alertTitle);
            assertNotNull("Pick title", title);
            assertEquals("Pick title is the slot label",
                    host.getString(R.string.translation_select_all),
                    title.getText().toString());
            assertAppFont(title, "pick title");

            TextView cancel = pick.findViewById(android.R.id.button2);
            assertNotNull("Cancel button present", cancel);
            assertEquals("Cancel button text",
                    host.getString(android.R.string.cancel), cancel.getText().toString());
            assertAppFont(cancel, "pick cancel button");

            checkedCapture[0] = list.getCheckedItemPosition();
        });
        assertEquals("Checked position reflects the current action",
                expectedChecked, checkedCapture[0]);

        int targetPosition = (checkedCapture[0] + 1)
                % TranslationBottomBarShortcuts.allActions().size();
        String target = TranslationBottomBarShortcuts.allActions().get(targetPosition);
        clickListItem(pick, targetPosition);
        awaitDetached(pick);

        View slotsAfterPick = pollByTitle(
                host.getString(R.string.translation_customize_long_press), 15_000);
        assertNotNull("Slots dialog reopened after pick", slotsAfterPick);
        pollActionEquals(slot0, target, 5_000);
        String rowAfterPick = captureRowTextOnMain(slotsAfterPick, 0);
        assertTrue("Row still shows the action arrow after pick",
                rowAfterPick.contains("\u21B3"));
        assertTrue("Row composes slot and action labels after pick",
                rowAfterPick.contains("\n\u21B3 "));
        assertFalse("Row reflects the picked action",
                rowBefore.equals(rowAfterPick));

        // Cancel-reopen: picking another action then cancelling returns
        // to the slots dialog without changing the stored action.
        clickListItem(slotsAfterPick, 0);
        View pickCancel = pollPickDialog(15_000);
        assertNotNull("Pick dialog shown again", pickCancel);
        clickButton(pickCancel, android.R.id.button2);
        awaitDetached(pickCancel);
        View slotsAfterCancel = pollByTitle(
                host.getString(R.string.translation_customize_long_press), 15_000);
        assertNotNull("Slots dialog reopened after cancel", slotsAfterCancel);
        pollActionEquals(slot0, target, 5_000);

        // Reset: resetAll + toast + reopen a fresh slots dialog.
        clickButton(slotsAfterCancel, android.R.id.button3);
        awaitDetached(slotsAfterCancel);
        View slotsAfterReset = pollByTitle(
                host.getString(R.string.translation_customize_long_press), 15_000);
        assertNotNull("Slots dialog reopened after reset", slotsAfterReset);
        assertTrue("Reset shows a new slots dialog instance",
                slotsAfterReset != slotsAfterCancel);
        pollActionEquals(slot0, defaultAction, 5_000);

        // Pick again with a different offset so the persisted value is
        // distinguishable from both the default and the first pick.
        clickListItem(slotsAfterReset, 0);
        View pickAgain = pollPickDialog(15_000);
        assertNotNull("Pick dialog shown after reset", pickAgain);
        int[] checkedAfterReset = {-1};
        instrumentation.runOnMainSync(() -> {
            ListView list = onlyList(pickAgain);
            checkedAfterReset[0] = list.getCheckedItemPosition();
        });
        assertEquals("Checked position reset to the default action",
                TranslationBottomBarShortcuts.allActions().indexOf(defaultAction),
                checkedAfterReset[0]);
        int target2Position = (checkedAfterReset[0] + 2)
                % TranslationBottomBarShortcuts.allActions().size();
        String target2 = TranslationBottomBarShortcuts.allActions().get(target2Position);
        assertFalse("Second pick differs from the current action",
                target2.equals(defaultAction));
        clickListItem(pickAgain, target2Position);
        awaitDetached(pickAgain);
        View slotsFinal = pollByTitle(
                host.getString(R.string.translation_customize_long_press), 15_000);
        assertNotNull("Slots dialog reopened after second pick", slotsFinal);
        pollActionEquals(slot0, target2, 5_000);

        clickButton(slotsFinal, android.R.id.button1);
        awaitDetached(slotsFinal);

        // The picked action is prefs-backed and survives recreation.
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                TranslationModeActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(() -> host.recreate());
            android.app.Activity restored =
                    instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
            assertNotNull("Host recreated", restored);
            assertTrue("Restored host type",
                    restored instanceof TranslationModeActivity);
            host = (TranslationModeActivity) restored;
        } finally {
            instrumentation.removeMonitor(monitor);
        }
        instrumentation.waitForIdleSync();
        pollLoaded();
        pollActionEquals(slot0, target2, 5_000);

        closeHost();
        assertTrue("Fixture JSON bytes unchanged (edits stay in memory)",
                Arrays.equals(fixtureBefore, Files.readAllBytes(fixtureFile.toPath())));
    }

    private void openHost(String theme) throws Exception {
        instrumentation.runOnMainSync(() -> ThemeRegistry.setCurrentId(context, theme));
        host = (TranslationModeActivity) instrumentation.startActivitySync(new Intent(context,
                TranslationModeActivity.class)
                .putExtra(TranslationModeActivity.EXTRA_JSON_FILE,
                        fixtureFile.getAbsolutePath())
                .putExtra(TranslationModeActivity.EXTRA_JSON_TITLE, "Fixture")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    private void closeHost() {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    private View openSlots() throws Exception {
        instrumentation.runOnMainSync(() -> {
            MaterialToolbar toolbar = host.findViewById(R.id.translation_toolbar);
            assertNotNull("Translation toolbar present", toolbar);
            assertTrue("Bottom-bar customize menu action handled",
                    toolbar.getMenu().performIdentifierAction(
                            R.id.action_bottom_bar_long_press, 0));
        });
        instrumentation.waitForIdleSync();
        View dialog = pollByTitle(
                host.getString(R.string.translation_customize_long_press), 30_000);
        assertNotNull("Bottom-bar customize dialog shown", dialog);
        return dialog;
    }

    private int pollLoaded() throws Exception {
        Pattern pattern = Pattern.compile("^0/(\\d+)$");
        long deadline = SystemClock.uptimeMillis() + 30_000;
        int[] found = {-1};
        String[] last = {null};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                found[0] = -1;
                CharSequence subtitle = null;
                if (host != null && host.getSupportActionBar() != null) {
                    subtitle = host.getSupportActionBar().getSubtitle();
                }
                last[0] = subtitle == null ? null : subtitle.toString().trim();
                if (last[0] != null) {
                    Matcher matcher = pattern.matcher(last[0]);
                    if (matcher.matches()) found[0] = Integer.parseInt(matcher.group(1));
                }
            });
            if (found[0] > 0) return found[0];
            Thread.sleep(200);
        }
        fail("Timed out waiting for loaded subtitle 0/N; last=" + last[0]);
        return -1;
    }

    private View pollByTitle(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (host == null || ownerActivity(root) != host || !root.isShown()
                        || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate != null && candidate.getText() != null
                        && title.contentEquals(candidate.getText())) return root;
            }
            Thread.sleep(200);
        }
        return null;
    }

    /**
     * The pick dialog title is the private slot label, so poll
     * secondary-style: any dialog owned by the host whose title is not
     * the customize title, with a list and a cancel button.
     */
    private View pollPickDialog(long timeoutMs) throws InterruptedException {
        String customizeTitle = host.getString(R.string.translation_customize_long_press);
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (host == null || ownerActivity(root) != host || !root.isShown()
                        || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate == null || candidate.getText() == null
                        || customizeTitle.contentEquals(candidate.getText())) continue;
                if (root.findViewById(android.R.id.button2) == null) continue;
                if (!all(root, ListView.class).isEmpty()) return root;
            }
            Thread.sleep(200);
        }
        return null;
    }

    private void clickListItem(View dialog, int position) throws Exception {
        instrumentation.runOnMainSync(() -> {
            ListView list = onlyList(dialog);
            assertTrue("List item click handled: " + position,
                    list.performItemClick(null, position, 0));
        });
        instrumentation.waitForIdleSync();
    }

    private void clickButton(View dialog, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Button present: " + id, button);
            assertTrue("Button click handled: " + id, button.performClick());
        });
        instrumentation.waitForIdleSync();
    }

    private void assertButton48(View dialog, int id) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] tall = {false};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                View button = dialog.findViewById(id);
                tall[0] = button != null && button.getHeight() >= dp(48);
            });
            if (tall[0]) return;
            Thread.sleep(100);
        }
        assertTrue("Action keeps a 48dp target: " + id, tall[0]);
    }

    private void awaitDetached(View root) throws Exception {
        if (!pollDetached(root, 10_000)) {
            assertFalse("Dialog dismissed", root.isAttachedToWindow());
        }
    }

    private boolean pollDetached(View root, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        boolean[] attached = {true};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> attached[0] = root.isAttachedToWindow());
            if (!attached[0]) return true;
            Thread.sleep(50);
        }
        instrumentation.runOnMainSync(() -> attached[0] = root.isAttachedToWindow());
        return !attached[0];
    }

    private void pollRowAppFont(View dialog, int position) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 5_000;
        String[] lastError = {null};
        while (SystemClock.uptimeMillis() < deadline) {
            boolean[] applied = {false};
            instrumentation.runOnMainSync(() -> {
                try {
                    ListView list = onlyList(dialog);
                    View row = rowView(list, position);
                    List<TextView> texts = all(row, TextView.class);
                    assertTrue("Row has text views", !texts.isEmpty());
                    for (TextView text : texts) {
                        assertAppFont(text, "bottom-bar row " + position);
                    }
                    applied[0] = true;
                    lastError[0] = null;
                } catch (AssertionError error) {
                    lastError[0] = error.getMessage();
                }
            });
            if (applied[0]) return;
            Thread.sleep(150);
        }
        fail("Timed out waiting for row app font; last=" + lastError[0]);
    }

    private String captureRowTextOnMain(View dialog, int position) throws Exception {
        String[] captured = {null};
        instrumentation.runOnMainSync(() -> captured[0] = captureRowText(dialog, position));
        instrumentation.waitForIdleSync();
        return captured[0];
    }

    private String captureRowText(View dialog, int position) {
        View row = rowView(onlyList(dialog), position);
        for (TextView candidate : all(row, TextView.class)) {
            CharSequence text = candidate.getText();
            if (text != null && !text.toString().trim().isEmpty()) return text.toString();
        }
        fail("Row " + position + " has no text");
        return null;
    }

    private String getActionOnMain(String slot) throws Exception {
        String[] captured = {null};
        instrumentation.runOnMainSync(() ->
                captured[0] = TranslationBottomBarShortcuts.getAction(host, slot));
        return captured[0];
    }

    private void pollActionEquals(String slot, String expected, long timeoutMs)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        String[] last = {null};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() ->
                    last[0] = TranslationBottomBarShortcuts.getAction(host, slot));
            if (expected.equals(last[0])) return;
            Thread.sleep(150);
        }
        fail("Timed out waiting for bottom-bar action " + expected + "; last=" + last[0]);
    }

    private void clearBottomBarPrefs() throws Exception {
        instrumentation.runOnMainSync(() -> assertTrue("Bottom-bar prefs cleared",
                bottomBarPrefs.edit().clear().commit()));
    }

    private void assertAppFont(TextView view, String role) {
        Typeface font = AppFont.typeface(view.getContext());
        assertNotNull("Custom app font loaded for " + role, font);
        Typeface actual = view.getTypeface();
        int style = actual == null ? Typeface.NORMAL : actual.getStyle();
        assertEquals("App font applied to " + role,
                Typeface.create(font, style), actual);
    }

    private ListView onlyList(View root) {
        List<ListView> lists = all(root, ListView.class);
        assertEquals("One list in dialog", 1, lists.size());
        return lists.get(0);
    }

    private View rowView(ListView list, int position) {
        View row = list.getChildAt(position - list.getFirstVisiblePosition());
        assertNotNull("Rendered row " + position, row);
        return row;
    }

    private void resetFixture() throws Exception {
        if (!fixtureDir.isDirectory()) Files.createDirectories(fixtureDir.toPath());
        Files.write(fixtureFile.toPath(), FIXTURE_JSON.getBytes(StandardCharsets.UTF_8));
    }

    private int dp(int value) {
        return Math.round(value * host.getResources().getDisplayMetrics().density);
    }

    private static android.app.Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof android.content.ContextWrapper wrapper) {
            if (owner instanceof android.app.Activity activity) return activity;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof android.app.Activity activity ? activity : null;
    }

    private static <T extends View> List<T> all(View root, Class<T> type) {
        List<T> result = new ArrayList<>();
        if (type.isInstance(root)) result.add(type.cast(root));
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                result.addAll(all(group.getChildAt(i), type));
            }
        }
        return result;
    }

    private static void deleteTree(File directory) {
        if (directory == null || !directory.exists()) return;
        File[] children = directory.listFiles();
        if (children != null) {
            for (File child : children) deleteTree(child);
        }
        directory.delete();
    }

    private String shellRead(String command) throws Exception {
        try (ParcelFileDescriptor descriptor = instrumentation.getUiAutomation()
                .executeShellCommand(command);
             InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            byte[] buffer = new byte[4096];
            int read;
            StringBuilder out = new StringBuilder();
            while ((read = input.read(buffer)) != -1) out.append(new String(buffer, 0, read, StandardCharsets.UTF_8));
            return out.toString().trim();
        }
    }

    private static void restore(SharedPreferences preferences, Map<String, ?> snapshot) {
        SharedPreferences.Editor edit = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Boolean flag) edit.putBoolean(entry.getKey(), flag);
            else if (value instanceof Integer number) edit.putInt(entry.getKey(), number);
            else if (value instanceof Long number) edit.putLong(entry.getKey(), number);
            else if (value instanceof Float number) edit.putFloat(entry.getKey(), number);
            else if (value instanceof String text) edit.putString(entry.getKey(), text);
            else if (value instanceof java.util.Set<?> set) {
                java.util.Set<String> strings = new java.util.HashSet<>();
                for (Object item : set) strings.add(String.valueOf(item));
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        assertTrue("Preferences restored", edit.commit());
    }
}
