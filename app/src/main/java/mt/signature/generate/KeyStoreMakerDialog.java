/*
 * JKS-SignKey-Generator , Android jks key generator with optional certificate details
 * Copyright 2024, developer-krushna
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are
 * met:
 *
 *     * Redistributions of source code must retain the above copyright
 * notice, this list of conditions and the following disclaimer.
 *     * Redistributions in binary form must reproduce the above
 * copyright notice, this list of conditions and the following disclaimer
 * in the documentation and/or other materials provided with the
 * distribution.
 *     * Neither the name of developer-krushna nor the names of its
 * contributors may be used to endorse or promote products derived from
 * this software without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS
 * "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT
 * LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR
 * A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT
 * OWNER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL,
 * SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT
 * LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE,
 * DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY
 * THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
 * OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 *
 *     Please contact Krushna by email mt.modder.hub@gmail.com if you need
 *     additional information or have any questions
 */

package mt.signature.generate;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.preference.PreferenceManager;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import androidx.appcompat.app.AlertDialog;

import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;

import java.io.File;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.hash.PasswordEncryptor;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

public class KeyStoreMakerDialog extends DialogFragment {

    private static final String PREF_NAME = "KeyStore";

    private SharedPreferences s;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    // Views
    private LinearLayout linear1;
    private LinearLayout linear12;
    private LinearLayout fab;
    private ScrollView vscroll3;
    private LinearLayout linear2;
    private LinearLayout linear13;
    private TextInputLayout textinputlayout1;
    private TextInputLayout textinput_keyName;
    private TextInputLayout textinput2;
    private TextInputLayout textinput3;
    private TextInputLayout textinput4;
    private TextInputLayout textinput5;
    private TextInputLayout textinput6;
    private CompoundButton moreOption;
    private LinearLayout linear_more;
    private TextView copyright;
    private CheckBox generatePairKeys;
    private CheckBox generateJKS;
    private CheckBox generateBKS;
    private EditText directory;
    private EditText key_name;
    private EditText storePass;
    private EditText keyPass;
    private EditText keySize;
    private EditText date;
    private EditText commonName;
    private TextInputLayout textinput7;
    private TextInputLayout textinput8;
    private TextInputLayout textinput9;
    private TextInputLayout textinput10;
    private TextInputLayout textinput11;
    private EditText organizationUnit;
    private EditText organizationName;
    private EditText localityName;
    private EditText stateName;
    private EditText country;
    private ImageView fab_icon;
    private TextView fab_text;
    private ProgressManager progress;

    private OnKeyGeneratedListener listener;

    public interface OnKeyGeneratedListener {
        void onKeyGenerated(KeyParam keyParam);
        void onError(String error);
    }

    public static KeyStoreMakerDialog newInstance() {
        return new KeyStoreMakerDialog();
    }

    public void setOnKeyGeneratedListener(OnKeyGeneratedListener listener) {
        this.listener = listener;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(requireContext());
        View view = BaseDialog.inflate(builder.getContext(), R.layout.key_store_maker);
        initializeViews(view);
        initializeLogic();

        builder.setView(view);
        builder.setPositiveButton(getString(R.string.keystore_generate_key), (dialog, which) -> {
            generateKeys();
            CompoundButton biometrics = view.findViewById(R.id.cb_save_password);
            boolean useBiometrics = biometrics.isChecked();
            s.edit().putBoolean("useBiometrics", useBiometrics).apply();
            if(useBiometrics) s.edit().putString("keyPass", PasswordEncryptor.encryptString(keyPass.getText().toString())).apply();
        });

        AlertDialog dialog = builder.create();
        KeyboardUtil.resizeForIme(dialog);
        dialog.setOnShowListener(d -> DialogUtil.keepButtonsHorizontal(dialog));
        return dialog;
    }

