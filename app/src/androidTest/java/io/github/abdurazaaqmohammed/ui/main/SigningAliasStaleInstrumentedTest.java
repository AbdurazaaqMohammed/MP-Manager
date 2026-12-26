package io.github.abdurazaaqmohammed.ui.main;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.AutoCompleteTextView;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.signing.SignatureKeyDialog;
import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.security.Credential;
import io.github.abdurazaaqmohammed.util.security.SigningKeyStore;

/**
 * Signing alias hygiene (§8.71/§8.108): a saved alias the probed keystore no
 * longer contains is cleared (sole-alias autofill then applies), and Reset
 * purges vault-held passphrases while clearing the signing prefs.
 */
@SdkSuppress(minSdkVersion = 29)
public class SigningAliasStaleInstrumentedTest {

    private static final String STALE_ALIAS = "stale-alias-not-present";
    private static final String DEBUG_ALIAS = "androiddebugkey";

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private ComponentGalleryActivity host;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private SigningKeyStore store;
    private String debugPath;
    private String seededProfileId;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        File debugKey = callOffMain(() -> FileUtils.getDebugKeystore(context));
        debugPath = debugKey.getAbsolutePath();
        assertTrue("Debug keystore must exist", debugKey.isFile());

        store = callOffMain(() -> SigningKeyStore.open(context));
        Credential seeded = callOffMain(() ->
                store.save("Reset Probe", debugPath, DEBUG_ALIAS, "probe-secret"));
        seededProfileId = seeded.id;

        prefs.edit().putString("keyAlias", STALE_ALIAS).commit();
        host = (ComponentGalleryActivity) instrumentation.startActivitySync(
                new Intent(context, ComponentGalleryActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() throws Exception {
        if (host != null) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        if (store != null && seededProfileId != null) {
            String id = seededProfileId;
            callOffMain(() -> store.delete(id));
        }
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> restore(prefs, prefsBefore));
            instrumentation.waitForIdleSync();
        }
    }

    @Test public void staleAliasClearedAndResetPurgesVaultPassphrase() throws Exception {
        instrumentation.runOnMainSync(() -> SignatureKeyDialog.show(host));
        View dialog = pollDialog(context.getString(R.string.signature_key), 30_000);
        assertNotNull("Signing dialog shown", dialog);

        AutoCompleteTextView aliasInput = dialog.findViewById(R.id.actv_key_alias);
        assertNotNull("Alias field present", aliasInput);
        assertEquals("Stale alias seeded into the field", STALE_ALIAS,
                aliasInput.getText().toString());

        AutoCompleteTextView pathInput = dialog.findViewById(R.id.actv_signature_key);
        assertNotNull("Path field present", pathInput);
        instrumentation.runOnMainSync(() -> pathInput.setText(debugPath, false));

        // Probe (700ms debounce + IO) clears the stale alias; the sole real
        // alias then autofills field + pref.
        long deadline = SystemClock.uptimeMillis() + 30_000;
        String aliasPref = null;
        String aliasField = null;
        while (SystemClock.uptimeMillis() < deadline) {
            aliasPref = prefs.getString("keyAlias", null);
            AtomicReference<String> fieldText = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> fieldText.set(aliasInput.getText().toString()));
            aliasField = fieldText.get();
            if (DEBUG_ALIAS.equals(aliasPref) && DEBUG_ALIAS.equals(aliasField)) break;
            Thread.sleep(250);
        }
        assertEquals("Stale alias replaced by probed sole alias (pref)", DEBUG_ALIAS, aliasPref);
        assertEquals("Stale alias replaced by probed sole alias (field)", DEBUG_ALIAS, aliasField);

        // Reset purges the vault passphrase and clears signing prefs.
        View reset = dialog.findViewById(R.id.btn_reset_key);
        assertNotNull("Reset button present", reset);
        instrumentation.runOnMainSync(reset::performClick);
        instrumentation.waitForIdleSync();
        long purgeDeadline = SystemClock.uptimeMillis() + 15_000;
        boolean purged = false;
        while (SystemClock.uptimeMillis() < purgeDeadline) {
            Credential profile = callOffMain(() -> store.find(debugPath, DEBUG_ALIAS));
            if (profile != null && SigningKeyStore.passphraseOf(profile).isEmpty()) {
                purged = true;
                break;
            }
            Thread.sleep(250);
        }
        assertTrue("Vault passphrase purged on Reset", purged);
        assertEquals("Profile itself survives the purge", "Reset Probe",
                callOffMain(() -> store.find(debugPath, DEBUG_ALIAS)).label);
    }

    private <T> T callOffMain(Callable<T> task) throws Exception {
        FutureTask<T> future = new FutureTask<>(task);
        Thread thread = new Thread(future, "signing-alias-test-io");
        thread.start();
        return future.get(30, TimeUnit.SECONDS);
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
