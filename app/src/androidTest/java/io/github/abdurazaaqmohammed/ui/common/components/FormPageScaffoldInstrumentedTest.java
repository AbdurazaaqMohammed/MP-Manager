package io.github.abdurazaaqmohammed.ui.common.components;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.ViewCompat;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;
import io.github.abdurazaaqmohammed.ui.common.components.gallery.FormReferenceActivity;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;

/**
 * Behavioral and rendered-layout coverage for {@link FormPageScaffold} through
 * the debug-only reference form.
 *
 * <p>Checks real validation/focus, Save/Cancel results, draft survival across
 * an actual activity recreation, and light/dark/black rendered captures at
 * 1.3x font scale with an RTL layout. All values are dummy sample data.
 */
@SdkSuppress(minSdkVersion = 30)
public class FormPageScaffoldInstrumentedTest {

    private static final String[] THEMES = {
            BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID, BuiltInThemes.BLACK_ID
    };
    private static final float REVIEW_FONT_SCALE = 1.3f;

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private FormReferenceActivity form;
    private ComponentGalleryActivity gallery;
    private String savedTheme;

    @Before
    public void setUp() {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        savedTheme = ThemeRegistry.getCurrentId(context);
    }

    @After
    public void tearDown() {
        closeForm();
        closeGallery();
        instrumentation.runOnMainSync(() -> {
            FormReferenceActivity.setReviewConfiguration(null);
            ComponentGalleryActivity.setReviewConfiguration(null);
            if (savedTheme != null) ThemeRegistry.setCurrentId(context, savedTheme);
        });
        instrumentation.waitForIdleSync();
    }

    @Test
    public void formLayoutAndValidationAcrossThemesAtRtlLargeFont() throws Exception {
        for (String theme : THEMES) {
            openForm(theme);
            assertFormLayout(theme);
            capturePages(theme + "_rtl_large");

            MaterialButton save = (MaterialButton) form.findTagged("form_save");
            TextInputLayout name = (TextInputLayout) form.findTagged("form_name");
            TextInputLayout count = (TextInputLayout) form.findTagged("form_count");
            assertNotNull(save);
            assertNotNull(name);
            assertNotNull(count);

            // Both required fields empty: Save must not finish or return a result.
            instrumentation.runOnMainSync(save::performClick);
            instrumentation.waitForIdleSync();
            awaitFrame();
            assertFalse("Invalid Save must not finish", form.isFinishing());
            assertNull("Invalid Save must not set a result", form.savedResult());
            assertNotNull("Empty name shows an error", name.getError());
            assertNotNull("Empty count shows an error", count.getError());
            assertTrue("First invalid field takes focus", name.getEditText().hasFocus());
            captureScreen(theme + "_rtl_large_error");

            // Only the lower field is still invalid: focus must move to it and
            // it must be scrolled fully into the window.
            instrumentation.runOnMainSync(() -> {
                name.getEditText().setText("Sample draft name");
                ScrollView scroll = findScrollView(form.getWindow().getDecorView());
                if (scroll != null) scroll.fullScroll(View.FOCUS_UP);
            });
            instrumentation.runOnMainSync(save::performClick);
            instrumentation.waitForIdleSync();
            awaitFrame();
            assertNull("Corrected field clears its stale error", name.getError());
            assertNotNull("Count still invalid", count.getError());
            assertFalse(form.isFinishing());
            assertTrue("Second invalid field takes focus", count.getEditText().hasFocus());
            Rect visible = new Rect();
            assertTrue("Invalid field is scrolled into view",
                    count.getEditText().getGlobalVisibleRect(visible) && visible.height() > 0);
            Rect toolbarRect = new Rect();
            Rect footerRect = new Rect();
            assertTrue(form.scaffold().toolbar().getGlobalVisibleRect(toolbarRect));
            assertTrue(form.findTagged("form_save").getGlobalVisibleRect(footerRect));
            assertTrue("Invalid field clears the toolbar", visible.top >= toolbarRect.bottom);
            assertTrue("Invalid field stays above the footer", visible.bottom <= footerRect.top);

            // Fill both required values and save: dummy result, no persistence.
            instrumentation.runOnMainSync(() -> count.getEditText().setText("12"));
            assertEquals("Filled capture must show the typed count", "12",
                    count.getEditText().getText().toString());
            captureScreen(theme + "_rtl_large_filled");
            instrumentation.runOnMainSync(save::performClick);
            instrumentation.waitForIdleSync();
            assertTrue("Valid Save finishes the form", form.isFinishing());
            assertEquals(Activity.RESULT_OK, form.lastResultCode());
            Intent result = form.savedResult();
            assertNotNull("Valid Save returns a result", result);
            assertEquals("Sample draft name", result.getStringExtra(FormReferenceActivity.EXTRA_NAME));
            assertEquals(12, result.getIntExtra(FormReferenceActivity.EXTRA_COUNT, -1));
            assertEquals("Standard",
                    result.getStringExtra(FormReferenceActivity.EXTRA_CATEGORY));
            assertTrue(result.getBooleanExtra(FormReferenceActivity.EXTRA_INCLUDE, false));
            Bundle extras = result.getExtras();
            assertNotNull(extras);
            assertEquals("Only dummy extras are returned", 5, extras.size());
            closeForm();
        }
    }

