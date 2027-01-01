package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.widget.SearchView;
import androidx.appcompat.widget.Toolbar;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;

import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.re.NativeReFiles;
import io.github.abdurazaaqmohammed.re.NativeReLibraries;
import io.github.abdurazaaqmohammed.re.cfg.CfgGraph;
import io.github.abdurazaaqmohammed.re.disasm.DisasmInsn;
import io.github.abdurazaaqmohammed.re.disasm.NativeAnalyzer;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

import static io.github.abdurazaaqmohammed.ui.viewer.elf.NativeReTestSupport.*;
import static org.junit.Assert.*;
import io.github.abdurazaaqmohammed.ui.common.components.NativeReRowAdapter;
import io.github.abdurazaaqmohammed.ui.viewer.elf.NativeReActivity;
import io.github.abdurazaaqmohammed.re.ui.FunctionDetailDialog;
import io.github.abdurazaaqmohammed.re.ui.CfgDialog;

/**
 * Native RE inspector page chrome (Wave F slice 1): toolbar navigation
 * description/height, open-file and tab-chip targets/selected state, the
 * SearchView query filtering the Overview rows, the migrated go-to-address
 * dialog, and (in the font test) tab/search restoration across recreation
 * with the app font applied to the programmatic labels and search input.
 *
 * <p>Launches go through the download-consent gate: on a device without the
 * Capstone/Ghidra libraries installed, entry shows a consent dialog whose
 * "continue without" button must be clicked before analysis proceeds with
 * the fallback Java decoder.
 */
@SdkSuppress(minSdkVersion = 29)
public class NativeReChromeInstrumentedTest {
    private final List<Activity> activities = new ArrayList<>();
    private Context context;
    private SharedPreferences prefs;
    private boolean hadFontPref;
    private String savedFontPref;
    private File workspace;
    private File staged;
    private File fontFile;

