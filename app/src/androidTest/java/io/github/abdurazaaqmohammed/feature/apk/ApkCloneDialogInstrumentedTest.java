package io.github.abdurazaaqmohammed.feature.apk;
import io.github.abdurazaaqmohammed.ui.apk.ApkOverlayTools;
import io.github.abdurazaaqmohammed.ui.apk.ApkInfoDialogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityEvent;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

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
import io.github.abdurazaaqmohammed.re.api.ApkSignatureDialogsApi;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.apk.ApkManifestEditor;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.common.util.UIHelper;
import mt.modder.hub.apkCloner.util.ApkCloner;

/**
 * Clone dialog (Wave C clone/signing appearance): the APK more-menu Clone
 * entry opens the builder-context clone chooser with app-font chrome,
 * 48dp sign controls, and invalid-package feedback via MpFeedback. The
 * clone execution itself (engine + signing auth) is out of scope.
 */
@SdkSuppress(minSdkVersion = 29)
public class ApkCloneDialogInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fontFile;
    private MainActivity host;
    private final ConcurrentLinkedQueue<String> toastTexts =
            new ConcurrentLinkedQueue<>();

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        fontFile = new File(context.getFilesDir(), "clone-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath())
                .putBoolean("autosign", true)
                .remove("apk_more_menu_hidden_ids")
                .remove("apk_more_menu_order").commit()));
        AppFont.invalidate();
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
        if (fontFile != null) fontFile.delete();
    }

    @Test public void cloneDialogChromeAndInvalidNameFeedback() throws Exception {
        File apkFile = new File(context.getApplicationInfo().sourceDir);
        String apkPath = apkFile.getAbsolutePath();
        String pkgName = context.getPackageName();

        instrumentation.runOnMainSync(() -> {
            DialogUtil dialogUtil = new DialogUtil(host);
            UIHelper uiHelper = new UIHelper(host);
            ApkInfoDialogs dialogs = new ApkInfoDialogs(host, dialogUtil, uiHelper, true,
                    new ApkManifestEditor(host, dialogUtil, uiHelper),
                    new FakeSignatureDialogs(),
                    new ApkOverlayTools(host, dialogUtil, uiHelper, true));
            invokeShowApkMoreDialog(dialogs, apkFile, apkPath);
        });

        View moreMenu = pollWindowWithId(R.id.apkMoreMenuList, 30_000);
        assertNotNull("APK more menu shown", moreMenu);
        String cloneLabel = ApkMoreMenuOrder.labelFor(host, ApkMoreMenuOrder.CLONE);
        // Click by adapter position atomically: a holder captured before
        // scrolling recycles to a different row (stale-holder dispatch).
        java.util.List<String> visibleActions = new java.util.ArrayList<>();
        java.util.Set<String> hidden = ApkMoreMenuOrder.getHiddenIds(host);
        for (String id : ApkMoreMenuOrder.load(host)) {
            if (!hidden.contains(id)) visibleActions.add(id);
        }
        int cloneIndex = visibleActions.indexOf(ApkMoreMenuOrder.CLONE);
        assertTrue("Clone action visible in more menu order", cloneIndex >= 0);
        pollUntil(() -> {
            // pollUntil already executes the condition on the main thread.
            RecyclerView list = find(moreMenu, RecyclerView.class);
            if (list == null) return false;
            list.scrollToPosition(cloneIndex);
            RecyclerView.ViewHolder holder =
                    list.findViewHolderForAdapterPosition(cloneIndex);
            return holder != null && rowTextContains(holder.itemView, cloneLabel)
                    && holder.itemView.performClick();
        }, "Clone row clicked by adapter position");

        View dialog = pollWindowWithId(R.id.package_name_input, 30_000);
        assertNotNull("Clone dialog shown; windows=" + dumpWindows(), dialog);
        pollUntil(() -> {
            TextView input = dialog.findViewById(R.id.package_name_input);
            return input != null && input.getText() != null
                    && input.getText().length() > 0;
        }, "Package name preset laid out");
        instrumentation.runOnMainSync(() -> {
            TextView input = dialog.findViewById(R.id.package_name_input);
            assertEquals("Preset is the end-char-shifted package name",
                    ApkCloner.changeEndCharacter(pkgName), input.getText().toString());
            assertAppFont(input, "package input");
            TextView clone = dialog.findViewById(android.R.id.button1);
            assertEquals(host.getString(R.string.clone), clone.getText().toString());
            assertAppFont(clone, "clone action");
            TextView cancel = dialog.findViewById(android.R.id.button2);
            assertAppFont(cancel, "clone cancel");
            View autosign = dialog.findViewById(R.id.autosign);
            assertTrue("Autosign checkbox keeps 48dp", autosign.getHeight() >= dp(48));
            View signSettings = dialog.findViewById(R.id.sign_settings);
            assertTrue("Sign settings button keeps 48dp",
                    signSettings.getHeight() >= dp(48));
        });
        assertButton48(dialog, android.R.id.button1);
        assertButton48(dialog, android.R.id.button2);

        // Invalid name: keep-open handler fires MpFeedback, dialog stays.
        instrumentation.runOnMainSync(() -> {
            TextView input = dialog.findViewById(R.id.package_name_input);
            input.setText("bad name!");
            assertTrue(dialog.findViewById(android.R.id.button1).performClick());
        });
        String expected = host.getString(R.string.invalid_pkg_name);
        pollUntil(() -> toastTexts.contains(expected) || decorTextShown(expected),
                "Invalid-name feedback shown; toasts=" + toastTexts);
        assertTrue("Dialog stays open after invalid name", dialog.isAttachedToWindow());

        clickButton(dialog, android.R.id.button2);
        awaitDetached(dialog);
    }

    private void invokeShowApkMoreDialog(ApkInfoDialogs dialogs, File apkFile, String apkPath) {
        try {
            Method method = ApkInfoDialogs.class.getDeclaredMethod(
                    "showApkMoreDialog", File.class, String.class, String.class, boolean.class);
            method.setAccessible(true);
            method.invoke(dialogs, apkFile, "sample.apk", apkPath, true);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    /** Minimal fake: the clone flow never opens the signature dialog. */
    private static final class FakeSignatureDialogs implements ApkSignatureDialogsApi {
        File lastShown;

        @Override public void showSignatureHealthDialog(File apk) { lastShown = apk; }
    }

    private static <T extends View> T find(View view, Class<T> type) {
        if (type.isInstance(view)) return type.cast(view);
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                T found = find(group.getChildAt(i), type);
                if (found != null) return found;
            }
        }
        return null;
    }

    private boolean rowTextContains(View row, String needle) {
        for (TextView text : all(row, TextView.class)) {
            if (text.getText() != null && text.getText().toString().contains(needle)) return true;
        }
        return false;
    }

    private View findRowContaining(View root, String needle) {
        for (RecyclerView recycler : all(root, RecyclerView.class)) {
            for (int i = 0; i < recycler.getChildCount(); i++) {
                View row = recycler.getChildAt(i);
                for (TextView text : all(row, TextView.class)) {
                    if (text.getText() != null && text.getText().toString().contains(needle)) {
                        return row;
                    }
                }
            }
        }
        return null;
    }

    private boolean decorTextShown(String expected) {
        for (TextView text : all(host.getWindow().getDecorView(), TextView.class)) {
            if (text.getText() != null && expected.contentEquals(text.getText())) return true;
        }
        return false;
    }

    private String dumpWindows() {
        List<String> dumps = new ArrayList<>();
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != host) continue;
            List<String> texts = new ArrayList<>();
            for (TextView text : all(root, TextView.class)) {
                if (text.getText() != null && !text.getText().toString().isEmpty()
                        && text.isShown()) {
                    texts.add(text.getText().toString());
                }
            }
            if (!texts.isEmpty()) dumps.add(texts.toString());
        }
        return dumps.toString();
    }

    private View pollWindowWithId(int id, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host || !root.isShown() || !root.isLaidOut()
                        || root == host.getWindow().peekDecorView()) continue;
                if (root.findViewById(id) != null) return root;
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
