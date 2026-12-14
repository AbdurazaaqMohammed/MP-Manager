package io.github.abdurazaaqmohammed.ui.viewer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;
import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

/**
 * ImageEdit dialog tail (Wave F): custom-aspect and resize forms on
 * builder-context MpFields with shared chrome, EXIF editor on bounded
 * scroll with MpFields fields and 48dp calendar buttons, strip-metadata
 * confirmation, and the more-menu via PopupMenus. The framework
 * date/time pickers keep their activity construction (unchanged).
 */
@SdkSuppress(minSdkVersion = 29)
public class ImageEditDialogsInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fixtureDir;
    private File fixture;
    private File fontFile;
    private ImageEditActivity host;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        fixtureDir = new File(context.getCacheDir(), "image-edit-fixture");
        assertTrue(fixtureDir.isDirectory() || fixtureDir.mkdirs());
        fixture = new File(fixtureDir, "edit.jpg");
        Bitmap bitmap = Bitmap.createBitmap(80, 100, Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(Color.BLUE);
        try (FileOutputStream out = new FileOutputStream(fixture)) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out));
        }
        bitmap.recycle();
        fontFile = new File(fixtureDir, "image-edit-font.ttf");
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
        ImageEditActivity.sessionPath = null;
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> {
                restore(prefs, prefsBefore);
                AppFont.invalidate();
                ThemeRegistry.reload(context);
            });
        }
        if (fixtureDir != null && fixtureDir.exists()) {
            File[] files = fixtureDir.listFiles();
            if (files != null) for (File file : files) file.delete();
            fixtureDir.delete();
        }
    }

    @Test public void customAspectAndResizeDialogs() throws Exception {
        byte[] fixtureBefore = Files.readAllBytes(fixture.toPath());
        openHost(BuiltInThemes.DARK_ID);

        // Custom aspect: W:H MpFields pair.
        clickButtonByText(host.getString(R.string.custom));
        View aspect = pollByTitle(host.getString(R.string.img_aspect), 30_000);
        assertNotNull("Custom aspect dialog shown", aspect);
        instrumentation.runOnMainSync(() -> {
            assertAppFont(aspect.findViewById(androidx.appcompat.R.id.alertTitle),
                    "aspect title");
            List<TextInputLayout> fields = all(aspect, TextInputLayout.class);
            assertEquals("Two aspect fields", 2, fields.size());
            assertEquals("W", String.valueOf(fields.get(0).getHint()));
            assertEquals("H", String.valueOf(fields.get(1).getHint()));
            assertEquals("3", fields.get(0).getEditText().getText().toString());
            assertEquals("2", fields.get(1).getEditText().getText().toString());
            assertAppFont(fields.get(0).getEditText(), "W input");
            assertAppFont(fields.get(1).getEditText(), "H input");
            fields.get(0).getEditText().setText("4");
        });
        assertButton48(aspect, android.R.id.button1);
        assertButton48(aspect, android.R.id.button2);
        clickButton(aspect, android.R.id.button1);
        awaitDetached(aspect);

        // Resize: labeled fields seeded from image dims, keep-aspect sync.
        clickButtonByText(host.getString(R.string.crop));
        View resize = pollByTitle(host.getString(R.string.resize_and_save), 30_000);
        assertNotNull("Resize dialog shown", resize);
        final EditText[] widthHolder = new EditText[1];
        final EditText[] heightHolder = new EditText[1];
        final String[] expectedSync = {null};
        instrumentation.runOnMainSync(() -> {
            assertEquals("Requested theme applied", BuiltInThemes.DARK_ID,
                    ThemeRegistry.appliedBaseId(host));
            assertAppFont(resize.findViewById(androidx.appcompat.R.id.alertTitle),
                    "resize title");
            List<TextInputLayout> fields = all(resize, TextInputLayout.class);
            assertEquals("Two resize fields", 2, fields.size());
            assertEquals(host.getString(R.string.width), String.valueOf(fields.get(0).getHint()));
            assertEquals(host.getString(R.string.height), String.valueOf(fields.get(1).getHint()));
            widthHolder[0] = fields.get(0).getEditText();
            heightHolder[0] = fields.get(1).getEditText();
            // Seeded from the current crop rect (the aspect leg above
            // constrained it), so derive the sync expectation from the
            // seeded ratio instead of assuming full-image dimensions.
            int seedW = Integer.parseInt(widthHolder[0].getText().toString());
            int seedH = Integer.parseInt(heightHolder[0].getText().toString());
            assertTrue("Seeded from crop dims", seedW > 0 && seedH > 0);
            expectedSync[0] = String.valueOf(Math.round(40f * seedH / seedW));
            assertAppFont(widthHolder[0], "width input");
            List<MaterialCheckBox> boxes = all(resize, MaterialCheckBox.class);
            assertEquals("Two MpFields checkboxes", 2, boxes.size());
            assertTrue("Keep-aspect preset checked", boxes.get(0).isChecked());
            assertTrue("Keep-aspect keeps 48dp", boxes.get(0).getHeight() >= dp(48));
            assertAppFont(boxes.get(0), "keep-aspect checkbox");
            assertFalse("Stretch preset unchecked", boxes.get(1).isChecked());
            // The production watcher syncs only from the focused field.
            assertTrue("Width field takes focus", widthHolder[0].requestFocus());
            widthHolder[0].setText("40");
        });
        pollUntil(() -> expectedSync[0].contentEquals(heightHolder[0].getText()),
                "Keep-aspect syncs height for width 40 (expected " + expectedSync[0] + ")");
        assertButton48(resize, android.R.id.button1);
        assertButton48(resize, android.R.id.button2);
        assertButton48(resize, android.R.id.button3);
        clickButton(resize, android.R.id.button2);
        awaitDetached(resize);
        assertTrue("Cancel leaves the fixture bytes unchanged",
                Arrays.equals(fixtureBefore, Files.readAllBytes(fixture.toPath())));
        closeHost();
    }

    @Test public void exifEditorStripAndMoreMenu() throws Exception {
        openHost(BuiltInThemes.LIGHT_ID);

        // EXIF editor: bounded scroll, labeled fields, save persists artist.
        clickButtonByText(host.getString(R.string.img_exif));
        View exif = pollByTitle(host.getString(R.string.img_exif), 30_000);
        assertNotNull("EXIF editor shown", exif);
        pollUntil(() -> {
            List<TextInputLayout> fields = all(exif, TextInputLayout.class);
            return fields.size() >= 6 && fields.get(0).getHeight() > 0;
        }, "EXIF fields laid out");
        instrumentation.runOnMainSync(() -> {
            assertAppFont(exif.findViewById(androidx.appcompat.R.id.alertTitle), "exif title");
            List<NestedScrollView> scrolls = all(exif, NestedScrollView.class);
            assertFalse("EXIF body uses bounded scroll", scrolls.isEmpty());
            int cap55 = Math.round(
                    host.getResources().getDisplayMetrics().heightPixels * 0.55f);
            assertTrue("EXIF scroll stays within the 55% cap",
                    scrolls.get(0).getHeight() <= cap55);
            TextInputLayout artist = fieldByHint(exif, androidXExifArtistTag());
            assertNotNull("Artist field present", artist);
            assertAppFont(artist.getEditText(), "artist input");
            artist.getEditText().setText("Ada Lovelace");
            boolean calendar48 = false;
            for (View view : all(exif, View.class)) {
                CharSequence desc = view.getContentDescription();
                if (desc != null && host.getString(R.string.date_taken).contentEquals(desc)) {
                    calendar48 = view.getWidth() >= dp(48) && view.getHeight() >= dp(48);
                }
            }
            assertTrue("Date calendar button keeps a 48dp target", calendar48);
        });
        assertButton48(exif, android.R.id.button1);
        clickButton(exif, android.R.id.button1);
        awaitDetached(exif);
        // The save runs on the io executor; give it a moment, then reopen.
        Thread.sleep(1_500);
        clickButtonByText(host.getString(R.string.img_exif));
        View exif2 = pollByTitle(host.getString(R.string.img_exif), 30_000);
        assertNotNull("EXIF editor reshown", exif2);
        pollUntil(() -> {
            TextInputLayout artist = fieldByHintQuiet(exif2, androidXExifArtistTag());
            return artist != null && artist.getEditText() != null
                    && "Ada Lovelace".contentEquals(artist.getEditText().getText());
        }, "Artist persisted to the working copy EXIF");
        clickButton(exif2, android.R.id.button2);
        awaitDetached(exif2);

        // Strip metadata: confirmation chrome, cancel keeps everything.
        clickButtonByText(host.getString(R.string.img_strip_meta));
        View strip = pollByTitle(host.getString(R.string.img_strip_meta), 30_000);
        assertNotNull("Strip confirmation shown", strip);
        instrumentation.runOnMainSync(() -> {
            assertAppFont(strip.findViewById(androidx.appcompat.R.id.alertTitle), "strip title");
            assertAppFont(strip.findViewById(android.R.id.message), "strip message");
            TextView stripAction = strip.findViewById(android.R.id.button1);
            assertEquals(host.getString(R.string.img_strip), stripAction.getText().toString());
            assertAppFont(stripAction, "strip action");
        });
        assertButton48(strip, android.R.id.button1);
        assertButton48(strip, android.R.id.button2);
        clickButton(strip, android.R.id.button2);
        awaitDetached(strip);

        // More menu via PopupMenus: Save/Minimize/Exit rows.
        instrumentation.runOnMainSync(() -> {
            List<com.google.android.material.appbar.MaterialToolbar> toolbars =
                    all(host.getWindow().getDecorView(), com.google.android.material.appbar.MaterialToolbar.class);
            assertFalse("Toolbar present", toolbars.isEmpty());
            assertTrue("More action handled",
                    toolbars.get(0).getMenu().performIdentifierAction(R.id.action_more, 0));
        });
        View popup = pollPopupWindow(30_000);
        assertNotNull("More popup shown", popup);
        instrumentation.runOnMainSync(() -> {
            List<ListView> lists = all(popup, ListView.class);
            assertFalse("Popup list present", lists.isEmpty());
            boolean sawExit = false;
            for (TextView textView : all(lists.get(0), TextView.class)) {
                if (host.getString(R.string.exit).contentEquals(textView.getText())) {
                    sawExit = true;
                }
            }
            assertTrue("Exit row present in more popup", sawExit);
        });
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
        instrumentation.waitForIdleSync();
        closeHost();
    }

    private static String androidXExifArtistTag() {
        return androidx.exifinterface.media.ExifInterface.TAG_ARTIST;
    }

    private TextInputLayout fieldByHint(View root, String hint) {
        TextInputLayout field = fieldByHintQuiet(root, hint);
        assertNotNull("Field with hint " + hint, field);
        return field;
    }

    private TextInputLayout fieldByHintQuiet(View root, String hint) {
        for (TextInputLayout field : all(root, TextInputLayout.class)) {
            CharSequence fieldHint = field.getHint();
            if (fieldHint != null && hint.contentEquals(fieldHint)) return field;
        }
        return null;
    }

    private void clickButtonByText(String text) throws Exception {
        instrumentation.runOnMainSync(() -> {
            View decor = host.getWindow().peekDecorView();
            for (MaterialButton button : all(decor, MaterialButton.class)) {
                if (text.contentEquals(button.getText()) && button.isShown()) {
                    assertTrue("Button click handled: " + text, button.performClick());
                    return;
                }
            }
            throw new AssertionError("Button not found by text: " + text);
        });
        instrumentation.waitForIdleSync();
    }

    private void openHost(String theme) throws Exception {
        instrumentation.runOnMainSync(() -> {
            ThemeRegistry.setCurrentId(context, theme);
            ImageEditActivity.sessionPath = fixture.getAbsolutePath();
        });
        host = (ImageEditActivity) instrumentation.startActivitySync(
                new Intent(context, ImageEditActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        pollUntil(() -> host.getWindow().getDecorView().isLaidOut()
                && host.getWindow().getDecorView().getWidth() > 0, "Editor laid out");
    }

    private void closeHost() {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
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

    private View pollPopupWindow(long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                if (root.getClass().getName().contains("Popup")) return root;
                for (ListView list : all(root, ListView.class)) {
                    if (list.getChildCount() >= 3) return root;
                }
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

    private static void restore(SharedPreferences preferences, Map<String, ?> snapshot) {
        SharedPreferences.Editor edit = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Boolean flag) edit.putBoolean(entry.getKey(), flag);
            else if (value instanceof Integer number) edit.putInt(entry.getKey(), number);
            else if (value instanceof Long number) edit.putLong(entry.getKey(), number);
            else if (value instanceof Float number) edit.putFloat(entry.getKey(), number);
            else if (value instanceof String text) edit.putString(entry.getKey(), text);
            else if (value instanceof java.util.Set<?> set) {
                java.util.Set<String> strings = new java.util.HashSet<>();
                for (Object item : set) strings.add(String.valueOf(item));
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        assertTrue("Preferences restored", edit.commit());
    }
}
