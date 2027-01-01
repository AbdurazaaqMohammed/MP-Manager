package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Future;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import com.android.tools.smali.dexlib2.iface.ClassDef;

import io.github.abdurazaaqmohammed.MPManager.R;
import com.android.tools.smali.smali2.Smali;
import io.github.abdurazaaqmohammed.domain.editor.dex.DexSaveRules;
import io.github.abdurazaaqmohammed.domain.editor.dex.SharedSmaliUtils;
import io.github.abdurazaaqmohammed.domain.editor.dex.SmaliImportRules;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.editor.dex.model.TreeNode;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Smali import cluster: file collection plus the background import worker. */
final class DexSmaliImportController {

    private DexSmaliImportController() {
    }

    private static class ImportItem {
        final File file;
        final String relativePath; // e.g. "myfolder/sub/Hello" (without .smali)

        ImportItem(File file, String relativePath) {
            this.file = file;
            this.relativePath = relativePath;
        }
    }

    private static void collectImportFiles(DexEditorActivity activity, File f, String basePrefix, List<ImportItem> out) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) {
                String nextPrefix = (basePrefix == null || basePrefix.isEmpty()) ? f.getName() : basePrefix + "/" + f.getName();
                for (File child : children) {
                    collectImportFiles(activity, child, nextPrefix, out);
                }
            }
        } else if (f.isFile()) {
            String lower = f.getName().toLowerCase(Locale.ROOT);
            if (lower.endsWith(".smali")) {
                String simpleName = f.getName().substring(0, f.getName().length() - 6);
                String rel = (basePrefix == null || basePrefix.isEmpty()) ? simpleName : basePrefix + "/" + simpleName;
                out.add(new ImportItem(f, rel));
            } else if (lower.endsWith(".zip") || lower.endsWith(".apk") || lower.endsWith(".jar")) {
                try (ZipFile zf = new ZipFile(f)) {
                    Enumeration<? extends ZipEntry> en = zf.entries();
                    File tempDexDir = new File(activity.getCacheDir(), "dex_import_" + System.currentTimeMillis());
                    tempDexDir.mkdirs();
                    while (en.hasMoreElements()) {
                        ZipEntry ze = en.nextElement();
                        String entryName = ze.getName();
                        if (!ze.isDirectory() && entryName.toLowerCase(Locale.ROOT).endsWith(".smali")) {
                            File target = new File(tempDexDir, entryName);
                            File parent = target.getParentFile();
                            if (parent != null && !parent.exists()) parent.mkdirs();
                            try (InputStream is = zf.getInputStream(ze);
                                 FileOutputStream fos = new FileOutputStream(target)) {
                                FileUtils.copyFile(is, fos);
                            }
                            String smaliPath = entryName.substring(0, entryName.length() - 6);
                            out.add(new ImportItem(target, smaliPath));
                        }
                    }
                } catch (Exception ignored) {
                }
            }
        }
    }

    static void importSmaliFiles(DexEditorActivity activity, String[] filePaths, String targetPkg) {
        final ProgressManager pm = new ProgressManager(activity, false)
                .setOperation(R.string.importing)
                .setText(activity.getString(R.string.importing))
                .setCancellable(true)
                .setHideable(false)
                .show();
        activity.progressDialog = pm;
        Future<?> future = AppExecutors.io().submit(() -> {
            int imported = 0;
            String firstImportedClass = null;
            try {
                int targetVer = DexSaveRules.defaultInstance.resolveTargetVersion(activity.dexVersion, activity.classTree != null,
                        activity.classTree != null ? activity.classTree.getOpenedDexVersion() : 0);
                List<ImportItem> filesToProcess = new ArrayList<>();
                for (String path : filePaths) {
                    if (pm.isCancelling()) break;
                    collectImportFiles(activity, new File(path), "", filesToProcess);
                }
                int total = filesToProcess.size();
                pm.setProgress(0, Math.max(1, total));
                for (int idx = 0; idx < total; idx++) {
                    if (pm.isCancelling()) break;
                    ImportItem item = filesToProcess.get(idx);
                    File f = item.file;
                    pm.setFile(f.getName());
                    String relPath = item.relativePath;
                    String code = DexEditorActivityMergeHelper.readTextQuiet(f);
                    if (code == null || code.trim().isEmpty()) {
                        pm.setProgress(idx + 1, Math.max(1, total));
                        continue;
                    }

                    String cleanPkg = DexSaveRules.defaultInstance.normalizeTargetPackage(targetPkg);

                    String desiredPath = DexSaveRules.defaultInstance.computeDesiredPath(cleanPkg, relPath);

                    // Check existing .class definition
                    Matcher m = Pattern.compile("(?m)^\\.class\\s+(.*?)(L[^;\\s]+;)").matcher(code);
                    if (m.find()) {
                        String originalType = m.group(2); // e.g. "La0;"
                        if (!cleanPkg.isEmpty()) {
                            String newType = "L" + desiredPath + ";";
                            code = code.replace(originalType, newType);
                        }
                    } else {
                        code = ".class public L" + desiredPath + ";\n.super Ljava/lang/Object;\n\n" + code;
                    }

                    ClassDef def = Smali.assemble(code, SharedSmaliUtils.ASSEMBLE_OPTIONS, targetVer);
                    activity.classTree.saveClassDef(def);

                    String finalClassName = desiredPath;
                    String type = def.getType();
                    if (SmaliImportRules.defaultInstance.isDexTypeDescriptor(type)) {
                        finalClassName = type.substring(1, type.length() - 1);
                    }
                    activity.classTree.getPendingSmaliMap().put(finalClassName, code);

                    if (firstImportedClass == null) {
                        firstImportedClass = finalClassName;
                    }
                    imported++;
                    pm.setProgress(idx + 1, Math.max(1, total));
                }
                final boolean cancelled = pm.isCancelling();
                final int totalImported = imported;
                final String classToOpen = firstImportedClass;
                if (cancelled && totalImported == 0) {
                    AppExecutors.runOnUiIfAlive(activity, () ->
                            MpFeedback.show(activity, activity.getString(R.string.cancelled), null));
                    return;
                }
                final List<TreeNode> roots = activity.classTree.buildFullTree();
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
                    MpFeedback.show(activity,
                            cancelled ? activity.getString(R.string.cancelled) : "Imported " + totalImported + " class(es)",
                            null);
                    if (!cancelled && classToOpen != null) {
                        activity.openClass(classToOpen);
                    }
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(activity, () ->
                        activity.showErrorDialog(e.getMessage() != null ? e.getMessage() : e.toString()));
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }
}
