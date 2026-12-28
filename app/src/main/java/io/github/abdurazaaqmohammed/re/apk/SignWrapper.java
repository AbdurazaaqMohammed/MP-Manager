package io.github.abdurazaaqmohammed.re.apk;

import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;

import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

import io.github.abdurazaaqmohammed.util.hash.PasswordEncryptor;

import android.content.SharedPreferences;
import android.os.Build;
import android.text.InputType;
import android.text.TextUtils;
import android.widget.EditText;
import android.widget.LinearLayout;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.UiFields;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.preference.PreferenceManager;

import com.android.apksig.ApkSigner;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;

import mt.signature.generate.BouncyCastleKeystoreGenerator;
import mt.signature.generate.Pk8KeyLoader;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Collections;
import java.util.Locale;
import java.util.concurrent.Executor;

import android.content.SharedPreferences;
import android.os.Build;

public class SignWrapper {

    public interface SignKeyCallback {
        void onAuthenticated(SignWrapper signWrapper);
    }

    private static final String DEFAULT_SIGNED_BY = "Android Gradle 8.0.2";
    private static final String PK8_EXT = ".pk8";
    private static final String PEM_EXT = ".pem";
    private static final String X509_PEM_EXT = ".x509.pem";

    private final File key;
    private final char[] password;
    private final boolean v1;
    private final boolean v2;
    private final boolean v3;
    private final boolean v4;
    private final boolean zipalign;
    private final String signedBy;
    /** Keystore alias to sign with; {@code null}/blank keeps the first key entry. */
    private final String keyAlias;
    /** Optional stop token from a controllable progress dialog. */
    private TransferControl control;

    /** Lets a controllable progress dialog stop signing between stages. */
    public void setControl(TransferControl control) {
        this.control = control;
    }

    private void checkpoint() {
        if (control != null) control.checkpoint();
    }

    public SignWrapper(File signatureKeyFile, String password, boolean v1Enabled, boolean v2Enabled, boolean v3Enabled, boolean v4Enabled, CharSequence signedBy, boolean zipalign) {
        this(signatureKeyFile, password, v1Enabled, v2Enabled, v3Enabled, v4Enabled, signedBy, zipalign, null);
    }

    public SignWrapper(File signatureKeyFile, String password, boolean v1Enabled, boolean v2Enabled, boolean v3Enabled, boolean v4Enabled, CharSequence signedBy, boolean zipalign, String keyAlias) {
        this.key = signatureKeyFile;
        this.password = password == null ? new char[0] : password.toCharArray();
        this.v1 = v1Enabled;
        this.v2 = v2Enabled;
        this.v3 = v3Enabled;
        this.v4 = v4Enabled;
        this.zipalign = zipalign;
        this.signedBy = signedBy == null ? null : signedBy.toString();
        this.keyAlias = keyAlias == null || keyAlias.trim().isEmpty() ? null : keyAlias.trim();
    }

    public SignWrapper(File signatureKeyFile, String password, boolean v1Enabled, boolean v2Enabled, boolean v3Enabled, boolean v4Enabled, CharSequence signedBy) {
        this(signatureKeyFile, password, v1Enabled, v2Enabled, v3Enabled, v4Enabled, signedBy, true);
    }

    public SignWrapper(File signatureKeyFile, String password, boolean v1Enabled, boolean v2Enabled, boolean v3Enabled, boolean v4Enabled) {
        this(signatureKeyFile, password, v1Enabled, v2Enabled, v3Enabled, v4Enabled, null);
    }

    public SignWrapper(String pathToSignatureFile, String password, boolean v1Enabled, boolean v2Enabled, boolean v3Enabled, boolean v4Enabled) {
        this(new File(pathToSignatureFile), password, v1Enabled, v2Enabled, v3Enabled, v4Enabled, null);
    }

