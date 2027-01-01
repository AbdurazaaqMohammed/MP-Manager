package io.github.abdurazaaqmohammed.ui.common.components;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.textfield.TextInputLayout;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.ThemeDialogs;

/** Dialog-window coverage; WindowInspector is available from API 29. */
@SdkSuppress(minSdkVersion = 29)
public class ThemeDialogsInstrumentedTest {
    private static final String PALETTE_PREF_KEY = "current_palette_v2";
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();

    @Test
    public void accentGridAppliesImmediatelyAndCustomPickerPreservesCancel() throws Exception {
        Context context = instrumentation.getTargetContext();
        assertTrue(context.getPackageName().endsWith(".editorregression"));
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        Map<String, ?> savedPrefs = new HashMap<>(prefs.getAll());
        String savedTheme = ThemeRegistry.getCurrentId(context);
        ComponentGalleryActivity screen = null;
        try {
            instrumentation.runOnMainSync(() -> {
                ThemeRegistry.setCurrentId(context, BuiltInThemes.LIGHT_ID);
                ThemeRegistry.applyAccentToPalette(context, null, 0);
            });
            prefs.edit().putInt(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY, 0xFF123456).commit();

            screen = launchGallery(context);
            final ComponentGalleryActivity first = screen;
            int basePrimary = color(first, com.google.android.material.R.attr.colorPrimary);
            instrumentation.runOnMainSync(() -> ThemeDialogs.showAccentChooser(first));
            instrumentation.waitForIdleSync();
            instrumentation.runOnMainSync(() -> {
                View root = dialogRoot(first.getWindow().getDecorView(), RecyclerView.class);
                View confirm = root.findViewById(android.R.id.button1);
                View cancel = root.findViewById(android.R.id.button2);
                assertTrue("Chooser shows no confirm button",
                        confirm == null || !confirm.isShown());
                assertTrue("Chooser shows no cancel button",
                        cancel == null || !cancel.isShown());
                RecyclerView grid = find(root, RecyclerView.class);
                assertNotNull(grid);
                assertEquals("Presets plus System and Custom", ThemeRegistry.ACCENT_PRESETS.length + 2,
                        grid.getAdapter().getItemCount());
                RecyclerView.ViewHolder follow = grid.findViewHolderForAdapterPosition(ThemeRegistry.ACCENT_PRESETS.length);
                assertNotNull("System swatch is laid out", follow);
                TextView followLabel = (TextView) ((ViewGroup) follow.itemView).getChildAt(1);
                assertEquals(context.getString(R.string.accent_follow_system),
                        followLabel.getText().toString());
                assertTrue("Current System option is highlighted", followLabel.getTypeface().isBold());
                RecyclerView.ViewHolder red = grid.findViewHolderForAdapterPosition(ThemeRegistry.ACCENT_PRESETS.length - 1);
                assertNotNull("Red swatch is laid out", red);
                TextView redLabel = (TextView) ((ViewGroup) red.itemView).getChildAt(1);
                assertEquals(context.getString(R.string.accent_preset_red),
                        redLabel.getText().toString());
            });

            clickGridItem(first, ThemeRegistry.ACCENT_PRESETS.length - 1);
            assertEquals("Tapping a swatch applies immediately",
                    "preset:Red", prefs.getString(ThemeRegistry.ACCENT_PREF_KEY, null));
            String savedPalette = prefs.getString(PALETTE_PREF_KEY, "");
            assertNotNull("Palette is persisted", savedPalette);
            assertTrue("Palette carries primary roles", savedPalette.contains("colorPrimary"));
            finish(first);
            screen = null;

            ComponentGalleryActivity redScreen = launchGallery(context);
            assertEquals("Red primary role applies to the activity", primaryRole(0xFFB3261E, redScreen),
                    color(redScreen, com.google.android.material.R.attr.colorPrimary));
            TextView apply = (TextView) redScreen.findTagged("gallery_apply");
            assertEquals("Red primary role reaches controls", primaryRole(0xFFB3261E, redScreen),
                    color(apply.getContext(), com.google.android.material.R.attr.colorPrimary));
            finish(redScreen);

            screen = launchGallery(context);
            final ComponentGalleryActivity second = screen;
            instrumentation.runOnMainSync(() -> ThemeDialogs.showAccentChooser(second));
            instrumentation.waitForIdleSync();
            instrumentation.runOnMainSync(() -> {
                View root = dialogRoot(second.getWindow().getDecorView(), RecyclerView.class);
                RecyclerView grid = find(root, RecyclerView.class);
                RecyclerView.ViewHolder red = grid.findViewHolderForAdapterPosition(ThemeRegistry.ACCENT_PRESETS.length - 1);
                assertNotNull(red);
                TextView redLabel = (TextView) ((ViewGroup) red.itemView).getChildAt(1);
                assertTrue("Selected preset is highlighted", redLabel.getTypeface().isBold());
            });

            clickGridItem(second, ThemeRegistry.ACCENT_PRESETS.length);
            assertNull("System restores the theme palette",
                    prefs.getString(ThemeRegistry.ACCENT_PREF_KEY, null));
            finish(second);
            screen = null;

            ComponentGalleryActivity followScreen = launchGallery(context);
            assertEquals("System restores the theme primary", basePrimary,
                    color(followScreen, com.google.android.material.R.attr.colorPrimary));
            finish(followScreen);

            screen = launchGallery(context);
            final ComponentGalleryActivity third = screen;
            instrumentation.runOnMainSync(() -> ThemeDialogs.showAccentChooser(third));
            instrumentation.waitForIdleSync();
            clickGridItem(third, ThemeRegistry.ACCENT_PRESETS.length + 1);
            instrumentation.runOnMainSync(() -> {
                View root = dialogRoot(third.getWindow().getDecorView(), TextInputLayout.class);
                TextInputLayout field = find(root, TextInputLayout.class);
                assertNotNull(field);
                assertEquals(TextInputLayout.BOX_BACKGROUND_OUTLINE, field.getBoxBackgroundMode());
                assertEquals("#123456", field.getEditText().getText().toString());
                field.getEditText().setText("#ABCDEF");
                root.findViewById(android.R.id.button2).performClick();
            });
            instrumentation.waitForIdleSync();
            assertNull("Cancel preserves the System selection",
                    prefs.getString(ThemeRegistry.ACCENT_PREF_KEY, null));
            assertEquals("Cancel preserves the last custom color", 0xFF123456,
                    prefs.getInt(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY, 0));

            instrumentation.runOnMainSync(() -> ThemeDialogs.showAccentChooser(third));
            instrumentation.waitForIdleSync();
            clickGridItem(third, ThemeRegistry.ACCENT_PRESETS.length + 1);
            instrumentation.runOnMainSync(() -> {
                View root = dialogRoot(third.getWindow().getDecorView(), TextInputLayout.class);
                TextInputLayout field = find(root, TextInputLayout.class);
                assertNotNull(field);
                field.getEditText().setText("#ABCDEF");
                root.findViewById(android.R.id.button1).performClick();
            });
            instrumentation.waitForIdleSync();
            assertEquals("custom", prefs.getString(ThemeRegistry.ACCENT_PREF_KEY, null));
            assertEquals(0xFFABCDEF, prefs.getInt(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY, 0));
            finish(third);
            screen = null;

            ComponentGalleryActivity customScreen = launchGallery(context);
            assertEquals("Custom primary role applies", primaryRole(0xFFABCDEF, customScreen),
                    color(customScreen, com.google.android.material.R.attr.colorPrimary));
            finish(customScreen);
        } finally {
            ComponentGalleryActivity remaining = screen;
            instrumentation.runOnMainSync(() -> {
                if (remaining != null && !remaining.isDestroyed()) remaining.finish();
                SharedPreferences.Editor edit = prefs.edit().clear();
                for (Map.Entry<String, ?> entry : savedPrefs.entrySet()) {
                    String key = entry.getKey();
                    Object value = entry.getValue();
                    if (value instanceof String) edit.putString(key, (String) value);
                    else if (value instanceof Integer) edit.putInt(key, (Integer) value);
                    else if (value instanceof Long) edit.putLong(key, (Long) value);
                    else if (value instanceof Float) edit.putFloat(key, (Float) value);
                    else if (value instanceof Boolean) edit.putBoolean(key, (Boolean) value);
                    else if (value instanceof java.util.Set) edit.putStringSet(key, (java.util.Set<String>) value);
                }
                edit.commit();
                ThemeRegistry.setCurrentId(context, savedTheme);
                ThemeRegistry.reload(context);
            });
        }
    }

