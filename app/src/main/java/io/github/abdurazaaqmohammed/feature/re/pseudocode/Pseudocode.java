package io.github.abdurazaaqmohammed.feature.re.pseudocode;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.abdurazaaqmohammed.feature.re.disasm.DisasmInsn;
import io.github.abdurazaaqmohammed.feature.re.disasm.NativeAnalyzer;

/**
 * Structural pseudocode derived from decoded instructions.
 *
 * <p>This is intentionally not a decompiler: it reconstructs labels, gotos,
 * direct calls, register moves and simple register/memory accesses so a
 * function can be skimmed quickly. Loads and stores are emitted only for
 * addressing forms whose base and offset are printed explicitly. Pre/post
 * indexed forms keep a comment because the base-register writeback is not
 * represented as a C assignment. Anything else stays a comment so no
 * expression is invented.
 */
public final class Pseudocode {

    private Pseudocode() {
    }

    public static String render(NativeAnalyzer.Function function,
                                Map<Long, NativeAnalyzer.Function> byAddress) {
        StringBuilder sb = new StringBuilder(2048);
        sb.append("// Pseudocode derived from disassembly.\n");
        sb.append("// uintN_t means an unsigned N-bit little-endian load/store.\n");
        sb.append("// Labels follow block starts; conditions use an immediately preceding\n");
        sb.append("// supported cmp/tst/test in the same block; other flags stay symbolic.\n\n");
        sb.append("void ").append(identifier(function.displayName)).append("(void) {\n");
        Renderer renderer = new Renderer(byAddress);
        for (NativeAnalyzer.BasicBlock block : function.blocks) {
            sb.append("L_").append(hex(block.start)).append(":\n");
            renderer.beginBlock();
            for (DisasmInsn insn : block.instructions) {
                String line = renderer.translate(insn);
                if (line != null && !line.isEmpty()) sb.append("    ").append(line).append('\n');
            }
        }
        sb.append("}\n");
        return sb.toString();
    }

    /** Kept for callers that need a single line without cross-instruction state. */
    static String translate(DisasmInsn insn, Map<Long, NativeAnalyzer.Function> byAddress) {
        return new Renderer(byAddress).translate(insn);
    }

    private static final class Renderer {
        private final Map<Long, NativeAnalyzer.Function> byAddress;
        private String flagLeft;
        private String flagRight;
        private boolean flagIsTest;

        Renderer(Map<Long, NativeAnalyzer.Function> byAddress) {
            this.byAddress = byAddress;
        }

        void beginBlock() {
            flagLeft = null;
            flagRight = null;
            flagIsTest = false;
        }

        String translate(DisasmInsn insn) {
            String text = insn.text;
            String mnemonic = NativeAnalyzer.mnemonic(text);
            if (mnemonic == null) {
                beginBlock();
                return null;
            }
            String ops = operands(text);
            // Only consume flags from an adjacent, supported producer. Unknown
            // instructions and calls may clobber flags or the referenced registers.
            if (!isConditionalBranch(mnemonic)) beginBlock();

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

            if ("ret".equals(mnemonic) || mnemonic.startsWith("ret.")) return "return;";

            if (isUnconditional(mnemonic)) {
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
                    String condition = conditionExpression(mnemonic);
                    beginBlock();
                    return "if (" + condition + ") goto L_" + hex(target) + ";";
                }
            }

            if ("adr".equals(mnemonic) || "adrp".equals(mnemonic)) {
                String dst = firstOperand(ops);
                long target = NativeAnalyzer.branchTarget(text);
                if (dst != null && target > 0) return dst + " = (void *) 0x" + hex(target) + ";";
            }

            // Records the compare operands for the next conditional branch in
            // this block. No flags are claimed across a block boundary.
            if ("cmp".equals(mnemonic)) {
                List<String> parts = split(ops);
                if (parts.size() == 2 && !hasMemory(parts)) {
                    flagLeft = stripImm(parts.get(0));
                    flagRight = stripImm(parts.get(1));
                    flagIsTest = false;
                }
                return "/* flags: " + mnemonic + " " + ops.replace('\t', ' ') + " */";
            }
            if ("tst".equals(mnemonic) || "test".equals(mnemonic)) {
                List<String> parts = split(ops);
                if (parts.size() == 2 && !hasMemory(parts)) {
                    flagLeft = stripImm(parts.get(0));
                    flagRight = stripImm(parts.get(1));
                    flagIsTest = true;
                }
                return "/* flags: " + mnemonic + " " + ops.replace('\t', ' ') + " */";
            }

