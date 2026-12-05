package io.github.abdurazaaqmohammed.feature.arm64.decoder;

import java.util.Locale;

/**
 * Pure-Java ARMv7 (A32) and Thumb / Thumb-2 (T16 / T32) instruction decoder.
 * Produces {@link AsmStatement} instances compatible with the ARM64 disassembler UI.
 */
public final class Arm32DisasmDecoder {

    private static final String[] REGS = {
            "R0", "R1", "R2", "R3", "R4", "R5", "R6", "R7",
            "R8", "R9", "R10", "R11", "R12", "SP", "LR", "PC"
    };

    private static final String[] CONDS = {
            "EQ", "NE", "CS", "CC", "MI", "PL", "VS", "VC",
            "HI", "LS", "GE", "LT", "GT", "LE", "", ""
    };

    private static final String[] SHIFTS = {"LSL", "LSR", "ASR", "ROR"};

    private static final String[] DP_OPS = {
            "AND", "EOR", "SUB", "RSB", "ADD", "ADC", "SBC", "RSC",
            "TST", "TEQ", "CMP", "CMN", "ORR", "MOV", "BIC", "MVN"
    };

    private static final String[] LDM_MODES = {"DA", "IA", "DB", "IB"};

    private static final int[] T32_DP_OPS = {
            0,  // 0000 AND / TST
            14, // 0001 BIC
            12, // 0010 ORR / MOV
            15, // 0011 ORN / MVN (special-cased for ORN)
            1,  // 0100 EOR / TEQ
            -1, // 0101 reserved
            -1, // 0110 reserved
            -1, // 0111 reserved
            4,  // 1000 ADD / CMN
            -1, // 1001 reserved
            5,  // 1010 ADC
            6,  // 1011 SBC
            -1, // 1100 reserved
            2,  // 1101 SUB / CMP
            3,  // 1110 RSB
            -1  // 1111 reserved
    };

    /** Returns true if a 16-bit Thumb halfword starts a 32-bit Thumb-2 instruction. */
    public static boolean isThumb32Prefix(int hw1) {
        int top5 = (hw1 & 0xFFFF) >>> 11;
        return top5 >= 29; // 0b11101 (0xE800), 0b11110 (0xF000), 0b11111 (0xF800)
    }

    /** Decodes a 32-bit ARM (A32) instruction at {@code pc}. */
    public AsmStatement decodeArm32(long pc, int insn) {
        int condBits = (insn >>> 28) & 0xF;
        if (condBits == 0xF) {
            if ((insn & 0xFE000000) == 0xFA000000) {
                int h = (insn >>> 24) & 1;
                long imm = signExtend(insn & 0x00FFFFFF, 24) << 2;
                long target = pc + 8L + imm + ((long) h << 1);
                return stmt(pc, "BLX", hexAddr(target));
            }
            if ((insn & 0xFD70F000) == 0xF550F000) {
                return stmt(pc, "PLD", "[PC, ...]");
            }
            return unknown32(pc, insn);
        }

        String cond = CONDS[condBits];

        // Hint / NOP
        if ((insn & 0x0FFFFFF0) == 0x0320F000) {
            int hint = insn & 0xF;
            String mn;
            switch (hint) {
                case 0: mn = "NOP"; break;
                case 1: mn = "YIELD"; break;
                case 2: mn = "WFE"; break;
                case 3: mn = "WFI"; break;
                case 4: mn = "SEV"; break;
                default: return unknown32(pc, insn);
            }
            return stmt(pc, mn + cond);
        }
        if (insn == 0xE1A00000) {
            return stmt(pc, "NOP");
        }

        // BX / BLX register
        if ((insn & 0x0FFFFFF0) == 0x012FFF10) {
            return stmt(pc, "BX" + cond, REGS[insn & 0xF]);
        }
        if ((insn & 0x0FFFFFF0) == 0x012FFF30) {
            return stmt(pc, "BLX" + cond, REGS[insn & 0xF]);
        }

        // Branch B / BL
        if ((insn & 0x0E000000) == 0x0A000000) {
            boolean link = (insn & 0x01000000) != 0;
            long target = pc + 8L + (signExtend(insn & 0x00FFFFFF, 24) << 2);
            return stmt(pc, (link ? "BL" : "B") + cond, hexAddr(target));
        }

        // SVC / SWI
        if ((insn & 0x0F000000) == 0x0F000000) {
            return stmt(pc, "SVC" + cond, fmtImm(insn & 0x00FFFFFF));
        }

        // MOVW / MOVT
        if ((insn & 0x0FF00000) == 0x03000000 || (insn & 0x0FF00000) == 0x03400000) {
            boolean isTop = (insn & 0x00400000) != 0;
            int rd = (insn >>> 12) & 0xF;
            int imm16 = ((insn >>> 4) & 0xF000) | (insn & 0xFFF);
            return stmt(pc, (isTop ? "MOVT" : "MOVW") + cond, REGS[rd], fmtImm(imm16));
        }

        // MUL / MLA / UMULL / SMULL
        if ((insn & 0x0FC000F0) == 0x00000090) {
            boolean accumulate = (insn & 0x00200000) != 0;
            boolean s = (insn & 0x00100000) != 0;
            int rd = (insn >>> 16) & 0xF;
            int rn = (insn >>> 12) & 0xF;
            int rm = (insn >>> 8) & 0xF;
            int rs = insn & 0xF;
            String mn = (accumulate ? "MLA" : "MUL") + (s ? "S" : "") + cond;
            return accumulate
                    ? stmt(pc, mn, REGS[rd], REGS[rs], REGS[rm], REGS[rn])
                    : stmt(pc, mn, REGS[rd], REGS[rs], REGS[rm]);
        }

        // Extra Load/Store (LDRH/STRH/LDRSB/LDRSH/LDRD/STRD)
        if ((insn & 0x0E000090) == 0x00000090 && (insn & 0x60) != 0) {
            return decodeArm32ExtraLoadStore(pc, insn, cond);
        }

        // LDM / STM / PUSH / POP
        if ((insn & 0x0E000000) == 0x08000000) {
            return decodeArm32Multiple(pc, insn, cond);
        }

        // Single Data Transfer LDR / STR
        if ((insn & 0x0C000000) == 0x04000000) {
            // Skip media / undefined space (I=1, bit4=1)
            if ((insn & 0x02000010) == 0x02000010) {
                return unknown32(pc, insn);
            }
            return decodeArm32LoadStore(pc, insn, cond);
        }

        // Data Processing
        if ((insn & 0x0C000000) == 0x00000000) {
            // Skip misc / multiplies if register shift bit 7 & 4 both 1 and I=0
            if ((insn & 0x02000090) == 0x00000090) {
                return unknown32(pc, insn);
            }
            return decodeArm32DataProcessing(pc, insn, cond);
        }

        return unknown32(pc, insn);
    }

