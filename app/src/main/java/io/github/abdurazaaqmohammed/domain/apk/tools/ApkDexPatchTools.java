package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.io.File;
import java.io.IOException;
import java.util.List;

/** Read-only DEX queries and descriptor helpers backed by the patch engine. */
public interface ApkDexPatchTools {

    List<String> listDexEntries(File apk) throws IOException;

    byte[] readDexBytes(File apk, String entry) throws IOException;

    String descriptorToClassName(String descriptor);

    int detectDexApi(File apk, String entry);

    List<String> findClassesWithMethodCalls(File apk, String dexEntry, String definingClass,
                                            List<String> methodNames) throws IOException;
}
