package io.github.abdurazaaqmohammed.re.arm64;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Small pure-Java AArch64 assembler for the Edit instruction dialog.
 *
 * <p>The assembler encodes common integer, branch, load, store, system,
 * bitfield, and conditional instructions. A line can also be a data directive
 * such as {@code .word} or {@code .inst}, or raw hex bytes. Other instructions
 * report a clear error so a user can enter raw bytes instead.
 */
public final class Arm64Assembler {

    /** AArch64 NOP encoding. */
    public static final int NOP = 0xD503201F;

    private static final long MASK32 = 0xFFFFFFFFL;
    private static final int MAX_INSN_BYTES = 4096;

    /** Error from a bad line, an unknown mnemonic, or a size limit. */
    public static final class AssemblyException extends Exception {
        /** 1-based source line, or 0 when the error has no line. */
        public final int line;

        public AssemblyException(String message) {
            this(message, 0);
        }

        public AssemblyException(String message, int line) {
            super(line > 0 ? "Line " + line + ": " + message : message);
            this.line = line;
        }
    }

    private static final class Reg {
        final int num;
        final boolean w;
        final boolean sp;
        final boolean zr;

        Reg(int num, boolean w, boolean sp, boolean zr) {
            this.num = num;
            this.w = w;
            this.sp = sp;
            this.zr = zr;
        }

        int code() {
            return num;
        }

        boolean isSp() {
            return sp;
        }
    }

    private static final class Shift {
        final int type;
        final int amount;

        Shift(int type, int amount) {
            this.type = type;
            this.amount = amount;
        }
    }

    private static final class Cond {
        final int code;

        Cond(int code) {
            this.code = code;
        }
    }

    private Arm64Assembler() {
    }

    /** Assembles all lines at {@code pc} without a size limit. */
    public static byte[] assemble(long pc, String text) throws AssemblyException {
        return assemble(pc, text, -1, false);
    }

    /**
     * Assembles all lines at {@code pc}. When {@code maxBytes} is zero or
     * greater, the result must fit in that byte count. If {@code nopFill} is
     * true, the function fills the remaining whole words with NOPs.
     */
    public static byte[] assemble(long pc, String text, int maxBytes, boolean nopFill)
            throws AssemblyException {
        return assemble(pc, text, maxBytes, nopFill, NOP);
    }

    /** Same as {@link #assemble(long, String, int, boolean)} with a custom fill word. */
    public static byte[] assemble(long pc, String text, int maxBytes, boolean nopFill,
                                  int nopWord) throws AssemblyException {
        if (text == null || text.trim().isEmpty()) {
            throw new AssemblyException("Enter an instruction");
        }
        String[] lines = text.split("\\r?\\n", -1);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        long cursor = pc;
        for (int i = 0; i < lines.length; i++) {
            int lineNo = i + 1;
            String line = stripComment(lines[i]).trim();
            if (line.isEmpty()) continue;
            byte[] chunk = assembleLine(cursor, line, lineNo);
            if (maxBytes >= 0 && out.size() + chunk.length > maxBytes) {
                throw new AssemblyException("Code needs " + (out.size() + chunk.length)
                        + " bytes but the limit is " + maxBytes + " bytes", lineNo);
            }
            out.write(chunk, 0, chunk.length);
            cursor += chunk.length;
            if (out.size() > MAX_INSN_BYTES) {
                throw new AssemblyException("Code is too large", lineNo);
            }
        }
        byte[] code = out.toByteArray();
        if (code.length == 0) {
            throw new AssemblyException("Enter an instruction");
        }
        if (nopFill && maxBytes >= 0) {
            int remain = maxBytes - code.length;
            if (remain == 0) return code;
            if (code.length % 4 != 0 || remain % 4 != 0) {
                throw new AssemblyException("NOP fill needs a multiple of 4 bytes");
            }
            byte[] padded = Arrays.copyOf(code, maxBytes);
            for (int off = code.length; off < maxBytes; off += 4) {
                putLe32(padded, off, nopWord);
            }
            return padded;
        }
        return code;
    }

    /**
     * Parses data directives and raw hex bytes only. ARM32 and Thumb edit
     * flows use this helper because they do not have an instruction encoder.
     */
    public static byte[] assembleData(String text, int maxBytes, boolean padWord)
            throws AssemblyException {
        if (text == null || text.trim().isEmpty()) {
            throw new AssemblyException("Enter bytes or .word values");
        }
        String[] lines = text.split("\\r?\\n", -1);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (int i = 0; i < lines.length; i++) {
            int lineNo = i + 1;
            String line = stripComment(lines[i]).trim();
            if (line.isEmpty()) continue;
            String low = line.toLowerCase(Locale.ROOT);
            byte[] chunk;
            if (low.startsWith(".")) {
                chunk = assembleDirective(line, lineNo);
            } else if (isRawHex(line)) {
                chunk = parseRawHex(line, lineNo);
            } else {
                throw new AssemblyException(
                        "Only .word, .hword, .inst, or raw hex bytes are supported for this architecture",
                        lineNo);
            }
            if (maxBytes >= 0 && out.size() + chunk.length > maxBytes) {
                throw new AssemblyException("Bytes do not fit in " + maxBytes + " bytes", lineNo);
            }
            out.write(chunk, 0, chunk.length);
        }
        byte[] data = out.toByteArray();
        if (data.length == 0) throw new AssemblyException("Enter bytes or .word values");
        if (padWord && maxBytes >= 0 && data.length < maxBytes) {
            int remain = maxBytes - data.length;
            if (remain % 4 != 0) {
                throw new AssemblyException("Padding needs a multiple of 4 bytes");
            }
            byte[] padded = Arrays.copyOf(data, maxBytes);
            for (int off = data.length; off < maxBytes; off += 4) {
                putLe32(padded, off, NOP);
            }
            data = padded;
        }
        return data;
    }

