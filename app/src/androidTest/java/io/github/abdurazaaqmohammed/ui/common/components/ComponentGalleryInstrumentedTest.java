package io.github.abdurazaaqmohammed.ui.common.components;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.view.KeyEvent;
import android.view.inspector.WindowInspector;
import android.widget.CheckBox;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.filters.SdkSuppress;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.slider.Slider;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** Behavioral coverage for the debug-only shared-control reference page. */
public class ComponentGalleryInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private ComponentGalleryActivity activity;
    private String savedTheme;

    @Before
    public void setUp() {
        context = instrumentation.getTargetContext();
        assertTrue("Gallery tests require the isolated editorRegressionBuild",
                context.getPackageName().endsWith(".editorregression"));
        savedTheme = ThemeRegistry.getCurrentId(context);
    }

    @After
    public void tearDown() {
        instrumentation.runOnMainSync(() -> {
            if (activity != null) activity.finish();
            ThemeRegistry.setCurrentId(context, savedTheme);
        });
        activity = null;
        instrumentation.waitForIdleSync();
    }

    @Test
    @SdkSuppress(minSdkVersion = 29)
    public void galleryUsesMaterialControlsAndRealPopupSelection() {
        ComponentGalleryActivity screen = open();
        List<View> views = descendants(screen.getWindow().getDecorView());

        assertNotNull(firstExact(views, MaterialCheckBox.class));
        assertNotNull(firstExact(views, MaterialSwitch.class));
        assertNotNull(firstExact(views, Slider.class));
        assertFalse("No exact platform CheckBox on the reference page",
                firstExact(views, CheckBox.class) != null);
        assertFalse("No framework Spinner on the reference page",
                firstExact(views, Spinner.class) != null);

        TextInputLayout name = (TextInputLayout) screen.findTagged("gallery_name");
        TextInputLayout select = (TextInputLayout) screen.findTagged("gallery_select");
        assertNotNull(name);
        assertNotNull(select);
        assertEquals(TextInputLayout.BOX_BACKGROUND_OUTLINE, name.getBoxBackgroundMode());
        assertEquals(TextInputLayout.BOX_BACKGROUND_OUTLINE, select.getBoxBackgroundMode());
        assertNotNull("Exposed dropdown must expose an end icon", select.getEndIconDrawable());

        MaterialAutoCompleteTextView input = first(views, MaterialAutoCompleteTextView.class);
        assertNotNull(input);
        assertEquals("Exposed select must not accept typed input", InputType.TYPE_NULL, input.getInputType());

        chooseAdapterItem(input, 1);
        assertTrue("Popup selection must update the visible value",
                input.getText().toString().contains("long option"));
        assertEquals(1, screen.captureState().getInt("selection", -1));
        TextView state = (TextView) screen.findTagged("gallery_state");
        assertNotNull(state);
        assertTrue("Selection callback must update displayed state",
                state.getText().toString().contains("long option"));

        // Re-open after selection: every option must still be offered.
        instrumentation.runOnMainSync(input::showDropDown);
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> {
            assertNotNull("Adapter must be present", input.getAdapter());
            assertTrue("All options must remain available", input.getAdapter().getCount() >= 3);
        });
        instrumentation.runOnMainSync(input::dismissDropDown);
    }

    @Test
    public void keyboardCanToggleFocusedCheckControls() throws Exception {
        ComponentGalleryActivity screen = open();
        awaitKeyboardWindow(screen);
        // Older Instrumentation does not synchronize input transactions when
        // startActivitySync returns. Enter keyboard mode before choosing a target.
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_TAB);
        instrumentation.waitForIdleSync();
        MaterialCheckBox check = (MaterialCheckBox) screen.findTagged("gallery_checkbox");
        MaterialSwitch toggle = (MaterialSwitch) screen.findTagged("gallery_switch");
        for (android.widget.CompoundButton control : new android.widget.CompoundButton[]{check, toggle}) {
            boolean before = control.isChecked();
            int[] spaceActions = {0};
            instrumentation.runOnMainSync(() -> {
                control.setOnKeyListener((v, keyCode, event) -> {
                    if (keyCode == KeyEvent.KEYCODE_SPACE) {
                        if (event.getAction() == KeyEvent.ACTION_DOWN) spaceActions[0] |= 1;
                        if (event.getAction() == KeyEvent.ACTION_UP) spaceActions[0] |= 2;
                    }
                    return false;
                });
                control.setFocusableInTouchMode(true);
                assertTrue("Check control accepts keyboard focus", control.requestFocus());
                control.requestRectangleOnScreen(new Rect(0, 0, control.getWidth(), control.getHeight()), true);
            });
            instrumentation.waitForIdleSync();
            awaitKeyboardWindow(screen);
            awaitKeyboardTarget(control);
            instrumentation.runOnMainSync(() ->
                    assertTrue("Space is delivered to the selected check control", control.hasFocus()));
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_SPACE);
            instrumentation.waitForIdleSync();
            instrumentation.runOnMainSync(() -> {
                assertEquals("Space down and up reach the focused control", 3, spaceActions[0]);
                assertEquals("Space toggles the focused control", !before, control.isChecked());
                control.setOnKeyListener(null);
            });
        }
        assertNotNull("Icon action has a spoken label",
                screen.findTagged("gallery_icon").getContentDescription());
    }

    private void awaitKeyboardTarget(View control) {
        android.view.inputmethod.InputMethodManager input = (android.view.inputmethod.InputMethodManager)
                control.getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        assertNotNull(input);
        long deadline = android.os.SystemClock.uptimeMillis() + 5000;
        boolean[] ready = {false};
        do {
            // These calls flush the served-view handoff on the UI thread;
            // otherwise an old editor can consume only Space-down on API 27.
            instrumentation.runOnMainSync(() -> ready[0] = input.isActive(control)
                    && !input.isAcceptingText());
            if (ready[0]) return;
            android.os.SystemClock.sleep(20);
        } while (android.os.SystemClock.uptimeMillis() < deadline);
        assertTrue("Input method has handed keyboard input to the check control", ready[0]);
    }

    private void awaitKeyboardWindow(ComponentGalleryActivity screen) throws Exception {
        java.util.concurrent.CountDownLatch frames = new java.util.concurrent.CountDownLatch(1);
        instrumentation.runOnMainSync(() -> screen.getWindow().getDecorView()
                .postOnAnimation(() -> screen.getWindow().getDecorView()
                        .postOnAnimation(frames::countDown)));
        assertTrue("Gallery draws before key injection",
                frames.await(5, java.util.concurrent.TimeUnit.SECONDS));
        long deadline = android.os.SystemClock.uptimeMillis() + 5000;
        boolean[] focused = {false};
        do {
            instrumentation.runOnMainSync(() -> focused[0] = screen.hasWindowFocus());
            if (focused[0]) break;
            android.os.SystemClock.sleep(50);
        } while (android.os.SystemClock.uptimeMillis() < deadline);
        assertTrue("Gallery window receives injected keys", focused[0]);
    }

    @Test
    @SdkSuppress(minSdkVersion = 29)
    public void popupActionPreservesDraftAndShowsFeedback() {
        ComponentGalleryActivity screen = open();
        TextInputLayout name = (TextInputLayout) screen.findTagged("gallery_name");
        instrumentation.runOnMainSync(() -> {
            name.getEditText().setText("draft stays");
            screen.findTagged("gallery_apply").performClick();
            screen.findTagged("gallery_popup").performClick();
        });
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                ListView list = first(descendants(root), ListView.class);
                if (list == null || !list.isShown() || list.getAdapter() == null) continue;
                if (list.getAdapter().getCount() != 2) continue;
                View row = list.getChildAt(1 - list.getFirstVisiblePosition());
                assertNotNull("Popup row is displayed", row);
                assertTrue(list.performItemClick(row, 1, list.getAdapter().getItemId(1)));
                return;
            }
            throw new AssertionError("Displayed gallery popup not found");
        });
        instrumentation.waitForIdleSync();
        assertEquals("draft stays", screen.captureState().getString("name"));
        assertEquals("Nothing applied yet", screen.captureState().getString("applied"));
        TextView feedback = screen.findViewById(com.google.android.material.R.id.snackbar_text);
        assertNotNull("Popup action displays Snackbar", feedback);
        assertEquals("Dummy note cleared", feedback.getText().toString());
    }

    @Test
    public void applyValidatesInputAndClearsError() {
        ComponentGalleryActivity screen = open();
        TextInputLayout name = (TextInputLayout) screen.findTagged("gallery_name");
        MaterialButton apply = (MaterialButton) screen.findTagged("gallery_apply");
        assertNotNull(name);
        assertNotNull(apply);
        assertNotNull("Layout must expose its real editor", name.getEditText());

        instrumentation.runOnMainSync(apply::performClick);
        assertNotNull("Empty required value must show an error", name.getError());
        assertTrue("Invalid field must take focus", name.getEditText().hasFocus());

        instrumentation.runOnMainSync(() -> name.getEditText().setText("sample value"));
        instrumentation.runOnMainSync(apply::performClick);
        assertNull("Valid value must clear the error", name.getError());
        assertTrue(screen.captureState().getString("applied", "").contains("sample value"));
    }

    @Test
    @SdkSuppress(minSdkVersion = 29)
    public void dummyStateSurvivesActualActivityRecreation() {
        ComponentGalleryActivity screen = open();
        TextInputLayout name = (TextInputLayout) screen.findTagged("gallery_name");
        MaterialCheckBox check = (MaterialCheckBox) screen.findTagged("gallery_checkbox");
        TextInputLayout notes = (TextInputLayout) screen.findTagged("gallery_multiline");
        MaterialSwitch toggle = (MaterialSwitch) screen.findTagged("gallery_switch");
        Slider slider = (Slider) screen.findTagged("gallery_slider");
        assertNotNull(name);
        assertNotNull(check);
        assertNotNull(toggle);
        assertNotNull(slider);

        MaterialAutoCompleteTextView input = first(descendants(screen.getWindow().getDecorView()),
                MaterialAutoCompleteTextView.class);
        assertNotNull(input);
        instrumentation.runOnMainSync(() -> {
            name.getEditText().setText("kept value");
            notes.getEditText().setText("kept multiline\nsecond line");
            check.setChecked(false);
            toggle.setChecked(true);
            slider.setValue(7f); // programmatic: fromUser callback must not be required
        });
        chooseAdapterItem(input, 2);
        Bundle before = screen.captureState();
        assertEquals(7, before.getInt("slider", -1));

        Instrumentation.ActivityMonitor monitor =
                instrumentation.addMonitor(ComponentGalleryActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(screen::recreate);
            Activity recreated = monitor.waitForActivityWithTimeout(5000);
            assertNotNull("Recreation must produce a new activity", recreated);
            assertTrue("Recreated instance must differ", recreated != screen);
            instrumentation.waitForIdleSync();
            activity = (ComponentGalleryActivity) recreated;

            Bundle after = activity.captureState();
            assertEquals("kept value", after.getString("name"));
            assertEquals("kept multiline\nsecond line", after.getString("notes"));
            assertEquals(2, after.getInt("selection", -1));
            assertFalse(after.getBoolean("checked"));
            assertTrue(after.getBoolean("switched"));
            assertEquals(7, after.getInt("slider", -1));
        } finally {
            instrumentation.removeMonitor(monitor);
        }
    }

    @Test
    public void dialogCustomContentUsesThemedBuilderContext() {
        ComponentGalleryActivity screen = open();
        instrumentation.runOnMainSync(screen::showInputSample);
        instrumentation.waitForIdleSync();
        AlertDialog dialog = screen.lastDialog();
        assertNotNull(dialog);
        assertNotNull(dialog.getWindow());

        List<View> dialogViews = descendants(dialog.getWindow().getDecorView());
        TextInputLayout field = first(dialogViews, TextInputLayout.class);
        assertNotNull("Custom dialog content must be present", field);
        assertEquals(TextInputLayout.BOX_BACKGROUND_OUTLINE, field.getBoxBackgroundMode());
        int onSurface = MaterialColors.getColor(
                field.getContext(), com.google.android.material.R.attr.colorOnSurface, 0);
        assertFalse("Dialog content must resolve theme colors", onSurface == 0);

        instrumentation.runOnMainSync(dialog::dismiss);
    }

    @Test
    public void singleChoiceDialogStagesSelectionUntilApply() {
        ComponentGalleryActivity screen = open();
        TextInputLayout name = (TextInputLayout) screen.findTagged("gallery_name");
        assertNotNull(name);
        instrumentation.runOnMainSync(() -> name.getEditText().setText("keep me"));
        int originalSelection = screen.captureState().getInt("selection", -1);

        instrumentation.runOnMainSync(screen::showSingleChoiceSample);
        instrumentation.waitForIdleSync();
        final AlertDialog cancelDialog = screen.lastDialog();
        assertNotNull(cancelDialog);
        chooseDialogItem(cancelDialog, 2);
        instrumentation.runOnMainSync(() ->
                cancelDialog.getButton(android.content.DialogInterface.BUTTON_NEGATIVE).performClick());
        instrumentation.waitForIdleSync();

        assertEquals("Cancel must not change selection", originalSelection,
                screen.captureState().getInt("selection", -1));
        assertEquals("Cancel must not clear entered text", "keep me",
                name.getEditText().getText().toString());

        instrumentation.runOnMainSync(screen::showSingleChoiceSample);
        instrumentation.waitForIdleSync();
        AlertDialog dialog = screen.lastDialog();
        assertNotNull(dialog);
        chooseDialogItem(dialog, 1);
        instrumentation.runOnMainSync(() ->
                dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick());
        instrumentation.waitForIdleSync();

        assertEquals(1, screen.captureState().getInt("selection", -1));
        assertEquals("Apply must preserve unrelated text", "keep me",
                name.getEditText().getText().toString());
    }

    @Test
    public void captureGalleryScreenshotsInLightDarkAndBlack() throws Exception {
        String[] themeIds = {BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID, BuiltInThemes.BLACK_ID};
        String[] names = {"component_gallery_light.png", "component_gallery_dark.png", "component_gallery_black.png"};
        File dir = context.getExternalFilesDir(null);
        assertNotNull("External files dir must be available", dir);

        for (int i = 0; i < themeIds.length; i++) {
            final String themeId = themeIds[i];
            instrumentation.runOnMainSync(() -> ThemeRegistry.setCurrentId(context, themeId));
            instrumentation.waitForIdleSync();
            ComponentGalleryActivity screen = open();
            View decor = screen.getWindow().getDecorView();
            awaitLayout(decor);

            String base = names[i].replace(".png", "");
            savePng(decor, new File(dir, base + ".png"));

            ScrollView scroll = findScrollView(decor);
            assertNotNull("Gallery must use a ScrollView", scroll);
            instrumentation.runOnMainSync(() -> scroll.fullScroll(View.FOCUS_DOWN));
            instrumentation.waitForIdleSync();
            awaitLayout(decor);
            savePng(decor, new File(dir, base + "_bottom.png"));

            instrumentation.runOnMainSync(screen::finish);
            instrumentation.waitForIdleSync();
            activity = null;
        }
    }

    private ComponentGalleryActivity open() {
        Intent intent = new Intent(context, ComponentGalleryActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        activity = (ComponentGalleryActivity) instrumentation.startActivitySync(intent);
        instrumentation.waitForIdleSync();
        return activity;
    }

    /** Selects a row from the actual popup window, including Material's modal popup. */
    private void chooseAdapterItem(MaterialAutoCompleteTextView input, int position) {
        instrumentation.runOnMainSync(() -> {
            input.requestFocus();
            input.requestRectangleOnScreen(new Rect(0, 0, input.getWidth(), input.getHeight()), true);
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
                assertNotNull("Selected popup row must be laid out", row);
                assertTrue(list.performItemClick(row, position, list.getAdapter().getItemId(position)));
                return;
            }
            throw new AssertionError("Displayed dropdown ListView not found");
        });
        instrumentation.waitForIdleSync();
    }

    private void chooseDialogItem(AlertDialog dialog, int position) {
        instrumentation.runOnMainSync(() -> {
            ListView list = dialog.getListView();
            assertNotNull("Dialog choice list must be present", list);
            View row = list.getAdapter().getView(position, null, list);
            list.performItemClick(row, position, list.getAdapter().getItemId(position));
        });
        instrumentation.waitForIdleSync();
    }

    private void savePng(View view, File output) throws Exception {
        Bitmap bitmap = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        instrumentation.runOnMainSync(() -> view.draw(canvas));
        try (FileOutputStream stream = new FileOutputStream(output)) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream));
        }
        bitmap.recycle();
        assertTrue("Screenshot must be written: " + output, output.length() > 0);
    }

    private void awaitLayout(View view) {
        for (int attempt = 0; attempt < 20 && view.getWidth() <= 0; attempt++) {
            instrumentation.waitForIdleSync();
            Thread.yield();
        }
        assertTrue("Gallery decor must be laid out", view.getWidth() > 0 && view.getHeight() > 0);
    }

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

    private static <T> T firstExact(List<View> views, Class<T> type) {
        for (View view : views) if (view.getClass() == type) return type.cast(view);
        return null;
    }
}
