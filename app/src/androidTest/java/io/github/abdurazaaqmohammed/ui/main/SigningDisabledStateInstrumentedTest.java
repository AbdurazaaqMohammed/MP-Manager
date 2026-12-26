package io.github.abdurazaaqmohammed.ui.main;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.AutoCompleteTextView;
import android.widget.CompoundButton;
import android.widget.ListView;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.chip.Chip;
import com.google.android.material.textfield.TextInputLayout;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.signing.SignatureKeyDialog;
import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;
import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;

/**
 * Signing dialog disabled states + keystore-maker chips (§8.63 residue,
 * §8.109): password/biometric controls enable for a password keystore and
 * disable for PK8, in light and dark captures; RSA chips meet 48dp.
 *
 * <p>The host is relaunched after every theme change: changing the theme id
 * recreates the foreground activity, so the dialog must be shown from the
 * fresh instance or its async loader callbacks are correctly dropped as stale.
 */
public class SigningDisabledStateInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private ComponentGalleryActivity host;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private String savedTheme;
    private File keysDir;
    private File jksFixture;
    private File pk8Fixture;
    private int min48Px;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        min48Px = (int) (48 * context.getResources().getDisplayMetrics().density + 0.5f);
        savedTheme = ThemeRegistry.getCurrentId(context);
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        try (ParcelFileDescriptor descriptor = instrumentation.getUiAutomation().executeShellCommand(
                "appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
             InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            byte[] buffer = new byte[4096];
            while (input.read(buffer) != -1) { /* wait for appops */ }
        }
        keysDir = UiPrefs.keysDir(context);
        assertTrue(keysDir.isDirectory() || keysDir.mkdirs());
        jksFixture = new File(keysDir, "fixture-disabled-state.jks");
        pk8Fixture = new File(keysDir, "fixture-disabled-state.pk8");
        writeEmpty(jksFixture);
        writeEmpty(pk8Fixture);
    }

    @After public void tearDown() {
        finishHost();
        instrumentation.runOnMainSync(() -> {
            if (savedTheme != null) ThemeRegistry.setCurrentId(context, savedTheme);
            if (prefsBefore != null) restore(prefs, prefsBefore);
        });
        instrumentation.waitForIdleSync();
        if (jksFixture != null) jksFixture.delete();
        if (pk8Fixture != null) pk8Fixture.delete();
    }

    @Test public void disabledStatesAndChipTargets() throws Exception {
        // Light: JKS enables password/biometric, PK8 disables both.
        View dialog = openSigningDialog(BuiltInThemes.LIGHT_ID);
        AutoCompleteTextView pathInput = dialog.findViewById(R.id.actv_signature_key);
        TextView passwordEt = dialog.findViewById(R.id.et_password);
        CompoundButton cbBiometric = dialog.findViewById(R.id.cb_biometric);
        assertNotNull("Password field present", passwordEt);
        assertNotNull("Biometric switch present", cbBiometric);

        selectPathFromDropdown(pathInput, jksFixture.getAbsolutePath(), dialog);
        assertTrue("Password enabled for JKS", pollEnabled(passwordEt, cbBiometric, true, 15_000));
        capture("signing-enabled-light");

        selectPathFromDropdown(pathInput, pk8Fixture.getAbsolutePath(), dialog);
        assertTrue("Password+biometric disabled for PK8",
                pollEnabled(passwordEt, cbBiometric, false, 15_000));
        capture("signing-disabled-light");
        dismissDialog(dialog);

        // Dark: PK8 disabled appearance.
        dialog = openSigningDialog(BuiltInThemes.DARK_ID);
        pathInput = dialog.findViewById(R.id.actv_signature_key);
        passwordEt = dialog.findViewById(R.id.et_password);
        cbBiometric = dialog.findViewById(R.id.cb_biometric);
        selectPathFromDropdown(pathInput, pk8Fixture.getAbsolutePath(), dialog);
        assertTrue("Password+biometric disabled for PK8 (dark)",
                pollEnabled(passwordEt, cbBiometric, false, 15_000));
        capture("signing-disabled-dark");
        dismissDialog(dialog);

        // Black: PK8 disabled appearance (§8.71 residue, §8.124).
        dialog = openSigningDialog(BuiltInThemes.BLACK_ID);
        pathInput = dialog.findViewById(R.id.actv_signature_key);
        passwordEt = dialog.findViewById(R.id.et_password);
        cbBiometric = dialog.findViewById(R.id.cb_biometric);
        selectPathFromDropdown(pathInput, pk8Fixture.getAbsolutePath(), dialog);
        assertTrue("Password+biometric disabled for PK8 (black)",
                pollEnabled(passwordEt, cbBiometric, false, 15_000));
        capture("signing-disabled-black");
        dismissDialog(dialog);

        // Keystore maker: RSA chips meet 48dp (reopen in dark).
        dialog = openSigningDialog(BuiltInThemes.DARK_ID);
        View neutral = dialog.findViewById(android.R.id.button3);
        assertNotNull("New-key neutral action present", neutral);
        instrumentation.runOnMainSync(neutral::performClick);
        instrumentation.waitForIdleSync();
        List<Chip> chips = pollChips(30_000);
        assertEquals("Two RSA chips", 2, chips.size());
        for (Chip chip : chips) {
            assertTrue("Chip height >= 48dp: " + chip.getHeight() + " (" + chip.getText() + ")",
                    chip.getHeight() >= min48Px);
        }
        capture("keystore-maker-chips");
        instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
        instrumentation.waitForIdleSync();
    }

    private View openSigningDialog(String theme) throws Exception {
        finishHost();
        // Theme first, then a fresh host: setCurrentId recreates the foreground
        // activity, so the dialog must be shown from the new instance.
        instrumentation.runOnMainSync(() -> ThemeRegistry.setCurrentId(context, theme));
        host = (ComponentGalleryActivity) instrumentation.startActivitySync(
                new Intent(context, ComponentGalleryActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> SignatureKeyDialog.show(host));
        return pollDialog(context.getString(R.string.signature_key), 30_000);
    }

    private void finishHost() {
        if (host != null && !host.isDestroyed()) {
            ComponentGalleryActivity finishing = host;
            instrumentation.runOnMainSync(finishing::finish);
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    private void selectPathFromDropdown(AutoCompleteTextView pathInput, String path,
                                        View dialog) throws Exception {
        // Paths load asynchronously into the dropdown adapter; wait for ours.
        long deadline = SystemClock.uptimeMillis() + 20_000;
        int position = -1;
        while (SystemClock.uptimeMillis() < deadline && position < 0) {
            AtomicReference<Integer> found = new AtomicReference<>(-1);
            instrumentation.runOnMainSync(() -> {
                if (pathInput.getAdapter() == null) return;
                for (int i = 0; i < pathInput.getAdapter().getCount(); i++) {
                    if (path.equals(pathInput.getAdapter().getItem(i))) {
                        found.set(i);
                        break;
                    }
                }
            });
            position = found.get();
            if (position < 0) Thread.sleep(200);
        }
        assertTrue("Fixture path loaded into dropdown adapter", position >= 0);

        instrumentation.runOnMainSync(pathInput::showDropDown);
        instrumentation.waitForIdleSync();
        View popup = pollDropdownPopup(dialog, 15_000);
        assertNotNull("Path dropdown shown", popup);
        ListView list = find(popup, ListView.class);
        assertNotNull("Path list present", list);
        final int pos = position;
        instrumentation.runOnMainSync(() -> list.performItemClick(
                list.getAdapter().getView(pos, null, list), pos,
                list.getAdapter().getItemId(pos)));
        instrumentation.waitForIdleSync();
    }

    private boolean pollEnabled(TextView passwordEt, CompoundButton biometric,
                                  boolean expected, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicBoolean state = new AtomicBoolean();
            instrumentation.runOnMainSync(() ->
                    state.set(passwordEt.isEnabled() == expected && biometric.isEnabled() == expected));
            if (state.get()) return true;
            Thread.sleep(200);
        }
        return false;
    }

    private List<Chip> pollChips(long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<List<Chip>> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                for (View root : WindowInspector.getGlobalWindowViews()) {
                    if (ownerActivity(root) != host) continue;
                    List<Chip> chips = findAll(root, Chip.class);
                    chips.removeIf(chip -> chip.getHeight() == 0);
                    if (chips.size() == 2) found.set(chips);
                }
            });
            if (found.get() != null) return found.get();
            Thread.sleep(200);
        }
        return new ArrayList<>();
    }

    private View pollDropdownPopup(View dialogRoot, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (root == dialogRoot || ownerActivity(root) != host) continue;
                if (find(root, ListView.class) != null) return root;
            }
            Thread.sleep(200);
        }
        return null;
    }

    private View pollDialog(String title, long timeoutMs) throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (true) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host) continue;
                View titleView = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (titleView instanceof TextView textView
                        && title.equals(textView.getText().toString())) {
                    return root;
                }
            }
            if (timeoutMs <= 0 || SystemClock.uptimeMillis() >= deadline) return null;
            Thread.sleep(200);
        }
    }

    private void dismissDialog(View dialog) {
        instrumentation.runOnMainSync(() -> {
            View cancel = dialog.findViewById(android.R.id.button2);
            if (cancel != null) cancel.performClick();
        });
        instrumentation.waitForIdleSync();
    }

    private void capture(String name) throws Exception {
        Thread.sleep(700);
        instrumentation.waitForIdleSync();
        Bitmap screenshot = instrumentation.getUiAutomation().takeScreenshot();
        assertNotNull(screenshot);
        try {
            File directory = new File(context.getExternalFilesDir(null), "signing_disabled");
            assertTrue(directory.isDirectory() || directory.mkdirs());
            try (FileOutputStream out = new FileOutputStream(new File(directory, name + ".png"))) {
                assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, out));
            }
        } finally {
            screenshot.recycle();
        }
    }

    private static void writeEmpty(File file) throws Exception {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(new byte[]{0x10, 0x20, 0x30});
        }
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

    private static <T extends View> List<T> findAll(View view, Class<T> type) {
        List<T> out = new ArrayList<>();
        collect(view, type, out);
        return out;
    }

    private static <T extends View> void collect(View view, Class<T> type, List<T> out) {
        if (type.isInstance(view)) out.add(type.cast(view));
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                collect(group.getChildAt(i), type, out);
            }
        }
    }

    private static Activity ownerActivity(View root) {
        Context c = root.getContext();
        while (c instanceof android.content.ContextWrapper wrapper) {
            if (c instanceof Activity activity) return activity;
            c = wrapper.getBaseContext();
        }
        return c instanceof Activity activity ? activity : null;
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
            else if (value instanceof Set) {
                @SuppressWarnings("unchecked")
                Set<String> strings = (Set<String>) value;
                edit.putStringSet(entry.getKey(), strings);
            }
        }
        edit.commit();
    }
}
