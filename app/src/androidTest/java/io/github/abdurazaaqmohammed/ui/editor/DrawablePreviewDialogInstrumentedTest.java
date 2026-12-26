package io.github.abdurazaaqmohammed.ui.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.Button;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;

import com.google.android.material.color.MaterialColors;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.viewer.image.DrawablePreviewDialog;

/**
 * DrawablePreviewDialog (Wave E): builder-context main and XML-source
 * dialogs with app-font chrome, a bounded scroll body, 48dp chips/buttons
 * and theme-token chip colors. Driven over a loose {@code <shape>} file;
 * the render leg settles to either the rendered info line or the error
 * state, both of which keep the XML-source leg reachable. The share leg
 * (real {@code ACTION_SEND} chooser) is out of scope.
 */
@SdkSuppress(minSdkVersion = 29)
public class DrawablePreviewDialogInstrumentedTest {

    private static final String FILE_NAME = "preview-shape.xml";
    private static final String SHAPE_XML =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
            + "<shape xmlns:android=\"http://schemas.android.com/apk/res/android\""
            + " android:shape=\"rectangle\">\n"
            + "    <solid android:color=\"#FF4488FF\" />\n"
            + "    <size android:width=\"48dp\" android:height=\"48dp\" />\n"
            + "</shape>\n";

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fontFile;
    private File shapeFile;
    private MainActivity host;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        fontFile = new File(context.getFilesDir(), "drawable-preview-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        shapeFile = new File(context.getCacheDir(), FILE_NAME);
        Files.writeString(shapeFile.toPath(), SHAPE_XML, StandardCharsets.UTF_8);
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() throws Exception {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (fontFile != null) fontFile.delete();
        if (shapeFile != null) shapeFile.delete();
    }

    @Test public void previewChromeChipsBackgroundAndXmlSource() throws Exception {
        instrumentation.runOnMainSync(() -> DrawablePreviewDialog.showFile(host, shapeFile));
        String title = context.getString(R.string.drawable_preview) + ": " + FILE_NAME;
        View dialog = pollByTitle(title, 30_000);
        assertNotNull("Drawable preview shown", dialog);

        pollUntil(() -> {
            View progress = dialog.findViewById(R.id.drawablePreviewProgress);
            return progress != null && progress.getVisibility() == View.GONE;
        }, "Initial render settles (progress hidden)");

        instrumentation.runOnMainSync(() -> {
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle), "preview title");
            TextView infoLine = dialog.findViewById(R.id.drawablePreviewInfo);
            assertAppFont(infoLine, "info line");
            assertEquals("Info line uses colorOnSurfaceVariant token",
                    MaterialColors.getColor(infoLine.getContext(),
                            com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY),
                    infoLine.getCurrentTextColor());
            TextView errorLine = dialog.findViewById(R.id.drawablePreviewError);
            assertAppFont(errorLine, "error line");
            assertEquals("Error line uses colorOnSurface token",
                    MaterialColors.getColor(errorLine.getContext(),
                            com.google.android.material.R.attr.colorOnSurface, Color.BLACK),
                    errorLine.getCurrentTextColor());
            assertAppFont(dialog.findViewById(R.id.drawableBackgroundBtn), "background button");
            assertAppFont(dialog.findViewById(R.id.drawableXmlBtn), "XML button");
            assertAppFont(dialog.findViewById(R.id.drawableShareBtn), "share button");
            assertAppFont(dialog.findViewById(android.R.id.button2), "cancel button");
        });

        pollUntil(() -> {
            Button background = dialog.findViewById(R.id.drawableBackgroundBtn);
            Button xml = dialog.findViewById(R.id.drawableXmlBtn);
            Button share = dialog.findViewById(R.id.drawableShareBtn);
            return background != null && xml != null && share != null
                    && background.isLaidOut() && xml.isLaidOut() && share.isLaidOut()
                    && background.getHeight() >= dp48()
                    && xml.getHeight() >= dp48()
                    && share.getHeight() >= dp48();
        }, "Action buttons at least 48dp");

