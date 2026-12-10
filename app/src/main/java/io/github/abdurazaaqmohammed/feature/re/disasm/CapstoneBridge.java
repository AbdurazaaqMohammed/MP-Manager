package io.github.abdurazaaqmohammed.feature.re.disasm;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Thin Java facade over the Capstone JNI bridge. The native library ships per
 * ABI with the app; when it cannot be loaded (unit tests, unusual device) all
 * calls report unavailable and the pure-Java decoders take over.
 *
 * <p>Static analysis only: bytes are decoded, never executed.
 */
public final class CapstoneBridge {

    private static final boolean AVAILABLE;
    private static final String VERSION;
    private static final int ARCH_ARM;
    private static final int ARCH_AARCH64;
    private static final int ARCH_X86;
    private static final int MODE_ARM;
    private static final int MODE_THUMB;
    private static final int MODE_32;
    private static final int MODE_64;

    static {
        boolean ok = false;
        String version = null;
        int archArm = 0;
        int archAarch64 = 1;
        int archX86 = 3;
        int modeArm = 0;
        int modeThumb = 16;
        int mode32 = 4;
        int mode64 = 8;
        try {
            System.loadLibrary("mp_capstone_jni");
            version = nativeVersion();
            archArm = nativeArchArm();
            archAarch64 = nativeArchAarch64();
            archX86 = nativeArchX86();
            modeArm = nativeModeArm();
            modeThumb = nativeModeThumb();
            mode32 = nativeMode32();
            mode64 = nativeMode64();
            ok = true;
        } catch (Throwable ignored) {
            // Native bridge absent: Java decoders remain the supported path.
        }
        AVAILABLE = ok;
        VERSION = version;
        ARCH_ARM = archArm;
        ARCH_AARCH64 = archAarch64;
        ARCH_X86 = archX86;
        MODE_ARM = modeArm;
        MODE_THUMB = modeThumb;
        MODE_32 = mode32;
        MODE_64 = mode64;
    }

    private CapstoneBridge() {
    }

    public static boolean isAvailable() {
        return AVAILABLE;
    }

    public static String version() {
        return VERSION == null ? "" : VERSION;
    }

    /**
     * Decodes a buffer for the given ELF machine. Returns null when Capstone is
     * unavailable or cannot handle the machine, so callers can fall back.
     */
    public static List<DisasmInsn> decode(int machine, byte[] bytes, long address,
                                          boolean thumb, int limit) {
        if (!AVAILABLE || bytes == null || bytes.length == 0 || limit <= 0) return null;
        int arch;
        int mode;
        switch (machine) {
            case 0x28: // EM_ARM
                arch = ARCH_ARM;
                mode = thumb ? MODE_THUMB : MODE_ARM;
                break;
            case 0xB7: // EM_AARCH64
                arch = ARCH_AARCH64;
                mode = 0;
                break;
            case 0x3E: // EM_X86_64
                arch = ARCH_X86;
                mode = MODE_64;
                break;
            case 0x03: // EM_386
                arch = ARCH_X86;
                mode = MODE_32;
                break;
            default:
                return null;
        }
        String raw;
        try {
            raw = nativeDisasm(bytes, address, arch, mode);
        } catch (Throwable t) {
            return null;
        }
        if (raw == null || raw.isEmpty()) return Collections.emptyList();
        List<DisasmInsn> out = new ArrayList<>(Math.min(limit, 4096));
        int start = 0;
        int len = raw.length();
        while (start < len && out.size() < limit) {
            int end = raw.indexOf('\n', start);
            if (end < 0) end = len;
            parseLine(raw, start, end, out);
            start = end + 1;
        }
        return out;
    }

    private static void parseLine(String raw, int start, int end, List<DisasmInsn> out) {
        // addressHex \t size \t mnemonic \t operands
        int tab1 = raw.indexOf('\t', start);
        if (tab1 < 0 || tab1 >= end) return;
        int tab2 = raw.indexOf('\t', tab1 + 1);
        if (tab2 < 0 || tab2 >= end) return;
        int tab3 = raw.indexOf('\t', tab2 + 1);
        if (tab3 < 0 || tab3 > end) tab3 = end;
        long address;
        int size;
        try {
            address = Long.parseLong(raw.substring(start, tab1), 16);
            size = Integer.parseInt(raw.substring(tab1 + 1, tab2));
        } catch (NumberFormatException e) {
            return;
        }
        String mnemonic = raw.substring(tab2 + 1, Math.min(tab3, end));
        String operands = tab3 < end ? raw.substring(tab3 + 1, end) : "";
        if (mnemonic.isEmpty()) return;
        String text = operands.isEmpty() ? mnemonic : mnemonic + "\t" + operands;
        out.add(new DisasmInsn(address, size <= 0 ? 1 : size, text));
    }

    private static native String nativeDisasm(byte[] code, long address, int arch, int mode);

    private static native String nativeVersion();

    private static native int nativeArchArm();

    private static native int nativeArchAarch64();

    private static native int nativeArchX86();

    private static native int nativeModeArm();

    private static native int nativeModeThumb();

    private static native int nativeMode32();

    private static native int nativeMode64();
}
