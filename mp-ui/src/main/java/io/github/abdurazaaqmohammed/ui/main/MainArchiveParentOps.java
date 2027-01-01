package io.github.abdurazaaqmohammed.ui.main;

import android.content.Intent;

import io.github.abdurazaaqmohammed.feature.apk.ApkPermissionAnalysis;
import io.github.abdurazaaqmohammed.ui.viewer.elf.SOEditorActivity;
import io.github.abdurazaaqmohammed.util.archive.ArchiveParent;

import java.io.File;

final class MainArchiveParentOps {
    private final MainActivity main;

    MainArchiveParentOps(MainActivity activity) {
        this.main = activity;
    }

    ArchiveParent archiveParentOf(String stagedPath) {
        if (stagedPath == null) return null;
        try {
            return main.archiveParents.get(new File(stagedPath).getCanonicalPath());
        } catch (Exception ignored) {
            return null;
        }
    }

    android.content.Intent soEditorIntentForFile(java.io.File soFile, java.io.File originalFile,
                                                        java.io.File archive, String entry,
                                                        long functionAddress) {
        if (soFile == null) return null;
        android.content.Intent intent = new android.content.Intent(main, SOEditorActivity.class)
                .putExtra(SOEditorActivity.EXTRA_SO_PATH, soFile.getAbsolutePath())
                .putExtra(SOEditorActivity.EXTRA_ORIGINAL_PATH,
                        originalFile != null ? originalFile.getAbsolutePath() : soFile.getAbsolutePath());
        if (functionAddress != -1L) intent.putExtra(SOEditorActivity.EXTRA_FUNCTION_ADDRESS, functionAddress);
        if (archive != null) {
            intent.putExtra(SOEditorActivity.EXTRA_ZIP_PATH, archive.getAbsolutePath());
            intent.putExtra("zf", archive.getAbsolutePath());
        }
        if (entry != null) intent.putExtra(SOEditorActivity.EXTRA_ZIP_ENTRY, entry);
        return intent;
    }

    android.content.Intent arscEditorIntentForFile(android.content.Context context, String mode,
                                                          java.io.File arscFile, java.io.File apkFile,
                                                          String entryPath, String sourceFilePath) {
        if (arscFile == null || mode == null) return null;
        boolean editor = io.github.abdurazaaqmohammed.re.api.ReContract.ARSC_MODE_EDITOR.equals(mode);
        // Plus / querier stay in ArscEditorPlusActivity (legacy DexTools
        // behavior); callers route translate through arscTranslationIntent.
        android.content.Intent intent = new android.content.Intent(context,
                editor ? io.github.abdurazaaqmohammed.ui.apk.ArscEditorActivity.class
                        : io.github.abdurazaaqmohammed.ui.apk.ArscEditorPlusActivity.class)
                .putExtra("path", arscFile.getAbsolutePath())
                .putExtra("apkPath", apkFile == null ? null : apkFile.getAbsolutePath())
                .putExtra("zipEntryPath", entryPath)
                .putExtra("arscMode", mode);
        if (apkFile == null && sourceFilePath != null) {
            intent.putExtra("sourceFilePath", sourceFilePath);
        }
        return intent;
    }

    public void noteArchiveParent(File staged, File outer, String entryPath) {
        if (staged == null || outer == null || entryPath == null) return;
        try {
            main.archiveParents.put(staged.getCanonicalPath(), new ArchiveParent(outer, entryPath));
        } catch (Exception ignored) {
        }
    }

    public Intent nativeReIntentForFile(java.io.File file, java.io.File originalFile,
                                                        java.io.File archive, String entry) {
        return io.github.abdurazaaqmohammed.ui.viewer.elf.NativeReActivity.intent(main, file, originalFile, archive, entry);
    }

    public String resolvePermissionShortComment(String permission) {
        if (permission == null) return null;
        return ApkPermissionAnalysis.resolveShortComment(main, permission);
    }
}