    /** Decodes a 16-bit Thumb (T16) instruction at {@code pc}. */
    public AsmStatement decodeThumb16(long pc, int hw) {
        hw &= 0xFFFF;
        int top6 = hw >>> 10;

        // 00xxxx: Shift, Add, Sub, Mov, Cmp
        if (hw < 0x4000) {
            if (hw < 0x1800) {
                int op = (hw >>> 11) & 3;
                int imm5 = (hw >>> 6) & 0x1F;
                int rm = (hw >>> 3) & 7;
                int rd = hw & 7;
                if (op == 0 && imm5 == 0) {
                    return stmt(pc, "MOVS", REGS[rd], REGS[rm]);
                }
                return stmt(pc, SHIFTS[op] + "S", REGS[rd], REGS[rm], "#" + imm5);
            }
            if (hw < 0x2000) {
                int op = (hw >>> 9) & 3;
                int immOrRm = (hw >>> 6) & 7;
                int rn = (hw >>> 3) & 7;
                int rd = hw & 7;
                boolean isSub = (op & 1) != 0;
                boolean isImm = (op & 2) != 0;
                String opName = isSub ? "SUBS" : "ADDS";
                return stmt(pc, opName, REGS[rd], REGS[rn], isImm ? "#" + immOrRm : REGS[immOrRm]);
            }
            int op = (hw >>> 11) & 3;
            int r = (hw >>> 8) & 7;
            int imm8 = hw & 0xFF;
            switch (op) {
                case 0: return stmt(pc, "MOVS", REGS[r], fmtImm(imm8));
                case 1: return stmt(pc, "CMP", REGS[r], fmtImm(imm8));
                case 2: return stmt(pc, "ADDS", REGS[r], fmtImm(imm8));
                default: return stmt(pc, "SUBS", REGS[r], fmtImm(imm8));
            }
        }

        // 010000: ALU reg
        if (top6 == 0x10) {
            int op = (hw >>> 6) & 0xF;
            int rm = (hw >>> 3) & 7;
            int rd = hw & 7;
            String[] aluOps = {
                    "ANDS", "EORS", "LSLS", "LSRS", "ASRS", "ADCS", "SBCS", "RORS",
                    "TST", "RSBS", "CMP", "CMN", "ORRS", "MULS", "BICS", "MVNS"
            };
            if (op == 9) {
                return stmt(pc, "RSBS", REGS[rd], REGS[rm], "#0");
            }
            return stmt(pc, aluOps[op], REGS[rd], REGS[rm]);
        }

        // 010001: High reg / BX / BLX
        if (top6 == 0x11) {
            int op = (hw >>> 8) & 3;
            int rm = (hw >>> 3) & 0xF;
            int rdn = ((hw >>> 4) & 8) | (hw & 7);
            if (op == 3) {
                boolean link = (hw & 0x80) != 0;
                return stmt(pc, link ? "BLX" : "BX", REGS[rm]);
            }
            if (hw == 0x46C0) {
                return stmt(pc, "NOP");
            }
            String[] hiOps = {"ADD", "CMP", "MOV"};
            return stmt(pc, hiOps[op], REGS[rdn], REGS[rm]);
        }

        // 01001x: LDR literal
        if ((hw & 0xF800) == 0x4800) {
            int rt = (hw >>> 8) & 7;
            int imm = (hw & 0xFF) << 2;
            long literalAddr = ((pc + 4L) & ~3L) + imm;
            return stmt(pc, "LDR", REGS[rt], "[PC, " + fmtImm(imm) + "] ; " + hexAddr(literalAddr));
        }

        // 0101xx: Load/Store register offset
        if ((hw & 0xF000) == 0x5000) {
            int op = (hw >>> 9) & 7;
            int rm = (hw >>> 6) & 7;
            int rn = (hw >>> 3) & 7;
            int rt = hw & 7;
            String[] lsRegOps = {"STR", "STRH", "STRB", "LDRSB", "LDR", "LDRH", "LDRB", "LDRSH"};
            return stmt(pc, lsRegOps[op], REGS[rt], "[" + REGS[rn] + ", " + REGS[rm] + "]");
        }

        // 011xxx / 100xxx: Load/Store immediate
        if ((hw & 0xE000) == 0x6000) {
            boolean isLoad = (hw & 0x0800) != 0;
            int imm5 = (hw >>> 6) & 0x1F;
            int rn = (hw >>> 3) & 7;
            int rt = hw & 7;
            boolean isByte = (hw & 0x1000) != 0;
            int off = isByte ? imm5 : (imm5 << 2);
            String mn = (isLoad ? "LDR" : "STR") + (isByte ? "B" : "");
            return stmt(pc, mn, REGS[rt], fmtBaseOff(REGS[rn], off));
        }
        if ((hw & 0xF000) == 0x8000) {
            boolean isLoad = (hw & 0x0800) != 0;
            int imm5 = ((hw >>> 6) & 0x1F) << 1;
            int rn = (hw >>> 3) & 7;
            int rt = hw & 7;
            return stmt(pc, isLoad ? "LDRH" : "STRH", REGS[rt], fmtBaseOff(REGS[rn], imm5));
        }
        if ((hw & 0xF000) == 0x9000) {
            boolean isLoad = (hw & 0x0800) != 0;
            int rt = (hw >>> 8) & 7;
            int imm = (hw & 0xFF) << 2;
            return stmt(pc, isLoad ? "LDR" : "STR", REGS[rt], fmtBaseOff("SP", imm));
        }

        // 1010xx: ADR / ADD SP
        if ((hw & 0xF000) == 0xA000) {
            boolean isSp = (hw & 0x0800) != 0;
            int rd = (hw >>> 8) & 7;
            int imm = (hw & 0xFF) << 2;
            if (!isSp) {
                long target = ((pc + 4L) & ~3L) + imm;
                return stmt(pc, "ADR", REGS[rd], hexAddr(target));
            }
            return stmt(pc, "ADD", REGS[rd], "SP", fmtImm(imm));
        }

        // 1011xx: Misc
        if ((hw & 0xF000) == 0xB000) {
            if ((hw & 0xFF00) == 0xB000) {
                boolean sub = (hw & 0x80) != 0;
                int imm = (hw & 0x7F) << 2;
                return stmt(pc, sub ? "SUB" : "ADD", "SP", "SP", fmtImm(imm));
            }
            if ((hw & 0xF500) == 0xB100) {
                boolean nz = (hw & 0x0800) != 0;
                int i = (hw >>> 9) & 1;
                int imm5 = (hw >>> 3) & 0x1F;
                long target = pc + 4L + ((i << 6) | (imm5 << 1));
                return stmt(pc, nz ? "CBNZ" : "CBZ", REGS[hw & 7], hexAddr(target));
            }
            if ((hw & 0xFF00) == 0xB200) {
                int op = (hw >>> 6) & 3;
                String[] extOps = {"SXTH", "SXTB", "UXTH", "UXTB"};
                return stmt(pc, extOps[op], REGS[hw & 7], REGS[(hw >>> 3) & 7]);
            }
            if ((hw & 0xFE00) == 0xB400) {
                boolean lr = (hw & 0x0100) != 0;
                return stmt(pc, "PUSH", formatThumbRegList(hw & 0xFF, lr ? 14 : -1));
            }
            if ((hw & 0xFE00) == 0xBC00) {
                boolean pcReg = (hw & 0x0100) != 0;
                return stmt(pc, "POP", formatThumbRegList(hw & 0xFF, pcReg ? 15 : -1));
            }
            if ((hw & 0xFF00) == 0xBE00) {
                return stmt(pc, "BKPT", fmtImm(hw & 0xFF));
            }
            if ((hw & 0xFF00) == 0xBF00) {
                int low4 = hw & 0xF;
                if (low4 == 0) {
                    int hint = (hw >>> 4) & 0xF;
                    switch (hint) {
                        case 0: return stmt(pc, "NOP");
                        case 1: return stmt(pc, "YIELD");
                        case 2: return stmt(pc, "WFE");
                        case 3: return stmt(pc, "WFI");
                        case 4: return stmt(pc, "SEV");
                        default: break;
                    }
                } else {
                    return stmt(pc, "IT", CONDS[(hw >>> 4) & 0xF]);
                }
            }
            return unknown16(pc, hw);
        }

        // 1100xx: STM / LDM
        if ((hw & 0xF000) == 0xC000) {
            boolean isLoad = (hw & 0x0800) != 0;
            int rn = (hw >>> 8) & 7;
            int list = hw & 0xFF;
            boolean writeback = !isLoad || (list & (1 << rn)) == 0;
            return stmt(pc, isLoad ? "LDM" : "STM", REGS[rn] + (writeback ? "!" : ""),
                    formatThumbRegList(list, -1));
        }

        // 1101xx: B<cond> / UDF / SVC
        if ((hw & 0xF000) == 0xD000) {
            int cond = (hw >>> 8) & 0xF;
            if (cond == 0xF) {
                return stmt(pc, "SVC", fmtImm(hw & 0xFF));
            }
            if (cond == 0xE) {
                return stmt(pc, "UDF", fmtImm(hw & 0xFF));
            }
            long target = pc + 4L + (signExtend(hw & 0xFF, 8) << 1);
            return stmt(pc, "B" + CONDS[cond], hexAddr(target));
        }

        // 11100x: B unconditional
        if ((hw & 0xF800) == 0xE000) {
            long target = pc + 4L + (signExtend(hw & 0x7FF, 11) << 1);
            return stmt(pc, "B", hexAddr(target));
        }

        return unknown16(pc, hw);
    }

