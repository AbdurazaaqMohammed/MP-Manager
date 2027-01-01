package io.github.abdurazaaqmohammed.feature.system.appops;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.ColorDrawable;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;

/**
 * App-ops layouts F6 (§8.66-adjacent, §8.114): destructive actions and the
 * Disabled chip use the {@code colorError}/{@code colorErrorContainer}
 * tokens in light and dark, while the Hidden warning chip keeps its
 * intentional orange literal (no Material 3 warning role).
 */
public class AppOpsLayoutF6InstrumentedTest {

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

    @Test public void errorTokensInLightAndDark() throws Exception {
        assertTokensIn(BuiltInThemes.LIGHT_ID);
        assertTokensIn(BuiltInThemes.DARK_ID);
    }

    private void assertTokensIn(String theme) throws Exception {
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
            int error = resolve(com.google.android.material.R.attr.colorError);
            int errorContainer = resolve(com.google.android.material.R.attr.colorErrorContainer);

            View detail = LayoutInflater.from(host)
                    .inflate(R.layout.activity_app_ops_detail, null);
            failure.set(checkText(detail, R.id.btn_action_clear_data, error,
                    "clear-data action"));
            if (failure.get() != null) return;
            failure.set(checkText(detail, R.id.btn_action_uninstall, error,
                    "uninstall action"));
            if (failure.get() != null) return;

            View item = LayoutInflater.from(host)
                    .inflate(R.layout.item_app_ops_app, null);
            failure.set(checkText(item, R.id.tag_disabled, error, "disabled chip text"));
            if (failure.get() != null) return;
            TextView disabled = item.findViewById(R.id.tag_disabled);
            if (!(disabled.getBackground() instanceof ColorDrawable bg)
                    || bg.getColor() != errorContainer) {
                failure.set("disabled chip background is not colorErrorContainer");
                return;
            }
            // Verify the hidden chip against the applied theme roles.
            failure.set(checkText(item, R.id.tag_hidden, resolve(com.google.android.material.R.attr.colorOnTertiaryContainer), "hidden chip text"));
            if (failure.get() != null) return;
            TextView hidden = item.findViewById(R.id.tag_hidden);
            if (!(hidden.getBackground() instanceof ColorDrawable hbg)
                    || hbg.getColor() != resolve(com.google.android.material.R.attr.colorTertiaryContainer)) {
                failure.set("hidden chip background differs from colorTertiaryContainer");
            }
        });
        assertTrue("App-ops F6 tokens in " + theme + ": " + failure.get(),
                failure.get() == null);
    }

    private int resolve(int attr) {
        TypedValue value = new TypedValue();
        host.getTheme().resolveAttribute(attr, value, true);
        return value.data;
    }

    private static String checkText(View root, int id, int expected, String label) {
        TextView view = root.findViewById(id);
        if (view == null) return label + " missing";
        if (view.getCurrentTextColor() != expected) {
            return label + " color " + Integer.toHexString(view.getCurrentTextColor())
                    + " != expected " + Integer.toHexString(expected);
        }
        return null;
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
