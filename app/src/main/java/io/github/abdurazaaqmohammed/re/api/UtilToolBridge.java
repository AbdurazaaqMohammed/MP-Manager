package io.github.abdurazaaqmohammed.re.api;

import android.content.Context;

import com.android.tools.smali.baksmali.BaksmaliOptions;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.reandroid.apk.APKLogger;

import java.io.File;
import java.io.IOException;
import java.util.Map;
import java.util.Set;

/**
 * Tool bridge for {@code util.misc} consumers of the reverse-engineering
 * domain. Covers the ARSC editor screen names used by task classification
 * and the fast dex patch helpers used by APK toast tools.
 *
 * <p>Call sites go through {@link UtilToolBridgeHolder}. Do not import the
 * engine classes below {@code re.apk} from utility code.</p>
 */
public interface UtilToolBridge {

    /** True when the class name is one of the ARSC editor screens. */
    boolean isArscEditorClassName(String className);

    /** Returns the default baksmali options for smali patch tools. */
    BaksmaliOptions defaultBaksmaliOptions();

    /** Returns type descriptors of classes that call methods of {@code definingClass}. */
    Set<String> findClassesWithMethodCalls(DexBackedDexFile dex, String definingClass,
            Set<String> methodNames);

    /** Returns the dex file format API level of one dex entry in an APK. */
    int detectDexApi(File inputApk, String entryName);

    /** Disassembles the selected classes into smali files under {@code outDir}. */
    Map<String, File> disassembleClasses(Context context, DexBackedDexFile dex,
            Set<String> descriptors, File outDir, BaksmaliOptions options,
            APKLogger logger) throws IOException;

    /** Assembles the smali files of {@code smaliDir} into one mini dex file. */
    File assembleMiniDex(Context context, File smaliDir, int api, APKLogger logger)
            throws IOException;

    /** Merges the mini dex file over the original dex classes. */
    byte[] mergeDex(DexBackedDexFile orig, File miniDexFile, int api) throws IOException;

    /** Reads raw bytes of one dex entry from an APK file. */
    byte[] readDexBytes(File apk, String entry) throws IOException;

    /** Converts a type descriptor such as Lcom/foo/Bar; to com.foo.Bar. */
    String descriptorToClassName(String descriptor);
}
