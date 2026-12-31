package io.github.abdurazaaqmohammed.re.arm64;

import io.github.abdurazaaqmohammed.re.api.Arm64Function;
import io.github.abdurazaaqmohammed.re.arm64.decoder.Arm32DisasmDecoder;
import io.github.abdurazaaqmohammed.re.arm64.decoder.ArmDisasmDecoder;
import io.github.abdurazaaqmohammed.re.arm64.decoder.AsmStatement;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Shared instruction chunk decoder for the ARM64 Disassembler and the SO editor.
 * The ARM64 Disassembler and the SO editor use the same decode path.
 */
public final class ArmFunctionDisassembler {

    /** Default maximum byte count for one function decode. */
    public static final int DEFAULT_MAX_BYTES = 65536;

    private ArmFunctionDisassembler() {
    }

    /**
     * Decodes one function with the same size, alignment and chunk rules as the
     * ARM64 Disassembler.
     */
    public static List<Arm64Instruction> decodeFunction(RandomAccessFile raf,
                                                         Arm64Function func,
                                                         boolean isArm64,
                                                         Map<Long, byte[]> pendingPatches,
                                                         ArmDisasmDecoder decoder,
                                                         Arm32DisasmDecoder arm32Decoder,
                                                         int maxBytes,
                                                         int[] consumedOut) throws IOException {
        if (func == null || raf == null) {
            if (consumedOut != null && consumedOut.length > 0) consumedOut[0] = 0;
            return new ArrayList<>();
        }
        if (consumedOut == null || consumedOut.length == 0) {
            consumedOut = new int[1];
        }
        if (func.fileOffset < 0) {
            consumedOut[0] = 0;
            return new ArrayList<>();
        }
        long startOffset = func.fileOffset;
        long startVaddr = func.vaddr;
        boolean thumbMode = !isArm64 && func.isThumb;
        int align = thumbMode ? 2 : 4;
        int cap = maxBytes > 0 ? maxBytes : DEFAULT_MAX_BYTES;
        long sizeForDecode = func.size > 0 ? func.size : 128L;
        int numBytes = (int) Math.min(sizeForDecode, cap);
        numBytes = (numBytes / align) * align;
        if (numBytes <= 0) {
            consumedOut[0] = 0;
            return new ArrayList<>();
        }
        boolean isLastChunk = (numBytes >= func.size)
                || (startOffset + numBytes >= raf.length());
        return decodeChunk(raf, startOffset, startVaddr, numBytes,
                isArm64, thumbMode, isLastChunk, pendingPatches,
                decoder, arm32Decoder, consumedOut);
    }

    public static List<Arm64Instruction> decodeChunk(RandomAccessFile raf,
                                                      long startOffset,
                                                      long startVaddr,
                                                      int numBytes,
                                                      boolean isArm64,
                                                      boolean thumbMode,
                                                      boolean isLastChunk,
                                                      Map<Long, byte[]> pendingPatches,
                                                      ArmDisasmDecoder decoder,
                                                      Arm32DisasmDecoder arm32Decoder,
                                                      int[] consumedOut) throws IOException {
        List<Arm64Instruction> instrs = new ArrayList<>();
        if (numBytes < (thumbMode ? 2 : 4)) {
            consumedOut[0] = 0;
            return instrs;
        }
        byte[] buffer = new byte[numBytes];
        raf.seek(startOffset);
        int read = raf.read(buffer);
        if (read < (thumbMode ? 2 : 4)) {
            consumedOut[0] = 0;
            return instrs;
        }

        int i = 0;
        while (i < read) {
            long curOffset = startOffset + i;
            long curVaddr = startVaddr + i;
            byte[] exactPatch = pendingPatches == null ? null : pendingPatches.get(curOffset);
            int step;
            if (!thumbMode) {
                if (i + 4 > read) break;
                step = 4;
            } else if (exactPatch != null && (exactPatch.length == 2 || exactPatch.length == 4)) {
                if (i + exactPatch.length > read) break;
                step = exactPatch.length;
            } else {
                step = Elf32DisasmSupport.stepLength(true, buffer, i, read, isLastChunk);
                if (step <= 0) break;
            }

            byte[] origBytes = Arrays.copyOfRange(buffer, i, i + step);
            byte[] bytes = exactPatch != null ? exactPatch.clone() : origBytes.clone();

            Arm64Instruction inst = new Arm64Instruction();
            inst.address = curVaddr;
            inst.fileOffset = curOffset;
            inst.isThumb = thumbMode;
            inst.rawBytes = bytes;
            inst.originalBytes = origBytes;
            inst.opcode = Elf32DisasmSupport.readLe32(bytes, 0);
            inst.isModified = exactPatch != null;
            try {
                AsmStatement stmt = Elf32DisasmSupport.decode(
                        isArm64, thumbMode, curVaddr, bytes, decoder, arm32Decoder);
                inst.mnemonic = stmt.opcode != null ? stmt.opcode.toUpperCase(Locale.ROOT) : ".INST";
                inst.fullAsm = stmt.format();
            } catch (Throwable t) {
                inst.mnemonic = step == 2 ? ".INST.N" : ".INST";
                inst.fullAsm = step == 2
                        ? String.format(Locale.ROOT, ".inst.n 0x%04X", inst.opcode & 0xFFFF)
                        : String.format(Locale.ROOT, ".inst 0x%08X", inst.opcode);
            }
            instrs.add(inst);
            i += step;
        }
        consumedOut[0] = i;
        return instrs;
    }

    /**
     * Resolves a direct branch or call target from a decoded instruction.
     * Returns -1 for non-branches and for instructions without a literal target.
     */
    public static long branchTarget(Arm64Instruction inst) {
        if (inst == null || inst.mnemonic == null || inst.fullAsm == null) return -1;
        if (!Elf32DisasmSupport.isBranchMnemonic(inst.mnemonic)) return -1;
        String full = inst.fullAsm;
        int idx = 0;
        while ((idx = full.indexOf("0x", idx)) != -1) {
            if (idx == 0 || full.charAt(idx - 1) != '#') {
                int start = idx + 2;
                int end = start;
                while (end < full.length() && Character.digit(full.charAt(end), 16) != -1) {
                    end++;
                }
                if (end > start) {
                    try {
                        return Long.parseLong(full.substring(start, end), 16);
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
            idx += 2;
        }
        return -1;
    }
}
