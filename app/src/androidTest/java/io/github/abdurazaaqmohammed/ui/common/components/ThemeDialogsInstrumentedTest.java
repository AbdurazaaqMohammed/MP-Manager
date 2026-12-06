package io.github.abdurazaaqmohammed.ui.common.components;

import static org.junit.Assert.*;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.CheckedTextView;
import android.widget.ListView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.Test;

import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.ThemeDialogs;

/** Dialog-window coverage; WindowInspector is available from API 29. */
@SdkSuppress(minSdkVersion = 29)
public class ThemeDialogsInstrumentedTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();

    @Test
    public void historyRowsRemainReadableAndCancelPreservesAccent() {
        Context context = instrumentation.getTargetContext();
        assertTrue(context.getPackageName().endsWith(".editorregression"));
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        String savedTheme = ThemeRegistry.getCurrentId(context);
        String savedHistory = prefs.getString(ThemeRegistry.ACCENT_HISTORY_PREF_KEY, null);
        String savedAccent = prefs.getString(ThemeRegistry.ACCENT_PREF_KEY, null);
        boolean hadColor = prefs.contains(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY);
        int savedColor = prefs.getInt(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY, 0);
        ComponentGalleryActivity screen = null;
        try {
            prefs.edit().putString(ThemeRegistry.ACCENT_HISTORY_PREF_KEY, "[]")
                    .putString(ThemeRegistry.ACCENT_PREF_KEY, "custom")
                    .putInt(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY, 0xFF123456).commit();
            ThemeRegistry.pushAccentHistory(context, 0xFF000000);
            ThemeRegistry.pushAccentHistory(context, 0xFFFFFFFF);
            String originalHistory = prefs.getString(ThemeRegistry.ACCENT_HISTORY_PREF_KEY, null);
            for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                    BuiltInThemes.BLACK_ID}) {
                instrumentation.runOnMainSync(() -> ThemeRegistry.setCurrentId(context, theme));
                screen = (ComponentGalleryActivity) instrumentation.startActivitySync(
                        new Intent(context, ComponentGalleryActivity.class)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
                final ComponentGalleryActivity current = screen;
                instrumentation.runOnMainSync(() -> ThemeDialogs.showAccentChooser(current));
                instrumentation.waitForIdleSync();
                instrumentation.runOnMainSync(() -> {
                    View root = dialogRoot(ListView.class);
                    ListView list = find(root, ListView.class);
                    assertNotNull(list);
                    // Rebind a history row as a plain row to exercise real adapter recycling.
                    CheckedTextView row = (CheckedTextView) list.getAdapter().getView(1, null, list);
                    assertEquals("#FFFFFF", row.getText().toString());
                    assertEquals(MaterialColors.getColor(row.getContext(),
                            com.google.android.material.R.attr.colorOnSurface, 0), row.getCurrentTextColor());
                    assertNotNull(row.getCompoundDrawablesRelative()[2]);
                    row = (CheckedTextView) list.getAdapter().getView(0, row, list);
                    assertNull(row.getCompoundDrawablesRelative()[2]);
                    list.performItemClick(list.getAdapter().getView(2, null, list), 2,
                            list.getAdapter().getItemId(2));
                    assertEquals(2, list.getCheckedItemPosition());
                    root.findViewById(android.R.id.button2).performClick();
                });
                assertEquals("custom", prefs.getString(ThemeRegistry.ACCENT_PREF_KEY, null));
                assertEquals(0xFF123456, prefs.getInt(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY, 0));
                assertEquals(originalHistory, prefs.getString(ThemeRegistry.ACCENT_HISTORY_PREF_KEY, null));

                // Enter the actual picker through its public chooser flow, then cancel a draft.
                instrumentation.runOnMainSync(() -> ThemeDialogs.showAccentChooser(current));
                instrumentation.waitForIdleSync();
                instrumentation.runOnMainSync(() -> {
                    View root = dialogRoot(ListView.class);
                    ListView list = find(root, ListView.class);
                    int custom = list.getAdapter().getCount() - 1;
                    list.performItemClick(list.getAdapter().getView(custom, null, list), custom,
                            list.getAdapter().getItemId(custom));
                    root.findViewById(android.R.id.button1).performClick();
                });
                instrumentation.waitForIdleSync();
                instrumentation.runOnMainSync(() -> {
                    View root = dialogRoot(TextInputLayout.class);
                    TextInputLayout field = find(root, TextInputLayout.class);
                    assertEquals(TextInputLayout.BOX_BACKGROUND_OUTLINE, field.getBoxBackgroundMode());
                    assertEquals("#123456", field.getEditText().getText().toString());
                    field.getEditText().setText("#ABCDEF");
                    assertEquals("#ABCDEF", field.getEditText().getText().toString());
                    root.findViewById(android.R.id.button2).performClick();
                });
                assertEquals(0xFF123456, prefs.getInt(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY, 0));
                assertEquals(originalHistory, prefs.getString(ThemeRegistry.ACCENT_HISTORY_PREF_KEY, null));
                instrumentation.runOnMainSync(current::finish);
                instrumentation.waitForIdleSync();
                screen = null;
            }
        } finally {
            ComponentGalleryActivity remaining = screen;
            instrumentation.runOnMainSync(() -> {
                if (remaining != null) remaining.finish();
                SharedPreferences.Editor edit = prefs.edit()
                        .putString(ThemeRegistry.ACCENT_HISTORY_PREF_KEY, savedHistory)
                        .putString(ThemeRegistry.ACCENT_PREF_KEY, savedAccent);
                if (hadColor) edit.putInt(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY, savedColor);
                else edit.remove(ThemeRegistry.ACCENT_CUSTOM_PREF_KEY);
                edit.commit();
                ThemeRegistry.setCurrentId(context, savedTheme);
            });
        }
    }

    private static View dialogRoot(Class<? extends View> content) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (root.findViewById(android.R.id.button2) != null && find(root, content) != null) return root;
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
