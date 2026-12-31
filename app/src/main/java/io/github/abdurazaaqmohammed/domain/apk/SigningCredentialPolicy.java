package io.github.abdurazaaqmohammed.domain.apk;

/**
 * Pure decision policy for the signing credential workflow.
 * Extracted from SignatureKeyDialog (onSignatureOk and bindLive).
 * The class keeps no Android dependencies and imports nothing.
 * The caller owns every side effect: preference writes, encryption,
 * and the keystore password check behind ReGatewayHolder.
 */
public final class SigningCredentialPolicy {

    /** Default password the dialog uses for the bundled debug keystore. */
    public static final String DEFAULT_DEBUG_KEY_PASSWORD = "android";

    /** Why the OK action must stop and keep the dialog open. */
    public enum Error {
        /** Continue with signing. */
        NONE,
        /** Biometrics need a stored password: ask the user to type one. */
        ENTER_PASSWORD_FIRST,
        /** The selected key needs a password but none resolved. */
        NO_PASSWORD
    }

    /**
     * Immutable credential decision for one OK action.
     * The caller applies the flags in this order:
     * store or erase the encrypted password, write the biometric
     * preference, then stop on a non-NONE error.
     */
    public static final class Decision {
        /** Stop reason; NONE when the dialog may continue. */
        public final Error error;
        /** True: store keyPass as the encrypted resolved password. */
        public final boolean encryptStoredPassword;
        /** True: erase the stored keyPass preference. */
        public final boolean removeStoredPassword;
        /** True: write the useBiometrics preference. */
        public final boolean writeBiometricPref;
        /** Value for the useBiometrics preference; meaningful only when writeBiometricPref is true. */
        public final boolean biometricPrefValue;
        /** True: run the biometric prompt before signing. */
        public final boolean useBiometricsForSigning;

        private Decision(Error error, boolean encryptStoredPassword, boolean removeStoredPassword,
                         boolean writeBiometricPref, boolean biometricPrefValue,
                         boolean useBiometricsForSigning) {
            this.error = error;
            this.encryptStoredPassword = encryptStoredPassword;
            this.removeStoredPassword = removeStoredPassword;
            this.writeBiometricPref = writeBiometricPref;
            this.biometricPrefValue = biometricPrefValue;
            this.useBiometricsForSigning = useBiometricsForSigning;
        }
    }

    private SigningCredentialPolicy() {
    }

    private static boolean isEmpty(String value) {
        return value == null || value.isEmpty();
    }

    /**
     * Resolves the password for the selected key.
     * An empty password on the bundled debug keystore becomes the
     * Android default password. Any other empty password stays empty.
     */
    public static String resolvePassword(String rawPassword, boolean debugKeystore) {
        return debugKeystore && isEmpty(rawPassword) ? DEFAULT_DEBUG_KEY_PASSWORD : rawPassword;
    }

    /**
     * Decides credential storage for one OK action. The key already
     * passed the requiresPassword check and the keystore password
     * check, so resolvedPassword is the verified password or empty.
     * Mirrors the branch order of SignatureKeyDialog.onSignatureOk:
     * biometric first, then the save-password rules.
     */
    public static Decision decideCredential(String resolvedPassword, boolean biometricChecked,
                                            boolean savePasswordChecked, boolean wasUsingBiometrics) {
        boolean hasPassword = !isEmpty(resolvedPassword);
        if (biometricChecked) {
            if (hasPassword) {
                return new Decision(Error.NONE, true, false, true, true, true);
            }
            if (wasUsingBiometrics) {
                // Keep the stored password untouched and reuse biometrics.
                return new Decision(Error.NONE, false, false, false, false, true);
            }
            return new Decision(Error.ENTER_PASSWORD_FIRST, false, false, false, false, false);
        }
        boolean encrypt = savePasswordChecked && hasPassword;
        boolean remove = !savePasswordChecked;
        Error error = hasPassword ? Error.NONE : Error.NO_PASSWORD;
        return new Decision(error, encrypt, remove, wasUsingBiometrics, false, false);
    }

    /**
     * Decides live password storage in the settings screen binding.
     * Store the encrypted password only while save-password is checked
     * and the field holds text; erase it in every other state.
     */
    public static boolean shouldStoreLivePassword(boolean savePasswordChecked, String currentText) {
        return savePasswordChecked && !isEmpty(currentText);
    }
}