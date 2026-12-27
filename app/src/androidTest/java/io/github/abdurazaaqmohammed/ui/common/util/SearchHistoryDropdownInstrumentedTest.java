package io.github.abdurazaaqmohammed.ui.common.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;

import androidx.appcompat.view.ContextThemeWrapper;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.prefs.SearchHistoryHelper;
import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;

/**
 * Search-history dropdown (§8.59/§8.88): content built in the shared popup
 * overlay context, themed divider/surface, token row text
 * and delete/pin tints, 48dp delete target, LTR start alignment, delete flow
 * through the listener, and the MpFeedback empty-history branch.
 */
@SdkSuppress(minSdkVersion = 29)
public class SearchHistoryDropdownInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private ComponentGalleryActivity host;
    private View hostDecor;
    private View anchor;
    private int min48Px;

    @Before public void setUp() {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        min48Px = (int) (48 * context.getResources().getDisplayMetrics().density + 0.5f);
        host = (ComponentGalleryActivity) instrumentation.startActivitySync(
                new android.content.Intent(context, ComponentGalleryActivity.class)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                                | android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.runOnMainSync(() -> {
            hostDecor = host.getWindow().getDecorView();
            anchor = new View(host);
            float density = context.getResources().getDisplayMetrics().density;
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    (int) (120 * density), (int) (48 * density), Gravity.START);
            lp.topMargin = (int) (80 * density);
            ViewGroup content = host.findViewById(android.R.id.content);
            content.addView(anchor, lp);
        });
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() {
        if (host != null) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
    }

    @Test public void themedRowsDeleteFlowAndAlignment() throws Exception {
        List<SearchHistoryHelper.Item> items = new ArrayList<>(List.of(
                new SearchHistoryHelper.Item("alpha pinned query", true),
                new SearchHistoryHelper.Item("beta query", false)));
        AtomicReference<List<SearchHistoryHelper.Item>> changed = new AtomicReference<>();
        AtomicReference<String> selected = new AtomicReference<>();
        SearchHistoryDropdown.Listener listener = new SearchHistoryDropdown.Listener() {
            @Override public void onSelect(String query) {
                selected.set(query);
            }

            @Override public void onChanged(List<SearchHistoryHelper.Item> next) {
                changed.set(new ArrayList<>(next));
            }
        };
        instrumentation.runOnMainSync(
                () -> SearchHistoryDropdown.show(host, anchor, items, listener));

        View popup = pollPopup(15_000);
        assertNotNull("History popup shown", popup);
        ListView list = find(popup, ListView.class);
        assertNotNull("History list present", list);
        assertTrue("History list built in popup overlay context",
                list.getContext() instanceof ContextThemeWrapper);

        // Themed divider matches the outline-variant token.
        assertTrue("Divider is a color drawable", list.getDivider() instanceof ColorDrawable);
        int expectedDivider = MaterialColors.getColor(host,
                com.google.android.material.R.attr.colorOutlineVariant, 0x22000000);
        assertEquals("Divider uses colorOutlineVariant", expectedDivider,
                ((ColorDrawable) list.getDivider()).getColor());

        // Gravity.START alignment: popup start edge tracks the anchor's.
        int[] popupLoc = new int[2];
        int[] anchorLoc = new int[2];
        instrumentation.runOnMainSync(() -> {
            popup.getLocationOnScreen(popupLoc);
            anchor.getLocationOnScreen(anchorLoc);
        });
        assertTrue("Popup aligned to anchor start (popup=" + popupLoc[0]
                        + ", anchor=" + anchorLoc[0] + ")",
                Math.abs(popupLoc[0] - anchorLoc[0]) <= 2);

        // First row: pinned, token text color, themed pin/delete tints, 48dp delete.
        AtomicReference<View> firstRow = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> firstRow.set(rowAt(list, 0)));
        assertNotNull("First row laid out", firstRow.get());
        TextView rowText = findText(firstRow.get(), "alpha pinned query");
        assertNotNull("Row text present", rowText);
        assertTrue("History rows built in popup overlay context",
                rowText.getContext() instanceof ContextThemeWrapper);
        assertEquals("Row text uses colorOnSurface",
                MaterialColors.getColor(host, com.google.android.material.R.attr.colorOnSurface,
                        Color.BLACK),
                rowText.getCurrentTextColor());
        View delete = deleteViewOf(firstRow.get());
        assertNotNull("Delete view present", delete);
        assertTrue("Delete target >= 48dp wide: " + delete.getWidth(),
                delete.getWidth() >= min48Px);
        assertTrue("Delete target >= 48dp high: " + delete.getHeight(),
                delete.getHeight() >= min48Px);
        assertEquals("Delete tint uses colorOnSurfaceVariant",
                MaterialColors.getColor(host,
                        com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY),
                ((ImageView) delete).getImageTintList().getDefaultColor());
        ImageView pin = findPin(firstRow.get());
        assertNotNull("Pinned row shows a pin", pin);
        assertEquals("Pin tint uses colorPrimary first",
                MaterialColors.getColor(host, com.google.android.material.R.attr.colorPrimary,
                        0xFF2196F3),
                pin.getImageTintList().getDefaultColor());

        // Delete the pinned row: listener sees the remainder, popup stays.
        instrumentation.runOnMainSync(delete::performClick);
        instrumentation.waitForIdleSync();
        assertNotNull("onChanged fired after delete", changed.get());
        assertEquals(1, changed.get().size());
        assertEquals("beta query", changed.get().get(0).query);
        assertNotNull("Popup still showing with one item", pollPopup(5_000));

        // Delete the last row: popup dismisses.
        AtomicReference<View> lastDelete = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            View row = rowAt(list, 0);
            lastDelete.set(row == null ? null : deleteViewOf(row));
        });
        assertNotNull("Remaining row delete present", lastDelete.get());
        instrumentation.runOnMainSync(lastDelete.get()::performClick);
        instrumentation.waitForIdleSync();
        assertNull("Popup dismissed after last delete", pollPopup(10_000));
        assertNotNull("Final onChanged fired", changed.get());
        assertTrue("Final list empty", changed.get().isEmpty());
    }

    @Test public void emptyHistoryUsesFeedbackAndAttachSetsEndIcon() throws Exception {
        EditText input = new EditText(host);
        // Unknown key -> empty history -> feedback branch, no popup, no crash.
        instrumentation.runOnMainSync(() -> SearchHistoryDropdown.showForInput(
                host, anchor, input, "nonexistent_key_xyz", host, null));
        instrumentation.waitForIdleSync();
        assertNull("No popup for empty history", pollPopup(2_000));

        TextInputLayout box = new TextInputLayout(host);
        EditText field = new EditText(host);
        instrumentation.runOnMainSync(
                () -> SearchHistoryDropdown.attach(box, field, "key", host, null));
        assertNotNull("End icon drawable set", box.getEndIconDrawable());
        assertEquals(context.getString(R.string.history), box.getEndIconContentDescription());
    }

    private View pollPopup(long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (true) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (root == hostDecor || ownerActivity(root) != host) continue;
                if (find(root, ListView.class) != null) return root;
            }
            if (timeoutMs <= 0 || SystemClock.uptimeMillis() >= deadline) return null;
            Thread.sleep(200);
        }
    }

    private static View rowAt(ListView list, int position) {
        for (int i = 0; i < list.getChildCount(); i++) {
            View child = list.getChildAt(i);
            if (list.getPositionForView(child) == position) return child;
        }
        return null;
    }

    private View deleteViewOf(View row) {
        if (!(row instanceof ViewGroup group)) return null;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof ImageView image && child.getContentDescription() != null
                    && context.getString(R.string.delete).contentEquals(
                            child.getContentDescription())) {
                return image;
            }
        }
        return null;
    }

    private static ImageView findPin(View row) {
        if (!(row instanceof ViewGroup group)) return null;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof ImageView image && !(child instanceof android.widget.ImageButton)
                    && child.getContentDescription() != null) {
                return image;
            }
        }
        return null;
    }

    private static TextView findText(View view, String text) {
        if (view instanceof TextView textView && text.equals(textView.getText().toString())) {
            return textView;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static <T extends View> T find(View view, Class<T> type) {
        if (type.isInstance(view)) return type.cast(view);
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                T found = find(group.getChildAt(i), type);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static Activity ownerActivity(View root) {
        Context c = root.getContext();
        while (c instanceof android.content.ContextWrapper wrapper) {
            if (c instanceof Activity activity) return activity;
            c = wrapper.getBaseContext();
        }
        return c instanceof Activity activity ? activity : null;
    }
}
