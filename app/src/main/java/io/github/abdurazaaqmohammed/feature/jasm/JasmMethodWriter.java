package io.github.abdurazaaqmohammed.feature.jasm;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.LineNumberNode;
import org.objectweb.asm.tree.LookupSwitchInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.MultiANewArrayInsnNode;
import org.objectweb.asm.tree.TableSwitchInsnNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.util.Printer;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Renders one {@link MethodNode} body as the restricted Jasm text format the
 * app can parse back. One instruction per line, javap-shaped operands.
 *
 * <p>Switches use one line each: {@code tableswitch <default> <low> <high>
 * <label>...} and {@code lookupswitch <default> <key>:<label>...}. They are
 * bounded to {@link #MAX_SWITCH_CASES} cases and must keep their exact shape,
 * so a switch stays part of the text while edits remain constant substitutions.
 * {@code invokedynamic} has no text form here, because the parser would have
 * to invent a bootstrap table entry; a method that contains it is refused with
 * {@link JasmUnsupportedException} and stays read-only in the UI. Everything
 * else (labels, jumps, try/catch, ldc constants, wide locals) round-trips.</p>
 *
 * <p>Frames and line numbers are omitted from text. The assembler retains the
 * original nodes and accepts only substitutions that preserve verifier types.</p>
 */
public final class JasmMethodWriter {

    public static final int MAX_METHOD_CHARS = 256 * 1024;

    /** Cases per switch that may appear in editable text. */
    public static final int MAX_SWITCH_CASES = 4096;

    private JasmMethodWriter() {}

    /** Rewrites a method body into the restricted text format. */
    public static String write(MethodNode method) throws JasmUnsupportedException {
        Map<LabelNode, String> labelNames = new LinkedHashMap<>();
        int nextLabel = 0;
        for (AbstractInsnNode insn : method.instructions) {
            if (insn instanceof LabelNode) {
                labelNames.put((LabelNode) insn, "L" + nextLabel++);
            }
        }

        StringBuilder sb = new StringBuilder(Math.min(8192, method.instructions.size() * 24 + 128));
        sb.append(".method ").append(method.name).append(' ').append(method.desc).append('\n');
        sb.append("    .locals ").append(method.maxLocals).append('\n');
        sb.append("    .stack ").append(method.maxStack).append('\n');
        for (TryCatchBlockNode block : method.tryCatchBlocks) {
            checkLength(sb);
            sb.append("    .catch ")
                    .append(block.type == null ? "all" : block.type)
                    .append(" from ").append(labelName(labelNames, block.start))
                    .append(" to ").append(labelName(labelNames, block.end))
                    .append(" using ").append(labelName(labelNames, block.handler))
                    .append('\n');
        }
        for (AbstractInsnNode insn : method.instructions) {
            checkLength(sb);
            if (insn instanceof LabelNode) {
                sb.append(labelName(labelNames, (LabelNode) insn)).append(":\n");
            } else if (insn instanceof FrameNode || insn instanceof LineNumberNode) {
                // Retained from the original method by the assembler.
            } else {
                sb.append("    ").append(instructionText(insn, labelNames)).append('\n');
            }
        }
        sb.append(".end method\n");
        checkLength(sb);
        return sb.toString();
    }

    private static void checkLength(StringBuilder text) throws JasmUnsupportedException {
        if (text.length() > MAX_METHOD_CHARS) {
            throw new JasmUnsupportedException("method text exceeds " + MAX_METHOD_CHARS + " characters");
        }
    }

    /** True when {@link #write} can render this method without loss. */
    public static boolean canWrite(MethodNode method) {
        try {
            write(method);
            return true;
        } catch (JasmUnsupportedException e) {
            return false;
        }
    }

    static String instructionText(AbstractInsnNode insn,
                                          Map<LabelNode, String> labelNames)
            throws JasmUnsupportedException {
        int op = insn.getOpcode();
        String mnemonic = mnemonic(op);
        if (insn instanceof InsnNode) {
            return mnemonic;
        }
        if (insn instanceof IntInsnNode) {
            return mnemonic + " " + ((IntInsnNode) insn).operand;
        }
        if (insn instanceof VarInsnNode) {
            return mnemonic + " " + ((VarInsnNode) insn).var;
        }
        if (insn instanceof TypeInsnNode) {
            return mnemonic + " " + ((TypeInsnNode) insn).desc;
        }
        if (insn instanceof FieldInsnNode) {
            FieldInsnNode field = (FieldInsnNode) insn;
            return mnemonic + " " + field.owner + "." + field.name + ":" + field.desc;
        }
        if (insn instanceof MethodInsnNode) {
            MethodInsnNode call = (MethodInsnNode) insn;
            return mnemonic + " " + call.owner + "." + call.name + call.desc;
        }
        if (insn instanceof JumpInsnNode) {
            return mnemonic + " " + labelName(labelNames, ((JumpInsnNode) insn).label);
        }
        if (insn instanceof TableSwitchInsnNode) {
            TableSwitchInsnNode table = (TableSwitchInsnNode) insn;
            int cases = table.labels.size();
            if (cases > MAX_SWITCH_CASES) {
                throw new JasmUnsupportedException("tableswitch has " + cases
                        + " cases; editable text allows at most " + MAX_SWITCH_CASES);
            }
            StringBuilder text = new StringBuilder(cases * 9 + 40);
            text.append(mnemonic).append(' ')
                    .append(labelName(labelNames, table.dflt)).append(' ')
                    .append(table.min).append(' ').append(table.max);
            for (LabelNode label : table.labels) {
                text.append(' ').append(labelName(labelNames, label));
            }
            return text.toString();
        }
        if (insn instanceof LookupSwitchInsnNode) {
            LookupSwitchInsnNode lookup = (LookupSwitchInsnNode) insn;
            int cases = lookup.labels.size();
            if (cases > MAX_SWITCH_CASES) {
                throw new JasmUnsupportedException("lookupswitch has " + cases
                        + " cases; editable text allows at most " + MAX_SWITCH_CASES);
            }
            StringBuilder text = new StringBuilder(cases * 16 + 40);
            text.append(mnemonic).append(' ')
                    .append(labelName(labelNames, lookup.dflt));
            for (int i = 0; i < cases; i++) {
                text.append(' ').append(lookup.keys.get(i)).append(':')
                        .append(labelName(labelNames, lookup.labels.get(i)));
            }
            return text.toString();
        }
        if (insn instanceof LdcInsnNode) {
            return mnemonic + " " + ldcText(((LdcInsnNode) insn).cst);
        }
        if (insn instanceof IincInsnNode) {
            IincInsnNode iinc = (IincInsnNode) insn;
            return mnemonic + " " + iinc.var + " " + iinc.incr;
        }
        if (insn instanceof MultiANewArrayInsnNode) {
            MultiANewArrayInsnNode multi = (MultiANewArrayInsnNode) insn;
            return mnemonic + " " + multi.desc + " " + multi.dims;
        }
        throw new JasmUnsupportedException(mnemonic
                + " has no editable text form in this version");
    }

    private static String ldcText(Object constant) throws JasmUnsupportedException {
        if (constant instanceof String) {
            return quote((String) constant);
        }
        if (constant instanceof Integer) {
            return constant.toString();
        }
        if (constant instanceof Float) {
            return constant + "f";
        }
        if (constant instanceof Long) {
            return constant + "L";
        }
        if (constant instanceof Double) {
            return constant + "d";
        }
        throw new JasmUnsupportedException("ldc of " + constant.getClass().getSimpleName()
                + " has no editable text form in this version");
    }

    static String quote(String value) {
        StringBuilder sb = new StringBuilder(value.length() + 8);
        sb.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
            }
        }
        sb.append('"');
        return sb.toString();
    }

    static String mnemonic(int opcode) {
        String name = opcode >= 0 && opcode < Printer.OPCODES.length
                ? Printer.OPCODES[opcode] : null;
        return name != null ? name.toLowerCase(java.util.Locale.ROOT) : "OPCODE_" + opcode;
    }

    private static String labelName(Map<LabelNode, String> names, LabelNode label)
            throws JasmUnsupportedException {
        String name = names.get(label);
        if (name == null) {
            throw new JasmUnsupportedException("label used outside the method body");
        }
        return name;
    }
}
