package io.github.abdurazaaqmohammed.ui.apk;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.feature.apk.MergeUtil;
import io.github.abdurazaaqmohammed.domain.apk.extract.ApkInstallAnalysisPort;
import io.github.abdurazaaqmohammed.domain.apk.extract.ApkSigningConfig;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.signing.SignatureKeyDialog;
import io.github.abdurazaaqmohammed.util.hash.PasswordEncryptor;
import io.github.abdurazaaqmohammed.utils.LegacyUtils;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;

import android.os.Build;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputLayout;

import net.lingala.zip4j.model.enums.CompressionLevel;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Same-package helper that hosts the settings dialog and the signing-auth
 * dialogs moved out of {@link APKExtractorActivity} to shrink that file.
 * Method bodies are verbatim copies; the activity instance arrives as
 * {@code host}.
 */
final class ApkExtractSettingsDialogHelper {

    private ApkExtractSettingsDialogHelper() {}

    static void showSettingsDialog(final APKExtractorActivity host) {
        MaterialAlertDialogBuilder settingsBuilder = BaseDialog.builder(host);
        android.content.Context settingsDialogContext = settingsBuilder.getContext();
        ScrollView settingsMenu = (ScrollView) LayoutInflater.from(settingsDialogContext).inflate(R.layout.extractor_settings, null);

        CompoundButton signToggle = settingsMenu.findViewById(R.id.signToggle);
        signToggle.setChecked(host.signApk);
        signToggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked) {
                host.styleAlertDialog(BaseDialog.builder(host)
                        .setTitle(host.rss.getString(R.string.warning))
                        .setMessage(host.rss.getString(R.string.warn_sign))
                        .setNegativeButton(host.rss.getString(android.R.string.cancel), (dialog, which) -> {
                            signToggle.setChecked(host.signApk = false);
                            dialog.dismiss();
                        })
                        .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                            host.signApk = true;
                            dialog.dismiss();
                        })
                        .create());
            }
        });

        UiStorePort.Store defaultSettings =
                ServiceLocator.get().uiStore().open(host.getPackageName() + "_preferences");
        CheckBox autosignBox = settingsMenu.findViewById(R.id.autosign);
        autosignBox.setChecked(defaultSettings.getBoolean("autosign", true));
        autosignBox.setOnCheckedChangeListener((buttonView, isChecked) -> defaultSettings.edit().putBoolean("autosign", isChecked).apply());
        settingsMenu.findViewById(R.id.sign_settings).setOnClickListener(v1 -> SignatureKeyDialog.show(host));

        CompoundButton antisplitToggle = settingsMenu.findViewById(R.id.antisplitToggle);
        if (LegacyUtils.aboveSdk20) {
            antisplitToggle.setChecked(host.antisplit);
            antisplitToggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
                host.antisplit = isChecked;
                signToggle.setVisibility(isChecked ? View.VISIBLE : View.GONE);
            });
        } else {
            host.antisplit = false;
            antisplitToggle.setVisibility(View.GONE);
        }

        CompoundButton pkgNameToggle = settingsMenu.findViewById(R.id.pkgNameToggle);
        pkgNameToggle.setChecked(host.saveWithPkgName);
        pkgNameToggle.setOnCheckedChangeListener((buttonView, isChecked) -> host.saveWithPkgName = isChecked);

        try {
            AutoCompleteTextView dateFormatTv = settingsMenu.findViewById(R.id.dateFormatTv);
            TextView dateFormatPreview = settingsMenu.findViewById(R.id.dateFormatPreview);
            if (dateFormatTv != null) {
                List<String> presets = new ArrayList<>(Arrays.asList("default", "locale", "yyyy-MM-dd HH:mm:ss", "dd/MM/yyyy HH:mm", "MM/dd/yyyy hh:mm a", "yyyy-MM-dd", "dd MMM yyyy HH:mm", "HH:mm dd-MM-yyyy"));
                if (host.dateFormat != null && !presets.contains(host.dateFormat)) presets.add(host.dateFormat);
                dateFormatTv.setText(host.dateFormat == null ? "default" : host.dateFormat, false);
                dateFormatTv.setAdapter(new ArrayAdapter<>(host, android.R.layout.simple_dropdown_item_1line, presets));
                Runnable updatePreview = () -> {
                    if (dateFormatPreview != null) {
                        String cur = dateFormatTv.getText() == null ? "default" : dateFormatTv.getText().toString().trim();
                        if (cur.isEmpty()) cur = "default";
                        dateFormatPreview.setText(APKExtractorActivity.formatDate(System.currentTimeMillis(), cur));
                    }
                };
                updatePreview.run();
                dateFormatTv.setOnItemClickListener((p, v2, pos, id) -> {
                    host.dateFormat = presets.get(pos);
                    updatePreview.run();
                    host.refreshDateStrings();
                    host.reloadListView();
                });
                dateFormatTv.addTextChangedListener(new TextWatcher() {
                    @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                    @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
                    @Override public void afterTextChanged(Editable s) {
                        String cur = s.toString().trim();
                        if (cur.isEmpty()) cur = "default";
                        host.dateFormat = cur;
                        if (dateFormatPreview != null) dateFormatPreview.setText(APKExtractorActivity.formatDate(System.currentTimeMillis(), cur));
                        host.refreshDateStrings();
                        host.reloadListView();
                    }
                });
            }
        } catch (Exception ignored) { }



        try {
            AutoCompleteTextView compressTv = settingsMenu.findViewById(R.id.compressLevelTv);
            if (compressTv != null) {
                List<String> levels = new ArrayList<>();
                for (CompressionLevel cl : CompressionLevel.values()) levels.add(cl.name());
                UiStorePort.Store defSettings =
                        ServiceLocator.get().uiStore().open(host.getPackageName() + "_preferences");
                compressTv.setText(defSettings.getString(MergeUtil.APK_COMPRESS_LEVEL_KEY, CompressionLevel.NORMAL.name()), false);
                compressTv.setAdapter(new ArrayAdapter<>(host, android.R.layout.simple_dropdown_item_1line, levels));
                compressTv.setOnItemClickListener((p, v2, pos, id) ->
                        defSettings.edit().putString(MergeUtil.APK_COMPRESS_LEVEL_KEY, levels.get(pos)).apply());
            }
        } catch (Exception ignored) { }

        TextView title = new TextView(settingsDialogContext);
        AppFont.applyTo(title);
        title.setText(host.rss.getString(R.string.settings));
        title.setTextSize(25);
        AlertDialog settingsDialog = settingsBuilder
                .setCustomTitle(title)
                .setView(settingsMenu)
                .setPositiveButton(host.rss.getString(R.string.close), (dialog, which) -> dialog.dismiss())
                .create();
        KeyboardUtil.resizeForIme(settingsDialog);
        host.styleAlertDialog(settingsDialog);
    }

    static void requireSigningAuth(final APKExtractorActivity host,
                                   APKExtractorActivity.SigningConfigCallback callback, Runnable onAbandoned) {
        ApkInstallAnalysisPort analysis = ServiceLocator.get().apkExtractInstallAnalysis();
        UiStorePort.Store prefs =
                ServiceLocator.get().uiStore().open(host.getPackageName() + "_preferences");
        ApkSigningConfig base = analysis.loadSavedSigningConfig();
        String keyPath = base.keyPath;
        if (keyPath == null || keyPath.isEmpty()) {
            onAbandoned.run();
            return;
        }
        File keyFile = new File(keyPath);
        boolean isDebugKey = keyPath.toLowerCase(Locale.ROOT).endsWith("debug.keystore");
        if (!isDebugKey && !keyFile.isFile()) {
            host.feedback(host.getString(R.string.signing_key_file_missing, keyFile.getAbsolutePath()));
            onAbandoned.run();
            return;
        }
        if (!analysis.requiresPassword(keyPath)) {
            String password = isDebugKey ? "android" : base.password;
            callback.onAuthenticated(APKExtractorActivity.copySigningConfig(base, password));
            return;
        }
        if (prefs.getBoolean("useBiometrics", false) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            String storedPass = APKExtractorActivity.storedPassword(prefs);
            String verified = storedPass == null ? null
                    : analysis.resolveVerifiedPassword(keyPath, storedPass);
            if (verified != null) {
                authenticateWithBiometrics(host, base, verified, callback, onAbandoned);
                return;
            }
            requestSigningPassword(host, base, callback, onAbandoned);
            return;
        }
        String storedPass = prefs.getBoolean("save_password", false) ? APKExtractorActivity.storedPassword(prefs) : "";
        String verified = storedPass == null ? null
                : analysis.resolveVerifiedPassword(keyPath, storedPass);
        if (verified != null) {
            callback.onAuthenticated(APKExtractorActivity.copySigningConfig(base, verified));
            return;
        }
        requestSigningPassword(host, base, callback, onAbandoned);
    }

    static void authenticateWithBiometrics(final APKExtractorActivity host, ApkSigningConfig base,
                                           String verifiedPass,
                                           APKExtractorActivity.SigningConfigCallback callback,
                                           Runnable onAbandoned) {
        BiometricPrompt biometricPrompt = new BiometricPrompt(host, ContextCompat.getMainExecutor(host),
                new BiometricPrompt.AuthenticationCallback() {
                    @Override
                    public void onAuthenticationError(int errorCode, @NonNull CharSequence errString) {
                        super.onAuthenticationError(errorCode, errString);
                        host.feedback(host.getString(R.string.sig_auth_error, errString));
                        onAbandoned.run();
                    }

                    @Override
                    public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result) {
                        super.onAuthenticationSucceeded(result);
                        callback.onAuthenticated(APKExtractorActivity.copySigningConfig(base, verifiedPass));
                    }

                    @Override
                    public void onAuthenticationFailed() {
                        super.onAuthenticationFailed();
                        host.feedback(host.getString(R.string.sig_auth_failed));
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

    static void requestSigningPassword(final APKExtractorActivity host, ApkSigningConfig base,
                                       APKExtractorActivity.SigningConfigCallback callback,
                                       Runnable onAbandoned) {
        ApkInstallAnalysisPort analysis = ServiceLocator.get().apkExtractInstallAnalysis();
        UiStorePort.Store prefs =
                ServiceLocator.get().uiStore().open(host.getPackageName() + "_preferences");
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        android.content.Context dialogContext = builder.getContext();
        TextInputLayout pwBox = MpFields.outlinedText(dialogContext, host.getString(R.string.enter_password), null, false);
        EditText pwInput = pwBox.getEditText();
        pwInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        MaterialSwitch cbRemember = new MaterialSwitch(dialogContext);
        cbRemember.setText(host.getString(R.string.remember_password));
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
        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(host.getString(R.string.enter_password))
                .setView(layout)
                .setPositiveButton(android.R.string.ok, null)
                .setNegativeButton(android.R.string.cancel, (d, w) -> abandonOnce.run())
                .setOnCancelListener(d -> abandonOnce.run()));
        APKExtractorActivity.applyDialogChrome(dialog);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String password = pwInput.getText() != null ? pwInput.getText().toString() : "";
            if (TextUtils.isEmpty(password)) {
                pwInput.setError(host.getString(R.string.no_password_entered));
                host.feedback(host.getString(R.string.no_password_entered));
                return;
            }
            File keyFile = new File(base.keyPath);
            if (!keyFile.isFile()) {
                host.feedback(host.getString(R.string.signing_key_file_missing, keyFile.getAbsolutePath()));
                abandonOnce.run();
                dialog.dismiss();
                return;
            }
            String verified = analysis.resolveVerifiedPassword(base.keyPath, password);
            if (verified == null) {
                pwInput.setError(host.getString(R.string.invalid_password));
                host.feedback(host.getString(R.string.invalid_password));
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
            callback.onAuthenticated(APKExtractorActivity.copySigningConfig(base, verified));
        });
    }
}
