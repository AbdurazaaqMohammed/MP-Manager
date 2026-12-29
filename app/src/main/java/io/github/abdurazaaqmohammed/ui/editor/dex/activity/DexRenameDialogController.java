package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import android.content.Context;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.smali2.Smali;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.editor.dex.SharedSmaliUtils;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.editor.dex.model.TreeNode;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.DexClassRenamer;

/** Shows MT-Manager-style rename dialog for a single class or package node. */
final class DexRenameDialogController {

    private final DexEditorActivity activity;

    DexRenameDialogController(DexEditorActivity activity) {
        this.activity = activity;
    }

    void showRenameDialog(TreeNode node) {
        if (node == null || activity.classTree == null || activity.classTree.getClassMap() == null) return;
        final String oldSlash = node.getFullName();
        final boolean isPackage = node.isDirectory();
        final float density = activity.getResources().getDisplayMetrics().density;
        int pad = (int) (16 * density + 0.5f);

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();

        LinearLayout layout = new LinearLayout(dialogContext);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(pad, pad / 2, pad, 0);

        TextInputLayout nameBox = MpFields.outlinedText(dialogContext, null, null, false);
        nameBox.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        EditText etName = (TextInputEditText) nameBox.getEditText();
        etName.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        etName.setSingleLine(true);
        etName.setText(oldSlash);
        etName.setSelection(etName.getText().length());
        etName.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                nameBox.setError(null);
            }
        });
        layout.addView(nameBox);

        LinearLayout optRow = new LinearLayout(dialogContext);
        optRow.setOrientation(LinearLayout.HORIZONTAL);
        optRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = (int) (6 * density + 0.5f);
        optRow.setLayoutParams(rowLp);

        MaterialCheckBox cbModifyStrings = MpFields.checkBox(dialogContext,
                activity.getString(R.string.dex_rename_modify_strings), true, null);
        LinearLayout.LayoutParams cbLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
        cbModifyStrings.setLayoutParams(cbLp);
        optRow.addView(cbModifyStrings);

        TextView helpBtn = new TextView(dialogContext);
        helpBtn.setText("?");
        helpBtn.setTypeface(null, Typeface.BOLD);
        AppFont.applyTo(helpBtn);
        helpBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        helpBtn.setTextColor(activity.onSurfaceColor());
        helpBtn.setGravity(Gravity.CENTER);
        int helpSize = (int) (48 * density + 0.5f);
        LinearLayout.LayoutParams helpLp = new LinearLayout.LayoutParams(helpSize, helpSize);
        helpLp.setMarginStart((int) (4 * density + 0.5f));
        helpBtn.setLayoutParams(helpLp);
        TypedValue outValue = new TypedValue();
        if (dialogContext.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, outValue, true)) {
            helpBtn.setBackgroundResource(outValue.resourceId);
        }
        helpBtn.setContentDescription(activity.getString(R.string.dex_rename_modify_strings));
        helpBtn.setOnClickListener(v -> DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(R.string.dex_rename_modify_strings)
                .setMessage(R.string.dex_rename_modify_strings_help)
                .setPositiveButton(android.R.string.ok, null)));
        optRow.addView(helpBtn);
        layout.addView(optRow);

        AlertDialog dialog = builder
                .setTitle(R.string.rename)
                .setView(layout)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, null)
                .create();
        try {
            if (dialog.getWindow() != null) {
                dialog.getWindow().setSoftInputMode(
                        WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
                                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            }
        } catch (Exception ignored) {
        }
        dialog.setOnShowListener(d -> {
            etName.requestFocus();
            try {
                InputMethodManager imm = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(etName, InputMethodManager.SHOW_IMPLICIT);
            } catch (Exception ignored) {
            }
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String raw = etName.getText() != null ? etName.getText().toString() : "";
                Set<String> allClasses = activity.classTree.snapshotClassMap().keySet();
                DexClassRenamer.ValidationResult vr = DexClassRenamer.validate(oldSlash, raw, isPackage, allClasses);
                if (vr.error() != DexClassRenamer.ValidationError.NONE) {
                    String msg = switch (vr.error()) {
                        case EMPTY -> activity.getString(R.string.dex_rename_empty_name);
                        case INVALID_NAME -> activity.getString(R.string.dex_rename_invalid_name);
                        case SAME_NAME -> activity.getString(R.string.dex_rename_same_name);
                        case NO_CLASSES_IN_PACKAGE -> activity.getString(R.string.dex_rename_no_classes);
                        case TARGET_EXISTS -> activity.getString(R.string.dex_rename_exists, vr.conflictClass());
                        default -> activity.getString(R.string.dex_rename_invalid_name);
                    };
                    nameBox.setError(msg);
                    return;
                }
                dialog.dismiss();
                activity.executeRename(oldSlash, vr.normalizedTarget(), isPackage, cbModifyStrings.isChecked());
            });
        });
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
    }

    void processRenameCandidate(String cls,
                                ClassDef def,
                                Map<String, String> renameMap,
                                DexClassRenamer.RenameContext ctx,
                                Set<String> openSmaliTabClasses,
                                Map<String, String> openTabsContent,
                                int targetVer,
                                Map<String, ClassDef> assembledDefs,
                                Map<String, String> rawPendingSmali,
                                Map<String, String> updatedTabsSmali,
                                List<String> targetErrors,
                                List<String> failedRefClasses,
                                AtomicInteger totalReplaced,
                                AtomicInteger affectedClasses) {
        boolean isRenamedTarget = renameMap.containsKey(cls);
        try {
            String smali = openTabsContent.containsKey(cls)
                    ? openTabsContent.get(cls)
                    : activity.classTree.getSmaliByType(def);
            DexClassRenamer.RewriteResult rr = DexClassRenamer.rewriteSmali(smali, ctx);
            if (!isRenamedTarget && rr.replacements() == 0) {
                return;
            }
            String targetName = isRenamedTarget ? renameMap.get(cls) : cls;
            try {
                ClassDef newDef = Smali.assemble(rr.text(), SharedSmaliUtils.ASSEMBLE_OPTIONS, targetVer);
                String expectedType = "L" + targetName + ";";
                if (!expectedType.equals(newDef.getType())) {
                    String mismatchMsg = "assembled type mismatch (" + newDef.getType() + ")";
                    if (isRenamedTarget) {
                        targetErrors.add(cls + ": " + mismatchMsg);
                        return;
                    }
                    rawPendingSmali.put(cls, rr.text());
                    failedRefClasses.add(cls + " (Saved as raw): " + mismatchMsg);
                } else {
                    assembledDefs.put(targetName, newDef);
                }
            } catch (Exception asmEx) {
                String msg = asmEx.getMessage() != null ? asmEx.getMessage() : asmEx.toString();
                if (isRenamedTarget) {
                    targetErrors.add(cls + ": " + msg);
                    return;
                }
                rawPendingSmali.put(cls, rr.text());
                failedRefClasses.add(cls + " (Saved as raw): " + msg);
            }
            totalReplaced.addAndGet(rr.replacements());
            affectedClasses.incrementAndGet();
            if (openSmaliTabClasses.contains(cls)) {
                updatedTabsSmali.put(cls, rr.text());
            }
        } catch (Exception e) {
            String msg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
            if (isRenamedTarget) {
                targetErrors.add(cls + ": " + msg);
            } else {
                failedRefClasses.add(cls + ": " + msg);
            }
        }
    }
}
