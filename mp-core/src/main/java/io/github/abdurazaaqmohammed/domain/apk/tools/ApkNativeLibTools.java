package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/** Native library listing, architecture detection, and offset patching in APKs. */
public interface ApkNativeLibTools {

    boolean hasNativeLibs(File apk);

    List<String> listNativeLibs(File apk) throws IOException;

    Map<String, String> nativeLibArchives(File apk);

    String detectArch(byte[] soHeader);

    Map<String, List<Long>> parseOffsets(Map<String, String> rawOffsets) throws IOException;

    byte[] patchLibraryBytes(byte[] so, String entryName, Map<String, List<Long>> offsets) throws IOException;

    File patchNativeLibInApk(File inputApk, String entryName, Map<String, List<Long>> offsets) throws Exception;
}
