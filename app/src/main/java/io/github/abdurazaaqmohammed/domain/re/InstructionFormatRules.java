package io.github.abdurazaaqmohammed.domain.re;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Pure instruction-text formatting rules.
 *
 * <p>Every method below was extracted verbatim from the original class.
 * Each method formats text only. It has no side effects.</p>
 */
public class InstructionFormatRules {

    public static final InstructionFormatRules defaultInstance = new InstructionFormatRules();

    /** Machine-readable kind of an ARM64 instruction explanation. */
    public enum Kind {
        /** The input was null, empty, or blank. */
        EMPTY_INPUT,
        /** Store pair instruction (stp). */
        PAIR_STORE,
        /** Load pair instruction (ldp). */
        PAIR_LOAD,
        /** Single register store (str, stur). */
        SINGLE_STORE,
        /** Single register load (ldr, ldur). */
        SINGLE_LOAD,
        /** Value move or set (mov, movz, movk). */
        MOVE,
        /** Addition (add). */
        ADD,
        /** Subtraction (sub). */
        SUBTRACT,
        /** Compare and update flags (cmp). */
        COMPARE,
        /** Subroutine call (bl). */
        CALL,
        /** Unconditional branch (b). */
        BRANCH,
        /** Return via LR (ret). */
        RETURN,
        /** No operation (nop). */
        NOP,
        /** Breakpoint or trap stub (brk). */
        BREAKPOINT,
        /** Conditional branch (b.&lt;cond&gt;). */
        CONDITIONAL_BRANCH,
        /** The opcode did not match a known pattern. */
        UNKNOWN
    }

    /**
     * One instruction explanation as machine fields.
     *
     * @param kind      the explanation kind
     * @param writeback true when a pair instruction uses indexed writeback
     * @param mnemonic  the upper-case opcode; set only for {@link Kind#UNKNOWN}
     */
    public record Explanation(Kind kind, boolean writeback, String mnemonic) {
    }

    /**
     * 原方法 formatDartStyleAsm，原类第 2094 行。逐字搬运。
     * 把十进制立即数转成十六进制，并按需在 dart 模式下替换寄存器别名。
     */
    public String formatDartStyleAsm(String raw, boolean dartMode) {
        if (raw == null || raw.isEmpty()) return "";
        String s = raw.replace('\t', ' ').trim().toLowerCase(Locale.ROOT);
        // Convert decimal immediates like #72 / #-16 to hex 0x48 / -0x10.
        java.util.regex.Matcher im = Pattern.compile("#(-?)(\\d+)\\b").matcher(s);
        StringBuffer sb = new StringBuffer();
        while (im.find()) {
            String sign = im.group(1);
            try {
                long v = Long.parseLong(im.group(2));
                im.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(sign + "0x" + Long.toHexString(v)));
            } catch (NumberFormatException ignored) {
                im.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(im.group(0)));
            }
        }
        im.appendTail(sb);
        s = sb.toString();
        if (dartMode) {
            s = s.replaceAll("\\bx29\\b", "xFP")
                 .replaceAll("\\bx30\\b", "xLR")
                 .replaceAll("\\bx15\\b", "xSP")
                 .replaceAll("\\bx26\\b", "xTHR")
                 .replaceAll("\\bx27\\b", "xPP")
                 .replaceAll("\\bx21\\b", "xDT")
                 .replaceAll("\\bx28\\b", "xHEAP")
                 .replaceAll("\\bx22\\b", "xNULL");
        }
        return s;
    }

    /**
     * Classifies one instruction text into a typed explanation.
     * The method matches the same opcode order as the legacy text rules.
     * It never returns user-visible prose. Assemble text at the UI edge.
     */
    public Explanation explainInstruction(String asm) {
        if (asm == null || asm.trim().isEmpty()) {
            return new Explanation(Kind.EMPTY_INPUT, false, "");
        }
        String low = asm.trim().toLowerCase(Locale.ROOT);
        int sp = low.indexOf(' ');
        String op = sp > 0 ? low.substring(0, sp) : low;
        switch (op) {
            case "stp": return new Explanation(Kind.PAIR_STORE, low.contains("]!"), "");
            case "ldp": return new Explanation(Kind.PAIR_LOAD, low.contains("],"), "");
            case "str": case "stur": return new Explanation(Kind.SINGLE_STORE, false, "");
            case "ldr": case "ldur": return new Explanation(Kind.SINGLE_LOAD, false, "");
            case "mov": case "movz": case "movk": return new Explanation(Kind.MOVE, false, "");
            case "add": return new Explanation(Kind.ADD, false, "");
            case "sub": return new Explanation(Kind.SUBTRACT, false, "");
            case "cmp": return new Explanation(Kind.COMPARE, false, "");
            case "bl": return new Explanation(Kind.CALL, false, "");
            case "b": return new Explanation(Kind.BRANCH, false, "");
            case "ret": return new Explanation(Kind.RETURN, false, "");
            case "nop": return new Explanation(Kind.NOP, false, "");
            case "brk": return new Explanation(Kind.BREAKPOINT, false, "");
            default:
                if (op.startsWith("b.")) return new Explanation(Kind.CONDITIONAL_BRANCH, false, "");
                return new Explanation(Kind.UNKNOWN, false, op.toUpperCase(Locale.ROOT));
        }
    }

    /**
     * 原方法 formatHex，原类第 3427 行。逐字搬运。
     * 把 long 格式化为 8 位大写十六进制文本。
     */
    public String formatHex(long v) {
        return String.format(Locale.US, "%08X", v);
    }
}
