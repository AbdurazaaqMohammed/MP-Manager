package io.github.abdurazaaqmohammed.ui.common.theme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;

/**
 * Accent-preset F6 triage (§8.115): the eight {@code ThemeOverlay.Accent.*}
 * styles intentionally define fixed token values. Each preset resolves its
 * documented primary hex for {@code colorPrimary}/{@code android:colorAccent}
 * and white for {@code colorOnPrimary} — guarding the definitions against
 * accidental edits and documenting that these literals are the source, not
 * stray theme-surviving colors.
 */
public class AccentPresetInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private ComponentGalleryActivity host;

    @Before public void setUp() {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        host = (ComponentGalleryActivity) instrumentation.startActivitySync(
                new Intent(context, ComponentGalleryActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(host::finish);
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    @Test public void presetsResolveDefinedPrimaryAndReadableOnColor() {
        assertPreset(R.style.ThemeOverlay_Accent_Purple, 0xFF6750A4, Color.WHITE);
        assertPreset(R.style.ThemeOverlay_Accent_Blue, 0xFF1565C0, Color.WHITE);
        assertPreset(R.style.ThemeOverlay_Accent_Teal, 0xFF00897B, Color.WHITE);
        assertPreset(R.style.ThemeOverlay_Accent_Green, 0xFF2E7D32, Color.WHITE);
        assertPreset(R.style.ThemeOverlay_Accent_Amber, 0xFFFF8F00, Color.BLACK);
        assertPreset(R.style.ThemeOverlay_Accent_Orange, 0xFFE65100, Color.WHITE);
        assertPreset(R.style.ThemeOverlay_Accent_Red, 0xFFC62828, Color.WHITE);
        assertPreset(R.style.ThemeOverlay_Accent_Pink, 0xFFAD1457, Color.WHITE);
    }

    private void assertPreset(int styleRes, int expectedPrimary, int expectedOn) {
        Context themed = new ContextThemeWrapper(host, styleRes);
        assertEquals("colorPrimary for " + styleRes, expectedPrimary,
                resolve(themed, com.google.android.material.R.attr.colorPrimary));
        assertEquals("android:colorAccent for " + styleRes, expectedPrimary,
                resolve(themed, android.R.attr.colorAccent));
        assertEquals("colorOnPrimary for " + styleRes, expectedOn,
                resolve(themed, com.google.android.material.R.attr.colorOnPrimary));
        assertEquals("colorOnPrimaryContainer for " + styleRes, expectedOn,
                resolve(themed, com.google.android.material.R.attr.colorOnPrimaryContainer));
        assertEquals("colorSecondaryContainer for " + styleRes, expectedPrimary,
                resolve(themed, com.google.android.material.R.attr.colorSecondaryContainer));
    }

    private static int resolve(Context context, int attr) {
        TypedValue value = new TypedValue();
        context.getTheme().resolveAttribute(attr, value, true);
        return value.data;
    }
}
