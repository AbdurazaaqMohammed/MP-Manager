package io.github.abdurazaaqmohammed.ui.apk;

import android.widget.EditText;

import androidx.appcompat.app.AlertDialog;

import com.apk.axml.serializableItems.XMLEntry;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;

final class ApkManifestDialogHelper {

    private final ApkManifestEditor host;

    ApkManifestDialogHelper(ApkManifestEditor host) {
        this.host = host;
    }

    void showEntryEditDialog(File apkFile,
                             List<XMLEntry> entries,
                             XMLEntry entry,
                             Runnable onEdited) {

        boolean inline = ApkManifestEditor.isInlinedElement(entry);
        // Inlined lines are edited as raw text: their value slot is empty.
        String current = inline ? entry.getTag() : entry.getValue();
        String rawValue = current != null ? current.replace(ApkManifestEditor.DISABLED_PREFIX, "") : "";
        boolean wasDisabled = host.isDisabledEntry(entry);

        TextInputLayout inputBox = MpFields.outlinedText(host.context, null, null, false);
        EditText input = inputBox.getEditText();
        input.setText(rawValue);
        host.uiHelper.styleEditText(input);

        AlertDialog d = host.dialogUtil.getDialogBuilder()
                .setTitle(host.rss.getString(R.string.me_edit_prefix, entry.getMiddleTag().trim()))
                .setView(inputBox)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (dlg, w) -> {
                    String newVal = input.getText().toString();
                    if (inline) {
                        entry.setTag(newVal);
                        // A stripped disabled marker only had somewhere to live
                        // when the line carries the name it applies to.
                        if (wasDisabled && newVal.contains("android:name=\"")) {
                            String name = ApkManifestEditor.inlineAttrValue(newVal, "android:name");
                            if (name != null && !name.isEmpty() && !name.startsWith(ApkManifestEditor.DISABLED_PREFIX)) {
                                host.setInlineAttr(entry, "android:name", ApkManifestEditor.DISABLED_PREFIX + name);
                            }
                        }
                    } else {
                        entry.setValue(wasDisabled && !newVal.startsWith(ApkManifestEditor.DISABLED_PREFIX) ? ApkManifestEditor.DISABLED_PREFIX + newVal : newVal);
                    }
                    if (onEdited != null) onEdited.run();
                })
                .create();
        host.dialogUtil.styleAlertDialog(d);
    }
}