    public SignWrapper(String pathToSignatureFile, String password, AppCompatActivity context) {
        SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(context);
        this.key = new File(pathToSignatureFile);
        this.password = password == null ? new char[0] : password.toCharArray();
        this.v1 = settings.getBoolean("v1", true);
        this.v2 = settings.getBoolean("v2", true);
        this.v3 = settings.getBoolean("v3", true);
        this.v4 = settings.getBoolean("v4", false);
        this.zipalign = settings.getBoolean("zipalign", true);
        this.signedBy = settings.getString("signedBy", DEFAULT_SIGNED_BY);
        String alias = settings.getString("keyAlias", null);
        this.keyAlias = alias == null || alias.trim().isEmpty() ? null : alias.trim();
    }

    public SignWrapper(String pathToSignatureFile, String password) {
        this(pathToSignatureFile, password, true, true, true, false);
    }

    private static void feedback(AppCompatActivity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private static void feedback(AppCompatActivity activity, @androidx.annotation.StringRes int resId) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        feedback(activity, activity.getString(resId));
    }

    /**
     * The saved password, or {@code null} when the stored blob can no longer
     * be decrypted (AndroidKeyStore key invalidated). A stale blob is dropped
     * so it is not retried (and, in prefill code, shown) on every operation.
     */
    private static String storedPassword(SharedPreferences prefs) {
        String stored = PasswordEncryptor.tryDecryptString(prefs.getString("keyPass", ""));
        if (stored == null) {
            prefs.edit().remove("keyPass").apply();
            return null;
        }
        return stored;
    }

    /**
     * Returns the variant of {@code password} that actually unlocks the key,
     * or {@code null} when none does. Paste artifacts (trailing spaces or
     * newlines from a clipboard copy) are the common cause of a correctly
     * typed password being judged invalid, so after the exact value fails we
     * retry with edge whitespace stripped. Exact matches win first, so a
     * password that truly starts or ends with a space still works.
     */
    public static String resolveVerifiedPassword(File keyFile, String password) {
        if (password == null) return null;
        if (verifyKeystorePassword(keyFile, password)) return password;
        String stripped = password.trim();
        if (!stripped.equals(password) && !stripped.isEmpty()
                && verifyKeystorePassword(keyFile, stripped)) {
            return stripped;
        }
        return null;
    }

    public static void requireAuth(AppCompatActivity activity, SignKeyCallback callback) {
        requireAuth(activity, callback, () -> {});
    }

