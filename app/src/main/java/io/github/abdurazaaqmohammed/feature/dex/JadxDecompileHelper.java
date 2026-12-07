package io.github.abdurazaaqmohammed.feature.dex;

import android.app.Activity;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import jadx.api.JadxArgs;
import jadx.api.JadxDecompiler;
import jadx.api.JavaClass;
import jadx.api.impl.NoOpCodeCache;
import jadx.api.impl.SimpleCodeWriter;
import jadx.api.plugins.input.data.ILoadResult;
import jadx.plugins.input.dex.DexInputPlugin;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Batch JADX decompilation helpers for DEX/APK export.
 *
 * <p>Android-safe JADX args, ART plugin-load recovery, and Zip-Slip path sanitization patterns
 * adapted from OpenManager (GPL-3.0, uamo11/OpenManager).</p>
 */

public final class JadxDecompileHelper {

    private JadxDecompileHelper() {}

    public static void promptDecompileAction(Activity activity, List<File> dexFiles, File zipFile,
                                             String baseName, Runnable onBrowseJava) {
        if (activity == null || activity.isFinishing()) return;
        String[] options = {
                activity.getString(R.string.open_in_java_mode),
                activity.getString(R.string.export_as_zip),
                activity.getString(R.string.export_to_directory)
        };

        new MaterialAlertDialogBuilder(activity)
                .setTitle(activity.getString(R.string.decompile_to_java_jadx))
                .setItems(options, (dialog, which) -> {
                    dialog.dismiss();
                    if (which == 0) {
                        if (onBrowseJava != null) onBrowseJava.run();
                    } else if (which == 1) {
                        File parent = zipFile != null ? zipFile.getParentFile()
                                : (dexFiles != null && !dexFiles.isEmpty() ? dexFiles.get(0).getParentFile() : null);
                        if (parent == null) parent = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS);
                        File targetZip = FileUtils.getUnusedFile(new File(parent, baseName + "_java.zip"));
                        exportDexFiles(activity, dexFiles, targetZip, true);
                    } else if (which == 2) {
                        File parent = zipFile != null ? zipFile.getParentFile()
                                : (dexFiles != null && !dexFiles.isEmpty() ? dexFiles.get(0).getParentFile() : null);
                        if (parent == null) parent = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS);
                        File targetDir = FileUtils.getUnusedFile(new File(parent, baseName + "_java"));
                        exportDexFiles(activity, dexFiles, targetDir, false);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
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
        public final boolean cancelled;

        public BatchResult(int totalClasses, int exportedCount, boolean cancelled) {
            this.totalClasses = totalClasses;
            this.exportedCount = exportedCount;
            this.cancelled = cancelled;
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

        AppExecutors.io().execute(() -> {
            try {
                CancellationCheck cancelled = () -> pm != null && pm.isCancelling();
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
                        }, cancelled);
                    }
                    if (result.cancelled || result.totalClasses == 0) {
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
                    }, cancelled);
                }

                if (result.cancelled) {
                    AppExecutors.runOnUiIfAlive(activity, () -> {
                        if (pm != null) pm.dismiss();
                        Toast.makeText(activity, R.string.cancelled, Toast.LENGTH_SHORT).show();
                    });
                    return;
                }
                if (result.totalClasses == 0) {
                    AppExecutors.runOnUiIfAlive(activity, () -> {
                        if (pm != null) pm.dismiss();
                        Toast.makeText(activity, R.string.dex_browser_no_classes, Toast.LENGTH_SHORT).show();
                    });
                    return;
                }

                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (pm != null) pm.dismiss();
                    Toast.makeText(activity, activity.getString(R.string.java_saved_to, target.getName()), Toast.LENGTH_LONG).show();
                    if (activity instanceof MainActivity) {
                        ((MainActivity) activity).refreshPane(true);
                    }
                });
            } catch (Exception | LinkageError e) {
                if (asZip && target.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    target.delete();
                }
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (pm != null) pm.dismiss();
                    new ErrorUtil(activity).showError(e);
                });
            }
        });
    }

    public static BatchResult decompileAllTo(List<File> inputFiles,
                                             ClassExportConsumer consumer,
                                             CancellationCheck cancellation) throws IOException {
        if (inputFiles == null || inputFiles.isEmpty()) {
            return new BatchResult(0, 0, false);
        }
        try (JadxDecompiler decompiler = openDecompiler(inputFiles)) {
            List<JavaClass> classes = decompiler.getClasses();
            int total = classes.size();
            int exported = 0;
            for (int i = 0; i < total; i++) {
                if (cancellation != null && cancellation.isCancelled()) {
                    return new BatchResult(total, exported, true);
                }
                JavaClass cls = classes.get(i);
                String name = cls.getFullName();
                if (name == null || name.isEmpty()) continue;
                String relPath = sanitizeRelativeSourcePath(name);
                String code;
                try {
                    cls.decompile();
                    code = cls.getCode();
                } catch (Exception | LinkageError e) {
                    code = "// Failed to decompile " + name + ": " + e.getMessage() + "\n";
                }
                if (code == null || code.isEmpty()) {
                    code = "// Empty output for " + name + "\n";
                }
                consumer.accept(relPath, code, i + 1, total);
                exported++;
                try {
                    cls.unload();
                } catch (Exception ignored) {
                }
            }
            return new BatchResult(total, exported, false);
        } catch (CancellationException e) {
            return new BatchResult(0, 0, true);
        }
    }

    public static JadxDecompiler openDecompiler(List<File> inputFiles) {
        JadxArgs args = createAndroidSafeArgs(inputFiles);
        JadxDecompiler decompiler = new JadxDecompiler(args);
        try {
            decompiler.load();
            if (!inputFiles.isEmpty()
                    && decompiler.getClasses().isEmpty()
                    && decompiler.getPluginManager().getInputPlugins().isEmpty()) {
                ILoadResult directLoad = loadDirectDex(inputFiles);
                if (directLoad != null && !directLoad.isEmpty()) {
                    closeQuietly(decompiler);
                    JadxDecompiler recovered = new JadxDecompiler(createAndroidSafeArgs(Collections.emptyList()));
                    recovered.addCustomLoad(directLoad);
                    recovered.load();
                    return recovered;
                }
            }
            return decompiler;
        } catch (RuntimeException | LinkageError loadFailure) {
            closeQuietly(decompiler);
            ILoadResult directLoad = loadDirectDex(inputFiles);
            if (directLoad != null && !directLoad.isEmpty()) {
                JadxDecompiler recovered = new JadxDecompiler(createAndroidSafeArgs(Collections.emptyList()));
                try {
                    recovered.addCustomLoad(directLoad);
                    recovered.load();
                    return recovered;
                } catch (RuntimeException | LinkageError ignored) {
                    closeQuietly(recovered);
                }
            }
            throw loadFailure;
        }
    }

    private static JadxArgs createAndroidSafeArgs(List<File> inputFiles) {
        JadxArgs args = new JadxArgs();
        args.setInputFiles(new ArrayList<>(inputFiles));
        args.setSkipResources(true);
        args.setShowInconsistentCode(true);
        args.setThreadsCount(1);
        args.setCodeCache(NoOpCodeCache.INSTANCE);
        args.setCodeWriterProvider(SimpleCodeWriter::new);
        return args;
    }

    private static ILoadResult loadDirectDex(List<File> inputFiles) {
        try {
            List<Path> paths = new ArrayList<>(inputFiles.size());
            for (File f : inputFiles) {
                if (f != null && f.exists()) paths.add(f.toPath());
            }
            return paths.isEmpty() ? null : new DexInputPlugin().loadFiles(paths);
        } catch (Throwable ignored) {
            return null;
        }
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

    private static void closeQuietly(JadxDecompiler decompiler) {
        if (decompiler == null) return;
        try {
            decompiler.close();
        } catch (Throwable ignored) {
        }
    }
}