    private void initializeViews(View view) {
        linear1 = view.findViewById(R.id.linear1);
        view.findViewById(R.id.cb_save_password).setVisibility(Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? View.VISIBLE : View.GONE);
       // linear12 = view.findViewById(R.id.linear12);
       // fab = view.findViewById(R.id.fab);
      //  vscroll3 = view.findViewById(R.id.vscroll3);
        linear2 = view.findViewById(R.id.linear2);
        linear13 = view.findViewById(R.id.linear13);
        textinputlayout1 = view.findViewById(R.id.textinputlayout1);
        textinput_keyName = view.findViewById(R.id.textinput_keyName);
        textinput2 = view.findViewById(R.id.textinput2);
        textinput3 = view.findViewById(R.id.textinput3);
        textinput4 = view.findViewById(R.id.textinput4);
        textinput5 = view.findViewById(R.id.textinput5);
        textinput6 = view.findViewById(R.id.textinput6);
        moreOption = view.findViewById(R.id.switch1);
        linear_more = view.findViewById(R.id.linear_more);
        copyright = view.findViewById(R.id.copyright);
        copyright.setOnClickListener(v -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/developer-krushna/JKS-SignKey-Generator"))));
        generatePairKeys = view.findViewById(R.id.checkbox1);
        generateJKS = view.findViewById(R.id.checkbox2);
        generateBKS = view.findViewById(R.id.checkbox3);

        ChipGroup rsaGroup = new ChipGroup(requireContext());
        rsaGroup.setSingleSelection(true);
        float chipMinHeight = 48 * requireContext().getResources().getDisplayMetrics().density;
        Chip rsa2048 = new Chip(requireContext());
        rsa2048.setText(R.string.keystore_rsa_2048);
        rsa2048.setCheckable(true);
        rsa2048.setChipMinHeight(chipMinHeight);
        rsa2048.setOnClickListener(v -> keySize.setText("2048"));
        Chip rsa4096 = new Chip(requireContext());
        rsa4096.setText(R.string.keystore_rsa_4096);
        rsa4096.setCheckable(true);
        rsa4096.setChipMinHeight(chipMinHeight);
        rsa4096.setOnClickListener(v -> keySize.setText("4096"));
        rsaGroup.addView(rsa2048);
        rsaGroup.addView(rsa4096);
        if (textinput4 != null && textinput4.getParent() instanceof ViewGroup vg4) {
            int idx4 = vg4.indexOfChild(textinput4);
            float density = requireContext().getResources().getDisplayMetrics().density;
            int marginH = Math.round(20 * density);
            int marginB = Math.round(4 * density);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginStart(marginH);
            lp.setMarginEnd(marginH);
            lp.bottomMargin = marginB;
            vg4.addView(rsaGroup, idx4 + 1, lp);
        }
        directory = view.findViewById(R.id.directory);
        key_name = view.findViewById(R.id.key_name);
        storePass = view.findViewById(R.id.storePass);
        keyPass = view.findViewById(R.id.keyPass);
        keySize = view.findViewById(R.id.keySize);
        date = view.findViewById(R.id.date);
        commonName = view.findViewById(R.id.commonName);
        textinput7 = view.findViewById(R.id.textinput7);
        textinput8 = view.findViewById(R.id.textinput8);
        textinput9 = view.findViewById(R.id.textinput9);
        textinput10 = view.findViewById(R.id.textinput10);
        textinput11 = view.findViewById(R.id.textinput11);
        organizationUnit = view.findViewById(R.id.organizationUnit);
        organizationName = view.findViewById(R.id.organizationName);
        localityName = view.findViewById(R.id.localityName);
        stateName = view.findViewById(R.id.stateName);
        country = view.findViewById(R.id.country);
        //fab_icon = view.findViewById(R.id.fab_icon);
       // fab_text = view.findViewById(R.id.fab_text);

        s = PreferenceManager.getDefaultSharedPreferences(getContext());
    }

    private void initializeLogic() {
        //fab_icon.setImageResource(R.drawable.ic_build_mt);

        // Set default country
        country.setText(requireContext().getResources().getConfiguration().locale.getCountry());

        try {
            File kDir = UiPrefs.keysDir(requireContext());
            String extPath = Environment.getExternalStorageDirectory().getAbsolutePath();
            String relPath = kDir.getAbsolutePath();
            if (relPath.startsWith(extPath)) {
                relPath = relPath.substring(extPath.length());
            }
            if (!relPath.endsWith("/")) relPath += "/";
            directory.setText(relPath);
        } catch (Exception ignored) {
        }

        // Set listeners
        setupListeners();
    }

    private void setupListeners() {
        moreOption.setOnCheckedChangeListener((buttonView, isChecked) -> {
            linear_more.setVisibility(isChecked ? View.VISIBLE : View.GONE);
            if (!isChecked) {
                country.setText("");
                organizationName.setText("");
                organizationUnit.setText("");
                localityName.setText("");
                stateName.setText("");
            } else {
                country.setText(requireContext().getResources().getConfiguration().locale.getCountry());
            }
        });

        CompoundButton.OnCheckedChangeListener storePassToggle = (buttonView, isChecked) -> {
            boolean showPass = generateJKS.isChecked() || (generateBKS != null && generateBKS.isChecked());
            textinput2.setVisibility(showPass ? View.VISIBLE : View.GONE);
            textinput3.setVisibility(showPass ? View.VISIBLE : View.GONE);
        };
        generateJKS.setOnCheckedChangeListener(storePassToggle);
        if (generateBKS != null) {
            generateBKS.setOnCheckedChangeListener(storePassToggle);
        }

        // Text watchers for error clearing
        addTextWatcher(key_name, textinput_keyName);
        addTextWatcher(storePass, textinput2);
        addTextWatcher(keyPass, textinput3);
        addTextWatcher(keySize, textinput4);
        addTextWatcher(date, textinput5);
        addTextWatcher(commonName, textinput6);
    }

    private void addTextWatcher(EditText editText, TextInputLayout textInputLayout) {
        editText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (textInputLayout != null) {
                    textInputLayout.setErrorEnabled(false);
                }
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });
    }

    private void generateKeys() {
        boolean wantPk8 = generatePairKeys.isChecked();
        boolean wantJks = generateJKS.isChecked();
        boolean wantBks = generateBKS != null && generateBKS.isChecked();
        if (wantPk8 || wantJks || wantBks) {
            if (key_name.getText().toString().isEmpty()) {
                textinput_keyName.setError(getString(R.string.error));
                return;
            }
            int parsedSize;
            try {
                parsedSize = Integer.parseInt(keySize.getText().toString().trim());
                BouncyCastleKeystoreGenerator.validateRsaKeySize(parsedSize);
            } catch (Exception ex) {
                textinput4.setError(getString(R.string.keystore_invalid_rsa_size));
                return;
            }
            if (date.getText().toString().isEmpty()) {
                textinput5.setError(getString(R.string.error));
                return;
            }
            if (commonName.getText().toString().isEmpty()) {
                textinput6.setError(getString(R.string.error));
                return;
            }
            if (wantJks || wantBks) {
                if (storePass.getText().toString().isEmpty()) {
                    textinput2.setError(getString(R.string.error));
                    return;
                }
                if (keyPass.getText().toString().isEmpty()) {
                    textinput3.setError(getString(R.string.error));
                    return;
                }
            }

            showProgress();

            Activity c = getActivity();
            Future<?> future = AppExecutors.io().submit(() -> {
                KeyParam generated = null;
                try {
                    if (progress != null) progress.control().checkpoint();
                    KeyParam keyParam = save();
                    generated = keyParam;
                    if (progress != null) progress.control().checkpoint();
                    mainHandler.post(() -> {
                        if (!isAdded() || !AppExecutors.isActivityAlive(c)) return;
                        if (listener != null) {
                            listener.onKeyGenerated(keyParam);
                        }
                    });
                } catch (Exception e) {
                    if (TransferCancelledException.isCancellation(e) || (progress != null && progress.isCancelling())) {
                        cleanupGeneratedFiles(generated);
                        return;
                    }
                    mainHandler.post(() -> {
                        if (!isAdded() || !AppExecutors.isActivityAlive(c)) return;
                        new ErrorUtil(c).showError(e);
                    });
                } finally {
                    if (progress != null) {
                        progress.onFinished();
                        progress.dismiss();
                    }
                }
            });
            if (progress != null) progress.bindFuture(future);
        }
    }

    private void showProgress() {
        progress = new ProgressManager(getActivity(), true)
                .setCancellable(true)
                .setOperation(getString(R.string.generating));
        progress.setText(getString(R.string.generating));
        progress.show();
    }

    private static void cleanupGeneratedFiles(KeyParam p) {
        if (p == null) return;
        if (p.generatePk8) {
            if (p.keyPath != null) //noinspection ResultOfMethodCallIgnored
                new File(p.keyPath).delete();
            if (p.certOrAlias != null) //noinspection ResultOfMethodCallIgnored
                new File(p.certOrAlias).delete();
        }
        if (p.generateJks && p.jksPath != null) //noinspection ResultOfMethodCallIgnored
            new File(p.jksPath).delete();
        if (p.generateBks && p.bksPath != null) //noinspection ResultOfMethodCallIgnored
            new File(p.bksPath).delete();
    }

    private KeyParam save() throws Exception {
        KeyParam keyParam = new KeyParam();

        String obj = keySize.getText().toString();
        keyParam.keySize = obj.isEmpty() ? 2048 : Integer.parseInt(obj);

        String extPath = Environment.getExternalStorageDirectory().getAbsolutePath();
        String dirText = directory.getText().toString().trim();
        if (dirText.equals(extPath) || dirText.startsWith(extPath + "/")) {
            dirText = dirText.substring(extPath.length());
        }
        if (!dirText.startsWith("/")) dirText = "/" + dirText;
        if (!dirText.endsWith("/")) dirText = dirText + "/";
        String keyName = key_name.getText().toString().trim();
        String basePath = extPath + dirText + keyName;
        keyParam.keyPath = basePath + ".pk8";
        keyParam.certOrAlias = basePath + ".x509.pem";
        keyParam.alias = keyName;
        keyParam.jksPath = basePath + ".jks";
        keyParam.bksPath = basePath + ".bks";
        keyParam.generatePk8 = generatePairKeys.isChecked();
        keyParam.generateJks = generateJKS.isChecked();
        keyParam.generateBks = generateBKS != null && generateBKS.isChecked();
        keyParam.storePass = storePass.getText().toString();
        keyParam.keyPass = keyPass.getText().toString();
        keyParam.commonName = commonName.getText().toString();
        keyParam.organizationUnit = organizationUnit.getText().toString();
        keyParam.organizationName = organizationName.getText().toString();
        keyParam.localityName = localityName.getText().toString();
        keyParam.stateName = stateName.getText().toString();
        keyParam.country = country.getText().toString();
        keyParam.days = Long.parseLong(date.getText().toString()) * 365;

        generateKey(keyParam);
        return keyParam;
    }

    private void generateKey(KeyParam keyParam) throws Exception {
        BouncyCastleKeystoreGenerator.GenerationRequest req = new BouncyCastleKeystoreGenerator.GenerationRequest();
        req.keySize = keyParam.keySize;
        req.alias = keyParam.alias;
        req.storePass = keyParam.storePass != null ? keyParam.storePass : "";
        req.keyPass = keyParam.keyPass != null ? keyParam.keyPass : "";
        req.validityDays = keyParam.days;
        req.commonName = keyParam.commonName != null ? keyParam.commonName : "MP Manager";
        req.organizationUnit = keyParam.organizationUnit;
        req.organizationName = keyParam.organizationName;
        req.localityName = keyParam.localityName;
        req.stateName = keyParam.stateName;
        req.country = keyParam.country;
        if (keyParam.generatePk8) {
            req.pk8File = new File(keyParam.keyPath);
            req.pemFile = new File(keyParam.certOrAlias);
        }
        if (keyParam.generateJks) {
            req.jksFile = new File(keyParam.jksPath);
        }
        if (keyParam.generateBks) {
            req.bksFile = new File(keyParam.bksPath);
        }
        BouncyCastleKeystoreGenerator.generate(req);
    }

    public static class KeyParam {
        public String certOrAlias;
        public String alias;
        public String jksPath;
        public String bksPath;
        public boolean generatePk8;
        public boolean generateJks;
        public boolean generateBks;
        public String commonName;
        public String country;
        public long days;
        public String keyPass;
        public String keyPath;
        public int keySize;
        public String localityName;
        public String organizationName;
        public String organizationUnit;
        public String stateName;
        public String storePass;
    }
}
