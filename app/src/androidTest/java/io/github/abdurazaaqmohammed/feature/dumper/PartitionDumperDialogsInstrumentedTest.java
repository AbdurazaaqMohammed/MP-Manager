package io.github.abdurazaaqmohammed.feature.dumper;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Dialog;
import android.app.Instrumentation;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inspector.WindowInspector;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.appcompat.view.WindowCallbackWrapper;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputEditText;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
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
import io.github.abdurazaaqmohammed.feature.system.StorageManagerActivity;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.util.text.FileSize;

/**
 * Exercises PartitionDumperDialog's safety warning and browse/action/slot/details
 * dialogs with synthetic partition metadata over a StorageManager host (any
 * AppCompatActivity works). Dump/flash file pickers, root commands and actual
 * partition reads/writes are never invoked; the warning's positive action and
 * the flash/copy actions are never clicked.
 */
@SdkSuppress(minSdkVersion = 29)
public class PartitionDumperDialogsInstrumentedTest {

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
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        packPrefs = context.getSharedPreferences("theme_packs", Context.MODE_PRIVATE);
        defaultsBefore = new HashMap<>(prefs.getAll());
        packsBefore = new HashMap<>(packPrefs.getAll());

        fixtureDirectory = new File(context.getCacheDir(), "partition-dialogs-" + UUID.randomUUID());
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

    @Test public void safetyWarningAcrossThemesAndFonts() throws Exception {
        String[] themes = {BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID, BuiltInThemes.BLACK_ID};
        Map<String, Integer> defaultStyles = new HashMap<>();
        for (String theme : themes) {
            for (boolean customFont : new boolean[]{false, true}) {
                configureAppearance(theme, customFont);
                assertTrue("Warning pref reset", prefs.edit()
                        .putBoolean("pref_warned_dumper_danger", false).commit());
                launchHost();
                instrumentation.runOnMainSync(() -> PartitionDumperDialog.show(host));
                View dialog = requireDialog(context.getString(R.string.safety_warning_title),
                        R.id.tvWarningMessage, R.id.cbDontShowAgain);
                assertSafetyContract(dialog, theme, customFont, defaultStyles);
                // Toggling then cancelling must not persist the warning pref; only
                // the (never clicked) positive action may do that.
                instrumentation.runOnMainSync(() -> {
                    MaterialCheckBox box = dialog.findViewById(R.id.cbDontShowAgain);
                    box.setChecked(true);
                    assertTrue("Warning checkbox toggles", box.isChecked());
                });
                clickButton(dialog, android.R.id.button2);
                assertFalse("Cancel does not persist the warning pref",
                        prefs.getBoolean("pref_warned_dumper_danger", false));
                finishHost();
            }
        }
    }