    /** Decodes a 32-bit Thumb-2 (T32) instruction composed of {@code hw1} and {@code hw2} at {@code pc}. */
    public AsmStatement decodeThumb32(long pc, int hw1, int hw2) {
        hw1 &= 0xFFFF;
        hw2 &= 0xFFFF;

        // Branches & Misc control: hw1 = 11110..., hw2 bit15 = 1
        if ((hw1 & 0xF800) == 0xF000 && (hw2 & 0x8000) != 0) {
            if ((hw2 & 0xD000) == 0xD000 || (hw2 & 0xD000) == 0xC000) {
                boolean isBl = (hw2 & 0x1000) != 0;
                int s = (hw1 >>> 10) & 1;
                int j1 = (hw2 >>> 13) & 1;
                int j2 = (hw2 >>> 11) & 1;
                int i1 = ~(j1 ^ s) & 1;
                int i2 = ~(j2 ^ s) & 1;
                long imm25 = ((long) s << 24) | ((long) i1 << 23) | ((long) i2 << 22)
                        | ((long) (hw1 & 0x3FF) << 12) | ((long) (hw2 & 0x7FF) << 1);
                long offset = signExtend(imm25, 25);
                long base = isBl ? (pc + 4L) : ((pc + 4L) & ~3L);
                return stmt(pc, isBl ? "BL" : "BLX", hexAddr(base + offset));
            }
            if ((hw2 & 0xD000) == 0x9000) {
                int s = (hw1 >>> 10) & 1;
                int j1 = (hw2 >>> 13) & 1;
                int j2 = (hw2 >>> 11) & 1;
                int i1 = ~(j1 ^ s) & 1;
                int i2 = ~(j2 ^ s) & 1;
                long imm25 = ((long) s << 24) | ((long) i1 << 23) | ((long) i2 << 22)
                        | ((long) (hw1 & 0x3FF) << 12) | ((long) (hw2 & 0x7FF) << 1);
                return stmt(pc, "B.W", hexAddr(pc + 4L + signExtend(imm25, 25)));
            }
            int condBits = (hw1 >>> 6) & 0xF;
            if ((hw2 & 0xD000) == 0x8000 && ((hw1 >>> 7) & 7) != 7 && condBits < 14) {
                int s = (hw1 >>> 10) & 1;
                int j1 = (hw2 >>> 13) & 1;
                int j2 = (hw2 >>> 11) & 1;
                long imm21 = ((long) s << 20) | ((long) j2 << 19) | ((long) j1 << 18)
                        | ((long) (hw1 & 0x3F) << 12) | ((long) (hw2 & 0x7FF) << 1);
                return stmt(pc, "B" + CONDS[condBits] + ".W", hexAddr(pc + 4L + signExtend(imm21, 21)));
            }
            if (hw1 == 0xF3AF && (hw2 & 0xFFF0) == 0x8000) {
                int hint = hw2 & 0xF;
                if (hint == 0) return stmt(pc, "NOP.W");
                if (hint == 1) return stmt(pc, "YIELD.W");
                if (hint == 2) return stmt(pc, "WFE.W");
                if (hint == 3) return stmt(pc, "WFI.W");
                if (hint == 4) return stmt(pc, "SEV.W");
            }
            if ((hw1 & 0xFFF0) == 0xF3B0 && (hw2 & 0xFF00) == 0x8F00) {
                int op = (hw2 >>> 4) & 0xF;
                if (op == 4) return stmt(pc, "DSB");
                if (op == 5) return stmt(pc, "DMB");
                if (op == 6) return stmt(pc, "ISB");
            }
            if ((hw1 & 0xFFF0) == 0xF3E0) {
                return stmt(pc, "MRS", REGS[(hw2 >>> 8) & 0xF], "CPSR");
            }
            if ((hw1 & 0xFFF0) == 0xF380) {
                return stmt(pc, "MSR", "CPSR", REGS[hw1 & 0xF]);
            }
            return unknown32(pc, (hw1 << 16) | hw2);
        }

        // LDM / STM / PUSH.W / POP.W / LDRD / STRD / TBB / TBH
        if ((hw1 & 0xFE00) == 0xE800) {
            if (hw1 == 0xE92D) {
                return stmt(pc, "PUSH.W", formatThumb32RegList(hw2));
            }
            if (hw1 == 0xE8BD) {
                return stmt(pc, "POP.W", formatThumb32RegList(hw2));
            }
            if ((hw1 & 0xFFF0) == 0xE8D0 && (hw2 & 0xFFE0) == 0xF000) {
                boolean tbh = (hw2 & 0x10) != 0;
                int rn = hw1 & 0xF;
                int rm = hw2 & 0xF;
                return stmt(pc, tbh ? "TBH" : "TBB",
                        "[" + REGS[rn] + ", " + REGS[rm] + (tbh ? ", LSL #1]" : "]"));
            }
            if ((hw1 & 0xFE40) == 0xE840 && (hw1 & 0x0120) != 0) {
                boolean load = (hw1 & 0x0010) != 0;
                boolean pre = (hw1 & 0x0100) != 0;
                boolean up = (hw1 & 0x0080) != 0;
                boolean wb = (hw1 & 0x0020) != 0;
                int rn = hw1 & 0xF;
                int rt = (hw2 >>> 12) & 0xF;
                int rt2 = (hw2 >>> 8) & 0xF;
                int off = (hw2 & 0xFF) << 2;
                return stmt(pc, load ? "LDRD" : "STRD", REGS[rt], REGS[rt2],
                        formatAddressing(REGS[rn], off, up, pre, wb));
            }
            if ((hw1 & 0xFE40) == 0xE800) {
                int op = (hw1 >>> 7) & 3;
                if (op == 1 || op == 2) {
                    boolean load = (hw1 & 0x0010) != 0;
                    boolean wb = (hw1 & 0x0020) != 0;
                    int rn = hw1 & 0xF;
                    String mn = (load ? "LDM" : "STM") + (op == 2 ? "DB" : "IA") + ".W";
                    return stmt(pc, mn, REGS[rn] + (wb ? "!" : ""), formatThumb32RegList(hw2));
                }
            }
            return unknown32(pc, (hw1 << 16) | hw2);
        }

        // Data processing modified immediate (hw1: 11110i 0..., hw2 bit15 = 0)
        if ((hw1 & 0xFA00) == 0xF000 && (hw2 & 0x8000) == 0) {
            int opIdx = (hw1 >>> 5) & 0xF;
            boolean s = (hw1 & 0x0010) != 0;
            int rn = hw1 & 0xF;
            int rd = (hw2 >>> 8) & 0xF;
            int imm12 = (((hw1 >>> 10) & 1) << 11) | (((hw2 >>> 12) & 7) << 8) | (hw2 & 0xFF);
            int imm = thumbExpandImm(imm12);
            return buildThumb32Dp(pc, (hw1 << 16) | hw2, opIdx, s, rn, rd, fmtImm(imm));
        }

        // Data processing plain binary immediate (MOVW, MOVT, ADDW, SUBW, ADR)
        if ((hw1 & 0xFB00) == 0xF200 && (hw2 & 0x8000) == 0) {
            int op = (hw1 >>> 4) & 0x1F;
            int rn = hw1 & 0xF;
            int rd = (hw2 >>> 8) & 0xF;
            int imm12 = (((hw1 >>> 10) & 1) << 11) | (((hw2 >>> 12) & 7) << 8) | (hw2 & 0xFF);
            int imm16 = ((hw1 & 0xF) << 12) | imm12;
            if (op == 0x04) return stmt(pc, "MOVW", REGS[rd], fmtImm(imm16));
            if (op == 0x0C) return stmt(pc, "MOVT", REGS[rd], fmtImm(imm16));
            if (op == 0x00) {
                if (rn == 15) {
                    return stmt(pc, "ADR.W", REGS[rd], hexAddr(((pc + 4L) & ~3L) + imm12));
                }
                return stmt(pc, "ADDW", REGS[rd], REGS[rn], fmtImm(imm12));
            }
            if (op == 0x0A) {
                if (rn == 15) {
                    return stmt(pc, "ADR.W", REGS[rd], hexAddr(((pc + 4L) & ~3L) - imm12));
                }
                return stmt(pc, "SUBW", REGS[rd], REGS[rn], fmtImm(imm12));
            }
            return unknown32(pc, (hw1 << 16) | hw2);
        }

        // Data processing shifted register (hw1: 1110101..., hw2 bit15 = 0)
        if ((hw1 & 0xFE00) == 0xEA00 && (hw2 & 0x8000) == 0) {
            int opIdx = (hw1 >>> 5) & 0xF;
            boolean s = (hw1 & 0x0010) != 0;
            int rn = hw1 & 0xF;
            int rd = (hw2 >>> 8) & 0xF;
            int rm = hw2 & 0xF;
            int shiftType = (hw2 >>> 4) & 3;
            int shiftAmt = (((hw2 >>> 12) & 7) << 2) | ((hw2 >>> 6) & 3);
            if (opIdx == 2 && rn == 15 && shiftAmt != 0) {
                return stmt(pc, SHIFTS[shiftType] + (s ? "S" : "") + ".W",
                        REGS[rd], REGS[rm], "#" + shiftAmt);
            }
            String op2 = shiftAmt == 0 ? REGS[rm] : REGS[rm] + ", " + SHIFTS[shiftType] + " #" + shiftAmt;
            return buildThumb32Dp(pc, (hw1 << 16) | hw2, opIdx, s, rn, rd, op2);
        }

        // Multiply / Divide
        if ((hw1 & 0xFF80) == 0xFB00) {
            int op1 = (hw1 >>> 4) & 7;
            int rn = hw1 & 0xF;
            int ra = (hw2 >>> 12) & 0xF;
            int rd = (hw2 >>> 8) & 0xF;
            int op2 = (hw2 >>> 4) & 0xF;
            int rm = hw2 & 0xF;
            if (op1 == 0 && op2 == 0) {
                return ra == 15
                        ? stmt(pc, "MUL", REGS[rd], REGS[rn], REGS[rm])
                        : stmt(pc, "MLA", REGS[rd], REGS[rn], REGS[rm], REGS[ra]);
            }
            if (op1 == 0 && op2 == 1) {
                return stmt(pc, "MLS", REGS[rd], REGS[rn], REGS[rm], REGS[ra]);
            }
        }
        if ((hw1 & 0xFFD0) == 0xFB90 && (hw2 & 0xF0F0) == 0xF0F0) {
            boolean unsigned = (hw1 & 0x20) != 0;
            return stmt(pc, unsigned ? "UDIV" : "SDIV",
                    REGS[(hw2 >>> 8) & 0xF], REGS[hw1 & 0xF], REGS[hw2 & 0xF]);
        }

        // Load/Store single (hw1: 1111100...)
        if ((hw1 & 0xFE00) == 0xF800) {
            return decodeThumb32LoadStore(pc, hw1, hw2);
        }

        return unknown32(pc, (hw1 << 16) | hw2);
    }