    @Test
    public void draftSurvivesRecreationAndCancelReturnsCanceled() throws Exception {
        openForm(BuiltInThemes.LIGHT_ID);
        TextInputLayout name = (TextInputLayout) form.findTagged("form_name");
        TextInputLayout note = (TextInputLayout) form.findTagged("form_note");
        TextInputLayout count = (TextInputLayout) form.findTagged("form_count");
        MaterialCheckBox include = (MaterialCheckBox) form.findTagged("form_include");
        TextInputLayout choice = (TextInputLayout) form.findTagged("form_choice");
        assertNotNull(name);
        assertNotNull(note);
        assertNotNull(count);
        assertNotNull(include);
        assertNotNull(choice);

        instrumentation.runOnMainSync(() -> {
            name.getEditText().setText("Kept name");
            note.getEditText().setText("First line\nSecond line");
            count.getEditText().setText("");
            include.setChecked(false);
        });
        chooseCategory((MaterialAutoCompleteTextView) choice.getEditText(), 2);

        // Produce a visible error, then recreate: draft and feedback must both
        // survive without the activity validating itself into a finished state.
        MaterialButton save = (MaterialButton) form.findTagged("form_save");
        instrumentation.runOnMainSync(save::performClick);
        instrumentation.waitForIdleSync();
        assertNotNull(count.getError());
        assertNull(name.getError());

        Instrumentation.ActivityMonitor monitor =
                instrumentation.addMonitor(FormReferenceActivity.class.getName(), null, false);
        try {
            final FormReferenceActivity previous = form;
            instrumentation.runOnMainSync(previous::recreate);
            Activity recreated = monitor.waitForActivityWithTimeout(5000);
            assertNotNull("Recreation must produce a new activity", recreated);
            assertTrue("Recreated instance must differ", recreated != previous);
            instrumentation.waitForIdleSync();
            form = (FormReferenceActivity) recreated;

            Bundle draft = form.captureDraft();
            assertEquals("Kept name", draft.getString("name"));
            assertEquals("First line\nSecond line", draft.getString("notes"));
            assertEquals("", draft.getString("count", "missing"));
            assertEquals(2, draft.getInt("choice", -1));
            assertFalse(draft.getBoolean("include", true));
            assertFalse("Check state restores from the explicit draft",
                    ((MaterialCheckBox) form.findTagged("form_include")).isChecked());
            assertTrue("Exposed selection restores its label",
                    ((MaterialAutoCompleteTextView)
                            ((TextInputLayout) form.findTagged("form_choice")).getEditText())
                            .getText().toString().contains("Compact"));
            assertNotNull("Validation feedback survives recreation",
                    ((TextInputLayout) form.findTagged("form_count")).getError());
            assertNull("No new error is invented on recreation",
                    ((TextInputLayout) form.findTagged("form_name")).getError());
            assertFalse("Recreation does not finish the form", form.isFinishing());
        } finally {
            instrumentation.removeMonitor(monitor);
        }

        // Cancel discards the draft and reports a canceled result.
        MaterialButton cancel = (MaterialButton) form.findTagged("form_cancel");
        instrumentation.runOnMainSync(cancel::performClick);
        instrumentation.waitForIdleSync();
        assertTrue("Cancel finishes the form", form.isFinishing());
        assertEquals(Activity.RESULT_CANCELED, form.lastResultCode());
        assertNull("Cancel returns no data", form.savedResult());

        // Up navigation follows the same discard path.
        closeForm();
        openForm(BuiltInThemes.DARK_ID);
        TextInputLayout upName = (TextInputLayout) form.findTagged("form_name");
        instrumentation.runOnMainSync(() -> upName.getEditText().setText("Discard me"));
        View navigation = navigationButton();
        assertNotNull("Toolbar exposes an up affordance", navigation);
        instrumentation.runOnMainSync(navigation::performClick);
        instrumentation.waitForIdleSync();
        assertTrue("Up navigation finishes the form", form.isFinishing());
        assertEquals(Activity.RESULT_CANCELED, form.lastResultCode());
        assertNull("Up navigation returns no data", form.savedResult());
    }

