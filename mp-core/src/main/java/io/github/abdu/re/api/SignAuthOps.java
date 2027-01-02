package io.github.abdu.re.api;

// Extracted from SignWrapper: key authentication, password dialog, and biometric flows.

import android.content.SharedPreferences;
import android.os.Build;
import android.text.InputType;
import android.text.TextUtils;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.preference.PreferenceManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.io.IOException;
import java.util.Locale;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

import io.github.abdu.domain.re.SignToolsTexts;
import io.github.abdu.re.api.SignWrapper.SignKeyCallback;
import io.github.abdu.re.impl.ReAppBinds;
import io.github.abdu.util.hash.PasswordEncryptor;
import io.github.abdu.util.io.FileUtils;

final class SignAuthOps {

    /** Dialog texts; the composition root binds them via {@link SignWrapper#setTexts}. */
    private static volatile Supplier<SignToolsTexts> texts =
            () -> { throw new IllegalStateException("SignToolsTexts not bound"); };

    /** Binds the signing texts at the composition root. */
    static void setTexts(Supplier<SignToolsTexts> supplier) { texts = supplier; }

    private static void feedback(AppCompatActivity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        ReAppBinds.invoke("feedback", activity, message);
    }

    /** The saved password, or {@code null} when the stored blob can no longer be decrypted (AndroidKeyStore key invalidated). A stale blob is dropped so it is not retried (and, in prefill code, shown) on every operation. */
    private static String storedPassword(SharedPreferences prefs) {
        String stored = PasswordEncryptor.tryDecryptString(prefs.getString("keyPass", ""));
        if (stored == null) {
            prefs.edit().remove("keyPass").apply();
            return null;
        }
        return stored;
    }

    static void requireAuth(AppCompatActivity activity, SignKeyCallback callback) {
        requireAuth(activity, callback, () -> {});
    }

