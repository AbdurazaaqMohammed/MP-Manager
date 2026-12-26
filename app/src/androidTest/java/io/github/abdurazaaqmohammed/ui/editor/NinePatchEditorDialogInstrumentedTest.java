package io.github.abdurazaaqmohammed.ui.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.Button;
import android.widget.TextView;

import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;
import io.github.abdurazaaqmohammed.ui.viewer.image.NinePatchEditorDialog;
import io.github.abdurazaaqmohammed.util.ninepatch.NinePatchChunk;
import io.github.abdurazaaqmohammed.util.ninepatch.NinePatchPng;

/**
 * Nine-patch editor dialog (§8.75/§8.83): themed chrome, keyboard div editing,
 * odd-count save block, and a successful save round-trip on a fixture PNG with
 * known x/y divs. The debug gallery activity is the host; its instance owns the
 * dialog window (destroyed instances' windows can linger in WindowInspector).
 */
@SdkSuppress(minSdkVersion = 29)
public class NinePatchEditorDialogInstrumentedTest {

    private static final int[] X_DIVS = {4, 10};
    private static final int[] Y_DIVS = {3, 9};

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private ComponentGalleryActivity host;
    private File fixture;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        fixture = new File(context.getCacheDir(), "ninepatch_fixture_test.png");
        Bitmap bitmap = Bitmap.createBitmap(40, 30, Bitmap.Config.ARGB_8888);
        ByteArrayOutputStream pngOut = new ByteArrayOutputStream();
        assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, pngOut));
        bitmap.recycle();
        byte[] withChunk = NinePatchPng.rewrite(pngOut.toByteArray(),
                NinePatchChunk.parse(legacyPayload(0, X_DIVS, Y_DIVS, new int[0])));
        Files.write(fixture.toPath(), withChunk);
        host = (ComponentGalleryActivity) instrumentation.startActivitySync(
                new Intent(context, ComponentGalleryActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
    }

    @After public void tearDown() {
        ComponentGalleryActivity finishing = host;
        if (finishing != null) {
            instrumentation.runOnMainSync(finishing::finish);
            instrumentation.waitForIdleSync();
        }
        if (fixture != null && fixture.exists()) fixture.delete();
    }

    @Test public void keyboardEditingBlocksOddSaveThenSaves() throws Exception {
        AtomicBoolean saved = new AtomicBoolean(false);
        instrumentation.runOnMainSync(
                () -> NinePatchEditorDialog.show(host, fixture, () -> saved.set(true)));
        View dialog = waitForDialog(30_000);
        assertNotNull("Nine-patch editor dialog shown", dialog);

        // Axis toggle buttons (shared outlined buttons) are present.
        assertNotNull("X axis toggle present",
                findButton(dialog, context.getString(R.string.nine_patch_axis_x)));
        assertNotNull("Y axis toggle present",
                findButton(dialog, context.getString(R.string.nine_patch_axis_y)));

        assertEquals(summary(2, 2), textOfSummary(dialog));
        AtomicReference<String> description = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            View preview = findBySimpleName(dialogRoot(dialog), "PreviewView");
            assertNotNull("Preview canvas present", preview);
            description.set(preview.getContentDescription() == null
                    ? null : preview.getContentDescription().toString());
        });
        assertNotNull("Canvas has an accessibility description", description.get());
        assertTrue("Description reports current div counts: " + description.get(),
                description.get().contains("X divs: 2"));

        // Keyboard: focus the canvas and toggle a div at the cursor (center).
        AtomicReference<View> previewRef = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            View preview = findBySimpleName(dialogRoot(dialog), "PreviewView");
            previewRef.set(preview);
            preview.requestFocus();
            preview.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER));
            preview.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER));
        });
        instrumentation.waitForIdleSync();
        assertTrue("Canvas takes keyboard focus", previewRef.get().hasFocus());
        assertEquals(summary(3, 2), textOfSummary(dialogRoot(dialog)));

        // Odd X count blocks the save; the dialog stays open.
        clickSaveButton(dialogRoot(dialog));
        Thread.sleep(500);
        instrumentation.waitForIdleSync();
        assertNotNull("Dialog stays open after odd-count save", pollDialog());

        // Delete removes the nearest div to the cursor (the one just added).
        instrumentation.runOnMainSync(() -> {
            View preview = previewRef.get();
            preview.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL));
            preview.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL));
        });
        instrumentation.waitForIdleSync();
        assertEquals(summary(2, 2), textOfSummary(dialogRoot(dialog)));

        clickSaveButton(dialogRoot(dialog));
        instrumentation.waitForIdleSync();
        assertNull("Dialog dismissed after successful save", waitDialogGone(10_000));
        assertTrue("onSaved ran", saved.get());

        NinePatchChunk written = NinePatchPng.chunkOf(Files.readAllBytes(fixture.toPath()));
        assertNotNull("Saved file still carries a chunk", written);
        assertEquals(2, written.xDivs().length);
        assertEquals(X_DIVS[0], written.xDivs()[0]);
        assertEquals(X_DIVS[1], written.xDivs()[1]);
        assertEquals(Y_DIVS[0], written.yDivs()[0]);
        assertEquals(Y_DIVS[1], written.yDivs()[1]);
    }

    private String summary(int x, int y) {
        return context.getString(R.string.nine_patch_summary, x, y);
    }

    private View dialogRoot(View dialog) {
        return dialog;
    }

    private String textOfSummary(View dialog) {
        String formatted = summary(0, 0);
        int prefixEnd = 0;
        while (prefixEnd < formatted.length()
                && !Character.isDigit(formatted.charAt(prefixEnd))) {
            prefixEnd++;
        }
        String prefix = formatted.substring(0, prefixEnd);
        AtomicReference<String> text = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            TextView summary = findTextStartingWith(dialog, prefix);
            text.set(summary == null ? null : summary.getText().toString());
        });
        return text.get();
    }

    private void clickSaveButton(View dialog) {
        instrumentation.runOnMainSync(() -> {
            View save = dialog.findViewById(android.R.id.button1);
            assertNotNull("Save button present", save);
            save.performClick();
        });
    }

    private View waitForDialog(long timeoutMs) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            View dialog = pollDialog();
            if (dialog != null) return dialog;
            Thread.sleep(200);
        }
        return null;
    }

    private View waitDialogGone(long timeoutMs) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            if (pollDialog() == null) return null;
            Thread.sleep(200);
        }
        return pollDialog();
    }

    private View pollDialog() {
        String title = context.getString(R.string.nine_patch_title);
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != host) continue;
            if (root.findViewById(androidx.appcompat.R.id.alertTitle) != null
                    && root.findViewById(android.R.id.button1) != null
                    && findText(root, title) != null) {
                return root;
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

    private static TextView findTextStartingWith(View view, String prefix) {
        if (view instanceof TextView textView
                && textView.getText() != null
                && textView.getText().toString().startsWith(prefix)) {
            return textView;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findTextStartingWith(group.getChildAt(i), prefix);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static Button findButton(View view, String text) {
        if (view instanceof Button button && text.equals(button.getText().toString())) {
            return button;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                Button found = findButton(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static View findBySimpleName(View view, String simpleName) {
        if (view.getClass().getSimpleName().equals(simpleName)) return view;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findBySimpleName(group.getChildAt(i), simpleName);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static byte[] legacyPayload(int wasDeserialized, int[] xDivs, int[] yDivs,
                                        int[] colors) {
        byte[] out = new byte[4 + 4 * (xDivs.length + yDivs.length + colors.length)];
        out[0] = (byte) wasDeserialized;
        out[1] = (byte) xDivs.length;
        out[2] = (byte) yDivs.length;
        out[3] = (byte) colors.length;
        int offset = 4;
        for (int value : concat(xDivs, yDivs, colors)) {
            out[offset++] = (byte) (value >>> 24);
            out[offset++] = (byte) (value >>> 16);
            out[offset++] = (byte) (value >>> 8);
            out[offset++] = (byte) value;
        }
        return out;
    }

    private static int[] concat(int[]... arrays) {
        int length = 0;
        for (int[] array : arrays) length += array.length;
        int[] out = new int[length];
        int offset = 0;
        for (int[] array : arrays) {
            System.arraycopy(array, 0, out, offset, array.length);
            offset += array.length;
        }
        return out;
    }
}
