package io.github.abdurazaaqmohammed.feature.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;

import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.radiobutton.MaterialRadioButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.apk.ApkInfoDialogs;
import io.github.abdurazaaqmohammed.feature.apk.ApkMoreMenuOrder;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/**
 * REFACTOR dialog migration (§8.151, #151): shared Material controls with
 * builder context (material radios at 48dp, outlined prefix field, outlined
 * picker buttons, MpFields switches), mode-driven visibility, and keep-open
 * validation (invalid prefix / missing mapping keep the dialog open with
 * feedback, §8.148 pattern). Driven through the same
 * {@code dispatchApkMoreAction(REFACTOR)} the more-menu row calls, on a
 * MainActivity host with the shared aapt2-fixture APK (all-files-access
 * granted in setUp, else MainActivity redirects to Settings and detaches
 * dialogs); successful refactor execution itself is out of scope (dialog
 * construction/validation is the migrated surface).
 */
@SdkSuppress(minSdkVersion = 29)
public class RefactorDialogInstrumentedTest {

    private final Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainActivity host;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fixture;
    private final ConcurrentLinkedQueue<String> toastTexts =
            new ConcurrentLinkedQueue<>();

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        fixture = new File(context.getCacheDir(), "refactor-fixture.apk");
        if (fixture.exists()) fixture.delete();
        try (InputStream in = instrumentation.getContext().getAssets()
                .open("aapt2-fixture.apk");
             FileOutputStream out = new FileOutputStream(fixture)) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
        }
        assertTrue("APK fixture copied", fixture.isFile() && fixture.length() > 0);
        // MainActivity redirects to the All-files-access settings page
        // without this grant, detaching any dialog shown from it.
        try (android.os.ParcelFileDescriptor descriptor = instrumentation.getUiAutomation()
                .executeShellCommand("appops set " + context.getPackageName()
                        + " MANAGE_EXTERNAL_STORAGE allow");
             InputStream input = new android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            byte[] buffer = new byte[4096];
            while (input.read(buffer) != -1) { /* wait for appops */ }
        }
        prefs.edit().putString("resguardPrefix", "r")
                .putBoolean("cleanMeta", true).commit();
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        instrumentation.getUiAutomation().setOnAccessibilityEventListener(event -> {
            if (event.getEventType()
                    == android.view.accessibility.AccessibilityEvent
                            .TYPE_NOTIFICATION_STATE_CHANGED) {
                for (CharSequence text : event.getText()) {
                    if (text != null) toastTexts.add(text.toString());
                }
            }
        });
    }

    @After public void tearDown() {
        instrumentation.getUiAutomation().setOnAccessibilityEventListener(null);
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> restore(prefs, prefsBefore));
            instrumentation.waitForIdleSync();
        }
        if (fixture != null && fixture.exists()) fixture.delete();
    }

    @Test public void refactorDialogModesFieldsAndKeepOpenValidation()
            throws Exception {
        ApkInfoDialogs dialogs = new ApkInfoDialogs(host, new DialogUtil(host),
                null, true, null, null, null);
        // Drive the same dispatch the more-menu row click performs
        // (showApkMoreDialog's row listener dismisses, then dispatches);
        // the menu list plumbing itself is generic RecyclerView wiring.
        Method dispatch = ApkInfoDialogs.class.getDeclaredMethod(
                "dispatchApkMoreAction", String.class, File.class, String.class,
                String.class, boolean.class);
        dispatch.setAccessible(true);
        instrumentation.runOnMainSync(() -> {
            try {
                dispatch.invoke(dialogs, ApkMoreMenuOrder.REFACTOR, fixture,
                        fixture.getName(), fixture.getAbsolutePath(), true);
            } catch (Exception e) {
                throw new AssertionError("dispatchApkMoreAction failed", e);
            }
        });
        instrumentation.waitForIdleSync();

        // Refactor dialog: material radios present, repair checked by default.
        MaterialRadioButton repair = pollRadio(
                context.getString(R.string.refactor_mode_repair), 30_000);
        assertNotNull("Repair radio present", repair);
        assertTrue("Repair checked by default", repair.isChecked());
        MaterialRadioButton obfuscate = findRadioByText(
                context.getString(R.string.refactor_mode_obfuscate));
        MaterialRadioButton restore = findRadioByText(
                context.getString(R.string.refactor_mode_restore));
        assertNotNull("Obfuscate radio present", obfuscate);
        assertNotNull("Restore radio present", restore);
        captureRefactor("radios");
        int min48 = Math.round(48 * host.getResources().getDisplayMetrics().density);
        long heightDeadline = SystemClock.uptimeMillis() + 10_000;
        int radioHeight = 0;
        while (SystemClock.uptimeMillis() < heightDeadline) {
            AtomicIntegerHolder current = new AtomicIntegerHolder();
            instrumentation.runOnMainSync(() -> current.value = repair.getHeight());
            radioHeight = current.value;
            if (radioHeight >= min48) break;
            Thread.sleep(200);
        }
        assertTrue("Radio height >= 48dp: " + radioHeight,
                radioHeight >= min48);

        TextInputLayout prefixLayout = findPrefixLayout();
        assertNotNull("Prefix outlined field present", prefixLayout);
        assertEquals("Prefix field is outlined",
                TextInputLayout.BOX_BACKGROUND_OUTLINE,
                prefixLayout.getBoxBackgroundMode());
        assertTrue("Prefix edit is TextInputEditText",
                prefixLayout.getEditText() instanceof TextInputEditText);
        assertEquals("Prefix seeded from pref", "r",
                prefixLayout.getEditText().getText().toString());

        // Repair mode (default): public-xml picker + fix-types visible,
        // prefix + mapping hidden.
        assertEquals("Prefix hidden in repair mode", View.GONE,
                prefixLayout.getVisibility());
        View mappingButton = findButtonByText(
                context.getString(R.string.resguard_mapping_pick));
        assertNotNull("Mapping picker present", mappingButton);
        pollVisibility(mappingButton, View.GONE);
        View publicXmlButton = findButtonByText(context.getString(R.string.public_xml));
        assertNotNull("Public-xml picker present", publicXmlButton);
        assertEquals("Public-xml picker visible in repair mode", View.VISIBLE,
                publicXmlButton.getVisibility());

        // Switch pref persistence: toggle cleanMeta off and back on.
        MaterialSwitch cleanMeta = findSwitchByText(
                context.getString(R.string.clean_meta));
        assertNotNull("Clean-meta switch present", cleanMeta);
        assertTrue("Clean-meta seeded checked", cleanMeta.isChecked());
        instrumentation.runOnMainSync(cleanMeta::performClick);
        instrumentation.waitForIdleSync();
        assertTrue("Clean-meta toggle persists immediately",
                !prefs.getBoolean("cleanMeta", true));
        instrumentation.runOnMainSync(cleanMeta::performClick);
        instrumentation.waitForIdleSync();
        assertTrue("Clean-meta toggle back persists",
                prefs.getBoolean("cleanMeta", false));

        // Obfuscate mode: prefix visible; invalid prefix keeps dialog open.
        instrumentation.runOnMainSync(obfuscate::performClick);
        instrumentation.waitForIdleSync();
        pollVisibility(prefixLayout, View.VISIBLE);
        instrumentation.runOnMainSync(() ->
                prefixLayout.getEditText().setText("../evil"));
        clickRefactorButton();
        pollToastContaining("Invalid resource root prefix", 15_000);
        Thread.sleep(1_500);
        assertNotNull("Dialog stays open on invalid prefix (§8.151)",
                pollRadio(context.getString(R.string.refactor_mode_obfuscate), 5_000));

        // Restore mode: mapping picker visible; missing mapping keeps open.
        instrumentation.runOnMainSync(() -> prefixLayout.getEditText().setText("r"));
        instrumentation.runOnMainSync(restore::performClick);
        instrumentation.waitForIdleSync();
        pollVisibility(mappingButton, View.VISIBLE);
        clickRefactorButton();
        pollToastContaining(
                context.getString(R.string.resguard_mapping_missing), 15_000);
        Thread.sleep(1_500);
        assertNotNull("Dialog stays open on missing mapping",
                pollRadio(context.getString(R.string.refactor_mode_restore), 5_000));

        // Cancel dismisses with no execution.
        View dialog = windowContaining(context.getString(R.string.refactor_mode_restore));
        assertNotNull("Refactor dialog still present before Cancel", dialog);
        instrumentation.runOnMainSync(() -> {
            View cancel = dialog.findViewById(android.R.id.button2);
            assertNotNull("Cancel button present", cancel);
            cancel.performClick();
        });
        instrumentation.waitForIdleSync();
        Thread.sleep(1_000);
        assertTrue("Refactor dialog dismissed on Cancel",
                windowContaining(context.getString(R.string.refactor_mode_restore)) == null);
    }

    private void captureRefactor(String name) throws Exception {
        instrumentation.waitForIdleSync();
        android.graphics.Bitmap screenshot =
                instrumentation.getUiAutomation().takeScreenshot();
        assertNotNull(screenshot);
        try {
            File directory = new File(context.getExternalFilesDir(null), "refactor");
            assertTrue(directory.isDirectory() || directory.mkdirs());
            try (java.io.FileOutputStream out =
                         new java.io.FileOutputStream(new File(directory, name + ".png"))) {
                assertTrue(screenshot.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out));
            }
        } finally {
            screenshot.recycle();
        }
    }

    private void clickRefactorButton() throws Exception {
        View dialog = windowContaining(context.getString(R.string.refactor_mode_repair));
        assertNotNull("Refactor dialog present", dialog);
        instrumentation.runOnMainSync(() -> {
            View ok = dialog.findViewById(android.R.id.button1);
            assertNotNull("Refactor (OK) button present", ok);
            assertEquals("OK button label", context.getString(R.string.refactor),
                    ok instanceof TextView ? ((TextView) ok).getText().toString() : null);
            ok.performClick();
        });
        instrumentation.waitForIdleSync();
    }




    private MaterialRadioButton pollRadio(String text, long timeoutMs)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            MaterialRadioButton radio = findRadioByText(text);
            if (radio != null) return radio;
            Thread.sleep(200);
        }
        return null;
    }

    private MaterialRadioButton findRadioByText(String text) {
        View dialog = windowContaining(text);
        return dialog == null ? null : findByText(dialog, MaterialRadioButton.class, text);
    }

    private MaterialSwitch findSwitchByText(String text) {
        View dialog = windowContaining(context.getString(R.string.refactor_mode_repair));
        return dialog == null ? null : findByText(dialog, MaterialSwitch.class, text);
    }

    private TextInputLayout findPrefixLayout() {
        View dialog = windowContaining(context.getString(R.string.refactor_mode_repair));
        if (dialog == null) return null;
        return findByHint(dialog);
    }

    private TextInputLayout findByHint(View view) {
        if (view instanceof TextInputLayout layout && layout.getHint() != null
                && context.getString(R.string.resguard_prefix_hint)
                        .contentEquals(layout.getHint())) {
            return layout;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextInputLayout found = findByHint(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private View findButtonByText(String text) {
        View dialog = windowContaining(context.getString(R.string.refactor_mode_repair));
        return dialog == null ? null
                : findByText(dialog, com.google.android.material.button.MaterialButton.class, text);
    }

    private void pollVisibility(View view, int expected) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10_000;
        int seen = -1;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicIntegerHolder current = new AtomicIntegerHolder();
            instrumentation.runOnMainSync(() -> current.value = view.getVisibility());
            seen = current.value;
            if (seen == expected) return;
            Thread.sleep(200);
        }
        assertEquals("Visibility", expected, seen);
    }

    private View windowContaining(String text) {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (ownerActivity(root) != host) continue;
            if (findTextViewContaining(root, text) != null) return root;
        }
        return null;
    }


    private void pollToastContaining(String needle, long timeoutMs)
            throws InterruptedException {
        // Extensions.showMessage renders a Snackbar in the host hierarchy;
        // some paths render a Toast. Accept either surface.
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (String seen : toastTexts) {
                if (seen.contains(needle)) return;
            }
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (findTextViewContaining(root, needle) != null) return;
            }
            Thread.sleep(200);
        }
        throw new AssertionError("Feedback containing '" + needle
                + "' not shown; seen toasts: " + toastTexts);
    }

    private static <T extends TextView> T findByText(View view, Class<T> type, String text) {
        if (type.isInstance(view) && text.equals(((TextView) view).getText().toString())) {
            return type.cast(view);
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                T found = findByText(group.getChildAt(i), type, text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static TextView findTextViewContaining(View view, String needle) {
        if (view instanceof TextView textView && textView.getText() != null
                && textView.getText().toString().contains(needle)) {
            return textView;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findTextViewContaining(group.getChildAt(i), needle);
                if (found != null) return found;
            }
        }
        return null;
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

    private static android.app.Activity ownerActivity(View root) {
        Context c = root.getContext();
        while (c instanceof android.content.ContextWrapper wrapper) {
            if (c instanceof android.app.Activity activity) return activity;
            c = wrapper.getBaseContext();
        }
        return c instanceof android.app.Activity activity ? activity : null;
    }

    private static final class AtomicIntegerHolder {
        int value = -1;
    }

    private static void restore(SharedPreferences preferences, Map<String, ?> snapshot) {
        SharedPreferences.Editor edit = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : snapshot.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof Boolean) edit.putBoolean(entry.getKey(), (Boolean) value);
            else if (value instanceof Integer) edit.putInt(entry.getKey(), (Integer) value);
            else if (value instanceof Long) edit.putLong(entry.getKey(), (Long) value);
            else if (value instanceof Float) edit.putFloat(entry.getKey(), (Float) value);
            else if (value instanceof String) edit.putString(entry.getKey(), (String) value);
            else if (value instanceof java.util.Set) {
                @SuppressWarnings("unchecked")
                java.util.Set<String> strings = (java.util.Set<String>) value;
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        edit.commit();
    }
}
