package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import android.content.Context;
import android.content.Intent;

import java.io.File;
import java.util.ArrayList;

import androidx.annotation.Nullable;

import io.github.abdurazaaqmohammed.re.api.EditorNavigation;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;

/** Default DEX editor navigation port backed by the DEX editor activities. */
public final class DefaultEditorNavigation implements EditorNavigation {

    @Override
    @Nullable
    public Intent dexEditorIntent(Context context, int theme, ArrayList<String> dexPaths,
            @Nullable Integer openTab, @Nullable File zipFile, @Nullable String zipEntryPath,
            boolean javaMode) {
        Intent intent = new Intent(context, DexEditorActivity.class)
                .putExtra("theme", theme)
                .putStringArrayListExtra("SelectedDexFiles", dexPaths);
        if (openTab != null) intent.putExtra("openTab", openTab);
        if (javaMode) intent.putExtra("java_mode", true);
        if (zipFile != null) {
            intent.putExtra("zipFilePath", zipFile.getAbsolutePath());
            if (zipEntryPath != null) intent.putExtra("zipEntryPath", zipEntryPath);
        }
        return intent;
    }

    @Override
    @Nullable
    public Intent dexTranslationIntent(Context context, int theme, ArrayList<String> dexPaths,
            @Nullable File zipFile, @Nullable String zipEntryPath) {
        Intent intent = new Intent(context, TranslationModeActivity.class)
                .putExtra("theme", theme)
                .putStringArrayListExtra("SelectedDexFiles", dexPaths);
        if (zipFile != null) {
            intent.putExtra("zipFilePath", zipFile.getAbsolutePath());
            if (zipEntryPath != null) intent.putExtra("zipEntryPath", zipEntryPath);
        }
        return intent;
    }

    @Override
    @Nullable
    public Intent arscTranslationModeIntent(Context context, File arscFile, String packageName,
            @Nullable String qualifiers, @Nullable String title, long sessionId,
            @Nullable File apkFile, @Nullable String zipEntryPath) {
        Intent intent = new Intent(context, TranslationModeActivity.class);
        intent.putExtra(TranslationModeActivity.EXTRA_ARSC_FILE, arscFile.getAbsolutePath());
        intent.putExtra(TranslationModeActivity.EXTRA_ARSC_PACKAGE, packageName);
        intent.putExtra(TranslationModeActivity.EXTRA_ARSC_QUALIFIERS, qualifiers);
        intent.putExtra(TranslationModeActivity.EXTRA_ARSC_TITLE, title);
        intent.putExtra(TranslationModeActivity.EXTRA_ARSC_SESSION_ID, sessionId);
        if (apkFile != null) intent.putExtra("zipFilePath", apkFile.getAbsolutePath());
        if (zipEntryPath != null) intent.putExtra("zipEntryPath", zipEntryPath);
        return intent;
    }

    @Override
    @Nullable
    public Intent apkXmlTranslationIntent(Context context, File apkFile) {
        return new Intent(context, TranslationModeActivity.class)
                .putExtra(TranslationModeActivity.EXTRA_APK_XML_FILE, apkFile.getAbsolutePath());
    }

    @Override
    @Nullable
    public Intent dexEditorSwitchIntent(Context context, ArrayList<String> dexPaths,
            @Nullable String scopeKey, @Nullable File zipFile, @Nullable String zipEntryPath) {
        Intent intent = new Intent(context, DexEditorActivity.class)
                .putStringArrayListExtra("SelectedDexFiles", dexPaths)
                .putExtra(MinimizedEditors.EXTRA_SWITCH_SCOPE_KEY, scopeKey);
        if (zipFile != null) {
            intent.putExtra("zipFilePath", zipFile.getAbsolutePath());
            intent.putExtra("apkPath", zipFile.getAbsolutePath());
        }
        if (zipEntryPath != null) {
            intent.putExtra("zipEntryPath", zipEntryPath);
        }
        return intent;
    }

    @Override
    public Class<? extends android.app.Activity> dexEditorActivityClass() {
        return DexEditorActivity.class;
    }
}