    @Test public void browseActionsAndDetailsAcrossThemesAndFonts() throws Exception {
        String[] themes = {BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID, BuiltInThemes.BLACK_ID};
        Map<String, Integer> defaultStyles = new HashMap<>();
        for (String theme : themes) {
            for (boolean customFont : new boolean[]{false, true}) {
                configureAppearance(theme, customFont);
                launchHost();
                openBrowse();
                View browse = requireDialog(context.getString(R.string.partition_dumper_title));
                assertBrowseContract(browse, theme, customFont, defaultStyles);

                // Search filtering: boot matches one group of two partitions.
                TextInputEditText search = findSearch(browse);
                setSearchText(search, "boot");
                awaitCountText(context.getString(R.string.partition_count_summary, 2));
                awaitAdapterCount(browse, 1);
                setSearchText(search, "zzz-no-match");
                awaitCountText(context.getString(R.string.partition_no_matches));
                awaitAdapterCount(browse, 0);
                setSearchText(search, "");
                awaitCountText(context.getString(R.string.partition_count_summary, 3));
                awaitAdapterCount(browse, 2);
                assertBootRow(browse, theme, customFont, defaultStyles);

                clickBootRow(browse);
                View actions = requireDialog(context.getString(R.string.partition_action_dialog_title, "boot"));
                assertItemsDialog(actions, new String[]{
                        context.getString(R.string.partition_opt_copy),
                        context.getString(R.string.partition_opt_flash),
                        context.getString(R.string.partition_info_title)},
                        theme, customFont, defaultStyles, "actions");
                clickButton(actions, android.R.id.button2);
                assertDialogStillOpen(context.getString(R.string.partition_dumper_title));

                clickBootRow(browse);
                View actionsAgain = requireDialog(context.getString(R.string.partition_action_dialog_title, "boot"));
                clickItem(actionsAgain, 2);
                String activeA = context.getString(R.string.partition_active_slot_format,
                        context.getString(R.string.partition_slot_a));
                View slots = requireDialog(context.getString(R.string.partition_select_slot));
                assertItemsDialog(slots, new String[]{activeA, context.getString(R.string.partition_slot_b)},
                        theme, customFont, defaultStyles, "slots");
                clickItem(slots, 0);

                String expectedDetails = expectedDetails(syntheticItems().get(0));
                View details = requireDialog(context.getString(R.string.partition_info_title), -1);
                assertDetailsContract(details, expectedDetails, theme, customFont, defaultStyles);
                clickButton(details, android.R.id.button3);
                assertClipboard(expectedDetails);
                assertDialogStillOpen(context.getString(R.string.partition_dumper_title));

                clickButton(browse, android.R.id.button1);
                finishHost();
            }
        }
    }

    // ---------- contracts ----------

