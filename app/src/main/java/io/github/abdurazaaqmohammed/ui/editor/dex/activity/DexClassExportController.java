package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import android.os.Build;
import android.os.Environment;
import android.text.TextUtils;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.File;
import java.util.concurrent.Future;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog;
import io.github.abdurazaaqmohammed.ui.editor.dex.activity.DexEditorActivity.EditorTab;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.Smali2Java;
import io.github.abdurazaaqmohammed.domain.editor.dex.ClassExportRules;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.Notify_MT;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Displays the class export flow. */
public final class DexClassExportController {
    private DexClassExportController() {}

    public static void export(DexEditorActivity activity, EditorTab tab,
                              String code, boolean asJava) {
        if (activity.isFinishing() || activity.isDestroyed() || tab.type == 2) return;
        if (asJava && tab.type == 0) {
            if (Build.VERSION.SDK_INT <= 23) {
                MpFeedback.show(activity, activity.getString(R.string.export_java_requires_android_7), null);
                return;
            }
            final String defaultName = buildExportFileName(tab, ".java", false);
            final ProgressManager pd = new ProgressManager(activity, true)
                    .setOperation(R.string.decompiling)
                    .setText(activity.getString(R.string.decompiling))
                    .setCancellable(true)
                    .setHideable(false)
                    .show();
            Future<?> task = AppExecutors.io().submit(() -> {
                try {
                    final String java = Smali2Java.translate(code, activity.dexVersion);
                    if (pd.isCancelling() || Thread.currentThread().isInterrupted()) return;
                    AppExecutors.runOnUiIfAlive(activity, () -> {
                        if (pd.isCancelling()) return;
                        promptExportCurrentTabFile(activity, defaultName, ".java", java != null ? java : "");
                    });
                } catch (final Exception e) {
                    if (pd.isCancelling() || Thread.currentThread().isInterrupted()
                            || TransferCancelledException.isCancellation(e)) return;
                    AppExecutors.runOnUiIfAlive(activity, () ->
                            Notify_MT.Notify(activity, activity.getString(R.string.error),
                                    e.toString(), activity.getString(R.string.close)));
                } finally {
                    pd.onFinished();
                    pd.dismiss();
                }
            });
            pd.bindFuture(task);
            return;
        }

        boolean isJavaTab = tab.type == 1;
        String ext = isJavaTab ? ".java" : ".smali";
        String defaultName = buildExportFileName(tab, ext, isJavaTab);
        promptExportCurrentTabFile(activity, defaultName, ext, code);
    }

    private static String buildExportFileName(EditorTab tab, String ext, boolean includeMethodSuffix) {
        return ClassExportRules.defaultInstance.fileName(tab.className, tab.title,
                includeMethodSuffix ? tab.javaMethodName : null, ext);
    }

    private static void promptExportCurrentTabFile(DexEditorActivity activity, String defaultName, String ext, String content) {
        final String safeContent = content != null ? content : "";
        FilePickerDialog.Properties props = new FilePickerDialog.Properties();
        props.selection_mode = FilePickerDialog.SINGLE_MODE;
        props.selection_type = FilePickerDialog.DIR_SELECT;
        props.root = Environment.getExternalStorageDirectory();
        props.offset = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        props.preferenceKey = "dex_export";
        props.allowFileNameInput = true;
        props.defaultFileName = defaultName;
        props.requiredExtension = ext;
        FilePickerDialog picker = new FilePickerDialog(activity, props);
        picker.setTitle(activity.getString(R.string.export));
        picker.setDialogSelectionListener(files -> {
            if (files == null || files.length == 0 || TextUtils.isEmpty(files[0])) return;
            File target = new File(files[0]);
            if (target.isDirectory()) {
                Notify_MT.Notify(activity, activity.getString(R.string.error),
                        activity.getString(R.string.export_target_is_directory, target.getName()),
                        activity.getString(R.string.close));
                return;
            }
            if (target.exists()) {
                MaterialAlertDialogBuilder confirm = BaseDialog.builder(activity)
                        .setTitle(R.string.translation_export_overwrite_title)
                        .setMessage(activity.getString(R.string.translation_export_overwrite_msg, target.getName()))
                        .setPositiveButton(R.string.editor_overwrite,
                                (d, w) -> writeExportedClassFile(activity, target, safeContent))
                        .setNegativeButton(android.R.string.cancel, null);
                AlertDialog alert = DialogUtil.showHorizontal(confirm);
                AppFont.applyTo(alert.findViewById(androidx.appcompat.R.id.alertTitle));
                AppFont.applyTo(alert.findViewById(android.R.id.message));
                AppFont.applyTo(alert.getButton(AlertDialog.BUTTON_POSITIVE));
                AppFont.applyTo(alert.getButton(AlertDialog.BUTTON_NEGATIVE));
            } else {
                writeExportedClassFile(activity, target, safeContent);
            }
        });
        picker.show();
    }

    private static void writeExportedClassFile(DexEditorActivity activity, File target, String content) {
        AppExecutors.io().execute(() -> {
            try {
                ServiceLocator.get().classExport().write(target, content);
                AppExecutors.runOnUiIfAlive(activity, () ->
                        MpFeedback.show(activity,
                                activity.getString(R.string.exported_to_X, target.getAbsolutePath()), null));
            } catch (final Exception e) {
                AppExecutors.runOnUiIfAlive(activity, () ->
                        Notify_MT.Notify(activity, activity.getString(R.string.error),
                                e.getMessage() != null ? e.getMessage() : e.toString(),
                                activity.getString(R.string.close)));
            }
        });
    }

}
