package io.github.abdurazaaqmohammed.re.dex;

import android.app.Activity;

import androidx.annotation.StringRes;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.Future;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.re.api.ReHost;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import jadx.api.JadxDecompiler;
import jadx.api.JavaClass;

/**
 * Batch JADX decompilation helpers for DEX/APK export.
 *
 * <p>Android-safe JADX args, ART plugin-load recovery, and Zip-Slip path sanitization patterns
 * adapted from OpenManager (GPL-3.0, uamo11/OpenManager).</p>
 */

public final class JadxDecompileHelper {

    private JadxDecompileHelper() {}

    // Anchored at the host bottom bar when the host has one (MainActivity);
    // hosts without one fall through to MpFeedback's unanchored path.
    private static void feedback(Activity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    private static void applyDialogChrome(androidx.appcompat.app.AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEUTRAL));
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

        applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(activity)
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

    public interface ClassExportConsumer {
        void accept(String sanitizedRelativePath, String javaSource, int completed, int total) throws IOException;
    }

    public interface CancellationCheck {
        boolean isCancelled();
    }

    public static final class BatchResult {
        public final int totalClasses;
        public final int exportedCount;
        public final int failedCount;
        public final boolean cancelled;
        public final Throwable firstError;

        public BatchResult(int totalClasses, int exportedCount, boolean cancelled) {
            this(totalClasses, exportedCount, 0, cancelled, null);
        }

        public BatchResult(int totalClasses, int exportedCount, int failedCount, boolean cancelled) {
            this(totalClasses, exportedCount, failedCount, cancelled, null);
        }

        public BatchResult(int totalClasses, int exportedCount, int failedCount, boolean cancelled, Throwable firstError) {
            this.totalClasses = totalClasses;
            this.exportedCount = exportedCount;
            this.failedCount = failedCount;
            this.cancelled = cancelled;
            this.firstError = firstError;
        }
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
                CancellationCheck cancelled = () -> pm != null && pm.isCancelling();
                Runnable checkpoint = pm != null ? pm.control()::checkpoint : null;
                BatchResult result;
                if (asZip) {
                    File parent = target.getParentFile();
                    if (parent != null && !parent.exists()) parent.mkdirs();
                    Set<String> addedEntries = new HashSet<>();
                    try (ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(target), 131072))) {
                        ZipEntry man = new ZipEntry("META-INF/MANIFEST.MF");
                        zos.putNextEntry(man);
                        zos.write("Manifest-Version: 1.0\nCreated-By: MP Manager (JADX)\n".getBytes(StandardCharsets.UTF_8));
                        zos.closeEntry();

                        result = decompileAllTo(dexFiles, (entryName, code, completed, total) -> {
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
                    result = decompileAllTo(dexFiles, (entryName, code, completed, total) -> {
                        File javaFile = resolveSafeChild(target, entryName);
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
                        deleteRecursively(target);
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
                    if (activity instanceof ReHost) {
                        ((ReHost) activity).refreshPaneAfterChange(true, null);
                    }
                });
            } catch (Exception | LinkageError e) {
                deleteRecursively(target);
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

    public static BatchResult decompileAllTo(List<File> inputFiles,
                                             ClassExportConsumer consumer,
                                             CancellationCheck cancellation) throws IOException {
        return decompileAllTo(inputFiles, consumer, cancellation, null);
    }

    public static BatchResult decompileAllTo(List<File> inputFiles,
                                             ClassExportConsumer consumer,
                                             CancellationCheck cancellation,
                                             Runnable checkpoint) throws IOException {
        if (inputFiles == null || inputFiles.isEmpty()) {
            return new BatchResult(0, 0, false);
        }
        try (JadxDecompiler decompiler = openDecompiler(inputFiles)) {
            List<JavaClass> classes = decompiler.getClasses();
            int total = classes.size();
            int exported = 0;
            int failed = 0;
            Throwable firstError = null;
            for (int i = 0; i < total; i++) {
                if (cancellation != null && cancellation.isCancelled()) {
                    return new BatchResult(total, exported, failed, true, firstError);
                }
                if (checkpoint != null) {
                    try {
                        checkpoint.run();
                    } catch (CancellationException | io.github.abdurazaaqmohammed.util.io.TransferCancelledException e) {
                        return new BatchResult(total, exported, failed, true, firstError);
                    }
                }
                if (cancellation != null && cancellation.isCancelled()) {
                    return new BatchResult(total, exported, failed, true, firstError);
                }
                JavaClass cls = classes.get(i);
                try {
                    String name = cls.getFullName();
                    if (name == null || name.isEmpty()) {
                        failed++;
                        continue;
                    }
                    String code;
                    try {
                        code = JadxLoader.decompileSource(cls);
                    } catch (Exception | LinkageError e) {
                        if (firstError == null) firstError = e;
                        failed++;
                        continue;
                    }
                    consumer.accept(sanitizeRelativeSourcePath(name), code, i + 1, total);
                    exported++;
                } finally {
                    try {
                        cls.unload();
                    } catch (Exception ignored) {
                    }
                }
            }
            return new BatchResult(total, exported, failed, false, firstError);
        } catch (CancellationException e) {
            return new BatchResult(0, 0, 0, true);
        }
    }

    public static JadxDecompiler openDecompiler(List<File> inputFiles) {
        return JadxLoader.openDecompiler(inputFiles);
    }

    public static void deleteRecursively(File target) {
        FileUtils.deleteTree(target, null);
    }

    public static String sanitizeRelativeSourcePath(String rawClassName) {
        if (rawClassName == null || rawClassName.trim().isEmpty()) {
            return "UnknownClass.java";
        }
        String normalized = rawClassName.trim();
        if (normalized.startsWith("L") && normalized.endsWith(";") && normalized.length() > 2) {
            normalized = normalized.substring(1, normalized.length() - 1);
        }
        if (normalized.endsWith(".java")) {
            normalized = normalized.substring(0, normalized.length() - 5);
        }
        String replaced = normalized.replace('\\', '/').replace('.', '/');
        String[] rawSegments = replaced.split("/");
        List<String> safeSegments = new ArrayList<>(rawSegments.length);
        for (String seg : rawSegments) {
            if (seg == null) continue;
            StringBuilder clean = new StringBuilder(seg.length());
            for (int k = 0; k < seg.length(); k++) {
                char c = seg.charAt(k);
                if (c == '\0' || c == ':' || c == '*' || c == '?' || c == '"' || c == '<' || c == '>' || c == '|') {
                    clean.append('_');
                } else {
                    clean.append(c);
                }
            }
            String s = clean.toString().trim();
            if (s.isEmpty() || ".".equals(s) || "..".equals(s)) continue;
            safeSegments.add(s);
        }
        return safeSegments.isEmpty() ? "UnknownClass.java" : String.join("/", safeSegments) + ".java";
    }

    public static File resolveSafeChild(File targetDir, String rawRelativePath) throws IOException {
        String safeRel = sanitizeRelativeSourcePath(rawRelativePath);
        File rootCanonical = targetDir.getCanonicalFile();
        File resolved = new File(rootCanonical, safeRel).getCanonicalFile();
        String rootPath = rootCanonical.getPath();
        String prefix = rootPath.endsWith(File.separator) ? rootPath : rootPath + File.separator;
        if (!resolved.getPath().startsWith(prefix)) {
            throw new IOException("Blocked unsafe output path: " + rawRelativePath);
        }
        return resolved;
    }
}
