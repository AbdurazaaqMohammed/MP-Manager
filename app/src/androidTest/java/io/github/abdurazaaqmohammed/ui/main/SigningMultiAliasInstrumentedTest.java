package io.github.abdurazaaqmohammed.ui.main;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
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
import java.io.FileInputStream;
import java.io.InputStream;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;
import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;
import mt.signature.generate.BouncyCastleKeystoreGenerator;

/**
 * Multi-alias keystore probe (§8.71/§8.108 residue, §8.125): with two real
 * aliases (alpha/beta) in the fixture JKS, a stale saved alias is cleared
 * (field + pref) with NO autofill, while a valid alias survives re-probing.
 */
@SdkSuppress(minSdkVersion = 29)
public class SigningMultiAliasInstrumentedTest {

    private static final String STALE_ALIAS = "stale-alias-not-present";
    private static final String PASSWORD = "testpass";

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private ComponentGalleryActivity host;
    private SharedPreferences prefs;
    private Map<String, ?> prefsBefore;
    private File fixture;
    private String fixturePath;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new HashMap<>(prefs.getAll());
        try (ParcelFileDescriptor descriptor = instrumentation.getUiAutomation()
                .executeShellCommand("appops set " + context.getPackageName()
                        + " MANAGE_EXTERNAL_STORAGE allow");
             InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            byte[] buffer = new byte[4096];
            while (input.read(buffer) != -1) { /* wait for appops */ }
        }
        File keysDir = UiPrefs.keysDir(context);
        assertTrue(keysDir.isDirectory() || keysDir.mkdirs());
        fixture = new File(keysDir, "multi-alias-fixture.jks");
        if (fixture.exists()) fixture.delete();
        fixturePath = fixture.getAbsolutePath();
        callOffMain(() -> {
            BouncyCastleKeystoreGenerator.ensureProviderRegistered();
            for (String alias : new String[]{"alpha", "beta"}) {
                BouncyCastleKeystoreGenerator.GenerationRequest req =
                        new BouncyCastleKeystoreGenerator.GenerationRequest();
                req.alias = alias;
                req.storePass = PASSWORD;
                req.keyPass = PASSWORD;
                req.commonName = alias;
                req.jksFile = fixture;
                BouncyCastleKeystoreGenerator.generate(req);
            }
            KeyStore ks = BouncyCastleKeystoreGenerator.newKeyStore("JKS");
            try (FileInputStream in = new FileInputStream(fixture)) {
                ks.load(in, PASSWORD.toCharArray());
            }
            List<String> aliases = Collections.list(ks.aliases());
            assertEquals("Fixture holds exactly alpha+beta",
                    2, aliases.size());
            assertTrue(aliases.contains("alpha") && aliases.contains("beta"));
            return null;
        });

        prefs.edit().putString("keyAlias", STALE_ALIAS).commit();
        host = (ComponentGalleryActivity) instrumentation.startActivitySync(
                new Intent(context, ComponentGalleryActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    @After public void tearDown() throws Exception {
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

    @Test public void staleAliasClearedWithoutAutofillForMultiAliasKeystore()
            throws Exception {
        instrumentation.runOnMainSync(() -> SignatureKeyDialog.show(host));
        View dialog = pollDialog(context.getString(R.string.signature_key), 30_000);
        assertNotNull("Signing dialog shown", dialog);

        AutoCompleteTextView aliasInput = dialog.findViewById(R.id.actv_key_alias);
        AutoCompleteTextView pathInput = dialog.findViewById(R.id.actv_signature_key);
        TextView passwordEt = dialog.findViewById(R.id.et_password);
        assertNotNull("Alias field present", aliasInput);
        assertNotNull("Path field present", pathInput);
        assertNotNull("Password field present", passwordEt);
        assertEquals("Stale alias seeded into the field", STALE_ALIAS,
                aliasInput.getText().toString());

        instrumentation.runOnMainSync(() -> {
            passwordEt.setText(PASSWORD);
            pathInput.setText(fixturePath, false);
        });

        // Probe (700ms debounce + IO) lists both aliases and clears the stale
        // alias; with >1 alias there must be NO autofill afterwards.
        pollAliasState(aliasInput, "", true, 30_000);
        assertAdapterHasAliases(aliasInput, 30_000);
        Thread.sleep(2_500);
        assertEquals("Alias field stays empty (no multi-alias autofill)", "",
                textOf(aliasInput));
        String pref = prefs.getString("keyAlias", null);
        assertTrue("keyAlias pref cleared, was: " + pref,
                pref == null || pref.isEmpty());

        // A valid alias survives a re-probe untouched.
        instrumentation.runOnMainSync(() -> aliasInput.setText("beta", false));
        instrumentation.runOnMainSync(() -> {
            pathInput.setText("", false);
            pathInput.setText(fixturePath, false);
        });
        assertAdapterHasAliases(aliasInput, 30_000);
        Thread.sleep(2_500);
        assertEquals("Valid alias kept in field after re-probe", "beta",
                textOf(aliasInput));
        assertEquals("Valid alias kept in pref after re-probe", "beta",
                prefs.getString("keyAlias", null));
    }

    private void pollAliasState(AutoCompleteTextView aliasInput, String expectedEmpty,
                                boolean prefCleared, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            String field = textOf(aliasInput);
            String pref = prefs.getString("keyAlias", null);
            if (expectedEmpty.equals(field) && (pref == null || pref.isEmpty())) {
                return;
            }
            Thread.sleep(250);
        }
        assertEquals("Alias field cleared by probe", expectedEmpty, textOf(aliasInput));
    }

    private void assertAdapterHasAliases(AutoCompleteTextView aliasInput, long timeoutMs)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        List<String> seen = new ArrayList<>();
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<List<String>> found = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                if (aliasInput.getAdapter() == null) return;
                List<String> names = new ArrayList<>();
                for (int i = 0; i < aliasInput.getAdapter().getCount(); i++) {
                    names.add(String.valueOf(aliasInput.getAdapter().getItem(i)));
                }
                found.set(names);
            });
            if (found.get() != null) {
                seen = found.get();
                if (seen.contains("alpha") && seen.contains("beta")) return;
            }
            Thread.sleep(250);
        }
        assertTrue("Alias dropdown lists alpha+beta, saw: " + seen,
                seen.contains("alpha") && seen.contains("beta"));
    }

    private String textOf(AutoCompleteTextView input) {
        AtomicReference<String> text = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> text.set(input.getText().toString()));
        return text.get();
    }

    private <T> T callOffMain(Callable<T> task) throws Exception {
        FutureTask<T> future = new FutureTask<>(task);
        Thread thread = new Thread(future, "signing-multi-alias-io");
        thread.start();
        return future.get(60, TimeUnit.SECONDS);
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
