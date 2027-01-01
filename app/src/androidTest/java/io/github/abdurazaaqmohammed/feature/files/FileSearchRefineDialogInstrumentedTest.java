package io.github.abdurazaaqmohammed.feature.files;
import io.github.abdurazaaqmohammed.ui.files.FileSearchController;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/**
 * Search-within-results refine dialog (Wave F #221): shared builder context,
 * exposed mode selector, outlined query field, 48dp checkboxes/actions, app
 * font and bounded scroll across light/dark/black; keep-open validation for
 * an empty query and an invalid size; mode switching (content/name/size);
 * name refinement narrowing the results rows; Reset restoring the full set;
 * and content refinement surfacing matching snippets. Fixture files are
 * read-only inputs here and their bytes must not change.
 *
 * <p>Restoration of refined state across recreation remains open: the
 * results dialog is rebuilt from {@code lastSearchResults} and the refined
 * base is a local list, so a recreated results dialog does not claim the
 * refined scope/snippets. These focused cases do not claim that either.
 */
@SdkSuppress(minSdkVersion = 29)
public class FileSearchRefineDialogInstrumentedTest {

    private static final String ALPHA_TEXT = "hello world\n";
    private static final String BETA_TEXT = "other content\n";
    private static final String GAMMA_TEXT = "hello again\n";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private MainActivity host;
    private File fixtureDir;
    private File alphaFile;
    private File betaFile;
    private File gammaFile;
    private File fontFile;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        // Not cacheDir: MainActivity.onDestroy wipes every cacheDir child.
        fixtureDir = new File(context.getFilesDir(), "search-refine-fixture");
        alphaFile = new File(fixtureDir, "alpha.txt");
        betaFile = new File(fixtureDir, "beta.txt");
        gammaFile = new File(fixtureDir, "gamma.log");
        fontFile = new File(context.getFilesDir(), "search-refine-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        // MainActivity redirects to the All-files-access settings page
        // without this grant, detaching any dialog shown from it.
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();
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
        if (fixtureDir != null) deleteTree(fixtureDir);
        if (fontFile != null) fontFile.delete();
    }

