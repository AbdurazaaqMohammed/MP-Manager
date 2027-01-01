package io.github.abdurazaaqmohammed.feature.re.disasm;

/** Keeps the JNI names used by the pinned runtime pack. */
public final class CapstoneBridge {
    private CapstoneBridge() {}

    public static native String nativeDisasm(byte[] code, long address, int arch, int mode);

    public static native String nativeVersion();

    public static native int nativeArchArm();

    public static native int nativeArchAarch64();

    public static native int nativeArchX86();

    public static native int nativeModeArm();

    public static native int nativeModeThumb();

    public static native int nativeMode32();

    public static native int nativeMode64();

}
