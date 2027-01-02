// ArscEditorPlusActivity entry edit, translate and folder/config menus. Bodies move verbatim from ArscEditorPlusActivity.
package io.github.abdu.ui.apk;

import android.view.View;

import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import com.reandroid.arsc.chunk.TypeBlock;
import com.reandroid.arsc.container.SpecTypePair;
import com.reandroid.arsc.model.ResourceEntry;
import com.reandroid.arsc.value.Entry;
import com.reandroid.arsc.value.ValueType;

import io.github.abdu.app.UiPortsEditor;
import io.github.abdu.domain.editor.arsc.ArscDataPort;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.components.MpFields;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.common.util.KeyboardUtil;
import io.github.abdu.ui.common.util.PopupMenus;
import io.github.abdu.ui.editor.arsc.ArscTextActivity;
import io.github.abdu.util.misc.AppExecutors;

import io.github.abdurazaaqmohammed.MPManager.R;

import java.util.ArrayList;
import java.util.List;

public final class ArscPlusEntryDialogOps {

    public static void showEditDialog(ArscEditorPlusActivity host, ResourceEntry re, boolean translate) {
        if (translate) {
            showTranslateDialog(host, re);
            return;
        }
        Entry e = host.data.defaultEntry(re);
        if (e == null) {
            ArscPlusFeedbackOps.feedback(host, R.string.no_editable_value);
            return;
        }
        try {
            if (e.isComplex()) {
                ArscPlusFeedbackOps.feedback(host, R.string.complex_value_open_its_config_in_the_text_tab);
                return;
            }
        } catch (Exception ignored) {
        }
        ValueType type;
        try {
            type = e.getValueType();
        } catch (Exception ex) {
            ArscPlusFeedbackOps.feedback(host, R.string.unknown_value_type);
            return;
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        android.content.Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = ArscPlusFeedbackOps.dp(host, 16);
        root.setPadding(pad, pad, pad, 0);
        TextView info = new TextView(dialogContext);
        AppFont.applyTo(info);
        info.setText(re.getHexId() + "  " + type.name());
        info.setTextSize(12);
        root.addView(info);
        EditText input;
        if (type == ValueType.BOOLEAN) {
            boolean current = false;
            try {
                current = e.getValueAsBoolean();
            } catch (Exception ignored) {
            }
            TextInputLayout boolBox = MpFields.exposedSelect(dialogContext, host.getString(R.string.value), new String[]{"true", "false"}, current ? 0 : 1, null);
            MaterialAutoCompleteTextView boolTv = (MaterialAutoCompleteTextView) boolBox.getEditText();
            root.addView(boolBox);
            input = boolTv;
        } else {
            TextInputLayout box = MpFields.outlinedText(dialogContext, host.getString(R.string.value), null,
                    type == ValueType.STRING);
            EditText field = box.getEditText();
            String current = "";
            try {
                current = e.getValueAsString();
                if (current == null) current = e.getResValue().decodeValue();
            } catch (Exception ignored) {
            }
            field.setText(current == null ? "" : current);
            root.addView(box);
            input = field;
        }
        DialogUtil.showStyled(builder
                .setTitle(host.getString(R.string.edit_X, re.getName()))
                .setView(root)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String text = input.getText() == null ? "" : input.getText().toString();
                    String oldDesc = describeValue(e);
                    if (host.data.setEntryValue(e, text)) {
                        host.data.pushHistory(host.getString(R.string.edit_X,  re.getType()) + "/" + re.getName(), null);
                        ArscPlusDocLifecycleOps.markDirty(host);
                        ArscPlusDocLifecycleOps.rebuildTree(host);
                        ArscPlusStringIoOps.refreshStrings(host);
                        host.historyAdapter.refresh();
                        ArscPlusFeedbackOps.feedback(host, host.getString(R.string.updated_was, oldDesc));
                    } else {
                        ArscPlusFeedbackOps.feedback(host, host.getString(R.string.invalid_value_forx, type.name()));
                    }
                }));
    }

    public static String describeValue(Entry e) {
        try {
            String s = e.getValueAsString();
            if (s != null) return s;
            return e.getResValue().decodeValue();
        } catch (Exception ex) {
            return "?";
        }
    }

    public static void showTranslateDialog(ArscEditorPlusActivity host, ResourceEntry re) {
        List<ArscDataPort.ConfigValue> configs = host.data.configValues(re);
        if (configs.isEmpty()) {
            showEditDialog(host, re, false);
            return;
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        android.content.Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = ArscPlusFeedbackOps.dp(host, 16);
        root.setPadding(pad, pad, pad, 0);
        List<EditText> fields = new ArrayList<>();
        for (ArscDataPort.ConfigValue cv : configs) {
            TextInputLayout box = MpFields.outlinedText(dialogContext,
                    cv.qualifiers.isEmpty() ? "default" : cv.qualifiers, null, true);
            EditText field = box.getEditText();
            field.setText(cv.value);
            root.addView(box);
            fields.add(field);
        }
        DialogUtil.showStyled(builder
                .setTitle(host.getString(R.string.translatex, re.getName()))
                .setView(KeyboardUtil.boundedScroll(dialogContext, root))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.save, (d, w) -> {
                    boolean ok = true;
                    for (int i = 0; i < configs.size(); i++) {
                        String text = fields.get(i).getText() == null ? "" : fields.get(i).getText().toString();
                        if (!host.data.setEntryValue(configs.get(i).entry, text)) ok = false;
                    }
                    if (ok) {
                        host.data.pushHistory(host.getString(R.string.translatex, re.getName()), null);
                        ArscPlusDocLifecycleOps.markDirty(host);
                        ArscPlusDocLifecycleOps.rebuildTree(host);
                        ArscPlusStringIoOps.refreshStrings(host);
                        host.historyAdapter.refresh();
                        ArscPlusFeedbackOps.feedback(host, R.string.saved);
                    } else {
                        ArscPlusFeedbackOps.feedback(host, R.string.some_values_invalid);
                    }
                }), true);
    }

    public static void showFolderMenu(ArscEditorPlusActivity host, ArscDataPort.Node node, View anchor) {
        String[] parts = node.key.split("/");
        String pkgName = parts.length > 0 ? parts[0] : "";
        String type = parts.length > 1 ? parts[1] : "";
        String search = host.getString(R.string.search);
        String add = host.getString(R.string.add);
        String imps = host.getString(R.string.imports);
        String del = host.getString(R.string.delete);
        String be = host.getString(R.string.batch_export);
        String br = host.getString(R.string.batch_remove);
        PopupMenus.show(anchor, menu -> {
            menu.add(search);
            menu.add(add);
            menu.add(imps);
            menu.add(del);
            menu.add(be);
            menu.add(br);
        }, item -> {
            String title = item.getTitle().toString();
            if (title.equals(search)) {
                ArscPlusSearchPageOps.openSearchDialog(host, node.key);
            } else if (title.equals(add)) {
                promptAddEntry(host, pkgName, type);
            } else if (title.equals(imps)) {
                ArscPlusStringIoOps.pickZipForImport(host, pkgName, type);
            } else if (title.equals(del)) {
                ArscPlusTypeOps.confirmDeleteType(host, pkgName, type);
            } else if (title.equals(br)) {
                ArscPlusBatchOps.enterBatchMode(host, true);
            } else {
                ArscPlusBatchOps.enterBatchMode(host, false);
            }
            return true;
        });
    }

    public static void showConfigMenu(ArscEditorPlusActivity host, ArscDataPort.Node node, TypeBlock tb, View anchor) {
        PopupMenus.show(anchor,
                menu -> host.getMenuInflater().inflate(R.menu.arsc_plus_config_menu, menu),
                item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.action_open_text_editor) {
                openTextPage(host, tb, null);
                return true;
            } else if (itemId == R.id.action_search_in_type) {
                ArscPlusSearchPageOps.openSearchDialog(host, node.key);
                return true;
            } else if (itemId == R.id.action_copy_config) {
                ArscConfigUi.promptCopyConfig(host, host.data, tb, () -> onConfigMutated(host));
                return true;
            } else if (itemId == R.id.action_rename_config) {
                ArscConfigUi.promptRenameConfig(host, host.data, tb, () -> onConfigMutated(host));
                return true;
            } else if (itemId == R.id.action_export_config) {
                ArscPlusBatchOps.exportEntriesNow(host, UiPortsEditor.arscDataLoader().resourcesOf(tb));
                return true;
            } else if (itemId == R.id.action_delete_config) {
                ArscConfigUi.confirmDeleteConfig(host, host.data, tb, () -> onConfigMutated(host));
                return true;
            }
            return false;
        });
    }

    public static void onConfigMutated(ArscEditorPlusActivity host) {
        ArscPlusDocLifecycleOps.markDirty(host);
        ArscPlusDocLifecycleOps.rebuildTree(host);
        ArscPlusStringIoOps.refreshStrings(host);
        host.historyAdapter.refresh();
    }

    public static void openTypeInfo(ArscEditorPlusActivity host, ArscDataPort.Node node) {
        if (node == null || node.parent == null || !(node.parent.tag instanceof SpecTypePair spec)) return;
        host.startActivityForResult(ArscTextActivity.createTypeInfoIntent(host, host.data, spec,
                node.parent.key + "/type-info"), host.REQ_TEXT);
    }

    public static void openTextPage(ArscEditorPlusActivity host, TypeBlock tb, String highlightName) {
        if (tb == null || host.data == null) return;
        String label = UiPortsEditor.arscDataLoader().configLabel(tb);
        String pkgName = "";
        try {
            if (tb.getPackageBlock() != null) pkgName = tb.getPackageBlock().getName();
        } catch (Exception ignored) {
        }
        host.startActivityForResult(ArscTextActivity.createIntent(host, host.data, tb,
                pkgName.isEmpty() ? label : pkgName + "/" + label, highlightName), host.REQ_TEXT);
    }

    public static void promptAddEntry(ArscEditorPlusActivity host, String pkgName, String type) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        android.content.Context dialogContext = builder.getContext();
        TextInputLayout inputBox = MpFields.outlinedText(dialogContext, host.getString(R.string.name), null, false);
        EditText input = inputBox.getEditText();
        String prefix = type.isEmpty() ? "" : type + "-";
        input.setText(prefix);
        input.setSelection(prefix.length());
        input.setSingleLine(true);
        DialogUtil.showStyled(builder
                .setTitle(host.getString(R.string.add_to_x, type))
                .setView(inputBox)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String name = input.getText() == null ? "" : input.getText().toString().trim();
                    if (name.isEmpty() || name.equals(prefix)) {
                        ArscPlusFeedbackOps.feedback(host, R.string.enter_a_name);
                        return;
                    }
                    AppExecutors.io().execute(() -> {
                        ResourceEntry created = host.data.addEntry(pkgName, type, name);
                        AppExecutors.runOnUiIfAlive(host, () -> {
                            if (created != null) {
                                ArscPlusDocLifecycleOps.markDirty(host);
                                ArscPlusDocLifecycleOps.rebuildTree(host);
                                ArscPlusStringIoOps.refreshStrings(host);
                                host.historyAdapter.refresh();
                                ArscPlusFeedbackOps.feedback(host, host.getString(R.string.added_x, name));
                            } else {
                                ArscPlusFeedbackOps.feedback(host, R.string.add_failed);
                            }
                        });
                    });
                }));
    }
}