    private AsmStatement decodeArm32DataProcessing(long pc, int insn, String cond) {
        boolean isImm = (insn & 0x02000000) != 0;
        int op = (insn >>> 21) & 0xF;
        boolean s = (insn & 0x00100000) != 0;
        int rn = (insn >>> 16) & 0xF;
        int rd = (insn >>> 12) & 0xF;

        String op2;
        if (isImm) {
            int rot = ((insn >>> 8) & 0xF) * 2;
            int val = Integer.rotateRight(insn & 0xFF, rot);
            op2 = fmtImm(val);
        } else {
            op2 = formatShiftedReg(insn);
        }

        String name = DP_OPS[op];
        if (op >= 8 && op <= 11) {
            return stmt(pc, name + cond, REGS[rn], op2);
        }
        String suffix = (s ? "S" : "") + cond;
        if (op == 13 || op == 15) {
            return stmt(pc, name + suffix, REGS[rd], op2);
        }
        return stmt(pc, name + suffix, REGS[rd], REGS[rn], op2);
    }

    private AsmStatement decodeArm32LoadStore(long pc, int insn, String cond) {
        boolean isRegOffset = (insn & 0x02000000) != 0;
        boolean pre = (insn & 0x01000000) != 0;
        boolean up = (insn & 0x00800000) != 0;
        boolean isByte = (insn & 0x00400000) != 0;
        boolean wb = (insn & 0x00200000) != 0;
        boolean load = (insn & 0x00100000) != 0;
        int rn = (insn >>> 16) & 0xF;
        int rd = (insn >>> 12) & 0xF;
        String mn = (load ? "LDR" : "STR") + (isByte ? "B" : "") + (!pre && wb ? "T" : "") + cond;

        if (!isRegOffset) {
            int off = insn & 0xFFF;
            if (rn == 15 && pre) {
                long target = pc + 8L + (up ? off : -off);
                return stmt(pc, mn, REGS[rd], formatAddressing("PC", off, up, true, false) + " ; " + hexAddr(target));
            }
            return stmt(pc, mn, REGS[rd], formatAddressing(REGS[rn], off, up, pre, wb));
        }

        int rm = insn & 0xF;
        int shiftImm = (insn >>> 7) & 0x1F;
        int shiftType = (insn >>> 5) & 3;
        String sign = up ? "" : "-";
        String idx = sign + REGS[rm];
        if (shiftImm != 0) {
            idx += ", " + SHIFTS[shiftType] + " #" + shiftImm;
        }
        if (pre) {
            return stmt(pc, mn, REGS[rd], "[" + REGS[rn] + ", " + idx + "]" + (wb ? "!" : ""));
        }
        return stmt(pc, mn, REGS[rd], "[" + REGS[rn] + "], " + idx);
    }