        TextView info = dialog.findViewById(R.id.drawablePreviewInfo);
        NestedScrollView scroll = climbScroll(info);
        assertNotNull("Bounded scroll body present", scroll);
        NestedScrollView boundedScroll = scroll;
        pollUntil(() -> boundedScroll.getHeight() > 0 && boundedScroll.isLaidOut(),
                "Preview body laid out");
        int cap55 = Math.round(
                context.getResources().getDisplayMetrics().heightPixels * 0.55f);
        instrumentation.runOnMainSync(() ->
                assertTrue("Scroll body respects the 55% cap (height="
                                + boundedScroll.getHeight() + ", cap=" + cap55 + ")",
                        boundedScroll.getHeight() <= cap55 + 2));

        TextView defaultChip = findTextExact(dialog,
                context.getString(R.string.drawable_preview_default));
        TextView pressedChip = findTextExact(dialog,
                context.getString(R.string.drawable_preview_pressed));
        assertNotNull("Default state chip present", defaultChip);
        assertNotNull("Pressed state chip present", pressedChip);
        instrumentation.runOnMainSync(() -> {
            assertAppFont(defaultChip, "default chip");
            assertTrue("Default chip starts selected", defaultChip.isSelected());
            assertFalse("Pressed chip starts unselected", pressedChip.isSelected());
        });
        pollUntil(() -> defaultChip.isLaidOut() && defaultChip.getHeight() >= dp48(),
                "State chips at least 48dp");

        instrumentation.runOnMainSync(() -> assertTrue("Pressed chip click handled",
                pressedChip.performClick()));
        pollUntil(() -> pressedChip.isSelected() && !defaultChip.isSelected(),
                "Selection moves to the pressed chip");

        Button backgroundBtn = dialog.findViewById(R.id.drawableBackgroundBtn);
        instrumentation.runOnMainSync(() -> assertTrue("Background button click handled",
                backgroundBtn.performClick()));
        pollUntil(() -> context.getString(R.string.drawable_bg_white)
                        .contentEquals(backgroundBtn.getText()),
                "Background cycles to white");

        Button xmlBtn = dialog.findViewById(R.id.drawableXmlBtn);
        instrumentation.runOnMainSync(() -> assertTrue("XML button click handled",
                xmlBtn.performClick()));
        String xmlTitle = context.getString(R.string.drawable_preview_xml_title, FILE_NAME);
        View xmlDialog = pollByTitle(xmlTitle, 30_000);
        assertNotNull("XML source dialog shown", xmlDialog);
        pollUntil(() -> findTextContaining(xmlDialog, "<shape") != null,
                "XML source body rendered");
        instrumentation.runOnMainSync(() -> {
            assertAppFont(xmlDialog.findViewById(androidx.appcompat.R.id.alertTitle),
                    "XML dialog title");
            assertAppFont(xmlDialog.findViewById(android.R.id.button1), "XML OK button");
            assertAppFont(xmlDialog.findViewById(android.R.id.button3), "XML copy button");
        });

