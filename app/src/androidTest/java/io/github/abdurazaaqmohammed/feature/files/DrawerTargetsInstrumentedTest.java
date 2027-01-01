package io.github.abdurazaaqmohammed.feature.files;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;
import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/**
 * Drawer touch-target conformance (§8.56/§8.57, §8.87): right-drawer header
 * actions and organize-mode row controls, sidebar section headers, and the
 * minimized-processes card rows all meet 48dp minimums. Programmatic minimized
 * rows are seeded via a silently parked gallery activity.
 */
public class DrawerTargetsInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainActivity activity;
    private ComponentGalleryActivity gallery;
    private DrawerLayout drawer;
    private SharedPreferences defaultPrefs;
    private Map<String, ?> defaultBefore;
    private int min48Px;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        min48Px = (int) (48 * context.getResources().getDisplayMetrics().density + 0.5f);

        // Same all-files grant pattern as NavigationRegressionTest.
        try (ParcelFileDescriptor descriptor = instrumentation.getUiAutomation().executeShellCommand(
                "appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
             InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            byte[] buffer = new byte[4096];
            while (input.read(buffer) != -1) { /* wait for appops */ }
        }

        defaultPrefs = PreferenceManager.getDefaultSharedPreferences(context);
        defaultBefore = new HashMap<>(defaultPrefs.getAll());
        instrumentation.runOnMainSync(() -> defaultPrefs.edit()
                .putBoolean("menu_edit_tip_seen_right_drawer", true)
                .putString(UiPrefs.MINIMIZED_MENU_SIDE_KEY, UiPrefs.MINIMIZED_MENU_LEFT)
                .putString(UiPrefs.MINIMIZED_DISPLAY_MODE_KEY, UiPrefs.MINIMIZED_DISPLAY_INDIVIDUAL)
                .commit());

        gallery = (ComponentGalleryActivity) instrumentation.startActivitySync(
                new Intent(context, ComponentGalleryActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.runOnMainSync(
                () -> MinimizedEditors.minimizeSilently(gallery, "Fixture editor"));

        activity = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        instrumentation.runOnMainSync(() -> drawer = activity.findViewById(R.id.drawer_layout));
        assertNotNull("Drawer layout present", drawer);
    }

    @After public void tearDown() {
        try {
            instrumentation.runOnMainSync(() -> {
                MinimizedEditors.closeAll();
                if (activity != null) activity.finish();
                if (gallery != null) gallery.finish();
            });
            instrumentation.waitForIdleSync();
        } finally {
            if (defaultBefore != null) {
                instrumentation.runOnMainSync(() -> restore(defaultPrefs, defaultBefore));
                instrumentation.waitForIdleSync();
            }
        }
    }

    @Test public void drawerAndMinimizedTargetsMeet48dp() throws Exception {
        // --- Right drawer -------------------------------------------------
        instrumentation.runOnMainSync(() -> drawer.openDrawer(GravityCompat.END, false));
        instrumentation.waitForIdleSync();
        settle();

        assertAtLeast48("Refresh header button",
                activity.findViewById(R.id.rightMenuRefreshButton));
        View editButton = activity.findViewById(R.id.rightMenuEditButton);
        assertAtLeast48("Edit header button", editButton);

        // Normal mode: checkbox-type entries show their MaterialCheckBox.
        View checkboxRow = pollRowWithVisibleControl(R.id.rightOptionCheckbox, 15_000);
        assertNotNull("Normal-mode checkbox row laid out", checkboxRow);
        View checkbox = checkboxRow.findViewById(R.id.rightOptionCheckbox);
        assertTrue("Checkbox minimum width >= 48dp: " + checkbox.getMinimumWidth(),
                checkbox.getMinimumWidth() >= min48Px);
        assertTrue("Checkbox minimum height >= 48dp: " + checkbox.getMinimumHeight(),
                checkbox.getMinimumHeight() >= min48Px);

        instrumentation.runOnMainSync(editButton::performClick);
        instrumentation.waitForIdleSync();
        settle();

        // Organize mode: ITEM rows swap checkbox/close for hide + drag.
        View organizeRow = pollRowWithVisibleControl(R.id.rightOptionCheckbox, 15_000);
        assertNotNull("Organize-mode item row laid out", organizeRow);
        assertAtLeast48("Organize row", organizeRow);
        assertTrue("Organize row accepts the hide action", organizeRow.isClickable());
        assertNotNull("Organize row names its action", organizeRow.getContentDescription());

        View footerHide = activity.findViewById(R.id.rightMenuPreferencesHideButton);
        assertNotNull("Footer hide button present", footerHide);
        if (footerHide.getVisibility() == View.VISIBLE) {
            assertAtLeast48("Footer hide button", footerHide);
        }

        // --- Left drawer: sidebar headers + minimized card ----------------
        instrumentation.runOnMainSync(() -> drawer.closeDrawer(GravityCompat.END, false));
        instrumentation.runOnMainSync(() -> drawer.openDrawer(GravityCompat.START, false));
        instrumentation.waitForIdleSync();
        settle();

        View headerToggle = pollSidebarToggle(15_000);
        assertNotNull("Sidebar section header laid out", headerToggle);
        assertAtLeast48("Sidebar section toggle", headerToggle);
        View headerRow = (View) headerToggle.getParent();
        assertTrue("Sidebar header minimum height >= 48dp: " + headerRow.getMinimumHeight(),
                headerRow.getMinimumHeight() >= min48Px);

        View card = pollMinimizedCard(15_000);
        assertNotNull("Minimized card visible in left drawer", card);
        ViewGroup container = card.findViewById(R.id.sidebarMinimizedContainer);
        assertNotNull("Minimized container present", container);

        TextView closeAll = findText(container,
                context.getString(R.string.minimized_close_all));
        assertNotNull("Close-all action present", closeAll);
        assertTrue("Close-all minimum height >= 48dp: " + closeAll.getMinimumHeight(),
                closeAll.getMinimumHeight() >= min48Px);

        // Rows follow the header inside the container.
        View row = null;
        for (int i = 0; i < container.getChildCount(); i++) {
            View child = container.getChildAt(i);
            if (child.findViewById(R.id.sidebarMinimizedContainer) == null
                    && findImageButtonByContentDescription(child, context.getString(R.string.close))
                    != null) {
                row = child;
                break;
            }
        }
        assertNotNull("Minimized item row present", row);
        assertTrue("Minimized row minimum height >= 48dp: " + row.getMinimumHeight(),
                row.getMinimumHeight() >= min48Px);
        assertAtLeast48("Minimized row close button",
                findImageButtonByContentDescription(row, context.getString(R.string.close)));
    }

    private void assertAtLeast48(String what, View view) {
        assertNotNull(what + " present", view);
        assertTrue(what + " width >= 48dp: " + view.getWidth() + "px < " + min48Px,
                view.getWidth() >= min48Px);
        assertTrue(what + " height >= 48dp: " + view.getHeight() + "px < " + min48Px,
                view.getHeight() >= min48Px);
    }

    private void assertLayoutAtLeast48(String what, View view) {
        assertNotNull(what + " present", view);
        ViewGroup.LayoutParams lp = view.getLayoutParams();
        assertTrue(what + " layout width >= 48dp: " + lp.width + "px < " + min48Px,
                lp.width >= min48Px);
        assertTrue(what + " layout height >= 48dp: " + lp.height + "px < " + min48Px,
                lp.height >= min48Px);
    }

    private View pollRowWithVisibleControl(int controlId, long timeoutMs)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<View> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                RecyclerView list = activity.findViewById(R.id.rightMenuList);
                if (list == null || list.getAdapter() == null) return;
                int count = Math.min(list.getAdapter().getItemCount(), 40);
                for (int i = 0; i < count && found.get() == null; i++) {
                    RecyclerView.ViewHolder holder = list.findViewHolderForAdapterPosition(i);
                    if (holder == null) continue;
                    View control = holder.itemView.findViewById(controlId);
                    if (control != null && (control.getVisibility() == View.VISIBLE
                            || (holder.itemView.isClickable() && holder.itemView.getContentDescription() != null
                            && holder.itemView.getContentDescription().toString().startsWith(
                                    activity.getString(R.string.hide) + ":")))) {
                        found.set(holder.itemView);
                    }
                }
            });
            if (found.get() != null) return found.get();
            Thread.sleep(200);
        }
        return null;
    }

    private View pollSidebarToggle(long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<View> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                RecyclerView list = activity.findViewById(R.id.sidebarList);
                if (list == null || list.getAdapter() == null) return;
                int count = Math.min(list.getAdapter().getItemCount(), 40);
                for (int i = 0; i < count && found.get() == null; i++) {
                    RecyclerView.ViewHolder holder = list.findViewHolderForAdapterPosition(i);
                    if (holder == null) continue;
                    View toggle = holder.itemView.findViewById(R.id.sidebarSectionToggle);
                    if (toggle != null) found.set(toggle);
                }
            });
            if (found.get() != null) return found.get();
            Thread.sleep(200);
        }
        return null;
    }

    private View pollMinimizedCard(long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<View> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                View card = activity.findViewById(R.id.sidebarMinimizedCard);
                if (card != null && card.getVisibility() == View.VISIBLE) found.set(card);
            });
            if (found.get() != null) return found.get();
            Thread.sleep(200);
        }
        return null;
    }

    private void settle() throws Exception {
        instrumentation.getUiAutomation().waitForIdle(500, 5000);
    }

    private static TextView findText(View view, String text) {
        if (view instanceof TextView textView && text.contentEquals(textView.getText())) {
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

    private static ImageButton findImageButtonByContentDescription(View view, String description) {
        if (view instanceof ImageButton button
                && button.getContentDescription() != null
                && description.contentEquals(button.getContentDescription())) {
            return button;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                ImageButton found = findImageButtonByContentDescription(
                        group.getChildAt(i), description);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void restore(SharedPreferences prefs, Map<String, ?> snapshot) {
        SharedPreferences.Editor edit = prefs.edit().clear();
        for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Boolean) edit.putBoolean(entry.getKey(), (Boolean) value);
            else if (value instanceof Integer) edit.putInt(entry.getKey(), (Integer) value);
            else if (value instanceof Long) edit.putLong(entry.getKey(), (Long) value);
            else if (value instanceof Float) edit.putFloat(entry.getKey(), (Float) value);
            else if (value instanceof String) edit.putString(entry.getKey(), (String) value);
            else if (value instanceof Set) {
                @SuppressWarnings("unchecked")
                Set<String> strings = (Set<String>) value;
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        edit.commit();
    }
}