    private static byte[] assembleLine(long pc, String line, int lineNo)
            throws AssemblyException {
        String low = line.toLowerCase(Locale.ROOT);
        if (low.startsWith(".")) return assembleDirective(line, lineNo);
        if (isRawHex(line)) return parseRawHex(line, lineNo);

        int split = 0;
        while (split < line.length() && !Character.isWhitespace(line.charAt(split))) split++;
        String mnemonic = line.substring(0, split).toLowerCase(Locale.ROOT);
        String rest = split >= line.length() ? "" : line.substring(split).trim();
        List<String> ops = rest.isEmpty()
                ? new ArrayList<String>() : splitOperands(rest, lineNo);

        if ("nop".equals(mnemonic)) {
            requireOps(mnemonic, ops, 0, lineNo);
            return word(0xD503201F);
        }
        if ("yield".equals(mnemonic)) {
            requireOps(mnemonic, ops, 0, lineNo);
            return word(0xD503203F);
        }
        if ("wfe".equals(mnemonic)) {
            requireOps(mnemonic, ops, 0, lineNo);
            return word(0xD503205F);
        }
        if ("wfi".equals(mnemonic)) {
            requireOps(mnemonic, ops, 0, lineNo);
            return word(0xD503207F);
        }
        if ("sev".equals(mnemonic)) {
            requireOps(mnemonic, ops, 0, lineNo);
            return word(0xD503209F);
        }
        if ("sevl".equals(mnemonic)) {
            requireOps(mnemonic, ops, 0, lineNo);
            return word(0xD50320BF);
        }
        if ("isb".equals(mnemonic)) {
            requireOps(mnemonic, ops, 0, 1, lineNo);
            return word(0xD5033FDF);
        }
        if ("dsb".equals(mnemonic)) {
            requireOps(mnemonic, ops, 0, 1, lineNo);
            return word(0xD5033F9F);
        }
        if ("dmb".equals(mnemonic)) {
            requireOps(mnemonic, ops, 0, 1, lineNo);
            return word(0xD5033FBF);
        }
        if ("ret".equals(mnemonic)) {
            Reg rn = ops.isEmpty() ? new Reg(30, false, false, false)
                    : parseReg(ops.get(0), lineNo, 1, 1);
            requireOps(mnemonic, ops, 0, 1, lineNo);
            return word(0xD65F0000 | (rn.code() << 5));
        }
        if ("br".equals(mnemonic) || "blr".equals(mnemonic)) {
            requireOps(mnemonic, ops, 1, 1, lineNo);
            Reg rn = parseReg(ops.get(0), lineNo, 1, 1);
            int base = "br".equals(mnemonic) ? 0xD61F0000 : 0xD63F0000;
            return word(base | (rn.code() << 5));
        }
        if ("brk".equals(mnemonic) || "hlt".equals(mnemonic)) {
            requireOps(mnemonic, ops, 1, 1, lineNo);
            long imm = parseImm(ops.get(0), lineNo);
            requireUnsigned(imm, 0xFFFF, "BRK/HLT immediate", lineNo);
            int base = "brk".equals(mnemonic) ? 0xD4200000 : 0xD4400000;
            return word(base | (((int) imm) << 5));
        }
        if ("b".equals(mnemonic) || "bl".equals(mnemonic)) {
            requireOps(mnemonic, ops, 1, 1, lineNo);
            return word(branchWord(pc, ops.get(0), lineNo,
                    "b".equals(mnemonic) ? 0x14000000 : 0x94000000, 26));
        }
        if (mnemonic.startsWith("b.") || isCondBranchMnemonic(mnemonic)) {
            String condText = mnemonic.startsWith("b.")
                    ? mnemonic.substring(2) : mnemonic.substring(1);
            Cond cond = parseCondition(condText, lineNo);
            requireOps(mnemonic, ops, 1, 1, lineNo);
            long target = parseAddress(ops.get(0), lineNo);
            long delta = checkBranchDelta(pc, target, 1L << 20, lineNo);
            int imm19 = (int) ((delta >> 2) & 0x7FFFF);
            return word(0x54000000 | (imm19 << 5) | cond.code);
        }
        if ("cbz".equals(mnemonic) || "cbnz".equals(mnemonic)) {
            requireOps(mnemonic, ops, 2, 2, lineNo);
            Reg rt = parseReg(ops.get(0), lineNo, 1, 0);
            long target = parseAddress(ops.get(1), lineNo);
            long delta = checkBranchDelta(pc, target, 1L << 20, lineNo);
            int imm19 = (int) ((delta >> 2) & 0x7FFFF);
            int base = 0x34000000 | (rt.w ? 0 : 0x80000000)
                    | ("cbnz".equals(mnemonic) ? 0x01000000 : 0);
            return word(base | (imm19 << 5) | rt.code());
        }
        if ("tbz".equals(mnemonic) || "tbnz".equals(mnemonic)) {
            requireOps(mnemonic, ops, 3, 3, lineNo);
            Reg rt = parseReg(ops.get(0), lineNo, 1, 0);
            long bit = parseImm(ops.get(1), lineNo);
            requireUnsigned(bit, rt.w ? 31 : 63, "Test bit", lineNo);
            long target = parseAddress(ops.get(2), lineNo);
            long delta = checkBranchDelta(pc, target, 1L << 15, lineNo);
            int imm14 = (int) ((delta >> 2) & 0x3FFF);
            int base = 0x36000000
                    | (((int) (bit >> 5) & 1) << 31)
                    | ("tbnz".equals(mnemonic) ? 0x01000000 : 0)
                    | (((int) bit & 0x1F) << 19);
            return word(base | (imm14 << 5) | rt.code());
        }

        if ("adr".equals(mnemonic) || "adrp".equals(mnemonic)) {
            requireOps(mnemonic, ops, 2, 2, lineNo);
            Reg rd = parseReg(ops.get(0), lineNo, 1, 1);
            long target = parseAddress(ops.get(1), lineNo);
            boolean page = "adrp".equals(mnemonic);
            long delta = page ? ((target >> 12) - (pc >> 12)) : (target - pc);
            long limit = page ? (1L << 20) : (1L << 20);
            if (delta < -limit || delta >= limit) {
                throw new AssemblyException("ADR/ADRP target is out of range", lineNo);
            }
            long imm21 = delta & 0x1FFFFF;
            int immlo = (int) (imm21 & 3);
            int immhi = (int) ((imm21 >> 2) & 0x7FFFF);
            int base = page ? 0x90000000 : 0x10000000;
            return word(base | (immlo << 29) | (immhi << 5) | rd.code());
        }

        if ("movz".equals(mnemonic) || "movn".equals(mnemonic) || "movk".equals(mnemonic)) {
            requireOps(mnemonic, ops, 2, 3, lineNo);
            Reg rd = parseReg(ops.get(0), lineNo, 1, 1);
            long imm = parseImm(ops.get(1), lineNo);
            requireUnsigned(imm, 0xFFFF, "Move immediate", lineNo);
            int hw = 0;
            if (ops.size() == 3) {
                Shift shift = parseShift(ops.get(2), lineNo);
                if (shift.type != 0) throw new AssemblyException("Use LSL for this instruction", lineNo);
                hw = shift.amount / 16;
                if (shift.amount % 16 != 0 || hw > (rd.w ? 1 : 3)) {
                    throw new AssemblyException("Shift must be 0, 16, 32, or 48", lineNo);
                }
            }
            int base;
            if ("movz".equals(mnemonic)) base = 0x52800000;
            else if ("movn".equals(mnemonic)) base = 0x12800000;
            else base = 0x72800000;
            if (!rd.w) base |= 0x80000000;
            return word(base | (hw << 21) | (((int) imm) << 5) | rd.code());
        }

        if ("mov".equals(mnemonic)) return assembleMov(ops, lineNo);
        if ("mvn".equals(mnemonic)) {
            requireOps(mnemonic, ops, 2, 3, lineNo);
            Reg rd = parseReg(ops.get(0), lineNo, 1, 1);
            Reg rm = parseReg(ops.get(1), lineNo, 1, 1);
            requireSameWidth(rd, rm, lineNo);
            Shift shift = ops.size() == 3 ? parseShift(ops.get(2), lineNo)
                    : new Shift(0, 0);
            return word(logicalRegBase("orn", rd.w) | (shift.type << 22)
                    | (shift.amount << 10) | (rm.code() << 16) | (31 << 5) | rd.code());
        }

        if ("add".equals(mnemonic) || "adds".equals(mnemonic)
                || "sub".equals(mnemonic) || "subs".equals(mnemonic)
                || "cmp".equals(mnemonic) || "cmn".equals(mnemonic)
                || "neg".equals(mnemonic) || "negs".equals(mnemonic)) {
            return assembleAddSub(mnemonic, ops, lineNo);
        }

        if ("and".equals(mnemonic) || "orr".equals(mnemonic)
                || "eor".equals(mnemonic) || "ands".equals(mnemonic)) {
            return assembleLogical(mnemonic, ops, lineNo);
        }
        if ("bic".equals(mnemonic) || "orn".equals(mnemonic)
                || "eon".equals(mnemonic) || "bics".equals(mnemonic)) {
            return assembleLogicalReg(mnemonic, ops, lineNo);
        }
        if ("tst".equals(mnemonic)) {
            requireOps(mnemonic, ops, 2, 3, lineNo);
            Reg rn = parseReg(ops.get(0), lineNo, 1, 1);
            if (isImmediateToken(ops.get(1))) {
                if (ops.size() != 2) throw new AssemblyException("Unexpected operand", lineNo);
                Reg rd = new Reg(31, rn.w, false, true);
                return word(encodeLogicalImm("ands", rd, rn, ops.get(1), lineNo));
            }
            Reg rm = parseReg(ops.get(1), lineNo, 1, 1);
            requireSameWidth(rn, rm, lineNo);
            Shift shift = ops.size() == 3 ? parseShift(ops.get(2), lineNo)
                    : new Shift(0, 0);
            return word(logicalRegBase("ands", rn.w) | (shift.type << 22)
                    | (shift.amount << 10) | (rm.code() << 16) | (rn.code() << 5) | 31);
        }

        if ("lsl".equals(mnemonic) || "lsr".equals(mnemonic)
                || "asr".equals(mnemonic) || "ror".equals(mnemonic)) {
            return assembleShiftAlias(mnemonic, ops, lineNo);
        }
        if ("lslv".equals(mnemonic) || "lsrv".equals(mnemonic)
                || "asrv".equals(mnemonic) || "rorv".equals(mnemonic)) {
            requireOps(mnemonic, ops, 3, 3, lineNo);
            Reg rd = parseReg(ops.get(0), lineNo, 1, 1);
            Reg rn = parseReg(ops.get(1), lineNo, 1, 1);
            Reg rm = parseReg(ops.get(2), lineNo, 1, 1);
            requireSameWidth(rd, rn, lineNo);
            requireSameWidth(rd, rm, lineNo);
            int op = mnemonic.startsWith("lsl") ? 0x2000
                    : mnemonic.startsWith("lsr") ? 0x2400
                    : mnemonic.startsWith("asr") ? 0x2800 : 0x2C00;
            int base = 0x1AC00000 | (rd.w ? 0 : 0x80000000) | op;
            return word(base | (rm.code() << 16) | (rn.code() << 5) | rd.code());
        }

        if ("ubfm".equals(mnemonic) || "sbfm".equals(mnemonic) || "bfm".equals(mnemonic)) {
            requireOps(mnemonic, ops, 4, 4, lineNo);
            Reg rd = parseReg(ops.get(0), lineNo, 1, 1);
            Reg rn = parseReg(ops.get(1), lineNo, 1, 1);
            requireSameWidth(rd, rn, lineNo);
            long immr = parseImm(ops.get(2), lineNo);
            long imms = parseImm(ops.get(3), lineNo);
            int width = rd.w ? 32 : 64;
            requireUnsigned(immr, width - 1, "immr", lineNo);
            requireUnsigned(imms, width - 1, "imms", lineNo);
            return word(bitfieldBase(mnemonic, rd.w) | (((int) immr) << 16)
                    | (((int) imms) << 10) | (rn.code() << 5) | rd.code());
        }
        if ("ubfx".equals(mnemonic) || "sbfx".equals(mnemonic)) {
            requireOps(mnemonic, ops, 4, 4, lineNo);
            Reg rd = parseReg(ops.get(0), lineNo, 1, 1);
            Reg rn = parseReg(ops.get(1), lineNo, 1, 1);
            requireSameWidth(rd, rn, lineNo);
            long lsb = parseImm(ops.get(2), lineNo);
            long width = parseImm(ops.get(3), lineNo);
            int size = rd.w ? 32 : 64;
            requireUnsigned(lsb, size - 1, "lsb", lineNo);
            if (width < 1 || lsb + width > size) {
                throw new AssemblyException("Bitfield width is out of range", lineNo);
            }
            String baseName = "ubfx".equals(mnemonic) ? "ubfm" : "sbfm";
            return word(bitfieldBase(baseName, rd.w) | (((int) lsb) << 16)
                    | (((int) (lsb + width - 1)) << 10) | (rn.code() << 5) | rd.code());
        }
        if ("bfi".equals(mnemonic) || "bfxil".equals(mnemonic)) {
            requireOps(mnemonic, ops, 4, 4, lineNo);
            Reg rd = parseReg(ops.get(0), lineNo, 1, 1);
            Reg rn = parseReg(ops.get(1), lineNo, 1, 1);
            requireSameWidth(rd, rn, lineNo);
            long lsb = parseImm(ops.get(2), lineNo);
            long width = parseImm(ops.get(3), lineNo);
            int size = rd.w ? 32 : 64;
            requireUnsigned(lsb, size - 1, "lsb", lineNo);
            if (width < 1 || lsb + width > size) {
                throw new AssemblyException("Bitfield width is out of range", lineNo);
            }
            int immr;
            int imms;
            if ("bfi".equals(mnemonic)) {
                immr = (int) ((size - lsb) % size);
                imms = (int) (width - 1);
            } else {
                immr = (int) lsb;
                imms = (int) (lsb + width - 1);
            }
            return word(bitfieldBase("bfm", rd.w) | (immr << 16) | (imms << 10)
                    | (rn.code() << 5) | rd.code());
        }
        if ("uxtb".equals(mnemonic) || "uxth".equals(mnemonic)
                || "uxtw".equals(mnemonic) || "uxtx".equals(mnemonic)
                || "sxtb".equals(mnemonic) || "sxth".equals(mnemonic)
                || "sxtw".equals(mnemonic) || "sxtx".equals(mnemonic)) {
            requireOps(mnemonic, ops, 2, 2, lineNo);
            Reg rd = parseReg(ops.get(0), lineNo, 1, 1);
            Reg rn = parseReg(ops.get(1), lineNo, 1, 1);
            int imms;
            boolean signed = mnemonic.charAt(0) == 's';
            if (mnemonic.endsWith("b")) imms = 7;
            else if (mnemonic.endsWith("h")) imms = 15;
            else if (mnemonic.endsWith("w")) imms = 31;
            else imms = 63;
            if (rd.w && imms > 31) {
                throw new AssemblyException("This extend needs a 64-bit destination", lineNo);
            }
            String baseName = signed ? "sbfm" : "ubfm";
            return word(bitfieldBase(baseName, rd.w) | (imms << 10)
                    | (rn.code() << 5) | rd.code());
        }
        if ("extr".equals(mnemonic)) {
            requireOps(mnemonic, ops, 4, 4, lineNo);
            Reg rd = parseReg(ops.get(0), lineNo, 1, 1);
            Reg rn = parseReg(ops.get(1), lineNo, 1, 1);
            Reg rm = parseReg(ops.get(2), lineNo, 1, 1);
            requireSameWidth(rd, rn, lineNo);
            requireSameWidth(rd, rm, lineNo);
            long lsb = parseImm(ops.get(3), lineNo);
            requireUnsigned(lsb, (rd.w ? 32 : 64) - 1, "lsb", lineNo);
            int base = rd.w ? 0x13800000 : 0x93C00000;
            return word(base | (rm.code() << 16) | (((int) lsb) << 10)
                    | (rn.code() << 5) | rd.code());
        }

        if ("csel".equals(mnemonic) || "csinc".equals(mnemonic)
                || "csinv".equals(mnemonic) || "csneg".equals(mnemonic)) {
            requireOps(mnemonic, ops, 4, 4, lineNo);
            Reg rd = parseReg(ops.get(0), lineNo, 1, 1);
            Reg rn = parseReg(ops.get(1), lineNo, 1, 1);
            Reg rm = parseReg(ops.get(2), lineNo, 1, 1);
            requireSameWidth(rd, rn, lineNo);
            requireSameWidth(rd, rm, lineNo);
            Cond cond = parseCondition(ops.get(3), lineNo);
            int base;
            if ("csel".equals(mnemonic)) base = 0x1A800000;
            else if ("csinc".equals(mnemonic)) base = 0x1A800400;
            else if ("csinv".equals(mnemonic)) base = 0x5A800000;
            else base = 0x5A800400;
            if (!rd.w) base |= 0x80000000;
            return word(base | (rm.code() << 16) | (cond.code << 12)
                    | (rn.code() << 5) | rd.code());
        }
        if ("cset".equals(mnemonic) || "csetm".equals(mnemonic)
                || "cinc".equals(mnemonic) || "cinv".equals(mnemonic)
                || "cneg".equals(mnemonic)) {
            boolean oneSource = "cinc".equals(mnemonic) || "cinv".equals(mnemonic)
                    || "cneg".equals(mnemonic);
            requireOps(mnemonic, ops, oneSource ? 3 : 2, oneSource ? 3 : 2, lineNo);
            Reg rd = parseReg(ops.get(0), lineNo, 1, 1);
            Reg rn = oneSource ? parseReg(ops.get(1), lineNo, 1, 1)
                    : new Reg(31, rd.w, false, true);
            if (oneSource) requireSameWidth(rd, rn, lineNo);
            Cond cond = parseCondition(ops.get(oneSource ? 2 : 1), lineNo);
            int inv = cond.code ^ 1;
            String real;
            if ("cset".equals(mnemonic) || "cinc".equals(mnemonic)) real = "csinc";
            else if ("csetm".equals(mnemonic) || "cinv".equals(mnemonic)) real = "csinv";
            else real = "csneg";
            int base;
            if ("csinc".equals(real)) base = 0x1A800400;
            else if ("csinv".equals(real)) base = 0x5A800000;
            else base = 0x5A800400;
            if (!rd.w) base |= 0x80000000;
            return word(base | (rn.code() << 16) | (inv << 12)
                    | (rn.code() << 5) | rd.code());
        }
        if ("ccmp".equals(mnemonic) || "ccmn".equals(mnemonic)) {
            requireOps(mnemonic, ops, 4, 4, lineNo);
            Reg rn = parseReg(ops.get(0), lineNo, 1, 1);
            long nzcv = parseImm(ops.get(2), lineNo);
            requireUnsigned(nzcv, 15, "NZCV", lineNo);
            Cond cond = parseCondition(ops.get(3), lineNo);
            boolean immediate = isImmediateToken(ops.get(1));
            long operand;
            int rm = 0;
            if (immediate) {
                operand = parseImm(ops.get(1), lineNo);
                requireUnsigned(operand, 31, "Immediate", lineNo);
                rm = (int) operand;
            } else {
                Reg rmReg = parseReg(ops.get(1), lineNo, 1, 1);
                requireSameWidth(rn, rmReg, lineNo);
                rm = rmReg.code();
            }
            int base = 0x3A400000 | (rn.w ? 0 : 0x80000000)
                    | ("ccmp".equals(mnemonic) ? 0x40000000 : 0)
                    | (immediate ? 0x800 : 0);
            return word(base | (rm << 16) | (cond.code << 12)
                    | (rn.code() << 5) | ((int) nzcv));
        }

        if ("mul".equals(mnemonic) || "mneg".equals(mnemonic)) {
            requireOps(mnemonic, ops, 3, 3, lineNo);
            Reg rd = parseReg(ops.get(0), lineNo, 1, 1);
            Reg rn = parseReg(ops.get(1), lineNo, 1, 1);
            Reg rm = parseReg(ops.get(2), lineNo, 1, 1);
            requireSameWidth(rd, rn, lineNo);
            requireSameWidth(rd, rm, lineNo);
            int base = 0x1B000000 | (rd.w ? 0 : 0x80000000)
                    | ("mneg".equals(mnemonic) ? 0x8000 : 0);
            return word(base | (rm.code() << 16) | (31 << 10)
                    | (rn.code() << 5) | rd.code());
        }
        if ("madd".equals(mnemonic) || "msub".equals(mnemonic)) {
            requireOps(mnemonic, ops, 4, 4, lineNo);
            Reg rd = parseReg(ops.get(0), lineNo, 1, 1);
            Reg rn = parseReg(ops.get(1), lineNo, 1, 1);
            Reg rm = parseReg(ops.get(2), lineNo, 1, 1);
            Reg ra = parseReg(ops.get(3), lineNo, 1, 1);
            requireSameWidth(rd, rn, lineNo);
            requireSameWidth(rd, rm, lineNo);
            requireSameWidth(rd, ra, lineNo);
            int base = 0x1B000000 | (rd.w ? 0 : 0x80000000)
                    | ("msub".equals(mnemonic) ? 0x8000 : 0);
            return word(base | (rm.code() << 16) | (ra.code() << 10)
                    | (rn.code() << 5) | rd.code());
        }
        if ("sdiv".equals(mnemonic) || "udiv".equals(mnemonic)) {
            requireOps(mnemonic, ops, 3, 3, lineNo);
            Reg rd = parseReg(ops.get(0), lineNo, 1, 1);
            Reg rn = parseReg(ops.get(1), lineNo, 1, 1);
            Reg rm = parseReg(ops.get(2), lineNo, 1, 1);
            requireSameWidth(rd, rn, lineNo);
            requireSameWidth(rd, rm, lineNo);
            int base = 0x1AC00800 | (rd.w ? 0 : 0x80000000)
                    | ("sdiv".equals(mnemonic) ? 0x400 : 0);
            return word(base | (rm.code() << 16) | (rn.code() << 5) | rd.code());
        }
        if ("smull".equals(mnemonic) || "umull".equals(mnemonic)) {
            requireOps(mnemonic, ops, 3, 3, lineNo);
            Reg rd = parseReg(ops.get(0), lineNo, 1, 1);
            Reg rn = parseReg(ops.get(1), lineNo, 1, 1);
            Reg rm = parseReg(ops.get(2), lineNo, 1, 1);
            if (rd.w) throw new AssemblyException("Destination must be a 64-bit register", lineNo);
            int base = "smull".equals(mnemonic) ? 0x9B200000 : 0x9BA00000;
            return word(base | (rm.code() << 16) | (31 << 10)
                    | (rn.code() << 5) | rd.code());
        }
        if ("smaddl".equals(mnemonic) || "smsubl".equals(mnemonic)
                || "umaddl".equals(mnemonic) || "umsubl".equals(mnemonic)) {
            requireOps(mnemonic, ops, 4, 4, lineNo);
            Reg rd = parseReg(ops.get(0), lineNo, 1, 1);
            Reg rn = parseReg(ops.get(1), lineNo, 1, 1);
            Reg rm = parseReg(ops.get(2), lineNo, 1, 1);
            Reg ra = parseReg(ops.get(3), lineNo, 1, 1);
            if (rd.w || ra.w) {
                throw new AssemblyException("Destination and addend must be 64-bit registers", lineNo);
            }
            int base = mnemonic.startsWith("s") ? 0x9B200000 : 0x9BA00000;
            if (!mnemonic.endsWith("addl")) base |= 0x8000;
            return word(base | (rm.code() << 16) | (ra.code() << 10)
                    | (rn.code() << 5) | rd.code());
        }
        if ("smulh".equals(mnemonic) || "umulh".equals(mnemonic)) {
            requireOps(mnemonic, ops, 3, 3, lineNo);
            Reg rd = parseReg(ops.get(0), lineNo, 1, 1);
            Reg rn = parseReg(ops.get(1), lineNo, 1, 1);
            Reg rm = parseReg(ops.get(2), lineNo, 1, 1);
            if (rd.w || rn.w || rm.w) {
                throw new AssemblyException("Registers must be 64-bit", lineNo);
            }
            int base = "smulh".equals(mnemonic) ? 0x9B407C00 : 0x9BC07C00;
            return word(base | (rm.code() << 16) | (rn.code() << 5) | rd.code());
        }
        if ("clz".equals(mnemonic) || "cls".equals(mnemonic)
                || "rbit".equals(mnemonic) || "rev".equals(mnemonic)
                || "rev16".equals(mnemonic) || "rev32".equals(mnemonic)) {
            requireOps(mnemonic, ops, 2, 2, lineNo);
            Reg rd = parseReg(ops.get(0), lineNo, 1, 1);
            Reg rn = parseReg(ops.get(1), lineNo, 1, 1);
            requireSameWidth(rd, rn, lineNo);
            int op = "rbit".equals(mnemonic) ? 0
                    : "rev16".equals(mnemonic) ? 0x400
                    : "rev32".equals(mnemonic) ? 0x800
                    : "rev".equals(mnemonic) ? (rd.w ? 0x800 : 0xC00)
                    : "clz".equals(mnemonic) ? 0x1000 : 0x1400;
            if ("rev32".equals(mnemonic) && rd.w) {
                throw new AssemblyException("REV32 needs a 64-bit register", lineNo);
            }
            int base = 0x5AC00000 | (rd.w ? 0 : 0x80000000) | op;
            return word(base | (rn.code() << 5) | rd.code());
        }

        if (isLoadStoreMnemonic(mnemonic) || "ldp".equals(mnemonic)
                || "stp".equals(mnemonic) || "ldpsw".equals(mnemonic)
                || "ldnp".equals(mnemonic) || "stnp".equals(mnemonic)) {
            return assembleLoadStore(pc, mnemonic, ops, lineNo);
        }

        if ("ldadd".equals(mnemonic) || "ldadda".equals(mnemonic)
                || "ldaddal".equals(mnemonic) || "ldaddl".equals(mnemonic)
                || "swp".equals(mnemonic) || "swpa".equals(mnemonic)
                || "swpal".equals(mnemonic) || "swpl".equals(mnemonic)
                || "cas".equals(mnemonic) || "casa".equals(mnemonic)
                || "casal".equals(mnemonic) || "casl".equals(mnemonic)
                || "ldxr".equals(mnemonic) || "stxr".equals(mnemonic)
                || "ldaxr".equals(mnemonic) || "stlxr".equals(mnemonic)) {
            return assembleAtomic(mnemonic, ops, lineNo);
        }

        throw new AssemblyException("Unsupported instruction: " + mnemonic
                + ". Use a supported instruction or .word bytes.", lineNo);
    }