        Button copyBtn = xmlDialog.findViewById(android.R.id.button3);
        instrumentation.runOnMainSync(() -> assertTrue("Copy XML click handled",
                copyBtn.performClick()));
        pollUntil(() -> {
            ClipboardManager cm = (ClipboardManager) context
                    .getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip()) return false;
            ClipData clip = cm.getPrimaryClip();
            return clip != null && clip.getItemCount() > 0
                    && clip.getItemAt(0).getText() != null
                    && clip.getItemAt(0).getText().toString().contains("<shape");
        }, "XML copied to the clipboard");

        clickButton(dialog, android.R.id.button2);
        awaitDetached(dialog);
    }

    @Test public void viewSourceShortCircuitsXmlDialog() throws Exception {
        AtomicBoolean viewed = new AtomicBoolean();
        instrumentation.runOnMainSync(() -> DrawablePreviewDialog.show(host, null,
                shapeFile.getAbsolutePath(), () -> viewed.set(true)));
        String title = context.getString(R.string.drawable_preview) + ": " + FILE_NAME;
        View dialog = pollByTitle(title, 30_000);
        assertNotNull("Drawable preview shown", dialog);
        pollUntil(() -> {
            View progress = dialog.findViewById(R.id.drawablePreviewProgress);
            return progress != null && progress.getVisibility() == View.GONE;
        }, "Initial render settles (progress hidden)");

        Button xmlBtn = dialog.findViewById(R.id.drawableXmlBtn);
        instrumentation.runOnMainSync(() -> assertTrue("XML button click handled",
                xmlBtn.performClick()));
        pollUntil(viewed::get, "viewSource callback runs instead of the XML dialog");
        Thread.sleep(500);
        assertTrue("No XML source dialog stacked",
                pollByTitle(context.getString(
                        R.string.drawable_preview_xml_title, FILE_NAME), 1) == null);

        clickButton(dialog, android.R.id.button2);
        awaitDetached(dialog);
    }

    private int dp48() {
        return Math.round(48 * context.getResources().getDisplayMetrics().density);
    }

    private NestedScrollView climbScroll(View from) {
        View cursor = from;
        while (cursor != null) {
            if (cursor instanceof NestedScrollView found) return found;
            cursor = (View) cursor.getParent();
        }
        return null;
    }

    private void assertAppFontOnMain(TextView view, String role) throws Exception {
        instrumentation.runOnMainSync(() -> assertAppFont(view, role));
    }

    private View pollByTitle(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate == null || candidate.getText() == null) continue;
                if (title.contentEquals(candidate.getText())) return root;
            }
            if (timeoutMs <= 1) return null;
            Thread.sleep(200);
        }
        return null;
    }

    private void pollUntil(java.util.function.BooleanSupplier condition, String what)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            boolean[] ok = {false};
            instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
            if (ok[0]) return;
            Thread.sleep(200);
        }
        boolean[] ok = {false};
        instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
        assertTrue(what, ok[0]);
    }

    private void awaitDetached(View root) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        boolean[] attached = {true};
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() -> attached[0] = root.isAttachedToWindow());
            if (!attached[0]) return;
            Thread.sleep(50);
        }
        throw new AssertionError("Dialog dismissed");
    }

    private void clickButton(View dialog, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Button present: " + id, button);
            assertTrue("Button click handled: " + id, button.performClick());
        });
        instrumentation.waitForIdleSync();
    }

    private void assertAppFont(TextView view, String role) {
        assertNotNull("View present for " + role, view);
        android.graphics.Typeface font = AppFont.typeface(view.getContext());
        assertNotNull("Custom app font loaded for " + role, font);
        android.graphics.Typeface actual = view.getTypeface();
        int style = actual == null ? android.graphics.Typeface.NORMAL : actual.getStyle();
        assertEquals("App font applied to " + role,
                android.graphics.Typeface.create(font, style), actual);
    }

    private TextView findTextContaining(View root, String needle) {
        if (needle == null || needle.isEmpty()) return null;
        for (TextView text : all(root, TextView.class)) {
            if (text.getText() != null && text.getText().toString().contains(needle)) {
                return text;
            }
        }
        return null;
    }

    private TextView findTextExact(View root, String text) {
        if (text == null) return null;
        for (TextView view : all(root, TextView.class)) {
            if (view.getText() != null && text.contentEquals(view.getText())) {
                return view;
            }
        }
        return null;
    }

    private static Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof android.content.ContextWrapper wrapper) {
            if (owner instanceof Activity act) return act;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof Activity act ? act : null;
    }

    private static <T extends View> List<T> all(View root, Class<T> type) {
        List<T> result = new ArrayList<>();
        if (root == null) return result;
        if (type.isInstance(root)) result.add(type.cast(root));
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                result.addAll(all(group.getChildAt(i), type));
            }
        }
        return result;
    }

    private String shellRead(String command) throws Exception {
        try (ParcelFileDescriptor descriptor = instrumentation.getUiAutomation()
                .executeShellCommand(command);
             InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            byte[] buffer = new byte[4096];
            int read;
            StringBuilder out = new StringBuilder();
            while ((read = input.read(buffer)) != -1) {
                out.append(new String(buffer, 0, read, StandardCharsets.UTF_8));
            }
            return out.toString().trim();
        }
    }

    private static void restore(SharedPreferences preferences, Map<String, ?> snapshot) {
        SharedPreferences.Editor edit = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Boolean flag) edit.putBoolean(entry.getKey(), flag);
            else if (value instanceof Integer number) edit.putInt(entry.getKey(), number);
            else if (value instanceof Long number) edit.putLong(entry.getKey(), number);
            else if (value instanceof Float number) edit.putFloat(entry.getKey(), number);
            else if (value instanceof String text) edit.putString(entry.getKey(), text);
            else if (value instanceof Set<?> set) {
                Set<String> strings = new HashSet<>();
                for (Object item : set) strings.add(String.valueOf(item));
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        assertTrue("Preferences restored", edit.commit());
    }
}
