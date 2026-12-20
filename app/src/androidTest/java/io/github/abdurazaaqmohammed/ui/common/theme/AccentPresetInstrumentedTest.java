package io.github.abdurazaaqmohammed.ui.common.theme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;

import androidx.test.platform.app.InstrumentationRegistry;
import androidx.preference.PreferenceManager;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;

/**
 * Guards the five static Material 3 accent themes. Each seed carries a full
 * precomputed M3 palette (SchemeTonalSpot, light and dark). The assertions pin
 * the primary role to the documented tone-40/tone-80 values and require
 * readable on-colors plus the newly covered tint/fixed roles, keeping the
 * definitions from drifting into stray theme-surviving colors.
 */
public class AccentPresetInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private ComponentGalleryActivity host;
    private SharedPreferences prefs;
    private String themeBefore;
    private String accentBefore;

    @Before public void setUp() {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        themeBefore = prefs.getString(ThemeRegistry.PREF_KEY, null);
        accentBefore = prefs.getString(ThemeRegistry.ACCENT_PREF_KEY, null);
        host = (ComponentGalleryActivity) instrumentation.startActivitySync(
                new Intent(context, ComponentGalleryActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() {
        SharedPreferences.Editor editor = prefs.edit();
        if (themeBefore == null) editor.remove(ThemeRegistry.PREF_KEY);
        else editor.putString(ThemeRegistry.PREF_KEY, themeBefore);
        if (accentBefore == null) editor.remove(ThemeRegistry.ACCENT_PREF_KEY);
        else editor.putString(ThemeRegistry.ACCENT_PREF_KEY, accentBefore);
        editor.apply();
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(host::finish);
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    @Test public void presetsResolveDefinedPrimaryAndReadableOnColor() {
        // Light variants: tone-40 primaries, white on-colors.
        assertPreset(R.style.ThemeOverlay_Accent_Teal_Light, 0xFF006972, true);
        assertPreset(R.style.ThemeOverlay_Accent_Blue_Light, 0xFF495D92, true);
        assertPreset(R.style.ThemeOverlay_Accent_Purple_Light, 0xFF65558F, true);
        assertPreset(R.style.ThemeOverlay_Accent_Magenta_Light, 0xFF884B6A, true);
        assertPreset(R.style.ThemeOverlay_Accent_Red_Light, 0xFF904A42, true);
        // Dark variants: tone-80 primaries, dark on-colors.
        assertPreset(R.style.ThemeOverlay_Accent_Teal_Dark, 0xFF81D3DE, false);
        assertPreset(R.style.ThemeOverlay_Accent_Blue_Dark, 0xFFB2C5FF, false);
        assertPreset(R.style.ThemeOverlay_Accent_Purple_Dark, 0xFFCFBDFE, false);
        assertPreset(R.style.ThemeOverlay_Accent_Magenta_Dark, 0xFFFDB0D5, false);
        assertPreset(R.style.ThemeOverlay_Accent_Red_Dark, 0xFFFFB4AA, false);
    }

    @Test public void blackThemeKeepsBlackSurfaceWhenAccentIsSelected() {
        prefs.edit().putString(ThemeRegistry.PREF_KEY, BuiltInThemes.BLACK_ID)
                .putString(ThemeRegistry.ACCENT_PREF_KEY, "preset:Blue").apply();
        instrumentation.runOnMainSync(() -> {
            ThemeRegistry.applySaved(host);
            ThemeRegistry.applyAccent(host);
        });
        assertEquals("black theme surface stays black with an accent",
                android.graphics.Color.BLACK,
                resolve(host, com.google.android.material.R.attr.colorSurface));
        assertEquals("black theme window background stays black",
                android.graphics.Color.BLACK,
                resolve(host, android.R.attr.windowBackground));
    }

    private void assertPreset(int styleRes, int expectedPrimary, boolean lightOnPrimary) {
        Context themed = new ContextThemeWrapper(host, styleRes);
        int primary = resolve(themed, com.google.android.material.R.attr.colorPrimary);
        assertEquals("colorPrimary for " + styleRes, expectedPrimary, primary);
        assertEquals("android:colorAccent for " + styleRes, primary,
                resolve(themed, android.R.attr.colorAccent));
        int onPrimary = resolve(themed, com.google.android.material.R.attr.colorOnPrimary);
        // On-color must contrast strongly with primary (WCAG-ish luminance gap).
        float primaryLum = luminance(primary);
        float onLum = luminance(onPrimary);
        if (lightOnPrimary) {
            assertTrue("onPrimary should be light for " + styleRes, onLum > 0.8f);
        } else {
            assertTrue("onPrimary should be dark for " + styleRes, onLum < 0.3f);
        }
        assertTrue("primary/on-primary contrast for " + styleRes,
                Math.abs(primaryLum - onLum) > 0.25f);
        // Every theme must define the full role family, not just the accents.
        assertTrue("colorSurface defined for " + styleRes,
                resolve(themed, com.google.android.material.R.attr.colorSurface) != 0);
        assertTrue("colorTertiary defined for " + styleRes,
                resolve(themed, com.google.android.material.R.attr.colorTertiary) != 0);
        assertTrue("colorOutline defined for " + styleRes,
                resolve(themed, com.google.android.material.R.attr.colorOutline) != 0);
        assertTrue("colorPrimaryFixed defined for " + styleRes,
                resolve(themed, com.google.android.material.R.attr.colorPrimaryFixed) != 0);
        assertTrue("colorSurfaceContainerLowest defined for " + styleRes,
                resolve(themed, com.google.android.material.R.attr.colorSurfaceContainerLowest) != 0);
    }

    private static int resolve(Context context, int attr) {
        TypedValue value = new TypedValue();
        context.getTheme().resolveAttribute(attr, value, true);
        return value.data;
    }

    private static float luminance(int argb) {
        float r = ((argb >> 16) & 0xFF) / 255f;
        float g = ((argb >> 8) & 0xFF) / 255f;
        float b = (argb & 0xFF) / 255f;
        return 0.2126f * r + 0.7152f * g + 0.0722f * b;
    }
}