    @Before public void setUp() throws Exception {
        context = INSTRUMENTATION.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        hadFontPref = prefs.contains(AppFont.PREF_KEY);
        savedFontPref = prefs.getString(AppFont.PREF_KEY, null);
        // The main-chrome pass runs with the app font off; the font test
        // enables it explicitly at its recreation point.
        INSTRUMENTATION.runOnMainSync(() -> {
            assertTrue(prefs.edit().remove(AppFont.PREF_KEY).commit());
            AppFont.invalidate();
        });
        workspace = workspace();
        staged = elf(workspace, "libsample.so", 0x1000);
        fontFile = new File(workspace, "font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf");
             FileOutputStream output = new FileOutputStream(fontFile)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
        }
    }

    @After public void tearDown() {
        try {
            INSTRUMENTATION.runOnMainSync(() -> {
                for (int i = activities.size() - 1; i >= 0; i--) {
                    Activity activity = activities.get(i);
                    if (!activity.isDestroyed() && !activity.isFinishing()) {
                        activity.finish();
                    }
                }
            });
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
            if (workspace != null) delete(workspace);
        }
    }

    @Test public void mainChromeTabsSearchAndGoToDialog() throws Exception {
        NativeReActivity activity = launchAndAwaitLoaded();
        int tabCount = activity.getResources().getStringArray(R.array.native_re_tabs).length;

        // Heights are only meaningful once laid out; await the measured pass.
        awaitMain("Native RE chrome measured at 48dp", () -> {
            Toolbar toolbar = (Toolbar) field(activity, "toolbar");
            TextView open = findTextByText(activity.getWindow().getDecorView(),
                    activity.getString(R.string.native_re_open_file));
            ViewGroup strip = (ViewGroup) field(activity, "tabStrip");
            if (toolbar == null || open == null || strip == null) return false;
            if (toolbar.getHeight() < dp(48) || open.getHeight() < dp(48)) return false;
            if (strip.getChildCount() != tabCount) return false;
            for (int i = 0; i < strip.getChildCount(); i++) {
                if (strip.getChildAt(i).getHeight() < dp(48)) return false;
            }
            return true;
        });

        INSTRUMENTATION.runOnMainSync(() -> {
            Toolbar toolbar = (Toolbar) field(activity, "toolbar");
            assertNotNull("Toolbar present", toolbar);
            assertEquals(activity.getString(
                            androidx.appcompat.R.string.abc_action_bar_up_description),
                    String.valueOf(toolbar.getNavigationContentDescription()));
            assertTrue("Toolbar keeps a 48dp+ height", toolbar.getHeight() >= dp(48));

            TextView open = findTextByText(activity.getWindow().getDecorView(),
                    activity.getString(R.string.native_re_open_file));
            assertNotNull("Open-file button present", open);
            assertTrue("Open-file button keeps a 48dp target", open.getHeight() >= dp(48));

            ViewGroup strip = (ViewGroup) field(activity, "tabStrip");
            assertNotNull("Tab strip present", strip);
            assertEquals("One chip per native_re_tabs entry",
                    tabCount, strip.getChildCount());
            for (int i = 0; i < strip.getChildCount(); i++) {
                assertTrue("Tab chip " + i + " keeps a 48dp target",
                        strip.getChildAt(i).getHeight() >= dp(48));
                assertEquals("Only chip 0 starts selected (chip " + i + ")",
                        i == 0, strip.getChildAt(i).isSelected());
            }
        });

        clickTab(activity, 2);
        INSTRUMENTATION.runOnMainSync(() -> {
            assertEquals("selectedTab follows chip 2", 2,
                    ((Number) field(activity, "selectedTab")).intValue());
            ViewGroup strip = (ViewGroup) field(activity, "tabStrip");
            assertTrue("Rebuilt chip 2 selected", strip.getChildAt(2).isSelected());
            assertFalse("Rebuilt chip 0 not selected", strip.getChildAt(0).isSelected());
        });

        // Search filters the rows of the visible tab. The hardcoded
        // "Architecture" overview row title is the production filter text the
        // spec exercises, so return to Overview (chip 2's selection state was
        // asserted above) where that row exists and the baseline is >1.
        clickTab(activity, 0);
        awaitMain("Overview rows loaded",
                () -> adapter(activity).getItemCount() > 1);
        awaitMain("SearchView ready", () -> field(activity, "searchView") != null);
        int[] baseline = {0};
        INSTRUMENTATION.runOnMainSync(() -> {
            baseline[0] = adapter(activity).getItemCount();
            SearchView searchView = (SearchView) field(activity, "searchView");
            searchView.setQuery("Architecture", false);
        });
        awaitMain("Search filters overview rows",
                () -> adapter(activity).getItemCount() < baseline[0]);
        INSTRUMENTATION.runOnMainSync(() -> {
            int filtered = adapter(activity).getItemCount();
            assertTrue("Architecture query drops the row count (" + filtered
                    + " < " + baseline[0] + ")", filtered < baseline[0]);
            assertTrue("Architecture row itself still matches", filtered >= 1);
        });
        INSTRUMENTATION.waitForIdleSync();

        // Go-to dialog: migrated construction, positive affordance, Cancel.
        String gotoTitle = activity.getString(R.string.native_re_goto_address);
        INSTRUMENTATION.runOnMainSync(() ->
                invoke(activity, "gotoAddressDialog", new Class<?>[0]));
        View gotoDialog = pollGotoDialog(activity, 10_000);
        assertNotNull("Go-to dialog shown; windows=" + dumpDialogWindows(activity),
                gotoDialog);
        awaitMain("Go-to positive button measured 48dp", () -> {
            View button = gotoDialog.findViewById(android.R.id.button1);
            return button != null && button.getHeight() >= dp(48);
        });
        INSTRUMENTATION.runOnMainSync(() -> {
            TextInputLayout goField = fieldByHint(gotoDialog, gotoTitle);
            assertEquals("Go-to field hint", gotoTitle,
                    String.valueOf(goField.getHint()));
            TextView go = gotoDialog.findViewById(android.R.id.button1);
            assertNotNull("Go-to positive button", go);
            assertEquals(activity.getString(R.string.native_re_go),
                    go.getText().toString());
            assertTrue("Go-to positive button keeps a 48dp target",
                    go.getHeight() >= dp(48));
        });
        INSTRUMENTATION.runOnMainSync(() -> assertTrue("Cancel click handled",
                gotoDialog.findViewById(android.R.id.button2).performClick()));
        INSTRUMENTATION.waitForIdleSync();
        awaitMain("Go-to dialog gone after Cancel",
                () -> findGotoDialogOnce(activity) == null);

        // Reopen, enter the fixture entry address, click Go: the function
        // detail dialog for 0x1000 must appear as a second dialog window.
        INSTRUMENTATION.runOnMainSync(() ->
                invoke(activity, "gotoAddressDialog", new Class<?>[0]));
        View gotoAgain = pollGotoDialog(activity, 10_000);
        assertNotNull("Go-to dialog reopened; windows=" + dumpDialogWindows(activity),
                gotoAgain);
        INSTRUMENTATION.runOnMainSync(() -> {
            TextInputLayout goField = fieldByHint(gotoAgain, gotoTitle);
            assertNotNull("Go-to edit text", goField.getEditText());
            goField.getEditText().setText("1000");
        });
        INSTRUMENTATION.waitForIdleSync();
        INSTRUMENTATION.runOnMainSync(() -> assertTrue("Go click handled",
                gotoAgain.findViewById(android.R.id.button1).performClick()));
        INSTRUMENTATION.waitForIdleSync();

        View detail = pollSecondaryDialog(activity, 10_000);
        if (detail == null) {
            fail("FunctionDetail dialog did not appear after Go to 0x1000; windows="
                    + dumpDialogWindows(activity));
        }
        INSTRUMENTATION.runOnMainSync(() -> {
            TextView close = detail.findViewById(android.R.id.button1);
            assertNotNull("FunctionDetail positive button", close);
            assertEquals(activity.getString(R.string.native_re_close),
                    close.getText().toString());
        });
        INSTRUMENTATION.runOnMainSync(() -> assertTrue("Detail close click handled",
                detail.findViewById(android.R.id.button1).performClick()));
        INSTRUMENTATION.waitForIdleSync();
        awaitMain("FunctionDetail and go-to dialogs dismissed",
                () -> findSecondaryDialogOnce(activity) == null
                        && findGotoDialogOnce(activity) == null);
    }

    @Test public void appFontAndRestorationAcrossRecreation() throws Exception {
        NativeReActivity activity = launchAndAwaitLoaded();

        // Tab 2, then search on Overview (where the "Architecture" row
        // lives), then back to tab 2: recreation must restore tab 2 with
        // the Architecture query still applied.
        clickTab(activity, 2);
        clickTab(activity, 0);
        awaitMain("Overview rows loaded",
                () -> adapter(activity).getItemCount() > 1);
        awaitMain("SearchView ready", () -> field(activity, "searchView") != null);
        int[] baseline = {0};
        INSTRUMENTATION.runOnMainSync(() -> {
            baseline[0] = adapter(activity).getItemCount();
            ((SearchView) field(activity, "searchView")).setQuery("Architecture", false);
        });
        awaitMain("Search filters overview rows",
                () -> adapter(activity).getItemCount() < baseline[0]);

        clickTab(activity, 2);
        // Functions rows contain no "Architecture" match, so the filtered
        // count settling to 0 marks the functions rows as applied.
        awaitMain("Functions rows applied under the restored query",
                () -> adapter(activity).getItemCount() == 0);
        int[] preRecreateFiltered = {0};
        AtomicReference<String> searchState =
                new AtomicReference<>("(no search poll yet)");
        AtomicReference<String> preRecreateSearchState =
                new AtomicReference<>("(pre-recreate state not captured)");
        INSTRUMENTATION.runOnMainSync(() -> {
            preRecreateFiltered[0] = adapter(activity).getItemCount();
            assertEquals("Tab 2 selected before recreation", 2,
                    ((Number) field(activity, "selectedTab")).intValue());
            String preState = "pre-recreate " + describeSearchState(activity);
            preRecreateSearchState.set(preState);
            searchState.set(preState);
        });

        INSTRUMENTATION.runOnMainSync(() -> {
            assertTrue(prefs.edit()
                    .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit());
            AppFont.invalidate();
        });
        NativeReActivity recreated = recreate(activity);
        activities.add(recreated);
        handleDownloadGate(recreated);
        awaitLoaded(recreated);

        try {
            awaitMain("Search query restored as Architecture; last: "
                            + searchState.get(), () -> {
                try {
                    SearchView searchView = (SearchView) field(recreated, "searchView");
                    searchState.set("post-recreate poll: "
                            + describeSearchState(recreated));
                    return searchView != null
                            && "Architecture".contentEquals(searchView.getQuery());
                } catch (Throwable t) {
                    searchState.set("post-recreate poll threw: " + t);
                    return false;
                }
            });
        } catch (AssertionError awaitFailure) {
            fail("Search query restored as Architecture; last: " + searchState.get()
                    + " | " + preRecreateSearchState.get());
        }
        // Retained analysis means the functions rows are rebuilt under the
        // restored query; measure them unfiltered, then re-filter.
        INSTRUMENTATION.runOnMainSync(() -> ((SearchView) field(recreated, "searchView"))
                .setQuery("", false));
        awaitMain("Unfiltered functions rows after recreation",
                () -> adapter(recreated).getItemCount() > 0);
        int[] unfiltered = {0};
        INSTRUMENTATION.runOnMainSync(() -> {
            unfiltered[0] = adapter(recreated).getItemCount();
            ((SearchView) field(recreated, "searchView"))
                    .setQuery("Architecture", false);
        });
        awaitMain("Restored query still filters after recreation",
                () -> adapter(recreated).getItemCount() < unfiltered[0]);

        INSTRUMENTATION.runOnMainSync(() -> {
            assertEquals("selectedTab restored to 2", 2,
                    ((Number) field(recreated, "selectedTab")).intValue());
            assertEquals("Filtered count restored across recreation",
                    preRecreateFiltered[0], adapter(recreated).getItemCount());
            ViewGroup strip = (ViewGroup) field(recreated, "tabStrip");
            assertTrue("Chip 2 selected after recreation",
                    strip.getChildAt(2).isSelected());
            assertFalse("Chip 0 not selected after recreation",
                    strip.getChildAt(0).isSelected());

            Typeface font = AppFont.typeface(recreated);
            assertNotNull("Copied app font loaded", font);
            assertAppFont((TextView) field(recreated, "fileLabel"), "file label", font);
            assertAppFont((TextView) field(recreated, "status"), "status", font);
            SearchView searchView = (SearchView) field(recreated, "searchView");
            assertNotNull("SearchView present after recreation", searchView);
            TextView searchText = searchView.findViewById(
                    androidx.appcompat.R.id.search_src_text);
            assertNotNull("Search input text present", searchText);
            assertAppFont(searchText, "search input", font);
        });
    }

    /**
     * FunctionDetail dialog (Wave F slice 2): shared-builder chrome with the
     * app font on the meta/note/tab prose, monospace title/code retained, a
     * bounded scroll body, and Copy feeding the clipboard with the current
     * tab text. The synthetic function is one 240-insn block of nops; with
     * elf == null there is no decompile tab.
     */
    @Test public void functionDetailDialogChromeTabsCopyAndBounds() throws Exception {
        enableAppFont();
        NativeReActivity activity = launchAndAwaitLoaded();
        NativeAnalyzer.Function function = syntheticBigFunction();
        NativeAnalyzer.Result result = syntheticResult(function, function.instructionCount);

        INSTRUMENTATION.runOnMainSync(() ->
                FunctionDetailDialog.show(activity, function, result, null, null));
        View dialog = pollSecondaryDialog(activity, 10_000);
        assertNotNull("FunctionDetail dialog shown; windows=" + dumpDialogWindows(activity),
                dialog);

        Typeface font = AppFont.typeface(activity);
        assertNotNull("Copied app font loaded", font);

        // Meta line carries the app font; title and code stay monospace.
        String expectedMeta = activity.getString(R.string.native_re_function_meta,
                function.address, function.size, function.blocks.size(),
                function.instructionCount, "");
        awaitMain("FunctionDetail meta measured", () -> {
            TextView meta = findTextViewByExactText(dialog, expectedMeta);
            return meta != null && meta.getHeight() > 0;
        });
        String[] disassemblyText = {null};
        INSTRUMENTATION.runOnMainSync(() -> {
            TextView meta = findTextViewByExactText(dialog, expectedMeta);
            assertNotNull("Meta line present", meta);
            assertAppFont(meta, "function meta", font);
            assertEquals("Meta app typeface (NORMAL)",
                    Typeface.create(font, Typeface.NORMAL), meta.getTypeface());

            TextView title = findTextViewByExactText(dialog, "synth_big");
            assertNotNull("Title present", title);
            assertEquals("Title stays bold", Typeface.BOLD, title.getTypeface().getStyle());
            assertNotEquals("Title keeps monospace, not the app font",
                    Typeface.create(font, Typeface.BOLD), title.getTypeface());

            TextView code = findCodeTextView(dialog);
            assertNotNull("Disassembly code present", code);
            disassemblyText[0] = code.getText().toString();
            assertTrue("Disassembly shows synthetic insns",
                    disassemblyText[0] != null && disassemblyText[0].contains("nop"));
            assertNotEquals("Code keeps monospace, not the app font",
                    Typeface.create(font, Typeface.NORMAL), code.getTypeface());
        });
        assertNotNull("Disassembly captured", disassemblyText[0]);

        // Tabs: disassembly starts selected; both keep 48dp targets.
        String disasmLabel = activity.getString(R.string.native_re_disassembly);
        String pseudoLabel = activity.getString(R.string.native_re_pseudocode);
        awaitMain("FunctionDetail tabs measured at 48dp", () -> {
            Button disasm = findButtonIn(dialog, disasmLabel);
            Button pseudo = findButtonIn(dialog, pseudoLabel);
            return disasm != null && pseudo != null
                    && disasm.getHeight() >= dp(48) && pseudo.getHeight() >= dp(48);
        });
        INSTRUMENTATION.runOnMainSync(() -> {
            Button disasm = findButtonIn(dialog, disasmLabel);
            Button pseudo = findButtonIn(dialog, pseudoLabel);
            assertNotNull("Disassembly tab present", disasm);
            assertNotNull("Pseudocode tab present", pseudo);
            assertTrue("Disassembly tab starts selected", disasm.isSelected());
            assertFalse("Pseudocode tab starts unselected", pseudo.isSelected());
        });

        // Pseudocode tab: note appears carrying the app font, code text
        // changes, and the selected state moves to the pseudocode tab.
        INSTRUMENTATION.runOnMainSync(() -> assertTrue("Pseudocode tab click handled",
                findButtonIn(dialog, pseudoLabel).performClick()));
        INSTRUMENTATION.waitForIdleSync();
        String pseudoNote = activity.getString(R.string.native_re_pseudocode_note);
        awaitMain("Pseudocode note visible", () -> {
            TextView note = findTextViewByExactText(dialog, pseudoNote);
            return note != null && note.getVisibility() == View.VISIBLE;
        });
        String[] pseudocodeText = {null};
        INSTRUMENTATION.runOnMainSync(() -> {
            TextView note = findTextViewByExactText(dialog, pseudoNote);
            assertNotNull("Pseudocode note present", note);
            assertEquals("Pseudocode note visible", View.VISIBLE, note.getVisibility());
            assertAppFont(note, "pseudocode note", font);

            Button disasm = findButtonIn(dialog, disasmLabel);
            Button pseudo = findButtonIn(dialog, pseudoLabel);
            assertNotNull("Disassembly tab present after switch", disasm);
            assertNotNull("Pseudocode tab present after switch", pseudo);
            assertTrue("Pseudocode tab selected after click", pseudo.isSelected());
            assertFalse("Disassembly tab unselected after click", disasm.isSelected());

            TextView code = findCodeTextView(dialog);
            assertNotNull("Code present after tab switch", code);
            pseudocodeText[0] = code.getText().toString();
            assertNotEquals("Code text changed from disassembly",
                    disassemblyText[0], pseudocodeText[0]);
            assertTrue("Pseudocode names the synthetic function",
                    pseudocodeText[0] != null && pseudocodeText[0].contains("synth_big"));
            assertNotEquals("Code stays monospace after tab switch",
                    Typeface.create(font, Typeface.NORMAL), code.getTypeface());
        });
        assertNotNull("Pseudocode captured", pseudocodeText[0]);

        // Bounded dialog body, with the Copy action keeping a 48dp target.
        int screenHeightPx = activity.getResources().getDisplayMetrics().heightPixels;
        awaitMain("FunctionDetail dialog measured", () -> dialog.getHeight() > 0);
        INSTRUMENTATION.runOnMainSync(() ->
                assertTrue("Dialog bounded below screen height (" + dialog.getHeight()
                                + " < " + screenHeightPx + ")",
                        dialog.getHeight() < screenHeightPx));
        String copyLabel = activity.getString(R.string.native_re_copy);
        awaitMain("Copy action measured at 48dp", () -> {
            Button copy = findButtonIn(dialog, copyLabel);
            return copy != null && copy.isShown() && copy.getHeight() >= dp(48);
        });

        // Copy puts the current (pseudocode) code text on the clipboard.
        INSTRUMENTATION.runOnMainSync(() -> assertTrue("Copy click handled",
                findButtonIn(dialog, copyLabel).performClick()));
        INSTRUMENTATION.waitForIdleSync();
        INSTRUMENTATION.runOnMainSync(() -> {
            ClipboardManager clipboard = (ClipboardManager) context
                    .getSystemService(Context.CLIPBOARD_SERVICE);
            assertNotNull("Clipboard service", clipboard);
            ClipData clip = clipboard.getPrimaryClip();
            assertNotNull("Primary clip after Copy", clip);
            assertTrue("Primary clip has an item", clip.getItemCount() > 0);
            assertEquals("Clipboard holds the current code text",
                    pseudocodeText[0], String.valueOf(clip.getItemAt(0).getText()));
        });

        // Close via the positive button dismisses the dialog.
        INSTRUMENTATION.runOnMainSync(() -> {
            TextView close = dialog.findViewById(android.R.id.button1);
            assertNotNull("FunctionDetail positive button", close);
            assertEquals(activity.getString(R.string.native_re_close),
                    close.getText().toString());
            assertTrue("Close click handled", close.performClick());
        });
        INSTRUMENTATION.waitForIdleSync();
        awaitMain("FunctionDetail dialog dismissed",
                () -> findSecondaryDialogOnce(activity) == null);
    }

    /**
     * Cfg dialog (Wave F slice 2): shared-builder chrome with the app font on
     * the summary prose, monospace heading retained, a bounded graph frame,
     * Fit/DOT actions in the overflow row, and Close as the dialog's positive
     * button. The synthetic function is four 3-insn blocks each ending in
     * {@code ret}, which {@link CfgGraph#fromFunction} keys its leaders on.
     */
    @Test public void cfgDialogChromeDotAndBounds() throws Exception {
        enableAppFont();
        NativeReActivity activity = launchAndAwaitLoaded();
        NativeAnalyzer.Function function = syntheticCfgFunction();

        INSTRUMENTATION.runOnMainSync(() -> CfgDialog.show(activity, function));
        View dialog = pollGraphDialog(activity);
        assertNotNull("CFG dialog shown; windows=" + dumpDialogWindows(activity), dialog);

        Typeface font = AppFont.typeface(activity);
        assertNotNull("Copied app font loaded", font);

        String expectedSummary = CfgGraph.fromFunction(function).summary();
        awaitMain("CFG summary measured", () -> {
            TextView summary = findTextViewContaining(dialog, expectedSummary);
            return summary != null && summary.getHeight() > 0;
        });
        INSTRUMENTATION.runOnMainSync(() -> {
            TextView heading = findTextViewByExactText(dialog, "synth_big \u00B7 CFG");
            assertNotNull("CFG heading present", heading);
            assertEquals("Heading stays bold", Typeface.BOLD,
                    heading.getTypeface().getStyle());
            assertEquals("Heading follows the app font",
                    Typeface.create(font, Typeface.BOLD), heading.getTypeface());

            TextView summary = findTextViewContaining(dialog, expectedSummary);
            assertNotNull("CFG summary present", summary);
            assertAppFont(summary, "CFG summary", font);
        });

        String fitLabel = activity.getString(R.string.native_re_cfg_fit);
        String dotLabel = activity.getString(R.string.native_re_cfg_dot);
        awaitMain("CFG Fit/DOT measured at 48dp", () -> {
            Button fit = findButtonIn(dialog, fitLabel);
            Button dot = findButtonIn(dialog, dotLabel);
            return fit != null && dot != null
                    && fit.getHeight() >= dp(48) && dot.getHeight() >= dp(48);
        });

        // DOT copies the graphviz text to the clipboard.
        INSTRUMENTATION.runOnMainSync(() -> assertTrue("DOT click handled",
                findButtonIn(dialog, dotLabel).performClick()));
        INSTRUMENTATION.waitForIdleSync();
        INSTRUMENTATION.runOnMainSync(() -> {
            ClipboardManager clipboard = (ClipboardManager) context
                    .getSystemService(Context.CLIPBOARD_SERVICE);
            assertNotNull("Clipboard service", clipboard);
            ClipData clip = clipboard.getPrimaryClip();
            assertNotNull("Primary clip after DOT", clip);
            assertTrue("Primary clip has an item", clip.getItemCount() > 0);
            String text = String.valueOf(clip.getItemAt(0).getText());
            assertTrue("Clipboard holds DOT digraph", text.contains("digraph"));
            assertTrue("DOT names the synthetic function", text.contains("synth_big"));
        });

        INSTRUMENTATION.runOnMainSync(() -> {
            View close = ((ViewGroup) dialog.findViewById(R.id.graphCloseSlot)).getChildAt(0);
            assertTrue("Close keeps a 48dp target", close.getWidth() >= dp(48) && close.getHeight() >= dp(48));
            assertEquals(activity.getString(R.string.native_re_close), close.getContentDescription());
            assertTrue("Close click handled", close.performClick());
        });
        INSTRUMENTATION.waitForIdleSync();
        awaitMain("CFG dialog dismissed",
                () -> !dialog.isAttachedToWindow());
    }

    /**
     * NativeReRowAdapter rows (Wave F native slice 3): every row keeps a
     * 48dp target even without a subtitle (the Report mono rows are the
     * single-line defect case), non-mono titles and all subtitles carry
     * the app font, mono titles keep MONOSPACE, and returning to Overview
     * re-applies the app font on recycled holders.
     */
    @Test public void rowHeightsAndRowFontsAcrossMonoAndProseRows() throws Exception {
        enableAppFont();
        NativeReActivity activity = launchAndAwaitLoaded();
        Typeface font = AppFont.typeface(activity);
        assertNotNull("Copied app font loaded", font);

        // Overview is the default tab (selectedTab=0).
        awaitMain("Overview rows laid out",
                () -> adapter(activity).getItemCount() > 0 && rowsLaidOut(activity));
        INSTRUMENTATION.runOnMainSync(() -> {
            assertVisibleRowHeights(activity, "Overview");
            assertAppFont(firstRowTitle(activity), "first Overview row title", font);
            TextView subtitle = firstVisibleSubtitle(activity);
            assertNotNull("Subtitle-bearing Overview row present", subtitle);
            assertAppFont(subtitle, "first visible Overview subtitle", font);
        });

        // Report (chip 9): mono single-line rows built with null subtitles.
        clickTab(activity, 9);
        awaitMain("Report rows laid out",
                () -> adapter(activity).getItemCount() > 0 && rowsLaidOut(activity));
        INSTRUMENTATION.runOnMainSync(() -> {
            assertVisibleRowHeights(activity, "Report");
            TextView reportTitle = firstRowTitle(activity);
            assertNotNull("Report row title typeface", reportTitle.getTypeface());
            assertNotEquals("Report row keeps monospace, not the app font",
                    Typeface.create(font, Typeface.NORMAL),
                    reportTitle.getTypeface());
            assertEquals("Report row title style NORMAL (mono preserved)",
                    Typeface.NORMAL, reportTitle.getTypeface().getStyle());
        });

        // Back to Overview: recycled holders must get the app font again.
        clickTab(activity, 0);
        awaitMain("Overview rows laid out after Report",
                () -> adapter(activity).getItemCount() > 0 && rowsLaidOut(activity));
        INSTRUMENTATION.runOnMainSync(() -> {
            assertVisibleRowHeights(activity, "Overview after Report");
            assertAppFont(firstRowTitle(activity),
                    "first Overview row title after Report", font);
            TextView subtitle = firstVisibleSubtitle(activity);
            assertNotNull("Subtitle-bearing Overview row present after Report", subtitle);
            assertAppFont(subtitle, "first visible Overview subtitle after Report", font);
        });
    }

    /**
     * Localization slice (Wave F): the Overview row titles render from
     * {@code R.string} with the English values byte-identical to the former
     * hardcoded literals (the search tests filter on "Architecture"), a
     * sample of the new keys resolves to distinct zh-rCN text, and the CFG
     * dialog summary composed from the localized format still equals
     * {@link CfgGraph#summary()} under English.
     */
    @Test public void localizedRowTextRendersEnglishAndZhResources() throws Exception {
        NativeReActivity activity = launchAndAwaitLoaded();
        awaitMain("Overview rows laid out",
                () -> adapter(activity).getItemCount() > 0 && rowsLaidOut(activity));

        // EN render: a visible row title equals both the resource and the
        // former hardcoded literal.
        List<String> visibleTitles = new ArrayList<>();
        INSTRUMENTATION.runOnMainSync(() -> {
            RecyclerView list = rowList(activity);
            assertNotNull("Row list present", list);
            for (int i = 0; i < list.getChildCount(); i++) {
                TextView title = list.getChildAt(i).findViewById(android.R.id.text1);
                if (title != null && title.getText() != null) {
                    visibleTitles.add(title.getText().toString());
                }
            }
        });
        String architecture = activity.getString(R.string.native_re_fact_architecture);
        assertEquals("EN architecture value unchanged", "Architecture", architecture);
        assertTrue("Visible Overview titles include the architecture row: " + visibleTitles,
                visibleTitles.contains(architecture));
        assertTrue("Visible Overview titles include literal Architecture: " + visibleTitles,
                visibleTitles.contains("Architecture"));
        // Second fixture-stable row, via resources (title may scroll off, so
        // guard the English value invariance rather than visibility).
        assertEquals("EN file-size value unchanged", "File size",
                activity.getString(R.string.native_re_fact_file_size));
        assertEquals("EN functions value unchanged", "Functions",
                activity.getString(R.string.native_re_fact_functions));

        // ZH resources: a sample of new keys (plain, formatted, suffix)
        // resolves to distinct zh-rCN text with identical placeholders.
        io.github.abdurazaaqmohammed.i18n.LanguagePack zhPack;
        try (InputStream input = INSTRUMENTATION.getContext().getAssets().open("zh-rCN.json");
             java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream()) {
            io.github.abdurazaaqmohammed.util.io.FileUtils.copyFile(input, bytes);
            zhPack = io.github.abdurazaaqmohammed.i18n.LanguagePack.parse(bytes.toString("UTF-8"));
        }
        assertZhDiffers(activity, zhPack, R.string.native_re_fact_architecture);
        assertNotEquals("ZH architecture differs from EN literal", "Architecture",
                zhPack.string(context.getResources().getResourceEntryName(R.string.native_re_fact_architecture)));
        assertFormatZhDiffers(activity, zhPack, R.string.native_re_status_functions,
                new Object[]{7});
        assertFormatZhDiffers(activity, zhPack, R.string.native_re_functions_row_meta,
                new Object[]{240L, 3, 42});
        assertFormatZhDiffers(activity, zhPack, R.string.native_re_cfg_summary,
                new Object[]{4, 5, 1});
        assertZhDiffers(activity, zhPack, R.string.native_re_cfg_no_graph);
        assertFormatZhDiffers(activity, zhPack, R.string.native_re_string_xref_many,
                new Object[]{3});
        assertFormatZhDiffers(activity, zhPack, R.string.native_re_string_meta,
                new Object[]{"0x00001000", "0x00002000", 5});

        // CFG summary: the dialog composes the localized format from the
        // graph fields; in English it must reproduce CfgGraph.summary()
        // exactly (the slice-2 summary-by-content pattern).
        NativeAnalyzer.Function function = syntheticCfgFunction();
        CfgGraph graph = CfgGraph.fromFunction(function);
        String expectedSummary = activity.getString(R.string.native_re_cfg_summary,
                graph.nodes.size(), graph.edgeCount(), graph.backEdgeCount);
        assertEquals("EN cfg summary composition equals graph.summary()",
                graph.summary(), expectedSummary);
        INSTRUMENTATION.runOnMainSync(() -> CfgDialog.show(activity, function));
        View dialog = pollGraphDialog(activity);
        assertNotNull("CFG dialog shown; windows=" + dumpDialogWindows(activity), dialog);
        awaitMain("CFG localized summary measured", () -> {
            TextView summary = findTextViewByExactText(dialog, expectedSummary);
            return summary != null && summary.getHeight() > 0;
        });
        INSTRUMENTATION.runOnMainSync(() -> {
            TextView summary = findTextViewByExactText(dialog, expectedSummary);
            assertNotNull("CFG summary shows the localized composition", summary);
            assertEquals("CFG summary text", expectedSummary, summary.getText().toString());
            View close = ((ViewGroup) dialog.findViewById(R.id.graphCloseSlot)).getChildAt(0);
            assertNotNull("CFG positive button", close);
            assertTrue("Close click handled", close.performClick());
        });
        INSTRUMENTATION.waitForIdleSync();
        awaitMain("CFG dialog dismissed",
                () -> !dialog.isAttachedToWindow());
    }

    /**
     * Download-consent dialog (Wave F): deterministically force the prompt
     * (clear the loaded flag, delete the installed libraries), verify the
     * shared-builder chrome (app font on title/message/buttons, 48dp button
     * targets, exact size-labelled message), then click "Continue without"
     * and verify the fallback proceed path loads the analysis. The positive
     * (download) and BACK-cancel paths are intentionally not exercised here
     * (network/focus risks); their wiring is construction-identical.
     */
    @Test public void consentDialogChromeAndFallbackProceeds() throws Exception {
        Field capstoneLoadedField =
                NativeReLibraries.class.getDeclaredField("capstoneLoaded");
        capstoneLoadedField.setAccessible(true);
        boolean savedCapstoneLoaded = capstoneLoadedField.getBoolean(null);
        File nativeReDir = NativeReLibraries.installDirectory(context, io.github.abdurazaaqmohammed.re.NativeReFiles.chooseAbi(android.os.Build.SUPPORTED_ABIS));
        File parkedNativeRe = new File(nativeReDir.getParentFile(), nativeReDir.getName() + ".chrome-test");
        boolean parked = false;
        try {
            enableAppFont();
            INSTRUMENTATION.runOnMainSync(() -> {
                try {
                    capstoneLoadedField.setBoolean(null, false);
                } catch (IllegalAccessException e) {
                    throw new AssertionError(e);
                }
            });
            if (nativeReDir.exists()) {
                assertFalse("Native fixture backup starts empty", parkedNativeRe.exists());
                assertTrue("Park native files for consent testing", nativeReDir.renameTo(parkedNativeRe));
                parked = true;
            }
            assertFalse("Native RE libs not installed after cleanup",
                    NativeReLibraries.isInstalled(context));
            assertFalse("Capstone marked not loaded after forced clear",
                    NativeReLibraries.isCapstoneLoaded());

            // Manual launch: do not run the gate-click helper first, so the
            // consent dialog can be inspected before any click.
            NativeReActivity activity = (NativeReActivity) INSTRUMENTATION.startActivitySync(
                    NativeReActivity.intent(context, staged, staged, null, null)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            activities.add(activity);
            INSTRUMENTATION.waitForIdleSync();

            String expectedTitle = activity.getString(R.string.re_native_download_title);
            View consentPoll = null;
            long deadline = SystemClock.uptimeMillis() + 15_000;
            while (SystemClock.uptimeMillis() < deadline) {
                for (View root : ownedDialogRoots(activity)) {
                    TextView title = root.findViewById(androidx.appcompat.R.id.alertTitle);
                    if (title != null && title.getText() != null
                            && expectedTitle.contentEquals(title.getText())) {
                        consentPoll = root;
                        break;
                    }
                }
                if (consentPoll != null) break;
                SystemClock.sleep(100);
            }
            assertNotNull("Consent dialog shown; windows=" + dumpDialogWindows(activity),
                    consentPoll);
            final View dialog = consentPoll;
            assertFalse("Analysis has not proceeded before consent is answered",
                    isRetainedLoaded(activity));

            // Mirror io.github.abdurazaaqmohammed.re.NativeReFiles.chooseAbi(android.os.Build.SUPPORTED_ABIS) (private) for the exact
            // production size label: size / (1024.0 * 1024.0) == size / 1048576.0.
            String abi = NativeReFiles.chooseAbi(Build.SUPPORTED_ABIS);
            assertNotNull("Supported ABI for the consent size label", abi);
            String sizeLabel = String.format(Locale.US, "%.1f",
                    NativeReFiles.zipSizeForAbi(abi) / 1048576.0);
            String expectedMessage = activity.getString(
                    R.string.re_native_download_message, sizeLabel);
            Typeface font = AppFont.typeface(activity);
            assertNotNull("Copied app font loaded", font);

            awaitMain("Consent buttons measured at 48dp", () -> {
                Button positive = dialog.findViewById(android.R.id.button1);
                Button negative = dialog.findViewById(android.R.id.button2);
                return positive != null && negative != null
                        && positive.getHeight() >= dp(48)
                        && negative.getHeight() >= dp(48);
            });

            INSTRUMENTATION.runOnMainSync(() -> {
                TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
                assertNotNull("Consent title present", title);
                assertEquals("Consent title text", expectedTitle, title.getText().toString());
                assertAppFont(title, "consent title", font);

                TextView message = dialog.findViewById(android.R.id.message);
                assertNotNull("Consent message present", message);
                assertEquals("Consent message text", expectedMessage,
                        message.getText().toString());
                assertAppFont(message, "consent message", font);

                Button positive = dialog.findViewById(android.R.id.button1);
                Button negative = dialog.findViewById(android.R.id.button2);
                assertNotNull("Consent positive button present", positive);
                assertNotNull("Consent negative button present", negative);
                assertEquals("Consent positive label",
                        activity.getString(R.string.download), positive.getText().toString());
                assertEquals("Consent negative label",
                        activity.getString(R.string.re_native_continue_without),
                        negative.getText().toString());
                assertAppFont(positive, "consent positive button", font);
                assertAppFont(negative, "consent negative button", font);
                assertTrue("Consent positive button keeps a 48dp target",
                        positive.getHeight() >= dp(48));
                assertTrue("Consent negative button keeps a 48dp target",
                        negative.getHeight() >= dp(48));
                // Negative only: never trigger the download path.
                assertTrue("Continue without click handled", negative.performClick());
            });
            INSTRUMENTATION.waitForIdleSync();

            awaitMain("Consent dialog gone after Continue without", () -> {
                for (View root : ownedDialogRoots(activity)) {
                    TextView title = root.findViewById(androidx.appcompat.R.id.alertTitle);
                    if (title != null && title.getText() != null
                            && expectedTitle.contentEquals(title.getText())) {
                        return false;
                    }
                }
                return true;
            });
            // awaitLoaded does not click the gate itself, so the fallback
            // proceed above is the only gate handling this test performs.
            awaitLoaded(activity);
        } finally {
            if (parked) {
                delete(nativeReDir);
                assertTrue("Restore native files after consent testing", parkedNativeRe.renameTo(nativeReDir));
            }
            try {
                capstoneLoadedField.setBoolean(null, savedCapstoneLoaded);
            } catch (IllegalAccessException | RuntimeException ignored) {
                // Best-effort isolation restore; the field was accessible above.
            }
        }
    }

    private static void assertZhDiffers(Activity activity, io.github.abdurazaaqmohammed.i18n.LanguagePack zhPack, int resId) {
        String en = activity.getString(resId);
        String zh = zhPack.string(activity.getResources().getResourceEntryName(resId));
        assertFalse("ZH text non-empty for " + resId, zh.trim().isEmpty());
        assertNotEquals("ZH differs from EN for resource " + resId, en, zh);
    }

    private static void assertFormatZhDiffers(Activity activity, io.github.abdurazaaqmohammed.i18n.LanguagePack zhPack,
                                              int resId, Object[] args) {
        String en = activity.getString(resId, args);
        String zh = String.format(Locale.SIMPLIFIED_CHINESE, zhPack.string(activity.getResources().getResourceEntryName(resId)), args);
        assertFalse("ZH formatted text non-empty for " + resId, zh.trim().isEmpty());
        assertNotEquals("ZH formatted differs from EN for resource " + resId, en, zh);
    }

    // -------------------------------------------------------- dialog fixtures

    /** Enables the copied bundled font exactly like the recreation test. */
    private void enableAppFont() {
        INSTRUMENTATION.runOnMainSync(() -> {
            assertTrue(prefs.edit()
                    .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit());
            AppFont.invalidate();
        });
    }

    /** One 240-insn nop block at 0x1000, enough to overflow the scroll body. */
    private static NativeAnalyzer.Function syntheticBigFunction() {
        NativeAnalyzer.Function function = new NativeAnalyzer.Function(
                0x1000L, 240L * 4, "synth_big", "synth_big", false, false);
        NativeAnalyzer.BasicBlock block = new NativeAnalyzer.BasicBlock(0x1000L);
        for (int i = 0; i < 240; i++) {
            long address = 0x1000L + (long) i * 4;
            block.instructions.add(new DisasmInsn(address, 4, "nop"));
            block.end = address + 4;
        }
        function.blocks.add(block);
        function.instructionCount = block.instructions.size();
        return function;
    }

    /** Four blocks of nop/nop/ret; CfgGraph leaders follow each ret. */
    private static NativeAnalyzer.Function syntheticCfgFunction() {
        NativeAnalyzer.Function function = new NativeAnalyzer.Function(
                0x1000L, 48L, "synth_big", "synth_big", false, false);
        for (int b = 0; b < 4; b++) {
            long start = 0x1000L + (long) b * 12;
            NativeAnalyzer.BasicBlock block = new NativeAnalyzer.BasicBlock(start);
            block.instructions.add(new DisasmInsn(start, 4, "nop"));
            block.instructions.add(new DisasmInsn(start + 4, 4, "nop"));
            block.instructions.add(new DisasmInsn(start + 8, 4, "ret"));
            block.end = start + 12;
            function.blocks.add(block);
            function.instructionCount += block.instructions.size();
        }
        return function;
    }

    /**
     * Result's constructor is package-private to the disasm package, so the
     * fixture builds it reflectively; byAddress carries the synthetic
     * function exactly as the analyzer would publish it.
     */
    private static NativeAnalyzer.Result syntheticResult(NativeAnalyzer.Function function,
                                                         int instructionCount) throws Exception {
        Constructor<NativeAnalyzer.Result> constructor = NativeAnalyzer.Result.class
                .getDeclaredConstructor(List.class, List.class, Map.class,
                        int.class, int.class, boolean.class, List.class);
        constructor.setAccessible(true);
        return constructor.newInstance(List.of(function), List.<NativeAnalyzer.Xref>of(),
                Map.of(function.address, function), instructionCount,
                instructionCount * 4, false, List.<String>of());
    }

    private static TextView findTextViewByExactText(View root, String text) {
        for (TextView candidate : all(root, TextView.class)) {
            if (candidate.getText() != null && text.contentEquals(candidate.getText())) {
                return candidate;
            }
        }
        return null;
    }

    private static TextView findTextViewContaining(View root, String substring) {
        for (TextView candidate : all(root, TextView.class)) {
            if (candidate.getText() != null
                    && candidate.getText().toString().contains(substring)) {
                return candidate;
            }
        }
        return null;
    }

    /** The disassembly/pseudocode body: the non-button view holding L_1000. */
    private static TextView findCodeTextView(View root) {
        for (TextView candidate : all(root, TextView.class)) {
            if (candidate instanceof Button) continue;
            CharSequence text = candidate.getText();
            if (text != null && text.toString().contains("L_1000")) return candidate;
        }
        return null;
    }

    // ------------------------------------------------------------ launching

    private NativeReActivity launchAndAwaitLoaded() {
        NativeReActivity activity = (NativeReActivity) INSTRUMENTATION.startActivitySync(
                NativeReActivity.intent(context, staged, staged, null, null)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        activities.add(activity);
        INSTRUMENTATION.waitForIdleSync();
        handleDownloadGate(activity);
        awaitLoaded(activity);
        return activity;
    }

    private void awaitLoaded(NativeReActivity activity) {
        awaitMain("Native RE analysis complete", () -> {
            NativeReActivity.RetainedState state =
                    (NativeReActivity.RetainedState) field(activity, "retained");
            return state.loaded && !state.loading && state.error == null
                    && field(activity, "elf") != null
                    && !(Boolean) field(activity, "loading");
        });
    }

    /**
     * Entry gate: without the downloaded libraries the activity shows the
     * consent dialog before any analysis; click "continue without" to
     * proceed with the fallback Java decoder. Polls up to ~10s; if the
     * analysis is already loaded the gate has by definition passed (or was
     * skipped because the libraries are installed).
     */
    private void handleDownloadGate(NativeReActivity activity) {
        String label = activity.getString(R.string.re_native_continue_without);
        long deadline = SystemClock.uptimeMillis() + 10_000;
        while (SystemClock.uptimeMillis() < deadline) {
            Button decline = findButtonByText(label);
            if (decline != null) {
                final Button declineButton = decline;
                INSTRUMENTATION.runOnMainSync(() ->
                        assertTrue("Download-gate fallback click handled",
                                declineButton.performClick()));
                INSTRUMENTATION.waitForIdleSync();
                return;
            }
            if (isRetainedLoaded(activity)) return;
            SystemClock.sleep(100);
        }
    }

    private boolean isRetainedLoaded(NativeReActivity activity) {
        boolean[] loaded = {false};
        INSTRUMENTATION.runOnMainSync(() -> {
            NativeReActivity.RetainedState state =
                    (NativeReActivity.RetainedState) field(activity, "retained");
            loaded[0] = state != null && state.loaded && !state.loading
                    && state.error == null;
        });
        return loaded[0];
    }

    // ------------------------------------------------------------- dialogs

    private View pollGotoDialog(NativeReActivity activity, long timeoutMs) {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            View dialog = findGotoDialogOnce(activity);
            if (dialog != null) return dialog;
            SystemClock.sleep(100);
        }
        return null;
    }

    private View findGotoDialogOnce(NativeReActivity activity) {
        String title = activity.getString(R.string.native_re_goto_address);
        for (View root : ownedDialogRoots(activity)) {
            for (TextInputLayout field : all(root, TextInputLayout.class)) {
                if (field.getHint() != null && title.contentEquals(field.getHint())) {
                    return root;
                }
            }
        }
        return null;
    }

    private View pollGraphDialog(NativeReActivity activity) {
        long deadline = SystemClock.uptimeMillis() + 10000;
        do {
            for (View root : ownedDialogRoots(activity)) {
                if (root.findViewById(R.id.graphCanvasSlot) != null) return root;
            }
            SystemClock.sleep(50);
        } while (SystemClock.uptimeMillis() < deadline);
        return null;
    }

    private View pollSecondaryDialog(NativeReActivity activity, long timeoutMs) {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            View dialog = findSecondaryDialogOnce(activity);
            if (dialog != null) return dialog;
            SystemClock.sleep(100);
        }
        return null;
    }

    /** Any dialog window owned by this activity other than the go-to dialog. */
    private View findSecondaryDialogOnce(NativeReActivity activity) {
        String gotoTitle = activity.getString(R.string.native_re_goto_address);
        for (View root : ownedDialogRoots(activity)) {
            TextView title = root.findViewById(androidx.appcompat.R.id.alertTitle);
            if (title != null && title.getText() != null
                    && gotoTitle.contentEquals(title.getText())) continue;
            if (root.findViewById(android.R.id.button1) == null) continue;
            return root;
        }
        return null;
    }

    private List<View> ownedDialogRoots(NativeReActivity activity) {
        List<View> roots = new ArrayList<>();
        View activityDecor = activity.getWindow() == null
                ? null : activity.getWindow().peekDecorView();
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (root == activityDecor || !root.isShown()) continue;
            if (ownerActivity(root) != activity) continue;
            roots.add(root);
        }
        return roots;
    }

    private String dumpDialogWindows(NativeReActivity activity) {
        StringBuilder dump = new StringBuilder();
        for (View root : ownedDialogRoots(activity)) {
            TextView title = root.findViewById(androidx.appcompat.R.id.alertTitle);
            TextView positive = root.findViewById(android.R.id.button1);
            TextView negative = root.findViewById(android.R.id.button2);
            dump.append("[title=").append(title == null ? null : title.getText())
                    .append(", button1=")
                    .append(positive == null ? null : positive.getText())
                    .append(", button2=")
                    .append(negative == null ? null : negative.getText())
                    .append("] ");
        }
        return dump.length() == 0 ? "<no dialog windows>" : dump.toString();
    }

    // -------------------------------------------------------------- helpers

    private NativeReRowAdapter adapter(NativeReActivity activity) {
        return (NativeReRowAdapter) field(activity, "adapter");
    }

    private RecyclerView rowList(NativeReActivity activity) {
        return (RecyclerView) field(activity, "list");
    }

    /** True once the list has attached children that have been laid out. */
    private boolean rowsLaidOut(NativeReActivity activity) {
        RecyclerView list = rowList(activity);
        if (list == null || list.getChildCount() == 0) return false;
        for (int i = 0; i < list.getChildCount(); i++) {
            if (list.getChildAt(i).getHeight() <= 0) return false;
        }
        return true;
    }

    private void assertVisibleRowHeights(NativeReActivity activity, String role) {
        RecyclerView list = rowList(activity);
        assertNotNull(role + " row list present", list);
        assertTrue(role + " has laid-out rows", list.getChildCount() > 0);
        for (int i = 0; i < list.getChildCount(); i++) {
            assertTrue(role + " row " + i + " keeps a 48dp height (actual "
                            + list.getChildAt(i).getHeight() + "px < " + dp(48) + "px)",
                    list.getChildAt(i).getHeight() >= dp(48));
        }
    }

    private TextView firstRowTitle(NativeReActivity activity) {
        RecyclerView list = rowList(activity);
        assertNotNull("Row list present", list);
        assertTrue("Row list has a first row", list.getChildCount() > 0);
        TextView title = list.getChildAt(0).findViewById(android.R.id.text1);
        assertNotNull("First row title present", title);
        return title;
    }

    /** First visible row's subtitle (summary), or null when none is shown. */
    private TextView firstVisibleSubtitle(NativeReActivity activity) {
        RecyclerView list = rowList(activity);
        if (list == null) return null;
        for (int i = 0; i < list.getChildCount(); i++) {
            TextView subtitle = list.getChildAt(i).findViewById(android.R.id.summary);
            if (subtitle != null && subtitle.getVisibility() == View.VISIBLE) {
                return subtitle;
            }
        }
        return null;
    }

    /** Diagnostic snapshot for the search-restore await; safe on any failure. */
    private String describeSearchState(NativeReActivity activity) {
        try {
            SearchView searchView = (SearchView) field(activity, "searchView");
            Object queryField = field(activity, "searchQuery");
            NativeReRowAdapter currentAdapter =
                    (NativeReRowAdapter) field(activity, "adapter");
            return "searchView=" + (searchView == null ? "null" : "present")
                    + ", searchView.getQuery()='"
                    + (searchView == null ? "<null>" : searchView.getQuery())
                    + "', searchQueryField='" + queryField + "'"
                    + ", searchView.isIconified="
                    + (searchView == null ? "<null>" : searchView.isIconified())
                    + ", adapterCount="
                    + (currentAdapter == null ? "<null>" : currentAdapter.getItemCount())
                    + ", selectedTab="
                    + ((Number) field(activity, "selectedTab")).intValue();
        } catch (Throwable t) {
            return "describeSearchState threw " + t;
        }
    }

    private void clickTab(NativeReActivity activity, int index) {
        INSTRUMENTATION.runOnMainSync(() -> {
            ViewGroup strip = (ViewGroup) field(activity, "tabStrip");
            assertNotNull("Tab strip present", strip);
            assertTrue("Tab chip " + index + " exists", index < strip.getChildCount());
            assertTrue("Tab chip " + index + " click handled",
                    strip.getChildAt(index).performClick());
        });
        INSTRUMENTATION.waitForIdleSync();
    }

    private Button findButtonByText(String text) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            Button button = findButtonIn(root, text);
            if (button != null) return button;
        }
        return null;
    }

    private static Button findButtonIn(View view, String text) {
        if (view instanceof Button
                && ((Button) view).getText() != null
                && text.contentEquals(((Button) view).getText())) {
            return (Button) view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                Button found = findButtonIn(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static TextView findTextByText(View view, String text) {
        if (view == null) return null;
        if (view instanceof TextView
                && ((TextView) view).getText() != null
                && text.contentEquals(((TextView) view).getText())) {
            return (TextView) view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findTextByText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static TextInputLayout fieldByHint(View root, String hint) {
        for (TextInputLayout field : all(root, TextInputLayout.class)) {
            if (field.getHint() != null && hint.contentEquals(field.getHint())) {
                return field;
            }
        }
        throw new AssertionError("Field missing: " + hint);
    }

    /**
     * Same comparison as the other app-font dialog tests: {@code applyTo}
     * wraps the loaded font via {@code Typeface.create(font, style)}, and
     * the platform caches created typefaces, so equality holds per style.
     */
    private static void assertAppFont(TextView view, String role, Typeface font) {
        assertNotNull(role + " present", view);
        Typeface actual = view.getTypeface();
        assertNotNull(role + " typeface", actual);
        int style = actual.getStyle();
        assertEquals("App font applied to " + role,
                Typeface.create(font, style), actual);
    }

    private static Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof ContextWrapper) {
            if (owner instanceof Activity) return (Activity) owner;
            owner = ((ContextWrapper) owner).getBaseContext();
        }
        return owner instanceof Activity ? (Activity) owner : null;
    }

    private static <T extends View> List<T> all(View root, Class<T> type) {
        List<T> result = new ArrayList<>();
        if (type.isInstance(root)) result.add(type.cast(root));
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                result.addAll(all(group.getChildAt(i), type));
            }
        }
        return result;
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
