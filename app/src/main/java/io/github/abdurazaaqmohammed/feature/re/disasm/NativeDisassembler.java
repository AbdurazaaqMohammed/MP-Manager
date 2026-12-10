package io.github.abdurazaaqmohammed.feature.re.disasm;

import io.github.abdurazaaqmohammed.feature.apk.nativelib.InstructionDecoder;
import io.github.abdurazaaqmohammed.feature.arm64.Elf32DisasmSupport;
import io.github.abdurazaaqmohammed.feature.arm64.decoder.Arm32DisasmDecoder;
import io.github.abdurazaaqmohammed.feature.arm64.decoder.ArmDisasmDecoder;
import io.github.abdurazaaqmohammed.feature.arm64.decoder.AsmStatement;

import java.util.ArrayList;
import java.util.List;

/**
 * Decoder selection for the analyzer. Capstone is used when the native bridge
 * is present (full ARM, Thumb-2, x86 and x86-64 coverage). Otherwise the
 * pure-Java path keeps AArch64/A32/Thumb working through the app's existing
 * decoders and degrades x86 to raw bytes.
 *
 * <p>Static only: nothing here executes inspected code.
 */
public final class NativeDisassembler {

    private NativeDisassembler() {
    }

    public static boolean capstoneAvailable() {
        return CapstoneBridge.isAvailable();
    }

    public static String engineName() {
        return CapstoneBridge.isAvailable()
                ? "Capstone " + CapstoneBridge.version()
                : "Java decoder";
    }

    /**
     * Decodes up to {@code limit} instructions starting at {@code address}.
     * {@code thumb} applies to EM_ARM only; AArch64 and x86 ignore it.
     */
    public static List<DisasmInsn> decode(int machine, byte[] bytes, long address,
                                          boolean thumb, int limit) {
        if (bytes == null || bytes.length == 0 || limit <= 0) return new ArrayList<>();
        List<DisasmInsn> viaCapstone = CapstoneBridge.decode(machine, bytes, address,
                thumb, limit);
        if (viaCapstone != null) return viaCapstone;
        return decodeJava(machine, bytes, address, thumb, limit);
    }

    private static List<DisasmInsn> decodeJava(int machine, byte[] bytes, long address,
                                               boolean thumb, int limit) {
        List<DisasmInsn> out = new ArrayList<>(Math.min(limit, 4096));
        if (machine == 0x28) {
            return decodeArm32(bytes, address, thumb, limit, out);
        }
        if (machine == 0xB7) {
            return decodeAarch64(bytes, address, limit, out);
        }
        // x86/x86-64 remain raw words in the pure-Java path.
        int count = Math.min(bytes.length, limit);
        for (int i = 0; i < count; i++) {
            out.add(new DisasmInsn(address + i, 1,
                    String.format(java.util.Locale.US, ".byte\t0x%02x", bytes[i] & 0xFF)));
        }
        return out;
    }

    private static List<DisasmInsn> decodeAarch64(byte[] bytes, long address,
                                                  int limit, List<DisasmInsn> out) {
        ArmDisasmDecoder decoder = new ArmDisasmDecoder();
        int offset = 0;
        while (offset + 4 <= bytes.length && out.size() < limit) {
            int word = readLe32(bytes, offset);
            AsmStatement stmt = decoder.decode(address + offset, word);
            out.add(new DisasmInsn(address + offset, 4, stmt.format()));
            offset += 4;
        }
        return out;
    }

    private static List<DisasmInsn> decodeArm32(byte[] bytes, long address, boolean thumb,
                                                int limit, List<DisasmInsn> out) {
        Arm32DisasmDecoder decoder = new Arm32DisasmDecoder();
        int offset = 0;
        while (offset + 2 <= bytes.length && out.size() < limit) {
            AsmStatement stmt;
            int size;
            if (!thumb) {
                if (offset + 4 > bytes.length) break;
                stmt = decoder.decodeArm32(address + offset, readLe32(bytes, offset));
                size = 4;
            } else {
                int hw1 = readLe16(bytes, offset);
                if (Arm32DisasmDecoder.isThumb32Prefix(hw1) && offset + 4 <= bytes.length) {
                    stmt = decoder.decodeThumb32(address + offset, hw1, readLe16(bytes, offset + 2));
                    size = 4;
                } else {
                    stmt = decoder.decodeThumb16(address + offset, hw1);
                    size = 2;
                }
            }
            out.add(new DisasmInsn(address + offset, size, stmt.format()));
            offset += size;
        }
        return out;
    }

    static int readLe16(byte[] data, int offset) {
        return (data[offset] & 0xFF) | ((data[offset + 1] & 0xFF) << 8);
    }

    static int readLe32(byte[] data, int offset) {
        return (data[offset] & 0xFF)
                | ((data[offset + 1] & 0xFF) << 8)
                | ((data[offset + 2] & 0xFF) << 16)
                | ((data[offset + 3] & 0xFF) << 24);
    }
}
