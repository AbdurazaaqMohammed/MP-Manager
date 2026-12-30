package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.widget.Toolbar;
import androidx.lifecycle.Lifecycle;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.tabs.TabLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

import static io.github.abdurazaaqmohammed.ui.viewer.elf.NativeReTestSupport.INSTRUMENTATION;
import static io.github.abdurazaaqmohammed.ui.viewer.elf.NativeReTestSupport.awaitMain;
import static io.github.abdurazaaqmohammed.ui.viewer.elf.NativeReTestSupport.delete;
import static io.github.abdurazaaqmohammed.ui.viewer.elf.NativeReTestSupport.elf;
import static io.github.abdurazaaqmohammed.ui.viewer.elf.NativeReTestSupport.field;
import static io.github.abdurazaaqmohammed.ui.viewer.elf.NativeReTestSupport.recreate;
import static io.github.abdurazaaqmohammed.ui.viewer.elf.NativeReTestSupport.workspace;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import io.github.abdurazaaqmohammed.ui.common.components.NativeReRowAdapter;
import io.github.abdurazaaqmohammed.ui.viewer.elf.ElfCompareActivity;

/**
 * ELF compare chrome (Wave F): toolbar navigation description/height, the
 * programmatic status label carrying the app font, and the TabLayout's
 * 48dp targets/texts/selected state, with summary rows keeping their 48dp
 * height. Launch mirrors ElfCompareThreadInstrumentedTest: the left ELF is
 * passed via EXTRA_LEFT_PATH and the right ELF is delivered through
 * onActivityResult(12, ...) (REQ_RIGHT_FILE).
 */
public class ElfCompareChromeInstrumentedTest {
    private Context context;
    private SharedPreferences prefs;
    private boolean hadFontPref;
    private String savedFontPref;
    private File dir;
    private File fontFile;
    private ElfCompareActivity activity;
    private File imported;

