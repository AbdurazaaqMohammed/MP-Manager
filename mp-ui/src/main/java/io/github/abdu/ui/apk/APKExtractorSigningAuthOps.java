// APKExtractorActivity signing authentication. Bodies move verbatim from APKExtractorActivity.
package io.github.abdu.ui.apk;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.app.UiPortsApkExtract;
import io.github.abdu.app.UiPortsPrefs;
import io.github.abdu.domain.apk.extract.ApkInstallAnalysisPort;
import io.github.abdu.domain.apk.extract.ApkSigningConfig;
import io.github.abdu.domain.prefs.UiStorePort;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.UiFields;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.util.hash.PasswordEncryptor;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import android.os.Build;
import android.text.InputType;
import android.text.TextUtils;
import android.widget.EditText;
import android.widget.LinearLayout;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import java.io.File;
import java.util.Locale;

public final class APKExtractorSigningAuthOps {
    static void requireSigningAuth(APKExtractorActivity host, APKExtractorActivity.SigningConfigCallback callback) {
        requireSigningAuth(host, callback, () -> {});
    }

    static void requireSigningAuth(APKExtractorActivity host, APKExtractorActivity.SigningConfigCallback callback, Runnable onAbandoned) {
        ApkInstallAnalysisPort analysis = UiPortsApkExtract.apkExtractInstallAnalysis();
        UiStorePort.Store prefs =
                UiPortsPrefs.uiStore().open(host.getPackageName() + "_preferences");
        ApkSigningConfig base = analysis.loadSavedSigningConfig();
        String keyPath = base.keyPath;
        if (keyPath == null || keyPath.isEmpty()) {
            onAbandoned.run();
            return;
        }
        File keyFile = new File(keyPath);
        boolean isDebugKey = keyPath.toLowerCase(Locale.ROOT).endsWith("debug.keystore");
        if (!isDebugKey && !keyFile.isFile()) {
            APKExtractorAppActionOps.feedback(host, host.getString(R.string.signing_key_file_missing, keyFile.getAbsolutePath()));
            onAbandoned.run();
            return;
        }
        if (!analysis.requiresPassword(keyPath)) {
            String password = isDebugKey ? "android" : base.password;
            callback.onAuthenticated(copySigningConfig(base, password));
            return;
        }
        if (prefs.getBoolean("useBiometrics", false) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            String storedPass = storedPassword(prefs);
            String verified = storedPass == null ? null
                    : analysis.resolveVerifiedPassword(keyPath, storedPass);
            if (verified != null) {
                authenticateWithBiometrics(host, base, verified, callback, onAbandoned);
                return;
            }
            requestSigningPassword(host, base, callback, onAbandoned);
            return;
        }
        String storedPass = prefs.getBoolean("save_password", false) ? storedPassword(prefs) : "";
        String verified = storedPass == null ? null
                : analysis.resolveVerifiedPassword(keyPath, storedPass);
        if (verified != null) {
            callback.onAuthenticated(copySigningConfig(base, verified));
            return;
        }
        requestSigningPassword(host, base, callback, onAbandoned);
    }

    public static ApkSigningConfig copySigningConfig(ApkSigningConfig base, String password) {
        return new ApkSigningConfig(base.keyPath, password, base.v1, base.v2, base.v3, base.v4,
                base.zipalign, base.signedBy, base.keyAlias);
    }

    public static String storedPassword(UiStorePort.Store prefs) {
        String stored = PasswordEncryptor.tryDecryptString(prefs.getString("keyPass", ""));
        if (stored == null) prefs.edit().remove("keyPass").apply();
        return stored;
    }

    static void authenticateWithBiometrics(APKExtractorActivity host,
            ApkSigningConfig base, String verifiedPass, APKExtractorActivity.SigningConfigCallback callback, Runnable onAbandoned) {
        BiometricPrompt biometricPrompt = new BiometricPrompt(host, ContextCompat.getMainExecutor(host),
                new BiometricPrompt.AuthenticationCallback() {
                    @Override
                    public void onAuthenticationError(int errorCode, @NonNull CharSequence errString) {
                        super.onAuthenticationError(errorCode, errString);
                        APKExtractorAppActionOps.feedback(host, host.getString(R.string.sig_auth_error, errString));
                        onAbandoned.run();
                    }

                    @Override
                    public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result) {
                        super.onAuthenticationSucceeded(result);
                        callback.onAuthenticated(copySigningConfig(base, verifiedPass));
                    }

                    @Override
                    public void onAuthenticationFailed() {
                        super.onAuthenticationFailed();
                        APKExtractorAppActionOps.feedback(host, host.getString(R.string.sig_auth_failed));
                    }
                });
        BiometricPrompt.PromptInfo.Builder auth = new BiometricPrompt.PromptInfo.Builder()
                .setTitle(host.getString(R.string.auth_sign))
                .setSubtitle(host.getString(R.string.auth_sign_msg));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            auth.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG
                    | BiometricManager.Authenticators.DEVICE_CREDENTIAL);
        } else {
            auth.setDeviceCredentialAllowed(true);
        }
        biometricPrompt.authenticate(auth.build());
    }

    static void requestSigningPassword(APKExtractorActivity host,
            ApkSigningConfig base, APKExtractorActivity.SigningConfigCallback callback, Runnable onAbandoned) {
        ApkInstallAnalysisPort analysis = UiPortsApkExtract.apkExtractInstallAnalysis();
        UiStorePort.Store prefs =
                UiPortsPrefs.uiStore().open(host.getPackageName() + "_preferences");
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        android.content.Context dialogContext = builder.getContext();
        EditText pwInput = new EditText(dialogContext);
        pwInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        pwInput.setHint(host.getString(R.string.enter_password));
        MaterialSwitch cbRemember = new MaterialSwitch(dialogContext);
        cbRemember.setText(host.getString(R.string.remember_password));
        cbRemember.setChecked(prefs.getBoolean("save_password", false));
        LinearLayout layout = new LinearLayout(dialogContext);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(48, 24, 48, 24);
        layout.addView(UiFields.wrap(pwInput, 0));
        layout.addView(cbRemember);
        boolean[] handled = {false};
        Runnable abandonOnce = () -> {
            if (!handled[0]) {
                handled[0] = true;
                onAbandoned.run();
            }
        };
        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(host.getString(R.string.enter_password))
                .setView(layout)
                .setPositiveButton(android.R.string.ok, null)
                .setNegativeButton(android.R.string.cancel, (d, w) -> abandonOnce.run())
                .setOnCancelListener(d -> abandonOnce.run()));
        APKExtractorChromeOps.applyDialogChrome(dialog);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String password = pwInput.getText() != null ? pwInput.getText().toString() : "";
            if (TextUtils.isEmpty(password)) {
                pwInput.setError(host.getString(R.string.no_password_entered));
                APKExtractorAppActionOps.feedback(host, host.getString(R.string.no_password_entered));
                return;
            }
            File keyFile = new File(base.keyPath);
            if (!keyFile.isFile()) {
                APKExtractorAppActionOps.feedback(host, host.getString(R.string.signing_key_file_missing, keyFile.getAbsolutePath()));
                abandonOnce.run();
                dialog.dismiss();
                return;
            }
            String verified = analysis.resolveVerifiedPassword(base.keyPath, password);
            if (verified == null) {
                pwInput.setError(host.getString(R.string.invalid_password));
                APKExtractorAppActionOps.feedback(host, host.getString(R.string.invalid_password));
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
            callback.onAuthenticated(copySigningConfig(base, verified));
        });
    }
}