    private AsmStatement decodeArm32ExtraLoadStore(long pc, int insn, String cond) {
        boolean pre = (insn & 0x01000000) != 0;
        boolean up = (insn & 0x00800000) != 0;
        boolean isImm = (insn & 0x00400000) != 0;
        boolean wb = (insn & 0x00200000) != 0;
        boolean load = (insn & 0x00100000) != 0;
        int rn = (insn >>> 16) & 0xF;
        int rd = (insn >>> 12) & 0xF;
        int op = (insn >>> 5) & 3;

        String mn;
        if (op == 1) mn = (load ? "LDRH" : "STRH") + cond;
        else if (load && op == 2) mn = "LDRSB" + cond;
        else if (load && op == 3) mn = "LDRSH" + cond;
        else if (!load && op == 2) mn = "LDRD" + cond;
        else if (!load && op == 3) mn = "STRD" + cond;
        else return unknown32(pc, insn);

        String addr;
        if (isImm) {
            int off = ((insn >>> 4) & 0xF0) | (insn & 0xF);
            addr = formatAddressing(REGS[rn], off, up, pre, wb);
        } else {
            String rm = (up ? "" : "-") + REGS[insn & 0xF];
            addr = pre ? "[" + REGS[rn] + ", " + rm + "]" + (wb ? "!" : "") : "[" + REGS[rn] + "], " + rm;
        }
        if (!load && (op == 2 || op == 3) && rd + 1 < 16) {
            return stmt(pc, mn, REGS[rd], REGS[rd + 1], addr);
        }
        return stmt(pc, mn, REGS[rd], addr);
    }

