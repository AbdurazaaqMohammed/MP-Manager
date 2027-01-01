package io.github.abdurazaaqmohammed.feature.re.decompile;

/** Keeps the JNI names used by the pinned runtime pack. */
public final class GhidraDecompiler {
    private GhidraDecompiler() {}

    public static native String nativeDecompile(String path, String name, long address,
                                                 String specsDir, int maxInstructions);

    public static native int nativeApiVersion();

}