    public static void requireAuth(AppCompatActivity activity, SignKeyCallback callback, Runnable onAbandoned) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity);
        String keyPath;
        try {
            keyPath = prefs.getString("keyPath", FileUtils.getDebugKeystore(activity).getPath());
        } catch (IOException e) {
            feedback(activity, activity.getString(R.string.sig_default_key_failed, String.valueOf(e.getMessage())));
            onAbandoned.run();
            return;
        }
        File keyFile = new File(keyPath);
        boolean v1 = prefs.getBoolean("v1", true);
        boolean v2 = prefs.getBoolean("v2", true);
        boolean v3 = prefs.getBoolean("v3", true);
        boolean v4 = prefs.getBoolean("v4", false);
        boolean zipalign = prefs.getBoolean("zipalign", true);
        String signedBy = prefs.getString("signedBy", DEFAULT_SIGNED_BY);
        String keyAlias = prefs.getString("keyAlias", null);

        boolean isDebugKey = keyPath.toLowerCase(Locale.ROOT).endsWith("debug.keystore");
        if (!isDebugKey && !keyFile.isFile()) {
            feedback(activity, activity.getString(R.string.signing_key_file_missing, keyFile.getAbsolutePath()));
            onAbandoned.run();
            return;
        }
        if (isDebugKey) {
            callback.onAuthenticated(new SignWrapper(keyFile, "android", v1, v2, v3, v4, signedBy, zipalign, keyAlias));
        } else if (isPk8OrPemPath(keyPath) && !requiresPassword(keyFile)) {
            callback.onAuthenticated(new SignWrapper(keyFile, null, v1, v2, v3, v4, signedBy, zipalign, keyAlias));
        } else if (prefs.getBoolean("useBiometrics", false) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            String storedPass = storedPassword(prefs);
            String verified = storedPass == null ? null : resolveVerifiedPassword(keyFile, storedPass);
            if (verified != null) {
                authenticateWithBiometrics(activity, keyFile, verified, v1, v2, v3, v4, signedBy, zipalign, keyAlias, callback, onAbandoned);
                return;
            }
            requestPassword(activity, keyFile, v1, v2, v3, v4, signedBy, zipalign, keyAlias, callback, onAbandoned);
        } else {
            String storedPass = prefs.getBoolean("save_password", false) ? storedPassword(prefs) : "";
            String verified = storedPass == null ? null : resolveVerifiedPassword(keyFile, storedPass);
            if (verified != null) {
                callback.onAuthenticated(new SignWrapper(keyFile, verified, v1, v2, v3, v4, signedBy, zipalign, keyAlias));
                return;
            }
            requestPassword(activity, keyFile, v1, v2, v3, v4, signedBy, zipalign, keyAlias, callback, onAbandoned);
        }
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    private static void applyDialogChrome(androidx.appcompat.app.AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEUTRAL));
    }

    private static void requestPassword(AppCompatActivity activity, File keyFile, boolean v1, boolean v2, boolean v3, boolean v4, String signedBy, boolean zipalign, String keyAlias, SignKeyCallback callback, Runnable onAbandoned) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity);
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        android.content.Context dialogContext = builder.getContext();
        EditText pwInput = new EditText(dialogContext);
        pwInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        pwInput.setHint(activity.getString(R.string.enter_password));
        MaterialSwitch cbRemember = new MaterialSwitch(dialogContext);
        cbRemember.setText(activity.getString(R.string.remember_password));
        cbRemember.setChecked(prefs.getBoolean("save_password", false));
        LinearLayout layout = new LinearLayout(dialogContext);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(48, 24, 48, 24);
        layout.addView(UiFields.wrap(dialogContext, pwInput, null, 0));
        layout.addView(cbRemember);
        boolean[] handled = {false};
        Runnable abandonOnce = () -> {
            if (!handled[0]) {
                handled[0] = true;
                onAbandoned.run();
            }
        };
        androidx.appcompat.app.AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(activity.getString(R.string.enter_password))
                .setView(layout)
                .setPositiveButton(android.R.string.ok, null)
                .setNegativeButton(android.R.string.cancel, (d, w) -> abandonOnce.run())
                .setOnCancelListener(d -> abandonOnce.run()));
        applyDialogChrome(dialog);
        // Keep-open OK: a wrong entry must let the user correct it here. The
        // stock listener dismissed the dialog and abandoned the whole
        // operation, so one typo (or a paste artifact) restarted everything.
        dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String password = pwInput.getText() != null ? pwInput.getText().toString() : "";
                    if (TextUtils.isEmpty(password)) {
                        pwInput.setError(activity.getString(R.string.no_password_entered));
                        feedback(activity, R.string.no_password_entered);
                        return;
                    }
                    if (!keyFile.isFile()) {
                        feedback(activity, activity.getString(R.string.signing_key_file_missing, keyFile.getAbsolutePath()));
                        abandonOnce.run();
                        dialog.dismiss();
                        return;
                    }
                    String verified = resolveVerifiedPassword(keyFile, password);
                    if (verified == null) {
                        pwInput.setError(activity.getString(R.string.invalid_password));
                        feedback(activity, R.string.invalid_password);
                        pwInput.requestFocus();
                        return;
                    }
                    handled[0] = true;
                    boolean remember = cbRemember.isChecked();
                    prefs.edit().putBoolean("save_password", remember).apply();
                    if (remember) {
                        prefs.edit().putString("keyPass", PasswordEncryptor.encryptString(verified)).apply();
                    } else {
                        prefs.edit().remove("keyPass").apply();
                    }
                    dialog.dismiss();
                    callback.onAuthenticated(new SignWrapper(keyFile, verified, v1, v2, v3, v4, signedBy, zipalign, keyAlias));
                });
    }

    private static void authenticateWithBiometrics(AppCompatActivity activity, File keyFile, String storedPass, boolean v1, boolean v2, boolean v3, boolean v4, String signedBy, boolean zipalign, String keyAlias, SignKeyCallback callback, Runnable onAbandoned) {
        Executor executor = ContextCompat.getMainExecutor(activity);
        BiometricPrompt biometricPrompt = new BiometricPrompt(activity, executor, new BiometricPrompt.AuthenticationCallback() {
            @Override
            public void onAuthenticationError(int errorCode, @NonNull CharSequence errString) {
                super.onAuthenticationError(errorCode, errString);
                feedback(activity, activity.getString(R.string.sig_auth_error, errString));
                onAbandoned.run();
            }

            @Override
            public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result) {
                super.onAuthenticationSucceeded(result);
                callback.onAuthenticated(new SignWrapper(keyFile, storedPass, v1, v2, v3, v4, signedBy, zipalign, keyAlias));
            }

            @Override
            public void onAuthenticationFailed() {
                super.onAuthenticationFailed();
                feedback(activity, activity.getString(R.string.sig_auth_failed));
            }
        });
        BiometricPrompt.PromptInfo.Builder auth = new BiometricPrompt.PromptInfo.Builder()
                .setTitle(activity.getString(R.string.auth_sign))
                .setSubtitle(activity.getString(R.string.auth_sign_msg));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            auth.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG | BiometricManager.Authenticators.DEVICE_CREDENTIAL);
        } else auth.setDeviceCredentialAllowed(true);
        biometricPrompt.authenticate(auth.build());
    }

    private static boolean verifyKeystorePassword(File keyFile, String password) {
        return verifySigningKeyPassword(keyFile, password);
    }

    public static boolean requiresPassword(File keyFile) {
        if (keyFile == null) return false;
        String lower = keyFile.getName().toLowerCase(Locale.ROOT);
        if (lower.endsWith("debug.keystore")) return false;
        if (!isPk8OrPemPath(keyFile.getPath())) return true;
        File pkSource = resolvePrivateKeyFile(keyFile);
        if (pkSource == null || !pkSource.isFile()) return false;
        try {
            return Pk8KeyLoader.isEncrypted(readKeyBytesCapped(pkSource));
        } catch (Exception ignored) {
            return false;
        }
    }

    public static boolean verifySigningKeyPassword(File keyFile, String password) {
        if (keyFile == null || password == null) return false;
        if (isPk8OrPemPath(keyFile.getPath())) {
            File pkSource = resolvePrivateKeyFile(keyFile);
            if (pkSource == null || !pkSource.isFile()) return false;
            try {
                Pk8KeyLoader.loadPrivateKey(readKeyBytesCapped(pkSource), password.toCharArray());
                return true;
            } catch (Exception ignored) {
                return false;
            }
        }
        return BouncyCastleKeystoreGenerator.verifyKeystorePassword(keyFile, password);
    }

    public void signApk(File inputApk, File output, boolean v1, boolean v2, boolean v3, boolean v4) throws Exception {
        signApk(inputApk, output, v1, v2, v3, v4, null, 0, 100);
    }

    public void signApk(File inputApk, File output, boolean v1, boolean v2, boolean v3, boolean v4,
                        ProgressManager pm) throws Exception {
        signApk(inputApk, output, v1, v2, v3, v4, pm, 0, 100);
    }

    public void signApk(File inputApk, File output, boolean v1, boolean v2, boolean v3, boolean v4,
                        ProgressManager pm, int startPct, int endPct) throws Exception {
        signApkInternal(inputApk, output, v1, v2, v3, v4, pm, startPct, endPct, zipalign);
    }

    /** Signs an APK that the caller already aligned, skipping the align rebuild. */
    public void signApkPreAligned(File inputApk, File output) throws Exception {
        signApkInternal(inputApk, output, v1, v2, v3, v4, null, 0, 100, false);
    }

    public void signApkPreAligned(File inputApk, File output, ProgressManager pm,
                                  int startPct, int endPct) throws Exception {
        signApkInternal(inputApk, output, v1, v2, v3, v4, pm, startPct, endPct, false);
    }

    private void signApkInternal(File inputApk, File output, boolean v1, boolean v2, boolean v3, boolean v4,
                                 ProgressManager pm, int startPct, int endPct, boolean doZipalign) throws Exception {
        checkpoint();
        if (pm != null) pm.control().checkpoint();
        boolean inPlace = inputApk.equals(output);
        File actualOutput = inPlace ? resolveSibling(output, output.getName() + ".tmp") : output;
        boolean outputPreExisted = !inPlace && actualOutput.exists();

        File actualInput = inputApk;
        File alignedCopy = null;
        if (doZipalign) {
            alignedCopy = alignedCopyOf(inputApk, actualOutput);
            if (alignedCopy != null) actualInput = alignedCopy;
        }
        File v4File = v4 ? getV4SignatureOutputFile(inputApk, actualOutput) : null;

        try {
            try {
                signWithApkSigner(actualInput, actualOutput, v4File, v1, v2, v3, v4, pm, startPct, endPct);
            } catch (Throwable t) {
                if (alignedCopy == null && isZipHeaderMismatch(t)) {
                    alignedCopy = alignedCopyOf(inputApk, actualOutput);
                    if (alignedCopy != null) {
                        signWithApkSigner(alignedCopy, actualOutput, v4File, v1, v2, v3, v4, pm, startPct, endPct);
                    } else {
                        throw t;
                    }
                } else {
                    throw t;
                }
            }
        } catch (Throwable t) {
            if (inPlace || !outputPreExisted) {
                try {
                    //noinspection ResultOfMethodCallIgnored
                    actualOutput.delete();
                } catch (Exception ignored) {
                }
            }
            if (v4File != null) {
                try {
                    //noinspection ResultOfMethodCallIgnored
                    v4File.delete();
                } catch (Exception ignored) {
                }
            }
            throw t;
        } finally {
            if (alignedCopy != null) {
                try {
                    if (!alignedCopy.delete()) alignedCopy.deleteOnExit();
                } catch (Exception ignored) {
                }
            }
        }

        if (inPlace) {
            finishInPlaceSign(inputApk, actualOutput);
        }
    }

    private void signWithApkSigner(File inputApk, File outputApk, File v4File,
                                   boolean v1, boolean v2, boolean v3, boolean v4,
                                   ProgressManager pm, int startPct, int endPct) throws Exception {
        checkpoint();
        if (pm != null) pm.control().checkpoint();
        ApkSigner.Builder builder = new ApkSigner.Builder(Collections.singletonList(createSignerConfig()))
                .setInputApk(inputApk)
                .setOutputApk(outputApk)
                .setCreatedBy(TextUtils.isEmpty(signedBy) ? DEFAULT_SIGNED_BY : signedBy)
                .setV1SigningEnabled(v1)
                .setV2SigningEnabled(v2)
                .setV3SigningEnabled(v3)
                .setV4SigningEnabled(v4);
        if (pm != null) {
            builder.setProgressCallback((done, total) -> {
                checkpoint();
                pm.control().checkpoint();
                pm.setScaledProgress(done, Math.max(1, total), startPct, endPct);
            });
        }
        if (v4File != null) {
            builder.setV4SignatureOutputFile(v4File);
        }
        // apksig uses RandomAccessFile directly, so repair a previously
        // root-deleted destination before handing it to the signer.
        FileUtils.createNewFile(outputApk);
        checkpoint();
        builder.build().sign();
        if (pm != null) pm.control().checkpoint();
    }

    private static boolean isZipHeaderMismatch(Throwable t) {
        for (Throwable cur = t; cur != null; cur = cur.getCause()) {
            if (cur instanceof com.android.apksig.zip.ZipFormatException
                    || cur instanceof com.android.apksig.apk.ApkFormatException) {
                return true;
            }
        }
        return false;
    }

    /**
     * Writes the configured signing key + certificate chain into a BKS keystore
     * the vendored Xposed-patcher engines can consume via their -k option. The
     * engines sign their (data-multiplexed) output in place with this key; a
     * post-hoc apksig pass would re-serialize the zip, materialize the engines'
     * entry links and roughly double the file size.
     */
    /**
     * Writes the configured signing key + certificate chain into a keystore of
     * the given type that the vendored Xposed-patcher engines can consume via
     * their -k option. The engines sign their (data-multiplexed) output in
     * place with this key; a post-hoc apksig pass would re-serialize the zip,
     * materialize the engines' entry links and roughly double the file size.
     * The write is verified with a read-back of the same type (the engines read
     * exactly this way), because BKS/JKS provider support differs per Android
     * version — e.g. KeyStore.getDefaultType() is JKS on some Android 12
     * builds but BKS on others.
     */
    public void exportKey(File outFile, String storeType, String password, String alias) throws Exception {
        ApkSigner.SignerConfig config = createSignerConfig();
        char[] pass = password.toCharArray();
        KeyStore ks = KeyStore.getInstance(storeType);
        ks.load(null, null);
        ks.setKeyEntry(alias, config.getPrivateKey(), pass,
                config.getCertificates().toArray(new X509Certificate[0]));
        try (FileOutputStream out = new FileOutputStream(outFile)) {
            ks.store(out, pass);
        }
        // Read-back verification with the same instance type the engine uses.
        KeyStore check = KeyStore.getInstance(storeType);
        try (InputStream in = new FileInputStream(outFile)) {
            check.load(in, pass);
        }
        if (check.getEntry(alias, new KeyStore.PasswordProtection(pass)) == null) {
            throw new IOException("Exported " + storeType + " keystore failed verification");
        }
    }

    /** The configured signing key material, for signers that take a
     *  PrivateKey + certificate chain directly. Call only after
     *  {@link #requireAuth} succeeded. */
    public ApkSigner.SignerConfig signerConfig() throws Exception {
        return createSignerConfig();
    }

    private static File alignedCopyOf(File inputApk, File output) {
        File parent = output.getParentFile() != null ? output.getParentFile() : inputApk.getParentFile();
        if (parent == null) return null;
        File tmp = new File(parent, inputApk.getName() + ".align" + System.nanoTime() + ".tmp");
        try {
            ApkZipAlignUtil.rebuildApk(inputApk, tmp, null, null, null, null);
            return tmp;
        } catch (Exception e) {
            try {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            } catch (Exception ignored) {
            }
            return null;
        }
    }

    public void signApk(File inputApk, File output) throws Exception {
        signApk(inputApk, output, v1, v2, v3, v4, null, 0, 100);
    }

    public void signApk(File inputApk, File output, ProgressManager pm) throws Exception {
        signApk(inputApk, output, v1, v2, v3, v4, pm, 0, 100);
    }

    public void signApk(File inputApk, File output, ProgressManager pm, int startPct, int endPct) throws Exception {
        signApk(inputApk, output, v1, v2, v3, v4, pm, startPct, endPct);
    }

    public void signApk(File inputApk) throws Exception {
        signApk(inputApk, inputApk, v1, v2, v3, v4, null, 0, 100);
    }

    public void signApk(File inputApk, ProgressManager pm) throws Exception {
        signApk(inputApk, inputApk, v1, v2, v3, v4, pm, 0, 100);
    }

    public void signApk(File inputApk, ProgressManager pm, int startPct, int endPct) throws Exception {
        signApk(inputApk, inputApk, v1, v2, v3, v4, pm, startPct, endPct);
    }

    private ApkSigner.SignerConfig createSignerConfig() throws Exception {
        if (isPk8OrPemKey()) {
            return createPk8SignerConfig();
        }
        return createKeyStoreSignerConfig();
    }

    private ApkSigner.SignerConfig createPk8SignerConfig() throws Exception {
        File pk8 = findPk8File(key);
        File pem = findPemFile(key);
        if (pk8 != null && pem != null) {
            return buildSignerConfig(readPrivateKey(pk8, password), readCertificate(pem));
        }
        if (pem != null) {
            byte[] pemBytes = readAllBytes(pem);
            if (Pk8KeyLoader.hasPrivateKey(pemBytes) && Pk8KeyLoader.hasCertificate(pemBytes)) {
                return buildSignerConfig(readPrivateKey(pem, password), readCertificate(pem));
            }
        }
        throw new IOException("Could not load pk8/pem signing key from " + key.getPath()
                + ". Expected a .pk8 and a .pem file with the same name in the same directory.");
    }

    private ApkSigner.SignerConfig createKeyStoreSignerConfig() throws Exception {
        Exception lastError = null;
        String[] types = {"PKCS12", "JKS", "BKS"};
        for (String type : types) {
            try {
                return loadKeyStoreConfig(type);
            } catch (Exception e) {
                lastError = e;
            }
        }
        throw new IOException("Failed to load signing key from " + key.getPath(), lastError);
    }

    private ApkSigner.SignerConfig loadKeyStoreConfig(String type) throws Exception {
        try (InputStream in = FileUtils.getInputStream(key)) {
            KeyStore keyStore = BouncyCastleKeystoreGenerator.newKeyStore(type);
            keyStore.load(in, password);
            KeyStore.PrivateKeyEntry entry = BouncyCastleKeystoreGenerator.readPrivateKeyEntry(keyStore, password, keyAlias);
            return buildSignerConfig(entry.getPrivateKey(), (X509Certificate) entry.getCertificate());
        }
    }

    private static ApkSigner.SignerConfig buildSignerConfig(PrivateKey privateKey, X509Certificate certificate) {
        return new ApkSigner.SignerConfig.Builder("CERT", privateKey, Collections.singletonList(certificate)).build();
    }

    private static PrivateKey readPrivateKey(File file, char[] password) throws Exception {
        return Pk8KeyLoader.loadPrivateKey(readAllBytes(file), password);
    }

    private static X509Certificate readCertificate(File file) throws Exception {
        byte[] bytes = readAllBytes(file);
        byte[] der = Pk8KeyLoader.extractCertificateDer(bytes);
        if (der == null || der.length == 0) {
            throw new CertificateException("No CERTIFICATE found in " + file.getPath());
        }
        try (InputStream in = new ByteArrayInputStream(der)) {
            return (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(in);
        }
    }

    private boolean isPk8OrPemKey() {
        return isPk8OrPemPath(key.getName());
    }

    public static boolean isPk8OrPemPath(String path) {
        if (path == null) return false;
        String lower = path.toLowerCase(Locale.ROOT);
        return lower.endsWith(PK8_EXT) || lower.endsWith(PEM_EXT);
    }

    private static File resolvePrivateKeyFile(File keyFile) {
        File pk8 = findPk8File(keyFile);
        if (pk8 != null) return pk8;
        File pem = findPemFile(keyFile);
        if (pem != null) {
            try {
                if (Pk8KeyLoader.hasPrivateKey(readKeyBytesCapped(pem))) {
                    return pem;
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private static File findPk8File(File target) {
        if (target == null) return null;
        String name = target.getName();
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(PK8_EXT)) {
            return target.exists() ? target : null;
        }
        if (lower.endsWith(PEM_EXT)) {
            File pk8 = resolveSiblingIgnoreCase(target, baseName(name) + PK8_EXT);
            return pk8 != null && pk8.exists() ? pk8 : null;
        }
        return null;
    }

    private static File findPemFile(File target) {
        if (target == null) return null;
        String name = target.getName();
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(PEM_EXT)) {
            return target.exists() ? target : null;
        }
        if (lower.endsWith(PK8_EXT)) {
            String base = baseName(name);
            File pem = resolveSiblingIgnoreCase(target, base + PEM_EXT);
            if (pem != null && pem.exists()) return pem;
            pem = resolveSiblingIgnoreCase(target, base + X509_PEM_EXT);
            return pem != null && pem.exists() ? pem : null;
        }
        return null;
    }

    private static String baseName(String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(X509_PEM_EXT)) {
            return fileName.substring(0, fileName.length() - X509_PEM_EXT.length());
        }
        if (lower.endsWith(PEM_EXT)) {
            return fileName.substring(0, fileName.length() - PEM_EXT.length());
        }
        if (lower.endsWith(PK8_EXT)) {
            return fileName.substring(0, fileName.length() - PK8_EXT.length());
        }
        return fileName;
    }

    private static File resolveSibling(File file, String name) {
        File parent = file.getParentFile();
        return parent == null ? new File(name) : new File(parent, name);
    }

    private static File resolveSiblingIgnoreCase(File file, String name) {
        File exact = resolveSibling(file, name);
        if (exact.exists()) return exact;
        File parent = file.getParentFile();
        if (parent == null || !parent.isDirectory()) return null;
        File[] children = parent.listFiles();
        if (children == null) return null;
        for (File child : children) {
            if (child.getName().equalsIgnoreCase(name)) {
                return child;
            }
        }
        return null;
    }

    private File getV4SignatureOutputFile(File inputApk, File output) {
        String fileName = inputApk.getName();
        String formattedName = fileName.replaceFirst("\\.(xapk|aspk|apk[sm]|apk)$", ".idsig");
        String idsigName;
        if (fileName.equals(formattedName)) {
            int lastDot = fileName.lastIndexOf('.');
            if (lastDot == -1) {
                idsigName = fileName + "_signed";
            } else {
                idsigName = fileName.substring(0, lastDot) + "_signed." + fileName.substring(lastDot + 1);
            }
        } else {
            idsigName = formattedName;
        }
        return resolveSibling(output, idsigName);
    }

    static void finishInPlaceSign(File inputApk, File output) throws IOException {
        // Never delete the original before the signed copy is in place: a
        // failed rename after the delete would leave the user without either
        // file. Back the original up first and restore it if the swap fails.
        File backup = resolveSibling(inputApk, inputApk.getName() + ".signbak");
        if (!inputApk.renameTo(backup)) {
            throw new IOException("Failed to back up original file " + inputApk.getPath());
        }
        if (!output.renameTo(inputApk)) {
            if (!backup.renameTo(inputApk)) {
                throw new IOException("Failed to move signed file to " + inputApk.getPath()
                        + ", original kept at " + backup.getPath());
            }
            throw new IOException("Failed to move signed file to " + inputApk.getPath());
        }
        if (!backup.delete()) {
            backup.deleteOnExit();
        }
    }

    private static byte[] readAllBytes(File file) throws IOException {
        try (InputStream in = FileUtils.getInputStream(file)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        }
    }

    private static byte[] readKeyBytesCapped(File file) throws IOException {
        try (InputStream in = FileUtils.getInputStream(file)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int total = 0;
            int read;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > Pk8KeyLoader.MAX_KEY_FILE_BYTES) {
                    throw new IOException("Key file exceeds maximum supported size: " + file.getName());
                }
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        }
    }
}