    private AsmStatement decodeArm32Multiple(long pc, int insn, String cond) {
        int mode = (insn >>> 23) & 3;
        boolean wb = (insn & 0x00200000) != 0;
        boolean load = (insn & 0x00100000) != 0;
        int rn = (insn >>> 16) & 0xF;
        int list = insn & 0xFFFF;
        String regList = formatThumb32RegList(list);

        if (rn == 13 && wb) {
            if (!load && mode == 2) return stmt(pc, "PUSH" + cond, regList);
            if (load && mode == 1) return stmt(pc, "POP" + cond, regList);
        }
        String mn = (load ? "LDM" : "STM") + LDM_MODES[mode] + cond;
        return stmt(pc, mn, REGS[rn] + (wb ? "!" : ""), regList);
    }

    private AsmStatement decodeThumb32LoadStore(long pc, int hw1, int hw2) {
        int size = (hw1 >>> 5) & 3;
        boolean isSigned = (hw1 & 0x0100) != 0;
        boolean isAdd = (hw1 & 0x0080) != 0;
        boolean isLoad = (hw1 & 0x0010) != 0;
        int rn = hw1 & 0xF;
        int rt = (hw2 >>> 12) & 0xF;

        String mn;
        if (size == 0) mn = isLoad ? (isSigned ? "LDRSB" : "LDRB") : "STRB";
        else if (size == 1) mn = isLoad ? (isSigned ? "LDRSH" : "LDRH") : "STRH";
        else if (size == 2) mn = isLoad ? "LDR" : "STR";
        else return unknown32(pc, (hw1 << 16) | hw2);
        mn += ".W";

        if (rn == 15) {
            int off = hw2 & 0xFFF;
            long target = ((pc + 4L) & ~3L) + (isAdd ? off : -off);
            return stmt(pc, mn, REGS[rt], formatAddressing("PC", off, isAdd, true, false) + " ; " + hexAddr(target));
        }
        if (isAdd) {
            return stmt(pc, mn, REGS[rt], fmtBaseOff(REGS[rn], hw2 & 0xFFF));
        }
        if ((hw2 & 0x0FC0) == 0) {
            int rm = hw2 & 0xF;
            int imm2 = (hw2 >>> 4) & 3;
            String offStr = imm2 == 0 ? REGS[rm] : REGS[rm] + ", LSL #" + imm2;
            return stmt(pc, mn, REGS[rt], "[" + REGS[rn] + ", " + offStr + "]");
        }
        if ((hw2 & 0x0800) != 0) {
            boolean pre = (hw2 & 0x0400) != 0;
            boolean up = (hw2 & 0x0200) != 0;
            boolean wb = (hw2 & 0x0100) != 0;
            int off = hw2 & 0xFF;
            return stmt(pc, mn, REGS[rt], formatAddressing(REGS[rn], off, up, pre, wb));
        }
        return unknown32(pc, (hw1 << 16) | hw2);
    }

