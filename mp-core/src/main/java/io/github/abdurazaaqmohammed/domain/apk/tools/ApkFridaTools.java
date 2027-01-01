package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.io.File;
import java.io.IOException;
import java.util.List;

/** Frida gadget capability checks and APK injection. */
public interface ApkFridaTools {

    boolean hasNativeLibDir(File apk);

    List<String> gadgetAbis(File apk) throws IOException;

    boolean isBundleReady();

    File injectFridaGadget(File inputApk, List<String> abis, String targetClass) throws Exception;
}
