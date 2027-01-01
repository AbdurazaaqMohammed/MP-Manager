package io.github.abdurazaaqmohammed.ui.files;
import io.github.abdurazaaqmohammed.ui.files.SortFilterController;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleCallback;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.files.MainFilesArrayAdapter;
import io.github.abdurazaaqmohammed.ui.main.SortDirectionToggle;

/** Real sort/hidden-file dialogs and preference results on the cache directory; no file operations. */
@SdkSuppress(minSdkVersion = 30)
public class SortDialogThemeInstrumentedTest {
    private static final int[] SORT_LABELS = {R.string.name, R.string.size, R.string.sort_date, R.string.type};
    private static final int[] SORT_OPTION_IDS = {
            R.id.sortOptionName, R.id.sortOptionSize, R.id.sortOptionDate, R.id.sortOptionType};
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainActivity activity;
    private View dialogRoot;
    private String hostPath;
    private Map<String, ?> defaultsBefore;
    private Map<String, ?> packsBefore;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package", context.getPackageName().endsWith(".editorregression"));
        defaultsBefore = new HashMap<>(defaults().getAll());
        packsBefore = new HashMap<>(packPrefs().getAll());
        hostPath = context.getCacheDir().getAbsolutePath();
        try (ParcelFileDescriptor.AutoCloseInputStream stream = new ParcelFileDescriptor.AutoCloseInputStream(
                instrumentation.getUiAutomation().executeShellCommand("appops set "
                        + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow"))) {
            byte[] buffer = new byte[256];
            while (stream.read(buffer) != -1) { /* finish permission command */ }
        }
        // Read an installed font so toggle clicks also exercise the app's custom-font path.
        List<File> fonts = AppFont.systemFonts();
        assertFalse("Device supplies an app-font fixture", fonts.isEmpty());
        File serif = new File("/system/fonts/NotoSerif-Regular.ttf");
        String fontPath = (serif.isFile() ? serif : fonts.get(0)).getAbsolutePath();
        instrumentation.runOnMainSync(() -> {
            ThemePacks.deactivate(context);
            assertTrue(defaults().edit().remove(ThemeRegistry.ACCENT_PREF_KEY)
                    .remove(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY).putString(AppFont.PREF_KEY, fontPath)
                    .putString("working_mode", "non_root").putString("su_command", "")
                    .putString("home1", hostPath).putString("home2", hostPath).commit());
            AppFont.invalidate();
            BottomBarButtonCatalog.markLegacyResetPromptHandled(context);
        });
    }

    @After public void tearDown() throws Exception {
        try {
            closeHost();
        } finally {
            if (defaultsBefore != null) {
                restore(defaults(), defaultsBefore);
                restore(packPrefs(), packsBefore);
                ThemePacks.invalidateCachedSnapshot();
                instrumentation.runOnMainSync(() -> {
                    AppFont.invalidate();
                    ThemeRegistry.reload(context);
                });
            }
        }
    }

    @Test public void displayedIndicesSaveFolderOverridesAndGlobalApplyRemovesOnlyCurrentOverride() throws Exception {
        seed(false);
        String otherPath = hostPath + "/sort_dialog_other"; // Preference identity only; never created.
        assertTrue(defaults().edit().putInt("sort_by_" + otherPath, 3)
                .putBoolean("sort_reverse_" + otherPath, true).commit());
        openHost(BuiltInThemes.LIGHT_ID);
        int previousIndex = 1;
        boolean previousReverse = true;
        for (int index = 0; index < SORT_LABELS.length; index++) {
            // Both panes already browse the cache host; exercise each as the active pane.
            int pane = index % 2 + 1;
            instrumentation.runOnMainSync(() -> activity.paneStateOps.setCurrentPane(pane));
            show(previousIndex, previousReverse, index > 0);
            Map<String, Object> before = sortPreferences();
            choose(index);
            setFolderOnly(true);
            boolean reverse = index % 2 == 0;
            setReverse(reverse);
            assertEquals("Editing controls stages the draft", before, sortPreferences());
            apply();
            assertEquals(index, defaults().getInt("sort_by_" + hostPath, -1));
            assertEquals(reverse, defaults().getBoolean("sort_reverse_" + hostPath, !reverse));
            assertEquals("Folder apply preserves global index", 1, defaults().getInt("sort_by", -1));
            assertTrue("Folder apply preserves global direction", defaults().getBoolean("sort_reverse", false));
            previousIndex = index;
            previousReverse = reverse;
        }

        show(3, false, true);
        choose(0);
        setReverse(false);
        setFolderOnly(false);
        apply();
        assertFalse(defaults().contains("sort_by_" + hostPath));
        assertFalse(defaults().contains("sort_reverse_" + hostPath));
        assertEquals(0, defaults().getInt("sort_by", -1));
        assertFalse(defaults().getBoolean("sort_reverse", true));
        assertEquals("Other folder override survives global apply", 3,
                defaults().getInt("sort_by_" + otherPath, -1));
        assertTrue(defaults().getBoolean("sort_reverse_" + otherPath, false));
        show(0, false, false);
        cancel(false);
    }

    @Test public void cancelAndBackDiscardDraftsWithoutSavingOrReloading() throws Exception {
        openHost(BuiltInThemes.LIGHT_ID);
        for (boolean folderOverride : new boolean[]{false, true}) {
            seed(folderOverride);
            for (boolean back : new boolean[]{false, true}) {
                int index = folderOverride ? 2 : 1;
                boolean reverse = !folderOverride;
                show(index, reverse, folderOverride);
                RecyclerView.Adapter<?> beforeAdapter = currentAdapter();
                Map<String, Object> before = sortPreferences();
                choose(3);
                setFolderOnly(!folderOverride);
                setReverse(!reverse);
                cancel(back);
                assertEquals("Cancellation leaves all sort preferences intact", before, sortPreferences());
                assertSame("Cancellation does not reload the pane", beforeAdapter, currentAdapter());
                show(index, reverse, folderOverride);
                cancel(false);
            }
        }
    }

    @Test public void displayedControlsAndClickedDirectionKeepContrastAndFontAcrossBuiltInThemes() throws Exception {
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID, BuiltInThemes.BLACK_ID}) {
            seed(false);
            openHost(theme);
            show(1, true, false);
            instrumentation.runOnMainSync(this::assertDirectionTypography);
            // Real switch clicks run SortDirectionToggle's own checked listener first.
            setReverse(false);
            instrumentation.runOnMainSync(this::assertDirectionTypography);
            setReverse(true);
            choose(2);
            setFolderOnly(true);
            captureAndCheck(theme);
            cancel(false);
            closeHost();
        }
    }

    @Test public void hiddenFileRowsUseThemeAndUnhideImmediatelyBeforeDoneReloads() throws Exception {
        String firstPath = hostPath + "/hidden item one";
        String secondPath = hostPath + "/a longer hidden item path for row wrapping";
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID, BuiltInThemes.BLACK_ID}) {
            seed(false);
            assertTrue(defaults().edit().putStringSet("manually_hidden_files",
                    new HashSet<>(java.util.Arrays.asList(firstPath, secondPath))).commit());
            openHost(theme);

            showHiddenFiles();
            assertHiddenRows(Set.of(firstPath, secondPath));
            String clickedPath = clickFirstHiddenRow();
            await(() -> hiddenList().getCount() == 1
                            && !defaults().getStringSet("manually_hidden_files", new HashSet<>()).contains(clickedPath),
                    "Unhide takes effect immediately and removes the row");
            assertEquals("Immediate unhide remains persisted after Back", 1,
                    defaults().getStringSet("manually_hidden_files", new HashSet<>()).size());
            cancel(true);

            showHiddenFiles();
            String remainingPath = clickedPath.equals(firstPath) ? secondPath : firstPath;
            assertHiddenRows(Set.of(remainingPath));
            RecyclerView.Adapter<?> beforeDone = currentAdapter();
            View closing = dialogRoot;
            click(dialogRoot.findViewById(android.R.id.button1));
            await(() -> !closing.isAttachedToWindow() && activity.getCurrentPane().getAdapter() != beforeDone,
                    "Done dismisses the editor and reloads the current folder");
            assertEquals(Set.of(remainingPath), defaults().getStringSet("manually_hidden_files", new HashSet<>()));
            closeHost();
        }
    }

    private void seed(boolean folderOverride) {
        SharedPreferences.Editor editor = defaults().edit().putInt("sort_by", 1).putBoolean("sort_reverse", true)
                .remove("sort_by_" + hostPath).remove("sort_reverse_" + hostPath);
        if (folderOverride) editor.putInt("sort_by_" + hostPath, 2).putBoolean("sort_reverse_" + hostPath, false);
        assertTrue(editor.commit());
    }

    private void openHost(String theme) throws Exception {
        instrumentation.runOnMainSync(() -> ThemeRegistry.setCurrentId(context, theme));
        activity = (MainActivity) instrumentation.startActivitySync(new Intent(context, MainActivity.class)
                .putExtra("locatePath", hostPath).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        await(() -> {
            for (int id : new int[]{R.id.listViewPane1, R.id.listViewPane2}) {
                RecyclerView pane = activity.findViewById(id);
                if (pane == null || !(pane.getAdapter() instanceof MainFilesArrayAdapter adapter) || adapter.isInZip)
                    return false;
            }
            return activity.pane1Folder != null && activity.pane2Folder != null
                    && hostPath.equals(activity.pane1Folder.getPath()) && hostPath.equals(activity.pane2Folder.getPath());
        }, "Cache host listings are ready");
        settle();
    }

    private void show(int selected, boolean reverse, boolean folderOnly) throws Exception {
        instrumentation.runOnMainSync(() -> {
            assertTrue("Previous sort dialog is closed", dialogRoot == null || !dialogRoot.isAttachedToWindow());
            activity.showSortDialog();
        });
        await(() -> (dialogRoot = findDialog()) != null, "Sort dialog appears");
        settle();
        instrumentation.runOnMainSync(() -> {
            ViewGroup group = criteriaGroup();
            List<MaterialButton> options = all(group, MaterialButton.class);
            assertEquals("All four sort choices are displayed", SORT_LABELS.length, options.size());
            for (int i = 0; i < SORT_LABELS.length; i++) {
                MaterialButton option = options.get(i);
                assertEquals("Sort choice keeps expected option ID", SORT_OPTION_IDS[i], option.getId());
                assertEquals(context.getString(SORT_LABELS[i]), option.getText().toString());
                assertEquals(i == selected, option.isChecked());
            }
            assertEquals(folderOnly, folderOnly().isChecked());
            assertEquals(reverse, direction().isDescending());
            assertEquals("Descending segment reflects descending state", reverse, directionSegment(true).isChecked());
            assertEquals("Ascending segment reflects ascending state", !reverse, directionSegment(false).isChecked());
            assertFalse("Dialog content can scroll in constrained windows", all(dialogRoot, ScrollView.class).isEmpty());
        });
    }

    private void showHiddenFiles() throws Exception {
        Field controllerField = MainActivity.class.getDeclaredField("sortFilter");
        controllerField.setAccessible(true);
        SortFilterController controller = (SortFilterController) controllerField.get(activity);
        instrumentation.runOnMainSync(controller::showEditHiddenFilesDialog);
        await(() -> (dialogRoot = findHiddenDialog()) != null, "Hidden-files dialog appears");
        settle();
    }

    private void assertHiddenRows(Set<String> expectedPaths) {
        ListView list = hiddenList();
        assertEquals(expectedPaths.size(), list.getCount());
        int surface = MaterialColors.getColor(dialogRoot, com.google.android.material.R.attr.colorSurface);
        Set<String> displayedPaths = new HashSet<>();
        for (int i = 0; i < list.getChildCount(); i++) {
            View child = list.getChildAt(i);
            assertTrue("Hidden paths use readable Material text rows", child instanceof TextView);
            TextView row = (TextView) child;
            displayedPaths.add(row.getText().toString());
            assertEquals(MaterialColors.getColor(row, com.google.android.material.R.attr.colorOnSurface),
                    row.getCurrentTextColor());
            assertTrue("Hidden path text contrasts with the themed surface",
                    ColorUtils.calculateContrast(row.getCurrentTextColor(), surface) >= 4.5);
            assertTrue("Hidden path rows retain the custom app font", AppFont.typeface(row.getContext()).equals(row.getTypeface()));
            assertTrue("Hidden path rows have at least a 48dp touch target", row.getHeight() >= dp(48));
            assertFullyVisible(row);
        }
        assertEquals(expectedPaths, displayedPaths);
    }

    private String clickFirstHiddenRow() throws Exception {
        AtomicReference<String> clickedPath = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            ListView list = hiddenList();
            clickedPath.set(String.valueOf(list.getAdapter().getItem(0)));
            list.performItemClick(list.getChildAt(0), 0, list.getAdapter().getItemId(0));
        });
        settle();
        return clickedPath.get();
    }

    private ListView hiddenList() {
        return all(dialogRoot, ListView.class).get(0);
    }

    private void choose(int index) throws Exception {
        click(criteriaGroup().findViewById(SORT_OPTION_IDS[index]));
        instrumentation.runOnMainSync(() -> {
            ViewGroup group = criteriaGroup();
            for (int i = 0; i < SORT_OPTION_IDS.length; i++) {
                MaterialButton option = group.findViewById(SORT_OPTION_IDS[i]);
                assertEquals(i == index, option.isChecked());
            }
        });
    }

    private void setFolderOnly(boolean checked) throws Exception {
        if (folderOnly().isChecked() != checked) click(folderOnly());
        assertEquals(checked, folderOnly().isChecked());
    }

    private void setReverse(boolean reverse) throws Exception {
        if (direction().isDescending() != reverse) click(directionSegment(reverse));
        assertEquals(reverse, direction().isDescending());
        assertTrue(directionSegment(reverse).isChecked());
    }

    private void click(View target) throws Exception {
        instrumentation.runOnMainSync(() -> target.requestRectangleOnScreen(
                new Rect(0, 0, target.getWidth(), target.getHeight()), true));
        settle();
        instrumentation.runOnMainSync(() -> {
            assertFullyVisible(target);
            assertTrue("Displayed control is enabled", target.isEnabled());
            // CompoundButton can report false while still toggling; assert its resulting state in the caller.
            target.performClick();
        });
        settle();
    }

    private void apply() throws Exception {
        RecyclerView.Adapter<?> before = currentAdapter();
        View closing = dialogRoot;
        click(dialogRoot.findViewById(android.R.id.button1));
        await(() -> !closing.isAttachedToWindow() && activity.getCurrentPane().getAdapter() != before,
                "Apply dismisses and reloads the current pane");
        settle();
    }

    private void cancel(boolean back) throws Exception {
        View closing = dialogRoot;
        if (back) instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
        else click(dialogRoot.findViewById(android.R.id.button2));
        await(() -> !closing.isAttachedToWindow(), "Cancel/Back dismisses the dialog");
        settle();
    }

    private void assertDirectionTypography() {
        SortDirectionToggle toggle = direction();
        for (boolean isDesc : new boolean[]{true, false}) {
            MaterialButton button = directionSegment(isDesc);
            assertNotNull(button);
            boolean selected = isDesc == toggle.isDescending();
            assertEquals("Selected direction keeps bold emphasis", selected ? Typeface.BOLD : Typeface.NORMAL,
                    button.getTypeface().getStyle());
            assertEquals("Both direction labels remain readable", 1f, button.getAlpha(), 0f);
            assertNotNull("Custom app font is active", AppFont.typeface(button.getContext()));
            assertEquals("Direction clicks retain the app font", Typeface.create(
                    AppFont.typeface(button.getContext()), button.getTypeface().getStyle()), button.getTypeface());
        }
    }

    private void captureAndCheck(String theme) throws Exception {
        instrumentation.runOnMainSync(() -> all(dialogRoot, ScrollView.class).get(0).fullScroll(View.FOCUS_UP));
        settle();
        float scale = android.provider.Settings.Global.getFloat(context.getContentResolver(),
                android.provider.Settings.Global.WINDOW_ANIMATION_SCALE, 1f);
        SystemClock.sleep(Math.min(2000, Math.max(0, Math.round(400 * scale))));
        Bitmap image = instrumentation.getUiAutomation().takeScreenshot();
        assertNotNull(image);
        try {
            File directory = new File(context.getExternalFilesDir(null), "sort_dialog");
            assertTrue(directory.isDirectory() || directory.mkdirs());
            try (FileOutputStream output = new FileOutputStream(new File(directory, theme + ".png"))) {
                assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, output));
            }
            instrumentation.runOnMainSync(() -> {
                Rect scrollBounds = bounds(all(dialogRoot, ScrollView.class).get(0));
                int surface = image.getPixel(scrollBounds.left + 1, scrollBounds.centerY());
                double luminance = ColorUtils.calculateLuminance(surface);
                assertTrue("Rendered dialog surface follows " + theme, BuiltInThemes.LIGHT_ID.equals(theme)
                        ? luminance > 0.5 : luminance < 0.2);
                List<MaterialButton> options = all(criteriaGroup(), MaterialButton.class);
                List<TextView> labels = new ArrayList<>(options);
                labels.add(folderOnly());
                MaterialButton descSegment = directionSegment(true);
                MaterialButton ascSegment = directionSegment(false);
                labels.add(descSegment);
                labels.add(ascSegment);
                for (TextView label : labels) {
                    assertFullyVisible(label);
                    assertNoEllipsis(label);
                    int color = label.getCurrentTextColor();
                    assertTrue("Labels use themed on-surface roles", color == MaterialColors.getColor(label,
                            com.google.android.material.R.attr.colorOnSurface) || color == MaterialColors.getColor(label,
                            com.google.android.material.R.attr.colorOnSurfaceVariant));
                    assertTrue("Label contrast in " + theme, ColorUtils.calculateContrast(color, surface) >= 4.5);
                }
                for (MaterialButton option : options) {
                    assertTrue("Sort option buttons have 48dp targets", option.getHeight() >= dp(48));
                    assertControlContrast(image, bounds(option), surface, theme);
                }
                MaterialCheckBox checkBox = folderOnly();
                assertTrue("Scope checkbox has a 48dp target", checkBox.getHeight() >= dp(48));
                Drawable glyph = checkBox.getButtonDrawable();
                assertNotNull(glyph);
                Rect rect = bounds(checkBox);
                int width = glyph.getIntrinsicWidth();
                int height = glyph.getIntrinsicHeight();
                int left = checkBox.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL
                        ? rect.right - checkBox.getPaddingRight() - width : rect.left + checkBox.getPaddingLeft();
                int top = rect.top + (checkBox.getHeight() - height) / 2;
                assertControlContrast(image, new Rect(left, top, left + width, top + height), surface, theme);
                assertFullyVisible(descSegment);
                assertFullyVisible(ascSegment);
                assertTrue("Descending segment has a 48dp target", descSegment.getHeight() >= dp(48));
                assertTrue("Ascending segment has a 48dp target", ascSegment.getHeight() >= dp(48));
                assertControlContrast(image, bounds(direction()), surface, theme);
                assertDirectionTypography();
                for (int id : new int[]{android.R.id.button1, android.R.id.button2}) {
                    TextView action = dialogRoot.findViewById(id);
                    assertFullyVisible(action);
                    assertNoEllipsis(action);
                    assertTrue("Dialog actions have 48dp targets", action.getHeight() >= dp(48));
                }
            });
        } finally {
            image.recycle();
        }
    }

    private static void assertControlContrast(Bitmap image, Rect rect, int surface, String theme) {
        int contrasting = 0;
        for (int y = rect.top; y < rect.bottom; y++) {
            for (int x = rect.left; x < rect.right; x++) {
                if (ColorUtils.calculateContrast(image.getPixel(x, y), surface) >= 3.0) contrasting++;
            }
        }
        assertTrue("Rendered control contrasts in " + theme,
                contrasting >= Math.max(3, rect.width() * rect.height() / 50));
    }

    private View findDialog() {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (root != activity.getWindow().getDecorView() && root.isShown() && root.isAttachedToWindow()
                    && root.findViewById(android.R.id.button1) != null && !all(root, SortDirectionToggle.class).isEmpty())
                return root;
        }
        return null;
    }

    private View findHiddenDialog() {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (root != activity.getWindow().getDecorView() && root.isShown() && root.isAttachedToWindow()
                    && root.findViewById(android.R.id.button1) != null && !all(root, ListView.class).isEmpty())
                return root;
        }
        return null;
    }

    private ViewGroup criteriaGroup() { return dialogRoot.findViewById(R.id.sortCriteriaGroup); }
    private MaterialCheckBox folderOnly() { return all(dialogRoot, MaterialCheckBox.class).get(0); }
    private SortDirectionToggle direction() { return all(dialogRoot, SortDirectionToggle.class).get(0); }
    private MaterialButton directionSegment(boolean descending) {
        String label = context.getString(descending ? R.string.descending : R.string.ascending);
        for (MaterialButton button : all(direction(), MaterialButton.class)) {
            if (label.contentEquals(button.getText())) return button;
        }
        return null;
    }
    private int dp(int value) { return Math.round(value * context.getResources().getDisplayMetrics().density); }
    private SharedPreferences defaults() { return PreferenceManager.getDefaultSharedPreferences(context); }
    private SharedPreferences packPrefs() { return context.getSharedPreferences("theme_packs", Context.MODE_PRIVATE); }

    private RecyclerView.Adapter<?> currentAdapter() {
        AtomicReference<RecyclerView.Adapter<?>> adapter = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> adapter.set(activity.getCurrentPane().getAdapter()));
        return adapter.get();
    }

    private Map<String, Object> sortPreferences() {
        Map<String, Object> values = new HashMap<>();
        for (Map.Entry<String, ?> entry : defaults().getAll().entrySet()) {
            if (entry.getKey().startsWith("sort_by") || entry.getKey().startsWith("sort_reverse"))
                values.put(entry.getKey(), entry.getValue());
        }
        return values;
    }

    private interface Condition { boolean matches(); }

    private void await(Condition condition, String message) throws Exception {
        long deadline = SystemClock.uptimeMillis() + TimeUnit.SECONDS.toMillis(15);
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.waitForIdleSync();
            AtomicBoolean matched = new AtomicBoolean();
            instrumentation.runOnMainSync(() -> matched.set(condition.matches()));
            if (matched.get()) return;
            SystemClock.sleep(50);
        }
        fail(message);
    }

    private void settle() throws Exception {
        instrumentation.waitForIdleSync();
        CountDownLatch frames = new CountDownLatch(1);
        instrumentation.runOnMainSync(() -> {
            View root = dialogRoot != null && dialogRoot.isAttachedToWindow()
                    ? dialogRoot : activity.getWindow().getDecorView();
            root.postOnAnimation(() -> root.postOnAnimation(frames::countDown));
        });
        assertTrue("Dialog frames settle", frames.await(5, TimeUnit.SECONDS));
        instrumentation.getUiAutomation().waitForIdle(200, 5000);
    }

    private void closeHost() throws Exception {
        if (activity == null) return;
        Activity closing = activity;
        CountDownLatch destroyed = new CountDownLatch(1);
        ActivityLifecycleCallback callback = (changed, stage) -> {
            if (changed == closing && stage == Stage.DESTROYED) destroyed.countDown();
        };
        instrumentation.runOnMainSync(() -> {
            ActivityLifecycleMonitorRegistry.getInstance().addLifecycleCallback(callback);
            if (dialogRoot != null && dialogRoot.isAttachedToWindow())
                dialogRoot.findViewById(android.R.id.button2).performClick();
            if (closing.isDestroyed()) destroyed.countDown();
            else if (!closing.isFinishing()) closing.finish();
        });
        try {
            assertTrue("Host is destroyed before preferences are restored", destroyed.await(10, TimeUnit.SECONDS));
            instrumentation.waitForIdleSync();
            activity = null;
            dialogRoot = null;
        } finally {
            instrumentation.runOnMainSync(() -> ActivityLifecycleMonitorRegistry.getInstance().removeLifecycleCallback(callback));
        }
    }

    private static void assertFullyVisible(View view) {
        assertNotNull(view);
        Rect visible = new Rect();
        assertTrue("Control is on screen", view.getGlobalVisibleRect(visible));
        assertEquals("Control fits horizontally", view.getWidth(), visible.width());
        assertEquals("Control fits vertically", view.getHeight(), visible.height());
    }

    private static void assertNoEllipsis(TextView view) {
        assertNotNull("Label is laid out", view.getLayout());
        for (int line = 0; line < view.getLineCount(); line++)
            assertEquals("Label fits", 0, view.getLayout().getEllipsisCount(line));
    }

    private static Rect bounds(View view) {
        int[] location = new int[2];
        view.getLocationOnScreen(location);
        return new Rect(location[0], location[1], location[0] + view.getWidth(), location[1] + view.getHeight());
    }

    private static TextView text(View root, String label) {
        for (TextView view : all(root, TextView.class)) if (label.contentEquals(view.getText())) return view;
        return null;
    }

    private static <T extends View> List<T> all(View root, Class<T> type) {
        List<T> matches = new ArrayList<>();
        if (type.isInstance(root)) matches.add(type.cast(root));
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) matches.addAll(all(group.getChildAt(i), type));
        }
        return matches;
    }

    @SuppressWarnings("unchecked")
    private static void restore(SharedPreferences preferences, Map<String, ?> values) {
        SharedPreferences.Editor editor = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : values.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            if (value instanceof String) editor.putString(key, (String) value);
            else if (value instanceof Integer) editor.putInt(key, (Integer) value);
            else if (value instanceof Long) editor.putLong(key, (Long) value);
            else if (value instanceof Float) editor.putFloat(key, (Float) value);
            else if (value instanceof Boolean) editor.putBoolean(key, (Boolean) value);
            else if (value instanceof Set) editor.putStringSet(key, new HashSet<>((Set<String>) value));
        }
        assertTrue("Preferences restored", editor.commit());
    }
}
