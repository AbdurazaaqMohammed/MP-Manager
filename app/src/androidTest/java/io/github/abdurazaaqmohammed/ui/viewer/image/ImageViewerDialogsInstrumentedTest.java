package io.github.abdurazaaqmohammed.ui.viewer.image;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.CheckBox;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.util.io.RecycleBin;
import io.github.abdurazaaqmohammed.ui.viewer.ZoomableImageView;

/**
 * ImageViewer dialog tail (Wave F): delete confirmation and image
 * properties move to BaseDialog + DialogUtil.showHorizontal with shared
 * app-font chrome and 48dp actions. The native-tools report dialog
 * shares the construction (builder-context bounded scroll, intentional
 * monospace report text) but its only trigger is an uncalled private
 * probe method, so it is not device-driven here.
 */
@SdkSuppress(minSdkVersion = 29)
public class ImageViewerDialogsInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fixtureDir;
    private File fixture;
    private File recycleBinDir;
    private File fontFile;
    private ImageViewerActivity host;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        fixtureDir = new File(context.getFilesDir(), "image-dialog-fixture");
        assertTrue(fixtureDir.isDirectory() || fixtureDir.mkdirs());
        recycleBinDir = new File(fixtureDir, "recycle-bin");
        assertTrue(prefs.edit().putString("recycle_bin_dir", recycleBinDir.getAbsolutePath())
                .putString("recycle_bin_mode", RecycleBin.MODE_ASK)
                .putBoolean("recycle_bin_last", true)
                .putBoolean("confirm_delete_dialog", true).commit());
        fixture = new File(fixtureDir, "one.png");
        writeFixture();
        fontFile = new File(fixtureDir, "viewer-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();
    }

    @After public void tearDown() throws Exception {
        closeHost();
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (fixtureDir != null && fixtureDir.exists()) removeTree(fixtureDir);
    }

    @Test public void propertiesDialogAcrossThemes() throws Exception {
        for (String theme : new String[]{BuiltInThemes.LIGHT_ID, BuiltInThemes.DARK_ID,
                BuiltInThemes.BLACK_ID}) {
            openHost(theme);
            View info = host.findViewById(R.id.btnInfo);
            instrumentation.runOnMainSync(() -> assertTrue(info.performClick()));
            View dialog = pollByTitle(host.getString(R.string.image_properties), 30_000);
            assertNotNull("Properties dialog shown (" + theme + ")", dialog);
            instrumentation.runOnMainSync(() -> {
                assertEquals("Requested theme applied", theme,
                        ThemeRegistry.appliedBaseId(host));
                assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle),
                        "properties title");
                TextView message = dialog.findViewById(android.R.id.message);
                assertNotNull("Properties message", message);
                assertTrue("Message names the fixture",
                        message.getText().toString().contains("File: one.png"));
                assertAppFont(message, "properties message");
                TextView ok = dialog.findViewById(android.R.id.button1);
                assertEquals(host.getString(android.R.string.ok), ok.getText().toString());
                assertAppFont(ok, "properties OK");
            });
            assertButton48(dialog, android.R.id.button1);
            clickButton(dialog, android.R.id.button1);
            awaitDetached(dialog);
            closeHost();
        }
    }

    @Test public void deleteConfirmationCancelKeepsAndOkDeletes() throws Exception {
        RecycleBin.setMode(context, RecycleBin.MODE_NEVER);
        openHost(BuiltInThemes.LIGHT_ID);
        View delete = host.findViewById(R.id.btnDelete);
        instrumentation.runOnMainSync(() -> assertTrue(delete.performClick()));
        View dialog = pollByTitle(host.getString(R.string.warning), 30_000);
        assertNotNull("Delete confirmation shown", dialog);
        instrumentation.runOnMainSync(() -> {
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle),
                    "delete title");
            TextView message = dialog.findViewById(android.R.id.message);
            assertNotNull("Delete message", message);
            assertTrue("Message names the file to delete",
                    allText(dialog).contains("one.png"));
            assertAppFont(message, "delete message");
            TextView ok = dialog.findViewById(android.R.id.button1);
            assertEquals("Delete action text", host.getString(R.string.yes),
                    ok.getText().toString());
            assertAppFont(ok, "delete OK");
            TextView cancel = dialog.findViewById(android.R.id.button2);
            assertEquals("Cancel action text", host.getString(android.R.string.cancel),
                    cancel.getText().toString());
            assertAppFont(cancel, "delete Cancel");
        });
        assertButton48(dialog, android.R.id.button1);
        assertButton48(dialog, android.R.id.button2);

        clickButton(dialog, android.R.id.button2);
        awaitDetached(dialog);
        assertTrue("Cancel keeps the fixture", fixture.exists());

        instrumentation.runOnMainSync(() -> assertTrue(delete.performClick()));
        View dialog2 = pollByTitle(host.getString(R.string.warning), 30_000);
        assertNotNull("Delete confirmation reshown", dialog2);
        clickButton(dialog2, android.R.id.button1);
        confirmSensitiveDelete();
        instrumentation.waitForIdleSync();
        pollUntil(() -> !fixture.exists(), "Fixture deleted on OK");
        closeHost();
    }

    @Test public void deleteAlwaysMovesImageToRecycleBin() throws Exception {
        RecycleBin.setMode(context, RecycleBin.MODE_ALWAYS);
        openHost(BuiltInThemes.LIGHT_ID);
        View dialog = clickDeleteAndGetDialog();
        assertNull("Always mode does not show the ask checkbox", findCheckBox(dialog));
        String origin = fixture.getAbsolutePath();
        File binned = new File(recycleBinDir, fixture.getName());
        byte[] originalBytes = Files.readAllBytes(fixture.toPath());
        clickButton(dialog, android.R.id.button1);
        confirmSensitiveDelete();
        pollUntil(() -> !fixture.exists() && binned.isFile(), "Image moved into recycle bin");
        org.junit.Assert.assertArrayEquals(originalBytes, Files.readAllBytes(binned.toPath()));
        boolean recorded = false;
        for (RecycleBin.Entry entry : RecycleBin.entries(context)) {
            if (origin.equals(entry.originPath)) recorded = true;
        }
        assertTrue("Recycle-bin metadata stores the original path", recorded);
        closeHost();
    }

    @Test public void deleteAskModeUsesAndStoresRecycleChoice() throws Exception {
        RecycleBin.setMode(context, RecycleBin.MODE_ASK);
        RecycleBin.setLastChoice(context, true);
        openHost(BuiltInThemes.LIGHT_ID);
        View dialog = clickDeleteAndGetDialog();
        CheckBox recycleChoice = findCheckBox(dialog);
        assertNotNull("Ask mode shows a recycle-bin checkbox", recycleChoice);
        instrumentation.runOnMainSync(() -> assertTrue("Checkbox uses the saved choice",
                recycleChoice.isChecked()));
        String firstOrigin = fixture.getAbsolutePath();
        File firstBinned = new File(recycleBinDir, fixture.getName());
        byte[] originalBytes = Files.readAllBytes(fixture.toPath());
        clickButton(dialog, android.R.id.button1);
        confirmSensitiveDelete();
        pollUntil(() -> !fixture.exists() && firstBinned.isFile(),
                "Saved ask choice moves image into recycle bin");
        org.junit.Assert.assertArrayEquals(originalBytes, Files.readAllBytes(firstBinned.toPath()));
        assertTrue("Ask choice stays enabled", RecycleBin.lastChoiceEnabled(context));
        boolean firstRecorded = false;
        for (RecycleBin.Entry entry : RecycleBin.entries(context)) {
            if (firstOrigin.equals(entry.originPath)) firstRecorded = true;
        }
        assertTrue("Recycle-bin metadata stores the ask-mode origin", firstRecorded);

        closeHost();
        fixture = new File(fixtureDir, "two.png");
        writeFixture();
        openHost(BuiltInThemes.LIGHT_ID);
        View secondDialog = clickDeleteAndGetDialog();
        CheckBox secondChoice = findCheckBox(secondDialog);
        assertNotNull("Ask mode shows the checkbox again", secondChoice);
        instrumentation.runOnMainSync(() -> {
            assertTrue("Checkbox restores the saved choice", secondChoice.isChecked());
            secondChoice.setChecked(false);
        });
        clickButton(secondDialog, android.R.id.button1);
        confirmSensitiveDelete();
        pollUntil(() -> !fixture.exists(), "Unchecked ask choice permanently deletes image");
        assertFalse("Ask choice stores the unchecked state", RecycleBin.lastChoiceEnabled(context));
        assertFalse("Unchecked image does not enter recycle bin",
                new File(recycleBinDir, fixture.getName()).exists());
        closeHost();
    }

    private void confirmSensitiveDelete() throws Exception {
        AtomicReference<View> warning = new AtomicReference<>();
        pollUntil(() -> {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown()) continue;
                TextView title = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (title == null) continue;
                String value = title.getText().toString();
                if (value.equals(host.getString(R.string.warning_dangerous_directory))
                        || value.equals(host.getString(R.string.dead_man_title))
                        || value.equals(host.getString(R.string.dead_man_title_critical))) {
                    warning.set(root);
                    return true;
                }
            }
            return false;
        }, "Sensitive private path requires another confirmation");
        View dialog = warning.get();
        pollUntil(() -> {
            View button = dialog.findViewById(android.R.id.button1);
            return button != null && button.isEnabled();
        }, "Safety countdown completes");
        clickButton(dialog, android.R.id.button1);
    }

    private static String allText(View view) {
        StringBuilder result = new StringBuilder();
        if (view instanceof TextView text) result.append(text.getText());
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) result.append(allText(group.getChildAt(i)));
        }
        return result.toString();
    }

    private void writeFixture() throws Exception {
        Bitmap bitmap = Bitmap.createBitmap(80, 100, Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(Color.RED);
        try (FileOutputStream out = new FileOutputStream(fixture)) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out));
        }
        bitmap.recycle();
    }

    @Test public void subtitleLabelUsesOnSurfaceVariantToken() throws Exception {
        openHost(BuiltInThemes.DARK_ID);
        instrumentation.runOnMainSync(() -> {
            TextView subtitle = host.findViewById(R.id.subtitleText);
            assertNotNull("Subtitle present", subtitle);
            assertEquals("Subtitle uses colorOnSurfaceVariant token",
                    MaterialColors.getColor(host,
                            com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY),
                    subtitle.getCurrentTextColor());
        });
        closeHost();
    }

    @Test public void zoomRestoredAcrossRecreation() throws Exception {
        openHost(BuiltInThemes.DARK_ID);
        pollUntil(() -> {
            ZoomableImageView image = currentZoomView();
            return image != null && image.getDrawable() != null;
        }, "Page image shown");
        float[] zoom = new float[9];
        zoom[0] = 2f;
        zoom[4] = 2f;
        instrumentation.runOnMainSync(() -> currentZoomView().restoreZoomState(zoom));
        instrumentation.runOnMainSync(() -> assertEquals("Zoom applied before recreation",
                2f, currentZoomView().getCurrentScale(), 0.01f));

        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                ImageViewerActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(host::recreate);
            ImageViewerActivity restored = (ImageViewerActivity)
                    instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
            assertNotNull("Viewer recreated", restored);
            host = restored;
        } finally {
            instrumentation.removeMonitor(monitor);
        }
        instrumentation.waitForIdleSync();
        pollUntil(() -> {
            ZoomableImageView image = currentZoomView();
            return image != null && Math.abs(image.getCurrentScale() - 2f) < 0.01f;
        }, "Zoom restored after recreation");
        instrumentation.runOnMainSync(() -> assertEquals("Zoom restored after recreation",
                2f, currentZoomView().getCurrentScale(), 0.01f));
        closeHost();
    }

    private ZoomableImageView currentZoomView() {
        try {
            java.lang.reflect.Field pagerField =
                    ImageViewerActivity.class.getDeclaredField("pager");
            pagerField.setAccessible(true);
            RecyclerView pager = (RecyclerView) pagerField.get(host);
            if (pager == null) return null;
            RecyclerView.ViewHolder holder = pager.findViewHolderForAdapterPosition(0);
            if (holder == null) return null;
            java.lang.reflect.Field imageField =
                    holder.getClass().getDeclaredField("imageView");
            imageField.setAccessible(true);
            return (ZoomableImageView) imageField.get(holder);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private void openHost(String theme) throws Exception {
        instrumentation.runOnMainSync(() -> ThemeRegistry.setCurrentId(context, theme));
        host = (ImageViewerActivity) instrumentation.startActivitySync(new Intent(context,
                ImageViewerActivity.class)
                .putExtra("image_path", fixture.getAbsolutePath())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        pollUntil(() -> host.findViewById(R.id.btnInfo) != null
                && host.findViewById(R.id.btnInfo).isShown(), "Viewer laid out");
    }

    private void closeHost() {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    private View clickDeleteAndGetDialog() throws Exception {
        View delete = host.findViewById(R.id.btnDelete);
        instrumentation.runOnMainSync(() -> assertTrue(delete.performClick()));
        View dialog = pollByTitle(host.getString(R.string.warning), 30_000);
        assertNotNull("Delete confirmation shown", dialog);
        return dialog;
    }

    private static CheckBox findCheckBox(View view) {
        if (view instanceof CheckBox checkBox) return checkBox;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                CheckBox found = findCheckBox(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void removeTree(File file) {
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) for (File child : children) removeTree(child);
        }
        file.delete();
    }

    private View pollByTitle(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                TextView candidate = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (candidate != null && title.contentEquals(candidate.getText())) return root;
            }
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
        assertFalse("Dialog dismissed", attached[0]);
    }

    private void clickButton(View dialog, int id) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View button = dialog.findViewById(id);
            assertNotNull("Button present: " + id, button);
            assertTrue("Button click handled: " + id, button.performClick());
        });
        instrumentation.waitForIdleSync();
    }

    private void assertButton48(View dialog, int id) throws Exception {
        pollUntil(() -> {
            View button = dialog.findViewById(id);
            return button != null && button.getHeight() >= dp(48) && isAppFont((TextView) button);
        }, "Button keeps 48dp + app font: " + id);
    }

    private boolean isAppFont(TextView view) {
        android.graphics.Typeface font = AppFont.typeface(view.getContext());
        if (font == null || view == null) return false;
        android.graphics.Typeface actual = view.getTypeface();
        int style = actual == null ? android.graphics.Typeface.NORMAL : actual.getStyle();
        return android.graphics.Typeface.create(font, style).equals(actual);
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

    private int dp(int value) {
        return Math.round(value * host.getResources().getDisplayMetrics().density);
    }

    private static android.app.Activity ownerActivity(View root) {
        Context owner = root.getContext();
        while (owner instanceof android.content.ContextWrapper wrapper) {
            if (owner instanceof android.app.Activity activity) return activity;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof android.app.Activity activity ? activity : null;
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
                java.util.Set<String> strings = new HashSet<>();
                for (Object item : set) strings.add(String.valueOf(item));
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        assertTrue("Preferences restored", edit.commit());
    }
}
