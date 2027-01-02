// APKExtractorActivity settings dialog. Bodies move verbatim from APKExtractorActivity.
package io.github.abdu.ui.apk;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.app.UiPortsPrefs;
import io.github.abdu.domain.prefs.UiStorePort;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.common.util.KeyboardUtil;
import io.github.abdu.ui.common.components.CompressionSelector;
import io.github.abdu.ui.signing.SignatureKeyDialog;
import io.github.abdurazaaqmohammed.utils.LegacyUtils;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.lingala.zip4j.model.enums.CompressionLevel;

public final class APKExtractorSettingsOps {
    static void showSettingsDialog(APKExtractorActivity host) {
        MaterialAlertDialogBuilder settingsBuilder = BaseDialog.builder(host);
        android.content.Context settingsDialogContext = settingsBuilder.getContext();
        ScrollView settingsMenu = (ScrollView) LayoutInflater.from(settingsDialogContext).inflate(R.layout.extractor_settings, null);

        CompoundButton signToggle = settingsMenu.findViewById(R.id.signToggle);
        signToggle.setChecked(host.signApk);
        signToggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked) {
                APKExtractorChromeOps.styleAlertDialog(host, BaseDialog.builder(host)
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
                UiPortsPrefs.uiStore().open(host.getPackageName() + "_preferences");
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
                        dateFormatPreview.setText(APKExtractorPortOps.formatDate(System.currentTimeMillis(), cur));
                    }
                };
                updatePreview.run();
                dateFormatTv.setOnItemClickListener((p, v2, pos, id) -> {
                    host.dateFormat = presets.get(pos);
                    updatePreview.run();
                    APKExtractorNavOps.refreshDateStrings(host);
                    APKExtractorAppListOps.reloadListView(host);
                });
                dateFormatTv.addTextChangedListener(new TextWatcher() {
                    @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                    @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
                    @Override public void afterTextChanged(Editable s) {
                        String cur = s.toString().trim();
                        if (cur.isEmpty()) cur = "default";
                        host.dateFormat = cur;
                        if (dateFormatPreview != null) dateFormatPreview.setText(APKExtractorPortOps.formatDate(System.currentTimeMillis(), cur));
                        APKExtractorNavOps.refreshDateStrings(host);
                        APKExtractorAppListOps.reloadListView(host);
                    }
                });
            }
        } catch (Exception ignored) { }



        try {
            AutoCompleteTextView compressTv = settingsMenu.findViewById(R.id.compressLevelTv);
            if (compressTv != null) {
                UiStorePort.Store defSettings = UiPortsPrefs.uiStore().open(host.getPackageName() + "_preferences");
                CompressionSelector.bindApk(compressTv,
                        defSettings.getString(MergeUtil.APK_COMPRESS_LEVEL_KEY, CompressionLevel.NORMAL.name()),
                        level -> defSettings.edit().putString(MergeUtil.APK_COMPRESS_LEVEL_KEY, level).apply());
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
        APKExtractorChromeOps.styleAlertDialog(host, settingsDialog);
    }
}