    private ComponentGalleryActivity launchGallery(Context context) {
        ComponentGalleryActivity activity = (ComponentGalleryActivity) instrumentation.startActivitySync(
                new Intent(context, ComponentGalleryActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        return activity;
    }

    private void finish(ComponentGalleryActivity activity) {
        if (activity == null || activity.isDestroyed()) return;
        instrumentation.runOnMainSync(() -> {
            if (!activity.isDestroyed()) activity.finish();
        });
        instrumentation.waitForIdleSync();
    }

    private void clickGridItem(ComponentGalleryActivity activity, int position) {
        instrumentation.runOnMainSync(() -> {
            View root = dialogRoot(activity.getWindow().getDecorView(), RecyclerView.class);
            RecyclerView grid = find(root, RecyclerView.class);
            assertNotNull(grid);
            grid.scrollToPosition(position);
        });
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> {
            View root = dialogRoot(activity.getWindow().getDecorView(), RecyclerView.class);
            RecyclerView grid = find(root, RecyclerView.class);
            RecyclerView.ViewHolder holder = grid.findViewHolderForAdapterPosition(position);
            assertNotNull("Grid item " + position + " is laid out", holder);
            holder.itemView.performClick();
        });
        instrumentation.waitForIdleSync();
    }

    private static int primaryRole(int seed, Context context) {
        return new com.google.android.material.color.utilities.MaterialDynamicColors().primary().getArgb(
                new com.google.android.material.color.utilities.SchemeTonalSpot(
                        com.google.android.material.color.utilities.Hct.fromInt(seed),
                        ThemeRegistry.isDarkTheme(context), 0.0));
    }

    private static int color(Context context, int attr) {
        return com.google.android.material.color.MaterialColors.getColor(
                context, attr, android.graphics.Color.TRANSPARENT);
    }

    private static View dialogRoot(View activityDecor, Class<? extends View> content) {
        Object activityToken = activityDecor.getWindowToken();
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (root == activityDecor) continue;
            if (activityToken != null && root.getWindowToken() == activityToken) continue;
            if (find(root, content) != null) return root;
        }
        throw new AssertionError("Dialog window not found for " + content.getSimpleName());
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
}
