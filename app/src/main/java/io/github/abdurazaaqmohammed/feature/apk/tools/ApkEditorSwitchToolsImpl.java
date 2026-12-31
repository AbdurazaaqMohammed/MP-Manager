package io.github.abdurazaaqmohammed.feature.apk.tools;

import android.content.Intent;

import io.github.abdurazaaqmohammed.feature.apk.ApkEditorSwitchTargets;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkEditorSwitchTarget;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkEditorSwitchTools;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Resolves companion editor targets through the switcher rules without launching screens. */
public final class ApkEditorSwitchToolsImpl implements ApkEditorSwitchTools {

    public ApkEditorSwitchToolsImpl() {
    }

    public ApkEditorSwitchToolsImpl(android.content.Context context) {
    }

    @Override
    public ApkEditorSwitchTarget resolveArscFromDex(List<String> dexPaths, String zipFilePath, String apkPath) {
        Intent intent = new Intent();
        if (dexPaths != null) intent.putStringArrayListExtra("SelectedDexFiles", new ArrayList<>(dexPaths));
        if (zipFilePath != null) intent.putExtra("zipFilePath", zipFilePath);
        if (apkPath != null) intent.putExtra("apkPath", apkPath);
        return toDomain(ApkEditorSwitchTargets.resolveArscFromDex(intent));
    }

    @Override
    public ApkEditorSwitchTarget resolveDexFromArsc(String apkPathExtra, String zipPathExtra,
                                                   File arscFile, File apkFile) {
        Intent intent = new Intent();
        if (apkPathExtra != null) intent.putExtra("apkPath", apkPathExtra);
        if (zipPathExtra != null) intent.putExtra("zipFilePath", zipPathExtra);
        return toDomain(ApkEditorSwitchTargets.resolveDexFromArsc(intent, arscFile, apkFile));
    }

    @Override
    public List<String> dexSelectionLabels(ApkEditorSwitchTarget target) {
        if (target == null || target.dexEntryNames().isEmpty()) return Collections.emptyList();
        List<String> labels = new ArrayList<>(target.dexEntryNames().size());
        for (String entry : target.dexEntryNames()) {
            labels.add(target.archiveFile() != null ? entry : new File(entry).getName());
        }
        return Collections.unmodifiableList(labels);
    }

    private static ApkEditorSwitchTarget toDomain(ApkEditorSwitchTargets.Target t) {
        if (t == null) return null;
        return new ApkEditorSwitchTarget(t.archiveFile, t.directSiblingFile,
                new ArrayList<>(t.dexEntryNames), t.scopeKey, t.displayName);
    }
}
