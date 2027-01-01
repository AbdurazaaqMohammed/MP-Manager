package io.github.ratul.topactivity.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import com.google.android.material.color.MaterialColors;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;

/** Checks the recording panel text against the applied theme roles. */
public class ActivityInfoLayoutInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private ComponentGalleryActivity host;
    private String savedTheme;

    @Before public void setUp() {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        savedTheme = ThemeRegistry.getCurrentId(context);
    }

    @After public void tearDown() {
        finishHost();
        instrumentation.runOnMainSync(() -> {
            if (savedTheme != null) ThemeRegistry.setCurrentId(context, savedTheme);
        });
        instrumentation.waitForIdleSync();
    }

    @Test public void overlayTextUsesThemeRolesInLightAndDark() throws Exception {
        assertRolesIn(BuiltInThemes.LIGHT_ID);
        assertRolesIn(BuiltInThemes.DARK_ID);
    }

    private void assertRolesIn(String theme) throws Exception {
        // Theme first, then a fresh host (setCurrentId recreates the
        // foreground activity; §8.109).
        finishHost();
        instrumentation.runOnMainSync(() -> ThemeRegistry.setCurrentId(context, theme));
        host = (ComponentGalleryActivity) instrumentation.startActivitySync(
                new Intent(context, ComponentGalleryActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();

        AtomicReference<String> failure = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            View inflated = LayoutInflater.from(host)
                    .inflate(R.layout.layout_activity_info, null);
            List<TextView> texts = new ArrayList<>();
            collect(inflated, texts);
            if (texts.size() != 9) {
                failure.set("expected 9 overlay texts, found " + texts.size());
                return;
            }
            for (TextView text : texts) {
                int color = text.getCurrentTextColor();
                int primary = MaterialColors.getColor(text, com.google.android.material.R.attr.colorPrimary);
                int onSurface = MaterialColors.getColor(text, com.google.android.material.R.attr.colorOnSurface);
                int secondary = MaterialColors.getColor(text, com.google.android.material.R.attr.colorOnSurfaceVariant);
                if (color != primary && color != onSurface && color != secondary) {
                    failure.set("text " + text.getText() + " is "
                            + Integer.toHexString(text.getCurrentTextColor())
                            + ", expected a theme text role");
                    return;
                }
            }
        });
        assertTrue("Overlay theme roles in " + theme + ": " + failure.get(),
                failure.get() == null);
    }

    private static void collect(View view, List<TextView> out) {
        if (view instanceof TextView textView) out.add(textView);
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                collect(group.getChildAt(i), out);
            }
        }
    }

    private void finishHost() {
        if (host != null && !host.isDestroyed()) {
            ComponentGalleryActivity finishing = host;
            instrumentation.runOnMainSync(finishing::finish);
            instrumentation.waitForIdleSync();
        }
        host = null;
    }
}
