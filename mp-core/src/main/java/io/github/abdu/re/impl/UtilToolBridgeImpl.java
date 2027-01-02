package io.github.abdu.re.impl;

import android.content.Context;

import com.android.tools.smali.baksmali.BaksmaliOptions;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.reandroid.apk.APKLogger;

import io.github.abdu.re.api.UtilToolBridge;
import io.github.abdu.re.apk.FastDexPatch;

import java.io.File;
import java.io.IOException;
import java.util.Map;
import java.util.Set;

/**
 * Default {@link UtilToolBridge}. Delegates to {@link FastDexPatch} and the
 * ARSC editor screens. Reads the screen names from the activity classes, so
 * classification stays in sync with the manifest components.
 */
final class UtilToolBridgeImpl implements UtilToolBridge {

    /** Same names the ARSC editor intents use as manifest components. */
    private static final String ARSC_EDITOR_CLASS = "io.github.abdu.ui.apk.ArscEditorActivity";
    private static final String ARSC_EDITOR_PLUS_CLASS = "io.github.abdu.ui.apk.ArscEditorPlusActivity";
    /** Pre-rename persisted forms. Recognition only. */
    private static final String LEGACY_ARSC_EDITOR_CLASS = "io.github.abdurazaaqmohammed.ui.apk.ArscEditorActivity";
    private static final String LEGACY_ARSC_EDITOR_PLUS_CLASS = "io.github.abdurazaaqmohammed.ui.apk.ArscEditorPlusActivity";

    @Override
    public boolean isArscEditorClassName(String className) {
        return ARSC_EDITOR_CLASS.equals(className)
                || ARSC_EDITOR_PLUS_CLASS.equals(className)
                || LEGACY_ARSC_EDITOR_CLASS.equals(className)
                || LEGACY_ARSC_EDITOR_PLUS_CLASS.equals(className);
    }

    @Override
    public BaksmaliOptions defaultBaksmaliOptions() {
        return FastDexPatch.defaultBaksmaliOptions();
    }

    @Override
    public Set<String> findClassesWithMethodCalls(DexBackedDexFile dex, String definingClass,
            Set<String> methodNames) {
        return FastDexPatch.findClassesWithMethodCalls(dex, definingClass, methodNames);
    }

    @Override
    public int detectDexApi(File inputApk, String entryName) {
        return FastDexPatch.detectDexApi(inputApk, entryName);
    }

    @Override
    public Map<String, File> disassembleClasses(Context context, DexBackedDexFile dex,
            Set<String> descriptors, File outDir, BaksmaliOptions options,
            APKLogger logger) throws IOException {
        return FastDexPatch.disassembleClasses(context, dex, descriptors, outDir, options, logger);
    }

    @Override
    public File assembleMiniDex(Context context, File smaliDir, int api, APKLogger logger)
            throws IOException {
        return FastDexPatch.assembleMiniDex(context, smaliDir, api, logger);
    }

    @Override
    public byte[] mergeDex(DexBackedDexFile orig, File miniDexFile, int api) throws IOException {
        return FastDexPatch.mergeDex(orig, miniDexFile, api);
    }

    @Override
    public byte[] readDexBytes(File apk, String entry) throws IOException {
        return FastDexPatch.readDexBytes(apk, entry);
    }

    @Override
    public String descriptorToClassName(String descriptor) {
        return FastDexPatch.descriptorToClassName(descriptor);
    }
}
