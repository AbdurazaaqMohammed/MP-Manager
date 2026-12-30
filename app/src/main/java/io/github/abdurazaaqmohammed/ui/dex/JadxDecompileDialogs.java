package io.github.abdurazaaqmohammed.ui.dex;

import android.app.Activity;

import androidx.annotation.StringRes;
import androidx.appcompat.app.AppCompatActivity;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Future;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.re.api.DexDecompiler;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.SafePath;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;

/**
 * Decompile options dialog and the dex export flow for the jadx engine.
 * The dialog offers java mode, zip export, and directory export.
 * Feedback anchors at the host bottom bar through MpFeedback.
 * The batch decompile runs through the re.api DexDecompiler port.
 */
public final class JadxDecompileDialogs {

    private JadxDecompileDialogs() {}

    // Anchored at the host bottom bar when the host has one (MainActivity);
    // hosts without one fall through to MpFeedback's unanchored path.
    private static void feedback(Activity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }


    private static void feedback(Activity activity, @StringRes int messageRes) {
        feedback(activity, activity.getString(messageRes));
    }

    public static void promptDecompileAction(Activity activity, List<File> dexFiles, File zipFile,
                                             String baseName, Runnable onBrowseJava) {
        if (activity == null || activity.isFinishing()) return;
        String[] options = {
                activity.getString(R.string.open_in_java_mode),
                activity.getString(R.string.export_as_zip),
                activity.getString(R.string.export_to_directory)
        };

        DialogUtil.applyAppFont(DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(activity.getString(R.string.decompile_to_java_jadx))
                .setItems(options, (dialog, which) -> {
                    dialog.dismiss();
                    if (which == 0) {
                        if (onBrowseJava != null) onBrowseJava.run();
                    } else if (which == 1) {
                        File parent = zipFile != null ? zipFile.getParentFile()
                                : (dexFiles != null && !dexFiles.isEmpty() ? dexFiles.get(0).getParentFile() : null);
                        if (parent == null || !parent.canWrite()) {
                            parent = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS);
                        }
                        File targetZip = FileUtils.getUnusedFile(new File(parent, baseName + "_java.zip"));
                        exportDexFiles(activity, dexFiles, targetZip, true);
                    } else if (which == 2) {
                        File parent = zipFile != null ? zipFile.getParentFile()
                                : (dexFiles != null && !dexFiles.isEmpty() ? dexFiles.get(0).getParentFile() : null);
                        if (parent == null || !parent.canWrite()) {
                            parent = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS);
                        }
                        File targetDir = FileUtils.getUnusedFile(new File(parent, baseName + "_java"));
                        exportDexFiles(activity, dexFiles, targetDir, false);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)));
    }

    public static void exportDexFiles(Activity activity, List<File> dexFiles, File target, boolean asZip) {
        if (dexFiles == null || dexFiles.isEmpty() || target == null) return;
        ProgressManager pm = (activity instanceof AppCompatActivity) ? new ProgressManager((AppCompatActivity) activity, true) : null;
        if (pm != null) {
            pm.setControllable(true);
            pm.show();
            pm.setText(activity.getString(R.string.decompiling));
        }

        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                DexDecompiler.CancellationCheck cancelled = () -> pm != null && pm.isCancelling();
                Runnable checkpoint = pm != null ? pm.control()::checkpoint : null;
                DexDecompiler decompiler = ReGatewayHolder.gateway().dexDecompiler();
                DexDecompiler.BatchResult result;
                if (asZip) {
                    File parent = target.getParentFile();
                    if (parent != null && !parent.exists()) parent.mkdirs();
                    Set<String> addedEntries = new HashSet<>();
                    try (ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(target), 131072))) {
                        ZipEntry man = new ZipEntry("META-INF/MANIFEST.MF");
                        zos.putNextEntry(man);
                        zos.write("Manifest-Version: 1.0\nCreated-By: MP Manager (JADX)\n".getBytes(StandardCharsets.UTF_8));
                        zos.closeEntry();

                        result = decompiler.decompileAll(dexFiles, (entryName, code, completed, total) -> {
                            if (addedEntries.add(entryName)) {
                                ZipEntry ze = new ZipEntry(entryName);
                                zos.putNextEntry(ze);
                                zos.write(code.getBytes(StandardCharsets.UTF_8));
                                zos.closeEntry();
                            }
                            if (pm != null && (completed % 15 == 0 || completed == total)) {
                                pm.setProgress(completed, total);
                            }
                        }, cancelled, checkpoint);
                    }
                    if (result.cancelled || result.totalClasses == 0 || result.exportedCount == 0) {
                        //noinspection ResultOfMethodCallIgnored
                        target.delete();
                    }
                } else {
                    if (!target.exists()) target.mkdirs();
                    result = decompiler.decompileAll(dexFiles, (entryName, code, completed, total) -> {
                        File javaFile = SafePath.resolveSafeChild(target, entryName);
                        File parent = javaFile.getParentFile();
                        if (parent != null && !parent.exists()) parent.mkdirs();
                        try (FileOutputStream fos = new FileOutputStream(javaFile)) {
                            fos.write(code.getBytes(StandardCharsets.UTF_8));
                        }
                        if (pm != null && (completed % 15 == 0 || completed == total)) {
                            pm.setProgress(completed, total);
                        }
                    }, cancelled, checkpoint);
                    if (result.cancelled || result.totalClasses == 0 || result.exportedCount == 0) {
                        FileUtils.deleteTree(target, null);
                    }
                }

                if (result.cancelled) {
                    AppExecutors.runOnUiIfAlive(activity, () -> feedback(activity, R.string.cancelled));
                    return;
                }
                if (result.totalClasses == 0) {
                    AppExecutors.runOnUiIfAlive(activity, () -> feedback(activity, R.string.dex_browser_no_classes));
                    return;
                }
                if (result.exportedCount == 0) {
                    throw new IOException("No classes decompiled (failed: " + result.failedCount + ")", result.firstError);
                }

                AppExecutors.runOnUiIfAlive(activity, () -> {
                    feedback(activity, activity.getString(R.string.java_saved_to, target.getName()));
                    if (activity instanceof io.github.abdurazaaqmohammed.re.api.ReHost) {
                        ((io.github.abdurazaaqmohammed.re.api.ReHost) activity).refreshPaneAfterChange(true, null);
                    }
                });
            } catch (Exception | LinkageError e) {
                FileUtils.deleteTree(target, null);
                AppExecutors.runOnUiIfAlive(activity, () -> new ErrorUtil(activity).showError(e));
            } finally {
                if (pm != null) {
                    pm.onFinished();
                    pm.dismiss();
                }
            }
        });
        if (pm != null) pm.bindFuture(future);
    }

    /**
     * Returns a child of the target directory for a delivered entry name.
     * The engine sanitizes each entry name before delivery. This check
     * contains the write inside the target. It throws IOException on an
     * escape path.
     */
}
