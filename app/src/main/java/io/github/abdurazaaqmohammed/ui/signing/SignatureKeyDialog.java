package io.github.abdurazaaqmohammed.ui.signing;


import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.apk.SigningCredentialPolicy;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort;
import io.github.abdurazaaqmohammed.domain.settings.main.UiPrefsPort;
import io.github.abdurazaaqmohammed.re.api.ApkSigningApi;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;
import io.github.abdurazaaqmohammed.ui.common.SigningProfilesDialog;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.hash.PasswordEncryptor;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import java.util.concurrent.Future;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.util.security.Credential;
import io.github.abdurazaaqmohammed.util.security.SigningKeyStore;


import android.content.Context;
import android.content.DialogInterface;
import android.os.Build;
import android.os.Handler;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.TextView;


import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.reandroid.archive.ArchiveFile;
import com.reandroid.archive.InputSource;


import net.lingala.zip4j.ZipFile;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import mt.signature.generate.KeyStoreMakerDialog;

public class SignatureKeyDialog {

    // Password saves must stay in keystroke order: the shared io pool runs
    // tasks concurrently, so an earlier keystroke could finish last and
    // overwrite the final password with a prefix.
    // shortcut: needs single-thread FIFO order; upgrade when AppExecutors adds a serial executor.
    private static final ExecutorService PASSWORD_SAVE_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "password-save");
        t.setDaemon(true);
        return t;
    });

    private static void feedback(AppCompatActivity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private static void feedback(AppCompatActivity activity, @androidx.annotation.StringRes int resId) {
        feedback(activity, activity.getString(resId));
    }

    public static void show(AppCompatActivity activity) {
        show(activity, null, false);
    }
    public static void show(AppCompatActivity activity, File file, boolean isSplitApk) {
        File keysDir = uiPrefs().keysDir();
        AppSettingsPrefsPort prefs = ServiceLocator.get().appSettingsPrefs();
        String PREF_SIGNATURE_PATHS = "signature_key_paths";

        List<String> signaturePaths = new ArrayList<>(getSavedPaths(ServiceLocator.get().uiStore().open(activity.getPackageName() + "_preferences"), PREF_SIGNATURE_PATHS));
        Collections.sort(signaturePaths);
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        View view = BaseDialog.inflate(dialogContext, R.layout.dialog_signature_key);

        TextView signedBy = view.findViewById(R.id.signerInput);
        signedBy.setText(prefs.getString("signedBy", "Android Gradle 8.0.2"));

        TextView passwordEt = view.findViewById(R.id.et_password);
        CompoundButton cbSavePassword = view.findViewById(R.id.cb_save_password);
        boolean savePassword = prefs.getBoolean("save_password", false);
        cbSavePassword.setChecked(savePassword);
        final boolean[] userEditedPass = {false};
        passwordEt.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { userEditedPass[0] = true; }
            @Override public void afterTextChanged(Editable s) {}
        });

        AutoCompleteTextView actv = view.findViewById(R.id.actv_signature_key);
        MaterialButton btnPick = view.findViewById(R.id.btn_pick_file);
        MaterialButton btnResetKey = view.findViewById(R.id.btn_reset_key);

        CompoundButton view1 = view.findViewById(R.id.v1);
        CompoundButton view2 = view.findViewById(R.id.v2);
        CompoundButton view3 = view.findViewById(R.id.v3);
        CompoundButton view4 = view.findViewById(R.id.v4);
        view1.setChecked(prefs.getBoolean("v1", true));
        view2.setChecked(prefs.getBoolean("v2", true));
        view3.setChecked(prefs.getBoolean("v3", true));
        view4.setChecked(prefs.getBoolean("v4", false));

        View col1 = view.findViewById(R.id.col_v1);
        View col2 = view.findViewById(R.id.col_v2);
        View col3 = view.findViewById(R.id.col_v3);
        View col4 = view.findViewById(R.id.col_v4);
        if (col1 != null) col1.setOnClickListener(v -> view1.toggle());
        if (col2 != null) col2.setOnClickListener(v -> view2.toggle());
        if (col3 != null) col3.setOnClickListener(v -> view3.toggle());
        if (col4 != null) col4.setOnClickListener(v -> view4.toggle());

        CompoundButton cbZipalign = view.findViewById(R.id.cb_zipalign);
        cbZipalign.setChecked(prefs.getBoolean("zipalign", true));

        CompoundButton cbBiometric = view.findViewById(R.id.cb_biometric);
        boolean hasBiometrics = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P;
        cbBiometric.setVisibility(hasBiometrics ? View.VISIBLE : View.GONE);
        cbBiometric.setChecked(prefs.getBoolean("useBiometrics", false));

        View colSavePass = view.findViewById(R.id.col_remember_password);
        if (colSavePass != null) colSavePass.setOnClickListener(v -> cbSavePassword.toggle());

        View bioContainer = view.findViewById(R.id.biometric_container);
        View authDivider = view.findViewById(R.id.auth_divider);
        if (bioContainer != null) {
            bioContainer.setVisibility(hasBiometrics ? View.VISIBLE : View.GONE);
            bioContainer.setOnClickListener(v -> cbBiometric.toggle());
        }
        if (authDivider != null) {
            authDivider.setVisibility(hasBiometrics ? View.VISIBLE : View.GONE);
        }

        wireSigningProfiles(activity, view, actv, passwordEt, cbBiometric);

        ArrayAdapter<String> ddAdapter = new ArrayAdapter<>(activity, android.R.layout.simple_dropdown_item_1line, new ArrayList<>(signaturePaths));

        String savedKeyPath = prefs.getString("keyPath", null);
        if (!TextUtils.isEmpty(savedKeyPath)) {
            actv.setText(savedKeyPath, false);
        }
        actv.setAdapter(ddAdapter);

        final String[] pickedPath = new String[1];
        final String[] debugKeyPathHolder = new String[1];
        pickedPath[0] = !TextUtils.isEmpty(savedKeyPath) ? savedKeyPath : null;

        final boolean[] userPickedKey = {false};
        actv.setOnItemClickListener((p, v, pos, id) -> {
            userPickedKey[0] = true;
            String selected = actv.getText() != null ? actv.getText().toString() : null;
            updatePasswordUiForKeyAsync(activity, selected, actv, passwordEt, cbBiometric);
        });

        btnResetKey.setOnClickListener(v -> {
            userPickedKey[0] = true;
            userEditedPass[0] = true;
            prefs.remove("keyPath");
            prefs.remove("keyPass");
            prefs.remove("keyAlias");
            prefs.remove("useBiometrics");
            prefs.putBoolean("save_password", false);
            pickedPath[0] = debugKeyPathHolder[0];
            if (debugKeyPathHolder[0] != null) actv.setText(debugKeyPathHolder[0], false);
            else actv.setText("", false);
            passwordEt.setText("");
            AutoCompleteTextView aliasInput = view.findViewById(R.id.actv_key_alias);
            if (aliasInput != null) aliasInput.setText("", false);
            cbSavePassword.setChecked(false);
            cbBiometric.setChecked(false);
            purgeVaultPassphrases(activity);
            updatePasswordUiForKeyAsync(activity, pickedPath[0], actv, passwordEt, cbBiometric);
            feedback(activity, R.string.signature_key_reset);
        });

        loadSigningDetailsAsync(activity, keysDir, prefs, PREF_SIGNATURE_PATHS, savePassword,
                (loadedPaths, debugKeyPath, savedPass) -> {
                    debugKeyPathHolder[0] = debugKeyPath;
                    if (pickedPath[0] == null) pickedPath[0] = debugKeyPath;
                    signaturePaths.clear();
                    signaturePaths.addAll(loadedPaths);
                    ddAdapter.clear();
                    ddAdapter.addAll(loadedPaths);
                    ddAdapter.notifyDataSetChanged();
                    if (!userPickedKey[0] && !TextUtils.isEmpty(savedKeyPath) && loadedPaths.contains(savedKeyPath)) {
                        actv.setText(savedKeyPath, false);
                    }
                    if (!userEditedPass[0] && !TextUtils.isEmpty(savedPass)) {
                        passwordEt.setText(savedPass);
                    }
                    String activePath = actv.getText() != null ? actv.getText().toString() : pickedPath[0];
                    updatePasswordUiForKeyAsync(activity, activePath, actv, passwordEt, cbBiometric);
                });

        List<String> finalSignaturePaths = signaturePaths;
        btnPick.setOnClickListener(v -> {
            FilePickerDialog.Properties properties = new FilePickerDialog.Properties();
            properties.selection_mode = FilePickerDialog.SINGLE_MODE;
            properties.selection_type = FilePickerDialog.FILE_SELECT;
            properties.root = new File(keysDir.getPath());
            properties.offset = new File(keysDir.getPath());
            properties.preferenceKey = "signature";

            properties.extensions = new String[]{"jks", "bks", "keystore", "p12", "pfx", "pk8", "pem"};

            FilePickerDialog fpd = new FilePickerDialog(activity, properties);
            fpd.setDialogSelectionListener(files -> {
                if (files == null || files.length == 0 || files[0] == null) return;

                String path = files[0];
                pickedPath[0] = path;
                actv.setText(path, false);

                if (!finalSignaturePaths.contains(path)) {
                    finalSignaturePaths.add(path);
                    Collections.sort(finalSignaturePaths);

                    ddAdapter.clear();
                    ddAdapter.addAll(finalSignaturePaths);
                    ddAdapter.notifyDataSetChanged();
                }

                ServiceLocator.get().uiStore().open(activity.getPackageName() + "_preferences").edit()
                                .putStringSet(PREF_SIGNATURE_PATHS, new HashSet<>(finalSignaturePaths))
                                .putString("keyPath", path).apply();

                feedback(activity, R.string.signature_file_set);
                updatePasswordUiForKeyAsync(activity, path, actv, passwordEt, cbBiometric);
            });
            fpd.show();
        });

        // Full width: a plain addView() would let the content wrap, and the
        // dialog's first UNSPECIFIED-width measure pass then collapses weighted
        // rows to zero width (text renders one character per line in Russian).
        // The bounded scroll also keeps the form above the keyboard.
        builder.setTitle(R.string.signature_key)
                .setView(KeyboardUtil.boundedScroll(dialogContext, view, 1f))
                .setPositiveButton(android.R.string.ok, null)
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(R.string.new_key, null); // Note: Need to set it after otherwise the dialog auto close
        AlertDialog ad = DialogUtil.showStyled(builder);
        KeyboardUtil.resizeForIme(ad);
        ad.getButton(DialogInterface.BUTTON_NEUTRAL).setOnClickListener(v -> {
            KeyStoreMakerDialog ksmd = KeyStoreMakerDialog.newInstance();
            ksmd.setOnKeyGeneratedListener(new KeyStoreMakerDialog.OnKeyGeneratedListener() {
                @Override
                public void onKeyGenerated(KeyStoreMakerDialog.KeyParam keyParam) {
                    String path = null;
                    long newest = -1L;
                    String[] candidates = {
                            keyParam.generateBks ? keyParam.bksPath : null,
                            keyParam.generateJks ? keyParam.jksPath : null,
                            keyParam.generatePk8 ? keyParam.keyPath : null
                    };
                    for (String c : candidates) {
                        if (c == null) continue;
                        File f = new File(c);
                        if (f.exists() && f.lastModified() >= newest) {
                            newest = f.lastModified();
                            path = c;
                        }
                    }
                    if (path == null) return;
                    actv.setText(path);
                    prefs.putString("keyPath", path);
                    feedback(activity, activity.getString(R.string.sig_keys_generated, path));
                }

                @Override
                public void onError(String error) {
                    new ErrorUtil(activity).showError(new Throwable(error));
                }
            });
            ksmd.show(activity.getSupportFragmentManager(), "KeyStoreMakerDialog");
        });
        // Keep-open OK (§8.148): without this override the framework dismisses
        // the dialog on click before validation can reject the entry.
        ad.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (onSignatureOk(activity, prefs, actv, passwordEt, cbBiometric,
                    cbSavePassword, view1, view2, view3, view4, cbZipalign,
                    signedBy, pickedPath, file, isSplitApk)) {
                ad.dismiss();
            }
        });
    }

    /**
     * OK-button validation + signing dispatch for {@link #show} (§8.148).
     * Returns {@code true} when the dialog should dismiss (validation passed and
     * signing/biometric was launched, or prefs were saved); {@code false} keeps the
     * dialog open on a validation failure so the user can correct the entry.
     */
    private static boolean onSignatureOk(AppCompatActivity activity,
            AppSettingsPrefsPort prefs, AutoCompleteTextView actv, TextView passwordEt,
            CompoundButton cbBiometric, CompoundButton cbSavePassword,
            CompoundButton view1, CompoundButton view2, CompoundButton view3,
            CompoundButton view4, CompoundButton cbZipalign, TextView signedBy,
            String[] pickedPath, File file, boolean isSplitApk) {
        String selectedPath = actv.getText() != null ? actv.getText().toString() : null;
        String password = passwordEt.getText() != null ? passwordEt.getText().toString() : null;
        boolean biometricChecked = cbBiometric.isChecked();
        boolean wasUsingBiometrics = prefs.getBoolean("useBiometrics", false);
        boolean useBiometrics;

        if (TextUtils.isEmpty(selectedPath)) selectedPath = pickedPath[0];
        if (selectedPath != null) selectedPath = selectedPath.trim();

        if (TextUtils.isEmpty(selectedPath)) {
            feedback(activity, R.string.no_signature_selected);
            return false;
        }
        File selectedFile = new File(selectedPath);
        if (!selectedPath.toLowerCase(Locale.ROOT).endsWith("debug.keystore") && !selectedFile.isFile()) {
            feedback(activity, activity.getString(R.string.signing_key_file_missing, selectedFile.getAbsolutePath()));
            return false;
        }
        if (!selectedFile.exists()) {
            feedback(activity, R.string.invalid_file_path);
            return false;
        }
        boolean debugKeystore = selectedPath.toLowerCase(Locale.ROOT).endsWith("debug.keystore");
        String resolvedPassword = SigningCredentialPolicy.resolvePassword(password, debugKeystore);

        boolean savePass = cbSavePassword.isChecked();
        prefs.putBoolean("save_password", savePass);

        if (ReGatewayHolder.gateway().apkSigningApi().requiresPassword(selectedFile)) {
            if (!debugKeystore && !TextUtils.isEmpty(resolvedPassword)) {
                String verified = ReGatewayHolder.gateway().apkSigningApi().resolveVerifiedPassword(selectedFile, resolvedPassword);
                if (verified == null) {
                    feedback(activity, activity.getString(R.string.sig_invalid_password));
                    return false;
                }
                resolvedPassword = verified;
            }
            // Decisions live in SigningCredentialPolicy; this dialog only
            // applies the writes and stops on a policy error.
            SigningCredentialPolicy.Decision credential = SigningCredentialPolicy.decideCredential(
                    resolvedPassword, biometricChecked, savePass, wasUsingBiometrics);
            if (credential.encryptStoredPassword) {
                prefs.putString("keyPass", PasswordEncryptor.encryptString(resolvedPassword));
            } else if (credential.removeStoredPassword) {
                prefs.remove("keyPass");
            }
            if (credential.writeBiometricPref) {
                prefs.putBoolean("useBiometrics", credential.biometricPrefValue);
            }
            if (credential.error == SigningCredentialPolicy.Error.ENTER_PASSWORD_FIRST) {
                feedback(activity, activity.getString(R.string.sig_enter_password_first));
                return false;
            }
            if (credential.error == SigningCredentialPolicy.Error.NO_PASSWORD) {
                feedback(activity, activity.getString(R.string.sig_no_password));
                return false;
            }
            useBiometrics = credential.useBiometricsForSigning;
        } else {
            useBiometrics = false;
        }

        boolean v1 = view1.isChecked();
        boolean v2 = view2.isChecked();
        boolean v3 = view3.isChecked();
        boolean v4 = view4.isChecked();
        boolean zipalign = cbZipalign.isChecked();
        String signedByS = signedBy.getText().toString();
        prefs.putString("keyPath", selectedPath);
        prefs.putBoolean("v1", v1);
        prefs.putBoolean("v2", v2);
        prefs.putBoolean("v3", v3);
        prefs.putBoolean("v4", v4);
        prefs.putBoolean("zipalign", zipalign);
        prefs.putString("signedBy", signedByS);
        final String signPassword = resolvedPassword;

        if (file != null) {
            Runnable startSigningTask = () -> {
                String storedPass = PasswordEncryptor.tryDecryptString(prefs.getString("keyPass", ""));
                String signingPass = useBiometrics && !TextUtils.isEmpty(storedPass)
                        ? storedPass
                        : signPassword;
                ProgressManager pm = new ProgressManager(activity, false)
                        .setCancellable(true)
                        .setHideable(true)
                        .setProgress(0, 100)
                        .setOperation(activity.getString(R.string.signing_card))
                        .setFile(file.getName())
                        .show();
                Future<?> future = AppExecutors.io().submit(() -> {
                    File cacheDir = new File(activity.getCacheDir(), UUID.randomUUID().toString());
                    File signedSplitApk = null;
                    File singleSignedOut = null;
                    try {
                        pm.control().checkpoint();
                        ApkSigningApi.SigningKey signWrapper = ReGatewayHolder.gateway().apkSigningApi().createSigningKey(
                                new File(prefs.getString("keyPath", FileUtils.getDebugKeystore(activity).getPath())),
                                signingPass, v1, v2, v3, v4, signedByS, zipalign, prefs.getString("keyAlias", null));
                        signWrapper.setControl(pm.control());
                        String sigFileName = file.getName();
                        File file2 = new File(file.getParentFile(),
                                sigFileName.replaceFirst("(?i)\\.(xapk|aspk|apk[sm]|apk)$", "_signed.$1"));
                        if (isSplitApk) {
                            try (ArchiveFile archiveFile = new ArchiveFile(file)) {
                                List<InputSource> entries = new ArrayList<>();
                                for (InputSource s : archiveFile.getInputSources(archiveEntry -> archiveEntry.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".apk"))) {
                                    entries.add(s);
                                }
                                int totalSplits = Math.max(1, entries.size());
                                int doneSplits = 0;
                                for (InputSource inputSource : entries) {
                                    pm.control().checkpoint();
                                    pm.setText(activity.getString(R.string.signing_, inputSource.getAlias()));
                                    int splitStart = (doneSplits * 85) / totalSplits;
                                    int splitEnd = ((doneSplits + 1) * 85) / totalSplits;
                                    pm.setProgress(splitStart, 100);
                                    File inputApk = inputSource.toFile(cacheDir);
                                    try (InputStream is = inputSource.openStream()) {
                                        FileUtils.copyFile(is, inputApk);
                                    }
                                    signWrapper.signApk(inputApk,
                                            new File(cacheDir, inputSource.getName().replace(".apk", "_signed.apk")),
                                            pm, splitStart, splitEnd);
                                    doneSplits++;
                                    pm.setProgress(splitEnd, 100);
                                }
                            }
                            pm.control().checkpoint();
                            pm.setProgress(90, 100);
                            File[] cached = cacheDir.listFiles();
                            if (cached != null) {
                                for (File file1 : cached) {
                                    pm.control().checkpoint();
                                    if (file1.getName().endsWith("_signed.apk")) {
                                        File dest = new File(file1.getPath().replace("_signed.apk", ".apk"));
                                        if (dest.exists()) //noinspection ResultOfMethodCallIgnored
                                            dest.delete();
                                        //noinspection ResultOfMethodCallIgnored
                                        file1.renameTo(dest);
                                    } else {
                                        //noinspection ResultOfMethodCallIgnored
                                        file1.delete();
                                    }
                                }
                            }
                            signedSplitApk = FileUtils.getUnusedFile(file2);
                            File[] toZip = cacheDir.listFiles();
                            try (ZipFile zf = new ZipFile(signedSplitApk)) {
                                if (toZip != null && toZip.length > 0) {
                                    zf.addFiles(Arrays.asList(toZip));
                                }
                            }
                            pm.setProgress(100, 100);
                            pm.control().checkpoint();
                        } else {
                            singleSignedOut = FileUtils.getUnusedFile(file2);
                            signWrapper.signApk(file, singleSignedOut, pm);
                        }
                        AppExecutors.runOnUiIfAlive(activity, () -> {
                            feedback(activity, activity.getString(R.string.signed, sigFileName));
                            if (activity instanceof MainActivity) ((MainActivity) activity).reloadCurrentFolder();
                        });
                    } catch (OutOfMemoryError oom) {
                        if (signedSplitApk != null) //noinspection ResultOfMethodCallIgnored
                            signedSplitApk.delete();
                        if (singleSignedOut != null) //noinspection ResultOfMethodCallIgnored
                            singleSignedOut.delete();
                        System.gc();
                        AppExecutors.runOnUiIfAlive(activity, () ->
                                new ErrorUtil(activity).showError(new OutOfMemoryError(activity.getString(R.string.out_of_memory_operation))));
                    } catch (Exception e) {
                        if (signedSplitApk != null) //noinspection ResultOfMethodCallIgnored
                            signedSplitApk.delete();
                        if (singleSignedOut != null) //noinspection ResultOfMethodCallIgnored
                            singleSignedOut.delete();
                        if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                            AppExecutors.runOnUiIfAlive(activity, () ->
                                    feedback(activity, activity.getString(R.string.cancelled)));
                            return;
                        }
                        AppExecutors.runOnUiIfAlive(activity, () ->
                                new ErrorUtil(activity).showError(e));
                    } finally {
                        com.reandroid.apkeditor.Util.deleteDir(cacheDir);
                        pm.onFinished();
                        pm.dismiss();
                    }
                });
                pm.bindFuture(future);
            };

            if (useBiometrics && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                Executor executor = ContextCompat.getMainExecutor(activity);
                BiometricPrompt biometricPrompt = new BiometricPrompt(activity, executor, new BiometricPrompt.AuthenticationCallback() {
                    @Override
                    public void onAuthenticationError(int errorCode,
                                                      @NonNull CharSequence errString) {
                        super.onAuthenticationError(errorCode, errString);
                        feedback(activity, activity.getString(R.string.sig_auth_error, errString));
                    }

                    @Override
                    public void onAuthenticationSucceeded(
                            @NonNull BiometricPrompt.AuthenticationResult result) {
                        super.onAuthenticationSucceeded(result);
                        feedback(activity, activity.getString(R.string.sig_auth_ok));
                        startSigningTask.run();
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
            } else {
                startSigningTask.run();
            }
        }
        return true;
    }

    /**
     * Wires the signature fields embedded in a settings screen (see
     * view_signature_fields.xml, included by the Signing settings card) so
     * every change is persisted immediately — unlike {@link #show}, which
     * only saves on the dialog's OK button.
     */
    public static void bindLive(AppCompatActivity activity, View view) {
        AppSettingsPrefsPort prefs = ServiceLocator.get().appSettingsPrefs();

        CompoundButton view1 = view.findViewById(R.id.v1);
        CompoundButton view2 = view.findViewById(R.id.v2);
        CompoundButton view3 = view.findViewById(R.id.v3);
        CompoundButton view4 = view.findViewById(R.id.v4);
        view1.setChecked(prefs.getBoolean("v1", true));
        view2.setChecked(prefs.getBoolean("v2", true));
        view3.setChecked(prefs.getBoolean("v3", true));
        view4.setChecked(prefs.getBoolean("v4", false));
        view1.setOnCheckedChangeListener((b, c) -> prefs.putBoolean("v1", c));
        view2.setOnCheckedChangeListener((b, c) -> prefs.putBoolean("v2", c));
        view3.setOnCheckedChangeListener((b, c) -> prefs.putBoolean("v3", c));
        view4.setOnCheckedChangeListener((b, c) -> prefs.putBoolean("v4", c));

        View col1 = view.findViewById(R.id.col_v1);
        View col2 = view.findViewById(R.id.col_v2);
        View col3 = view.findViewById(R.id.col_v3);
        View col4 = view.findViewById(R.id.col_v4);
        if (col1 != null) col1.setOnClickListener(v -> view1.toggle());
        if (col2 != null) col2.setOnClickListener(v -> view2.toggle());
        if (col3 != null) col3.setOnClickListener(v -> view3.toggle());
        if (col4 != null) col4.setOnClickListener(v -> view4.toggle());

        CompoundButton cbZipalign = view.findViewById(R.id.cb_zipalign);
        cbZipalign.setChecked(prefs.getBoolean("zipalign", true));
        cbZipalign.setOnCheckedChangeListener((b, c) -> prefs.putBoolean("zipalign", c));

        TextView passwordEt = view.findViewById(R.id.et_password);
        CompoundButton cbSavePassword = view.findViewById(R.id.cb_save_password);
        boolean savePassword = prefs.getBoolean("save_password", false);
        cbSavePassword.setChecked(savePassword);
        final boolean[] userEditedPass = {false};
        cbSavePassword.setOnCheckedChangeListener((b, checked) -> {
            prefs.putBoolean("save_password", checked);
            String pass = passwordEt.getText() != null ? passwordEt.getText().toString() : "";
            if (SigningCredentialPolicy.shouldStoreLivePassword(checked, pass)) {
                final String p = pass;
                PASSWORD_SAVE_EXECUTOR.execute(() ->
                        prefs.putString("keyPass", PasswordEncryptor.encryptString(p)));
            } else prefs.remove("keyPass");
        });
        passwordEt.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { userEditedPass[0] = true; }
            @Override public void afterTextChanged(Editable s) {
                String pass = s == null ? "" : s.toString();
                if (SigningCredentialPolicy.shouldStoreLivePassword(prefs.getBoolean("save_password", false), pass)) {
                    final String p = pass;
                    PASSWORD_SAVE_EXECUTOR.execute(() ->
                            prefs.putString("keyPass", PasswordEncryptor.encryptString(p)));
                } else prefs.remove("keyPass");
            }
        });

        View colSavePass = view.findViewById(R.id.col_remember_password);
        if (colSavePass != null) colSavePass.setOnClickListener(v -> cbSavePassword.toggle());

        CompoundButton cbBiometric = view.findViewById(R.id.cb_biometric);
        boolean hasBiometrics = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P;
        cbBiometric.setVisibility(hasBiometrics ? View.VISIBLE : View.GONE);
        cbBiometric.setChecked(prefs.getBoolean("useBiometrics", false));
        cbBiometric.setOnCheckedChangeListener((b, c) -> prefs.putBoolean("useBiometrics", c));

        View bioContainer = view.findViewById(R.id.biometric_container);
        View authDivider = view.findViewById(R.id.auth_divider);
        if (bioContainer != null) {
            bioContainer.setVisibility(hasBiometrics ? View.VISIBLE : View.GONE);
            bioContainer.setOnClickListener(v -> cbBiometric.toggle());
        }
        if (authDivider != null) {
            authDivider.setVisibility(hasBiometrics ? View.VISIBLE : View.GONE);
        }

        File keysDir = uiPrefs().keysDir();
        String PREF_SIGNATURE_PATHS = "signature_key_paths";
        List<String> finalPaths = new ArrayList<>(getSavedPaths(ServiceLocator.get().uiStore().open(activity.getPackageName() + "_preferences"), PREF_SIGNATURE_PATHS));
        Collections.sort(finalPaths);

        AutoCompleteTextView actv = view.findViewById(R.id.actv_signature_key);
        ArrayAdapter<String> ddAdapter = new ArrayAdapter<>(activity, android.R.layout.simple_dropdown_item_1line, new ArrayList<>(finalPaths));
        String savedKeyPath = prefs.getString("keyPath", null);
        if (!TextUtils.isEmpty(savedKeyPath)) {
            actv.setText(savedKeyPath, false);
        }
        actv.setAdapter(ddAdapter);
        actv.setOnItemClickListener((p, v, position, id) -> {
            String path = finalPaths.get(position);
            prefs.putString("keyPath", path);
            updatePasswordUiForKeyAsync(activity, path, actv, passwordEt, cbBiometric);
        });

        loadSigningDetailsAsync(activity, keysDir, prefs, PREF_SIGNATURE_PATHS, savePassword,
                (loadedPaths, debugKeyPath, savedPass) -> {
                    finalPaths.clear();
                    finalPaths.addAll(loadedPaths);
                    ddAdapter.clear();
                    ddAdapter.addAll(loadedPaths);
                    ddAdapter.notifyDataSetChanged();
                    String curSaved = prefs.getString("keyPath", null);
                    if (!TextUtils.isEmpty(curSaved) && loadedPaths.contains(curSaved)) {
                        actv.setText(curSaved, false);
                    }
                    if (!userEditedPass[0] && !TextUtils.isEmpty(savedPass)) {
                        boolean prevEdited = userEditedPass[0];
                        passwordEt.setText(savedPass);
                        userEditedPass[0] = prevEdited;
                    }
                    String activePath = actv.getText() != null ? actv.getText().toString() : curSaved;
                    updatePasswordUiForKeyAsync(activity, activePath, actv, passwordEt, cbBiometric);
                });

        MaterialButton btnPick = view.findViewById(R.id.btn_pick_file);
        btnPick.setOnClickListener(v -> {
            FilePickerDialog.Properties properties = new FilePickerDialog.Properties();
            properties.selection_mode = FilePickerDialog.SINGLE_MODE;
            properties.selection_type = FilePickerDialog.FILE_SELECT;
            properties.root = new File(keysDir.getPath());
            properties.offset = new File(keysDir.getPath());
            properties.preferenceKey = "signature";
            properties.extensions = new String[]{"jks", "bks", "keystore", "p12", "pfx", "pk8", "pem"};

            FilePickerDialog fpd = new FilePickerDialog(activity, properties);
            fpd.setDialogSelectionListener(files -> {
                if (files == null || files.length == 0 || files[0] == null) return;
                String path = files[0];
                actv.setText(path, false);
                ServiceLocator.get().uiStore().open(activity.getPackageName() + "_preferences").edit()
                        .putStringSet(PREF_SIGNATURE_PATHS, new HashSet<>(finalPaths))
                        .putString("keyPath", path).apply();
                if (!finalPaths.contains(path)) {
                    finalPaths.add(path);
                    Collections.sort(finalPaths);
                    ddAdapter.clear();
                    ddAdapter.addAll(finalPaths);
                    ddAdapter.notifyDataSetChanged();
                }
                feedback(activity, R.string.signature_file_set);
                updatePasswordUiForKeyAsync(activity, path, actv, passwordEt, cbBiometric);
            });
            fpd.show();
        });

        view.findViewById(R.id.btn_reset_key).setOnClickListener(v -> {
            prefs.remove("keyPath");
            prefs.remove("keyPass");
            prefs.remove("keyAlias");
            prefs.remove("useBiometrics");
            prefs.putBoolean("save_password", false);
            actv.setText("", false);
            passwordEt.setText("");
            cbSavePassword.setChecked(false);
            cbBiometric.setChecked(false);
            purgeVaultPassphrases(activity);
            updatePasswordUiForKeyAsync(activity, "", actv, passwordEt, cbBiometric);
            feedback(activity, R.string.signature_key_reset);
        });

        TextView signedBy = view.findViewById(R.id.signerInput);
        signedBy.setText(prefs.getString("signedBy", "Android Gradle 8.0.2"));
        signedBy.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                prefs.putString("signedBy", s == null ? "" : s.toString());
            }
        });
    }

    private interface SigningDetailsCallback {
        void onLoaded(List<String> paths, String debugKeyPath, String savedPassword);
    }

    private static void loadSigningDetailsAsync(AppCompatActivity activity, File keysDir,
                                                AppSettingsPrefsPort prefs, String pathsPrefKey,
                                                boolean loadSavedPassword,
                                                SigningDetailsCallback callback) {
        final android.content.Context app = activity.getApplicationContext();
        AppExecutors.io().execute(() -> {
            List<String> paths = new ArrayList<>();
            paths.addAll(getKeystoreFiles(keysDir));
            paths.addAll(getSavedPaths(ServiceLocator.get().uiStore().open(activity.getPackageName() + "_preferences"), pathsPrefKey));
            String debugKeyPath = null;
            try {
                debugKeyPath = FileUtils.getDebugKeystore(app).getPath();
                if (!paths.contains(debugKeyPath)) paths.add(debugKeyPath);
            } catch (Exception ignored) {
            }
            paths = new ArrayList<>(dedupe(paths));
            Collections.sort(paths);
            String savedPass = "";
            if (loadSavedPassword) {
                try {
                    // Null means the stored blob no longer decrypts; never
                    // prefill the ciphertext as if it were the password.
                    String decrypted = PasswordEncryptor.tryDecryptString(prefs.getString("keyPass", ""));
                    savedPass = decrypted == null ? "" : decrypted;
                } catch (Exception ignored) {
                }
            }
            final List<String> finalPaths = paths;
            final String finalDebug = debugKeyPath;
            final String finalPass = savedPass;
            AppExecutors.runOnUiIfAlive(activity, () -> callback.onLoaded(finalPaths, finalDebug, finalPass));
        });
    }

    private static List<String> getKeystoreFiles(File dir) {
        List<String> out = new ArrayList<>();
        if (dir == null || !dir.exists() || !dir.isDirectory()) return out;

        File[] files = dir.listFiles();
        if (files == null) return out;

        List<String> exts = Arrays.asList("jks", "bks", "keystore", "p12", "pfx", "pk8", "pem");
        for (File f : files) {
            if (f == null || !f.isFile()) continue;
            String name = f.getName().toLowerCase();
            int dot = name.lastIndexOf('.');
            if (dot < 0) continue;
            String ext = name.substring(dot + 1);
            if (exts.contains(ext)) out.add(f.getAbsolutePath());
        }
        return out;
    }

    private static List<String> getSavedPaths(UiStorePort.Store store, String key) {
        Set<String> set = store.getStringSet(key, null);
        if (set == null) return new ArrayList<>();
        return new ArrayList<>(set);
    }

    private static Set<String> dedupe(List<String> list) {
        Set<String> s = new HashSet<>();
        if (list == null) return s;
        for (String x : list) if (x != null) s.add(x);
        return s;
    }

    /**
     * Wires the saved-profile picker and the keystore-alias picker into the
     * signing dialog. Profiles live in the encrypted credential vault; the
     * alias list is read from the chosen keystore on the IO executor and is
     * refreshed after the path or password settles.
     */
    private static void wireSigningProfiles(AppCompatActivity activity, View view,
                                            AutoCompleteTextView pathActv, TextView passwordEt,
                                            CompoundButton cbBiometric) {
        AutoCompleteTextView profileActv = view.findViewById(R.id.actv_signing_profile);
        AutoCompleteTextView aliasActv = view.findViewById(R.id.actv_key_alias);
        TextInputLayout aliasLayout = view.findViewById(R.id.til_key_alias);
        MaterialButton saveBtn = view.findViewById(R.id.btn_save_signing_profile);
        MaterialButton manageBtn = view.findViewById(R.id.btn_manage_signing_profiles);
        if (profileActv == null || aliasActv == null || aliasLayout == null
                || saveBtn == null || manageBtn == null) {
            return;
        }

        final AppSettingsPrefsPort prefs = ServiceLocator.get().appSettingsPrefs();
        String savedAlias = prefs.getString("keyAlias", "");
        if (!TextUtils.isEmpty(savedAlias)) aliasActv.setText(savedAlias, false);
        aliasActv.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                prefs.putString("keyAlias", s == null ? "" : s.toString().trim());
            }
        });

        final SigningKeyStore[] store = new SigningKeyStore[1];
        final List<Credential>[] profiles = new List[]{Collections.emptyList()};
        final ArrayAdapter<String> profileAdapter = new ArrayAdapter<>(activity,
                android.R.layout.simple_dropdown_item_1line, new ArrayList<>());
        profileActv.setAdapter(profileAdapter);

        final Handler handler = AppExecutors.mainHandler();
        final Runnable aliasProbe = () ->
                probeAliases(activity, pathActv, passwordEt, aliasActv, aliasLayout);
        TextWatcher aliasScheduler = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                handler.removeCallbacks(aliasProbe);
                handler.postDelayed(aliasProbe, 700);
            }
        };
        pathActv.addTextChangedListener(aliasScheduler);
        passwordEt.addTextChangedListener(aliasScheduler);

        AppExecutors.io().execute(() -> {
            try {
                SigningKeyStore opened = SigningKeyStore.open(activity);
                List<Credential> saved = opened.saved();
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    store[0] = opened;
                    applyProfileList(saved, profileAdapter, profiles, profileActv);
                });
            } catch (Exception ignored) {
                // Vault unavailable (no Keystore key, corrupt file): the dialog
                // still works with the plain key path and password fields.
            }
        });

        profileActv.setOnItemClickListener((parent, v, position, id) -> {
            String label = profileAdapter.getItem(position);
            if (label == null) return;
            for (Credential entry : profiles[0]) {
                if (label.equals(entry.label)) {
                    applyProfile(activity, entry, pathActv, passwordEt, aliasActv, cbBiometric);
                    return;
                }
            }
        });

        manageBtn.setOnClickListener(v -> AppExecutors.io().execute(() -> {
            try {
                SigningKeyStore opened = store[0] != null ? store[0] : SigningKeyStore.open(activity);
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    store[0] = opened;
                    SigningProfilesDialog.show(activity, opened, profile -> {
                        applyProfile(activity, profile, pathActv, passwordEt, aliasActv, cbBiometric);
                        profileActv.setText(profile.label, false);
                    }, () -> refreshProfilesAsync(activity, opened, profileAdapter, profiles, profileActv));
                });
            } catch (Exception e) {
                String message = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(activity, () -> MpFeedback.show(activity,
                        activity.getString(R.string.signing_profiles_unavailable, message), null));
            }
        }));

        saveBtn.setOnClickListener(v -> {
            String path = text(pathActv).trim();
            File keyFile = new File(path);
            if (path.isEmpty() || !keyFile.isFile()) {
                MpFeedback.show(activity,
                        activity.getString(R.string.signing_profile_key_missing), null);
                return;
            }
            String usedAlias = text(aliasActv).trim();
            String passphrase = text(passwordEt);
            MaterialAlertDialogBuilder promptBuilder = BaseDialog.builder(activity);
            Context promptContext = promptBuilder.getContext();
            TextInputLayout nameField = MpFields.outlinedText(promptContext,
                    promptContext.getString(R.string.signing_profile_name), null, false);
            TextInputEditText nameInput = (TextInputEditText) nameField.getEditText();
            nameInput.setText(keyFile.getName() + (usedAlias.isEmpty() ? "" : " (" + usedAlias + ")"));
            int padH = Math.round(20 * promptContext.getResources().getDisplayMetrics().density);
            LinearLayout container = new LinearLayout(promptContext);
            container.setOrientation(LinearLayout.VERTICAL);
            container.setPaddingRelative(padH, padH / 2, padH, 0);
            container.addView(nameField, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            DialogUtil.showStyled(promptBuilder
                    .setTitle(R.string.signing_profile_name)
                    .setView(container)
                    .setPositiveButton(android.R.string.ok, (d, w) -> {
                        String label = nameInput.getText() == null
                                ? "" : nameInput.getText().toString().trim();
                        AppExecutors.io().execute(() -> {
                            try {
                                SigningKeyStore opened = store[0] != null ? store[0] : SigningKeyStore.open(activity);
                                Credential saved = opened.save(label, path, usedAlias, passphrase);
                                List<Credential> list = opened.saved();
                                AppExecutors.runOnUiIfAlive(activity, () -> {
                                    store[0] = opened;
                                    applyProfileList(list, profileAdapter, profiles, profileActv);
                                    profileActv.setText(saved.label, false);
                                    MpFeedback.show(activity,
                                            activity.getString(R.string.signing_profile_saved), null);
                                });
                            } catch (Exception e) {
                                String message = Exceptions.briefMessage(e);
                                AppExecutors.runOnUiIfAlive(activity, () -> MpFeedback.show(activity,
                                        activity.getString(R.string.signing_profile_save_failed, message), null));
                            }
                        });
                    })
                    .setNegativeButton(android.R.string.cancel, null));
        });

        handler.postDelayed(aliasProbe, 300);
    }

    private static void applyProfile(AppCompatActivity activity, Credential profile,
                                     AutoCompleteTextView pathActv, TextView passwordEt,
                                     AutoCompleteTextView aliasActv, CompoundButton cbBiometric) {
        String path = SigningKeyStore.keyPathOf(profile);
        pathActv.setText(path, false);
        passwordEt.setText(SigningKeyStore.passphraseOf(profile));
        aliasActv.setText(SigningKeyStore.aliasOf(profile), false);
        updatePasswordUiForKeyAsync(activity, path, pathActv, passwordEt, cbBiometric);
    }

    /**
     * Replaces the dropdown contents and clears the selected label when that
     * profile no longer exists (deleted from the manager).
     */
    private static void applyProfileList(List<Credential> saved,
                                         ArrayAdapter<String> profileAdapter,
                                         List<Credential>[] profiles,
                                         AutoCompleteTextView profileActv) {
        String current = text(profileActv).trim();
        boolean stillExists = false;
        profiles[0] = saved;
        profileAdapter.clear();
        for (Credential entry : saved) {
            profileAdapter.add(entry.label);
            if (entry.label.equals(current)) stillExists = true;
        }
        profileAdapter.notifyDataSetChanged();
        if (!current.isEmpty() && !stillExists) profileActv.setText("", false);
    }

    /** Re-reads profiles off the UI thread, e.g. after the manager closes. */
    private static void refreshProfilesAsync(AppCompatActivity activity, SigningKeyStore opened,
                                             ArrayAdapter<String> profileAdapter,
                                             List<Credential>[] profiles,
                                             AutoCompleteTextView profileActv) {
        AppExecutors.io().execute(() -> {
            try {
                List<Credential> saved = opened.saved();
                AppExecutors.runOnUiIfAlive(activity,
                        () -> applyProfileList(saved, profileAdapter, profiles, profileActv));
            } catch (Exception ignored) {
            }
        });
    }

    /**
     * Drops every vault-held signing passphrase (profiles themselves stay).
     * Runs off the UI thread; vault failures are swallowed because Reset must
     * still complete its preference cleanup (§8.71).
     */
    private static void purgeVaultPassphrases(AppCompatActivity activity) {
        AppExecutors.io().execute(() -> {
            try {
                SigningKeyStore.open(activity).purgePassphrases();
            } catch (Exception ignored) {
            }
        });
    }

    /** Reads key entries from the chosen keystore and fills the alias dropdown. */
    private static void probeAliases(AppCompatActivity activity, AutoCompleteTextView pathActv,
                                     TextView passwordEt, AutoCompleteTextView aliasActv,
                                     TextInputLayout aliasLayout) {
        String path = text(pathActv).trim();
        File keyFile = new File(path);
        boolean debugKey = path.toLowerCase(Locale.ROOT).endsWith("debug.keystore");
        if (path.isEmpty() || !keyFile.isFile() || !ReGatewayHolder.gateway().apkSigningApi().isKeystore(keyFile)) {
            aliasLayout.setHelperText(null);
            aliasActv.setAdapter(null);
            return;
        }
        String passphrase = text(passwordEt);
        if (passphrase.isEmpty() && !debugKey) return;
        String effective = passphrase.isEmpty() ? "android" : passphrase;

        AppExecutors.io().execute(() -> {
            List<String> aliases = null;
            String error = null;
            try {
                aliases = ReGatewayHolder.gateway().apkSigningApi().listKeyAliases(keyFile, effective);
            } catch (Exception e) {
                error = Exceptions.briefMessage(e);
            }
            final List<String> found = aliases;
            final String failure = error;
            AppExecutors.runOnUiIfAlive(activity, () -> {
                // Drop stale results: path or password changed while loading.
                if (!text(pathActv).trim().equals(path) || !text(passwordEt).equals(passphrase)) return;
                if (found == null) {
                    aliasLayout.setHelperText(activity.getString(R.string.key_alias_unreadable, failure));
                    return;
                }
                List<String> names = new ArrayList<>(found);
                aliasActv.setAdapter(new ArrayAdapter<>(activity,
                        android.R.layout.simple_dropdown_item_1line, names));
                // A saved alias the probed keystore no longer contains is stale:
                // clear the field and the global pref instead of letting the
                // next signing run fail on an alias that does not exist (§8.71).
                String currentAlias = text(aliasActv).trim();
                if (!currentAlias.isEmpty() && !names.contains(currentAlias)) {
                    aliasActv.setText("", false);
                    ServiceLocator.get().appSettingsPrefs().remove("keyAlias");
                }
                if (text(aliasActv).trim().isEmpty() && found.size() == 1) {
                    aliasActv.setText(found.get(0), false);
                }
                aliasLayout.setHelperText(found.isEmpty()
                        ? activity.getString(R.string.key_alias_empty) : null);
            });
        });
    }

    private static String text(TextView view) {
        return view == null || view.getText() == null ? "" : view.getText().toString();
    }

    private static void updatePasswordUiForKeyAsync(AppCompatActivity activity,
                                                    String keyPath,
                                                    AutoCompleteTextView actv,
                                                    TextView passwordEt,
                                                    CompoundButton cbBiometric) {
        if (TextUtils.isEmpty(keyPath)) {
            passwordEt.setEnabled(true);
            cbBiometric.setEnabled(true);
            return;
        }
        final String targetPath = keyPath;
        AppExecutors.io().execute(() -> {
            boolean usePass = ReGatewayHolder.gateway().apkSigningApi().requiresPassword(new File(targetPath));
            AppExecutors.runOnUiIfAlive(activity, () -> {
                CharSequence current = actv.getText();
                if (current != null && !TextUtils.isEmpty(current) && !TextUtils.equals(current.toString(), targetPath)) {
                    return;
                }
                cbBiometric.setEnabled(usePass);
                passwordEt.setEnabled(usePass);
            });
        });
    }

    private static boolean verifyKeystorePassword(File keyFile, String password) {
        return ReGatewayHolder.gateway().apkSigningApi().verifyKeyPassword(keyFile, password);
    }

    private static UiPrefsPort uiPrefs() {
        return ServiceLocator.get().uiPrefs();
    }
}
