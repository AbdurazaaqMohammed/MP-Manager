package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import android.content.Context;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import androidx.appcompat.app.AlertDialog;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.smali2.Smali;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.editor.dex.SharedSmaliUtils;
import io.github.abdurazaaqmohammed.domain.editor.dex.SmaliImportRules;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog;
import io.github.abdurazaaqmohammed.ui.editor.dex.model.TreeNode;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import java.util.List;
import java.util.concurrent.Future;

class DexAddClassController {
    private final DexEditorActivity activity;

    DexAddClassController(DexEditorActivity activity) {
        this.activity = activity;
    }

    public void showAddClassDialog(TreeNode node) {
        String defaultPkg = "";
        if (node != null) {
            String full = node.getFullName();
            if (node.isDirectory()) {
                defaultPkg = full.replace('/', '.');
            } else if (node.getParent() != null && node.getParent().getFullName() != null) {
                defaultPkg = node.getParent().getFullName().replace('/', '.');
            } else {
                int lastSlash = full.lastIndexOf('/');
                if (lastSlash > 0) defaultPkg = full.substring(0, lastSlash).replace('/', '.');
            }
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();

        LinearLayout layout = new LinearLayout(dialogContext);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * activity.getResources().getDisplayMetrics().density + 0.5f);
        layout.setPadding(pad, pad / 2, pad, 0);

        TextInputLayout pkgBox = MpFields.outlinedText(dialogContext,
                activity.getString(R.string.dex_add_package_name), null, false);
        pkgBox.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        EditText etPkg = (TextInputEditText) pkgBox.getEditText();
        etPkg.setInputType(InputType.TYPE_CLASS_TEXT);
        etPkg.setText(defaultPkg);
        layout.addView(pkgBox);

        LinearLayout classRow = new LinearLayout(dialogContext);
        classRow.setOrientation(LinearLayout.HORIZONTAL);
        classRow.setGravity(Gravity.CENTER_VERTICAL);

        TextInputLayout classBox = MpFields.outlinedText(dialogContext,
                activity.getString(R.string.dex_add_class_name), null, false);
        EditText etClass = (TextInputEditText) classBox.getEditText();
        etClass.setInputType(InputType.TYPE_CLASS_TEXT);
        LinearLayout.LayoutParams boxLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
        classBox.setLayoutParams(boxLp);
        classRow.addView(classBox);

        ImageView browseBtn = new ImageView(dialogContext);
        int btnPad = (int) (12 * activity.getResources().getDisplayMetrics().density + 0.5f);
        browseBtn.setPadding(btnPad, btnPad, btnPad, btnPad);
        browseBtn.setImageResource(R.drawable.folder_24px);
        TypedValue outValue = new TypedValue();
        dialogContext.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, outValue, true);
        browseBtn.setBackgroundResource(outValue.resourceId);
        browseBtn.setContentDescription(activity.getString(R.string.dex_browse_smali));

        AlertDialog[] addDialogHolder = new AlertDialog[1];
        browseBtn.setOnClickListener(v -> {
            FilePickerDialog.Properties props = new FilePickerDialog.Properties();
            props.selection_type = FilePickerDialog.FILE_AND_DIR_SELECT;
            props.selection_mode = FilePickerDialog.MULTI_MODE;
            props.extensions = new String[]{".smali", ".zip", ".apk", ".jar"};
            props.preferenceKey = "dex_add_browse";
            FilePickerDialog picker = new FilePickerDialog(activity, props);
            picker.setTitle(activity.getString(R.string.dex_select_smali_title));
            picker.setDialogSelectionListener(files -> {
                if (files == null || files.length == 0) return;
                if (addDialogHolder[0] != null && addDialogHolder[0].isShowing()) {
                    addDialogHolder[0].dismiss();
                }
                String currentPkg = etPkg.getText() != null ? etPkg.getText().toString().trim() : "";
                activity.importSmaliFiles(files, currentPkg);
            });
            picker.show();
        });
        classRow.addView(browseBtn);

        layout.addView(classRow);

        addDialogHolder[0] = DialogUtil.showStyled(builder
                .setTitle(R.string.add)
                .setView(layout)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    String pkg = etPkg.getText() != null ? etPkg.getText().toString().trim() : "";
                    String cls = etClass.getText() != null ? etClass.getText().toString().trim() : "";
                    if (cls.isEmpty()) {
                        MpFeedback.show(activity, activity.getString(R.string.dex_class_name_empty), null);
                        return;
                    }
                    if (cls.endsWith(".smali")) cls = cls.substring(0, cls.length() - 6);
                    String fullPath = pkg.isEmpty() ? cls : pkg.replace('.', '/') + "/" + cls;
                    createAndSaveNewClass(fullPath, cls);
                }));
    }

    private void createAndSaveNewClass(String fullPath, String simpleName) {
        createAndSaveNewClass(fullPath, simpleName, null);
    }

    private void createAndSaveNewClass(String fullPath, String simpleName, String customSmali) {
        String smali;
        if (customSmali != null && !customSmali.trim().isEmpty()) {
            smali = customSmali;
        } else {
            smali = ".class public L" + fullPath + ";\n"
                    + ".super Ljava/lang/Object;\n"
                    + ".source \"" + simpleName + ".java\"\n\n"
                    + "# direct methods\n"
                    + ".method public constructor <init>()V\n"
                    + "    .registers 1\n\n"
                    + "    invoke-direct {p0}, Ljava/lang/Object;-><init>()V\n"
                    + "    return-void\n"
                    + ".end method\n";
        }
        final ProgressManager pm = new ProgressManager(activity, true)
                .setOperation(R.string.dex_adding_class)
                .setText(activity.getString(R.string.dex_adding_class))
                .setCancellable(true)
                .setHideable(false)
                .show();
        activity.progressDialog = pm;
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                pm.control().checkpoint();
                int targetVer = activity.dexVersion > 0 ? activity.dexVersion : (activity.classTree != null ? activity.classTree.getOpenedDexVersion() : 35);
                if (targetVer <= 0) targetVer = 35;
                ClassDef def = Smali.assemble(smali, SharedSmaliUtils.ASSEMBLE_OPTIONS, targetVer);
                pm.control().checkpoint();
                activity.classTree.saveClassDef(def);
                pm.control().checkpoint();
                String actualClass = fullPath;
                String type = def.getType();
                if (SmaliImportRules.defaultInstance.isDexTypeDescriptor(type)) {
                    actualClass = type.substring(1, type.length() - 1);
                }
                final String classToOpen = actualClass;
                final List<TreeNode> roots = activity.classTree.buildFullTree();
                pm.control().checkpoint();
                final List<TreeNode> modified = activity.classTree.buildEditedFullTree();
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    activity.treeRoots.clear();
                    activity.treeRoots.addAll(roots);
                    activity.modifiedNodes.clear();
                    activity.modifiedNodes.addAll(modified);
                    activity.needsModifiedTreeRebuild = false;
                    activity.needsExplorerRefresh = true;
                    activity.isChanged = true;
                    activity.refreshExplorerPage(0);
                    activity.refreshExplorerPage(1);
                    activity.tabsAdapter.notifyDataSetChanged();
                    activity.openClass(classToOpen);
                });
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e) || pm.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(activity, () ->
                            MpFeedback.show(activity, activity.getString(R.string.cancelled), null));
                } else {
                    AppExecutors.runOnUiIfAlive(activity, () ->
                            activity.showErrorDialog(e.getMessage() != null ? e.getMessage() : e.toString()));
                }
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }
}