    static void requireAuth(AppCompatActivity activity, SignKeyCallback callback, Runnable onAbandoned) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity);
        String keyPath;
        try {
            keyPath = prefs.getString("keyPath", FileUtils.getDebugKeystore(activity).getPath());
        } catch (IOException e) {
            feedback(activity, String.format(texts.get().defaultKeyFailed(), String.valueOf(e.getMessage())));
            onAbandoned.run();
            return;
        }
        File keyFile = new File(keyPath);
        boolean v1 = prefs.getBoolean("v1", true);
        boolean v2 = prefs.getBoolean("v2", true);
        boolean v3 = prefs.getBoolean("v3", true);
        boolean v4 = prefs.getBoolean("v4", false);
        boolean zipalign = prefs.getBoolean("zipalign", true);
        String signedBy = prefs.getString("signedBy", SignWrapper.DEFAULT_SIGNED_BY);
        String keyAlias = prefs.getString("keyAlias", null);

        boolean isDebugKey = keyPath.toLowerCase(Locale.ROOT).endsWith("debug.keystore");
        if (!isDebugKey && !keyFile.isFile()) {
            feedback(activity, String.format(texts.get().keyFileMissing(), keyFile.getAbsolutePath()));
            onAbandoned.run();
            return;
        }
        if (isDebugKey) {
            callback.onAuthenticated(new SignWrapper(keyFile, "android", v1, v2, v3, v4, signedBy, zipalign, keyAlias));
        } else if (SignKeyOps.isPk8OrPemPath(keyPath) && !SignKeyOps.requiresPassword(keyFile)) {
            callback.onAuthenticated(new SignWrapper(keyFile, null, v1, v2, v3, v4, signedBy, zipalign, keyAlias));
        } else if (prefs.getBoolean("useBiometrics", false) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            String storedPass = storedPassword(prefs);
            String verified = storedPass == null ? null : SignKeyOps.resolveVerifiedPassword(keyFile, storedPass);
            if (verified != null) {
                authenticateWithBiometrics(activity, keyFile, verified, v1, v2, v3, v4, signedBy, zipalign, keyAlias, callback, onAbandoned);
                return;
            }
            requestPassword(activity, keyFile, v1, v2, v3, v4, signedBy, zipalign, keyAlias, callback, onAbandoned);
        } else {
            String storedPass = prefs.getBoolean("save_password", false) ? storedPassword(prefs) : "";
            String verified = storedPass == null ? null : SignKeyOps.resolveVerifiedPassword(keyFile, storedPass);
            if (verified != null) {
                callback.onAuthenticated(new SignWrapper(keyFile, verified, v1, v2, v3, v4, signedBy, zipalign, keyAlias));
                return;
            }
            requestPassword(activity, keyFile, v1, v2, v3, v4, signedBy, zipalign, keyAlias, callback, onAbandoned);
        }
    }

    private static void requestPassword(AppCompatActivity activity, File keyFile, boolean v1, boolean v2, boolean v3, boolean v4, String signedBy, boolean zipalign, String keyAlias, SignKeyCallback callback, Runnable onAbandoned) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity);
        MaterialAlertDialogBuilder builder =
                (MaterialAlertDialogBuilder) ReAppBinds.invoke("dialogBuilder", activity);
        android.content.Context dialogContext = builder.getContext();
        TextInputLayout pwBox = (TextInputLayout) ReAppBinds.invoke("outlinedText",
                dialogContext, texts.get().enterPassword(), null, false);
        EditText pwInput = pwBox.getEditText();
        pwInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        MaterialSwitch cbRemember = new MaterialSwitch(dialogContext);
        cbRemember.setText(texts.get().rememberPassword());
        cbRemember.setChecked(prefs.getBoolean("save_password", false));
        LinearLayout layout = new LinearLayout(dialogContext);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(48, 24, 48, 24);
        layout.addView(pwBox);
        layout.addView(cbRemember);
        boolean[] handled = {false};
        Runnable abandonOnce = () -> {
            if (!handled[0]) {
                handled[0] = true;
                onAbandoned.run();
            }
        };
        androidx.appcompat.app.AlertDialog dialog =
                (androidx.appcompat.app.AlertDialog) ReAppBinds.invoke("styledShow", builder
                .setTitle(texts.get().enterPassword())
                .setView(layout)
                .setPositiveButton(android.R.string.ok, null)
                .setNegativeButton(android.R.string.cancel, (d, w) -> abandonOnce.run())
                .setOnCancelListener(d -> abandonOnce.run()));
        // Keep-open OK: a wrong entry must let the user correct it here. The
        // stock listener dismissed the dialog and abandoned the whole
        // operation, so one typo (or a paste artifact) restarted everything.
        dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String password = pwInput.getText() != null ? pwInput.getText().toString() : "";
                    if (TextUtils.isEmpty(password)) {
                        pwInput.setError(texts.get().noPasswordEntered());
                        feedback(activity, texts.get().noPasswordEntered());
                        return;
                    }
                    if (!keyFile.isFile()) {
                        feedback(activity, String.format(texts.get().keyFileMissing(), keyFile.getAbsolutePath()));
                        abandonOnce.run();
                        dialog.dismiss();
                        return;
                    }
                    String verified = SignKeyOps.resolveVerifiedPassword(keyFile, password);
                    if (verified == null) {
                        pwInput.setError(texts.get().invalidPassword());
                        feedback(activity, texts.get().invalidPassword());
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
                feedback(activity, String.format(texts.get().authError(), errString));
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
                feedback(activity, texts.get().authFailed());
            }
        });
        BiometricPrompt.PromptInfo.Builder auth = new BiometricPrompt.PromptInfo.Builder()
                .setTitle(texts.get().authSign())
                .setSubtitle(texts.get().authSignMsg());
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            auth.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG | BiometricManager.Authenticators.DEVICE_CREDENTIAL);
        } else auth.setDeviceCredentialAllowed(true);
        biometricPrompt.authenticate(auth.build());
    }
}