            String load = loadExpression(mnemonic, ops);
            if (load != null) return load;

            if ("mov".equals(mnemonic) || "movs".equals(mnemonic)) {
                List<String> parts = split(ops);
                if (parts.size() == 2 && !parts.get(1).contains("[")) {
                    return parts.get(0) + " = " + stripImm(parts.get(1)) + ";";
                }
            }

            if ("mvn".equals(mnemonic) || "mvns".equals(mnemonic)) {
                List<String> parts = split(ops);
                if (parts.size() == 2 && !parts.get(1).contains("[")) {
                    return parts.get(0) + " = ~" + stripImm(parts.get(1)) + ";";
                }
            }

            if ("neg".equals(mnemonic) || "negs".equals(mnemonic)) {
                List<String> parts = split(ops);
                if (parts.size() == 2 && !parts.get(1).contains("[")) {
                    return parts.get(0) + " = -" + stripImm(parts.get(1)) + ";";
                }
            }

            if ("xor".equals(mnemonic) || "eor".equals(mnemonic)) {
                List<String> parts = split(ops);
                if (parts.size() == 2 && parts.get(0).equals(parts.get(1))) {
                    return parts.get(0) + " = 0;";
                }
            }

            String op = arithmetic(mnemonic);
            if (op != null) {
                List<String> parts = split(ops);
                if (parts.size() == 2 && !hasMemory(parts)) {
                    return parts.get(0) + " = " + parts.get(0) + " " + op + " "
                            + stripImm(parts.get(1)) + ";";
                }
                if (parts.size() == 3 && !hasMemory(parts)) {
                    return parts.get(0) + " = " + expression(parts.get(1)) + " " + op + " "
                            + expression(parts.get(2)) + ";";
                }
                if (parts.size() == 4 && !hasMemory(parts)) {
                    String shift = shiftExpression(parts.get(2), parts.get(3));
                    if (shift != null) {
                        return parts.get(0) + " = " + expression(parts.get(1)) + " " + op
                                + " " + shift + ";";
                    }
                }
            }

            if (hasMemory(java.util.Collections.singletonList(ops))) {
                return "/* " + mnemonic + " " + ops.replace('\t', ' ') + " */";
            }
            return "/* " + mnemonic + " " + ops.replace('\t', ' ') + " */";
        }

        private String conditionExpression(String mnemonic) {
            String cond = mnemonic;
            if (cond.startsWith("b.")) cond = cond.substring(2);
            else if (cond.startsWith("b")) cond = cond.substring(1);
            else if (cond.startsWith("j")) cond = cond.substring(1);

            if (flagLeft != null && flagRight != null) {
                if (flagIsTest) {
                    switch (cond) {
                        case "eq": case "e": case "z":
                            return "(" + flagLeft + " & " + flagRight + ") == 0";
                        case "ne": case "nz":
                            return "(" + flagLeft + " & " + flagRight + ") != 0";
                        default: return "cond_" + identifier(cond) + "()";
                    }
                }
                switch (cond) {
                    case "eq": case "e": case "z": return flagLeft + " == " + flagRight;
                    case "ne": case "nz": return flagLeft + " != " + flagRight;
                    case "gt": return flagLeft + " > " + flagRight;
                    case "ge": return flagLeft + " >= " + flagRight;
                    case "lt": return flagLeft + " < " + flagRight;
                    case "le": return flagLeft + " <= " + flagRight;
                    case "hi": return "(unsigned) " + flagLeft + " > (unsigned) " + flagRight;
                    case "ls": return "(unsigned) " + flagLeft + " <= (unsigned) " + flagRight;
                    case "cs": case "hs": return "(unsigned) " + flagLeft + " >= (unsigned) " + flagRight;
                    case "cc": case "lo": return "(unsigned) " + flagLeft + " < (unsigned) " + flagRight;
                    default: break;
                }
            }
            return "cond_" + identifier(cond) + "()";
        }

