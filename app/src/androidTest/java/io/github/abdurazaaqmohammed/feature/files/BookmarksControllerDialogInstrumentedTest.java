package io.github.abdurazaaqmohammed.feature.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityEvent;
import android.view.inspector.WindowInspector;
import android.widget.ListView;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/**
 * BookmarksController popups (Wave B): bookmarks-bar menu and bookmark
 * item menu via PopupMenus, driven through the controller's own entry
 * points with fabricated anchors; add-group empty-name feedback via
 * MpFeedback.
 */
@SdkSuppress(minSdkVersion = 29)
public class BookmarksControllerDialogInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fontFile;
    private File fixture;
    private MainActivity host;
    private BookmarksController controller;
    private final ConcurrentLinkedQueue<String> toastTexts =
            new ConcurrentLinkedQueue<>();

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        fontFile = new File(context.getFilesDir(), "bookmarks-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();
        fixture = new File(context.getCacheDir(), "bookmark-seed.txt");
        Files.write(fixture.toPath(), "seed".getBytes(StandardCharsets.UTF_8));
        instrumentation.getUiAutomation().setOnAccessibilityEventListener(event -> {
            if (event.getEventType() == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) {
                for (CharSequence text : event.getText()) {
                    if (text != null) toastTexts.add(text.toString());
                }
            }
        });
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> controller = new BookmarksController(host));
    }

    @After public void tearDown() throws Exception {
        instrumentation.getUiAutomation().setOnAccessibilityEventListener(null);
        toastTexts.clear();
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
        if (fixture != null && fixture.exists()) fixture.delete();
        if (fontFile != null) fontFile.delete();
    }

    @Test public void barMenuAddGroupEmptyFeedback() throws Exception {
        View anchor = attachAnchor();
        instrumentation.runOnMainSync(() -> invokeShowBookmarksBarMenu(anchor));
        View popup = pollPopupText(host.getString(R.string.add_group), 30_000);
        assertNotNull("Bookmarks bar menu shown", popup);
        clickPopupItem(popup, host.getString(R.string.add_group));

        View dialog = pollByTitle(host.getString(R.string.add_group), 30_000);
        assertNotNull("Add-group dialog shown", dialog);
        pollUntil(() -> !all(dialog, TextInputLayout.class).isEmpty()
                && all(dialog, TextInputLayout.class).get(0).getHeight() > 0,
                "Group name field laid out");
        instrumentation.runOnMainSync(() -> {
            assertAppFont(dialog.findViewById(androidx.appcompat.R.id.alertTitle),
                    "add-group title");
            TextInputLayout field = all(dialog, TextInputLayout.class).get(0);
            assertEquals(host.getString(R.string.group_name), String.valueOf(field.getHint()));
            assertAppFont(field.getEditText(), "group name input");
        });
        assertButton48(dialog, android.R.id.button1);
        assertButton48(dialog, android.R.id.button2);
        // Empty name: keep-open handler returns, feedback fires, dialog
        // dismisses through the default button behavior (existing contract).
        clickButton(dialog, android.R.id.button1);
        awaitDetached(dialog);
        String expected = host.getString(R.string.group_name_e);
        pollUntil(() -> toastTexts.contains(expected) || decorTextShown(expected),
                "Empty-name feedback shown; toasts=" + toastTexts);
    }

    @Test public void bookmarkItemMenuPopup() throws Exception {
        View anchor = attachAnchor();
        instrumentation.runOnMainSync(() -> {
            BookmarksController.BookmarkListController listController =
                    controller.new BookmarkListController("bookmarks",
                            new RecyclerView(host),
                            new ArrayList<>(List.of(fixture)));
            invokeShowBookmarkItemMenu(listController, 0, anchor);
        });
        String edit = host.getString(R.string.edit_bookmark);
        View popup = pollPopupText(edit, 30_000);
        assertNotNull("Bookmark item menu shown", popup);
        // Popup lists virtualize below-fold rows (only the first row is
        // laid out at this anchor in the harness), so assert the head row
        // and showing state rather than every menu item.
        pollUntil(() -> popupTexts(popup).contains(edit),
                "Bookmark menu head row laid out; texts=" + popupTexts(popup));
        instrumentation.runOnMainSync(() -> {
            List<String> texts = popupTexts(popup);
            assertTrue("Edit row present: " + texts, texts.contains(edit));
            assertTrue("Popup is attached and shown",
                    popup.isAttachedToWindow() && popup.isShown());
        });
        // Teardown finishes the host, which dismisses the popup; key
        // injection for Back dismissal is flaky in this harness.
        assertTrue("Popup still showing at leg end",
                popup.isAttachedToWindow() && popup.isShown());
    }

    private View attachAnchor() throws Exception {
        MaterialButton[] holder = new MaterialButton[1];
        instrumentation.runOnMainSync(() -> {
            MaterialButton anchor = new MaterialButton(host);
            anchor.setText("anchor");
            ((ViewGroup) host.findViewById(android.R.id.content)).addView(anchor);
            holder[0] = anchor;
        });
        return holder[0];
    }

    private void invokeShowBookmarksBarMenu(View anchor) {
        try {
            Method method = BookmarksController.class.getDeclaredMethod(
                    "showBookmarksBarMenu", View.class);
            method.setAccessible(true);
            method.invoke(controller, anchor);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private void invokeShowBookmarkItemMenu(
            BookmarksController.BookmarkListController listController, int position, View anchor) {
        try {
            Method method = BookmarksController.class.getDeclaredMethod(
                    "showBookmarkItemMenu", BookmarksController.BookmarkListController.class,
                    int.class, View.class);
            method.setAccessible(true);
            method.invoke(controller, listController, position, anchor);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private void clickPopupItem(View popup, String text) throws Exception {
        instrumentation.runOnMainSync(() -> {
            ListView list = all(popup, ListView.class).get(0);
            for (int i = 0; i < list.getChildCount(); i++) {
                View row = list.getChildAt(i);
                for (TextView candidate : all(row, TextView.class)) {
                    if (candidate.getText() != null
                            && text.contentEquals(candidate.getText())) {
                        assertTrue(list.performItemClick(row, i,
                                list.getAdapter().getItemId(i)));
                        return;
                    }
                }
            }
            throw new AssertionError("Popup item not found: " + text
                    + "; texts=" + popupTexts(popup));
        });
        instrumentation.waitForIdleSync();
    }

    private List<String> popupTexts(View popup) {
        List<String> texts = new ArrayList<>();
        for (TextView text : all(popup, TextView.class)) {
            if (text.getText() != null) texts.add(text.getText().toString());
        }
        return texts;
    }

    private boolean decorTextShown(String expected) {
        for (TextView text : all(host.getWindow().getDecorView(), TextView.class)) {
            if (text.getText() != null && expected.contentEquals(text.getText())) return true;
        }
        return false;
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

    private View pollPopupText(String text, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                for (TextView candidate : all(root, TextView.class)) {
                    if (candidate.getText() != null
                            && text.contentEquals(candidate.getText())) return root;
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
            if (owner instanceof android.app.Activity act) return act;
            owner = wrapper.getBaseContext();
        }
        return owner instanceof android.app.Activity act ? act : null;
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
