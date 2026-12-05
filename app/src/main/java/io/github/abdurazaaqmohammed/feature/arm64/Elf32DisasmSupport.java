package io.github.abdurazaaqmohammed.feature.arm64;

import io.github.abdurazaaqmohammed.feature.arm64.decoder.Arm32DisasmDecoder;
import io.github.abdurazaaqmohammed.feature.arm64.decoder.ArmDisasmDecoder;
import io.github.abdurazaaqmohammed.feature.arm64.decoder.AsmStatement;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Shared pure-Java helpers for ELF32 (ARMv7 A32 / Thumb-2) support in the disassembler,
 * keeping variable-length Thumb stepping, symbol bit-0 normalization, presets, and decoding
 * unified between UI and local unit tests.
 */
public final class Elf32DisasmSupport {

    public static final int ELF_MACHINE_ARM = 0x28;
    public static final int ELF_MACHINE_AARCH64 = 0xB7;

    public static final class PatchPreset {
        public final String label;
        public final String hex;

        public PatchPreset(String label, String hex) {
            this.label = label;
            this.hex = hex;
        }
    }

    public static final class ReturnPatchPlan {
        public final boolean possible;
        public final boolean usesSecondSlot;
        public final byte[] firstSlotBytes;
        public final byte[] secondSlotBytes;
        public final String toastMessage;

        private ReturnPatchPlan(boolean possible, boolean usesSecondSlot,
                                byte[] firstSlotBytes, byte[] secondSlotBytes, String toastMessage) {
            this.possible = possible;
            this.usesSecondSlot = usesSecondSlot;
            this.firstSlotBytes = firstSlotBytes;
            this.secondSlotBytes = secondSlotBytes;
            this.toastMessage = toastMessage;
        }
    }

    private Elf32DisasmSupport() {
    }

    public static boolean isSupportedElf(boolean is64, int machine) {
        return (is64 && machine == ELF_MACHINE_AARCH64) || (!is64 && machine == ELF_MACHINE_ARM);
    }

    public static boolean isArm32Elf(boolean is64, int machine) {
        return !is64 && machine == ELF_MACHINE_ARM;
    }

    public static boolean isThumbAddress(long rawAddress) {
        return (rawAddress & 1L) != 0L;
    }

    public static long normalizeSymbolAddress(long rawAddress, boolean isArm64) {
        return isArm64 ? rawAddress : (rawAddress & ~1L);
    }

    public static String archBadge(boolean isArm64) {
        return isArm64 ? "ARM64" : "ARM32";
    }

    public static String archSubtitle(boolean isArm64) {
        return isArm64 ? "ELF64 AArch64" : "ELF32 ARMv7";
    }

    public static String archDetail(boolean isArm64) {
        return isArm64 ? "ARM64 (AArch64) - Little Endian" : "ARM32 (ARMv7 / Thumb-2) - Little Endian";
    }

    public static int readLe16(byte[] buf, int offset) {
        if (buf == null || offset < 0 || offset + 1 >= buf.length) return 0;
        return (buf[offset] & 0xFF) | ((buf[offset + 1] & 0xFF) << 8);
    }

    public static int readLe32(byte[] buf, int offset) {
        if (buf == null || offset < 0 || offset + 1 >= buf.length) return 0;
        if (offset + 3 >= buf.length) return readLe16(buf, offset);
        return (buf[offset] & 0xFF)
                | ((buf[offset + 1] & 0xFF) << 8)
                | ((buf[offset + 2] & 0xFF) << 16)
                | ((buf[offset + 3] & 0xFF) << 24);
    }

    /**
     * Computes byte length (2 or 4) of the next instruction at {@code offset} within {@code limit}.
     * Returns 0 when not enough bytes remain cleanly before {@code limit}.
     */
    public static int stepLength(boolean isThumb, byte[] buf, int offset, int limit, boolean allowTrailingShortThumb) {
        if (buf == null || offset < 0 || limit > buf.length) return 0;
        if (!isThumb) {
            return (offset + 4 <= limit) ? 4 : 0;
        }
        if (offset + 2 > limit) return 0;
        int hw1 = readLe16(buf, offset);
        if (Arm32DisasmDecoder.isThumb32Prefix(hw1)) {
            if (offset + 4 <= limit) return 4;
            return allowTrailingShortThumb ? 2 : 0;
        }
        return 2;
    }

