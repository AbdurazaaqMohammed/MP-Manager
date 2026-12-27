package io.github.abdurazaaqmohammed.re.impl.apktools.misc;

import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;

import io.github.abdurazaaqmohammed.domain.apk.tools.ApkDexPatchTools;
import io.github.abdurazaaqmohammed.re.apk.FastDexPatch;
import io.github.abdurazaaqmohammed.re.dex.DexTools;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Read-only DEX query bridge backed by FastDexPatch and DexTools. */
public final class ApkDexPatchToolsBridge implements ApkDexPatchTools {

    public ApkDexPatchToolsBridge() {
    }

    public ApkDexPatchToolsBridge(android.content.Context context) {
    }

    @Override
    public List<String> listDexEntries(File apk) throws IOException {
        if (apk == null) return List.of();
        List<String> names = DexTools.listAllDexNames(apk);
        return names == null ? List.of() : List.copyOf(names);
    }

    @Override
    public byte[] readDexBytes(File apk, String entry) throws IOException {
        if (apk == null || entry == null) throw new IOException("APK and DEX entry are required");
        return FastDexPatch.readDexBytes(apk, entry);
    }

    @Override
    public String descriptorToClassName(String descriptor) {
        return descriptor == null ? "" : FastDexPatch.descriptorToClassName(descriptor);
    }

    @Override
    public int detectDexApi(File apk, String entry) {
        if (apk == null || entry == null) return 28;
        return FastDexPatch.detectDexApi(apk, entry);
    }

    @Override
    public List<String> findClassesWithMethodCalls(File apk, String dexEntry, String definingClass,
                                                  List<String> methodNames) throws IOException {
        if (apk == null || dexEntry == null || definingClass == null
                || methodNames == null || methodNames.isEmpty()) {
            return List.of();
        }
        byte[] bytes = FastDexPatch.readDexBytes(apk, dexEntry);
        DexBackedDexFile dex = new DexBackedDexFile(Opcodes.getDefault(), bytes);
        Set<String> methodSet = new HashSet<>(methodNames);
        Set<String> found = FastDexPatch.findClassesWithMethodCalls(dex, definingClass, methodSet);
        List<String> sorted = new ArrayList<>(found);
        Collections.sort(sorted);
        return Collections.unmodifiableList(sorted);
    }
}
