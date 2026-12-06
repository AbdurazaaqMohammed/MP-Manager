package io.github.abdurazaaqmohammed.ui.common.components;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeProvider;
import android.widget.TextView;

import androidx.core.view.ViewCompat;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.slider.Slider;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;

/**
 * Keyboard and accessibility-node checks for the shared gallery.
 *
 * <p>Proves real TAB traversal and key activation (no synthetic performClick)
 * plus the spoken semantics produced by the scaffold/factories in light, dark
 * and black at 1.3x font scale with an RTL layout. This is not a TalkBack
 * acceptance test: it inspects the node information Android builds for each
 * focused view.
 */
@SdkSuppress(minSdkVersion = 30)
public class ComponentGalleryAccessibilityInstrumentedTest {

    private static final String[] THEMES = {
            BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID, BuiltInThemes.BLACK_ID
    };
    /** Tagged stops the keyboard must reach (labels are asserted separately). */
    private static final String[] REACHABLE = {
            "gallery_name", "gallery_multiline", "gallery_select", "gallery_checkbox",
            "gallery_switch", "gallery_slider", "gallery_icon",
            "gallery_apply", "gallery_dialogs", "gallery_popup", "gallery_close"
    };
    /** Untagged editor rows are still expected in the page order. */
    private static final String ERROR_FIELD_LABEL = "Field with error";
    /** BaseSlider exposes one virtual node per thumb, indexed by value. */
    private static final int SLIDER_THUMB_VIRTUAL_ID = 0;

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private ComponentGalleryActivity activity;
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
        close();
        instrumentation.runOnMainSync(() -> {
            ComponentGalleryActivity.setReviewConfiguration(null);
            if (savedTheme != null) ThemeRegistry.setCurrentId(context, savedTheme);
        });
        instrumentation.waitForIdleSync();
    }

    @Test
    public void tabTraversalAndSpokenSemanticsAcrossBuiltInThemes() throws Exception {
        for (String theme : THEMES) {
            open(theme);
            verifySpokenSemantics();
            verifyTabTraversal(theme);
        }
    }

    @Test
    public void keyboardActivationAcrossBuiltInThemes() throws Exception {
        for (String theme : THEMES) {
            open(theme);
            verifyKeyboardActivation();
        }
    }

    // ------------------------------------------------------------------
    // Fixture

    private void open(String theme) throws Exception {
        close();
        Configuration review = new Configuration();
        review.fontScale = 1.3f;
        review.setLocale(new Locale("ar"));
        instrumentation.runOnMainSync(() -> {
            ComponentGalleryActivity.setReviewConfiguration(review);
            ThemeRegistry.setCurrentId(context, theme);
        });
        activity = (ComponentGalleryActivity) instrumentation.startActivitySync(
                new Intent(context, ComponentGalleryActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        awaitFrame();
        await(activity::hasWindowFocus, "Gallery window receives input focus");
        assertEquals("Review font scale is scoped to the gallery", 1.3f,
                activity.getResources().getConfiguration().fontScale, 0.01f);
        assertEquals("Review layout is RTL", View.LAYOUT_DIRECTION_RTL,
                activity.getWindow().getDecorView().getLayoutDirection());
        assertEquals(theme, ThemeRegistry.getCurrentId(context));
    }

    private void close() {
        if (activity == null) return;
        instrumentation.runOnMainSync(activity::finish);
        instrumentation.waitForIdleSync();
        activity = null;
    }

    // ------------------------------------------------------------------
    // Node semantics

    private void verifySpokenSemantics() {
        MaterialCheckBox check = (MaterialCheckBox) activity.findTagged("gallery_checkbox");
        AccessibilityNodeInfo checkNode = node(check);
        assertNotNull("Checkbox exposes a node", checkNode);
        assertEquals("The row label must not replace the checkbox's own text",
                String.valueOf(check.getText()), text(checkNode));
        assertNull("Checkbox keeps its own spoken name", checkNode.getContentDescription());
        assertTrue("Checkbox reports its toggle state", checkNode.isCheckable());
        assertEquals(check.isChecked(), checkNode.isChecked());

        MaterialSwitch toggle = (MaterialSwitch) activity.findTagged("gallery_switch");
        AccessibilityNodeInfo switchNode = node(toggle);
        assertNotNull(switchNode);
        assertEquals(String.valueOf(toggle.getText()), text(switchNode));
        assertNull("Switch keeps its own spoken name", switchNode.getContentDescription());
        assertTrue(switchNode.isCheckable());

        // The dynamic readout used to carry a fixed content description, which
        // hid every value change from a screen reader.
        TextView state = (TextView) activity.findTagged("gallery_state");
        AccessibilityNodeInfo stateNode = node(state);
        assertNotNull(stateNode);
        assertNull("Live state is announced from its text, not a fixed description",
                stateNode.getContentDescription());
        assertTrue("State readout text is exposed: " + text(stateNode),
                text(stateNode).contains("Selection:"));
        assertEquals("State changes are announced politely",
                ViewCompat.ACCESSIBILITY_LIVE_REGION_POLITE,
                ViewCompat.getAccessibilityLiveRegion(state));

        Slider slider = (Slider) activity.findTagged("gallery_slider");
        assertEquals("Integer slider", String.valueOf(slider.getContentDescription()));
        // Material sliders keep the value/range on the virtual thumb node
        // (ExploreByTouchHelper), not on the host view node. Ask the provider
        // for the thumb node instead of weakening the semantics expectation.
        AccessibilityNodeInfo thumb = virtualNode(slider, SLIDER_THUMB_VIRTUAL_ID);
        assertEquals("android.widget.SeekBar", String.valueOf(thumb.getClassName()));
        assertTrue("Thumb carries the slider label: " + thumb.getContentDescription(),
                String.valueOf(thumb.getContentDescription()).startsWith("Integer slider"));
        assertTrue("Thumb announces the current value: " + thumb.getContentDescription(),
                String.valueOf(thumb.getContentDescription()).contains("3"));
        AccessibilityNodeInfo.RangeInfo range = thumb.getRangeInfo();
        assertNotNull("Keyboard/screen-reader users can read the slider range", range);
        assertEquals(0f, range.getMin(), 0.01f);
        assertEquals(10f, range.getMax(), 0.01f);
        assertEquals(3f, range.getCurrent(), 0.01f);
        boolean adjustsProgress = false;
        for (AccessibilityNodeInfo.AccessibilityAction action : thumb.getActionList()) {
            if (action.getId() == AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId()) {
                adjustsProgress = true;
                break;
            }
        }
        assertTrue("Thumb exposes progress adjustment", adjustsProgress);

        TextInputLayout name = (TextInputLayout) activity.findTagged("gallery_name");
        TextInputLayout error = fieldByHint(ERROR_FIELD_LABEL);
        assertNotNull(error);
        assertEquals("Name", String.valueOf(name.getHint()));
        TextView nameRowLabel = textView("Outlined text");
        assertNotNull("The row label is present", nameRowLabel);
        assertEquals("Field label points at the real editor",
                name.getEditText().getId(), nameRowLabel.getLabelFor());

        // Each factory instance must own distinct IDs; the XML templates are
        // reused per row and previously produced duplicate label targets.
        assertNotEquals(name.getId(), error.getId());
        assertNotEquals(name.getEditText().getId(), error.getEditText().getId());
        assertNotEquals(name.getId(),
                ((TextInputLayout) activity.findTagged("gallery_select")).getId());

        assertNotNull(activity.scaffold());
        assertEquals("Page pane title is exposed", "Component gallery",
                String.valueOf(ViewCompat.getAccessibilityPaneTitle(activity.scaffold().root())));

        View badge = activity.findTagged("gallery_badge");
        assertNotNull(badge);
        assertFalse("Decorative badge is not a keyboard stop", badge.isFocusable());
        View divider = activity.findTagged("gallery_divider");
        assertNotNull(divider);
        assertEquals("Decorative divider stays out of the accessibility tree",
                ViewCompat.IMPORTANT_FOR_ACCESSIBILITY_NO,
                ViewCompat.getImportantForAccessibility(divider));
    }

    // ------------------------------------------------------------------
    // Keyboard traversal

    private void verifyTabTraversal(String theme) {
        Set<View> stops = traverseWithTab();
        for (String tag : REACHABLE) {
            View tagged = activity.findTagged(tag);
            assertNotNull("Missing gallery sample: " + tag, tagged);
            assertTrue("TAB reaches " + tag + " in " + theme,
                    stops.contains(focusTarget(tagged)));
        }
        TextInputLayout error = fieldByHint(ERROR_FIELD_LABEL);
        assertNotNull("Error field row is present", error);
        assertTrue("TAB reaches the untagged error field",
                stops.contains(error.getEditText()));

        for (String tag : new String[]{"gallery_badge", "gallery_divider",
                "gallery_disabled_text", "gallery_disabled_checkbox",
                "gallery_disabled_switch", "gallery_disabled_slider"}) {
            View tagged = activity.findTagged(tag);
            assertNotNull(tagged);
            assertFalse("TAB skips " + tag + " in " + theme, stops.contains(tagged));
            if (tagged instanceof TextInputLayout) {
                assertFalse("TAB skips the disabled editor in " + theme,
                        stops.contains(((TextInputLayout) tagged).getEditText()));
            }
        }
        assertTrue("Every enabled control is reachable (" + stops.size() + " stops)",
                stops.size() >= REACHABLE.length + 1);
    }

    /** Real TAB presses through the window, starting on the name editor. */
    private Set<View> traverseWithTab() {
        // The first navigation key may be consumed to leave touch mode and/or
        // assign default focus, so prime the window before walking forward.
        sendKey(KeyEvent.KEYCODE_TAB);
        TextInputLayout name = (TextInputLayout) activity.findTagged("gallery_name");
        boolean[] focused = {false};
        instrumentation.runOnMainSync(() -> focused[0] = name.getEditText().requestFocus());
        assertTrue("Name editor accepts keyboard focus", focused[0]);
        instrumentation.waitForIdleSync();

        Set<View> stops = new LinkedHashSet<>();
        View start = activity.getCurrentFocus();
        assertNotNull("Keyboard focus is inside the page", start);
        assertEquals("Traversal starts on the name editor", name.getEditText(), start);
        stops.add(start);
        for (int i = 0; i < 24; i++) {
            sendKey(KeyEvent.KEYCODE_TAB);
            View focusedView = activity.getCurrentFocus();
            if (focusedView == null || !stops.add(focusedView)) break;
        }
        return stops;
    }

    // ------------------------------------------------------------------
    // Keyboard activation

    private void verifyKeyboardActivation() {
        // Leaves the activity in keyboard (non-touch) mode first.
        traverseWithTab();

        MaterialCheckBox check = (MaterialCheckBox) activity.findTagged("gallery_checkbox");
        boolean checkedBefore = check.isChecked();
        focus(check);
        sendKey(KeyEvent.KEYCODE_SPACE);
        assertEquals("Space toggles the focused checkbox", !checkedBefore, check.isChecked());
        assertTrue("The state readout follows keyboard input",
                stateText().contains("Checkbox: " + check.isChecked()));

        MaterialSwitch toggle = (MaterialSwitch) activity.findTagged("gallery_switch");
        boolean switchBefore = toggle.isChecked();
        focus(toggle);
        sendKey(KeyEvent.KEYCODE_SPACE);
        assertEquals("Space toggles the focused switch", !switchBefore, toggle.isChecked());
        assertTrue("The state readout follows the switch",
                stateText().contains("Switch: " + toggle.isChecked()));

        TextInputLayout selectLayout = (TextInputLayout) activity.findTagged("gallery_select");
        MaterialAutoCompleteTextView select =
                (MaterialAutoCompleteTextView) selectLayout.getEditText();
        int selectedBefore = activity.captureState().getInt("selection", -1);

        focus(select);
        sendKey(KeyEvent.KEYCODE_ENTER);
        assertTrue("Enter opens the exposed dropdown from the keyboard",
                select.isPopupShowing());
        sendKey(KeyEvent.KEYCODE_DPAD_DOWN);
        sendKey(KeyEvent.KEYCODE_DPAD_DOWN);
        sendKey(KeyEvent.KEYCODE_ENTER);
        await(() -> !select.isPopupShowing(), "Keyboard commit closes the dropdown");

        int selectedAfter = activity.captureState().getInt("selection", -1);
        assertTrue("Keyboard commit changes the dropdown value: " + selectedAfter,
                selectedAfter != selectedBefore && selectedAfter > 0);
        assertTrue("The committed value is visible in the field",
                select.getText().toString().contains("option"));
        assertTrue("The state readout follows the dropdown",
                stateText().contains(select.getText().toString()));
    }

    // ------------------------------------------------------------------
    // Helpers

    private void focus(View view) {
        boolean[] focused = {false};
        instrumentation.runOnMainSync(() -> focused[0] = view.requestFocus());
        assertTrue("View accepts keyboard focus", focused[0]);
        instrumentation.waitForIdleSync();
    }

    private void sendKey(int keyCode) {
        instrumentation.sendKeyDownUpSync(keyCode);
        instrumentation.waitForIdleSync();
    }

    private String stateText() {
        return ((TextView) activity.findTagged("gallery_state")).getText().toString();
    }

    private static View focusTarget(View tagged) {
        if (tagged instanceof TextInputLayout) {
            View editor = ((TextInputLayout) tagged).getEditText();
            if (editor != null) return editor;
        }
        return tagged;
    }

    private TextInputLayout fieldByHint(String hint) {
        for (View view : descendants(activity.getWindow().getDecorView())) {
            if (view instanceof TextInputLayout layout
                    && hint.contentEquals(layout.getHint() == null ? "" : layout.getHint())) {
                return layout;
            }
        }
        return null;
    }

    private TextView textView(String text) {
        for (View view : descendants(activity.getWindow().getDecorView())) {
            if (view instanceof TextView label && text.contentEquals(label.getText())) {
                return label;
            }
        }
        return null;
    }

    private AccessibilityNodeInfo node(View view) {
        AccessibilityNodeInfo[] info = new AccessibilityNodeInfo[1];
        instrumentation.runOnMainSync(() -> info[0] = view.createAccessibilityNodeInfo());
        return info[0];
    }

    /** Reads a child node from a view's virtual accessibility tree. */
    private AccessibilityNodeInfo virtualNode(View host, int virtualViewId) {
        AccessibilityNodeProvider provider = host.getAccessibilityNodeProvider();
        assertNotNull("View publishes virtual accessibility nodes", provider);
        AccessibilityNodeInfo[] info = new AccessibilityNodeInfo[1];
        instrumentation.runOnMainSync(() ->
                info[0] = provider.createAccessibilityNodeInfo(virtualViewId));
        assertNotNull("Virtual node " + virtualViewId + " exists", info[0]);
        return info[0];
    }

    private static String text(AccessibilityNodeInfo info) {
        return info.getText() == null ? "" : info.getText().toString();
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

    private void await(BooleanSupplier condition, String message) {
        long deadline = SystemClock.uptimeMillis() + 5000;
        while (SystemClock.uptimeMillis() < deadline) {
            boolean[] met = {false};
            instrumentation.runOnMainSync(() -> met[0] = condition.getAsBoolean());
            if (met[0]) return;
            try {
                awaitFrame();
            } catch (Exception e) {
                throw new AssertionError(message, e);
            }
        }
        assertTrue(message, false);
    }

    private void awaitFrame() throws Exception {
        CountDownLatch drawn = new CountDownLatch(1);
        instrumentation.runOnMainSync(() -> activity.getWindow().getDecorView()
                .postOnAnimation(() -> activity.getWindow().getDecorView()
                        .postOnAnimation(drawn::countDown)));
        assertTrue("Frame completed", drawn.await(5, TimeUnit.SECONDS));
        instrumentation.waitForIdleSync();
    }
}
