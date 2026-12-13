package io.github.abdurazaaqmohammed.feature.re.ui;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.widget.SearchView;
import androidx.appcompat.widget.Toolbar;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;

import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

import static io.github.abdurazaaqmohammed.feature.re.ui.NativeReTestSupport.*;
import static org.junit.Assert.*;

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
