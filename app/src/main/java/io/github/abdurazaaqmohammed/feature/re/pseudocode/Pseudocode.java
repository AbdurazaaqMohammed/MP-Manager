package io.github.abdurazaaqmohammed.feature.re.pseudocode;

import io.github.abdurazaaqmohammed.feature.re.disasm.DisasmInsn;
import io.github.abdurazaaqmohammed.feature.re.disasm.NativeAnalyzer;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Structural pseudocode derived from decoded instructions.
 *
 * <p>This is intentionally not a decompiler: it reconstructs labels, gotos,
 * direct calls and simple register moves from the disassembly so a function can
 * be skimmed quickly. Arithmetic is only translated for two/three-operand
 * register or immediate forms; anything with memory operands stays a comment so
 * no load/store ordering is invented.
 */
public final class Pseudocode {

    private Pseudocode() {
    }

    public static String render(NativeAnalyzer.Function function,
                                Map<Long, NativeAnalyzer.Function> byAddress) {
        StringBuilder sb = new StringBuilder(2048);
        sb.append("// Pseudocode derived from disassembly.\n");
        sb.append("// Labels follow block starts; condition names map to status flags\n");
        sb.append("// set by the preceding compare/test instruction.\n\n");
        sb.append("void ").append(identifier(function.displayName)).append("(void) {\n");
        for (NativeAnalyzer.BasicBlock block : function.blocks) {
            sb.append("L_").append(hex(block.start)).append(":\n");
            for (DisasmInsn insn : block.instructions) {
                String line = translate(insn, byAddress);
                if (line != null && !line.isEmpty()) sb.append("    ").append(line).append('\n');
            }
        }
        sb.append("}\n");
        return sb.toString();
    }

    /** One pseudocode line, or null when the instruction carries no structure. */
    static String translate(DisasmInsn insn, Map<Long, NativeAnalyzer.Function> byAddress) {
        String text = insn.text;
        String mnemonic = NativeAnalyzer.mnemonic(text);
        if (mnemonic == null) return null;
        String ops = operands(text);

        if ("nop".equals(mnemonic) || "bti".equals(mnemonic)) return null;

        if (NativeAnalyzer.isCall(mnemonic)) {
            long target = NativeAnalyzer.branchTarget(text);
            if (target > 0) {
                NativeAnalyzer.Function callee = byAddress == null ? null : byAddress.get(target);
                String name = callee != null ? identifier(callee.displayName) : "sub_" + hex(target);
                return name + "();";
            }
            String reg = firstOperand(ops);
            if (reg != null && !reg.isEmpty()) return "(*" + reg + ")();";
            return "/* " + mnemonic + " */";
        }

        if ("ret".equals(mnemonic)) return "return;";

        if ("b".equals(mnemonic) || "jmp".equals(mnemonic)) {
            long target = NativeAnalyzer.branchTarget(text);
            if (target > 0) return "goto L_" + hex(target) + ";";
            String reg = firstOperand(ops);
            if (reg != null && !reg.isEmpty()) return "goto *" + reg + ";";
            return "/* indirect jump */";
        }

        if ("cbz".equals(mnemonic) || "cbnz".equals(mnemonic)) {
            List<String> parts = split(ops);
            if (parts.size() >= 2) {
                long target = NativeAnalyzer.branchTarget(parts.get(1));
                if (target > 0) {
                    String op = "cbz".equals(mnemonic) ? " == 0" : " != 0";
                    return "if (" + parts.get(0) + op + ") goto L_" + hex(target) + ";";
                }
            }
        }

        if ("tbz".equals(mnemonic) || "tbnz".equals(mnemonic)) {
            List<String> parts = split(ops);
            if (parts.size() >= 3) {
                long target = NativeAnalyzer.branchTarget(parts.get(2));
                String bit = stripImm(parts.get(1));
                if (target > 0 && bit != null) {
                    String test = "tbnz".equals(mnemonic) ? " != 0" : " == 0";
                    return "if ((((" + parts.get(0) + ") >> " + bit + ") & 1)" + test
                            + ") goto L_" + hex(target) + ";";
                }
            }
        }

        if (isConditionalBranch(mnemonic)) {
            long target = NativeAnalyzer.branchTarget(text);
            if (target > 0) {
                return "if (" + conditionName(mnemonic) + ") goto L_" + hex(target) + ";";
            }
        }

        if ("adr".equals(mnemonic) || "adrp".equals(mnemonic)) {
            String dst = firstOperand(ops);
            long target = NativeAnalyzer.branchTarget(text);
            if (dst != null && target > 0) return dst + " = (void *) 0x" + hex(target) + ";";
        }

        if ("mov".equals(mnemonic)) {
            List<String> parts = split(ops);
            if (parts.size() == 2 && !parts.get(1).contains("[")) {
                return parts.get(0) + " = " + stripImm(parts.get(1)) + ";";
            }
        }

        if ("xor".equals(mnemonic)) {
            List<String> parts = split(ops);
            if (parts.size() == 2 && parts.get(0).equals(parts.get(1))) {
                return parts.get(0) + " = 0;";
            }
        }

        String op = arithmetic(mnemonic);
        if (op != null) {
            List<String> parts = split(ops);
            if (parts.size() == 2 && !hasMemory(parts)) {
                return parts.get(0) + " = " + parts.get(0) + " " + op + " " + stripImm(parts.get(1)) + ";";
            }
            if (parts.size() == 3 && !hasMemory(parts)) {
                return parts.get(0) + " = " + stripImm(parts.get(1)) + " " + op + " "
                        + stripImm(parts.get(2)) + ";";
            }
        }

        if ("cmp".equals(mnemonic) || "cmn".equals(mnemonic)
                || "tst".equals(mnemonic) || "teq".equals(mnemonic)) {
            return "/* flags: " + mnemonic + " " + ops.replace('\t', ' ') + " */";
        }

        if (hasMemory(java.util.Collections.singletonList(ops))) {
            return "/* " + mnemonic + " " + ops.replace('\t', ' ') + " */";
        }
        return "/* " + mnemonic + " " + ops.replace('\t', ' ') + " */";
    }