        /**
         * Loads/stores only when the operand is {@code [reg]} or
         * {@code [reg, #imm]}; pre/post-indexed forms stay comments because the
         * writeback is not represented.
         */
        private String loadExpression(String mnemonic, String ops) {
            boolean load;
            String width;
            switch (mnemonic) {
                case "ldr": case "ldur": load = true; width = null; break;
                case "str": case "stur": load = false; width = null; break;
                case "ldrb": load = true; width = "uint8_t"; break;
                case "strb": load = false; width = "uint8_t"; break;
                case "ldrh": load = true; width = "uint16_t"; break;
                case "strh": load = false; width = "uint16_t"; break;
                case "ldrsb": load = true; width = "int8_t"; break;
                case "ldrsh": load = true; width = "int16_t"; break;
                case "ldrsw": load = true; width = "int32_t"; break;
                default: return null;
            }
            List<String> parts = split(ops);
            if (parts.size() != 2) return null;
            String reg = parts.get(0);
            if (reg.contains("[")) return null;
            Memory memory = parseMemory(parts.get(1));
            if (memory == null || memory.writeback) return null;
            if (width == null) width = registerWidth(reg);
            if (width == null) return null;
            String address = memory.offset == null
                    ? memory.base
                    : memory.base + (memory.offset.startsWith("-")
                    ? " - " + memory.offset.substring(1) : " + " + memory.offset);
            if (load) {
                return reg + " = *(" + width + " *)(" + address + ");";
            }
            return "*(" + width + " *)(" + address + ") = " + reg + ";";
        }

        private String registerWidth(String reg) {
            if (reg == null || reg.isEmpty()) return null;
            char first = reg.charAt(0);
            if (first == 'x') return "uint64_t";
            if (first == 'w') return "uint32_t";
            if (first == 'r' || first == 'e') return "uint32_t";
            return null;
        }

        private Memory parseMemory(String operand) {
            int open = operand.indexOf('[');
            int close = operand.lastIndexOf(']');
            if (open < 0 || close <= open) return null;
            String inside = operand.substring(open + 1, close).trim();
            boolean writeback = operand.contains("]!") || operand.matches(".*\\]\\s*,\\s*#.*");
            List<String> parts = split(inside);
            if (parts.isEmpty()) return null;
            String base = parts.get(0);
            if (base.isEmpty() || base.contains("[") || base.contains("]")) return null;
            String offset = null;
            if (parts.size() == 2) {
                offset = parts.get(1);
                if (!offset.startsWith("#")) return null;
                offset = stripImm(offset);
                if (!isHexOrDecimal(offset)) return null;
            } else if (parts.size() > 2) {
                return null;
            }
            return new Memory(base, offset, writeback);
        }

        private String expression(String operand) {
            String value = stripImm(operand);
            return value;
        }

        private String shiftExpression(String register, String shift) {
            String text = shift == null ? "" : shift.trim().toLowerCase(Locale.ROOT);
            int space = text.indexOf(' ');
            String key = space < 0 ? text : text.substring(0, space);
            String amount = space < 0 ? "" : stripImm(text.substring(space + 1));
            if (amount.isEmpty() || register.isEmpty()) return null;
            switch (key) {
                case "lsl": return "(" + register + " << " + amount + ")";
                case "lsr": return "(unsigned) (" + register + " >> " + amount + ")";
                case "asr": return "(" + register + " >> " + amount + ")";
                default: return null;
            }
        }
    }

    private static final class Memory {
        final String base;
        final String offset;
        final boolean writeback;

        Memory(String base, String offset, boolean writeback) {
            this.base = base;
            this.offset = offset;
            this.writeback = writeback;
        }
    }

    // ------------------------------------------------------------- helpers

    private static boolean isHexOrDecimal(String value) {
        if (value.isEmpty()) return false;
        String v = value.startsWith("-") ? value.substring(1) : value;
        if (v.startsWith("0x") || v.startsWith("0X")) v = v.substring(2);
        if (v.isEmpty()) return false;
        for (int i = 0; i < v.length(); i++) {
            char ch = v.charAt(i);
            if (!Character.isDigit(ch) && (ch < 'a' || ch > 'f') && (ch < 'A' || ch > 'F')) {
                return false;
            }
        }
        return true;
    }

    private static boolean isUnconditional(String mnemonic) {
        return "b".equals(mnemonic) || "jmp".equals(mnemonic) || "b.al".equals(mnemonic)
                || "bal".equals(mnemonic);
    }

    private static String arithmetic(String mnemonic) {
        switch (mnemonic) {
            case "add": case "adds": return "+";
            case "sub": case "subs": return "-";
            case "and": case "ands": return "&";
            case "orr": return "|";
            case "eor": return "^";
            case "lsl": return "<<";
            case "lsr": return ">>";
            case "asr": return ">>";
            case "mul": case "muls": return "*";
            case "udiv": return "/";
            case "sdiv": return "/";
            default: return null;
        }
    }

    /** ARM b<cond>, b.<cond> and x86 j<cc>; both map to a named condition. */
    private static boolean isConditionalBranch(String mnemonic) {
        if (isUnconditional(mnemonic)) return false;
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