    @Test public void refineChromeModeSwitchAndNameRefineAcrossThemes() throws Exception {
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            resetFixture();
            byte[][] before = readFixtureBytes();
            openHost(theme);
            View results = showResults();
            instrumentation.runOnMainSync(() -> {
                assertEquals("Requested theme applied", theme,
                        ThemeRegistry.appliedBaseId(host));
                assertAppFont(textByValue(results, "search results (3)"), "results title");
            });

            View refine = openRefine(results, 3);
            pollCheckboxHeights(refine);
            instrumentation.runOnMainSync(() -> {
                assertFalse("Refine body is scrollable",
                        all(refine, NestedScrollView.class).isEmpty());
                TextInputLayout modeBox = fieldByHint(refine, R.string.search_type);
                assertTrue("Mode uses exposed select",
                        modeBox.getEditText() instanceof MaterialAutoCompleteTextView);
                assertEquals("Content mode selected by default",
                        host.getString(R.string.refine_mode_content),
                        modeBox.getEditText().getText().toString());
                assertAppFont(modeBox.getEditText(), "mode selector");
                TextInputLayout queryBox = fieldByHint(refine, R.string.refine_query_content);
                assertEquals("Query field outlined", TextInputLayout.BOX_BACKGROUND_OUTLINE,
                        queryBox.getBoxBackgroundMode());
                assertAppFont(queryBox.getEditText(), "query input");
                MaterialCheckBox regex = checkByText(refine, R.string.regex);
                MaterialCheckBox matchCase = checkByText(refine, R.string.match_case);
                assertFalse("Regex unchecked by default", regex.isChecked());
                assertFalse("Match-case unchecked by default", matchCase.isChecked());
                for (MaterialCheckBox check : new MaterialCheckBox[]{regex, matchCase}) {
                    assertAppFont(check, "checkbox " + check.getText());
                    assertTrue("Checkbox keeps 48dp target", check.getHeight() >= dp(48));
                }
                TextView sizeHelp = textByValue(refine, host.getString(R.string.refine_size_help));
                assertEquals("Size help hidden for content mode", View.GONE,
                        sizeHelp.getVisibility());
                assertAppFont(refine.findViewById(androidx.appcompat.R.id.alertTitle),
                        "refine title");
            });
            assertButton48(refine, android.R.id.button1);
            assertButton48(refine, android.R.id.button2);
            assertButton48(refine, android.R.id.button3);
            assertFixtureUnchanged(before);

            clickButton(refine, android.R.id.button1);
            instrumentation.runOnMainSync(() -> {
                assertEquals("Empty query keeps refine open with field error",
                        host.getString(R.string.refine_empty_query),
                        String.valueOf(fieldByHint(refine, R.string.refine_query_content)
                                .getError()));
                assertTrue("Refine still shown after empty query", refine.isShown());
            });

            instrumentation.runOnMainSync(() -> {
                selectMode(refine, 2);
                TextView sizeHelp = textByValue(refine, host.getString(R.string.refine_size_help));
                assertEquals("Size help shown for size mode", View.VISIBLE,
                        sizeHelp.getVisibility());
                assertAppFont(sizeHelp, "size help");
                assertEquals("Regex hidden for size mode", View.GONE,
                        checkByText(refine, R.string.regex).getVisibility());
                assertEquals("Match-case hidden for size mode", View.GONE,
                        checkByText(refine, R.string.match_case).getVisibility());
                assertEquals("Size query hint", host.getString(R.string.refine_query_size),
                        String.valueOf(fieldByHint(refine, R.string.refine_query_size).getHint()));

                selectMode(refine, 1);
                assertEquals("Regex restored for name mode", View.VISIBLE,
                        checkByText(refine, R.string.regex).getVisibility());
                assertEquals("Match-case restored for name mode", View.VISIBLE,
                        checkByText(refine, R.string.match_case).getVisibility());
                assertEquals("Name query hint", host.getString(R.string.refine_query_name),
                        String.valueOf(fieldByHint(refine, R.string.refine_query_name).getHint()));

                selectMode(refine, 0);
                assertEquals("Content query hint restored",
                        host.getString(R.string.refine_query_content),
                        String.valueOf(fieldByHint(refine, R.string.refine_query_content)
                                .getHint()));
            });

            instrumentation.runOnMainSync(() -> {
                selectMode(refine, 2);
                fieldByHint(refine, R.string.refine_query_size).getEditText().setText("banana");
            });
            clickButton(refine, android.R.id.button1);
            instrumentation.runOnMainSync(() -> {
                assertEquals("Invalid size keeps refine open with field error",
                        host.getString(R.string.refine_invalid_size),
                        String.valueOf(fieldByHint(refine, R.string.refine_query_size)
                                .getError()));
                assertTrue("Refine still shown after invalid size", refine.isShown());
            });

            instrumentation.runOnMainSync(() -> {
                selectMode(refine, 1);
                fieldByHint(refine, R.string.refine_query_name).getEditText().setText("alpha");
            });
            clickButton(refine, android.R.id.button1);
            awaitDetached(refine);
            View narrowed = pollByText("search results (1)", 30_000);
            assertNotNull("Results narrowed to one row", narrowed);
            pollFirstRowTitle(narrowed, "alpha.txt", 10_000);
            instrumentation.runOnMainSync(() -> {
                TextView rowTitle = firstRowTitleText(narrowed);
                assertEquals("First refined row", "alpha.txt",
                        String.valueOf(rowTitle.getText()));
                assertAppFont(rowTitle, "first refined row title");
            });
            assertFixtureUnchanged(before);

            View refineAgain = openRefine(narrowed, 1);
            clickButton(refineAgain, android.R.id.button3);
            awaitDetached(refineAgain);
            View restored = pollByText("search results (3)", 30_000);
            assertNotNull("Reset restores the full result set", restored);
            assertFixtureUnchanged(before);

            closeResultsQuietly(restored);
            closeHost();
        }
    }

    @Test public void contentRefineNarrowsWithSnippets() throws Exception {
        resetFixture();
        byte[][] before = readFixtureBytes();
        openHost(BuiltInThemes.DARK_ID);
        View results = showResults();
        View refine = openRefine(results, 3);
        instrumentation.runOnMainSync(() -> fieldByHint(refine, R.string.refine_query_content)
                .getEditText().setText("hello"));
        clickButton(refine, android.R.id.button1);
        View narrowed = pollByText("search results (2)", 30_000);
        assertNotNull("Content refine narrows to the two matching files", narrowed);
        assertSubtitleContainsHello(narrowed);
        assertFixtureUnchanged(before);
        closeHost();
    }

    private void openHost(String theme) throws Exception {
        instrumentation.runOnMainSync(() -> ThemeRegistry.setCurrentId(context, theme));
        host = (MainActivity) instrumentation.startActivitySync(new Intent(context,
                MainActivity.class).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    private void closeHost() {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    private View showResults() throws Exception {
        instrumentation.runOnMainSync(() -> {
            FileSearchController controller = new FileSearchController(host);
            controller.resultsDialogs.showSearchResultsDialog(fixtureDir,
                    List.of(alphaFile, betaFile, gammaFile), true);
        });
        View results = pollByText("search results (3)", 30_000);
        assertNotNull("Search results dialog shown", results);
        return results;
    }

    private View openRefine(View results, int expectedCount) throws Exception {
        instrumentation.runOnMainSync(() -> {
            // UiButtons.createIcon stores this label as the content description.
            String description = host.getString(R.string.search_within_results);
            MaterialButton refineButton = null;
            for (MaterialButton button : all(results, MaterialButton.class)) {
                if (description.contentEquals(button.getContentDescription())) {
                    refineButton = button;
                    break;
                }
            }
            assertNotNull("Refine button found by content description", refineButton);
            assertTrue("Refine button click handled", refineButton.performClick());
        });
        View refine = pollByTitle(
                host.getString(R.string.refine_scope_count, expectedCount), 30_000);
        assertNotNull("Refine dialog shown for scope " + expectedCount, refine);
        return refine;
    }

    private void closeResultsQuietly(View results) {
        boolean[] clicked = {false};
        instrumentation.runOnMainSync(() -> {
            String close = host.getString(R.string.close);
            for (MaterialButton button : all(results, MaterialButton.class)) {
                if (close.contentEquals(button.getText())) {
                    clicked[0] = button.performClick();
                    break;
                }
            }
        });
        if (!clicked[0]) return;
        try {
            awaitDetached(results);
        } catch (AssertionError | Exception ignored) {
            // closeHost() still finishes the host underneath any dismissed dialog.
        }
    }

    private void selectMode(View refine, int position) {
        MaterialAutoCompleteTextView input = (MaterialAutoCompleteTextView)
                fieldByHint(refine, R.string.search_type).getEditText();
        assertNotNull("Mode selection callback installed", input.getOnItemClickListener());
        // Dispatch the installed callback directly; popup rendering is covered
        // by shared exposed-select tests and is outside this dialog flow.
        input.setText(String.valueOf(input.getAdapter().getItem(position)), false);
        input.getOnItemClickListener().onItemClick(null, null, position,
                input.getAdapter().getItemId(position));
    }

    private View pollByText(String text, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                for (TextView candidate : all(root, TextView.class)) {
                    if (text.contentEquals(candidate.getText())) return root;
                }
            }
            Thread.sleep(200);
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
                if (candidate != null && title.contentEquals(candidate.getText())) return root;
            }
            Thread.sleep(200);
        }
        return null;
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
        boolean[] ready = {false};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                TextView button = dialog.findViewById(id);
                ready[0] = button != null && button.getHeight() >= dp(48)
                        && isAppFont(button);
            });
            if (ready[0]) return;
            Thread.sleep(100);
        }
        assertTrue("Action keeps a 48dp target with app font: " + id, ready[0]);
    }

    private void pollCheckboxHeights(View refine) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] tall = {false};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> tall[0] =
                    checkByText(refine, R.string.regex).getHeight() >= dp(48)
                            && checkByText(refine, R.string.match_case).getHeight() >= dp(48));
            if (tall[0]) return;
            Thread.sleep(100);
        }
        assertTrue("Checkboxes keep 48dp targets", tall[0]);
    }

    private void awaitDetached(View root) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] attached = {true};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> attached[0] = root.isAttachedToWindow());
            if (!attached[0]) return;
            Thread.sleep(50);
        }
        assertFalse("Dialog dismissed", attached[0]);
    }

    private void pollFirstRowTitle(View results, String expected, long timeoutMs)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        String[] actual = {null};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> {
                try {
                    actual[0] = String.valueOf(firstRowTitleText(results).getText());
                } catch (AssertionError notLaidOutYet) {
                    actual[0] = null;
                }
            });
            if (expected.equals(actual[0])) return;
            Thread.sleep(100);
        }
        assertEquals("First refined row title", expected, actual[0]);
    }

    private void assertSubtitleContainsHello(View results) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean found = false;
        List<String> collected = new ArrayList<>();
        while (SystemClock.uptimeMillis() < deadline && !found) {
            instrumentation.runOnMainSync(() -> {
                collected.clear();
                collected.addAll(rowSubtitles(results, 2));
            });
            for (String subtitle : collected) {
                if (subtitle != null && subtitle.contains("hello")) found = true;
            }
            if (!found) Thread.sleep(250);
        }
        assertTrue("A visible refined row shows a matching snippet: " + collected, found);
    }

    private List<String> rowSubtitles(View results, int maxRows) {
        RecyclerView list = all(results, RecyclerView.class).get(0);
        List<String> subtitles = new ArrayList<>();
        int rows = Math.min(maxRows, list.getChildCount());
        for (int i = 0; i < rows; i++) {
            List<TextView> texts = all(list.getChildAt(i), TextView.class);
            if (texts.size() >= 2) subtitles.add(String.valueOf(texts.get(1).getText()));
        }
        return subtitles;
    }

    private TextView firstRowTitleText(View results) {
        RecyclerView list = all(results, RecyclerView.class).get(0);
        View item = list.getChildCount() > 0 ? list.getChildAt(0) : null;
        if (item == null) {
            RecyclerView.ViewHolder holder = list.findViewHolderForAdapterPosition(0);
            if (holder != null) item = holder.itemView;
        }
        assertNotNull("First refined row present", item);
        List<TextView> texts = all(item, TextView.class);
        assertFalse("First refined row has text views", texts.isEmpty());
        return texts.get(0);
    }

    private TextInputLayout fieldByHint(View root, int hintRes) {
        String hint = host.getString(hintRes);
        for (TextInputLayout field : all(root, TextInputLayout.class)) {
            if (field.getHint() != null && hint.contentEquals(field.getHint())) return field;
        }
        throw new AssertionError("Field missing: " + hint);
    }

    private MaterialCheckBox checkByText(View root, int labelRes) {
        String label = host.getString(labelRes);
        for (MaterialCheckBox check : all(root, MaterialCheckBox.class)) {
            if (label.contentEquals(check.getText())) return check;
        }
        throw new AssertionError("Checkbox missing: " + label);
    }

    private TextView textByValue(View root, String text) {
        for (TextView view : all(root, TextView.class)) {
            if (text.contentEquals(view.getText())) return view;
        }
        throw new AssertionError("Text missing: " + text);
    }

    private boolean isAppFont(TextView view) {
        Typeface font = AppFont.typeface(view.getContext());
        if (font == null) return false;
        Typeface actual = view.getTypeface();
        int style = actual == null ? Typeface.NORMAL : actual.getStyle();
        return Typeface.create(font, style).equals(actual);
    }

    private void assertAppFont(TextView view, String role) {
        assertNotNull("View present for " + role, view);
        Typeface font = AppFont.typeface(view.getContext());
        assertNotNull("Custom app font loaded for " + role, font);
        Typeface actual = view.getTypeface();
        int style = actual == null ? Typeface.NORMAL : actual.getStyle();
        assertEquals("App font applied to " + role,
                Typeface.create(font, style), actual);
    }

    private void resetFixture() throws Exception {
        if (!fixtureDir.isDirectory()) Files.createDirectories(fixtureDir.toPath());
        Files.write(alphaFile.toPath(), ALPHA_TEXT.getBytes(StandardCharsets.UTF_8));
        Files.write(betaFile.toPath(), BETA_TEXT.getBytes(StandardCharsets.UTF_8));
        Files.write(gammaFile.toPath(), GAMMA_TEXT.getBytes(StandardCharsets.UTF_8));
    }

    private byte[][] readFixtureBytes() throws Exception {
        return new byte[][]{
                Files.readAllBytes(alphaFile.toPath()),
                Files.readAllBytes(betaFile.toPath()),
                Files.readAllBytes(gammaFile.toPath())};
    }

    private void assertFixtureUnchanged(byte[][] before) throws Exception {
        byte[][] now = readFixtureBytes();
        assertArrayEquals("alpha fixture unchanged", before[0], now[0]);
        assertArrayEquals("beta fixture unchanged", before[1], now[1]);
        assertArrayEquals("gamma fixture unchanged", before[2], now[2]);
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
            while ((read = input.read(buffer)) != -1) {
                out.append(new String(buffer, 0, read, StandardCharsets.UTF_8));
            }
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
                java.util.Set<String> strings = new HashSet<>();
                for (Object item : set) strings.add(String.valueOf(item));
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        assertTrue("Preferences restored", edit.commit());
    }
}