    private void assertSafetyContract(View dialog, String theme, boolean customFont,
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
            TextView message = dialog.findViewById(R.id.tvWarningMessage);
            MaterialCheckBox box = dialog.findViewById(R.id.cbDontShowAgain);
            TextView positive = dialog.findViewById(android.R.id.button1);
            TextView negative = dialog.findViewById(android.R.id.button2);
            assertNotNull("Warning title present", title);
            assertNotNull("Warning message present", message);
            assertNotNull("Warning checkbox present", box);
            assertNotNull("Proceed action present", positive);
            assertNotNull("Cancel action present", negative);
            assertEquals("Exact warning title", context.getString(R.string.safety_warning_title),
                    title.getText().toString());
            assertEquals("Exact warning message", context.getString(R.string.dumper_open_warning),
                    message.getText().toString());
            assertEquals("Checkbox text preserved", context.getString(R.string.warning_dont_show_again),
                    box.getText().toString());
            assertFalse("Checkbox starts unchecked", box.isChecked());
            assertTrue("Checkbox meets the 48dp target height", box.getMinimumHeight() >= dp(48));
            assertEquals("Proceed action text", context.getString(R.string.warning_proceed),
                    positive.getText().toString());
            assertEquals("Cancel action text", host.getString(android.R.string.cancel),
                    negative.getText().toString());
            assertHorizontalActions(positive, negative);
            Typeface selectedFont = selectedFont(customFont);
            String prefix = theme + "/safety/";
            assertFont(title, prefix + "title", customFont, selectedFont, defaultStyles);
            assertFont(message, prefix + "message", customFont, selectedFont, defaultStyles);
            assertFont(box, prefix + "checkbox", customFont, selectedFont, defaultStyles);
            assertFont(positive, prefix + "positive", customFont, selectedFont, defaultStyles);
            assertFont(negative, prefix + "negative", customFont, selectedFont, defaultStyles);
            assertTextFits(message, "warning message");
        });
    }

    private void assertBrowseContract(View dialog, String theme, boolean customFont,
                                      Map<String, Integer> defaultStyles) {
        instrumentation.runOnMainSync(() -> {
            TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
            TextView positive = dialog.findViewById(android.R.id.button1);
            TextView neutral = dialog.findViewById(android.R.id.button3);
            assertNotNull("Browse title present", title);
            assertNotNull("Browse OK action present", positive);
            assertNotNull("Browse Refresh action present", neutral);
            assertEquals("Exact browse title", context.getString(R.string.partition_dumper_title),
                    title.getText().toString());
            assertEquals("OK action text", host.getString(android.R.string.ok), positive.getText().toString());
            assertEquals("Refresh action text", context.getString(R.string.partition_refresh),
                    neutral.getText().toString());
            assertHorizontalActions(positive, neutral);
            Typeface selectedFont = selectedFont(customFont);
            String prefix = theme + "/browse/";
            assertFont(title, prefix + "title", customFont, selectedFont, defaultStyles);
            assertFont(positive, prefix + "positive", customFont, selectedFont, defaultStyles);
            assertFont(neutral, prefix + "neutral", customFont, selectedFont, defaultStyles);

            TextView model = findTextView(dialog, Build.MODEL);
            assertNotNull("Device model present", model);
            assertEquals("Model is bold", Typeface.BOLD, model.getTypeface().getStyle());
            assertFont(model, prefix + "model", customFont, selectedFont, defaultStyles);

            TextView device = findTextView(dialog, Build.DEVICE);
            assertNotNull("Device codename present", device);
            assertEquals("Monospace device data keeps its default style", Typeface.NORMAL,
                    device.getTypeface().getStyle());
            if (!customFont) {
                assertEquals("Monospace device data typeface", Typeface.MONOSPACE, device.getTypeface());
            }

            String activeSlot = context.getString(R.string.partition_active_slot_format,
                    context.getString(R.string.partition_slot_a));
            TextView pill = findTextView(dialog, activeSlot);
            assertNotNull("Active slot pill present", pill);
            assertEquals("Active slot pill is bold", Typeface.BOLD, pill.getTypeface().getStyle());
            assertFont(pill, prefix + "slot-pill", customFont, selectedFont, defaultStyles);

            TextInputEditText search = findSearchIn(dialog);
            assertFont(search, prefix + "search", customFont, selectedFont, defaultStyles);
            assertEquals("Search hint preserved", context.getString(R.string.partition_search_hint),
                    String.valueOf(search.getHint()));

            TextView count = findTextView(dialog, context.getString(R.string.partition_count_summary, 3));
            assertNotNull("Partition count present", count);
            assertEquals("Count is bold", Typeface.BOLD, count.getTypeface().getStyle());
            assertFont(count, prefix + "count", customFont, selectedFont, defaultStyles);
        });
    }

    private void assertBootRow(View browse, String theme, boolean customFont,
                               Map<String, Integer> defaultStyles) throws Exception {
        RecyclerView list = findRecyclerView(browse);
        await("Boot row did not lay out", () -> {
            View row = list.getChildAt(0);
            return row != null && row.isLaidOut() && !row.isLayoutRequested() && row.isShown();
        });
        instrumentation.runOnMainSync(() -> {
            View card = list.getChildAt(0);
            TextView title = card.findViewById(android.R.id.text1);
            assertNotNull("Partition row title present", title);
            assertEquals("Row title is the boot group", "boot", title.getText().toString());
            assertEquals("Monospace row title stays bold under either font", Typeface.BOLD,
                    title.getTypeface().getStyle());
            String size = FileSize.getHumanReadableFileSize(64L * 1024 * 1024);
            String activeLabel = context.getString(R.string.partition_slot_size,
                    context.getString(R.string.partition_active_slot_format,
                            context.getString(R.string.partition_slot_a)), size);
            String sharedLabel = context.getString(R.string.partition_slot_size,
                    context.getString(R.string.partition_slot_b), size);
            assertEquals("Row accessible description combines group and slot pills",
                    "boot, " + activeLabel + ", " + sharedLabel,
                    String.valueOf(card.getContentDescription()));
            ViewGroup slots = card.findViewById(android.R.id.list);
            assertEquals("Two slot pills", 2, slots.getChildCount());
            TextView first = (TextView) slots.getChildAt(0);
            TextView second = (TextView) slots.getChildAt(1);
            assertEquals("Active slot pill text", activeLabel, first.getText().toString());
            assertEquals("Inactive slot pill text", sharedLabel, second.getText().toString());
            assertEquals("Active pill is bold", Typeface.BOLD, first.getTypeface().getStyle());
            assertEquals("Inactive pill is not bold", Typeface.NORMAL, second.getTypeface().getStyle());
            Typeface selectedFont = selectedFont(customFont);
            assertFont(first, theme + "/browse/pill-active", customFont, selectedFont, defaultStyles);
            assertFont(second, theme + "/browse/pill-inactive", customFont, selectedFont, defaultStyles);
        });
    }

    private void assertItemsDialog(View dialog, String[] expectedItems, String theme, boolean customFont,
                                   Map<String, Integer> defaultStyles, String kind) {
        instrumentation.runOnMainSync(() -> {
            TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
            TextView negative = dialog.findViewById(android.R.id.button2);
            assertNotNull("Items dialog title present", title);
            assertNotNull("Items dialog cancel present", negative);
            assertEquals("Cancel action text", host.getString(android.R.string.cancel),
                    negative.getText().toString());
            assertTargetFits(negative, kind + " cancel");
            Typeface selectedFont = selectedFont(customFont);
            assertFont(title, theme + "/" + kind + "/title", customFont, selectedFont, defaultStyles);
            assertFont(negative, theme + "/" + kind + "/cancel", customFont, selectedFont, defaultStyles);
            ListView list = findItemList(dialog, expectedItems);
            assertNotNull("Items list present", list);
            assertEquals("Exact item count", expectedItems.length, list.getAdapter().getCount());
            for (int i = 0; i < expectedItems.length; i++) {
                assertEquals("Exact item " + i, expectedItems[i], list.getAdapter().getItem(i).toString());
            }
        });
    }

    private void assertDetailsContract(View dialog, String expectedDetails, String theme, boolean customFont,
                                       Map<String, Integer> defaultStyles) {
        instrumentation.runOnMainSync(() -> {
            TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
            TextView positive = dialog.findViewById(android.R.id.button1);
            TextView neutral = dialog.findViewById(android.R.id.button3);
            assertNotNull("Details title present", title);
            assertEquals("Exact details title", context.getString(R.string.partition_info_title),
                    title.getText().toString());
            assertEquals("OK action text", host.getString(android.R.string.ok), positive.getText().toString());
            assertEquals("Copy-details action text", context.getString(R.string.partition_copy_details),
                    neutral.getText().toString());
            assertHorizontalActions(positive, neutral);
            TextView info = findTextView(dialog, expectedDetails);
            assertNotNull("Details body present", info);
            assertTrue("Details body is selectable", info.isTextSelectable());
            assertTextFits(info, "details body");
            Typeface selectedFont = selectedFont(customFont);
            String prefix = theme + "/details/";
            assertFont(title, prefix + "title", customFont, selectedFont, defaultStyles);
            assertFont(info, prefix + "body", customFont, selectedFont, defaultStyles);
            assertFont(positive, prefix + "positive", customFont, selectedFont, defaultStyles);
            assertFont(neutral, prefix + "neutral", customFont, selectedFont, defaultStyles);
        });
    }

    private String expectedDetails(PartitionItem item) {
        String slot = item.isActiveSlot
                ? context.getString(R.string.partition_active_slot_format,
                        context.getString(R.string.partition_slot_a))
                : context.getString(R.string.partition_slot_b);
        return context.getString(R.string.partition_details_format, item.friendlyName, item.rawName,
                item.blockPath, item.targetDev, FileSize.getHumanReadableFileSize(item.sizeBytes),
                slot, context.getString(item.isDynamic ? R.string.partition_logical : R.string.partition_physical),
                item.description);
    }

    // ---------- interactions ----------

    private void openBrowse() throws Exception {
        Method browse = PartitionDumperDialog.class.getDeclaredMethod(
                "browse", androidx.appcompat.app.AppCompatActivity.class, List.class, String.class);
        browse.setAccessible(true);
        List<PartitionItem> items = syntheticItems();
        instrumentation.runOnMainSync(() -> {
            try {
                browse.invoke(null, host, items, "a");
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    private static List<PartitionItem> syntheticItems() {
        return List.of(
                new PartitionItem("boot_a", "boot", "", "/dev/block/by-name/boot_a", "sda1", 64L * 1024 * 1024,
                        PartitionItem.Slot.A, true, false, "boot_a.img", PartitionItem.Group.COMMON),
                new PartitionItem("boot_b", "boot", "", "/dev/block/by-name/boot_b", "sda2", 64L * 1024 * 1024,
                        PartitionItem.Slot.B, false, false, "boot_b.img", PartitionItem.Group.COMMON),
                new PartitionItem("vendor", "vendor", "Vendor", "/dev/block/by-name/vendor", "sda3", 1024L * 1024 * 1024,
                        PartitionItem.Slot.SHARED, false, false, "vendor.img", PartitionItem.Group.COMMON));
    }

    private TextInputEditText findSearch(View dialog) throws Exception {
        AtomicReference<TextInputEditText> ref = new AtomicReference<>();
        await("Search field did not appear", () -> {
            TextInputEditText found = findSearchIn(dialog);
            if (found == null) return false;
            ref.set(found);
            return true;
        });
        return ref.get();
    }

    private TextInputEditText findSearchIn(View dialog) {
        String expectedHint = context.getString(R.string.partition_search_hint);
        for (TextInputEditText candidate : all(dialog, TextInputEditText.class)) {
            if (candidate.getHint() != null && expectedHint.contentEquals(candidate.getHint())) {
                return candidate;
            }
        }
        return null;
    }

    private void setSearchText(TextInputEditText search, String text) {
        instrumentation.runOnMainSync(() -> search.setText(text));
        instrumentation.waitForIdleSync();
    }

    private void awaitCountText(String expected) throws InterruptedException {
        await("Count did not become: " + expected, () -> {
            View dialog = findDialog(context.getString(R.string.partition_dumper_title));
            return dialog != null && findTextView(dialog, expected) != null;
        });
    }

    private void awaitAdapterCount(View browse, int expected) throws InterruptedException {
        await("Adapter count did not become " + expected, () -> {
            RecyclerView list = findRecyclerView(browse);
            return list != null && list.getAdapter() != null && list.getAdapter().getItemCount() == expected;
        });
    }

    private void clickBootRow(View browse) throws Exception {
        RecyclerView list = findRecyclerView(browse);
        await("Boot row did not lay out", () -> {
            View row = list.getChildAt(0);
            return row != null && row.isLaidOut() && !row.isLayoutRequested();
        });
        instrumentation.runOnMainSync(() -> {
            View row = list.getChildAt(0);
            assertTrue("Boot row click handled", row.performClick());
        });
        instrumentation.waitForIdleSync();
    }

    private void clickItem(View dialog, int position) throws Exception {
        AtomicReference<ListView> found = new AtomicReference<>();
        await("Items list did not appear", () -> {
            for (ListView list : all(dialog, ListView.class)) {
                if (list.isShown() && list.getAdapter() != null && list.getAdapter().getCount() > position) {
                    found.set(list);
                    return true;
                }
            }
            return false;
        });
        await("Item did not lay out", () -> {
            ListView list = found.get();
            View row = list.getChildAt(position - list.getFirstVisiblePosition());
            return row != null && row.isLaidOut() && !row.isLayoutRequested();
        });
        instrumentation.runOnMainSync(() -> {
            ListView list = found.get();
            View row = list.getChildAt(position - list.getFirstVisiblePosition());
            assertTrue("Item click handled",
                    list.performItemClick(row, position, list.getAdapter().getItemId(position)));
        });
        instrumentation.waitForIdleSync();
    }

    private void assertClipboard(String expected) {
        instrumentation.runOnMainSync(() -> {
            ClipboardManager clipboard = (ClipboardManager) host.getSystemService(Context.CLIPBOARD_SERVICE);
            assertNotNull("Clipboard present", clipboard);
            ClipData clip = clipboard.getPrimaryClip();
            assertNotNull("Details copied to clipboard", clip);
            assertEquals("Clipboard contains the exact details text", expected,
                    clip.getItemAt(0).getText().toString());
        });
    }

    private void assertDialogStillOpen(String title) throws InterruptedException {
        await("Dialog did not stay open: " + title, () -> findDialog(title) != null);
    }

    // ---------- shared assertions ----------

    private Typeface selectedFont(boolean customFont) {
        Typeface selectedFont = AppFont.typeface(host);
        if (customFont) {
            assertNotNull("Bundled app font loaded", selectedFont);
            assertFalse("Bundled app font differs from default", Typeface.DEFAULT.equals(selectedFont));
        } else {
            assertNull("Default app font has no custom override", selectedFont);
        }
        return selectedFont;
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

    private void assertHorizontalActions(TextView first, TextView second) {
        assertTrue("Actions share a button bar", first.getParent() instanceof LinearLayout);
        assertEquals("Actions share the same button bar", first.getParent(), second.getParent());
        assertEquals("Dialog helper keeps actions horizontal", LinearLayout.HORIZONTAL,
                ((LinearLayout) first.getParent()).getOrientation());
        assertTargetFits(first, "first action");
        assertTargetFits(second, "second action");
    }

    private void assertTargetFits(View target, String name) {
        assertTrue("Action target is at least 48dp wide: " + name, target.getWidth() >= dp(48));
        assertTrue("Action target is at least 48dp high: " + name, target.getHeight() >= dp(48));
        assertTrue("Action is visible: " + name, target.getVisibility() == View.VISIBLE && target.isShown());
    }

    private void assertTextFits(TextView text, String name) {
        assertNotNull("Text layout exists: " + name, text.getLayout());
        for (int line = 0; line < text.getLineCount(); line++) {
            assertEquals("Text is not ellipsized: " + name, 0, text.getLayout().getEllipsisCount(line));
        }
        assertTrue("All text lines fit vertically: " + name,
                text.getLayout().getHeight()
                        <= text.getHeight() - text.getCompoundPaddingTop() - text.getCompoundPaddingBottom());
    }

    private void clickButton(View dialog, int id) throws InterruptedException {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Dialog button present", button);
            assertTrue("Dialog button handled", button.performClick());
        });
        await("Dialog did not dismiss", () -> !dialog.isAttachedToWindow() || !dialog.isShown());
    }

    // ---------- dialog finding ----------

    private View requireDialog(String title, int... extraIds) throws InterruptedException {
        AtomicReference<View> found = new AtomicReference<>();
        AtomicReference<List<Rect>> previousBounds = new AtomicReference<>();
        AtomicReference<String> lastBlock = new AtomicReference<>("no dialog found");
        long[] stableSince = {0};
        try {
        await("Dialog did not settle: " + title, () -> {
            View root = findDialog(title);
            if (root == null) {
                lastBlock.set("no dialog found");
                previousBounds.set(null);
                stableSince[0] = 0;
                return false;
            }
            if (!root.hasWindowFocus() || !root.isLaidOut() || root.isLayoutRequested()) {
                lastBlock.set("root focus=" + root.hasWindowFocus() + " laid=" + root.isLaidOut()
                        + " layoutRequested=" + root.isLayoutRequested());
                previousBounds.set(null);
                stableSince[0] = 0;
                return false;
            }
            List<View> targets = new ArrayList<>();
            targets.add(root.findViewById(androidx.appcompat.R.id.alertTitle));
            // AppCompat dialog layouts always contain all three button slots;
            // unused ones are GONE placeholders and must not block settling.
            for (int buttonId : new int[]{android.R.id.button1, android.R.id.button2, android.R.id.button3}) {
                View button = root.findViewById(buttonId);
                if (button != null && button.getVisibility() == View.VISIBLE) targets.add(button);
            }
            for (int id : extraIds) {
                if (id > 0) targets.add(root.findViewById(id));
            }
            List<Rect> bounds = new ArrayList<>();
            for (View target : targets) {
                Rect visible = new Rect();
                boolean fits = target != null && target.isShown() && target.isLaidOut()
                        && !target.isLayoutRequested() && target.getWidth() > 0 && target.getHeight() > 0
                        && target.getGlobalVisibleRect(visible)
                        && visible.width() == target.getWidth() && visible.height() == target.getHeight();
                if (!fits) {
                    lastBlock.set(target == null ? "null target"
                            : target.getClass().getSimpleName() + "#" + Integer.toHexString(target.getId())
                            + " shown=" + target.isShown() + " laid=" + target.isLaidOut()
                            + " req=" + target.isLayoutRequested()
                            + " size=" + target.getWidth() + "x" + target.getHeight()
                            + " visible=" + visible.width() + "x" + visible.height());
                    previousBounds.set(null);
                    stableSince[0] = 0;
                    return false;
                }
                bounds.add(visible);
            }
            if (!bounds.equals(previousBounds.get())) {
                lastBlock.set("bounds still moving: " + bounds);
                previousBounds.set(bounds);
                stableSince[0] = SystemClock.uptimeMillis();
                return false;
            }
            if (SystemClock.uptimeMillis() - stableSince[0] < 150) {
                lastBlock.set("waiting for stable bounds");
                return false;
            }
            found.set(root);
            return true;
        });
        } catch (AssertionError timeout) {
            throw new AssertionError("Dialog did not settle: " + title + " (last block: " + lastBlock.get() + ")", timeout);
        }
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

    private static Activity ownerActivity(View root) {
        Context current = root.getContext();
        while (current instanceof ContextWrapper wrapper) {
            if (current instanceof Activity activity) return activity;
            current = wrapper.getBaseContext();
        }
        return current instanceof Activity activity ? activity : null;
    }

    private RecyclerView findRecyclerView(View dialog) {
        return first(dialog, RecyclerView.class);
    }

    private ListView findItemList(View dialog, String[] expectedItems) {
        for (ListView list : all(dialog, ListView.class)) {
            if (list.getAdapter() == null || list.getAdapter().getCount() != expectedItems.length) continue;
            boolean matches = true;
            for (int i = 0; i < expectedItems.length; i++) {
                matches &= expectedItems[i].equals(list.getAdapter().getItem(i).toString());
            }
            if (matches) return list;
        }
        return null;
    }

    private TextView findTextView(View root, String text) {
        for (TextView candidate : all(root, TextView.class)) {
            if (text.contentEquals(candidate.getText())) return candidate;
        }
        return null;
    }

    private static <T extends View> T first(View root, Class<T> type) {
        List<T> all = all(root, type);
        return all.isEmpty() ? null : all.get(0);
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

    // ---------- harness ----------

    private void configureAppearance(String theme, boolean customFont) throws InterruptedException {
        finishHost();
        SharedPreferences.Editor edit = prefs.edit()
                .putString(ThemeRegistry.PREF_KEY, theme)
                .remove(ThemeRegistry.ACCENT_PREF_KEY)
                .remove(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY)
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .putString("working_mode", "non_root")
                .putBoolean("pref_warned_dumper_danger", false);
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
        await("Host did not become foreground", () -> !host.isDestroyed() && host.hasWindowFocus());
    }

    private void finishHost() throws InterruptedException {
        StorageManagerActivity closing = host;
        if (closing == null) return;
        if (!closing.isDestroyed()) {
            instrumentation.runOnMainSync(() -> {
                dismissOwnedDialogs(closing);
                closing.finishAndRemoveTask();
            });
            await("Host did not finish", closing::isDestroyed);
            instrumentation.waitForIdleSync();
        }
        host = null;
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
            }
        }
    }

    private int dp(int value) {
        return Math.round(value * host.getResources().getDisplayMetrics().density);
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
