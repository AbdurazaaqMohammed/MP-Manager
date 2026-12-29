package io.github.abdurazaaqmohammed.feature.apk;
import io.github.abdurazaaqmohammed.ui.apk.ApkInfoDialogs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.radiobutton.MaterialRadioButton;
import com.google.android.material.textfield.TextInputEditText;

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
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.common.util.UIHelper;

/**
 * ApkInfoDialogs feedback routing: every former `Extensions.showMessage`
 * site now routes through `MpFeedback` anchored at the MainActivity bottom
 * bar. Driven through the refactor dialog's validation guards
 * (`onRefactorOk`), which return false and keep the dialog open on both the
 * missing-mapping and invalid-prefix paths.
 */
@SdkSuppress(minSdkVersion = 29)
public class ApkInfoFeedbackInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fontFile;
    private File fixtureApk;
    private MainActivity host;
    private ApkInfoDialogs dialogs;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        // Non-root startup so MainActivity never blocks on a su grant dialog.
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString("working_mode", "non_root")
                .putString("su_command", "/system/bin/false")
                .putBoolean("startup_request_root", false)
                .putBoolean("root_file_ops", false)
                .commit()));
        shellRead("appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        fontFile = new File(context.getFilesDir(), "apk-info-feedback-font.ttf");
        try (InputStream input = context.getAssets().open("fonts/mono.ttf")) {
            Files.copy(input, fontFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        fixtureApk = new File(context.getCacheDir(), "apk-info-probe.apk");
        Files.writeString(fixtureApk.toPath(), "probe", StandardCharsets.UTF_8);
        instrumentation.runOnMainSync(() -> assertTrue(prefs.edit()
                .putString(AppFont.PREF_KEY, fontFile.getAbsolutePath()).commit()));
        AppFont.invalidate();
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        dialogs = new ApkInfoDialogs(host, null, new UIHelper(host), true, null, null, null);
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
        if (fixtureApk != null) fixtureApk.delete();
    }

    @Test public void restoreWithoutMappingKeepsDialogOpen() throws Exception {
        boolean proceeded = invokeOnRefactorOk(false, true, "r", "");
        assertFalse("Missing mapping keeps the refactor dialog open", proceeded);
        pollUntil(() -> findTextInHost(
                        context.getString(R.string.resguard_mapping_missing)) != null,
                "Missing-mapping feedback shown");
    }

    @Test public void invalidPrefixKeepsDialogOpen() throws Exception {
        boolean proceeded = invokeOnRefactorOk(true, false, "bad//prefix", "unused-mapping");
        assertFalse("Invalid prefix keeps the refactor dialog open", proceeded);
        pollUntil(() -> findTextContainingInHost("Invalid resource root prefix") != null,
                "Invalid-prefix feedback shown");
    }

    private boolean invokeOnRefactorOk(boolean obfuscate, boolean restore,
                                       String prefix, String mapping) throws Exception {
        AtomicReference<Boolean> result = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            MaterialRadioButton obfuscateMode = new MaterialRadioButton(host);
            obfuscateMode.setChecked(obfuscate);
            MaterialRadioButton restoreMode = new MaterialRadioButton(host);
            restoreMode.setChecked(restore);
            TextInputEditText prefixInput = new TextInputEditText(host);
            prefixInput.setText(prefix);
            try {
                Method method = ApkInfoDialogs.class.getDeclaredMethod("onRefactorOk",
                        UiStorePort.Store.class, MaterialRadioButton.class,
                        MaterialRadioButton.class, TextInputEditText.class,
                        String[].class, String[].class, File.class, File.class, String.class);
                method.setAccessible(true);
                UiStorePort.Store settings = ServiceLocator.get().uiStore()
                        .open(context.getPackageName() + "_preferences");
                result.set((Boolean) method.invoke(dialogs, settings, obfuscateMode, restoreMode,
                        prefixInput, new String[]{mapping}, new String[]{""},
                        fixtureApk, new File(fixtureApk.getParentFile(), "out.apk"),
                        "probe.apk"));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        instrumentation.waitForIdleSync();
        assertNotNull("Refactor dispatch returned", result.get());
        return result.get();
    }

    private TextView findTextInHost(String text) {
        View decor = host.getWindow().getDecorView();
        for (TextView candidate : all(decor, TextView.class)) {
            if (candidate.getText() != null && text.contentEquals(candidate.getText())) {
                return candidate;
            }
        }
        return null;
    }

    private TextView findTextContainingInHost(String needle) {
        View decor = host.getWindow().getDecorView();
        for (TextView candidate : all(decor, TextView.class)) {
            if (candidate.getText() != null
                    && candidate.getText().toString().contains(needle)) {
                return candidate;
            }
        }
        return null;
    }

    private void pollUntil(java.util.function.BooleanSupplier condition, String what)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < deadline) {
            boolean[] ok = {false};
            instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
            if (ok[0]) return;
            Thread.sleep(120);
        }
        boolean[] ok = {false};
        instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
        assertTrue(what, ok[0]);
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