    private static boolean isCondBranchMnemonic(String mnemonic) {
        if (mnemonic.length() != 3 || mnemonic.charAt(0) != 'b') return false;
        String cond = mnemonic.substring(1);
        return cond.equals("eq") || cond.equals("ne") || cond.equals("cs")
                || cond.equals("hs") || cond.equals("cc") || cond.equals("lo")
                || cond.equals("mi") || cond.equals("pl") || cond.equals("vs")
                || cond.equals("vc") || cond.equals("hi") || cond.equals("ls")
                || cond.equals("ge") || cond.equals("lt") || cond.equals("gt")
                || cond.equals("le") || cond.equals("al") || cond.equals("nv");
    }

    private static boolean isImmediateToken(String token) {
        if (token == null) return false;
        String t = token.trim();
        if (t.startsWith("#")) return true;
        return t.matches("-?(0[xX][0-9a-fA-F]+|\\d+)");
    }

    private static boolean isLoadStoreMnemonic(String mnemonic) {
        switch (mnemonic) {
            case "ldr": case "str": case "ldrb": case "strb":
            case "ldrh": case "strh": case "ldrsb": case "ldrsh": case "ldrsw":
            case "ldur": case "stur": case "ldurb": case "sturb":
            case "ldurh": case "sturh": case "ldursb": case "ldursh":
            case "ldursw": case "ldtr": case "sttr": case "ldtrb": case "sttrb":
            case "ldtrh": case "sttrh": case "ldtrsb": case "ldtrsh":
            case "ldtrsw": case "prfm": case "prfum":
                return true;
            default:
                return false;
        }
    }

