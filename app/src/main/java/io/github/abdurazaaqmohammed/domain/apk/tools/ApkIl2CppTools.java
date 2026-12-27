package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.io.File;
import java.io.IOException;
import java.util.List;

/** IL2CPP dumper support checks, injection targets, and APK patching. */
public interface ApkIl2CppTools {

    int KIND_APPLICATION = 0;
    int KIND_LAUNCHER = 1;
    int KIND_UNITY = 2;
    int KIND_ACTIVITY = 3;

    boolean hasIl2Cpp(File apk);

    List<String> dumpableAbis(File apk) throws IOException;

    List<ApkInjectionTarget> listTargets(File apk);

    String findInjectionTarget(File apk);

    File patchIl2CppApk(File inputApk, List<String> abis, String targetClass, boolean injectProvider) throws Exception;

    File patchIl2CppApk(File inputApk, List<String> abis, String targetClass,
                        boolean injectProvider, java.util.function.Consumer<String> log) throws Exception;
}
