package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.editor.dex.adapter.StringAdapter;
import io.github.abdurazaaqmohammed.ui.editor.dex.model.TreeNode;

public final class DexEditorActivityMergeHelper {

    private DexEditorActivityMergeHelper() {
    }

    public static void showStringEditDialog(DexEditorActivity activity, final StringAdapter adapter, final View btnApply, final String original) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();

        // MT Dex Editor++ style: open straight into the editable field so long
        // strings get the full dialog space above the keyboard.
        TextInputLayout editBox = MpFields.outlinedText(dialogContext,
                activity.getString(R.string.edit_string), null, true);
        editBox.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final TextInputEditText editText = (TextInputEditText) editBox.getEditText();
        editText.setText(adapter.getPendingValue(original));
        editText.setSelection(editText.getText().length());

        int pad = (int) activity.getDip(16);
        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad, pad, pad);
        container.addView(editBox);

        final AlertDialog dialog = builder
                .setTitle(R.string.edit_string)
                .setView(KeyboardUtil.boundedScroll(dialogContext, container))
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton(android.R.string.search_go, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        KeyboardUtil.focusOnShow(dialog, editText, false);
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);

        // Custom click listeners so "Search" does not auto-dismiss before we can read the field.
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String newValue = editText.getText().toString();
            adapter.markModified(original, newValue);
            btnApply.setVisibility(adapter.hasModifications() ? View.VISIBLE : View.GONE);
            dialog.dismiss();
        });
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            dialog.dismiss();
            activity.searchStringInClasses(original);
        });
    }

    public static void collectExpandedPaths(List<TreeNode> nodes, Set<String> out) {
        if (nodes == null) return;
        for (TreeNode n : nodes) {
            if (n.isDirectory() && n.isExpanded()) {
                out.add(n.getFullName());
            }
            if (!n.getChildren().isEmpty()) {
                collectExpandedPaths(n.getChildren(), out);
            }
        }
    }

    public static Set<String> remapExpandedPaths(Set<String> expanded,
                                                 String oldSlash,
                                                 String newSlash,
                                                 boolean isPackage) {
        Set<String> out = new HashSet<>();
        if (!isPackage) {
            out.addAll(expanded);
            return out;
        }
        String prefix = oldSlash + "/";
        for (String p : expanded) {
            if (p.equals(oldSlash)) {
                out.add(newSlash);
            } else if (p.startsWith(prefix)) {
                out.add(newSlash + p.substring(oldSlash.length()));
            } else {
                out.add(p);
            }
        }
        return out;
    }

    public static void addAncestorPaths(Set<String> out, String slashPath) {
        int idx = 0;
        while ((idx = slashPath.indexOf('/', idx)) != -1) {
            out.add(slashPath.substring(0, idx));
            idx++;
        }
    }

    public static void restoreExpandedPaths(List<TreeNode> nodes, Set<String> expanded) {
        if (nodes == null || expanded.isEmpty()) return;
        for (TreeNode n : nodes) {
            if (n.isDirectory() && expanded.contains(n.getFullName())) {
                n.setExpanded(true);
            }
            if (!n.getChildren().isEmpty()) {
                restoreExpandedPaths(n.getChildren(), expanded);
            }
        }
    }

    /** Reads a small text file, returning null on any failure like the old FileUtil.readFile. */
    public static String readTextQuiet(File file) {
        try {
            return new String(java.nio.file.Files.readAllBytes(file.toPath()),
                    java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }
}