    public static AsmStatement decode(boolean isArm64, boolean isThumb, long addr, byte[] bytes,
                                      ArmDisasmDecoder arm64Decoder, Arm32DisasmDecoder arm32Decoder) {
        if (bytes == null || bytes.length < 2) {
            AsmStatement fallback = new AsmStatement(addr);
            fallback.markAsUnknown(bytes != null && bytes.length == 1 ? (bytes[0] & 0xFF) : 0);
            return fallback;
        }
        if (isArm64) {
            return arm64Decoder.decode(addr, readLe32(bytes, 0));
        }
        if (!isThumb) {
            return arm32Decoder.decodeArm32(addr, readLe32(bytes, 0));
        }
        int hw1 = readLe16(bytes, 0);
        if (bytes.length < 4) {
            return arm32Decoder.decodeThumb16(addr, hw1);
        }
        int hw2 = readLe16(bytes, 2);
        if (Arm32DisasmDecoder.isThumb32Prefix(hw1)) {
            return arm32Decoder.decodeThumb32(addr, hw1, hw2);
        }
        AsmStatement s1 = arm32Decoder.decodeThumb16(addr, hw1);
        AsmStatement s2 = arm32Decoder.decodeThumb16(addr + 2L, hw2);
        String fmt1 = s1.format();
        String op1 = s1.opcode != null ? s1.opcode : ".INST.N";
        int sp = fmt1.indexOf(' ');
        String args1 = (sp >= 0 && sp + 1 < fmt1.length()) ? fmt1.substring(sp + 1) : "";
        AsmStatement combined = new AsmStatement(addr);
        combined.opcode = op1;
        combined.arg1 = (args1.isEmpty() ? "" : args1 + "; ") + s2.format();
        return combined;
    }

    public static boolean isBranchMnemonic(String mnemonic) {
        if (mnemonic == null || mnemonic.isEmpty()) return false;
        if (mnemonic.startsWith("CB") || mnemonic.startsWith("TB")) return true;
        if (!mnemonic.startsWith("B")) return false;
        return !mnemonic.startsWith("BIC")
                && !mnemonic.startsWith("BKPT")
                && !mnemonic.equals("BFC")
                && !mnemonic.equals("BFI");
    }

    public static boolean isReturnMnemonic(String mnemonic, String fullAsm) {
        if (mnemonic == null) return false;
        if ("RET".equals(mnemonic)) return true;
        if (mnemonic.startsWith("BX") && fullAsm != null && fullAsm.contains("LR")) return true;
        return mnemonic.startsWith("POP") && fullAsm != null && fullAsm.contains("PC");
    }

    public static String formatHexBytes(byte[] bytes) {
        if (bytes == null || bytes.length == 0) return "??";
        StringBuilder sb = new StringBuilder(bytes.length * 3);
        for (int i = 0; i < bytes.length; i++) {
            if (i > 0) sb.append(' ');
            sb.append(String.format(Locale.ROOT, "%02X", bytes[i] & 0xFF));
        }
        return sb.toString();
    }

    public static byte[] parseHexInput(String hex, int expectedByteCount) {
        if (hex == null) return null;
        String clean = hex.replaceAll("\\s+", "");
        if (clean.length() != expectedByteCount * 2) return null;
        byte[] out = new byte[expectedByteCount];
        for (int i = 0; i < expectedByteCount; i++) {
            int hi = Character.digit(clean.charAt(i * 2), 16);
            int lo = Character.digit(clean.charAt(i * 2 + 1), 16);
            if (hi < 0 || lo < 0) return null;
            out[i] = (byte) ((hi << 4) | lo);
        }
        return out;
    }

    public static List<PatchPreset> singlePresets(boolean isArm64, boolean isThumb, int slotBytes) {
        List<PatchPreset> presets = new ArrayList<>(4);
        if (isArm64) {
            presets.add(new PatchPreset("MOV W0, #1", "20008052"));
            presets.add(new PatchPreset("MOV W0, #0", "00008052"));
            presets.add(new PatchPreset("NOP", "1F2003D5"));
            presets.add(new PatchPreset("RET", "C0035FD6"));
        } else if (!isThumb) {
            presets.add(new PatchPreset("MOV R0, #1", "0100A0E3"));
            presets.add(new PatchPreset("MOV R0, #0", "0000A0E3"));
            presets.add(new PatchPreset("NOP", "00F020E3"));
            presets.add(new PatchPreset("BX LR", "1EFF2FE1"));
        } else if (slotBytes == 2) {
            presets.add(new PatchPreset("MOVS R0, #1", "0120"));
            presets.add(new PatchPreset("MOVS R0, #0", "0020"));
            presets.add(new PatchPreset("NOP", "00BF"));
            presets.add(new PatchPreset("BX LR", "7047"));
        } else {
            presets.add(new PatchPreset("MOV.W R0, #1", "4FF00100"));
            presets.add(new PatchPreset("MOV.W R0, #0", "4FF00000"));
            presets.add(new PatchPreset("NOP.W", "AFF30080"));
            presets.add(new PatchPreset("BX LR; NOP", "704700BF"));
        }
        return presets;
    }

