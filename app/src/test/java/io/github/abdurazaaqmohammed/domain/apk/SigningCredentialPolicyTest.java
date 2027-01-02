package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

import io.github.abdu.domain.apk.SigningCredentialPolicy.Decision;
import io.github.abdu.domain.apk.SigningCredentialPolicy.Error;
import io.github.abdu.domain.apk.SigningCredentialPolicy;

/**
 * Unit tests for the signing credential decision policy.
 * Every case mirrors a branch of SignatureKeyDialog.onSignatureOk
 * and of the live settings binding in SignatureKeyDialog.bindLive.
 */
public class SigningCredentialPolicyTest {

    private static final String PASS = "secret";

    // --- resolvePassword -------------------------------------------------

    @Test
    public void nonEmptyPasswordPassesThrough() {
        assertEquals(PASS, SigningCredentialPolicy.resolvePassword(PASS, false));
        assertEquals(PASS, SigningCredentialPolicy.resolvePassword(PASS, true));
    }

    @Test
    public void emptyPasswordStaysEmptyOnNormalKey() {
        assertEquals("", SigningCredentialPolicy.resolvePassword("", false));
    }

    @Test
    public void emptyPasswordOnDebugKeyBecomesAndroidDefault() {
        assertEquals("android", SigningCredentialPolicy.resolvePassword("", true));
        assertEquals("android", SigningCredentialPolicy.resolvePassword(null, true));
    }

    // --- decideCredential: biometric branch -------------------------------

    @Test
    public void biometricWithPasswordEncryptsAndEnablesBiometrics() {
        Decision d = SigningCredentialPolicy.decideCredential(PASS, true, false, false);
        assertEquals(Error.NONE, d.error);
        assertTrue(d.encryptStoredPassword);
        assertFalse(d.removeStoredPassword);
        assertTrue(d.writeBiometricPref);
        assertTrue(d.biometricPrefValue);
        assertTrue(d.useBiometricsForSigning);
    }

    @Test
    public void biometricWithoutPasswordKeepsStoredPasswordWhenPreviouslyEnabled() {
        Decision d = SigningCredentialPolicy.decideCredential("", true, true, true);
        assertEquals(Error.NONE, d.error);
        assertFalse(d.encryptStoredPassword);
        assertFalse(d.removeStoredPassword);
        assertFalse(d.writeBiometricPref);
        assertTrue(d.useBiometricsForSigning);
    }

    @Test
    public void biometricWithoutPasswordAndNoHistoryRequiresEntry() {
        Decision d = SigningCredentialPolicy.decideCredential("", true, true, false);
        assertEquals(Error.ENTER_PASSWORD_FIRST, d.error);
        assertFalse(d.encryptStoredPassword);
        assertFalse(d.removeStoredPassword);
        assertFalse(d.writeBiometricPref);
        assertFalse(d.useBiometricsForSigning);
    }

    // --- decideCredential: non-biometric branch ---------------------------

    @Test
    public void saveCheckedWithPasswordEncrypts() {
        Decision d = SigningCredentialPolicy.decideCredential(PASS, false, true, false);
        assertEquals(Error.NONE, d.error);
        assertTrue(d.encryptStoredPassword);
        assertFalse(d.removeStoredPassword);
        assertFalse(d.writeBiometricPref);
        assertFalse(d.useBiometricsForSigning);
    }

    @Test
    public void saveCheckedWithPasswordClearsBiometricPreference() {
        Decision d = SigningCredentialPolicy.decideCredential(PASS, false, true, true);
        assertEquals(Error.NONE, d.error);
        assertTrue(d.encryptStoredPassword);
        assertTrue(d.writeBiometricPref);
        assertFalse(d.biometricPrefValue);
    }

    @Test
    public void saveUncheckedErasesStoredPassword() {
        Decision d = SigningCredentialPolicy.decideCredential(PASS, false, false, false);
        assertEquals(Error.NONE, d.error);
        assertFalse(d.encryptStoredPassword);
        assertTrue(d.removeStoredPassword);
        assertFalse(d.writeBiometricPref);
    }

    @Test
    public void saveUncheckedWithEmptyPasswordErasesAndReportsNoPassword() {
        Decision d = SigningCredentialPolicy.decideCredential("", false, false, true);
        assertEquals(Error.NO_PASSWORD, d.error);
        assertFalse(d.encryptStoredPassword);
        assertTrue(d.removeStoredPassword);
        assertTrue(d.writeBiometricPref);
        assertFalse(d.biometricPrefValue);
    }

    @Test
    public void saveCheckedWithEmptyPasswordWritesNothingAndReportsNoPassword() {
        Decision d = SigningCredentialPolicy.decideCredential("", false, true, false);
        assertEquals(Error.NO_PASSWORD, d.error);
        assertFalse(d.encryptStoredPassword);
        assertFalse(d.removeStoredPassword);
        assertFalse(d.writeBiometricPref);
    }

    @Test
    public void nullPasswordTreatedAsEmpty() {
        Decision d = SigningCredentialPolicy.decideCredential(null, false, true, false);
        assertEquals(Error.NO_PASSWORD, d.error);
        assertFalse(d.encryptStoredPassword);
    }

    // --- shouldStoreLivePassword ------------------------------------------

    @Test
    public void liveStorageOnlyWhenCheckedAndTextPresent() {
        assertTrue(SigningCredentialPolicy.shouldStoreLivePassword(true, PASS));
        assertFalse(SigningCredentialPolicy.shouldStoreLivePassword(true, ""));
        assertFalse(SigningCredentialPolicy.shouldStoreLivePassword(true, null));
        assertFalse(SigningCredentialPolicy.shouldStoreLivePassword(false, PASS));
    }

    // --- fake store application: dialog wiring end to end ------------------

    /** Minimal fake of the dialog side effects: prefs map plus a fake encryptor. */
    private static final class FakeCredentialStore {
        final Map<String, String> prefs = new HashMap<>();

        void apply(Decision decision, String resolvedPassword) {
            if (decision.encryptStoredPassword) {
                prefs.put("keyPass", "enc:" + resolvedPassword);
            } else if (decision.removeStoredPassword) {
                prefs.remove("keyPass");
            }
            if (decision.writeBiometricPref) {
                prefs.put("useBiometrics", String.valueOf(decision.biometricPrefValue));
            }
        }
    }

    @Test
    public void fakeStoreReachesExpectedStateAcrossOkActions() {
        FakeCredentialStore store = new FakeCredentialStore();
        // First OK: biometric with a password stores the encrypted password.
        store.apply(SigningCredentialPolicy.decideCredential(PASS, true, false, false), PASS);
        assertEquals("enc:" + PASS, store.prefs.get("keyPass"));
        assertEquals("true", store.prefs.get("useBiometrics"));
        // Second OK: biometric without a password, history present, keeps both.
        store.apply(SigningCredentialPolicy.decideCredential("", true, false, true), "");
        assertEquals("enc:" + PASS, store.prefs.get("keyPass"));
        assertEquals("true", store.prefs.get("useBiometrics"));
        // Third OK: biometrics off erases the password and clears the flag.
        Decision off = SigningCredentialPolicy.decideCredential("", false, false, true);
        store.apply(off, "");
        assertFalse(store.prefs.containsKey("keyPass"));
        assertEquals("false", store.prefs.get("useBiometrics"));
    }
}