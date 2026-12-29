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
     * 原方法 describeInstructionSemantics，原类第 3400 行。逐字搬运。
     * 按操作码摘要一条指令文本的语义。
     */
    public String describeInstructionSemantics(String asm) {
        if (asm == null || asm.trim().isEmpty()) return "Enter an ARM64 instruction.";
        String low = asm.trim().toLowerCase(Locale.ROOT);
        int sp = low.indexOf(' ');
        String op = sp > 0 ? low.substring(0, sp) : low;
        switch (op) {
            case "stp": return "Stores a pair of registers to memory" + (low.contains("]!") ? " with pre-indexed writeback." : ".");
            case "ldp": return "Loads a pair of registers from memory" + (low.contains("],") ? " with post-indexed writeback." : ".");
            case "str": case "stur": return "Stores a register value to memory.";
            case "ldr": case "ldur": return "Loads a value from memory into a register.";
            case "mov": case "movz": case "movk": return "Moves or sets a value in the destination register.";
            case "add": return "Adds two operands and stores the result.";
            case "sub": return "Subtracts the second operand from the first.";
            case "cmp": return "Compares two values and updates condition flags.";
            case "bl": return "Calls a subroutine and saves the return address in LR.";
            case "b": return "Unconditionally branches to the target address.";
            case "ret": return "Returns from the current function via LR.";
            case "nop": return "No operation (padding / neutralizes an instruction).";
            case "brk": return "Triggers a breakpoint / runtime trap stub.";
            default:
                if (op.startsWith("b.")) return "Conditionally branches to the target address based on flags.";
                return "ARM64 instruction: " + op.toUpperCase(Locale.ROOT);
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
