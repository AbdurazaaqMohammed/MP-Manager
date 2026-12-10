package io.github.abdurazaaqmohammed.ui.main;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.fail;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.sun.security.provider.JavaKeyStoreProvider;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.AutoCompleteTextView;
import android.widget.ListView;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import com.android.apksig.ApkVerifier;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.security.Security;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipFile;

import io.github.abdurazaaqmohammed.MPManager.R;
import com.google.android.material.color.MaterialColors;

import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;
import io.github.abdurazaaqmohammed.plugins.themes.LocalThemes;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.util.security.Credential;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.security.SigningKeyStore;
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
    private File emptyFixture;
    private String emptyFixturePath;
    private File pk8Fixture;
    private File corruptFixture;
    private File bksFixture;
    private String bksFixturePath;
    private File p12Fixture;
    private String p12FixturePath;
    private File probeJksFixture;
    private File probeP12Fixture;
    private File probeBksFixture;
    private File probeKeystoreFixture;
    private File pemFixture;
    private SigningKeyStore store;
    private final List<String> seededProfileIds = new ArrayList<>();
    private String debugPath;
    private File signingInput;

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

        // Empty-alias fixture: a valid JKS with no entries at all (§8.127).
        emptyFixture = new File(keysDir, "empty-alias-fixture.jks");
        if (emptyFixture.exists()) emptyFixture.delete();
        emptyFixturePath = emptyFixture.getAbsolutePath();
        callOffMain(() -> {
            KeyStore empty = BouncyCastleKeystoreGenerator.newKeyStore("JKS");
            empty.load(null, PASSWORD.toCharArray());
            try (java.io.FileOutputStream out = new java.io.FileOutputStream(emptyFixture)) {
                empty.store(out, PASSWORD.toCharArray());
            }
            return null;
        });

        // BKS fixture: same two-alias minting through the generator's BKS path.
        bksFixture = new File(keysDir, "multi-alias-fixture.bks");
        if (bksFixture.exists()) bksFixture.delete();
        bksFixturePath = bksFixture.getAbsolutePath();
        callOffMain(() -> {
            BouncyCastleKeystoreGenerator.ensureProviderRegistered();
            for (String alias : new String[]{"alpha", "beta"}) {
                BouncyCastleKeystoreGenerator.GenerationRequest req =
                        new BouncyCastleKeystoreGenerator.GenerationRequest();
                req.alias = alias;
                req.storePass = PASSWORD;
                req.keyPass = PASSWORD;
                req.commonName = alias;
                req.bksFile = bksFixture;
                BouncyCastleKeystoreGenerator.generate(req);
            }
            KeyStore ks = BouncyCastleKeystoreGenerator.newKeyStore("BKS");
            try (FileInputStream in = new FileInputStream(bksFixture)) {
                ks.load(in, PASSWORD.toCharArray());
            }
            List<String> aliases = Collections.list(ks.aliases());
            assertEquals("BKS fixture holds exactly alpha+beta", 2, aliases.size());
            assertTrue(aliases.contains("alpha") && aliases.contains("beta"));
            return null;
        });

        // PKCS12 fixture: generate() writes only PK8+PEM pairs (private key
        // not returned), so read those back with platform APIs and append
        // both entries to a PKCS12 store via writeKeyStore (§8.130).
        p12Fixture = new File(keysDir, "multi-alias-fixture.p12");
        if (p12Fixture.exists()) p12Fixture.delete();
        p12FixturePath = p12Fixture.getAbsolutePath();
        callOffMain(() -> {
            BouncyCastleKeystoreGenerator.ensureProviderRegistered();
            File tmpPk8 = new File(keysDir, "p12-mint.pk8");
            File tmpPem = new File(keysDir, "p12-mint.pem");
            try {
                for (String alias : new String[]{"alpha", "beta"}) {
                    BouncyCastleKeystoreGenerator.GenerationRequest req =
                            new BouncyCastleKeystoreGenerator.GenerationRequest();
                    req.alias = alias;
                    req.storePass = PASSWORD;
                    req.keyPass = PASSWORD;
                    req.commonName = alias;
                    req.pk8File = tmpPk8;
                    req.pemFile = tmpPem;
                    BouncyCastleKeystoreGenerator.generate(req);
                    java.security.PrivateKey priv = java.security.KeyFactory
                            .getInstance("RSA")
                            .generatePrivate(new java.security.spec.PKCS8EncodedKeySpec(
                                    java.nio.file.Files.readAllBytes(tmpPk8.toPath())));
                    String pem = new String(java.nio.file.Files.readAllBytes(tmpPem.toPath()),
                            StandardCharsets.US_ASCII)
                            .replaceAll("-----BEGIN CERTIFICATE-----", "")
                            .replaceAll("-----END CERTIFICATE-----", "")
                            .replaceAll("\\s", "");
                    java.security.cert.X509Certificate cert =
                            (java.security.cert.X509Certificate) java.security.cert
                                    .CertificateFactory.getInstance("X.509")
                                    .generateCertificate(new java.io.ByteArrayInputStream(
                                            java.util.Base64.getDecoder().decode(pem)));
                    BouncyCastleKeystoreGenerator.writeKeyStore(p12Fixture, "PKCS12",
                            BouncyCastleKeystoreGenerator.bcProvider(), priv, cert, alias,
                            PASSWORD.toCharArray(), PASSWORD.toCharArray());
                }
            } finally {
                tmpPk8.delete();
                tmpPem.delete();
            }
            KeyStore ks = BouncyCastleKeystoreGenerator.newKeyStore("PKCS12");
            try (FileInputStream in = new FileInputStream(p12Fixture)) {
                ks.load(in, PASSWORD.toCharArray());
            }
            List<String> aliases = Collections.list(ks.aliases());
            assertEquals("PKCS12 fixture holds exactly alpha+beta", 2, aliases.size());
            assertTrue(aliases.contains("alpha") && aliases.contains("beta"));
            return null;
        });

        // Extension-less copies of each store type (§8.131): unknown/no
        // extension routes listKeyAliases through the JKS->PKCS12->BKS
        // candidate probe instead of a single extension-routed type.
        probeJksFixture = new File(keysDir, "probe-jks-fixture");
        probeP12Fixture = new File(keysDir, "probe-p12-fixture");
        probeBksFixture = new File(keysDir, "probe-bks-fixture");
        java.nio.file.Files.copy(fixture.toPath(), probeJksFixture.toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        java.nio.file.Files.copy(p12Fixture.toPath(), probeP12Fixture.toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        java.nio.file.Files.copy(bksFixture.toPath(), probeBksFixture.toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        // .keystore-suffixed JKS copy (§8.142): same null-type candidate
        // probe as extension-less, via the conventional keystore suffix.
        probeKeystoreFixture = new File(keysDir, "probe-jks-fixture.keystore");
        java.nio.file.Files.copy(fixture.toPath(), probeKeystoreFixture.toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING);

        pk8Fixture = new File(keysDir, "early-return-fixture.pk8");
        java.nio.file.Files.write(pk8Fixture.toPath(),
                "not a real pk8".getBytes(StandardCharsets.UTF_8));
        pemFixture = new File(keysDir, "early-return-fixture.pem");
        java.nio.file.Files.write(pemFixture.toPath(),
                "not a real pem".getBytes(StandardCharsets.UTF_8));
        corruptFixture = new File(keysDir, "corrupt-fixture.jks");
        java.nio.file.Files.write(corruptFixture.toPath(),
                new byte[]{0x12, 0x34, 0x56, 0x78, 1, 2, 3, 4, 5, 6, 7, 8});

        // Saved-profile application test (§8.133) seeds vault profiles via
        // this store; opened here so setUp/tearDown share one instance.
        store = callOffMain(() -> SigningKeyStore.open(context));

        // Debug-keystore branch (§8.134): the asset copy at
        // filesDir/debug.keystore (password "android", sole alias below).
        debugPath = callOffMain(() -> FileUtils.getDebugKeystore(context))
                .getAbsolutePath();
        assertTrue("Debug keystore must exist", new File(debugPath).isFile());

        // Each test seeds its own starting alias before showing the dialog.
        prefs.edit().remove("keyAlias").commit();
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
        if (store != null) {
            for (String id : seededProfileIds) {
                callOffMain(() -> store.delete(id));
            }
            seededProfileIds.clear();
        }
        if (prefsBefore != null) {
            instrumentation.runOnMainSync(() -> restore(prefs, prefsBefore));
            instrumentation.waitForIdleSync();
        }
        if (fixture != null && fixture.exists()) fixture.delete();
        if (emptyFixture != null && emptyFixture.exists()) emptyFixture.delete();
        if (pk8Fixture != null && pk8Fixture.exists()) pk8Fixture.delete();
        if (corruptFixture != null && corruptFixture.exists()) corruptFixture.delete();
        if (bksFixture != null && bksFixture.exists()) bksFixture.delete();
        if (p12Fixture != null && p12Fixture.exists()) p12Fixture.delete();
        if (probeJksFixture != null && probeJksFixture.exists()) probeJksFixture.delete();
        if (probeP12Fixture != null && probeP12Fixture.exists()) probeP12Fixture.delete();
        if (probeBksFixture != null && probeBksFixture.exists()) probeBksFixture.delete();
        if (probeKeystoreFixture != null && probeKeystoreFixture.exists()) {
            probeKeystoreFixture.delete();
        }
        if (pemFixture != null && pemFixture.exists()) pemFixture.delete();
        if (signingInput != null) {
            File[] siblings = signingInput.getParentFile().listFiles(
                    (dir, name) -> name.startsWith("signing-fixture"));
            if (siblings != null) {
                for (File sibling : siblings) sibling.delete();
            }
            signingInput = null;
        }
    }

    @Test public void staleAliasClearedWithoutAutofillForMultiAliasKeystore()
            throws Exception {
        prefs.edit().putString("keyAlias", STALE_ALIAS).commit();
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

    /**
     * Unreadable-keystore retention (§8.108 residue, §8.126): a failed probe
     * (wrong password) shows the unreadable helper error and keeps the saved
     * alias in field + pref; correcting the password re-probes cleanly.
     */
    @Test public void unreadableProbeRetainsSavedAlias() throws Exception {
        prefs.edit().putString("keyAlias", "beta").commit();
        instrumentation.runOnMainSync(() -> SignatureKeyDialog.show(host));
        View dialog = pollDialog(context.getString(R.string.signature_key), 30_000);
        assertNotNull("Signing dialog shown", dialog);

        AutoCompleteTextView aliasInput = dialog.findViewById(R.id.actv_key_alias);
        AutoCompleteTextView pathInput = dialog.findViewById(R.id.actv_signature_key);
        TextView passwordEt = dialog.findViewById(R.id.et_password);
        com.google.android.material.textfield.TextInputLayout aliasLayout =
                dialog.findViewById(R.id.til_key_alias);
        assertNotNull("Alias field present", aliasInput);
        assertNotNull("Alias layout present", aliasLayout);
        assertEquals("Valid alias seeded into the field", "beta",
                aliasInput.getText().toString());

        instrumentation.runOnMainSync(() -> {
            passwordEt.setText("wrong-password");
            pathInput.setText(fixturePath, false);
        });

        // Probe fails to open the store: helper shows the unreadable error…
        String unreadablePrefix = context.getString(R.string.key_alias_unreadable, "");
        long deadline = SystemClock.uptimeMillis() + 30_000;
        String helper = null;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<String> seen = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                CharSequence h = aliasLayout.getHelperText();
                seen.set(h == null ? null : h.toString());
            });
            helper = seen.get();
            if (helper != null && helper.contains(unreadablePrefix.trim())) break;
            Thread.sleep(250);
        }
        assertNotNull("Unreadable helper shown after failed probe, was: " + helper, helper);
        assertTrue("Helper names the failure: " + helper,
                helper.contains(unreadablePrefix.trim()));

        // …and the saved alias is retained, not cleared.
        Thread.sleep(2_000);
        assertEquals("Alias retained in field after failed probe", "beta",
                textOf(aliasInput));
        assertEquals("Alias retained in pref after failed probe", "beta",
                prefs.getString("keyAlias", null));

        // Correcting the password re-probes: helper clears, alias kept.
        instrumentation.runOnMainSync(() -> passwordEt.setText(PASSWORD));
        assertAdapterHasAliases(aliasInput, 30_000);
        deadline = SystemClock.uptimeMillis() + 15_000;
        CharSequence helperAfter = null;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<CharSequence> seen = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> seen.set(aliasLayout.getHelperText()));
            helperAfter = seen.get();
            if (helperAfter == null) break;
            Thread.sleep(250);
        }
        assertEquals("Helper cleared after successful re-probe", null,
                helperAfter == null ? null : helperAfter.toString());
        assertEquals("Valid alias still kept", "beta", textOf(aliasInput));
        assertEquals("Valid alias pref still kept", "beta",
                prefs.getString("keyAlias", null));
    }

    /**
     * Empty-alias keystore (§8.127): a readable store with zero entries
     * clears the stale saved alias and shows the {@code key_alias_empty}
     * helper, with an empty dropdown and no autofill.
     */
    @Test public void emptyKeystoreClearsStaleAliasAndShowsEmptyHelper()
            throws Exception {
        prefs.edit().putString("keyAlias", "beta").commit();
        instrumentation.runOnMainSync(() -> SignatureKeyDialog.show(host));
        View dialog = pollDialog(context.getString(R.string.signature_key), 30_000);
        assertNotNull("Signing dialog shown", dialog);

        AutoCompleteTextView aliasInput = dialog.findViewById(R.id.actv_key_alias);
        AutoCompleteTextView pathInput = dialog.findViewById(R.id.actv_signature_key);
        TextView passwordEt = dialog.findViewById(R.id.et_password);
        com.google.android.material.textfield.TextInputLayout aliasLayout =
                dialog.findViewById(R.id.til_key_alias);
        assertNotNull("Alias field present", aliasInput);
        assertEquals("Seeded alias in field", "beta", aliasInput.getText().toString());

        instrumentation.runOnMainSync(() -> {
            passwordEt.setText(PASSWORD);
            pathInput.setText(emptyFixturePath, false);
        });

        String expectedHelper = context.getString(R.string.key_alias_empty).trim();
        long deadline = SystemClock.uptimeMillis() + 30_000;
        String helper = null;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<String> seen = new AtomicReference<>();
            instrumentation.runOnMainSync(() -> {
                CharSequence h = aliasLayout.getHelperText();
                seen.set(h == null ? null : h.toString());
            });
            helper = seen.get();
            if (helper != null && helper.contains(expectedHelper)) break;
            Thread.sleep(250);
        }
        assertNotNull("Empty-alias helper shown, was: " + helper, helper);
        assertTrue("Helper is key_alias_empty: " + helper,
                helper.contains(expectedHelper));

        // Stale alias cleared (store readable, alias absent), nothing autofilled.
        pollAliasState(aliasInput, "", true, 15_000);
        Thread.sleep(2_000);
        assertEquals("Alias field stays empty for empty store", "",
                textOf(aliasInput));
        String pref = prefs.getString("keyAlias", null);
        assertTrue("keyAlias pref cleared, was: " + pref,
                pref == null || pref.isEmpty());
        AtomicReference<Integer> count = new AtomicReference<>(-1);
        instrumentation.runOnMainSync(() -> count.set(aliasInput.getAdapter() == null
                ? -1 : aliasInput.getAdapter().getCount()));
        assertEquals("Alias dropdown empty for empty store", 0, (int) count.get());
    }

    /**
     * Probe early-return branches (§8.127 residue, §8.128): a .pk8 path and a
     * nonexistent path clear helper + adapter but retain the saved alias;
     * a corrupt .jks fails the load and shows the unreadable helper while
     * also retaining the alias.
     */
    @Test public void earlyReturnAndCorruptProbeBranchesRetainAlias() throws Exception {
        prefs.edit().putString("keyAlias", "beta").commit();
        instrumentation.runOnMainSync(() -> SignatureKeyDialog.show(host));
        View dialog = pollDialog(context.getString(R.string.signature_key), 30_000);
        assertNotNull("Signing dialog shown", dialog);

        AutoCompleteTextView aliasInput = dialog.findViewById(R.id.actv_key_alias);
        AutoCompleteTextView pathInput = dialog.findViewById(R.id.actv_signature_key);
        TextView passwordEt = dialog.findViewById(R.id.et_password);
        com.google.android.material.textfield.TextInputLayout aliasLayout =
                dialog.findViewById(R.id.til_key_alias);
        assertNotNull("Alias field present", aliasInput);
        assertEquals("Seeded alias in field", "beta", aliasInput.getText().toString());

        // Baseline: successful probe populates the dropdown, beta kept.
        instrumentation.runOnMainSync(() -> {
            passwordEt.setText(PASSWORD);
            pathInput.setText(fixturePath, false);
        });
        assertAdapterHasAliases(aliasInput, 30_000);
        assertEquals("Baseline alias kept", "beta", textOf(aliasInput));

        // .pk8 path: early return — adapter nulled, helper cleared, alias kept.
        instrumentation.runOnMainSync(() ->
                pathInput.setText(pk8Fixture.getAbsolutePath(), false));
        pollAdapterNull(aliasInput, 15_000);
        assertEquals("Alias kept after pk8 early return", "beta", textOf(aliasInput));
        assertEquals("Pref kept after pk8 early return", "beta",
                prefs.getString("keyAlias", null));
        assertEquals("Helper cleared after pk8 early return", null,
                helperText(aliasLayout));

        // Corrupt .jks: load fails — unreadable helper, alias kept.
        instrumentation.runOnMainSync(() ->
                pathInput.setText(corruptFixture.getAbsolutePath(), false));
        String unreadablePrefix = context.getString(R.string.key_alias_unreadable, "")
                .trim();
        long deadline = SystemClock.uptimeMillis() + 30_000;
        String helper = null;
        while (SystemClock.uptimeMillis() < deadline) {
            helper = helperText(aliasLayout);
            if (helper != null && helper.contains(unreadablePrefix)) break;
            Thread.sleep(250);
        }
        assertNotNull("Unreadable helper for corrupt store, was: " + helper, helper);
        assertEquals("Alias kept after corrupt probe", "beta", textOf(aliasInput));
        assertEquals("Pref kept after corrupt probe", "beta",
                prefs.getString("keyAlias", null));

        // Nonexistent path: early return clears the helper again, alias kept.
        String missing = new File(pk8Fixture.getParentFile(), "no-such-key.jks")
                .getAbsolutePath();
        instrumentation.runOnMainSync(() -> pathInput.setText(missing, false));
        deadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < deadline) {
            if (helperText(aliasLayout) == null) break;
            Thread.sleep(250);
        }
        assertEquals("Helper cleared for nonexistent path", null,
                helperText(aliasLayout));
        assertEquals("Alias kept after nonexistent path", "beta", textOf(aliasInput));
        assertEquals("Pref kept after nonexistent path", "beta",
                prefs.getString("keyAlias", null));
    }

    private void pollAdapterNull(AutoCompleteTextView aliasInput, long timeoutMs) {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        AtomicReference<Boolean> isNull = new AtomicReference<>(false);
        while (SystemClock.uptimeMillis() < deadline) {
            instrumentation.runOnMainSync(() ->
                    isNull.set(aliasInput.getAdapter() == null));
            if (Boolean.TRUE.equals(isNull.get())) return;
            try {
                Thread.sleep(250);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        assertTrue("Alias adapter nulled by early return",
                Boolean.TRUE.equals(isNull.get()));
    }

    private String helperText(
            com.google.android.material.textfield.TextInputLayout aliasLayout) {
        AtomicReference<String> seen = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            CharSequence h = aliasLayout.getHelperText();
            seen.set(h == null ? null : h.toString());
        });
        return seen.get();
    }

    /**
     * BKS probe branch (§8.71 residue, §8.129): the extension-routed BKS load
     * lists both aliases; the stale saved alias is cleared with no autofill
     * (same multi-alias semantics as JKS, different store type).
     */
    @Test public void bksProbeListsAliasesAndClearsStale() throws Exception {
        prefs.edit().putString("keyAlias", STALE_ALIAS).commit();
        instrumentation.runOnMainSync(() -> SignatureKeyDialog.show(host));
        View dialog = pollDialog(context.getString(R.string.signature_key), 30_000);
        assertNotNull("Signing dialog shown", dialog);

        AutoCompleteTextView aliasInput = dialog.findViewById(R.id.actv_key_alias);
        AutoCompleteTextView pathInput = dialog.findViewById(R.id.actv_signature_key);
        TextView passwordEt = dialog.findViewById(R.id.et_password);
        assertNotNull("Alias field present", aliasInput);
        assertEquals("Stale alias seeded", STALE_ALIAS,
                aliasInput.getText().toString());

        instrumentation.runOnMainSync(() -> {
            passwordEt.setText(PASSWORD);
            pathInput.setText(bksFixturePath, false);
        });

        assertAdapterHasAliases(aliasInput, 30_000);
        pollAliasState(aliasInput, "", true, 15_000);
        Thread.sleep(2_000);
        assertEquals("No autofill for multi-alias BKS", "", textOf(aliasInput));
        String pref = prefs.getString("keyAlias", null);
        assertTrue("keyAlias pref cleared, was: " + pref,
                pref == null || pref.isEmpty());
    }

    /**
     * PKCS12 probe branch (§8.71 residue, §8.130): the extension-routed
     * PKCS12 load lists both aliases; stale alias cleared, no autofill.
     */
    @Test public void pkcs12ProbeListsAliasesAndClearsStale() throws Exception {
        prefs.edit().putString("keyAlias", STALE_ALIAS).commit();
        instrumentation.runOnMainSync(() -> SignatureKeyDialog.show(host));
        View dialog = pollDialog(context.getString(R.string.signature_key), 30_000);
        assertNotNull("Signing dialog shown", dialog);

        AutoCompleteTextView aliasInput = dialog.findViewById(R.id.actv_key_alias);
        AutoCompleteTextView pathInput = dialog.findViewById(R.id.actv_signature_key);
        TextView passwordEt = dialog.findViewById(R.id.et_password);
        assertNotNull("Alias field present", aliasInput);
        assertEquals("Stale alias seeded", STALE_ALIAS,
                aliasInput.getText().toString());

        instrumentation.runOnMainSync(() -> {
            passwordEt.setText(PASSWORD);
            pathInput.setText(p12FixturePath, false);
        });

        assertAdapterHasAliases(aliasInput, 30_000);
        pollAliasState(aliasInput, "", true, 15_000);
        Thread.sleep(2_000);
        assertEquals("No autofill for multi-alias PKCS12", "", textOf(aliasInput));
        String pref = prefs.getString("keyAlias", null);
        assertTrue("keyAlias pref cleared, was: " + pref,
                pref == null || pref.isEmpty());
    }

    /**
     * Extension-less probe chain (§8.130 residue, §8.131): with no known
     * extension, {@code listKeyAliases} probes JKS -> PKCS12 -> BKS. One
     * dialog session drives an extension-less copy of each store type in
     * probe order; the PKCS12 copy can only load after the JKS candidate
     * fails and the BKS copy only after both earlier candidates fail, so a
     * listed dropdown per phase proves the fallback position. Each phase
     * reseeds the stale alias and asserts it is cleared with no autofill.
     */
    @Test public void extensionlessProbeWalksCandidateOrder() throws Exception {
        prefs.edit().putString("keyAlias", STALE_ALIAS).commit();
        instrumentation.runOnMainSync(() -> SignatureKeyDialog.show(host));
        View dialog = pollDialog(context.getString(R.string.signature_key), 30_000);
        assertNotNull("Signing dialog shown", dialog);

        AutoCompleteTextView aliasInput = dialog.findViewById(R.id.actv_key_alias);
        AutoCompleteTextView pathInput = dialog.findViewById(R.id.actv_signature_key);
        TextView passwordEt = dialog.findViewById(R.id.et_password);
        assertNotNull("Alias field present", aliasInput);
        assertEquals("Stale alias seeded", STALE_ALIAS,
                aliasInput.getText().toString());

        instrumentation.runOnMainSync(() -> passwordEt.setText(PASSWORD));
        assertExtensionlessPhaseListsAndClears(aliasInput, pathInput,
                probeJksFixture.getAbsolutePath(), "JKS first candidate");
        assertExtensionlessPhaseListsAndClears(aliasInput, pathInput,
                probeP12Fixture.getAbsolutePath(), "PKCS12 after JKS fails");
        assertExtensionlessPhaseListsAndClears(aliasInput, pathInput,
                probeBksFixture.getAbsolutePath(), "BKS after JKS+PKCS12 fail");
    }

    /**
     * PEM and empty-password early returns (§8.128/§8.130 residue, §8.132):
     * the last two {@code probeAliases} exits not yet driven. A buffered
     * baseline probe populates the dropdown; clearing the password then
     * hits the empty-passphrase return, which leaves adapter, helper and
     * alias untouched; pointing at a .pem hits the non-keystore return,
     * which nulls the adapter and clears the helper but keeps the alias.
     */
    @Test public void pemAndEmptyPasswordEarlyReturnsRetainAlias() throws Exception {
        prefs.edit().putString("keyAlias", "beta").commit();
        instrumentation.runOnMainSync(() -> SignatureKeyDialog.show(host));
        View dialog = pollDialog(context.getString(R.string.signature_key), 30_000);
        assertNotNull("Signing dialog shown", dialog);

        AutoCompleteTextView aliasInput = dialog.findViewById(R.id.actv_key_alias);
        AutoCompleteTextView pathInput = dialog.findViewById(R.id.actv_signature_key);
        TextView passwordEt = dialog.findViewById(R.id.et_password);
        com.google.android.material.textfield.TextInputLayout aliasLayout =
                dialog.findViewById(R.id.til_key_alias);
        assertNotNull("Alias field present", aliasInput);
        assertEquals("Seeded alias in field", "beta", aliasInput.getText().toString());

        // Baseline: successful probe populates the dropdown, beta kept.
        instrumentation.runOnMainSync(() -> {
            passwordEt.setText(PASSWORD);
            pathInput.setText(fixturePath, false);
        });
        assertAdapterHasAliases(aliasInput, 30_000);
        assertEquals("Baseline alias kept", "beta", textOf(aliasInput));

        // Empty password: probe returns before any IO — adapter, helper and
        // alias all untouched (settle past the 700ms debounce to observe).
        instrumentation.runOnMainSync(() -> passwordEt.setText(""));
        Thread.sleep(2_500);
        assertAdapterHasAliases(aliasInput, 15_000);
        assertEquals("Alias kept after empty-password early return", "beta",
                textOf(aliasInput));
        assertEquals("Pref kept after empty-password early return", "beta",
                prefs.getString("keyAlias", null));
        assertEquals("Helper still cleared after empty-password early return", null,
                helperText(aliasLayout));

        // .pem path: non-keystore early return — adapter nulled, helper
        // cleared, alias kept (same branch as .pk8 in §8.128).
        instrumentation.runOnMainSync(() -> passwordEt.setText(PASSWORD));
        instrumentation.runOnMainSync(() ->
                pathInput.setText(pemFixture.getAbsolutePath(), false));
        pollAdapterNull(aliasInput, 15_000);
        assertEquals("Alias kept after pem early return", "beta", textOf(aliasInput));
        assertEquals("Pref kept after pem early return", "beta",
                prefs.getString("keyAlias", null));
        assertEquals("Helper cleared after pem early return", null,
                helperText(aliasLayout));
    }

    private void assertExtensionlessPhaseListsAndClears(
            AutoCompleteTextView aliasInput, AutoCompleteTextView pathInput,
            String extensionlessPath, String phase) throws Exception {
        // Reseed the stale alias so this phase's probe has something to clear;
        // the field watcher mirrors it into the pref.
        instrumentation.runOnMainSync(() -> aliasInput.setText(STALE_ALIAS, false));
        instrumentation.runOnMainSync(() ->
                pathInput.setText(extensionlessPath, false));

        // Field+pref clearing happens in the same UI pass that installs the
        // new adapter, so observing the clear also proves this phase's probe
        // (not a previous phase's adapter) produced the dropdown below.
        pollAliasState(aliasInput, "", true, 30_000);
        assertAdapterHasAliases(aliasInput, 30_000);
        Thread.sleep(2_000);
        assertEquals("No autofill for extension-less " + phase, "", textOf(aliasInput));
        String pref = prefs.getString("keyAlias", null);
        assertTrue("keyAlias pref cleared after extension-less " + phase
                + ", was: " + pref, pref == null || pref.isEmpty());
    }

    /**
     * Saved-profile application (§8.130/§8.132 residue, §8.133): a vault
     * profile for the multi-alias fixture is applied through the dialog's
     * real profile dropdown ({@code applyProfile} sets path/password/alias,
     * then the watchers schedule the probe). A profile carrying the valid
     * alias {@code beta} survives the multi-alias probe; a profile carrying
     * a stale alias has it cleared by the probe with no autofill.
     */
    @Test public void savedProfileAppliesToMultiAliasKeystore() throws Exception {
        String validLabel = seedProfile("Multi Alias Valid", "beta");
        String staleLabel = seedProfile("Multi Alias Stale", STALE_ALIAS);

        instrumentation.runOnMainSync(() -> SignatureKeyDialog.show(host));
        View dialog = pollDialog(context.getString(R.string.signature_key), 30_000);
        assertNotNull("Signing dialog shown", dialog);

        AutoCompleteTextView profileActv = dialog.findViewById(R.id.actv_signing_profile);
        AutoCompleteTextView aliasInput = dialog.findViewById(R.id.actv_key_alias);
        AutoCompleteTextView pathInput = dialog.findViewById(R.id.actv_signature_key);
        TextView passwordEt = dialog.findViewById(R.id.et_password);
        assertNotNull("Profile field present", profileActv);
        assertNotNull("Alias field present", aliasInput);
        assertNotNull("Path field present", pathInput);
        assertNotNull("Password field present", passwordEt);

        // Valid-alias profile: applied path/password/alias all land, then
        // the triggered probe lists both aliases and keeps beta.
        applyProfileFromDropdown(profileActv, dialog, validLabel);
        pollText(pathInput, fixturePath, 15_000);
        pollText(passwordEt, PASSWORD, 15_000);
        pollText(aliasInput, "beta", 15_000);
        assertAdapterHasAliases(aliasInput, 30_000);
        Thread.sleep(2_500);
        assertEquals("Valid profile alias kept after multi-alias probe", "beta",
                textOf(aliasInput));
        assertEquals("Valid profile alias kept in pref", "beta",
                prefs.getString("keyAlias", null));

        // Stale-alias profile: application plants the stale alias, then the
        // probe clears it (field + pref) and autofills nothing.
        applyProfileFromDropdown(profileActv, dialog, staleLabel);
        pollText(aliasInput, STALE_ALIAS, 15_000);
        pollAliasState(aliasInput, "", true, 30_000);
        assertAdapterHasAliases(aliasInput, 30_000);
        Thread.sleep(2_000);
        assertEquals("Stale profile alias cleared, no autofill", "",
                textOf(aliasInput));
        String pref = prefs.getString("keyAlias", null);
        assertTrue("keyAlias pref cleared, was: " + pref,
                pref == null || pref.isEmpty());
    }

    /**
     * debugKey empty-password branch (§8.132 residue, §8.134): a path ending
     * in {@code debug.keystore} probes even with an empty passphrase (using
     * {@code "android"} as the effective password), unlike any other
     * keystore (§8.132). Phase 1 clears path+password, then points at the
     * debug keystore: the stale alias is cleared and the sole real alias
     * autofills field+pref. Phase 2 keeps the password empty and points at
     * the multi-alias fixture: the empty-password early return leaves the
     * debug probe's adapter and alias untouched, proving the exemption is
     * keyed on the debug path.
     */
    @Test public void debugKeyEmptyPasswordProbesWithDefaultPassword() throws Exception {
        final String debugAlias = "androiddebugkey";
        prefs.edit().putString("keyAlias", STALE_ALIAS).commit();
        instrumentation.runOnMainSync(() -> SignatureKeyDialog.show(host));
        View dialog = pollDialog(context.getString(R.string.signature_key), 30_000);
        assertNotNull("Signing dialog shown", dialog);

        AutoCompleteTextView aliasInput = dialog.findViewById(R.id.actv_key_alias);
        AutoCompleteTextView pathInput = dialog.findViewById(R.id.actv_signature_key);
        TextView passwordEt = dialog.findViewById(R.id.et_password);
        com.google.android.material.textfield.TextInputLayout aliasLayout =
                dialog.findViewById(R.id.til_key_alias);
        assertNotNull("Alias field present", aliasInput);
        assertNotNull("Path field present", pathInput);
        assertNotNull("Password field present", passwordEt);
        assertEquals("Stale alias seeded into the field", STALE_ALIAS,
                aliasInput.getText().toString());

        // Deterministic starting point regardless of seeded prefs: no path,
        // no password. The resulting empty-path probe nulls the adapter.
        instrumentation.runOnMainSync(() -> {
            passwordEt.setText("");
            pathInput.setText("", false);
        });
        pollAdapterNull(aliasInput, 15_000);
        assertEquals("Stale alias retained with empty path/password", STALE_ALIAS,
                textOf(aliasInput));

        // Debug path + empty password: probes with "android", sole alias
        // autofills after the stale alias is cleared.
        instrumentation.runOnMainSync(() -> pathInput.setText(debugPath, false));
        pollText(aliasInput, debugAlias, 30_000);
        assertEquals("Sole debug alias autofilled into pref", debugAlias,
                prefs.getString("keyAlias", null));
        assertAdapterIsSingle(aliasInput, debugAlias, 15_000);

        // Contrast: same empty password, non-debug path — early return, so
        // the debug adapter/alias/helper all stay as the debug probe left them.
        instrumentation.runOnMainSync(() -> pathInput.setText(fixturePath, false));
        Thread.sleep(2_500);
        assertEquals("Alias untouched by non-debug empty-password return",
                debugAlias, textOf(aliasInput));
        assertEquals("Pref untouched by non-debug empty-password return",
                debugAlias, prefs.getString("keyAlias", null));
        assertAdapterIsSingle(aliasInput, debugAlias, 15_000);
        assertEquals("Helper still cleared", null, helperText(aliasLayout));
    }

    private void assertAdapterIsSingle(AutoCompleteTextView aliasInput, String expected,
                                       long timeoutMs) throws Exception {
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
                if (seen.size() == 1 && expected.equals(seen.get(0))) return;
            }
            Thread.sleep(250);
        }
        assertEquals("Alias dropdown holds only the debug alias",
                Collections.singletonList(expected), seen);
    }

    /**
     * Wrong-passphrase saved profile (§8.133 residue, §8.135): applying a
     * profile whose stored passphrase does not open the multi-alias store
     * plants path/password/alias, then the triggered probe fails unreadable
     * — helper shown, alias adapter untouched, applied alias retained in
     * field+pref (the {@code found == null} branch returns before clearing,
     * as at field level in §8.126). Correcting the vault passphrase and
     * re-applying the same profile after reopening the dialog (it caches
     * the profile list at show time) then probes cleanly.
     */
    @Test public void wrongPassphraseProfileRetainsAliasUntilCorrected()
            throws Exception {
        String label = seedProfile("Multi Alias Wrong Pass", "beta", "wrong-password");

        instrumentation.runOnMainSync(() -> SignatureKeyDialog.show(host));
        View dialog = pollDialog(context.getString(R.string.signature_key), 30_000);
        assertNotNull("Signing dialog shown", dialog);

        AutoCompleteTextView profileActv = dialog.findViewById(R.id.actv_signing_profile);
        AutoCompleteTextView aliasInput = dialog.findViewById(R.id.actv_key_alias);
        AutoCompleteTextView pathInput = dialog.findViewById(R.id.actv_signature_key);
        TextView passwordEt = dialog.findViewById(R.id.et_password);
        com.google.android.material.textfield.TextInputLayout aliasLayout =
                dialog.findViewById(R.id.til_key_alias);
        assertNotNull("Profile field present", profileActv);
        assertNotNull("Alias field present", aliasInput);
        assertNotNull("Alias layout present", aliasLayout);

        applyProfileFromDropdown(profileActv, dialog, label);
        pollText(pathInput, fixturePath, 15_000);
        pollText(passwordEt, "wrong-password", 15_000);
        pollText(aliasInput, "beta", 15_000);

        // Probe fails to open the store with the stored passphrase: helper
        // shows the unreadable error once the probe completes.
        String unreadablePrefix = context.getString(R.string.key_alias_unreadable, "")
                .trim();
        long deadline = SystemClock.uptimeMillis() + 30_000;
        String helper = null;
        while (SystemClock.uptimeMillis() < deadline) {
            helper = helperText(aliasLayout);
            if (helper != null && helper.contains(unreadablePrefix)) break;
            Thread.sleep(250);
        }
        assertNotNull("Unreadable helper shown after failed profile probe, was: "
                + helper, helper);

        // Alias retained (not cleared), adapter never populated by this probe.
        Thread.sleep(2_000);
        assertEquals("Applied alias retained after failed probe", "beta",
                textOf(aliasInput));
        assertEquals("Applied alias retained in pref after failed probe", "beta",
                prefs.getString("keyAlias", null));
        AtomicReference<Boolean> adapterNull = new AtomicReference<>(false);
        final AutoCompleteTextView aliasForAdapter = aliasInput;
        instrumentation.runOnMainSync(() ->
                adapterNull.set(aliasForAdapter.getAdapter() == null));
        assertTrue("Alias adapter untouched by failed probe",
                Boolean.TRUE.equals(adapterNull.get()));

        // Correct the stored passphrase (same path+alias identity updates the
        // profile in place) and re-apply: probe succeeds, helper clears. The
        // dialog caches its profile list at show time, so it must be reopened
        // to pick up the corrected vault entry.
        seedProfile(label, "beta", PASSWORD);
        final View dialogForDismiss = dialog;
        instrumentation.runOnMainSync(() -> {
            View cancel = dialogForDismiss.findViewById(android.R.id.button2);
            if (cancel != null) cancel.performClick();
        });
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> SignatureKeyDialog.show(host));
        dialog = pollDialog(context.getString(R.string.signature_key), 30_000);
        assertNotNull("Signing dialog re-shown", dialog);
        profileActv = dialog.findViewById(R.id.actv_signing_profile);
        aliasInput = dialog.findViewById(R.id.actv_key_alias);
        passwordEt = dialog.findViewById(R.id.et_password);
        aliasLayout = dialog.findViewById(R.id.til_key_alias);
        assertNotNull("Profile field present after re-show", profileActv);
        assertNotNull("Alias field present after re-show", aliasInput);
        assertNotNull("Password field present after re-show", passwordEt);
        assertNotNull("Alias layout present after re-show", aliasLayout);
        applyProfileFromDropdown(profileActv, dialog, label);
        pollText(passwordEt, PASSWORD, 15_000);
        assertAdapterHasAliases(aliasInput, 30_000);
        deadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < deadline) {
            if (helperText(aliasLayout) == null) break;
            Thread.sleep(250);
        }
        assertEquals("Helper cleared after corrected re-application", null,
                helperText(aliasLayout));
        assertEquals("Alias still kept after corrected probe", "beta",
                textOf(aliasInput));
        assertEquals("Pref still kept after corrected probe", "beta",
                prefs.getString("keyAlias", null));
    }

    /**
     * Empty-passphrase saved profile (§8.135 residue, §8.136): applying a
     * profile with an empty stored passphrase plants path/alias and an empty
     * password; against the non-debug multi-alias fixture the probe hits the
     * empty-password early return, leaving the previously populated adapter,
     * the cleared helper and the applied alias untouched. Phase 1 applies a
     * correct profile (alias {@code alpha}) so there is populated state to
     * observe; phase 3 types the correct passphrase into the field to prove
     * the session's probe path is live.
     */
    @Test public void emptyPassphraseProfileRetainsAliasWithoutProbing()
            throws Exception {
        String validLabel = seedProfile("Multi Alias Alpha Valid", "alpha");
        String emptyLabel = seedProfile("Multi Alias Empty Pass", "beta", "");

        instrumentation.runOnMainSync(() -> SignatureKeyDialog.show(host));
        View dialog = pollDialog(context.getString(R.string.signature_key), 30_000);
        assertNotNull("Signing dialog shown", dialog);

        AutoCompleteTextView profileActv = dialog.findViewById(R.id.actv_signing_profile);
        AutoCompleteTextView aliasInput = dialog.findViewById(R.id.actv_key_alias);
        AutoCompleteTextView pathInput = dialog.findViewById(R.id.actv_signature_key);
        TextView passwordEt = dialog.findViewById(R.id.et_password);
        com.google.android.material.textfield.TextInputLayout aliasLayout =
                dialog.findViewById(R.id.til_key_alias);
        assertNotNull("Profile field present", profileActv);
        assertNotNull("Alias field present", aliasInput);
        assertNotNull("Path field present", pathInput);
        assertNotNull("Password field present", passwordEt);
        assertNotNull("Alias layout present", aliasLayout);

        // Baseline: correct profile populates the adapter, alpha kept.
        applyProfileFromDropdown(profileActv, dialog, validLabel);
        pollText(aliasInput, "alpha", 15_000);
        assertAdapterHasAliases(aliasInput, 30_000);
        assertEquals("Helper cleared after baseline probe", null,
                helperText(aliasLayout));

        // Empty-passphrase profile: application plants beta + empty password;
        // the early return must leave adapter/helper/alias as phase 1 left them.
        applyProfileFromDropdown(profileActv, dialog, emptyLabel);
        pollText(pathInput, fixturePath, 15_000);
        pollText(passwordEt, "", 15_000);
        pollText(aliasInput, "beta", 15_000);
        Thread.sleep(2_500);
        assertEquals("Adapter untouched by empty-password early return",
                new java.util.HashSet<>(java.util.Arrays.asList("alpha", "beta")),
                new java.util.HashSet<>(adapterItems(aliasInput)));
        assertEquals("Helper untouched by empty-password early return", null,
                helperText(aliasLayout));
        assertEquals("Applied alias retained, no probe clear", "beta",
                textOf(aliasInput));
        assertEquals("Applied alias retained in pref", "beta",
                prefs.getString("keyAlias", null));

        // Typing the correct passphrase proves the probe path is live in this
        // session: it runs, lists both aliases, and keeps the valid beta.
        instrumentation.runOnMainSync(() -> passwordEt.setText(PASSWORD));
        assertAdapterHasAliases(aliasInput, 30_000);
        Thread.sleep(2_000);
        assertEquals("Alias kept after manual-password probe", "beta",
                textOf(aliasInput));
        assertEquals("Helper still cleared after manual-password probe", null,
                helperText(aliasLayout));
    }

    private List<String> adapterItems(AutoCompleteTextView aliasInput) {
        AtomicReference<List<String>> found = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            if (aliasInput.getAdapter() == null) return;
            List<String> names = new ArrayList<>();
            for (int i = 0; i < aliasInput.getAdapter().getCount(); i++) {
                names.add(String.valueOf(aliasInput.getAdapter().getItem(i)));
            }
            found.set(names);
        });
        return found.get() == null ? Collections.emptyList() : found.get();
    }

    /**
     * Debug-keystore profile application (§8.136 residue, §8.137): a vault
     * profile for the debug keystore with an empty stored passphrase applies
     * path/alias and an empty password, and the triggered probe still runs
     * under the {@code debugKey} exemption (effective password
     * {@code "android"}), populating the single-entry alias adapter — state
     * only a completed probe can produce. Phase 1 carries the correct sole
     * alias; phase 2 carries a stale alias, which the exempted probe clears
     * and replaces by autofilling the sole debug alias.
     */
    @Test public void debugProfileWithEmptyPassphraseProbesSoleAlias() throws Exception {
        final String debugAlias = "androiddebugkey";
        String validLabel = seedDebugProfile("Debug Empty Pass Valid", debugAlias);
        String staleLabel = seedDebugProfile("Debug Empty Pass Stale", STALE_ALIAS);

        instrumentation.runOnMainSync(() -> SignatureKeyDialog.show(host));
        View dialog = pollDialog(context.getString(R.string.signature_key), 30_000);
        assertNotNull("Signing dialog shown", dialog);

        AutoCompleteTextView profileActv = dialog.findViewById(R.id.actv_signing_profile);
        AutoCompleteTextView aliasInput = dialog.findViewById(R.id.actv_key_alias);
        AutoCompleteTextView pathInput = dialog.findViewById(R.id.actv_signature_key);
        TextView passwordEt = dialog.findViewById(R.id.et_password);
        com.google.android.material.textfield.TextInputLayout aliasLayout =
                dialog.findViewById(R.id.til_key_alias);
        assertNotNull("Profile field present", profileActv);
        assertNotNull("Alias field present", aliasInput);
        assertNotNull("Path field present", pathInput);
        assertNotNull("Password field present", passwordEt);
        assertNotNull("Alias layout present", aliasLayout);

        // Correct-alias debug profile: planted debug path + empty password +
        // sole alias; the single-entry adapter proves the exempted probe ran.
        applyProfileFromDropdown(profileActv, dialog, validLabel);
        pollText(pathInput, debugPath, 15_000);
        pollText(passwordEt, "", 15_000);
        pollText(aliasInput, debugAlias, 15_000);
        assertAdapterIsSingle(aliasInput, debugAlias, 30_000);
        assertEquals("Debug alias kept in pref", debugAlias,
                prefs.getString("keyAlias", null));
        assertEquals("Helper cleared after debug probe", null,
                helperText(aliasLayout));

        // Stale-alias debug profile: application plants the stale alias, then
        // the exempted probe clears it and autofills the sole debug alias.
        applyProfileFromDropdown(profileActv, dialog, staleLabel);
        pollText(aliasInput, STALE_ALIAS, 15_000);
        pollText(aliasInput, debugAlias, 30_000);
        assertEquals("Sole debug alias autofilled into pref", debugAlias,
                prefs.getString("keyAlias", null));
        assertAdapterIsSingle(aliasInput, debugAlias, 30_000);
        assertEquals("Helper still cleared after autofill probe", null,
                helperText(aliasLayout));
    }

    private String seedDebugProfile(String label, String alias) throws Exception {
        Credential saved = callOffMain(() ->
                store.save(label, debugPath, alias, ""));
        seededProfileIds.add(saved.id);
        return saved.label;
    }

    /**
     * PKCS12 saved-profile application (§8.137 residue, §8.138): the §8.133
     * pattern against the PKCS12 fixture — a profile carrying the valid
     * alias {@code beta} survives the extension-routed PKCS12 probe through
     * {@code applyProfile}; a profile carrying a stale alias is planted by
     * application, then cleared by the probe with no autofill.
     */
    @Test public void pkcs12ProfileAppliesToMultiAliasKeystore() throws Exception {
        String validLabel = seedProfileOn(p12FixturePath, "P12 Valid", "beta", PASSWORD);
        String staleLabel = seedProfileOn(p12FixturePath, "P12 Stale", STALE_ALIAS, PASSWORD);

        instrumentation.runOnMainSync(() -> SignatureKeyDialog.show(host));
        View dialog = pollDialog(context.getString(R.string.signature_key), 30_000);
        assertNotNull("Signing dialog shown", dialog);

        AutoCompleteTextView profileActv = dialog.findViewById(R.id.actv_signing_profile);
        AutoCompleteTextView aliasInput = dialog.findViewById(R.id.actv_key_alias);
        AutoCompleteTextView pathInput = dialog.findViewById(R.id.actv_signature_key);
        TextView passwordEt = dialog.findViewById(R.id.et_password);
        assertNotNull("Profile field present", profileActv);
        assertNotNull("Alias field present", aliasInput);
        assertNotNull("Path field present", pathInput);
        assertNotNull("Password field present", passwordEt);

        applyProfileFromDropdown(profileActv, dialog, validLabel);
        pollText(pathInput, p12FixturePath, 15_000);
        pollText(passwordEt, PASSWORD, 15_000);
        pollText(aliasInput, "beta", 15_000);
        assertAdapterHasAliases(aliasInput, 30_000);
        Thread.sleep(2_500);
        assertEquals("Valid PKCS12 profile alias kept after probe", "beta",
                textOf(aliasInput));
        assertEquals("Valid PKCS12 profile alias kept in pref", "beta",
                prefs.getString("keyAlias", null));

        applyProfileFromDropdown(profileActv, dialog, staleLabel);
        pollText(aliasInput, STALE_ALIAS, 15_000);
        pollAliasState(aliasInput, "", true, 30_000);
        assertAdapterHasAliases(aliasInput, 30_000);
        Thread.sleep(2_000);
        assertEquals("Stale PKCS12 profile alias cleared, no autofill", "",
                textOf(aliasInput));
        String pref = prefs.getString("keyAlias", null);
        assertTrue("keyAlias pref cleared, was: " + pref,
                pref == null || pref.isEmpty());
    }

    /**
     * BKS saved-profile application (§8.138 residue, §8.139): the §8.138
     * pattern against the BKS fixture — a profile carrying valid alias
     * {@code beta} survives the extension-routed BKS probe through
     * {@code applyProfile}; a stale-alias profile is planted by application,
     * then cleared by the probe with no autofill.
     */
    @Test public void bksProfileAppliesToMultiAliasKeystore() throws Exception {
        String validLabel = seedProfileOn(bksFixturePath, "BKS Valid", "beta", PASSWORD);
        String staleLabel = seedProfileOn(bksFixturePath, "BKS Stale", STALE_ALIAS, PASSWORD);

        instrumentation.runOnMainSync(() -> SignatureKeyDialog.show(host));
        View dialog = pollDialog(context.getString(R.string.signature_key), 30_000);
        assertNotNull("Signing dialog shown", dialog);

        AutoCompleteTextView profileActv = dialog.findViewById(R.id.actv_signing_profile);
        AutoCompleteTextView aliasInput = dialog.findViewById(R.id.actv_key_alias);
        AutoCompleteTextView pathInput = dialog.findViewById(R.id.actv_signature_key);
        TextView passwordEt = dialog.findViewById(R.id.et_password);
        assertNotNull("Profile field present", profileActv);
        assertNotNull("Alias field present", aliasInput);
        assertNotNull("Path field present", pathInput);
        assertNotNull("Password field present", passwordEt);

        applyProfileFromDropdown(profileActv, dialog, validLabel);
        pollText(pathInput, bksFixturePath, 15_000);
        pollText(passwordEt, PASSWORD, 15_000);
        pollText(aliasInput, "beta", 15_000);
        assertAdapterHasAliases(aliasInput, 30_000);
        Thread.sleep(2_500);
        assertEquals("Valid BKS profile alias kept after probe", "beta",
                textOf(aliasInput));
        assertEquals("Valid BKS profile alias kept in pref", "beta",
                prefs.getString("keyAlias", null));

        applyProfileFromDropdown(profileActv, dialog, staleLabel);
        pollText(aliasInput, STALE_ALIAS, 15_000);
        pollAliasState(aliasInput, "", true, 30_000);
        assertAdapterHasAliases(aliasInput, 30_000);
        Thread.sleep(2_000);
        assertEquals("Stale BKS profile alias cleared, no autofill", "",
                textOf(aliasInput));
        String pref = prefs.getString("keyAlias", null);
        assertTrue("keyAlias pref cleared, was: " + pref,
                pref == null || pref.isEmpty());
    }

    /**
     * Extension-less saved-profile application (§8.139 residue, §8.140): the
     * §8.131 extension-less copies driven through {@code applyProfile} — a
     * valid profile on the extension-less BKS copy survives the candidate
     * probe (JKS and PKCS12 candidates fail first), a valid profile on the
     * extension-less JKS copy survives the first candidate, and a stale
     * profile on the BKS copy is planted then cleared with no autofill.
     */
    @Test public void extensionlessProfileAppliesThroughCandidateProbe()
            throws Exception {
        String bksValid = seedProfileOn(probeBksFixture.getAbsolutePath(),
                "Extless BKS Valid", "beta", PASSWORD);
        String jksValid = seedProfileOn(probeJksFixture.getAbsolutePath(),
                "Extless JKS Valid", "beta", PASSWORD);
        String bksStale = seedProfileOn(probeBksFixture.getAbsolutePath(),
                "Extless BKS Stale", STALE_ALIAS, PASSWORD);

        instrumentation.runOnMainSync(() -> SignatureKeyDialog.show(host));
        View dialog = pollDialog(context.getString(R.string.signature_key), 30_000);
        assertNotNull("Signing dialog shown", dialog);

        AutoCompleteTextView profileActv = dialog.findViewById(R.id.actv_signing_profile);
        AutoCompleteTextView aliasInput = dialog.findViewById(R.id.actv_key_alias);
        AutoCompleteTextView pathInput = dialog.findViewById(R.id.actv_signature_key);
        TextView passwordEt = dialog.findViewById(R.id.et_password);
        assertNotNull("Profile field present", profileActv);
        assertNotNull("Alias field present", aliasInput);
        assertNotNull("Path field present", pathInput);
        assertNotNull("Password field present", passwordEt);

        // BKS fallback position: only reachable after JKS+PKCS12 candidates fail.
        applyProfileFromDropdown(profileActv, dialog, bksValid);
        pollText(pathInput, probeBksFixture.getAbsolutePath(), 15_000);
        pollText(passwordEt, PASSWORD, 15_000);
        pollText(aliasInput, "beta", 15_000);
        assertAdapterHasAliases(aliasInput, 30_000);
        Thread.sleep(2_500);
        assertEquals("Valid extension-less BKS profile alias kept", "beta",
                textOf(aliasInput));
        assertEquals("Valid extension-less BKS profile alias kept in pref", "beta",
                prefs.getString("keyAlias", null));

        // JKS first candidate.
        applyProfileFromDropdown(profileActv, dialog, jksValid);
        pollText(pathInput, probeJksFixture.getAbsolutePath(), 15_000);
        pollText(aliasInput, "beta", 15_000);
        assertAdapterHasAliases(aliasInput, 30_000);
        Thread.sleep(2_000);
        assertEquals("Valid extension-less JKS profile alias kept", "beta",
                textOf(aliasInput));

        // Stale alias on the BKS copy: planted, then cleared, no autofill.
        applyProfileFromDropdown(profileActv, dialog, bksStale);
        pollText(aliasInput, STALE_ALIAS, 15_000);
        pollAliasState(aliasInput, "", true, 30_000);
        assertAdapterHasAliases(aliasInput, 30_000);
        Thread.sleep(2_000);
        assertEquals("Stale extension-less profile alias cleared, no autofill", "",
                textOf(aliasInput));
        String pref = prefs.getString("keyAlias", null);
        assertTrue("keyAlias pref cleared, was: " + pref,
                pref == null || pref.isEmpty());
    }

    /**
     * Extension-less PKCS12 saved-profile application (§8.140 residue,
     * §8.141): a valid profile on the extension-less PKCS12 copy survives
     * the candidate probe through {@code applyProfile} (the JKS candidate
     * fails first; PKCS12 is the second fallback position) and a stale
     * profile on the same copy is planted then cleared with no autofill.
     */
    @Test public void extensionlessPkcs12ProfileAppliesThroughCandidateProbe()
            throws Exception {
        String validLabel = seedProfileOn(probeP12Fixture.getAbsolutePath(),
                "Extless P12 Valid", "beta", PASSWORD);
        String staleLabel = seedProfileOn(probeP12Fixture.getAbsolutePath(),
                "Extless P12 Stale", STALE_ALIAS, PASSWORD);

        instrumentation.runOnMainSync(() -> SignatureKeyDialog.show(host));
        View dialog = pollDialog(context.getString(R.string.signature_key), 30_000);
        assertNotNull("Signing dialog shown", dialog);

        AutoCompleteTextView profileActv = dialog.findViewById(R.id.actv_signing_profile);
        AutoCompleteTextView aliasInput = dialog.findViewById(R.id.actv_key_alias);
        AutoCompleteTextView pathInput = dialog.findViewById(R.id.actv_signature_key);
        TextView passwordEt = dialog.findViewById(R.id.et_password);
        assertNotNull("Profile field present", profileActv);
        assertNotNull("Alias field present", aliasInput);
        assertNotNull("Path field present", pathInput);
        assertNotNull("Password field present", passwordEt);

        applyProfileFromDropdown(profileActv, dialog, validLabel);
        pollText(pathInput, probeP12Fixture.getAbsolutePath(), 15_000);
        pollText(passwordEt, PASSWORD, 15_000);
        pollText(aliasInput, "beta", 15_000);
        assertAdapterHasAliases(aliasInput, 30_000);
        Thread.sleep(2_500);
        assertEquals("Valid extension-less PKCS12 profile alias kept", "beta",
                textOf(aliasInput));
        assertEquals("Valid extension-less PKCS12 profile alias kept in pref", "beta",
                prefs.getString("keyAlias", null));

        applyProfileFromDropdown(profileActv, dialog, staleLabel);
        pollText(aliasInput, STALE_ALIAS, 15_000);
        pollAliasState(aliasInput, "", true, 30_000);
        assertAdapterHasAliases(aliasInput, 30_000);
        Thread.sleep(2_000);
        assertEquals("Stale extension-less PKCS12 alias cleared, no autofill", "",
                textOf(aliasInput));
        String pref = prefs.getString("keyAlias", null);
        assertTrue("keyAlias pref cleared, was: " + pref,
                pref == null || pref.isEmpty());
    }

    /**
     * .keystore-suffixed saved-profile application (§8.141 residue, §8.142):
     * a valid profile on a {@code .keystore}-named JKS copy survives the
     * candidate probe through {@code applyProfile} ({@code typeFor} returns
     * null for the suffix, so the JKS candidate loads it first) and a stale
     * profile on the same copy is planted then cleared with no autofill.
     */
    @Test public void keystoreSuffixProfileAppliesThroughCandidateProbe()
            throws Exception {
        String validLabel = seedProfileOn(probeKeystoreFixture.getAbsolutePath(),
                "KeystoreSuffix Valid", "beta", PASSWORD);
        String staleLabel = seedProfileOn(probeKeystoreFixture.getAbsolutePath(),
                "KeystoreSuffix Stale", STALE_ALIAS, PASSWORD);

        instrumentation.runOnMainSync(() -> SignatureKeyDialog.show(host));
        View dialog = pollDialog(context.getString(R.string.signature_key), 30_000);
        assertNotNull("Signing dialog shown", dialog);

        AutoCompleteTextView profileActv = dialog.findViewById(R.id.actv_signing_profile);
        AutoCompleteTextView aliasInput = dialog.findViewById(R.id.actv_key_alias);
        AutoCompleteTextView pathInput = dialog.findViewById(R.id.actv_signature_key);
        TextView passwordEt = dialog.findViewById(R.id.et_password);
        assertNotNull("Profile field present", profileActv);
        assertNotNull("Alias field present", aliasInput);
        assertNotNull("Path field present", pathInput);
        assertNotNull("Password field present", passwordEt);

        applyProfileFromDropdown(profileActv, dialog, validLabel);
        pollText(pathInput, probeKeystoreFixture.getAbsolutePath(), 15_000);
        pollText(passwordEt, PASSWORD, 15_000);
        pollText(aliasInput, "beta", 15_000);
        assertAdapterHasAliases(aliasInput, 30_000);
        Thread.sleep(2_500);
        assertEquals("Valid .keystore-suffix profile alias kept", "beta",
                textOf(aliasInput));
        assertEquals("Valid .keystore-suffix profile alias kept in pref", "beta",
                prefs.getString("keyAlias", null));

        applyProfileFromDropdown(profileActv, dialog, staleLabel);
        pollText(aliasInput, STALE_ALIAS, 15_000);
        pollAliasState(aliasInput, "", true, 30_000);
        assertAdapterHasAliases(aliasInput, 30_000);
        Thread.sleep(2_000);
        assertEquals("Stale .keystore-suffix alias cleared, no autofill", "",
                textOf(aliasInput));
        String pref = prefs.getString("keyAlias", null);
        assertTrue("keyAlias pref cleared, was: " + pref,
                pref == null || pref.isEmpty());
    }

    /**
     * Wrong-passphrase extension-less profile (§8.142 residue, §8.143): the
     * §8.135 flow against the extension-less BKS copy — applying a profile
     * with a wrong stored passphrase plants path/alias, every candidate
     * (JKS, PKCS12, BKS) rejects it, the helper shows unreadable, and the
     * applied alias is retained with the adapter untouched. Correcting the
     * vault passphrase and re-applying after reopening (profile list is
     * cached at show) then probes cleanly through the BKS fallback.
     */
    @Test public void wrongPassphraseExtensionlessBksProfileRetainsAlias()
            throws Exception {
        String extlessBksPath = probeBksFixture.getAbsolutePath();
        String label = seedProfileOn(extlessBksPath, "Extless BKS Wrong Pass",
                "beta", "wrong-password");

        instrumentation.runOnMainSync(() -> SignatureKeyDialog.show(host));
        View dialog = pollDialog(context.getString(R.string.signature_key), 30_000);
        assertNotNull("Signing dialog shown", dialog);

        AutoCompleteTextView profileActv = dialog.findViewById(R.id.actv_signing_profile);
        AutoCompleteTextView aliasInput = dialog.findViewById(R.id.actv_key_alias);
        AutoCompleteTextView pathInput = dialog.findViewById(R.id.actv_signature_key);
        TextView passwordEt = dialog.findViewById(R.id.et_password);
        com.google.android.material.textfield.TextInputLayout aliasLayout =
                dialog.findViewById(R.id.til_key_alias);
        assertNotNull("Profile field present", profileActv);
        assertNotNull("Alias field present", aliasInput);
        assertNotNull("Alias layout present", aliasLayout);

        applyProfileFromDropdown(profileActv, dialog, label);
        pollText(pathInput, extlessBksPath, 15_000);
        pollText(passwordEt, "wrong-password", 15_000);
        pollText(aliasInput, "beta", 15_000);

        String unreadablePrefix = context.getString(R.string.key_alias_unreadable, "")
                .trim();
        long deadline = SystemClock.uptimeMillis() + 30_000;
        String helper = null;
        while (SystemClock.uptimeMillis() < deadline) {
            helper = helperText(aliasLayout);
            if (helper != null && helper.contains(unreadablePrefix)) break;
            Thread.sleep(250);
        }
        assertNotNull("Unreadable helper shown after failed candidate probe, was: "
                + helper, helper);

        Thread.sleep(2_000);
        assertEquals("Applied alias retained after failed probe", "beta",
                textOf(aliasInput));
        assertEquals("Applied alias retained in pref after failed probe", "beta",
                prefs.getString("keyAlias", null));
        final AutoCompleteTextView aliasForAdapter = aliasInput;
        AtomicReference<Boolean> adapterNull = new AtomicReference<>(false);
        instrumentation.runOnMainSync(() ->
                adapterNull.set(aliasForAdapter.getAdapter() == null));
        assertTrue("Alias adapter untouched by failed probe",
                Boolean.TRUE.equals(adapterNull.get()));

        // Correct the vault passphrase and re-apply after reopening (the
        // dialog caches its profile list at show time, §8.135).
        seedProfileOn(extlessBksPath, label, "beta", PASSWORD);
        final View dialogForDismiss = dialog;
        instrumentation.runOnMainSync(() -> {
            View cancel = dialogForDismiss.findViewById(android.R.id.button2);
            if (cancel != null) cancel.performClick();
        });
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> SignatureKeyDialog.show(host));
        dialog = pollDialog(context.getString(R.string.signature_key), 30_000);
        assertNotNull("Signing dialog re-shown", dialog);
        profileActv = dialog.findViewById(R.id.actv_signing_profile);
        aliasInput = dialog.findViewById(R.id.actv_key_alias);
        passwordEt = dialog.findViewById(R.id.et_password);
        aliasLayout = dialog.findViewById(R.id.til_key_alias);
        assertNotNull("Profile field present after re-show", profileActv);
        assertNotNull("Alias field present after re-show", aliasInput);
        assertNotNull("Password field present after re-show", passwordEt);
        assertNotNull("Alias layout present after re-show", aliasLayout);
        applyProfileFromDropdown(profileActv, dialog, label);
        pollText(passwordEt, PASSWORD, 15_000);
        assertAdapterHasAliases(aliasInput, 30_000);
        deadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < deadline) {
            if (helperText(aliasLayout) == null) break;
            Thread.sleep(250);
        }
        assertEquals("Helper cleared after corrected re-application", null,
                helperText(aliasLayout));
        assertEquals("Alias still kept after corrected probe", "beta",
                textOf(aliasInput));
        assertEquals("Pref still kept after corrected probe", "beta",
                prefs.getString("keyAlias", null));
    }

    /**
     * Empty-passphrase extension-less profile (§8.143 residue, §8.144): the
     * §8.136 flow against the extension-less BKS copy — a correct profile
     * (alias {@code alpha}) first populates the adapter, then an
     * empty-passphrase profile (alias {@code beta}) plants empty password +
     * {@code beta} and the non-debug empty-password early return leaves
     * adapter/helper/alias untouched; typing the correct passphrase then
     * probes cleanly through the candidate chain to the BKS fallback.
     */
    @Test public void emptyPassphraseExtensionlessProfileRetainsAlias()
            throws Exception {
        String extlessBksPath = probeBksFixture.getAbsolutePath();
        String validLabel = seedProfileOn(extlessBksPath, "Extless Alpha Valid",
                "alpha", PASSWORD);
        String emptyLabel = seedProfileOn(extlessBksPath, "Extless Empty Pass",
                "beta", "");

        instrumentation.runOnMainSync(() -> SignatureKeyDialog.show(host));
        View dialog = pollDialog(context.getString(R.string.signature_key), 30_000);
        assertNotNull("Signing dialog shown", dialog);

        AutoCompleteTextView profileActv = dialog.findViewById(R.id.actv_signing_profile);
        AutoCompleteTextView aliasInput = dialog.findViewById(R.id.actv_key_alias);
        AutoCompleteTextView pathInput = dialog.findViewById(R.id.actv_signature_key);
        TextView passwordEt = dialog.findViewById(R.id.et_password);
        com.google.android.material.textfield.TextInputLayout aliasLayout =
                dialog.findViewById(R.id.til_key_alias);
        assertNotNull("Profile field present", profileActv);
        assertNotNull("Alias field present", aliasInput);
        assertNotNull("Path field present", pathInput);
        assertNotNull("Password field present", passwordEt);
        assertNotNull("Alias layout present", aliasLayout);

        applyProfileFromDropdown(profileActv, dialog, validLabel);
        pollText(aliasInput, "alpha", 15_000);
        assertAdapterHasAliases(aliasInput, 30_000);
        assertEquals("Helper cleared after baseline probe", null,
                helperText(aliasLayout));

        applyProfileFromDropdown(profileActv, dialog, emptyLabel);
        pollText(pathInput, extlessBksPath, 15_000);
        pollText(passwordEt, "", 15_000);
        pollText(aliasInput, "beta", 15_000);
        Thread.sleep(2_500);
        assertEquals("Adapter untouched by empty-password early return",
                new java.util.HashSet<>(java.util.Arrays.asList("alpha", "beta")),
                new java.util.HashSet<>(adapterItems(aliasInput)));
        assertEquals("Helper untouched by empty-password early return", null,
                helperText(aliasLayout));
        assertEquals("Applied alias retained, no probe clear", "beta",
                textOf(aliasInput));
        assertEquals("Applied alias retained in pref", "beta",
                prefs.getString("keyAlias", null));

        instrumentation.runOnMainSync(() -> passwordEt.setText(PASSWORD));
        assertAdapterHasAliases(aliasInput, 30_000);
        Thread.sleep(2_000);
        assertEquals("Alias kept after manual-password probe", "beta",
                textOf(aliasInput));
        assertEquals("Helper still cleared after manual-password probe", null,
                helperText(aliasLayout));
    }

    /**
     * Real signing run (§8.144 residue, §8.145): sign a copy of the shared
     * {@code aapt2-fixture.apk} test asset through the signing dialog itself
     * (OK button with the multi-alias fixture, alias {@code beta}, correct
     * password; deterministic v1/v2/v3 prefs, zipalign/biometric off) and
     * verify the produced {@code _signed.apk} with the platform
     * {@code ApkVerifier}: verified, signer certificate subject carries the
     * fixture's {@code beta} CN, v1 signature entries present, input bytes
     * unchanged.
     */
    @Test public void realSigningRunWithMultiAliasFixtureVerifies() throws Exception {
        File keysDir = UiPrefs.keysDir(context);
        signingInput = new File(keysDir, "signing-fixture.apk");
        if (signingInput.exists()) signingInput.delete();
        try (InputStream in = instrumentation.getContext().getAssets()
                .open("aapt2-fixture.apk");
             java.io.FileOutputStream out = new java.io.FileOutputStream(signingInput)) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
        }
        assertTrue("Signing input fixture exists", signingInput.isFile());
        byte[] inputBefore = java.nio.file.Files.readAllBytes(signingInput.toPath());
        // Remove any stale signed outputs so the poll below is unambiguous.
        File[] stale = keysDir.listFiles((dir, name) ->
                name.startsWith("signing-fixture_signed"));
        if (stale != null) {
            for (File f : stale) f.delete();
        }

        prefs.edit()
                .putBoolean("v1", true).putBoolean("v2", true)
                .putBoolean("v3", true).putBoolean("v4", false)
                .putBoolean("zipalign", false)
                .putBoolean("useBiometrics", false)
                .putBoolean("save_password", false)
                .putString("keyAlias", "beta")
                .commit();
        Security.addProvider(new JavaKeyStoreProvider());

        instrumentation.runOnMainSync(() ->
                SignatureKeyDialog.show(host, signingInput, false));
        View dialog = pollDialog(context.getString(R.string.signature_key), 30_000);
        assertNotNull("Signing dialog shown", dialog);

        AutoCompleteTextView aliasInput = dialog.findViewById(R.id.actv_key_alias);
        AutoCompleteTextView pathInput = dialog.findViewById(R.id.actv_signature_key);
        TextView passwordEt = dialog.findViewById(R.id.et_password);
        assertNotNull("Alias field present", aliasInput);
        assertNotNull("Path field present", pathInput);
        assertNotNull("Password field present", passwordEt);

        instrumentation.runOnMainSync(() -> {
            passwordEt.setText(PASSWORD);
            pathInput.setText(fixturePath, false);
            aliasInput.setText("beta", false);
        });
        // Let the probe complete (adapter populated) so the alias pref the
        // OK handler hands to SignWrapper is the probed state, then sign.
        assertAdapterHasAliases(aliasInput, 30_000);
        pollText(aliasInput, "beta", 15_000);

        instrumentation.runOnMainSync(() -> {
            View ok = dialog.findViewById(android.R.id.button1);
            assertNotNull("OK button present", ok);
            ok.performClick();
        });

        File signedOutput = new File(keysDir, "signing-fixture_signed.apk");
        long deadline = SystemClock.uptimeMillis() + 60_000;
        while (SystemClock.uptimeMillis() < deadline) {
            if (signedOutput.isFile() && signedOutput.length() > 0) break;
            Thread.sleep(250);
        }
        assertTrue("Signed output produced, dir has: "
                        + Arrays.toString(keysDir.list((d, n) ->
                        n.startsWith("signing-fixture"))),
                signedOutput.isFile() && signedOutput.length() > 0);
        Thread.sleep(1_500);

        assertArrayEquals("Input APK untouched by signing",
                inputBefore, java.nio.file.Files.readAllBytes(signingInput.toPath()));

        ApkVerifier.Result result = callOffMain(() ->
                new ApkVerifier.Builder(signedOutput).build().verify());
        assertTrue("Signed output verifies: " + result.getErrors(),
                result.isVerified());
        boolean betaSigner = false;
        for (java.security.cert.X509Certificate cert : result.getSignerCertificates()) {
            if (cert.getSubjectX500Principal().getName().contains("beta")) {
                betaSigner = true;
            }
        }
        assertTrue("A signer certificate carries the beta CN", betaSigner);

        try (ZipFile zip = new ZipFile(signedOutput)) {
            boolean hasSignatureFile = false;
            java.util.Enumeration<? extends java.util.zip.ZipEntry> entries =
                    zip.entries();
            while (entries.hasMoreElements()) {
                String name = entries.nextElement().getName();
                if (name.startsWith("META-INF/") && name.endsWith(".SF")) {
                    hasSignatureFile = true;
                }
            }
            assertTrue("v1 signature block present", hasSignatureFile);
        }
    }

    /**
     * Wrong-password OK gate (§8.145 residue, §8.146): with the multi-alias
     * fixture path, alias {@code beta} and a wrong password, clicking OK
     * must not sign — the invalid-password message shows and no
     * {@code _signed} output appears. (Observed: unlike the neutral button,
     * the positive button has no keep-open override, so the dialog dismisses
     * on the failed validation.) Reopening with the correct password then
     * signs successfully (verified output).
     */
    @Test public void wrongPasswordOkGateBlocksSigningUntilCorrected()
            throws Exception {
        File keysDir = UiPrefs.keysDir(context);
        signingInput = new File(keysDir, "signing-fixture.apk");
        if (signingInput.exists()) signingInput.delete();
        try (InputStream in = instrumentation.getContext().getAssets()
                .open("aapt2-fixture.apk");
             java.io.FileOutputStream out = new java.io.FileOutputStream(signingInput)) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
        }
        assertTrue("Signing input fixture exists", signingInput.isFile());
        File[] stale = keysDir.listFiles((dir, name) ->
                name.startsWith("signing-fixture_signed"));
        if (stale != null) {
            for (File f : stale) f.delete();
        }
        File signedOutput = new File(keysDir, "signing-fixture_signed.apk");

        prefs.edit()
                .putBoolean("v1", true).putBoolean("v2", true)
                .putBoolean("v3", true).putBoolean("v4", false)
                .putBoolean("zipalign", false)
                .putBoolean("useBiometrics", false)
                .putBoolean("save_password", false)
                .putString("keyAlias", "beta")
                .commit();
        Security.addProvider(new JavaKeyStoreProvider());

        instrumentation.runOnMainSync(() ->
                SignatureKeyDialog.show(host, signingInput, false));
        View dialog = pollDialog(context.getString(R.string.signature_key), 30_000);
        assertNotNull("Signing dialog shown", dialog);

        AutoCompleteTextView aliasInput = dialog.findViewById(R.id.actv_key_alias);
        AutoCompleteTextView pathInput = dialog.findViewById(R.id.actv_signature_key);
        TextView passwordEt = dialog.findViewById(R.id.et_password);
        assertNotNull("Alias field present", aliasInput);
        assertNotNull("Path field present", pathInput);
        assertNotNull("Password field present", passwordEt);

        instrumentation.runOnMainSync(() -> {
            passwordEt.setText("wrong-password");
            pathInput.setText(fixturePath, false);
            aliasInput.setText("beta", false);
        });
        Thread.sleep(2_000);

        instrumentation.runOnMainSync(() -> {
            View ok = dialog.findViewById(android.R.id.button1);
            assertNotNull("OK button present", ok);
            ok.performClick();
        });

        // Gate: invalid-password message shows, dialog dismisses (no
        // keep-open override on the positive button), no signed output.
        String invalidMessage = context.getString(R.string.sig_invalid_password);
        pollWindowText(invalidMessage, 10_000);
        Thread.sleep(3_000);
        assertFalse("No signed output after wrong-password OK",
                signedOutput.exists());
        assertTrue("Dialog dismissed after failed validation (no keep-open)",
                pollDialog(context.getString(R.string.signature_key), 3_000) == null);

        // Reopen with the correct password and sign for real.
        instrumentation.runOnMainSync(() ->
                SignatureKeyDialog.show(host, signingInput, false));
        View dialog2 = pollDialog(context.getString(R.string.signature_key), 30_000);
        assertNotNull("Signing dialog re-shown", dialog2);
        AutoCompleteTextView aliasInput2 = dialog2.findViewById(R.id.actv_key_alias);
        AutoCompleteTextView pathInput2 = dialog2.findViewById(R.id.actv_signature_key);
        TextView passwordEt2 = dialog2.findViewById(R.id.et_password);
        assertNotNull("Alias field present after re-show", aliasInput2);
        assertNotNull("Path field present after re-show", pathInput2);
        assertNotNull("Password field present after re-show", passwordEt2);
        instrumentation.runOnMainSync(() -> {
            passwordEt2.setText(PASSWORD);
            pathInput2.setText(fixturePath, false);
            aliasInput2.setText("beta", false);
        });
        assertAdapterHasAliases(aliasInput2, 30_000);
        pollText(aliasInput2, "beta", 15_000);
        instrumentation.runOnMainSync(() -> {
            View ok = dialog2.findViewById(android.R.id.button1);
            assertNotNull("OK button present after correction", ok);
            ok.performClick();
        });
        long deadline = SystemClock.uptimeMillis() + 60_000;
        while (SystemClock.uptimeMillis() < deadline) {
            if (signedOutput.isFile() && signedOutput.length() > 0) break;
            Thread.sleep(250);
        }
        assertTrue("Signed output produced after password correction",
                signedOutput.isFile() && signedOutput.length() > 0);
        Thread.sleep(1_500);
        ApkVerifier.Result result = callOffMain(() ->
                new ApkVerifier.Builder(signedOutput).build().verify());
        assertTrue("Signed output verifies: " + result.getErrors(),
                result.isVerified());
    }

    private void pollWindowText(String expected, long timeoutMs)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        boolean found = false;
        while (SystemClock.uptimeMillis() < deadline && !found) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (containsText(root, expected)) {
                    found = true;
                    break;
                }
            }
            if (!found) Thread.sleep(200);
        }
        assertTrue("Window text shown: " + expected, found);
    }

    private static boolean containsText(View view, String expected) {
        if (view instanceof TextView textView
                && expected.equals(textView.getText().toString())) {
            return true;
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                if (containsText(group.getChildAt(i), expected)) return true;
            }
        }
        return false;
    }

    /**
     * Signing dialog under theme pack, dynamic/system palette, RTL and
     * 1.3x font scale (§8.145 residue, §8.147) — the last §8.71 dialog
     * review item. Each phase relaunches the gallery host (theme/locale
     * apply at creation), opens the signing dialog, drives the standard
     * probe (password + fixture path + {@code beta} kept), asserts the
     * phase-specific rendering, and captures a settled screenshot:
     * pack {@code colorOnSurface} reaches the dialog title; system/dynamic
     * title resolves the live {@code colorOnSurface} token; RTL decor +
     * dialog fields flip direction; at 1.3x the OK action stays ≥48dp.
     * Pack deleted/deactivated and review configuration cleared in
     * {@code finally} blocks so no state leaks.
     */
    @Test public void signingDialogUnderPackDynamicRtlAndLargeFont() throws Exception {
        verifySigningDialogThemePack();
        verifySigningDialogSystemDynamic();
        verifySigningDialogRtl();
        verifySigningDialogLargeFont();
    }

    private void verifySigningDialogThemePack() throws Exception {
        final int packOnSurface = 0xFF69F0AE;
        LocalThemes.Draft draft = LocalThemes.newDraft("SigningPack", false);
        draft.colors.put("colorOnSurface", packOnSurface);
        String packId = LocalThemes.saveAndApply(context, draft);
        assertNotNull("Local pack saved+applied", packId);
        assertNotNull("Pack active", ThemePacks.active(context));
        try {
            // Finish first: setCurrentId notifies the alive host's theme
            // listener and recreates it, which would orphan the instance
            // captured in `host` (dialog owner mismatch).
            finishHost();
            instrumentation.runOnMainSync(() ->
                    ThemeRegistry.setCurrentId(context, BuiltInThemes.DARK_ID));
            startHost();
            View dialog = showSigningDialog();
            pollTitleColor(dialog, packOnSurface, 15_000);
            driveSigningProbe(dialog);
            captureSigning("pack");
        } finally {
            try {
                LocalThemes.delete(context, packId);
            } catch (Exception ignored) {
            }
            ThemePacks.deactivate(context);
        }
    }

    private void verifySigningDialogSystemDynamic() throws Exception {
        finishHost();
        instrumentation.runOnMainSync(() ->
                ThemeRegistry.setCurrentId(context, BuiltInThemes.SYSTEM_DEFAULT_ID));
        startHost();
        View dialog = showSigningDialog();
        // Title resolves the live colorOnSurface token of the applied
        // (system/dynamic-seeded on API 31+) palette — no hardcoded color.
        TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
        assertNotNull("Dialog title present", title);
        int expected = MaterialColors.getColor(title,
                com.google.android.material.R.attr.colorOnSurface);
        pollTitleColor(dialog, expected, 15_000);
        driveSigningProbe(dialog);
        captureSigning("dynamic");
    }

    private void verifySigningDialogRtl() throws Exception {
        Configuration configuration =
                new Configuration(context.getResources().getConfiguration());
        configuration.fontScale = 1.0f;
        configuration.setLocale(Locale.forLanguageTag("ar"));
        try {
            instrumentation.runOnMainSync(() ->
                    ComponentGalleryActivity.setReviewConfiguration(configuration));
            relaunchHost();
            assertEquals("RTL decor under review configuration",
                    View.LAYOUT_DIRECTION_RTL,
                    host.getWindow().getDecorView().getLayoutDirection());
            // Title is localized under the ar configuration, so match any
            // titled host-owned dialog window instead of the en string.
            View dialog = showSigningDialogAnyTitle();
            AutoCompleteTextView pathInput = dialog.findViewById(R.id.actv_signature_key);
            assertNotNull("Path field present", pathInput);
            // Raw getLayoutDirection() stays INHERIT on dialog content; the
            // resolved direction comes from the locale configuration.
            assertEquals("RTL resolved direction reaches dialog field",
                    View.LAYOUT_DIRECTION_RTL,
                    pathInput.getContext().getResources().getConfiguration()
                            .getLayoutDirection());
            driveSigningProbe(dialog);
            captureSigning("rtl");
        } finally {
            instrumentation.runOnMainSync(() ->
                    ComponentGalleryActivity.setReviewConfiguration(null));
        }
    }

    private void verifySigningDialogLargeFont() throws Exception {
        Configuration configuration =
                new Configuration(context.getResources().getConfiguration());
        configuration.fontScale = 1.3f;
        configuration.setLocale(Locale.forLanguageTag("en"));
        try {
            instrumentation.runOnMainSync(() ->
                    ComponentGalleryActivity.setReviewConfiguration(configuration));
            relaunchHost();
            assertEquals("Font scale 1.3 under review configuration", 1.3f,
                    host.getResources().getConfiguration().fontScale, 0.01f);
            View dialog = showSigningDialog();
            driveSigningProbe(dialog);
            int min48Px = Math.round(48 * host.getResources().getDisplayMetrics().density);
            AtomicReference<Integer> okHeight = new AtomicReference<>(0);
            instrumentation.runOnMainSync(() -> {
                View ok = dialog.findViewById(android.R.id.button1);
                if (ok != null) okHeight.set(ok.getHeight());
            });
            assertTrue("OK action height >= 48dp at 1.3x: " + okHeight.get(),
                    okHeight.get() >= min48Px);
            captureSigning("largefont");
        } finally {
            instrumentation.runOnMainSync(() ->
                    ComponentGalleryActivity.setReviewConfiguration(null));
        }
    }

    private View showSigningDialog() throws Exception {
        instrumentation.runOnMainSync(() -> SignatureKeyDialog.show(host));
        View dialog = pollDialog(context.getString(R.string.signature_key), 30_000);
        assertNotNull("Signing dialog shown", dialog);
        return dialog;
    }

    private View showSigningDialogAnyTitle() throws Exception {
        instrumentation.runOnMainSync(() -> SignatureKeyDialog.show(host));
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            for (View root : WindowInspector.getGlobalWindowViews()) {
                if (ownerActivity(root) != host) continue;
                View titleView = root.findViewById(androidx.appcompat.R.id.alertTitle);
                if (titleView instanceof TextView textView
                        && !textView.getText().toString().isEmpty()) {
                    return root;
                }
            }
            Thread.sleep(200);
        }
        fail("Signing dialog shown (any title)");
        return null;
    }

    private void driveSigningProbe(View dialog) throws Exception {
        AutoCompleteTextView aliasInput = dialog.findViewById(R.id.actv_key_alias);
        AutoCompleteTextView pathInput = dialog.findViewById(R.id.actv_signature_key);
        TextView passwordEt = dialog.findViewById(R.id.et_password);
        assertNotNull("Alias field present", aliasInput);
        assertNotNull("Path field present", pathInput);
        assertNotNull("Password field present", passwordEt);
        instrumentation.runOnMainSync(() -> {
            passwordEt.setText(PASSWORD);
            pathInput.setText(fixturePath, false);
            aliasInput.setText("beta", false);
        });
        assertAdapterHasAliases(aliasInput, 30_000);
        pollText(aliasInput, "beta", 15_000);
        Thread.sleep(1_500);
        assertEquals("Alias kept after probe", "beta", textOf(aliasInput));
    }

    private void pollTitleColor(View dialog, int expected, long timeoutMs)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        int seen = 0;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<Integer> color = new AtomicReference<>(0);
            instrumentation.runOnMainSync(() -> {
                TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
                if (title != null) color.set(title.getCurrentTextColor());
            });
            seen = color.get();
            if (seen == expected) return;
            Thread.sleep(200);
        }
        assertEquals("Dialog title color", expected, seen);
    }

    private void finishHost() throws Exception {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
        host = null;
    }

    private void startHost() throws Exception {
        host = (ComponentGalleryActivity) instrumentation.startActivitySync(
                new Intent(context, ComponentGalleryActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    private void relaunchHost() throws Exception {
        finishHost();
        startHost();
    }

    private void captureSigning(String name) throws Exception {
        Thread.sleep(700);
        instrumentation.waitForIdleSync();
        Bitmap screenshot = instrumentation.getUiAutomation().takeScreenshot();
        assertNotNull(screenshot);
        try {
            File directory = new File(context.getExternalFilesDir(null), "signing_theme");
            assertTrue(directory.isDirectory() || directory.mkdirs());
            try (FileOutputStream out = new FileOutputStream(new File(directory, name + ".png"))) {
                assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, out));
            }
        } finally {
            screenshot.recycle();
        }
    }

    private String seedProfile(String label, String alias) throws Exception {
        return seedProfile(label, alias, PASSWORD);
    }

    private String seedProfile(String label, String alias, String passphrase)
            throws Exception {
        return seedProfileOn(fixturePath, label, alias, passphrase);
    }

    private String seedProfileOn(String path, String label, String alias,
                                 String passphrase) throws Exception {
        Credential saved = callOffMain(() ->
                store.save(label, path, alias, passphrase));
        seededProfileIds.add(saved.id);
        return saved.label;
    }

    private void applyProfileFromDropdown(AutoCompleteTextView profileActv, View dialog,
                                          String label) throws Exception {
        // Profile labels load asynchronously into the adapter; wait for ours.
        long deadline = SystemClock.uptimeMillis() + 30_000;
        int position = -1;
        while (SystemClock.uptimeMillis() < deadline && position < 0) {
            AtomicReference<Integer> found = new AtomicReference<>(-1);
            instrumentation.runOnMainSync(() -> {
                if (profileActv.getAdapter() == null) return;
                for (int i = 0; i < profileActv.getAdapter().getCount(); i++) {
                    if (label.equals(profileActv.getAdapter().getItem(i))) {
                        found.set(i);
                        break;
                    }
                }
            });
            position = found.get();
            if (position < 0) Thread.sleep(200);
        }
        assertTrue("Profile loaded into dropdown adapter: " + label, position >= 0);

        // Clear any applied label first so dropdown filtering cannot hide
        // the other profile, then tap the row for real.
        instrumentation.runOnMainSync(() -> {
            profileActv.setText("", false);
            profileActv.showDropDown();
        });
        instrumentation.waitForIdleSync();
        View popup = pollDropdownPopup(dialog, 15_000);
        assertNotNull("Profile dropdown shown", popup);
        ListView list = find(popup, ListView.class);
        assertNotNull("Profile list present", list);
        final int pos = position;
        instrumentation.runOnMainSync(() -> list.performItemClick(
                list.getAdapter().getView(pos, null, list), pos,
                list.getAdapter().getItemId(pos)));
        instrumentation.waitForIdleSync();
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

    private void pollText(TextView view, String expected, long timeoutMs) throws Exception {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        String seen = null;
        while (SystemClock.uptimeMillis() < deadline) {
            AtomicReference<String> current = new AtomicReference<>();
            instrumentation.runOnMainSync(() ->
                    current.set(view.getText() == null ? "" : view.getText().toString()));
            seen = current.get();
            if (expected.equals(seen)) return;
            Thread.sleep(200);
        }
        assertEquals("Field reaches expected text", expected, seen);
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