    public static ReturnPatchPlan buildReturnPlan(boolean isArm64, boolean isThumb,
                                                  int slotBytes, int nextSlotBytes, boolean returnTrue) {
        if (isArm64) {
            if (nextSlotBytes < 4) {
                return new ReturnPatchPlan(false, false, null, null,
                        "Cannot apply Return preset: needs 2 instruction slots (MOV+RET), but instruction is at the end of section.");
            }
            byte[] mov = parseHexInput(returnTrue ? "20008052" : "00008052", 4);
            byte[] ret = parseHexInput("C0035FD6", 4);
            return new ReturnPatchPlan(true, true, mov, ret,
                    returnTrue ? "Patched: Return 1 (MOV W0, #1; RET)" : "Patched: Return 0 (MOV W0, #0; RET)");
        }
        if (!isThumb) {
            if (nextSlotBytes < 4) {
                return new ReturnPatchPlan(false, false, null, null,
                        "Cannot apply Return preset: needs 2 instruction slots (MOV+BX LR), but instruction is at the end of section.");
            }
            byte[] mov = parseHexInput(returnTrue ? "0100A0E3" : "0000A0E3", 4);
            byte[] bx = parseHexInput("1EFF2FE1", 4);
            return new ReturnPatchPlan(true, true, mov, bx,
                    returnTrue ? "Patched: Return 1 (MOV R0, #1; BX LR)" : "Patched: Return 0 (MOV R0, #0; BX LR)");
        }
        if (slotBytes == 4) {
            byte[] combined = parseHexInput(returnTrue ? "01207047" : "00207047", 4);
            return new ReturnPatchPlan(true, false, combined, null,
                    returnTrue ? "Patched: Return 1 (MOVS R0, #1; BX LR)" : "Patched: Return 0 (MOVS R0, #0; BX LR)");
        }
        if (nextSlotBytes < 2) {
            return new ReturnPatchPlan(false, false, null, null,
                    "Cannot apply Return preset: needs 4 bytes (MOVS+BX LR), but instruction is at the end of section.");
        }
        byte[] mov = parseHexInput(returnTrue ? "0120" : "0020", 2);
        byte[] bx = parseHexInput(nextSlotBytes >= 4 ? "704700BF" : "7047", nextSlotBytes >= 4 ? 4 : 2);
        return new ReturnPatchPlan(true, true, mov, bx,
                returnTrue ? "Patched: Return 1 (MOVS R0, #1; BX LR)" : "Patched: Return 0 (MOVS R0, #0; BX LR)");
    }

    /** Returns encoded target (bit 0 = 1 if BLX switches to Thumb, 0 if A32) or -1 if not A32 BL/BLX. */
    public static long decodeArm32BlTarget(long pc, int insn) {
        if ((insn & 0x0F000000) == 0x0B000000) {
            long imm = (((long) (insn & 0x00FFFFFF)) << 40) >> 40;
            return pc + 8L + (imm << 2);
        }
        if ((insn & 0xFE000000) == 0xFA000000) {
            long imm = (((long) (insn & 0x00FFFFFF)) << 40) >> 40;
            long h = (insn >>> 24) & 1;
            return (pc + 8L + (imm << 2) + (h << 1)) | 1L;
        }
        return -1L;
    }

    /** Returns encoded target (bit 0 = 1 if Thumb BL, 0 if BLX->A32) or -1 if not Thumb BL/BLX. */
    public static long decodeThumbBlTarget(long pc, int hw1, int hw2) {
        if ((hw1 & 0xF800) != 0xF000 || (hw2 & 0xC000) != 0xC000) return -1L;
        boolean isBl = (hw2 & 0x1000) != 0;
        int s = (hw1 >>> 10) & 1;
        int j1 = (hw2 >>> 13) & 1;
        int j2 = (hw2 >>> 11) & 1;
        int i1 = ~(j1 ^ s) & 1;
        int i2 = ~(j2 ^ s) & 1;
        long imm25 = ((long) s << 24) | ((long) i1 << 23) | ((long) i2 << 22)
                | ((long) (hw1 & 0x3FF) << 12) | ((long) (hw2 & 0x7FF) << 1);
        long offset = (imm25 << 39) >> 39;
        long base = isBl ? (pc + 4L) : ((pc + 4L) & ~3L);
        long target = base + offset;
        return isBl ? (target | 1L) : (target & ~1L);
    }

    public static boolean isArm32Prologue(int insn) {
        // STMFD SP!, {..., LR} (0xE92D4xxx)
        return (insn & 0xFFFF4000) == 0xE92D4000;
    }

    public static boolean isArm32Epilogue(int insn) {
        // BX LR (0xE12FFF1E) or LDMIA SP!, {..., PC} (0xE8BD8xxx / cond POP {..., PC})
        return (insn & 0x0FFFFFFF) == 0x012FFF1E || (insn & 0x0FFF8000) == 0x08BD8000;
    }

    public static boolean isThumb16Prologue(int hw) {
        // PUSH {..., LR} (0xB5xx)
        return (hw & 0xFF00) == 0xB500;
    }

    public static boolean isThumb32Prologue(int hw1, int hw2) {
        // PUSH.W {..., LR} (0xE92D 4xxx)
        return (hw1 & 0xFFFF) == 0xE92D && (hw2 & 0x4000) != 0;
    }

    public static boolean isThumb16Epilogue(int hw) {
        int v = hw & 0xFFFF;
        return v == 0x4770 || (v & 0xFF00) == 0xBD00;
    }
}