    private AsmStatement buildThumb32Dp(long pc, int rawWord, int opIdx, boolean s, int rn, int rd, String op2) {
        if (opIdx == 3) {
            String mn = (rn == 15 ? "MVN" : "ORN") + (s ? "S" : "") + ".W";
            return rn == 15 ? stmt(pc, mn, REGS[rd], op2) : stmt(pc, mn, REGS[rd], REGS[rn], op2);
        }
        int dpIdx = T32_DP_OPS[opIdx];
        if (dpIdx < 0) return unknown32(pc, rawWord);
        if (s && rd == 15) {
            if (dpIdx == 0) return stmt(pc, "TST.W", REGS[rn], op2);
            if (dpIdx == 1) return stmt(pc, "TEQ.W", REGS[rn], op2);
            if (dpIdx == 4) return stmt(pc, "CMN.W", REGS[rn], op2);
            if (dpIdx == 2) return stmt(pc, "CMP.W", REGS[rn], op2);
        }
        if (dpIdx == 12 && rn == 15) {
            return stmt(pc, "MOV" + (s ? "S" : "") + ".W", REGS[rd], op2);
        }
        return stmt(pc, DP_OPS[dpIdx] + (s ? "S" : "") + ".W", REGS[rd], REGS[rn], op2);
    }