    private static byte[] word(int value) {
        byte[] bytes = new byte[4];
        putLe32(bytes, 0, value);
        return bytes;
    }

    private static void putLe32(byte[] buf, int off, int value) {
        buf[off] = (byte) (value & 0xFF);
        buf[off + 1] = (byte) ((value >>> 8) & 0xFF);
        buf[off + 2] = (byte) ((value >>> 16) & 0xFF);
        buf[off + 3] = (byte) ((value >>> 24) & 0xFF);
    }

    private static void putLe64(byte[] buf, int off, long value) {
        for (int i = 0; i < 8; i++) {
            buf[off + i] = (byte) ((value >>> (8 * i)) & 0xFF);
        }
    }

    // ------------------------------------------------------------ text helpers

    private static String stripComment(String line) {
        boolean inQuote = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') inQuote = !inQuote;
            if (inQuote) continue;
            if (c == ';') return line.substring(0, i);
            if (c == '/' && i + 1 < line.length() && line.charAt(i + 1) == '/') {
                return line.substring(0, i);
            }
        }
        return line;
    }

    private static List<String> splitOperands(String text, int lineNo)
            throws AssemblyException {
        List<String> out = new ArrayList<>();
        int depth = 0;
        int start = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '[' || c == '{') depth++;
            else if (c == ']' || c == '}') depth--;
            if (depth < 0) throw new AssemblyException("Unbalanced brackets", lineNo);
            if (c == ',' && depth == 0) {
                String part = text.substring(start, i).trim();
                if (part.isEmpty()) throw new AssemblyException("Missing operand", lineNo);
                out.add(part);
                start = i + 1;
            }
        }
        if (depth != 0) throw new AssemblyException("Unbalanced brackets", lineNo);
        String last = text.substring(start).trim();
        if (last.isEmpty()) throw new AssemblyException("Missing operand", lineNo);
        out.add(last);
        return out;
    }

    private static void requireOps(String mnemonic, List<String> ops, int count, int lineNo)
            throws AssemblyException {
        requireOps(mnemonic, ops, count, count, lineNo);
    }

    private static void requireOps(String mnemonic, List<String> ops, int min, int max, int lineNo)
            throws AssemblyException {
        if (ops.size() < min || ops.size() > max) {
            throw new AssemblyException(mnemonic.toUpperCase(Locale.ROOT)
                    + " expects " + (min == max ? String.valueOf(min) : min + " to " + max)
                    + " operands but got " + ops.size(), lineNo);
        }
    }

    private static Reg parseReg(String token, int lineNo, int min, int max)
            throws AssemblyException {
        String t = token == null ? "" : token.trim().toLowerCase(Locale.ROOT);
        switch (t) {
            case "sp": return new Reg(31, false, true, false);
            case "wsp": return new Reg(31, true, true, false);
            case "xzr": return new Reg(31, false, false, true);
            case "wzr": return new Reg(31, true, false, true);
            case "fp": case "xfp": return new Reg(29, false, false, false);
            case "lr": case "xlr": return new Reg(30, false, false, false);
            case "xsp": return new Reg(15, false, false, false);
            case "xthr": return new Reg(26, false, false, false);
            case "xpp": return new Reg(27, false, false, false);
            case "xdt": return new Reg(21, false, false, false);
            case "xheap": return new Reg(28, false, false, false);
            case "xnull": return new Reg(22, false, false, false);
            default: break;
        }
        if (t.length() < 2 || (t.charAt(0) != 'x' && t.charAt(0) != 'w')) {
            throw new AssemblyException("Invalid register: " + token, lineNo);
        }
        String numText = t.substring(1);
        if (!numText.matches("\\d{1,2}")) {
            throw new AssemblyException("Invalid register: " + token, lineNo);
        }
        int num = Integer.parseInt(numText);
        if (num < 0 || num > 30) {
            throw new AssemblyException("Use SP, WSP, XZR, or WZR instead of " + token.toUpperCase(Locale.ROOT),
                    lineNo);
        }
        return new Reg(num, t.charAt(0) == 'w', false, false);
    }

    private static void requireSameWidth(Reg a, Reg b, int lineNo) throws AssemblyException {
        if (a.w != b.w) {
            throw new AssemblyException("Registers must have the same width", lineNo);
        }
    }

    private static long parseImm(String token, int lineNo) throws AssemblyException {
        if (token == null) throw new AssemblyException("Missing immediate", lineNo);
        String t = token.trim();
        if (t.startsWith("#")) t = t.substring(1).trim();
        if (t.isEmpty()) throw new AssemblyException("Missing immediate", lineNo);
        boolean negative = false;
        if (t.startsWith("-")) {
            negative = true;
            t = t.substring(1).trim();
        } else if (t.startsWith("+")) {
            t = t.substring(1).trim();
        }
        if (t.isEmpty()) throw new AssemblyException("Invalid immediate: " + token, lineNo);
        long value;
        try {
            if (t.startsWith("0x") || t.startsWith("0X")) {
                String hex = t.substring(2);
                if (hex.isEmpty()) throw new NumberFormatException();
                value = Long.parseUnsignedLong(hex, 16);
            } else {
                value = Long.parseLong(t, 10);
            }
        } catch (NumberFormatException e) {
            throw new AssemblyException("Invalid immediate: " + token, lineNo);
        }
        return negative ? -value : value;
    }

    private static long parseAddress(String token, int lineNo) throws AssemblyException {
        String t = token == null ? "" : token.trim();
        if (t.startsWith("#")) t = t.substring(1).trim();
        return parseImm(t, lineNo);
    }

    private static void requireUnsigned(long value, long max, String name, int lineNo)
            throws AssemblyException {
        if (value < 0 || value > max) {
            throw new AssemblyException(name + " is out of range", lineNo);
        }
    }

    private static long checkBranchDelta(long pc, long target, long limit, int lineNo)
            throws AssemblyException {
        long delta = target - pc;
        if ((delta & 3L) != 0) {
            throw new AssemblyException("Branch target must be 4-byte aligned", lineNo);
        }
        if (delta < -limit || delta >= limit) {
            throw new AssemblyException("Branch target is out of range", lineNo);
        }
        return delta;
    }

    private static int branchWord(long pc, String token, int lineNo, int base, int bits)
            throws AssemblyException {
        long target = parseAddress(token, lineNo);
        long limit = 1L << (bits + 1);
        long delta = checkBranchDelta(pc, target, limit, lineNo);
        int imm = (int) ((delta >> 2) & ((1 << bits) - 1));
        return base | imm;
    }

    private static Shift parseShift(String token, int lineNo) throws AssemblyException {
        String t = token.trim().toLowerCase(Locale.ROOT);
        String[] parts = t.split("\\s+", 2);
        String typeText = parts[0];
        int type;
        if ("lsl".equals(typeText)) type = 0;
        else if ("lsr".equals(typeText)) type = 1;
        else if ("asr".equals(typeText)) type = 2;
        else if ("ror".equals(typeText)) type = 3;
        else throw new AssemblyException("Invalid shift: " + token, lineNo);
        int amount = 0;
        if (parts.length == 2 && !parts[1].trim().isEmpty()) {
            long value = parseImm(parts[1], lineNo);
            if (value < 0 || value > 63) {
                throw new AssemblyException("Shift amount is out of range", lineNo);
            }
            amount = (int) value;
        }
        return new Shift(type, amount);
    }

    private static Cond parseCondition(String token, int lineNo) throws AssemblyException {
        String t = token == null ? "" : token.trim().toLowerCase(Locale.ROOT);
        if (t.startsWith("#")) t = t.substring(1);
        switch (t) {
            case "eq": return new Cond(0);
            case "ne": return new Cond(1);
            case "cs": case "hs": return new Cond(2);
            case "cc": case "lo": return new Cond(3);
            case "mi": return new Cond(4);
            case "pl": return new Cond(5);
            case "vs": return new Cond(6);
            case "vc": return new Cond(7);
            case "hi": return new Cond(8);
            case "ls": return new Cond(9);
            case "ge": return new Cond(10);
            case "lt": return new Cond(11);
            case "gt": return new Cond(12);
            case "le": return new Cond(13);
            case "al": return new Cond(14);
            case "nv": return new Cond(15);
            default: throw new AssemblyException("Invalid condition: " + token, lineNo);
        }
    }

    private static boolean isRawHex(String line) {
        String t = line.trim();
        if (t.startsWith("0x") || t.startsWith("0X")) t = t.substring(2);
        if (t.isEmpty()) return false;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (Character.isWhitespace(c)) continue;
            if (Character.digit(c, 16) < 0) return false;
        }
        String clean = t.replaceAll("\\s+", "");
        return clean.length() >= 2 && clean.length() % 2 == 0;
    }

    private static byte[] parseRawHex(String line, int lineNo) throws AssemblyException {
        String t = line.trim();
        if (t.startsWith("0x") || t.startsWith("0X")) t = t.substring(2);
        String clean = t.replaceAll("\\s+", "");
        if (clean.length() % 2 != 0) {
            throw new AssemblyException("Hex bytes need an even number of digits", lineNo);
        }
        byte[] out = new byte[clean.length() / 2];
        for (int i = 0; i < out.length; i++) {
            int hi = Character.digit(clean.charAt(i * 2), 16);
            int lo = Character.digit(clean.charAt(i * 2 + 1), 16);
            if (hi < 0 || lo < 0) {
                throw new AssemblyException("Invalid hex byte", lineNo);
            }
            out[i] = (byte) ((hi << 4) | lo);
        }
        return out;
    }

    private static byte[] assembleDirective(String line, int lineNo) throws AssemblyException {
        int split = 0;
        while (split < line.length() && !Character.isWhitespace(line.charAt(split))) split++;
        String name = line.substring(0, split).toLowerCase(Locale.ROOT);
        String rest = split >= line.length() ? "" : line.substring(split).trim();
        int unit;
        boolean isInst = false;
        if (".byte".equals(name)) unit = 1;
        else if (".hword".equals(name) || ".short".equals(name) || ".2byte".equals(name)) unit = 2;
        else if (".word".equals(name) || ".4byte".equals(name)) unit = 4;
        else if (".inst".equals(name) || ".inst.n".equals(name)) {
            unit = ".inst.n".equals(name) ? 2 : 4;
            isInst = true;
        } else if (".xword".equals(name) || ".quad".equals(name) || ".8byte".equals(name)) unit = 8;
        else throw new AssemblyException("Unsupported directive: " + name, lineNo);

        if (rest.isEmpty()) throw new AssemblyException("Directive needs values", lineNo);
        List<String> values = splitOperands(rest, lineNo);
        ByteArrayOutputStream out = new ByteArrayOutputStream(values.size() * unit);
        for (String valueText : values) {
            long value = parseImm(valueText, lineNo);
            if (unit == 1) {
                if (value < -128 || value > 255) {
                    throw new AssemblyException(".byte value is out of range", lineNo);
                }
                out.write((int) (value & 0xFF));
            } else if (unit == 2) {
                if (value < -32768 || value > 65535) {
                    throw new AssemblyException(".hword value is out of range", lineNo);
                }
                out.write((int) (value & 0xFF));
                out.write((int) ((value >>> 8) & 0xFF));
            } else if (unit == 4) {
                if (value < Integer.MIN_VALUE || value > 0xFFFFFFFFL) {
                    throw new AssemblyException(".word value is out of range", lineNo);
                }
                byte[] b = new byte[4];
                putLe32(b, 0, (int) value);
                out.write(b, 0, 4);
            } else {
                byte[] b = new byte[8];
                putLe64(b, 0, value);
                out.write(b, 0, 8);
            }
        }
        return out.toByteArray();
    }

    // ----------------------------------------------------------- instruction encoders

    private static boolean isRegisterToken(String token) {
        if (token == null) return false;
        String t = token.trim().toLowerCase(Locale.ROOT);
        switch (t) {
            case "sp": case "wsp": case "xzr": case "wzr":
            case "fp": case "lr": case "xfp": case "xlr":
            case "xsp": case "xthr": case "xpp": case "xdt":
            case "xheap": case "xnull":
                return true;
            default:
                break;
        }
        if (t.length() < 2 || (t.charAt(0) != 'x' && t.charAt(0) != 'w')) return false;
        String num = t.substring(1);
        if (!num.matches("\\d{1,2}")) return false;
        int value = Integer.parseInt(num);
        return value >= 0 && value <= 30;
    }

    private static boolean isShiftToken(String token) {
        if (token == null) return false;
        String low = token.trim().toLowerCase(Locale.ROOT);
        String[] parts = low.split("\\s+", 2);
        return "lsl".equals(parts[0]) || "lsr".equals(parts[0])
                || "asr".equals(parts[0]) || "ror".equals(parts[0]);
    }

    private static boolean isExtendToken(String token) {
        if (token == null) return false;
        String low = token.trim().toLowerCase(Locale.ROOT);
        String[] parts = low.split("\\s+", 2);
        switch (parts[0]) {
            case "uxtb": case "uxth": case "uxtw": case "uxtx":
            case "sxtb": case "sxth": case "sxtw": case "sxtx":
                return true;
            default:
                return false;
        }
    }

    private static int parseShiftAmount(String token, int lineNo) throws AssemblyException {
        long value = parseImm(token, lineNo);
        if (value < 0 || value > 63) {
            throw new AssemblyException("Shift amount is out of range", lineNo);
        }
        return (int) value;
    }

    private static byte[] assembleMov(List<String> ops, int lineNo) throws AssemblyException {
        requireOps("mov", ops, 2, 2, lineNo);
        String srcText = ops.get(1);
        if (isImmediateToken(srcText)) {
            Reg rd = parseReg(ops.get(0), lineNo, 1, 1);
            long value = parseImm(srcText, lineNo);
            int bits = rd.w ? 32 : 64;
            long mask = bits == 64 ? -1L : MASK32;
            long u = value & mask;
            if (rd.isSp()) {
                int[] logical = encodeLogicalImmediate(u, bits);
                if (logical == null) {
                    throw new AssemblyException(
                            "Immediate cannot be encoded for SP; use ADD or SUB", lineNo);
                }
                int base = (rd.w ? 0x32000000 : 0xB2000000)
                        | (logical[0] << 22) | (logical[1] << 16) | (logical[2] << 10)
                        | (31 << 5) | rd.code();
                return word(base);
            }
            int chunks = bits / 16;
            int nzCount = 0;
            int nzIndex = -1;
            for (int i = 0; i < chunks; i++) {
                int part = (int) ((u >>> (16 * i)) & 0xFFFF);
                if (part != 0) {
                    nzCount++;
                    nzIndex = i;
                }
            }
            if (nzCount <= 1) {
                int hw = nzCount == 0 ? 0 : nzIndex;
                int imm16 = nzCount == 0 ? 0 : (int) ((u >>> (16 * hw)) & 0xFFFF);
                int base = 0x52800000 | (rd.w ? 0 : 0x80000000)
                        | (hw << 21) | (imm16 << 5) | rd.code();
                return word(base);
            }
            long inv = (~u) & mask;
            int invCount = 0;
            int invIndex = -1;
            for (int i = 0; i < chunks; i++) {
                int part = (int) ((inv >>> (16 * i)) & 0xFFFF);
                if (part != 0) {
                    invCount++;
                    invIndex = i;
                }
            }
            if (invCount <= 1) {
                int hw = invCount == 0 ? 0 : invIndex;
                int imm16 = invCount == 0 ? 0 : (int) ((inv >>> (16 * hw)) & 0xFFFF);
                int base = 0x12800000 | (rd.w ? 0 : 0x80000000)
                        | (hw << 21) | (imm16 << 5) | rd.code();
                return word(base);
            }
            int[] logical = encodeLogicalImmediate(u, bits);
            if (logical != null) {
                int base = (rd.w ? 0x32000000 : 0xB2000000)
                        | (logical[0] << 22) | (logical[1] << 16) | (logical[2] << 10)
                        | (31 << 5) | rd.code();
                return word(base);
            }
            throw new AssemblyException("Immediate cannot be encoded", lineNo);
        }
        Reg rd = parseReg(ops.get(0), lineNo, 1, 1);
        Reg rm = parseReg(srcText, lineNo, 1, 1);
        if (rd.w != rm.w) {
            throw new AssemblyException("Registers must have the same width", lineNo);
        }
        if (rd.isSp() || rm.isSp()) {
            // MOV involving SP is an alias of ADD Rd, Rn, #0.
            if (rd.isSp() && rm.isSp() && rd.w != rm.w) {
                throw new AssemblyException("Registers must have the same width", lineNo);
            }
            int base = 0x11000000 | (rd.w ? 0 : 0x80000000);
            return word(base | (rm.code() << 5) | rd.code());
        }
        int base = rd.w ? 0x2A000000 : 0xAA000000;
        return word(base | (rm.code() << 16) | (31 << 5) | rd.code());
    }

    private static byte[] assembleAddSub(String mnemonic, List<String> ops, int lineNo)
            throws AssemblyException {
        boolean isCmp = "cmp".equals(mnemonic) || "cmn".equals(mnemonic);
        boolean isNeg = "neg".equals(mnemonic) || "negs".equals(mnemonic);
        boolean setFlags = mnemonic.endsWith("s") || isCmp;
        boolean isSub = mnemonic.startsWith("sub") || "cmp".equals(mnemonic) || isNeg;
        if (isCmp || isNeg) {
            requireOps(mnemonic, ops, 2, 3, lineNo);
        } else {
            requireOps(mnemonic, ops, 3, 4, lineNo);
        }
        Reg rd;
        Reg rn;
        int operandIndex;
        if (isCmp) {
            rn = parseReg(ops.get(0), lineNo, 1, 1);
            rd = new Reg(31, rn.w, false, true);
            operandIndex = 1;
        } else if (isNeg) {
            rd = parseReg(ops.get(0), lineNo, 1, 1);
            if (rd.isSp()) {
                throw new AssemblyException("SP cannot be the destination of NEG", lineNo);
            }
            rn = new Reg(31, rd.w, false, true);
            operandIndex = 1;
        } else {
            rd = parseReg(ops.get(0), lineNo, 1, 1);
            rn = parseReg(ops.get(1), lineNo, 1, 1);
            if (rd.w != rn.w) {
                throw new AssemblyException("Registers must have the same width", lineNo);
            }
            operandIndex = 2;
        }
        String src = ops.get(operandIndex);
        boolean hasExtra = ops.size() > operandIndex + 1;
        String extra = hasExtra ? ops.get(operandIndex + 1) : null;
        if (isImmediateToken(src)) {
            if (isNeg) throw new AssemblyException("NEG needs a register", lineNo);
            int shift12 = 0;
            if (extra != null) {
                Shift sh = parseShift(extra, lineNo);
                if (sh.type != 0 || (sh.amount != 0 && sh.amount != 12)) {
                    throw new AssemblyException("Only LSL #0 or LSL #12 is valid here", lineNo);
                }
                shift12 = sh.amount == 12 ? 1 : 0;
            }
            long imm = parseImm(src, lineNo);
            requireUnsigned(imm, 0xFFF, "Immediate", lineNo);
            int base = 0x11000000 | (rd.w ? 0 : 0x80000000)
                    | (isSub ? 0x40000000 : 0) | (setFlags ? 0x20000000 : 0)
                    | (shift12 << 22);
            return word(base | (((int) imm) << 10) | (rn.code() << 5) | rd.code());
        }
        Reg rm = parseReg(src, lineNo, 1, 1);
        if (isNeg && rm.isSp()) {
            throw new AssemblyException("SP cannot be a source of NEG", lineNo);
        }
        boolean explicitExtend = extra != null && isExtendToken(extra);
        boolean explicitShift = extra != null && isShiftToken(extra);
        if (extra != null && !explicitExtend && !explicitShift) {
            throw new AssemblyException("Invalid shift or extend: " + extra, lineNo);
        }
        boolean autoExtended = !isNeg && extra == null && (rd.isSp() || rn.isSp());
        if (explicitExtend || autoExtended) {
            int option;
            int shiftAmount = 0;
            if (explicitExtend) {
                String[] parts = extra.trim().toLowerCase(Locale.ROOT).split("\\s+", 2);
                switch (parts[0]) {
                    case "uxtb": option = 0; break;
                    case "uxth": option = 1; break;
                    case "uxtw": option = 2; break;
                    case "uxtx": option = 3; break;
                    case "sxtb": option = 4; break;
                    case "sxth": option = 5; break;
                    case "sxtw": option = 6; break;
                    default: option = 7; break;
                }
                boolean needsW = option != 3 && option != 7;
                if (rm.w != needsW) {
                    throw new AssemblyException(needsW
                            ? "This extension needs a W register"
                            : "This extension needs an X register", lineNo);
                }
                if (parts.length == 2) {
                    shiftAmount = parseShiftAmount(parts[1], lineNo);
                }
                if (shiftAmount > 4) {
                    throw new AssemblyException("Extend shift is out of range", lineNo);
                }
            } else {
                if (rd.w != rn.w || rd.w != rm.w) {
                    throw new AssemblyException("Registers must have the same width", lineNo);
                }
                if (rd.w != rn.w) {
                    throw new AssemblyException("Registers must have the same width", lineNo);
                }
                option = rn.w ? 2 : 3;
            }
            int base = 0x0B200000 | (rd.w ? 0 : 0x80000000)
                    | (isSub ? 0x40000000 : 0) | (setFlags ? 0x20000000 : 0);
            return word(base | (rm.code() << 16) | (option << 13)
                    | (shiftAmount << 10) | (rn.code() << 5) | rd.code());
        }
        if (!isNeg) {
            if (rd.w != rn.w || rd.w != rm.w) {
                throw new AssemblyException("Registers must have the same width", lineNo);
            }
        } else if (rd.w != rm.w) {
            throw new AssemblyException("Registers must have the same width", lineNo);
        }
        if (rm.isSp() || rd.isSp() || (!isCmp && rn.isSp())) {
            throw new AssemblyException("SP needs the extended-register form", lineNo);
        }
        Shift shift = extra == null ? new Shift(0, 0) : parseShift(extra, lineNo);
        if (shift.type == 3) {
            throw new AssemblyException("ADD and SUB do not support ROR", lineNo);
        }
        int maxShift = rd.w ? 31 : 63;
        if (shift.amount > maxShift) {
            throw new AssemblyException("Shift amount is out of range", lineNo);
        }
        int base = 0x0B000000 | (rd.w ? 0 : 0x80000000)
                | (isSub ? 0x40000000 : 0) | (setFlags ? 0x20000000 : 0);
        return word(base | (shift.type << 22) | (shift.amount << 10)
                | (rm.code() << 16) | (rn.code() << 5) | rd.code());
    }

    private static int logicalRegBase(String mnemonic, boolean w) {
        int base = w ? 0x0A000000 : 0x8A000000;
        int opc;
        int invert = 0;
        switch (mnemonic) {
            case "and": opc = 0; break;
            case "bic": opc = 0; invert = 1; break;
            case "orr": opc = 1; break;
            case "orn": opc = 1; invert = 1; break;
            case "eor": opc = 2; break;
            case "eon": opc = 2; invert = 1; break;
            case "ands": opc = 3; break;
            case "bics": opc = 3; invert = 1; break;
            default: opc = 0; break;
        }
        return base | (opc << 29) | (invert << 21);
    }

    private static byte[] assembleLogical(String mnemonic, List<String> ops, int lineNo)
            throws AssemblyException {
        requireOps(mnemonic, ops, 3, 4, lineNo);
        Reg rd = parseReg(ops.get(0), lineNo, 1, 1);
        Reg rn = parseReg(ops.get(1), lineNo, 1, 1);
        if (rd.w != rn.w) {
            throw new AssemblyException("Registers must have the same width", lineNo);
        }
        String operand = ops.get(2);
        if (isImmediateToken(operand)) {
            if (ops.size() != 3) throw new AssemblyException("Unexpected operand", lineNo);
            return word(encodeLogicalImm(mnemonic, rd, rn, operand, lineNo));
        }
        Reg rm = parseReg(operand, lineNo, 1, 1);
        if (rm.w != rd.w) {
            throw new AssemblyException("Registers must have the same width", lineNo);
        }
        if (rm.isSp()) {
            throw new AssemblyException("SP cannot be a source of a logical operation", lineNo);
        }
        Shift shift = ops.size() == 4 ? parseShift(ops.get(3), lineNo) : new Shift(0, 0);
        int maxShift = rd.w ? 31 : 63;
        if (shift.amount > maxShift) {
            throw new AssemblyException("Shift amount is out of range", lineNo);
        }
        int base = logicalRegBase(mnemonic, rd.w);
        return word(base | (shift.type << 22) | (shift.amount << 10)
                | (rm.code() << 16) | (rn.code() << 5) | rd.code());
    }

    private static byte[] assembleLogicalReg(String mnemonic, List<String> ops, int lineNo)
            throws AssemblyException {
        requireOps(mnemonic, ops, 3, 4, lineNo);
        Reg rd = parseReg(ops.get(0), lineNo, 1, 1);
        Reg rn = parseReg(ops.get(1), lineNo, 1, 1);
        Reg rm = parseReg(ops.get(2), lineNo, 1, 1);
        if (rd.w != rn.w || rd.w != rm.w) {
            throw new AssemblyException("Registers must have the same width", lineNo);
        }
        if (rm.isSp()) {
            throw new AssemblyException("SP cannot be a source of a logical operation", lineNo);
        }
        Shift shift = ops.size() == 4 ? parseShift(ops.get(3), lineNo) : new Shift(0, 0);
        int maxShift = rd.w ? 31 : 63;
        if (shift.amount > maxShift) {
            throw new AssemblyException("Shift amount is out of range", lineNo);
        }
        int base = logicalRegBase(mnemonic, rd.w);
        return word(base | (shift.type << 22) | (shift.amount << 10)
                | (rm.code() << 16) | (rn.code() << 5) | rd.code());
    }

    private static int encodeLogicalImm(String mnemonic, Reg rd, Reg rn, String immToken,
                                        int lineNo) throws AssemblyException {
        long imm = parseImm(immToken, lineNo);
        int bits = rd.w ? 32 : 64;
        long mask = bits == 64 ? -1L : MASK32;
        int[] encoded = encodeLogicalImmediate(imm & mask, bits);
        if (encoded == null) {
            throw new AssemblyException(
                    "Immediate cannot be encoded as a logical bitmask", lineNo);
        }
        int opc;
        switch (mnemonic) {
            case "and": opc = 0; break;
            case "orr": opc = 1; break;
            case "eor": opc = 2; break;
            default: opc = 3; break;
        }
        int base = (rd.w ? 0x12000000 : 0x92000000) | (opc << 29);
        return base | (encoded[0] << 22) | (encoded[1] << 16) | (encoded[2] << 10)
                | (rn.code() << 5) | rd.code();
    }

    /**
     * Finds the N, immr, and imms fields for a logical bitmask, or returns null
     * when the value is not encodable.
     */
    private static int[] encodeLogicalImmediate(long value, int bits) {
        long mask = bits == 64 ? -1L : MASK32;
        value &= mask;
        if (value == 0 || value == mask) return null;
        int esize = 0;
        long element = 0;
        for (int candidate = 2; candidate <= bits; candidate <<= 1) {
            long emask = candidate == 64 ? -1L : ((1L << candidate) - 1);
            long e = value & emask;
            long repeated = 0;
            for (int pos = 0; pos < bits; pos += candidate) {
                repeated |= e << pos;
            }
            if ((repeated & mask) == value) {
                esize = candidate;
                element = e;
                break;
            }
        }
        if (esize == 0) return null;
        int foundK = -1;
        int foundR = -1;
        for (int k = 1; k < esize; k++) {
            long ones = (1L << k) - 1;
            for (int r = 0; r < esize; r++) {
                if (rotateRightWidth(ones, r, esize) == element) {
                    foundK = k;
                    foundR = r;
                    break;
                }
            }
            if (foundK >= 0) break;
        }
        if (foundK < 0) return null;
        int n = esize == 64 ? 1 : 0;
        int imms = ((~(2 * esize - 1)) & 0x3F) | (foundK - 1);
        int immr = foundR & (esize - 1);
        return new int[]{n, immr, imms};
    }

    private static long rotateRightWidth(long value, int amount, int width) {
        if (width == 64) {
            if (amount == 0) return value;
            return (value >>> amount) | (value << (64 - amount));
        }
        long mask = (1L << width) - 1;
        value &= mask;
        int a = amount % width;
        if (a == 0) return value;
        return ((value >>> a) | (value << (width - a))) & mask;
    }

    private static byte[] assembleShiftAlias(String mnemonic, List<String> ops, int lineNo)
            throws AssemblyException {
        requireOps(mnemonic, ops, 3, 3, lineNo);
        Reg rd = parseReg(ops.get(0), lineNo, 1, 1);
        Reg rn = parseReg(ops.get(1), lineNo, 1, 1);
        if (rd.w != rn.w) {
            throw new AssemblyException("Registers must have the same width", lineNo);
        }
        String amountText = ops.get(2);
        boolean registerForm = !isImmediateToken(amountText);
        if (registerForm) {
            Reg rm = parseReg(amountText, lineNo, 1, 1);
            if (rd.w != rm.w) {
                throw new AssemblyException("Registers must have the same width", lineNo);
            }
            int op = "lsl".equals(mnemonic) ? 0x2000
                    : "lsr".equals(mnemonic) ? 0x2400
                    : "asr".equals(mnemonic) ? 0x2800 : 0x2C00;
            int base = 0x1AC00000 | (rd.w ? 0 : 0x80000000) | op;
            return word(base | (rm.code() << 16) | (rn.code() << 5) | rd.code());
        }
        long amount = parseImm(amountText, lineNo);
        int size = rd.w ? 32 : 64;
        if (amount < 0 || amount >= size) {
            throw new AssemblyException("Shift amount is out of range", lineNo);
        }
        int shift = (int) amount;
        int immr;
        int imms;
        int base;
        if ("lsl".equals(mnemonic)) {
            immr = (size - shift) % size;
            imms = size - 1 - shift;
            base = rd.w ? 0x53000000 : 0xD3400000;
        } else if ("lsr".equals(mnemonic)) {
            immr = shift;
            imms = size - 1;
            base = rd.w ? 0x53000000 : 0xD3400000;
        } else if ("asr".equals(mnemonic)) {
            immr = shift;
            imms = size - 1;
            base = rd.w ? 0x13000000 : 0x93400000;
        } else {
            base = rd.w ? 0x13800000 : 0x93C00000;
            return word(base | (rn.code() << 16) | (shift << 10)
                    | (rn.code() << 5) | rd.code());
        }
        return word(base | (immr << 16) | (imms << 10)
                | (rn.code() << 5) | rd.code());
    }

    private static int bitfieldBase(String mnemonic, boolean w) {
        if ("ubfm".equals(mnemonic)) return w ? 0x53000000 : 0xD3400000;
        if ("sbfm".equals(mnemonic)) return w ? 0x13000000 : 0x93400000;
        return w ? 0x33000000 : 0xB3400000;
    }

    private static final class MemOp {
        Reg base;
        boolean isRegisterIndex;
        long imm;
        Reg index;
        int extendOption;
        int shiftAmount;
        boolean preIndex;
        boolean postIndex;
        boolean hasPostImmediate;
        long postImm;
    }

    private static byte[] assembleLoadStore(long pc, String mnemonic, List<String> ops,
                                            int lineNo) throws AssemblyException {
        if ("ldp".equals(mnemonic) || "stp".equals(mnemonic)
                || "ldpsw".equals(mnemonic) || "ldnp".equals(mnemonic)
                || "stnp".equals(mnemonic)) {
            return assemblePair(mnemonic, ops, lineNo);
        }

        int size;
        int opc;
        boolean forceUnscaled = false;
        int forceMode = 0;
        boolean prefetch = false;
        Reg rt;
        int rtField;

        boolean isLoad = mnemonic.startsWith("ld");
        boolean isStore = mnemonic.startsWith("st");
        if (!isLoad && !isStore && !mnemonic.startsWith("prf")) {
            throw new AssemblyException("Unsupported instruction: " + mnemonic, lineNo);
        }
        if (mnemonic.startsWith("prf")) {
            prefetch = true;
            if (ops.isEmpty()) throw new AssemblyException("PRFM needs a prefetch operation", lineNo);
            rt = new Reg(0, false, false, false);
            rtField = parsePrefetchOp(ops.get(0), lineNo);
            size = 3;
            opc = 2;
            if ("prfum".equals(mnemonic)) forceUnscaled = true;
        } else {
            rt = parseReg(ops.get(0), lineNo, 1, 1);
            if (rt.isSp()) {
                throw new AssemblyException("SP cannot be a data register", lineNo);
            }
            rtField = rt.code();
            String core = mnemonic;
            if (core.startsWith("ldur") || core.startsWith("stur")
                    || core.startsWith("ldtr") || core.startsWith("sttr")) {
                boolean unprivileged = core.charAt(2) == 't';
                if (unprivileged) forceMode = 2;
                else forceUnscaled = true;
                core = core.substring(0, 2) + core.substring(3);
            }
            switch (core) {
                case "ldr":
                case "str":
                    size = rt.w ? 2 : 3;
                    opc = isLoad ? 1 : 0;
                    break;
                case "ldrb":
                case "strb":
                    if (!rt.w) {
                        throw new AssemblyException("Byte accesses need a W register", lineNo);
                    }
                    size = 0;
                    opc = isLoad ? 1 : 0;
                    break;
                case "ldrh":
                case "strh":
                    if (!rt.w) {
                        throw new AssemblyException("Halfword accesses need a W register", lineNo);
                    }
                    size = 1;
                    opc = isLoad ? 1 : 0;
                    break;
                case "ldrsb":
                    size = 0;
                    opc = rt.w ? 3 : 2;
                    break;
                case "ldrsh":
                    size = 1;
                    opc = rt.w ? 3 : 2;
                    break;
                case "ldrsw":
                    if (rt.w) {
                        throw new AssemblyException("LDRSW needs an X register destination", lineNo);
                    }
                    size = 2;
                    opc = 2;
                    break;
                default:
                    throw new AssemblyException("Unsupported instruction: " + mnemonic, lineNo);
            }
        }

        int addrIndex = 1;
        // Literal load: ldr x1, 0x1008 (no brackets).
        if (!prefetch && ops.size() == 2 && !ops.get(1).trim().startsWith("[")) {
            if (forceUnscaled || forceMode != 0) {
                throw new AssemblyException("This instruction does not have a literal form", lineNo);
            }
            long target = parseAddress(ops.get(1), lineNo);
            long delta = checkBranchDelta(pc, target, 1L << 20, lineNo);
            int imm19 = (int) ((delta >> 2) & 0x7FFFF);
            int litOpc;
            if ("ldrsw".equals(mnemonic)) litOpc = 2;
            else if (isLoad && rt.w) litOpc = 0;
            else litOpc = 1;
            return word((litOpc << 30) | 0x18000000 | (imm19 << 5) | rtField);
        }
        if (prefetch && ops.size() == 2 && !ops.get(1).trim().startsWith("[")) {
            long target = parseAddress(ops.get(1), lineNo);
            long delta = checkBranchDelta(pc, target, 1L << 20, lineNo);
            int imm19 = (int) ((delta >> 2) & 0x7FFFF);
            return word(0xD8000000 | (imm19 << 5) | rtField);
        }

        // Post-index form splits the trailing offset into a separate operand.
        long trailingPostImm = 0;
        boolean hasTrailingPost = false;
        if (ops.size() == 3 && !ops.get(2).trim().startsWith("[")) {
            if (prefetch || forceUnscaled || forceMode != 0) {
                throw new AssemblyException("This instruction does not support post-index", lineNo);
            }
            hasTrailingPost = true;
            trailingPostImm = parseImm(ops.get(2), lineNo);
        } else if (ops.size() != 2) {
            throw new AssemblyException(mnemonic.toUpperCase(Locale.ROOT)
                    + " expects an address", lineNo);
        }

        MemOp mem = parseMemOperand(ops.get(addrIndex), lineNo);
        if (hasTrailingPost) {
            mem.postIndex = true;
            mem.hasPostImmediate = true;
            mem.postImm = trailingPostImm;
        }
        if ((mem.preIndex || mem.postIndex) && (prefetch || forceUnscaled || forceMode != 0)) {
            throw new AssemblyException("This instruction does not support writeback", lineNo);
        }
        if (mem.isRegisterIndex) {
            if (prefetch && forceUnscaled) {
                throw new AssemblyException("PRFUM needs an immediate offset", lineNo);
            }
            int base = (size << 30) | 0x38200800 | (opc << 22);
            int s = mem.shiftAmount == 0 ? 0 : 1;
            return word(base | (mem.index.code() << 16) | (mem.extendOption << 13)
                    | (s << 12) | (mem.base.code() << 5) | rtField);
        }
        long offset = mem.imm;
        if (mem.preIndex || mem.postIndex) {
            offset = mem.postIndex ? mem.postImm : mem.imm;
            if (offset < -256 || offset > 255) {
                throw new AssemblyException("Writeback offset is out of range", lineNo);
            }
            int mode = mem.postIndex ? 1 : 3;
            return word((size << 30) | 0x38000000 | (opc << 22)
                    | ((((int) offset) & 0x1FF) << 12) | (mode << 10)
                    | (mem.base.code() << 5) | rtField);
        }
        int scale = 1 << size;
        if (!forceUnscaled && forceMode == 0 && offset >= 0
                && (offset % scale) == 0 && (offset / scale) <= 0xFFF) {
            int imm12 = (int) (offset / scale);
            return word((size << 30) | 0x39000000 | (opc << 22)
                    | (imm12 << 10) | (mem.base.code() << 5) | rtField);
        }
        if (offset < -256 || offset > 255) {
            throw new AssemblyException("Offset is out of range", lineNo);
        }
        int mode = forceMode;
        return word((size << 30) | 0x38000000 | (opc << 22)
                | ((((int) offset) & 0x1FF) << 12) | (mode << 10)
                | (mem.base.code() << 5) | rtField);
    }

    private static int parsePrefetchOp(String token, int lineNo) throws AssemblyException {
        String t = token == null ? "" : token.trim().toLowerCase(Locale.ROOT);
        if (isImmediateToken(t)) {
            long value = parseImm(t, lineNo);
            requireUnsigned(value, 31, "Prefetch operation", lineNo);
            return (int) value;
        }
        switch (t) {
            case "pldl1keep": return 0;
            case "pldl1strm": return 1;
            case "pldl2keep": return 2;
            case "pldl2strm": return 3;
            case "pldl3keep": return 4;
            case "pldl3strm": return 5;
            case "plil1keep": return 8;
            case "plil1strm": return 9;
            case "plil2keep": return 10;
            case "plil2strm": return 11;
            case "plil3keep": return 12;
            case "plil3strm": return 13;
            case "pstl1keep": return 16;
            case "pstl1strm": return 17;
            case "pstl2keep": return 18;
            case "pstl2strm": return 19;
            case "pstl3keep": return 20;
            case "pstl3strm": return 21;
            default:
                throw new AssemblyException("Invalid prefetch operation: " + token, lineNo);
        }
    }

    private static MemOp parseMemOperand(String token, int lineNo) throws AssemblyException {
        if (token == null) throw new AssemblyException("Missing address", lineNo);
        String text = token.trim();
        if (!text.startsWith("[")) {
            throw new AssemblyException("Address must start with '['", lineNo);
        }
        boolean preIndex = text.endsWith("!");
        if (preIndex) text = text.substring(0, text.length() - 1).trim();
        if (!text.endsWith("]")) {
            throw new AssemblyException("Address must end with ']'", lineNo);
        }
        String inner = text.substring(1, text.length() - 1).trim();
        List<String> parts = splitOperands(inner, lineNo);
        MemOp op = new MemOp();
        op.preIndex = preIndex;
        if (parts.isEmpty()) throw new AssemblyException("Address needs a base register", lineNo);
        op.base = parseReg(parts.get(0), lineNo, 1, 1);
        if (op.base.w) {
            throw new AssemblyException("Address base must be an X register or SP", lineNo);
        }
        op.extendOption = 3;
        op.shiftAmount = 0;
        if (parts.size() == 1) {
            return op;
        }
        String offsetText = parts.get(1);
        if (isImmediateToken(offsetText)) {
            if (preIndex && parts.size() != 2) {
                throw new AssemblyException("Invalid address", lineNo);
            }
            if (parts.size() > 2) {
                throw new AssemblyException("Invalid address", lineNo);
            }
            op.imm = parseImm(offsetText, lineNo);
            return op;
        }
        if (preIndex) {
            throw new AssemblyException("Pre-index needs an immediate offset", lineNo);
        }
        op.isRegisterIndex = true;
        op.index = parseReg(offsetText, lineNo, 1, 1);
        if (op.index.isSp()) {
            throw new AssemblyException("SP cannot be an index register", lineNo);
        }
        if (parts.size() == 2) {
            if (op.index.w) {
                throw new AssemblyException("Use UXTW or SXTW with a W index register", lineNo);
            }
            op.extendOption = 3;
            op.shiftAmount = 0;
            return op;
        }
        if (parts.size() != 3) {
            throw new AssemblyException("Invalid address", lineNo);
        }
        String ext = parts.get(2).trim().toLowerCase(Locale.ROOT);
        String[] extParts = ext.split("\\s+", 2);
        String name = extParts[0];
        int amount = 0;
        if (extParts.length == 2) amount = parseShiftAmount(extParts[1], lineNo);
        if ("lsl".equals(name)) {
            if (op.index.w) {
                throw new AssemblyException("LSL needs an X index register", lineNo);
            }
            op.extendOption = 3;
        } else if ("uxtw".equals(name) || "sxtw".equals(name)) {
            if (!op.index.w) {
                throw new AssemblyException(name.toUpperCase(Locale.ROOT)
                        + " needs a W index register", lineNo);
            }
            op.extendOption = "uxtw".equals(name) ? 2 : 6;
        } else if ("sxtx".equals(name)) {
            if (op.index.w) {
                throw new AssemblyException("SXTX needs an X index register", lineNo);
            }
            op.extendOption = 7;
        } else {
            throw new AssemblyException("Invalid index extension: " + name, lineNo);
        }
        op.shiftAmount = amount;
        return op;
    }

    private static byte[] assemblePair(String mnemonic, List<String> ops, int lineNo)
            throws AssemblyException {
        boolean isLoad = mnemonic.startsWith("ld");
        boolean isNoAlloc = "ldnp".equals(mnemonic) || "stnp".equals(mnemonic);
        boolean isPsW = "ldpsw".equals(mnemonic);
        requireOps(mnemonic, ops, 3, 4, lineNo);
        Reg rt = parseReg(ops.get(0), lineNo, 1, 1);
        Reg rt2 = parseReg(ops.get(1), lineNo, 1, 1);
        if (rt.isSp() || rt2.isSp()) {
            throw new AssemblyException("SP cannot be a pair data register", lineNo);
        }
        if (rt.w != rt2.w) {
            throw new AssemblyException("Registers must have the same width", lineNo);
        }
        int opc;
        int scale;
        if (isPsW) {
            if (rt.w) {
                throw new AssemblyException("LDPSW needs X registers", lineNo);
            }
            opc = 1;
            scale = 4;
        } else {
            opc = rt.w ? 0 : 2;
            scale = rt.w ? 4 : 8;
        }
        String memText = ops.get(2).trim();
        boolean preIndex = memText.endsWith("!");
        boolean postIndex = ops.size() == 4;
        if (postIndex && !memText.startsWith("[")) {
            throw new AssemblyException("Invalid address", lineNo);
        }
        if (postIndex && preIndex) {
            throw new AssemblyException("Invalid writeback address", lineNo);
        }
        if ((preIndex || postIndex) && isNoAlloc) {
            throw new AssemblyException("LDNP and STNP do not support writeback", lineNo);
        }
        long imm;
        MemOp mem = parseMemOperand(memText, lineNo);
        if (mem.isRegisterIndex) {
            throw new AssemblyException("Pair instructions need an immediate offset", lineNo);
        }
        if (postIndex) {
            if (mem.imm != 0 || mem.preIndex) {
                throw new AssemblyException("Post-index address must not contain an offset", lineNo);
            }
            imm = parseImm(ops.get(3), lineNo);
        } else {
            imm = mem.imm;
        }
        if (imm % scale != 0) {
            throw new AssemblyException("Pair offset must be a multiple of " + scale, lineNo);
        }
        long imm7 = imm / scale;
        if (imm7 < -64 || imm7 > 63) {
            throw new AssemblyException("Pair offset is out of range", lineNo);
        }
        int mode;
        if (isNoAlloc) mode = 0;
        else if (preIndex) mode = 3;
        else if (postIndex) mode = 1;
        else mode = 2;
        int base = (opc << 30) | (mode << 23) | 0x28000000
                | (isLoad ? 0x00400000 : 0);
        return word(base | ((((int) imm7) & 0x7F) << 15)
                | (rt2.code() << 10) | (mem.base.code() << 5) | rt.code());
    }

    private static void requireSimpleAtomicAddress(MemOp mem, int lineNo)
            throws AssemblyException {
        if (mem.preIndex || mem.postIndex || mem.isRegisterIndex || mem.imm != 0) {
            throw new AssemblyException("Atomic address must be [Xn]", lineNo);
        }
    }

    private static byte[] assembleAtomic(String mnemonic, List<String> ops, int lineNo)
            throws AssemblyException {
        // LDXR / LDAXR and STXR / STLXR families.
        boolean isLdx = mnemonic.startsWith("ldxr") || mnemonic.startsWith("ldaxr");
        boolean isStx = mnemonic.startsWith("stxr") || mnemonic.startsWith("stlxr");
        if (isLdx || isStx) {
            boolean acquire = mnemonic.startsWith("ldaxr");
            boolean release = mnemonic.startsWith("stlxr");
            String root = isLdx ? (acquire ? "ldaxr" : "ldxr")
                    : (release ? "stlxr" : "stxr");
            String tail = mnemonic.substring(root.length());
            int sizeSuffix = -1;
            if ("b".equals(tail)) sizeSuffix = 0;
            else if ("h".equals(tail)) sizeSuffix = 1;
            else if (!tail.isEmpty()) {
                throw new AssemblyException("Unsupported atomic instruction: " + mnemonic, lineNo);
            }
            if (isLdx) {
                requireOps(mnemonic, ops, 2, 2, lineNo);
                Reg rt = parseReg(ops.get(0), lineNo, 1, 1);
                MemOp mem = parseMemOperand(ops.get(1), lineNo);
                requireSimpleAtomicAddress(mem, lineNo);
                int sz;
                if (sizeSuffix >= 0) {
                    if (!rt.w) {
                        throw new AssemblyException("Byte and halfword atomics need W registers", lineNo);
                    }
                    sz = sizeSuffix;
                } else {
                    if (rt.isSp()) throw new AssemblyException("SP cannot be a data register", lineNo);
                    sz = rt.w ? 2 : 3;
                }
                int baseCode = (sz << 30) | 0x085F7C00 | (acquire ? 0x8000 : 0);
                return word(baseCode | (mem.base.code() << 5) | rt.code());
            } else {
                requireOps(mnemonic, ops, 3, 3, lineNo);
                Reg rs = parseReg(ops.get(0), lineNo, 1, 1);
                Reg rt = parseReg(ops.get(1), lineNo, 1, 1);
                if (!rs.w) {
                    throw new AssemblyException("Status register must be a W register", lineNo);
                }
                MemOp mem = parseMemOperand(ops.get(2), lineNo);
                requireSimpleAtomicAddress(mem, lineNo);
                int sz;
                if (sizeSuffix >= 0) {
                    if (!rt.w) {
                        throw new AssemblyException("Byte and halfword atomics need W registers", lineNo);
                    }
                    sz = sizeSuffix;
                } else {
                    if (rt.isSp()) throw new AssemblyException("SP cannot be a data register", lineNo);
                    sz = rt.w ? 2 : 3;
                }
                int baseCode = (sz << 30) | 0x08007C00 | (release ? 0x8000 : 0);
                return word(baseCode | (rs.code() << 16)
                        | (mem.base.code() << 5) | rt.code());
            }
        }

        String opName;
        String suffix;
        if (mnemonic.startsWith("ldadd")) {
            opName = "ldadd";
            suffix = mnemonic.substring(5);
        } else if (mnemonic.startsWith("swp")) {
            opName = "swp";
            suffix = mnemonic.substring(3);
        } else if (mnemonic.startsWith("cas") && !mnemonic.startsWith("casp")) {
            opName = "cas";
            suffix = mnemonic.substring(3);
        } else {
            throw new AssemblyException("Unsupported atomic instruction: " + mnemonic, lineNo);
        }
        int acquire = 0;
        int release = 0;
        int sizeSuffix = -1;
        for (int i = 0; i < suffix.length(); i++) {
            char c = suffix.charAt(i);
            if (c == 'a') acquire = 1;
            else if (c == 'l') release = 1;
            else if (c == 'b' && sizeSuffix < 0) sizeSuffix = 0;
            else if (c == 'h' && sizeSuffix < 0) sizeSuffix = 1;
            else throw new AssemblyException("Unsupported atomic instruction: " + mnemonic, lineNo);
        }
        requireOps(mnemonic, ops, 3, 3, lineNo);
        Reg rs = parseReg(ops.get(0), lineNo, 1, 1);
        Reg rt = parseReg(ops.get(1), lineNo, 1, 1);
        if (rs.isSp() || rt.isSp()) {
            throw new AssemblyException("SP cannot be a data register", lineNo);
        }
        MemOp mem = parseMemOperand(ops.get(2), lineNo);
        requireSimpleAtomicAddress(mem, lineNo);
        int sz;
        if (sizeSuffix >= 0) {
            if (!rs.w || !rt.w) {
                throw new AssemblyException("Byte and halfword atomics need W registers", lineNo);
            }
            sz = sizeSuffix;
        } else {
            if (rs.w != rt.w) {
                throw new AssemblyException("Registers must have the same width", lineNo);
            }
            sz = rs.w ? 2 : 3;
        }
        if ("cas".equals(opName)) {
            int baseCode = (sz << 30) | 0x08A00000 | (acquire != 0 ? 0x00400000 : 0)
                    | (release != 0 ? 0x00008000 : 0) | 0x7C00;
            return word(baseCode | (rs.code() << 16) | (mem.base.code() << 5) | rt.code());
        }
        int operation = "swp".equals(opName) ? 0x8000 : 0;
        int baseCode = (sz << 30) | 0x38200000 | (release != 0 ? 0x00400000 : 0)
                | (acquire != 0 ? 0x00800000 : 0) | operation;
        return word(baseCode | (rs.code() << 16) | (mem.base.code() << 5) | rt.code());
    }
}
