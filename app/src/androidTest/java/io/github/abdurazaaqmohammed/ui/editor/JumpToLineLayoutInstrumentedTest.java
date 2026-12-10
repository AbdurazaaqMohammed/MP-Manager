package io.github.abdurazaaqmohammed.ui.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;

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
 * Jump-to-line layout F6 (§8.78 residue, §8.112): the dex editor jump
 * dialog's EditText underline tint is the theme {@code colorPrimary} token,
 * not the old fixed {@code #42A5F5}, in light and dark.
 */
public class JumpToLineLayoutInstrumentedTest {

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

    @Test public void jumpFieldTintIsColorPrimaryInLightAndDark() throws Exception {
        assertTintToken(BuiltInThemes.LIGHT_ID);
        assertTintToken(BuiltInThemes.DARK_ID);
    }

    private void assertTintToken(String theme) throws Exception {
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
                    .inflate(R.layout.dialog_jump_to_line, null);
            EditText editText = inflated.findViewById(R.id.editText);
            if (editText == null) {
                failure.set("editText missing");
                return;
            }
            ColorStateList tint = editText.getBackgroundTintList();
            if (tint == null) {
                failure.set("backgroundTintList null");
                return;
            }
            TypedValue primary = new TypedValue();
            host.getTheme().resolveAttribute(
                    com.google.android.material.R.attr.colorPrimary, primary, true);
            int tintColor = tint.getDefaultColor();
            if (tintColor != primary.data) {
                failure.set("tint " + Integer.toHexString(tintColor)
                        + " != colorPrimary " + Integer.toHexString(primary.data)
                        + " (fixed #42A5F5 would be ff42a5f5)");
            }
        });
        assertTrue("Jump tint token in " + theme + ": " + failure.get(),
                failure.get() == null);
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