    // ------------------------------------------------------------- helpers

    private static String arithmetic(String mnemonic) {
        switch (mnemonic) {
            case "add": case "adds": return "+";
            case "sub": case "subs": return "-";
            case "and": case "ands": return "&";
            case "orr": return "|";
            case "eor": return "^";
            case "lsl": return "<<";
            case "lsr": return ">>";
            default: return null;
        }
    }

    /** ARM b<cond>, b.<cond> and x86 j<cc>; both map to a named condition. */
    private static boolean isConditionalBranch(String mnemonic) {
        if (mnemonic.startsWith("b.")) return true;
        if (mnemonic.length() == 3 && mnemonic.charAt(0) == 'b'
                && ARM_CONDITIONS.contains(mnemonic.substring(1))) {
            return true;
        }
        return mnemonic.length() > 1 && mnemonic.charAt(0) == 'j' && !"jmp".equals(mnemonic);
    }

    /** AArch32 condition suffixes; keeps bts/bfi/bti out of the branch path. */
    private static final java.util.Set<String> ARM_CONDITIONS = new java.util.HashSet<>(
            java.util.Arrays.asList("eq", "ne", "cs", "hs", "cc", "lo", "mi", "pl",
                    "vs", "vc", "hi", "ls", "ge", "lt", "gt", "le", "al", "nv"));

    private static String conditionName(String mnemonic) {
        String name = mnemonic;
        if (name.startsWith("b.")) name = name.substring(2);
        else if (name.startsWith("b")) name = name.substring(1);
        else if (name.startsWith("j")) name = name.substring(1);
        return "cond_" + identifier(name) + "()";
    }

    private static boolean hasMemory(List<String> parts) {
        for (String p : parts) if (p.indexOf('[') >= 0) return true;
        return false;
    }

    private static String stripImm(String value) {
        String v = value.trim();
        if (v.startsWith("#")) v = v.substring(1);
        if (v.startsWith("$")) v = v.substring(1);
        return v;
    }

    private static String firstOperand(String ops) {
        List<String> parts = split(ops);
        return parts.isEmpty() ? null : parts.get(0);
    }

    private static String operands(String text) {
        int tab = text.indexOf('\t');
        if (tab >= 0) return text.substring(tab + 1).trim();
        int space = text.indexOf(' ');
        return space >= 0 ? text.substring(space + 1).trim() : "";
    }

    /** Splits on commas outside brackets and strips %/$ prefixes. */
    static List<String> split(String ops) {
        List<String> out = new ArrayList<>(4);
        int depth = 0;
        int start = 0;
        for (int i = 0; i < ops.length(); i++) {
            char ch = ops.charAt(i);
            if (ch == '[') depth++;
            else if (ch == ']') depth = Math.max(0, depth - 1);
            else if (ch == ',' && depth == 0) {
                out.add(clean(ops.substring(start, i)));
                start = i + 1;
            }
        }
        if (start < ops.length()) out.add(clean(ops.substring(start)));
        return out;
    }

    private static String clean(String s) {
        String v = s.trim();
        while (v.startsWith("%") || v.startsWith("$")) v = v.substring(1).trim();
        return v;
    }

    static String identifier(String name) {
        if (name == null || name.isEmpty()) return "sub_unknown";
        StringBuilder sb = new StringBuilder(name.length());
        for (int i = 0; i < name.length(); i++) {
            char ch = name.charAt(i);
            if (Character.isLetterOrDigit(ch) || ch == '_') sb.append(ch);
            else if (sb.length() == 0 || sb.charAt(sb.length() - 1) != '_') sb.append('_');
        }
        String out = sb.toString();
        if (out.isEmpty()) return "sub_unknown";
        if (Character.isDigit(out.charAt(0))) return "sub_" + out;
        return out;
    }

    private static String hex(long value) {
        return Long.toHexString(value).toLowerCase(Locale.ROOT);
    }
}
