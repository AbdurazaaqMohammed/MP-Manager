package io.github.abdurazaaqmohammed.ui.editor;

import io.github.abdurazaaqmohammed.ui.editor.core.EditorSettingsActivity;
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
import android.view.View;
import android.view.ViewGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;
import androidx.preference.Preference;
import androidx.preference.SwitchPreferenceCompat;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputLayout;
import android.widget.EditText;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;

/** Production settings chrome, filtering and theme recreation without editor I/O. */
@SdkSuppress(minSdkVersion = 30)
public class EditorSettingsThemeInstrumentedTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private EditorSettingsActivity activity;
    private String savedTheme;

    @Before public void setUp() {
        context = instrumentation.getTargetContext();
        assertTrue(context.getPackageName().endsWith(".editorregression"));
        savedTheme = ThemeRegistry.getCurrentId(context);
    }

    @After public void tearDown() {
        close();
        instrumentation.runOnMainSync(() -> ThemeRegistry.setCurrentId(context, savedTheme));
    }

    @Test public void chromeAndSearchAcrossBuiltInThemes() throws Exception {
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            open(theme);
            instrumentation.runOnMainSync(() -> {
                MaterialToolbar toolbar = find(activity.getWindow().getDecorView(), MaterialToolbar.class);
                assertNotNull(toolbar);
                assertEquals(activity.getString(R.string.editor_settings), toolbar.getTitle());
                assertNotNull(toolbar.getNavigationIcon());
                assertNotNull(toolbar.getNavigationContentDescription());
                assertTrue(toolbar.getHeight() > 0);
                EditorSettingsActivity.SettingsFragment fragment = fragment();
                assertNotNull(fragment.getListView());
                for (android.view.ViewParent parent = fragment.getListView().getParent();
                        parent instanceof View; parent = parent.getParent()) {
                    assertFalse("Preference list must own its scrolling", parent instanceof ScrollView);
                }
                int surface = MaterialColors.getColor(activity,
                        com.google.android.material.R.attr.colorSurface, 0);
                TextView title = findText(toolbar, activity.getString(R.string.editor_settings));
                assertNotNull(title);
                assertTrue("Readable title in " + theme,
                        ColorUtils.calculateContrast(title.getCurrentTextColor(), surface) >= 4.5);
                TextInputLayout field = find(activity.getWindow().getDecorView(), TextInputLayout.class);
                assertNotNull(field);
                assertEquals(TextInputLayout.BOX_BACKGROUND_OUTLINE, field.getBoxBackgroundMode());
                EditText search = field.getEditText();
                Preference target = fragment.findPreference("pref_tab_size");
                search.setText(target.getTitle());
                assertTrue(target.isVisible());
                assertFalse(fragment.findPreference("pref_word_wrap").isVisible());
                search.setText("");
                assertTrue(fragment.findPreference("pref_word_wrap").isVisible());
            });
            capture(theme);
            close();
        }
    }

    @Test public void recreationKeepsQueryFragmentAndPreferenceDependencies() throws Exception {
        open(BuiltInThemes.LIGHT_ID);
        String[] query = new String[1];
        instrumentation.runOnMainSync(() -> {
            query[0] = fragment().findPreference("pref_tab_size").getTitle().toString();
            find(activity.getWindow().getDecorView(), TextInputLayout.class).getEditText().setText(query[0]);
        });
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                EditorSettingsActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(activity::recreate);
            Activity restored = monitor.waitForActivityWithTimeout(10000);
            assertNotNull("Recreation completed", restored);
            activity = (EditorSettingsActivity) restored;
            instrumentation.waitForIdleSync();
            instrumentation.runOnMainSync(() -> {
                assertEquals(query[0], find(activity.getWindow().getDecorView(), TextInputLayout.class)
                        .getEditText().getText().toString());
                assertEquals(1, activity.getSupportFragmentManager().getFragments().size());
                assertTrue(fragment().findPreference("pref_tab_size").isVisible());
                assertFalse(fragment().findPreference("pref_word_wrap").isVisible());
                assertEquals("editor_prefs", fragment().getPreferenceManager().getSharedPreferencesName());
                SwitchPreferenceCompat parent = fragment().findPreference("pref_word_wrap");
                Preference dependent = fragment().findPreference("pref_wrap_without_splitting_words");
                assertEquals(parent.isChecked(), dependent.isEnabled());
                assertNull(fragment().findPreference("gemini_ai_category"));
                MaterialToolbar toolbar = find(activity.getWindow().getDecorView(), MaterialToolbar.class);
                View navigation = null;
                for (int i = 0; i < toolbar.getChildCount(); i++) {
                    View child = toolbar.getChildAt(i);
                    if (toolbar.getNavigationContentDescription().equals(child.getContentDescription())) {
                        navigation = child;
                        break;
                    }
                }
                assertNotNull("Up button is accessible", navigation);
                navigation.performClick();
                assertTrue(activity.isFinishing());
            });
        } finally {
            instrumentation.removeMonitor(monitor);
        }
    }

    private EditorSettingsActivity.SettingsFragment fragment() {
        return (EditorSettingsActivity.SettingsFragment) activity.getSupportFragmentManager()
                .getFragments().get(0);
    }

    private void open(String theme) {
        instrumentation.runOnMainSync(() -> ThemeRegistry.setCurrentId(context, theme));
        activity = (EditorSettingsActivity) instrumentation.startActivitySync(
                new Intent(context, EditorSettingsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> activity.getSupportFragmentManager().executePendingTransactions());
        instrumentation.waitForIdleSync();
    }

    private void close() {
        if (activity != null) {
            instrumentation.runOnMainSync(activity::finish);
            instrumentation.waitForIdleSync();
            activity = null;
        }
    }

    private void capture(String name) throws Exception {
        instrumentation.waitForIdleSync();
        Bitmap bitmap = instrumentation.getUiAutomation().takeScreenshot();
        assertNotNull(bitmap);
        File directory = new File(context.getExternalFilesDir(null), "editor_settings");
        assertTrue(directory.isDirectory() || directory.mkdirs());
        try (FileOutputStream stream = new FileOutputStream(new File(directory, name + ".png"))) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream));
        } finally { bitmap.recycle(); }
    }

    private static TextView findText(View view, String text) {
        if (view instanceof TextView && text.contentEquals(((TextView) view).getText())) return (TextView) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView result = findText(group.getChildAt(i), text);
                if (result != null) return result;
            }
        }
        return null;
    }

    private static <T extends View> T find(View view, Class<T> type) {
        if (type.isInstance(view)) return type.cast(view);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                T result = find(group.getChildAt(i), type);
                if (result != null) return result;
            }
        }
        return null;
    }
}