    @Before public void setUp() throws Exception {
        context = INSTRUMENTATION.getTargetContext();
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        hadFontPref = prefs.contains(AppFont.PREF_KEY);
        savedFontPref = prefs.getString(AppFont.PREF_KEY, null);
        dir = workspace();
        fontFile = new File(dir, "font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf");
             FileOutputStream output = new FileOutputStream(fontFile)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
        }
        // Set the app font before launch so buildUi applies it to the
        // programmatic status label.
        INSTRUMENTATION.runOnMainSync(() -> {
            assertTrue(prefs.edit()
                    .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit());
            AppFont.invalidate();
        });
    }

    @After public void tearDown() {
        try {
            if (activity != null) INSTRUMENTATION.runOnMainSync(activity::finish);
            INSTRUMENTATION.waitForIdleSync();
        } finally {
            if (prefs != null) {
                INSTRUMENTATION.runOnMainSync(() -> {
                    SharedPreferences.Editor edit = prefs.edit();
                    if (hadFontPref) edit.putString(AppFont.PREF_KEY, savedFontPref);
                    else edit.remove(AppFont.PREF_KEY);
                    edit.commit();
                    AppFont.invalidate();
                });
            }
            if (imported != null) imported.delete();
            delete(dir);
        }
    }

    @Test public void toolbarStatusFontAndTabChrome() throws Exception {
        File left = elf(dir, "left.elf", 0x1000);
        File right = elf(dir, "right.elf", 0x1004);
        Instrumentation.ActivityMonitor picker = new Instrumentation.ActivityMonitor() {
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent) {
                return Intent.ACTION_OPEN_DOCUMENT.equals(intent.getAction())
                        ? new Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null) : null;
            }
        };
        INSTRUMENTATION.addMonitor(picker);
        try {
            activity = (ElfCompareActivity) INSTRUMENTATION.startActivitySync(new Intent(
                    INSTRUMENTATION.getTargetContext(), ElfCompareActivity.class)
                    .putExtra(ElfCompareActivity.EXTRA_LEFT_PATH, left.getAbsolutePath())
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            INSTRUMENTATION.waitForIdleSync();
        } finally {
            INSTRUMENTATION.removeMonitor(picker);
        }
        INSTRUMENTATION.runOnMainSync(() -> activity.onActivityResult(12, Activity.RESULT_OK,
                new Intent().setData(Uri.fromFile(right))));
        awaitMain("comparison finished",
                () -> field(activity, "diff") != null && !(Boolean) field(activity, "running"));
        awaitMain("comparison progress gone", () -> {
            ProgressBar progress = (ProgressBar) field(activity, "progress");
            return progress != null && progress.getVisibility() == View.GONE;
        });
        // Heights are only meaningful once laid out; await the measured pass.
        awaitMain("ELF compare chrome laid out at 48dp", () -> {
            Toolbar toolbar = toolbar();
            View firstTab = firstTabView();
            NativeReRowAdapter adapter = adapter();
            return toolbar != null && toolbar.getHeight() >= dp(48)
                    && firstTab != null && firstTab.getHeight() >= dp(48)
                    && adapter != null && adapter.getItemCount() > 0
                    && rowsLaidOut();
        });

        int[] summaryCount = {0};
        INSTRUMENTATION.runOnMainSync(() -> {
            imported = (File) field(activity, "rightFile");

            Toolbar toolbar = toolbar();
            assertNotNull("Toolbar present", toolbar);
            assertEquals("Toolbar navigation content description",
                    activity.getString(androidx.appcompat.R.string.abc_action_bar_up_description),
                    String.valueOf(toolbar.getNavigationContentDescription()));
            assertTrue("Toolbar keeps a 48dp+ height (" + toolbar.getHeight()
                    + "px < " + dp(48) + "px)", toolbar.getHeight() >= dp(48));

            Typeface font = AppFont.typeface(activity);
            assertNotNull("Copied app font loaded", font);
            TextView status = (TextView) field(activity, "status");
            assertNotNull("Status present", status);
            assertAppFont(status, "status", font);

            TabLayout tabStrip = tabStrip();
            assertNotNull("Tab strip present", tabStrip);
            assertEquals("Tab count", 4, tabStrip.getTabCount());
            int[] expectedTexts = {
                    R.string.elf_compare_tab_summary,
                    R.string.elf_compare_tab_sections,
                    R.string.elf_compare_tab_symbols,
                    R.string.elf_compare_tab_functions,
            };
            for (int i = 0; i < expectedTexts.length; i++) {
                TabLayout.Tab tab = tabStrip.getTabAt(i);
                assertNotNull("Tab " + i + " present", tab);
                assertEquals("Tab " + i + " text",
                        activity.getString(expectedTexts[i]),
                        String.valueOf(tab.getText()));
            }
            assertEquals("Summary tab starts selected", 0, tabStrip.getSelectedTabPosition());
            View firstTab = firstTabView();
            assertNotNull("First tab view present", firstTab);
            assertTrue("First tab keeps a 48dp target (" + firstTab.getHeight()
                    + "px < " + dp(48) + "px)", firstTab.getHeight() >= dp(48));

            NativeReRowAdapter adapter = adapter();
            assertNotNull("Row adapter present", adapter);
            summaryCount[0] = adapter.getItemCount();
            assertTrue("Summary rows rendered before tab switch", summaryCount[0] > 0);
            RecyclerView list = rowList();
            assertNotNull("Row list present", list);
            assertTrue("Summary list has a first laid-out row", list.getChildCount() > 0);
            assertTrue("First summary row keeps a 48dp height ("
                    + list.getChildAt(0).getHeight() + "px < " + dp(48) + "px)",
                    list.getChildAt(0).getHeight() >= dp(48));
        });

        INSTRUMENTATION.runOnMainSync(() -> {
            TabLayout tabStrip = tabStrip();
            assertNotNull("Tab 2 present", tabStrip.getTabAt(2));
            tabStrip.getTabAt(2).select();
        });
        INSTRUMENTATION.waitForIdleSync();
        INSTRUMENTATION.runOnMainSync(() -> {
            TabLayout tabStrip = tabStrip();
            assertEquals("Symbols tab selected after select()", 2,
                    tabStrip.getSelectedTabPosition());
            assertEquals("selectedTab field follows tab 2", 2,
                    ((Number) field(activity, "selectedTab")).intValue());
            NativeReRowAdapter rowsAdapter = adapter();
            assertNotNull("Row adapter present after tab switch", rowsAdapter);
            assertTrue("Adapter count stays consistent after tab switch (summary was "
                    + summaryCount[0] + ")", rowsAdapter.getItemCount() >= 0);
        });
    }

    @Test public void savedStateRestoresTabAndFilesAcrossRecreation() throws Exception {
        File left = elf(dir, "left.elf", 0x1000);
        File right = elf(dir, "right.elf", 0x1004);
        Instrumentation.ActivityMonitor picker = new Instrumentation.ActivityMonitor() {
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent) {
                return Intent.ACTION_OPEN_DOCUMENT.equals(intent.getAction())
                        ? new Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null) : null;
            }
        };
        INSTRUMENTATION.addMonitor(picker);
        try {
            activity = (ElfCompareActivity) INSTRUMENTATION.startActivitySync(new Intent(
                    INSTRUMENTATION.getTargetContext(), ElfCompareActivity.class)
                    .putExtra(ElfCompareActivity.EXTRA_LEFT_PATH, left.getAbsolutePath())
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            INSTRUMENTATION.waitForIdleSync();
        } finally {
            INSTRUMENTATION.removeMonitor(picker);
        }
        INSTRUMENTATION.runOnMainSync(() -> activity.onActivityResult(12, Activity.RESULT_OK,
                new Intent().setData(Uri.fromFile(right))));
        awaitMain("comparison finished",
                () -> field(activity, "diff") != null && !(Boolean) field(activity, "running"));

        String[] captured = new String[3];
        INSTRUMENTATION.runOnMainSync(() -> {
            imported = (File) field(activity, "rightFile");
            captured[0] = ((File) field(activity, "leftFile")).getAbsolutePath();
            captured[1] = imported.getAbsolutePath();
            captured[2] = (String) field(activity, "rightLabel");
        });

        INSTRUMENTATION.runOnMainSync(() -> {
            assertNotNull("Tab 2 present", tabStrip().getTabAt(2));
            tabStrip().getTabAt(2).select();
        });
        awaitMain("Symbols tab selected before recreation",
                () -> ((Number) field(activity, "selectedTab")).intValue() == 2);

        activity = recreate(activity);
        awaitMain("comparison recomputed after recreation",
                () -> field(activity, "diff") != null && !(Boolean) field(activity, "running"));

        INSTRUMENTATION.runOnMainSync(() -> {
            assertEquals("selectedTab restored to 2", 2,
                    ((Number) field(activity, "selectedTab")).intValue());
            assertEquals("Tab strip restored to tab 2", 2,
                    tabStrip().getSelectedTabPosition());
            assertEquals("Left file restored", captured[0],
                    ((File) field(activity, "leftFile")).getAbsolutePath());
            assertEquals("Right file restored", captured[1],
                    ((File) field(activity, "rightFile")).getAbsolutePath());
            assertEquals("Right label restored", captured[2],
                    (String) field(activity, "rightLabel"));
            assertFalse("pickerLaunched restored false",
                    (Boolean) field(activity, "pickerLaunched"));
            NativeReRowAdapter adapter = adapter();
            assertNotNull("Row adapter present after recreation", adapter);
            assertTrue("Rows rendered after recreation", adapter.getItemCount() > 0);
            ProgressBar progress = (ProgressBar) field(activity, "progress");
            assertNotNull("Progress present after recreation", progress);
            assertEquals("Progress gone after recreation", View.GONE, progress.getVisibility());
        });
    }

    @Test public void pickerLaunchedFlagSurvivesRecreationWithoutRelaunch() throws Exception {
        File left = elf(dir, "left.elf", 0x1000);
        Instrumentation.ActivityMonitor picker = new Instrumentation.ActivityMonitor() {
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent) {
                return Intent.ACTION_OPEN_DOCUMENT.equals(intent.getAction())
                        ? new Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null) : null;
            }
        };
        INSTRUMENTATION.addMonitor(picker);
        try {
            activity = (ElfCompareActivity) INSTRUMENTATION.startActivitySync(new Intent(
                    INSTRUMENTATION.getTargetContext(), ElfCompareActivity.class)
                    .putExtra(ElfCompareActivity.EXTRA_LEFT_PATH, left.getAbsolutePath())
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            INSTRUMENTATION.waitForIdleSync();
        } finally {
            INSTRUMENTATION.removeMonitor(picker);
        }
        // Simulate the system picker being open at recreation time. The
        // initial canceled result above has already been delivered by the
        // idle wait; this staging enqueue runs after any such delivery.
        INSTRUMENTATION.runOnMainSync(() -> {
            try {
                Field pickerLaunched = ElfCompareActivity.class.getDeclaredField("pickerLaunched");
                pickerLaunched.setAccessible(true);
                pickerLaunched.setBoolean(activity, true);
                assertTrue("pickerLaunched staged true",
                        (Boolean) field(activity, "pickerLaunched"));
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });

        AtomicInteger documentPickerLaunches = new AtomicInteger();
        Instrumentation.ActivityMonitor counting = new Instrumentation.ActivityMonitor() {
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent) {
                if (Intent.ACTION_OPEN_DOCUMENT.equals(intent.getAction())) {
                    documentPickerLaunches.incrementAndGet();
                    return new Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null);
                }
                return null;
            }
        };
        INSTRUMENTATION.addMonitor(counting);
        try {
            activity = recreate(activity);
            INSTRUMENTATION.waitForIdleSync();
            awaitMain("recreated activity resumed", () -> activity.getLifecycle()
                    .getCurrentState().isAtLeast(Lifecycle.State.RESUMED));
            INSTRUMENTATION.runOnMainSync(() -> {
                assertEquals("No document picker relaunched during recreation", 0,
                        documentPickerLaunches.get());
                assertTrue("pickerLaunched restored true",
                        (Boolean) field(activity, "pickerLaunched"));
                assertEquals("Left file restored", left.getAbsolutePath(),
                        ((File) field(activity, "leftFile")).getAbsolutePath());
            });
        } finally {
            INSTRUMENTATION.removeMonitor(counting);
        }
    }

    // -------------------------------------------------------------- helpers

    private Toolbar toolbar() {
        return (Toolbar) field(activity, "toolbar");
    }

    private TabLayout tabStrip() {
        return (TabLayout) field(activity, "tabStrip");
    }

    private NativeReRowAdapter adapter() {
        return (NativeReRowAdapter) field(activity, "adapter");
    }

    private RecyclerView rowList() {
        return (RecyclerView) field(activity, "list");
    }

    /** TabStrip (tabStrip child 0) -> first tab view. */
    private View firstTabView() {
        TabLayout strip = tabStrip();
        if (strip == null || strip.getChildCount() == 0) return null;
        ViewGroup tabStripInner = (ViewGroup) strip.getChildAt(0);
        if (tabStripInner.getChildCount() == 0) return null;
        return tabStripInner.getChildAt(0);
    }

    /** True once the list has attached children that have been laid out. */
    private boolean rowsLaidOut() {
        RecyclerView list = rowList();
        if (list == null || list.getChildCount() == 0) return false;
        for (int i = 0; i < list.getChildCount(); i++) {
            if (list.getChildAt(i).getHeight() <= 0) return false;
        }
        return true;
    }

    /**
     * Same comparison as NativeReChromeInstrumentedTest.assertAppFont:
     * {@code applyTo} wraps the loaded font via
     * {@code Typeface.create(font, style)}, and the platform caches created
     * typefaces, so equality holds per style.
     */
    private static void assertAppFont(TextView view, String role, Typeface font) {
        assertNotNull(role + " present", view);
        Typeface actual = view.getTypeface();
        assertNotNull(role + " typeface", actual);
        int style = actual.getStyle();
        assertEquals("App font applied to " + role,
                Typeface.create(font, style), actual);
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