    @Test
    public void galleryToolbarMenuOpensFormReference() throws Exception {
        openGallery();
        assertNotNull(gallery.scaffold());
        assertNotNull("Form reference is registered in the gallery toolbar menu",
                gallery.scaffold().toolbar().getMenu()
                        .findItem(ComponentGalleryActivity.MENU_FORM_REFERENCE));

        Instrumentation.ActivityMonitor monitor =
                instrumentation.addMonitor(FormReferenceActivity.class.getName(), null, false);
        try {
            boolean[] dispatched = {false};
            instrumentation.runOnMainSync(() -> dispatched[0] =
                    gallery.scaffold().toolbar().getMenu().performIdentifierAction(
                            ComponentGalleryActivity.MENU_FORM_REFERENCE, 0));
            assertTrue("Toolbar menu action dispatches", dispatched[0]);
            Activity opened = monitor.waitForActivityWithTimeout(5000);
            assertNotNull("Gallery action opens the reference form", opened);
            assertTrue(opened instanceof FormReferenceActivity);
            instrumentation.waitForIdleSync();
            form = (FormReferenceActivity) opened;
            assertNotNull("Reference form uses the shared scaffold", form.scaffold());
            assertNotNull(form.findTagged("form_name"));
        } finally {
            instrumentation.removeMonitor(monitor);
        }
    }

    // ------------------------------------------------------------------
    // Layout assertions and rendered captures

    private void assertFormLayout(String theme) {
        FormPageScaffold scaffold = form.scaffold();
        assertNotNull(scaffold);
        int gutter = dp(16);
        assertEquals("Consistent content gutter", gutter, scaffold.content().getPaddingLeft());
        assertEquals("Consistent content gutter", gutter, scaffold.content().getPaddingRight());
        assertEquals("Form reference", String.valueOf(scaffold.toolbar().getTitle()));
        assertEquals("Page title is exposed to accessibility",
                "Form reference", String.valueOf(ViewCompat.getAccessibilityPaneTitle(scaffold.root())));
        assertNotNull("Up affordance has an icon", scaffold.toolbar().getNavigationIcon());
        assertNotNull("Up affordance has a spoken label",
                scaffold.toolbar().getNavigationContentDescription());

        TextInputLayout name = (TextInputLayout) form.findTagged("form_name");
        TextInputLayout note = (TextInputLayout) form.findTagged("form_note");
        TextInputLayout count = (TextInputLayout) form.findTagged("form_count");
        TextInputLayout choice = (TextInputLayout) form.findTagged("form_choice");
        TextInputLayout[] fields = {name, note, count, choice};
        int surface = color(com.google.android.material.R.attr.colorSurface);
        for (TextInputLayout field : fields) {
            assertNotNull("Missing form field in " + theme, field);
            assertEquals("Outlined field in " + theme, TextInputLayout.BOX_BACKGROUND_OUTLINE,
                    field.getBoxBackgroundMode());
            assertNotNull("Field exposes its editor", field.getEditText());
            assertTrue("Laid-out field in " + theme, field.getWidth() > 0 && field.getHeight() > 0);
            assertReadable(field.getEditText().getCurrentTextColor(), surface);
        }
        assertNotEquals("Field instances own distinct IDs", name.getId(), count.getId());
        assertNotEquals("Editors own distinct IDs",
                name.getEditText().getId(), count.getEditText().getId());

        View nameRow = (View) name.getParent();
        assertEquals("Form field rows keep extra error space", dp(16), nameRow.getPaddingBottom());
        TextView nameLabel = textView("Display name");
        assertNotNull("Field row label is present", nameLabel);
        assertTrue("Label sits above its field", nameLabel.getBottom() <= name.getTop());
        assertEquals("Row label points at the real editor",
                name.getEditText().getId(), nameLabel.getLabelFor());
        assertReadable(nameLabel.getCurrentTextColor(), surface);
        View countRow = (View) count.getParent();
        assertTrue("Rows do not overlap", countRow.getTop() >= nameRow.getBottom());

        for (String tag : new String[]{"form_save", "form_cancel"}) {
            TextView action = (TextView) form.findTagged(tag);
            assertNotNull("Missing action " + tag, action);
            assertTrue("Action touch target " + tag + " measured " + action.getHeight(),
                    action.getHeight() >= dp(48));
            assertNotNull(action.getLayout());
            for (int line = 0; line < action.getLineCount(); line++) {
                assertEquals("Action label is not truncated: " + tag, 0,
                        action.getLayout().getEllipsisCount(line));
            }
        }
        MaterialCheckBox include = (MaterialCheckBox) form.findTagged("form_include");
        assertTrue("Check row meets the touch target", include.getHeight() >= dp(48));
        assertReadable(include.getCurrentTextColor(), surface);

        int decorHeight = form.getWindow().getDecorView().getHeight();
        Rect footer = new Rect();
        assertTrue("Footer actions are visible", form.findTagged("form_save")
                .getGlobalVisibleRect(footer) && footer.bottom <= decorHeight);
    }

