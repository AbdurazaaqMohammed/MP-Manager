package io.github.abdurazaaqmohammed.ui.common.components;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeProvider;
import android.view.accessibility.AccessibilityWindowInfo;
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
import java.util.function.Predicate;

import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;

/**
 * Keyboard, node-semantics and service-boundary checks for the shared gallery.
 *
 * <p>Proves real TAB traversal and key activation (no synthetic performClick)
 * plus node semantics and UiAutomation service-tree focus/actions in light,
 * dark and black at 1.3x font scale with an RTL layout. UiAutomation temporarily
 * requests touch exploration for accessibility focus; no installed service is
 * enabled. This does NOT test TalkBack gestures or speech.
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
    private final List<AccessibilityNodeInfo> serviceNodes = new ArrayList<>();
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

    @Test
    public void serviceAccessibilityFocusAndActionsAcrossBuiltInThemes() throws Exception {
        UiAutomation automation = instrumentation.getUiAutomation();
        AccessibilityServiceInfo serviceInfo = automation.getServiceInfo();
        assertNotNull("UiAutomation supplies the test accessibility service", serviceInfo);
        int savedFlags = serviceInfo.flags;
        AccessibilityManager manager = context.getSystemService(AccessibilityManager.class);
        assertNotNull(manager);
        try {
            // View and ExploreByTouchHelper require touch exploration for real
            // accessibility focus, independently of input/keyboard focus.
            serviceInfo.flags |= AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
                    | AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
                    | AccessibilityServiceInfo.FLAG_REQUEST_TOUCH_EXPLORATION_MODE;
            automation.setServiceInfo(serviceInfo);
            awaitService(manager::isTouchExplorationEnabled,
                    "UiAutomation touch exploration is enabled");
            for (String theme : THEMES) {
                open(theme);
                verifyServiceAccessibility(automation, theme);
            }
        } finally {
            try {
                close();
            } finally {
                for (AccessibilityNodeInfo info : serviceNodes) info.recycle();
                serviceNodes.clear();
                serviceInfo.flags = savedFlags;
                automation.setServiceInfo(serviceInfo);
                boolean originallyRequestedTouchExploration = (savedFlags
                        & AccessibilityServiceInfo.FLAG_REQUEST_TOUCH_EXPLORATION_MODE) != 0;
                awaitService(() -> manager.isTouchExplorationEnabled()
                                == originallyRequestedTouchExploration,
                        "UiAutomation touch exploration is restored");
            }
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
    // Accessibility service navigation and activation

    private void verifyServiceAccessibility(UiAutomation automation, String theme) throws Exception {
        TextInputLayout name = (TextInputLayout) activity.findTagged("gallery_name");
        reveal(name.getEditText());
        // MpFields uses generated IDs, so discover its real editor by its
        // service-visible hint instead of constructing a local View node.
        AccessibilityNodeInfo editor = serviceNode(automation, "Name editor",
                info -> info.isEditable() && "Name".equals(String.valueOf(info.getHintText())));
        accessibilityFocus(automation, editor, null);
        String draft = "Service draft " + theme + " العربية";
        Bundle textArguments = new Bundle();
        textArguments.putCharSequence(
                AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, draft);
        assertTrue("Service can set editor text", editor.performAction(
                AccessibilityNodeInfo.ACTION_SET_TEXT, textArguments));
        awaitService(() -> editor.refresh() && draft.equals(text(editor)),
                "Service sees the edited text");
        await(() -> draft.equals(activity.captureState().getString("name")),
                "Editor action updates the live gallery draft");

        MaterialCheckBox check = (MaterialCheckBox) activity.findTagged("gallery_checkbox");
        reveal(check);
        String checkLabel = check.getText().toString();
        AccessibilityNodeInfo checkNode = serviceNode(automation, "Enabled checkbox",
                info -> info.isCheckable() && checkLabel.equals(text(info)));
        accessibilityFocus(automation, checkNode, editor);
        boolean checkedBefore = checkNode.isChecked();
        assertTrue("Service clicks the checkbox",
                checkNode.performAction(AccessibilityNodeInfo.ACTION_CLICK));
        awaitService(() -> checkNode.refresh() && checkNode.isChecked() != checkedBefore,
                "Service sees the toggled checkbox");
        await(() -> check.isChecked() != checkedBefore
                        && stateText().contains("Checkbox: " + !checkedBefore),
                "Checkbox service action updates the live control and state readout");

        MaterialSwitch toggle = (MaterialSwitch) activity.findTagged("gallery_switch");
        reveal(toggle);
        AccessibilityNodeInfo switchNode = serviceNode(automation, "Enabled switch",
                info -> info.isCheckable() && "Switch".equals(text(info)));
        accessibilityFocus(automation, switchNode, checkNode);
        boolean switchedBefore = switchNode.isChecked();
        assertTrue("Service clicks the switch",
                switchNode.performAction(AccessibilityNodeInfo.ACTION_CLICK));
        awaitService(() -> switchNode.refresh() && switchNode.isChecked() != switchedBefore,
                "Service sees the toggled switch");
        await(() -> toggle.isChecked() != switchedBefore
                        && stateText().contains("Switch: " + !switchedBefore),
                "Switch service action updates the live control and state readout");

        Slider slider = (Slider) activity.findTagged("gallery_slider");
        reveal(slider);
        AccessibilityNodeInfo thumb = serviceNode(automation, "Visible virtual slider thumb",
                info -> "android.widget.SeekBar".equals(String.valueOf(info.getClassName()))
                        && String.valueOf(info.getContentDescription()).startsWith("Integer slider")
                        && info.getRangeInfo() != null);
        accessibilityFocus(automation, thumb, switchNode);
        AccessibilityNodeInfo.RangeInfo range = thumb.getRangeInfo();
        assertNotNull(range);
        assertEquals(0f, range.getMin(), 0.01f);
        assertEquals(10f, range.getMax(), 0.01f);
        assertEquals(3f, range.getCurrent(), 0.01f);
        int setProgress = AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId();
        assertTrue("Service sees progress adjustment", hasAction(thumb, setProgress));
        Bundle progressArguments = new Bundle();
        progressArguments.putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE, 7f);
        assertTrue("Service adjusts the virtual thumb", thumb.performAction(
                setProgress, progressArguments));
        awaitService(() -> thumb.refresh() && thumb.getRangeInfo() != null
                        && Math.abs(thumb.getRangeInfo().getCurrent() - 7f) < 0.01f,
                "Service sees the updated slider range value");
        await(() -> Math.abs(slider.getValue() - 7f) < 0.01f
                        && stateText().contains("Slider: 7"),
                "Slider service action updates the live control and state readout");

        reveal(activity.findTagged("gallery_state"));
        AccessibilityNodeInfo state = serviceNode(automation, "Updated polite live region",
                info -> text(info).startsWith("Selection:")
                        && text(info).contains("Checkbox: " + !checkedBefore)
                        && text(info).contains("Switch: " + !switchedBefore)
                        && text(info).contains("Slider: 7"));
        assertEquals("Service sees the state readout's polite live region",
                View.ACCESSIBILITY_LIVE_REGION_POLITE, state.getLiveRegion());

        verifyServiceDialog(automation, thumb, draft);
    }

    private void verifyServiceDialog(UiAutomation automation, AccessibilityNodeInfo previous,
                                      String draft) throws Exception {
        reveal(activity.findTagged("gallery_dialogs"));
        AccessibilityNodeInfo dialogs = serviceNode(automation, "Dialogs action",
                info -> "Dialogs".equals(text(info)) && info.isClickable());
        accessibilityFocus(automation, dialogs, previous);
        // Accessibility focus can trigger scrolling/inset updates. Let those
        // settle, then act on the current service node rather than its snapshot.
        awaitFrame();
        automation.waitForIdle(200, 5000);
        dialogs = serviceNode(automation, "Focused Dialogs action after layout settles",
                info -> "Dialogs".equals(text(info)) && info.isClickable()
                        && info.isAccessibilityFocused());
        assertTrue("Focused Dialogs node remains current: " + dialogs,
                dialogs.refresh() && dialogs.isVisibleToUser() && dialogs.isEnabled()
                        && dialogs.isAccessibilityFocused()
                        && hasAction(dialogs, AccessibilityNodeInfo.ACTION_CLICK));
        int galleryWindow = dialogs.getWindowId();
        assertTrue("Service opens the dialog samples: " + dialogs,
                dialogs.performAction(AccessibilityNodeInfo.ACTION_CLICK));
        AccessibilityNodeInfo singleChoice = serviceNode(automation, "Single choice sample",
                info -> info.getWindowId() != galleryWindow
                        && "Single choice".equals(text(info))
                        && hasAction(info, AccessibilityNodeInfo.ACTION_CLICK));
        assertTrue("Service opens the staged choice dialog",
                singleChoice.performAction(AccessibilityNodeInfo.ACTION_CLICK));

        AccessibilityNodeInfo apply = serviceNode(automation, "Dialog Apply action",
                info -> info.getWindowId() != galleryWindow
                        && "android:id/button1".equals(info.getViewIdResourceName())
                        && "Apply".equals(text(info)) && info.isClickable());
        int dialogWindow = apply.getWindowId();
        awaitService(() -> {
            AccessibilityWindowInfo window = apply.getWindow();
            if (window == null) return false;
            try {
                return window.getType() == AccessibilityWindowInfo.TYPE_APPLICATION
                        && window.isActive() && window.isFocused();
            } finally {
                window.recycle();
            }
        }, "Choice dialog owns the active, focused application window");

        int selectionBefore = activity.captureState().getInt("selection", -1);
        AccessibilityNodeInfo choice = serviceNode(automation, "Third option draft choice",
                info -> info.getWindowId() == dialogWindow && info.isCheckable()
                        && "Third option".equals(text(info)));
        accessibilityFocus(automation, choice, null);
        assertFalse("The alternative starts unselected", choice.isChecked());
        assertTrue("Service stages a different selection",
                choice.performAction(AccessibilityNodeInfo.ACTION_CLICK));
        awaitService(() -> choice.refresh() && choice.isChecked(),
                "Service sees the checked draft choice");
        assertEquals("Staging must not commit the gallery selection", selectionBefore,
                activity.captureState().getInt("selection", -1));
        assertTrue("The choice retains accessibility focus until navigation",
                choice.refresh() && choice.isAccessibilityFocused());
        accessibilityFocus(automation, apply, choice);
        AccessibilityNodeInfo dialogRoot = automation.getRootInActiveWindow();
        assertNotNull("The dialog publishes an active service tree", dialogRoot);
        try {
            assertEquals("Accessibility focus is in the active dialog window", dialogWindow,
                    dialogRoot.getWindowId());
            AccessibilityNodeInfo focused = dialogRoot.findFocus(
                    AccessibilityNodeInfo.FOCUS_ACCESSIBILITY);
            try {
                assertEquals("The dialog tree identifies its focused action", apply, focused);
            } finally {
                if (focused != null) focused.recycle();
            }
        } finally {
            dialogRoot.recycle();
        }

        sendKey(KeyEvent.KEYCODE_BACK);
        await(() -> activity.lastDialog() != null && !activity.lastDialog().isShowing()
                        && activity.hasWindowFocus(),
                "Back dismisses the dialog and returns input to the gallery");
        awaitService(() -> {
            AccessibilityNodeInfo focused = automation.findFocus(
                    AccessibilityNodeInfo.FOCUS_ACCESSIBILITY);
            if (focused == null) return true;
            try {
                return focused.getWindowId() == galleryWindow;
            } finally {
                focused.recycle();
            }
        }, "The dismissed dialog no longer owns accessibility focus");
        assertEquals("Back discards the uncommitted choice", selectionBefore,
                activity.captureState().getInt("selection", -1));
        assertEquals("Back preserves text entered through the service", draft,
                activity.captureState().getString("name"));
        TextInputLayout name = (TextInputLayout) activity.findTagged("gallery_name");
        reveal(name.getEditText());
        AccessibilityNodeInfo editor = serviceNode(automation, "Preserved Name editor",
                info -> info.isEditable() && "Name".equals(String.valueOf(info.getHintText()))
                        && draft.equals(text(info)));
        assertEquals("Service tree returns to the gallery window", galleryWindow,
                editor.getWindowId());
        accessibilityFocus(automation, editor, null);
    }

    /** Scrolls only; all focus and activation in the service test use IPC nodes. */
    private void reveal(View view) throws Exception {
        assertNotNull("Gallery sample exists", view);
        instrumentation.runOnMainSync(() -> view.requestRectangleOnScreen(
                new Rect(0, 0, view.getWidth(), view.getHeight()), true));
        awaitFrame();
        await(() -> view.isShown() && view.getGlobalVisibleRect(new Rect()),
                "Gallery sample is inside the visible viewport");
    }

    private void accessibilityFocus(UiAutomation automation, AccessibilityNodeInfo target,
                                     AccessibilityNodeInfo previous) {
        assertTrue("Focus target is service-visible", target.refresh() && target.isVisibleToUser());
        if (target.isAccessibilityFocused()) {
            assertTrue(target.performAction(AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS));
            assertTrue(target.refresh());
        }
        assertTrue("Service offers accessibility focus",
                hasAction(target, AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS));
        assertTrue("Service moves accessibility focus",
                target.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS));
        awaitService(() -> {
            AccessibilityNodeInfo focused = automation.findFocus(
                    AccessibilityNodeInfo.FOCUS_ACCESSIBILITY);
            if (focused == null) return false;
            try {
                return target.equals(focused) && focused.isAccessibilityFocused();
            } finally {
                focused.recycle();
            }
        }, "findFocus(FOCUS_ACCESSIBILITY) identifies the requested service node");
        if (previous != null) {
            assertNotEquals("Navigation targets a different node", previous, target);
            awaitService(() -> previous.refresh() && !previous.isAccessibilityFocused(),
                    "The previous node relinquishes accessibility focus");
        }
    }

    private AccessibilityNodeInfo serviceNode(UiAutomation automation, String description,
                                              Predicate<AccessibilityNodeInfo> matches) {
        AccessibilityNodeInfo[] found = {null};
        awaitService(() -> {
            found[0] = findServiceNode(automation.getRootInActiveWindow(),
                    info -> context.getPackageName().equals(String.valueOf(info.getPackageName()))
                            && info.isVisibleToUser() && info.isEnabled() && matches.test(info));
            return found[0] != null;
        }, "Service-visible node: " + description);
        serviceNodes.add(found[0]);
        return found[0];
    }

    /** Consumes the supplied service node; the caller owns only a returned match. */
    private static AccessibilityNodeInfo findServiceNode(AccessibilityNodeInfo node,
                                                         Predicate<AccessibilityNodeInfo> matches) {
        if (node == null) return null;
        if (matches.test(node)) return node;
        try {
            for (int i = 0; i < node.getChildCount(); i++) {
                AccessibilityNodeInfo found = findServiceNode(node.getChild(i), matches);
                if (found != null) return found;
            }
            return null;
        } finally {
            node.recycle();
        }
    }

    private static boolean hasAction(AccessibilityNodeInfo node, int actionId) {
        for (AccessibilityNodeInfo.AccessibilityAction action : node.getActionList()) {
            if (action.getId() == actionId) return true;
        }
        return false;
    }

    /** Service IPC stays off the main thread, unlike the View-based await helper. */
    private void awaitService(BooleanSupplier condition, String message) {
        long deadline = SystemClock.uptimeMillis() + 5000;
        do {
            if (condition.getAsBoolean()) return;
            SystemClock.sleep(50);
        } while (SystemClock.uptimeMillis() < deadline);
        throw new AssertionError(message);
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
