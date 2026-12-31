package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.SwitchCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.editor.dex.DexVersionOption;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

final class DexCompilationDialogHelper {

    private DexCompilationDialogHelper() {
    }

    static void showCompilationOptionsDialog(final DexEditorActivity host) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        Context dialogContext = builder.getContext();
        View dialogView = BaseDialog.inflate(dialogContext, R.layout.dialog_compilation_options);
        Spinner spinnerDexVersion = dialogView.findViewById(R.id.spinner_dex_version);
        SwitchCompat swRemoveAllDebug = dialogView.findViewById(R.id.sw_remove_all_debug);
        SwitchCompat swRemoveDebugSource = dialogView.findViewById(R.id.sw_remove_debug_source);
        SwitchCompat swRemoveDebugLine = dialogView.findViewById(R.id.sw_remove_debug_line);
        SwitchCompat swRemoveDebugParam = dialogView.findViewById(R.id.sw_remove_debug_param);
        SwitchCompat swRemoveDebugPrologue = dialogView.findViewById(R.id.sw_remove_debug_prologue);
        SwitchCompat swRemoveDebugLocal = dialogView.findViewById(R.id.sw_remove_debug_local);
        SwitchCompat swRememberOptions = dialogView.findViewById(R.id.sw_remember_options);
        SwitchCompat swAutoSave = dialogView.findViewById(R.id.sw_autosave_background);
        List<SwitchCompat> switches = List.of(swRemoveAllDebug, swRemoveDebugSource,
                swRemoveDebugLine, swRemoveDebugParam, swRemoveDebugPrologue,
                swRemoveDebugLocal, swRememberOptions, swAutoSave);

        // The spinner shows the persisted preference format, derived from the enum.
        DexVersionOption[] versionOptions = DexVersionOption.values();
        String[] versions = new String[versionOptions.length];
        for (int i = 0; i < versionOptions.length; i++) {
            versions[i] = versionOptions[i].prefValue();
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(dialogContext, android.R.layout.simple_spinner_item, versions);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerDexVersion.setAdapter(adapter);

        // Load session values
        for (DexVersionOption option : versionOptions) {
            if (option == host.sessionOptions.dexVersion) {
                spinnerDexVersion.setSelection(option.ordinal());
                break;
            }
        }

        swRemoveAllDebug.setChecked(host.sessionOptions.removeAllDebug);
        swRemoveDebugSource.setChecked(host.sessionOptions.removeDebugSource);
        swRemoveDebugLine.setChecked(host.sessionOptions.removeDebugLine);
        swRemoveDebugParam.setChecked(host.sessionOptions.removeDebugParam);
        swRemoveDebugPrologue.setChecked(host.sessionOptions.removeDebugPrologue);
        swRemoveDebugLocal.setChecked(host.sessionOptions.removeDebugLocal);
        swRememberOptions.setChecked(host.dexPref.getBoolean("compile_remember_options", true));
        swAutoSave.setChecked(host.dexPref.getBoolean("compile_autosave_background", false));

        swRemoveAllDebug.setOnCheckedChangeListener((buttonView, isChecked) -> {
            swRemoveDebugSource.setEnabled(!isChecked);
            swRemoveDebugLine.setEnabled(!isChecked);
            swRemoveDebugParam.setEnabled(!isChecked);
            swRemoveDebugPrologue.setEnabled(!isChecked);
            swRemoveDebugLocal.setEnabled(!isChecked);
            if (isChecked) {
                swRemoveDebugSource.setChecked(true);
                swRemoveDebugLine.setChecked(true);
                swRemoveDebugParam.setChecked(true);
                swRemoveDebugPrologue.setChecked(true);
                swRemoveDebugLocal.setChecked(true);
            }
        });

        if (host.sessionOptions.removeAllDebug) {
            swRemoveDebugSource.setEnabled(false);
            swRemoveDebugLine.setEnabled(false);
            swRemoveDebugParam.setEnabled(false);
            swRemoveDebugPrologue.setEnabled(false);
            swRemoveDebugLocal.setEnabled(false);
        }

        AlertDialog compilationDialog = DialogUtil.showStyled(builder.setView(dialogView).setPositiveButton(android.R.string.ok, (dialog, which) -> {
            host.sessionOptions.dexVersion = DexVersionOption.fromPrefValue(spinnerDexVersion.getSelectedItem().toString());
            host.sessionOptions.removeAllDebug = swRemoveAllDebug.isChecked();
            host.sessionOptions.removeDebugSource = swRemoveDebugSource.isChecked();
            host.sessionOptions.removeDebugLine = swRemoveDebugLine.isChecked();
            host.sessionOptions.removeDebugParam = swRemoveDebugParam.isChecked();
            host.sessionOptions.removeDebugPrologue = swRemoveDebugPrologue.isChecked();
            host.sessionOptions.removeDebugLocal = swRemoveDebugLocal.isChecked();

            boolean remember = swRememberOptions.isChecked();
            boolean autoSave = swAutoSave.isChecked();
            host.dexPref.edit()
                    .putBoolean("compile_remember_options", remember)
                    .putBoolean("compile_autosave_background", autoSave)
                    .putString("compile_dex_version", remember ? host.sessionOptions.dexVersion.prefValue() : DexVersionOption.KEEP.prefValue())
                    .putBoolean("compile_remove_all_debug", remember && host.sessionOptions.removeAllDebug)
                    .putBoolean("compile_remove_debug_source", remember && host.sessionOptions.removeDebugSource)
                    .putBoolean("compile_remove_debug_line", remember && host.sessionOptions.removeDebugLine)
                    .putBoolean("compile_remove_debug_param", remember && host.sessionOptions.removeDebugParam)
                    .putBoolean("compile_remove_debug_prologue", remember && host.sessionOptions.removeDebugPrologue)
                    .putBoolean("compile_remove_debug_local", remember && host.sessionOptions.removeDebugLocal)
                    .apply();

            // Apply immediately: option changes recompile every dex, and the background
            // compiler turns that into an instant save. Both are no-ops when unchanged.
            if (host.classTree != null) {
                // A copy, never the sessionOptions reference: setCompilationOptions()
                // compares fields, so handing back the reference it already holds would
                // make every change here look like a no-op and the save would skip
                // recompiling with the new options.
                host.classTree.setCompilationOptions(host.classTree.copyOptions(host.sessionOptions));
                host.classTree.setAutoSaveEnabled(autoSave);
            }

            // "Remember" off means one-shot: the switches go back to the defaults the
            // next time this dialog opens instead of keeping the last chosen values.
            if (!remember) host.resetSessionCompilationOptions();
        }).setNegativeButton(android.R.string.cancel, null));
        // No builder title on this dialog: the in-layout title TextView (no id in
        // dialog_compilation_options.xml) is the compilation_options text among
        // the content column's direct children.
        ViewGroup compilationContent = (ViewGroup) ((ViewGroup) dialogView).getChildAt(0);
        for (int i = 0; i < compilationContent.getChildCount(); i++) {
            View child = compilationContent.getChildAt(i);
            if (child instanceof TextView title
                    && host.getString(R.string.compilation_options).contentEquals(title.getText())) {
                AppFont.applyTo(title);
                break;
            }
        }
        for (SwitchCompat switchView : switches) {
            AppFont.applyTo(switchView);
        }
    }
}