    private void capturePages(String name) throws Exception {
        View decor = form.getWindow().getDecorView();
        ScrollView scroll = findScrollView(decor);
        captureScreen(name + "_page0");
        if (scroll == null) return;
        int page = 1;
        while (page < 10) {
            int before = scroll.getScrollY();
            instrumentation.runOnMainSync(() -> scroll.scrollBy(0, Math.max(1, scroll.getHeight() * 4 / 5)));
            awaitFrame();
            if (before == scroll.getScrollY()) break;
            captureScreen(name + "_page" + page++);
        }
        instrumentation.runOnMainSync(() -> scroll.fullScroll(View.FOCUS_UP));
        awaitFrame();
    }

    /**
     * Compositor capture, so the review sees the actual rendered window.
     * Pending text/error/scroll changes must reach the compositor first or the
     * screenshot can show the preceding frame (or a just-cleared placeholder).
     */
    private void captureScreen(String name) throws Exception {
        awaitFrame();
        instrumentation.getUiAutomation().waitForIdle(250, 3000);
        Bitmap bitmap = instrumentation.getUiAutomation().takeScreenshot();
        assertNotNull("Rendered screen is available: " + name, bitmap);
        File dir = new File(context.getExternalFilesDir(null), "form_reference");
        assertTrue(dir.isDirectory() || dir.mkdirs());
        File output = new File(dir, name + ".png");
        try (FileOutputStream stream = new FileOutputStream(output)) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream));
        } finally {
            bitmap.recycle();
        }
        assertTrue("Screenshot must be written: " + output, output.length() > 0);
    }

    // ------------------------------------------------------------------
    // Fixture

    private void openForm(String theme) throws Exception {
        closeForm();
        closeGallery();
        Configuration review = new Configuration();
        review.fontScale = REVIEW_FONT_SCALE;
        review.setLocale(new Locale("ar"));
        instrumentation.runOnMainSync(() -> {
            FormReferenceActivity.setReviewConfiguration(review);
            ThemeRegistry.setCurrentId(context, theme);
        });
        form = (FormReferenceActivity) instrumentation.startActivitySync(
                new Intent(context, FormReferenceActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        awaitFrame();
        instrumentation.waitForIdleSync();
        assertEquals("Review font scale is scoped to the form", REVIEW_FONT_SCALE,
                form.getResources().getConfiguration().fontScale, 0.01f);
        assertEquals("Review layout is RTL", View.LAYOUT_DIRECTION_RTL,
                form.getWindow().getDecorView().getLayoutDirection());
        assertEquals(theme, ThemeRegistry.getCurrentId(context));
        boolean dark = (form.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        assertEquals("Theme applies its day/night mode", !BuiltInThemes.LIGHT_ID.equals(theme), dark);
    }

    private void openGallery() throws Exception {
        closeForm();
        closeGallery();
        instrumentation.runOnMainSync(() -> {
            ComponentGalleryActivity.setReviewConfiguration(null);
            ThemeRegistry.setCurrentId(context, BuiltInThemes.LIGHT_ID);
        });
        gallery = (ComponentGalleryActivity) instrumentation.startActivitySync(
                new Intent(context, ComponentGalleryActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        awaitFrame();
        instrumentation.waitForIdleSync();
    }

    private void chooseCategory(MaterialAutoCompleteTextView input, int position) {
        instrumentation.runOnMainSync(() -> {
            input.requestFocus();
            input.requestRectangleOnScreen(
                    new Rect(0, 0, input.getWidth(), input.getHeight()), true);
        });
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(input::showDropDown);
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                ListView list = first(descendants(root), ListView.class);
                if (list == null || !list.isShown() || list.getAdapter() == null) continue;
                if (list.getAdapter().getCount() != input.getAdapter().getCount()) continue;
                list.setSelection(position);
                View row = list.getChildAt(position - list.getFirstVisiblePosition());
                assertNotNull("Selected dropdown row is laid out", row);
                assertTrue(list.performItemClick(row, position,
                        list.getAdapter().getItemId(position)));
                return;
            }
            throw new AssertionError("Displayed form dropdown not found");
        });
        instrumentation.waitForIdleSync();
    }

    private void closeForm() {
        if (form == null) return;
        final FormReferenceActivity current = form;
        instrumentation.runOnMainSync(() -> {
            if (!current.isFinishing()) current.finish();
        });
        instrumentation.waitForIdleSync();
        form = null;
    }

    private void closeGallery() {
        if (gallery == null) return;
        final ComponentGalleryActivity current = gallery;
        instrumentation.runOnMainSync(() -> {
            if (!current.isFinishing()) current.finish();
        });
        instrumentation.waitForIdleSync();
        gallery = null;
    }

    @Nullable
    private View navigationButton() {
        String description = form.scaffold().toolbar().getNavigationContentDescription() == null
                ? "" : form.scaffold().toolbar().getNavigationContentDescription().toString();
        for (View view : descendants(form.getWindow().getDecorView())) {
            if (view.isClickable() && TextUtils.equals(description, view.getContentDescription())) {
                return view;
            }
        }
        return null;
    }

    private void awaitFrame() throws Exception {
        final Activity current = form != null ? form : gallery;
        assertNotNull("A reference activity is open", current);
        CountDownLatch drawn = new CountDownLatch(1);
        instrumentation.runOnMainSync(() -> current.getWindow().getDecorView()
                .postOnAnimation(() -> current.getWindow().getDecorView()
                        .postOnAnimation(drawn::countDown)));
        assertTrue("Frame completed", drawn.await(5, TimeUnit.SECONDS));
        instrumentation.waitForIdleSync();
    }

    private int color(int attribute) {
        return MaterialColors.getColor(form, attribute, Color.TRANSPARENT);
    }

    private int dp(int value) {
        return Math.round(value * form.getResources().getDisplayMetrics().density);
    }

    private void assertReadable(int foreground, int background) {
        assertTrue("Text contrast >= 4.5:1", ColorUtils.calculateContrast(foreground, background) >= 4.5);
    }

    private TextView textView(String text) {
        for (View view : descendants(form.getWindow().getDecorView())) {
            if (view instanceof TextView label && text.contentEquals(label.getText())) return label;
        }
        return null;
    }

    @Nullable
    private static ScrollView findScrollView(View root) {
        if (root instanceof ScrollView scroll) return scroll;
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                ScrollView found = findScrollView(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private static List<View> descendants(View root) {
        List<View> views = new ArrayList<>();
        collect(root, views);
        return views;
    }

    private static void collect(View view, List<View> out) {
        out.add(view);
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) collect(group.getChildAt(i), out);
        }
    }

    private static <T> T first(List<View> views, Class<T> type) {
        for (View view : views) if (type.isInstance(view)) return type.cast(view);
        return null;
    }
}
