// ArscEditorPlusActivity batch selection mode and entry export flow. Bodies move verbatim from ArscEditorPlusActivity.
package io.github.abdu.ui.apk;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.app.UiPortsEditor;
import io.github.abdu.domain.editor.arsc.ArscDataPort;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.ErrorUtil;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.components.MpFields;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.editor.core.FilePickerDialog;

import android.view.View;
import android.widget.EditText;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import com.reandroid.arsc.chunk.PackageBlock;
import com.reandroid.arsc.chunk.TypeBlock;
import com.reandroid.arsc.container.SpecTypePair;
import com.reandroid.arsc.model.ResourceEntry;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

public final class ArscPlusBatchOps {

    private ArscPlusBatchOps() {
    }

    public static void enterBatchMode(ArscEditorPlusActivity host, boolean remove) {
        host.batchRemove = remove;
        host.explorerAdapter.setBatchMode(true);
        host.batchBar.setVisibility(View.VISIBLE);
        MaterialButton go = host.batchBar.findViewWithTag("go");
        if (go != null) go.setText(host.getString(remove ? R.string.delete : R.string.save));
        updateBatchLabel(host);
    }

    public static void exitBatchMode(ArscEditorPlusActivity host) {
        host.explorerAdapter.setBatchMode(false);
        host.batchBar.setVisibility(View.GONE);
    }

    public static void updateBatchLabel(ArscEditorPlusActivity host) {
        if (host.batchLabel != null) host.batchLabel.setText(host.getString(R.string.selected_i, host.explorerAdapter.getBatchSelected()));
    }

    public static List<ResourceEntry> collectBatchEntries(ArscEditorPlusActivity host) {
        List<ResourceEntry> out = new ArrayList<>();
        HashSet<Integer> seen = new HashSet<>();
        for (ArscDataPort.Node n : host.explorerAdapter.getCheckedNodes()) {
            try {
                if (n.tag instanceof TypeBlock) {
                    for (ResourceEntry re : UiPortsEditor.arscDataLoader().resourcesOf((TypeBlock) n.tag)) {
                        if (re != null && seen.add(re.getResourceId())) out.add(re);
                    }
                } else if (n.tag instanceof SpecTypePair) {
                    for (ResourceEntry re : UiPortsEditor.arscDataLoader().resourcesOf((SpecTypePair) n.tag)) {
                        if (re != null && seen.add(re.getResourceId())) out.add(re);
                    }
                } else if (n.tag instanceof PackageBlock) {
                    for (SpecTypePair spec : ((PackageBlock) n.tag).listSpecTypePairs()) {
                        for (ResourceEntry re : UiPortsEditor.arscDataLoader().resourcesOf(spec)) {
                            if (re != null && seen.add(re.getResourceId())) out.add(re);
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return out;
    }

    public static void onBatchGo(ArscEditorPlusActivity host) {
        List<ResourceEntry> all = collectBatchEntries(host);
        if (all.isEmpty()) {
            ArscPlusFeedbackOps.feedback(host, R.string.storage_nothing_sel);
            return;
        }
        if (host.batchRemove) {
            final List<ResourceEntry> entries = all;
            DialogUtil.showStyled(BaseDialog.builder(host)
                    .setTitle(host.getString(R.string.delete_x_entries, entries.size()))
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string .delete, (d, w) -> {
                        int n = 0;
                        for (ResourceEntry re : entries) {
                            if (host.data.deleteEntry(re)) n++;
                        }
                        if (n > 0) {
                            host.data.pushHistory("Batch remove " + n + " entries", null);
                            ArscPlusDocLifecycleOps.markDirty(host);
                            ArscPlusDocLifecycleOps.rebuildTree(host);
                            ArscPlusStringIoOps.refreshStrings(host);
                            host.historyAdapter.refresh();
                        }
                        exitBatchMode(host);
                        ArscPlusFeedbackOps.feedback(host, host.getString(R.string.removed_x, n));
                    }));
            return;
        }
        FilePickerDialog.Properties props = new FilePickerDialog.Properties();
        props.selection_mode = FilePickerDialog.SINGLE_MODE;
        props.selection_type = FilePickerDialog.DIR_SELECT;
        props.preferenceKey = "arsc_export_entries";
        FilePickerDialog picker = new FilePickerDialog(host, props);
        picker.setTitle(host.getString(R.string.select_directory));
        picker.setDialogSelectionListener(files -> {
            if (files == null || files.length == 0 || files[0] == null) return;
            promptBatchExportName(host, new File(files[0]), all);
        });
        picker.show();
    }

    public static void exportEntriesNow(ArscEditorPlusActivity host, List<ResourceEntry> entries) {
        if (entries == null || entries.isEmpty()) {
            ArscPlusFeedbackOps.feedback(host, R.string.nothing_to_export);
            return;
        }
        FilePickerDialog.Properties props = new FilePickerDialog.Properties();
        props.selection_mode = FilePickerDialog.SINGLE_MODE;
        props.selection_type = FilePickerDialog.DIR_SELECT;
        props.preferenceKey = "arsc_export_entries";
        FilePickerDialog picker = new FilePickerDialog(host, props);
        picker.setTitle(host.getString(R.string.select_directory));
        picker.setDialogSelectionListener(files -> {
            if (files == null || files.length == 0 || files[0] == null) return;
            promptBatchExportName(host, new File(files[0]), entries);
        });
        picker.show();
    }

    public static void promptBatchExportName(ArscEditorPlusActivity host, File dir, List<ResourceEntry> entries) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        android.content.Context dialogContext = builder.getContext();
        TextInputLayout inputBox = MpFields.outlinedText(dialogContext, host.getString(R.string.name), null, false);
        EditText input = inputBox.getEditText();
        input.setText("arsc_export");
        input.setSingleLine(true);
        DialogUtil.showStyled(builder
                .setTitle(R.string.export_name)
                .setView(inputBox)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.save, (d, w) -> {
                    String base = input.getText() == null ? "" : input.getText().toString().trim();
                    if (base.isEmpty()) base = "arsc_export";
                    final String baseName = base;
                    final List<ResourceEntry> all = new ArrayList<>(entries);
                    AppExecutors.io().execute(() -> {
                        try {
                            host.data.exportEntries(all, dir, baseName);
                            AppExecutors.runOnUiIfAlive(host, () -> {
                                exitBatchMode(host);
                                ArscPlusFeedbackOps.feedback(host, host.getString(R.string.exported_to_X, dir.getPath()));
                            });
                        } catch (Exception e) {
                            AppExecutors.runOnUiIfAlive(host, () -> new ErrorUtil(host).showError(e));
                        }
                    });
                }));
    }
}