    private static int thumbExpandImm(int imm12) {
        int top = (imm12 >>> 10) & 3;
        int imm8 = imm12 & 0xFF;
        if (top == 0) {
            int op = (imm12 >>> 8) & 3;
            switch (op) {
                case 0: return imm8;
                case 1: return (imm8 << 16) | imm8;
                case 2: return (imm8 << 24) | (imm8 << 8);
                default: return (imm8 << 24) | (imm8 << 16) | (imm8 << 8) | imm8;
            }
        }
        int unrot = 0x80 | (imm8 & 0x7F);
        int rot = (imm12 >>> 7) & 0x1F;
        return Integer.rotateRight(unrot, rot);
    }

    private static String formatShiftedReg(int insn) {
        int rm = insn & 0xF;
        int shiftType = (insn >>> 5) & 3;
        boolean regShift = (insn & 0x10) != 0;
        if (!regShift) {
            int imm5 = (insn >>> 7) & 0x1F;
            if (imm5 == 0) {
                if (shiftType == 0) return REGS[rm];
                if (shiftType == 3) return REGS[rm] + ", RRX";
                imm5 = 32;
            }
            return REGS[rm] + ", " + SHIFTS[shiftType] + " #" + imm5;
        }
        int rs = (insn >>> 8) & 0xF;
        return REGS[rm] + ", " + SHIFTS[shiftType] + " " + REGS[rs];
    }

    private static String formatThumbRegList(int low8Mask, int extraReg) {
        int fullMask = low8Mask & 0xFF;
        if (extraReg >= 0) fullMask |= (1 << extraReg);
        return formatThumb32RegList(fullMask);
    }

    private static String formatThumb32RegList(int mask) {
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (int r = 0; r < 16; r++) {
            if ((mask & (1 << r)) != 0) {
                if (!first) sb.append(", ");
                sb.append(REGS[r]);
                first = false;
            }
        }
        return sb.append('}').toString();
    }

    private static String formatAddressing(String base, int off, boolean up, boolean pre, boolean wb) {
        if (pre) {
            if (off == 0 && !wb) return "[" + base + "]";
            String sign = up ? "" : "-";
            return "[" + base + ", #" + sign + fmtImmNum(off) + "]" + (wb ? "!" : "");
        }
        if (off == 0) return "[" + base + "]";
        return "[" + base + "], #" + (up ? "" : "-") + fmtImmNum(off);
    }

    private static String fmtBaseOff(String base, int off) {
        return off == 0 ? "[" + base + "]" : "[" + base + ", " + fmtImm(off) + "]";
    }

    private static String fmtImm(int val) {
        if (val >= 0 && val < 16) return "#" + val;
        if (val > 0) return "#0x" + Integer.toHexString(val).toUpperCase(Locale.ROOT);
        if (val == Integer.MIN_VALUE) return "#-0x80000000";
        return "#-" + fmtImmNum(-val);
    }

    private static String fmtImmNum(int val) {
        if (val >= 0 && val < 16) return Integer.toString(val);
        return "0x" + Integer.toHexString(val).toUpperCase(Locale.ROOT);
    }

    private static String hexAddr(long addr) {
        return "0x" + Long.toHexString(addr).toUpperCase(Locale.ROOT);
    }

    private static long signExtend(long value, int bits) {
        long shift = 64 - bits;
        return (value << shift) >> shift;
    }

    private static AsmStatement stmt(long pc, String opcode, String... args) {
        AsmStatement s = new AsmStatement(pc);
        s.opcode = opcode;
        if (args.length > 0) s.arg1 = args[0];
        if (args.length > 1) s.arg2 = args[1];
        if (args.length > 2) s.arg3 = args[2];
        if (args.length > 3) s.arg4 = args[3];
        if (args.length > 4) s.arg5 = args[4];
        return s;
    }

    private static AsmStatement unknown32(long pc, int opcode) {
        AsmStatement s = new AsmStatement(pc);
        s.markAsUnknown(opcode);
        return s;
    }

    private static AsmStatement unknown16(long pc, int hw) {
        AsmStatement s = new AsmStatement(pc);
        s.opcode = ".inst.n";
        s.arg1 = String.format(Locale.ROOT, "0x%04x", hw & 0xFFFF);
        return s;
    }
}
