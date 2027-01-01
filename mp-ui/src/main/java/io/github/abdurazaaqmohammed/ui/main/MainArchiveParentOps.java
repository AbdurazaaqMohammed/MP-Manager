package io.github.abdurazaaqmohammed.ui.main;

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
}