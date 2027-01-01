package io.github.abdurazaaqmohammed.re.disasm;

import android.content.Context;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.abdurazaaqmohammed.re.NativeReLibraries;

/**
 * Thin Java facade over the Capstone JNI bridge. The native library is no
 * longer packaged in the APK: it is downloaded on first use in the native RE
 * hub and loaded by {@link NativeReLibraries} (see the
 * {@code libmp_capstone_jni.so} exclusion in {@code app/build.gradle}).
 * Until {@link #ensureLoaded(Context)} has run, every entry point here simply
 * reports unavailable and the pure-Java decoders take over, exactly as when
 * the bundled library could not be loaded (unit tests, unusual device).
 *
 * <p>Static analysis only: bytes are decoded, never executed.
 */
public final class CapstoneBridge {

    private static volatile boolean available;
    private static volatile String version;
    private static volatile int archArm = 0;
    private static volatile int archAarch64 = 1;
    private static volatile int archX86 = 3;
    private static volatile int modeArm = 0;
    private static volatile int modeThumb = 16;
    private static volatile int mode32 = 4;
    private static volatile int mode64 = 8;

    private CapstoneBridge() {
    }

    /** Loaded-flag check only: never loads, never downloads. */
    public static boolean isAvailable() {
        return available;
    }

    public static String version() {
        String current = version;
        return current == null ? "" : current;
    }

    /**
     * Loads the bridge from an already-downloaded (or bundled) copy; never
     * downloads. Delegates to {@link NativeReLibraries}.
     *
     * @return true when the native bridge is loaded afterwards
     */
    public static boolean ensureLoaded(Context context) {
        return ensureLoaded(context, false);
    }

    /**
     * Ensures the bridge is loaded, optionally downloading it first (entry
     * flows that already obtained download consent). Download/load failures
     * are swallowed into {@code false}: callers keep the Java-decoder fallback.
     */
    public static boolean ensureLoaded(Context context, boolean allowDownload) {
        if (available || context == null) return available;
        try {
            NativeReLibraries.ensureLoaded(context, allowDownload, null);
        } catch (Exception | LinkageError ignored) {
            // Native bridge absent: Java decoders remain the supported path.
        }
        return available;
    }

    /**
     * Called by {@link NativeReLibraries} right after it loads
     * {@code libmp_capstone_jni.so} (by name or by absolute path) to snapshot
     * the native version/arch/mode constants. Publishes {@link #isAvailable()}
     * last so readers that observe availability also observe the constants.
     */
    public static synchronized boolean initAfterLoad() {
        if (available) return true;
        try {
            String nativeVersion = nativeVersion();
            int nativeArchArm = nativeArchArm();
            int nativeArchAarch64 = nativeArchAarch64();
            int nativeArchX86 = nativeArchX86();
            int nativeModeArm = nativeModeArm();
            int nativeModeThumb = nativeModeThumb();
            int nativeMode32 = nativeMode32();
            int nativeMode64 = nativeMode64();
            version = nativeVersion;
            archArm = nativeArchArm;
            archAarch64 = nativeArchAarch64;
            archX86 = nativeArchX86;
            modeArm = nativeModeArm;
            modeThumb = nativeModeThumb;
            mode32 = nativeMode32;
            mode64 = nativeMode64;
            available = true;
            return true;
        } catch (Throwable ignored) {
            // Library loaded but does not export the expected methods.
            available = false;
            return false;
        }
    }

    /**
     * Decodes a buffer for the given ELF machine. Returns null when Capstone is
     * unavailable or cannot handle the machine, so callers can fall back.
     * Never triggers a load or download: context-less callers must not download.
     */
    public static List<DisasmInsn> decode(int machine, byte[] bytes, long address,
                                          boolean thumb, int limit) {
        if (!available || bytes == null || bytes.length == 0 || limit <= 0) return null;
        int arch;
        int mode;
        switch (machine) {
            case 0x28: // EM_ARM
                arch = archArm;
                mode = thumb ? modeThumb : modeArm;
                break;
            case 0xB7: // EM_AARCH64
                arch = archAarch64;
                mode = 0;
                break;
            case 0x3E: // EM_X86_64
                arch = archX86;
                mode = mode64;
                break;
            case 0x03: // EM_386
                arch = archX86;
                mode = mode32;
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

    private static String nativeDisasm(byte[] code, long address, int arch, int mode) {
        return io.github.abdurazaaqmohammed.feature.re.disasm.CapstoneBridge.nativeDisasm(code, address, arch, mode);
    }

    private static String nativeVersion() {
        return io.github.abdurazaaqmohammed.feature.re.disasm.CapstoneBridge.nativeVersion();
    }

    private static int nativeArchArm() {
        return io.github.abdurazaaqmohammed.feature.re.disasm.CapstoneBridge.nativeArchArm();
    }

    private static int nativeArchAarch64() {
        return io.github.abdurazaaqmohammed.feature.re.disasm.CapstoneBridge.nativeArchAarch64();
    }

    private static int nativeArchX86() {
        return io.github.abdurazaaqmohammed.feature.re.disasm.CapstoneBridge.nativeArchX86();
    }

    private static int nativeModeArm() {
        return io.github.abdurazaaqmohammed.feature.re.disasm.CapstoneBridge.nativeModeArm();
    }

    private static int nativeModeThumb() {
        return io.github.abdurazaaqmohammed.feature.re.disasm.CapstoneBridge.nativeModeThumb();
    }

    private static int nativeMode32() {
        return io.github.abdurazaaqmohammed.feature.re.disasm.CapstoneBridge.nativeMode32();
    }

    private static int nativeMode64() {
        return io.github.abdurazaaqmohammed.feature.re.disasm.CapstoneBridge.nativeMode64();
    }
}
