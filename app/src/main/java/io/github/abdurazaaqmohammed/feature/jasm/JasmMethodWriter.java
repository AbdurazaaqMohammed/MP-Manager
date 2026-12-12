package io.github.abdurazaaqmohammed.feature.jasm;

import org.objectweb.asm.ConstantDynamic;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.LookupSwitchInsnNode;
import org.objectweb.asm.tree.LineNumberNode;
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
 * <p>The format is intentionally narrower than Jasmin. {@code invokedynamic}
 * is one line: the call-site name, descriptor, bootstrap handle and bootstrap
 * arguments, with handles as {@code handle(kind,owner.name desc)} and types as
 * {@code type(desc)}. Arguments are limited to {@link #MAX_BOOTSTRAP_ARGS} and
 * {@code ConstantDynamic} stays unsupported, so a method containing one is
 * refused with {@link JasmUnsupportedException} and stays read-only in the UI.
 * Everything else (labels, jumps, try/catch, ldc constants including
 * {@code type(...)} class literals, wide locals) round-trips.</p>
 *
 * <p>Frames and line numbers are omitted from text. The assembler retains the
 * original nodes and accepts only substitutions that preserve verifier types.</p>
 */
public final class JasmMethodWriter {

    public static final int MAX_METHOD_CHARS = 256 * 1024;

    /** Bootstrap arguments rendered into one editable call-site line. */
    public static final int MAX_BOOTSTRAP_ARGS = 64;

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
        if (insn instanceof InvokeDynamicInsnNode) {
            InvokeDynamicInsnNode indy = (InvokeDynamicInsnNode) insn;
            int args = indy.bsmArgs == null ? 0 : indy.bsmArgs.length;
            if (args > MAX_BOOTSTRAP_ARGS) {
                throw new JasmUnsupportedException("invokedynamic has " + args
                        + " bootstrap arguments; editable text allows at most "
                        + MAX_BOOTSTRAP_ARGS);
            }
            StringBuilder text = new StringBuilder(args * 24 + 120);
            text.append(mnemonic).append(' ').append(indy.name).append(' ')
                    .append(indy.desc).append(' ').append(handleText(indy.bsm));
            Object[] bsmArgs = indy.bsmArgs == null ? new Object[0] : indy.bsmArgs;
            for (Object arg : bsmArgs) {
                text.append(' ').append(constantText(arg));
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
        if (constant instanceof Type) {
            return typeText((Type) constant);
        }
        throw new JasmUnsupportedException("ldc of " + constant.getClass().getSimpleName()
                + " has no editable text form in this version");
    }

    /** Text form for a bootstrap argument: a constant, type or method handle. */
    static String constantText(Object constant) throws JasmUnsupportedException {
        if (constant instanceof ConstantDynamic) {
            throw new JasmUnsupportedException(
                    "ConstantDynamic has no editable text form in this version");
        }
        if (constant instanceof Handle) {
            return handleText((Handle) constant);
        }
        if (constant instanceof Type) {
            return typeText((Type) constant);
        }
        return ldcText(constant);
    }

    static String handleText(Handle handle) {
        StringBuilder text = new StringBuilder(handle.getOwner().length()
                + handle.getName().length() + handle.getDesc().length() + 24);
        text.append("handle(").append(handleKind(handle.getTag()));
        if (handle.isInterface()) text.append("|itf");
        text.append(',').append(handle.getOwner()).append('.').append(handle.getName());
        if (handle.getTag() <= Opcodes.H_PUTSTATIC) {
            text.append(':').append(handle.getDesc());
        } else {
            text.append(handle.getDesc());
        }
        text.append(')');
        return text.toString();
    }

    static boolean isFieldHandle(int tag) {
        return tag >= Opcodes.H_GETFIELD && tag <= Opcodes.H_PUTSTATIC;
    }

    static String typeText(Type type) {
        return "type(" + type.getDescriptor() + ")";
    }

    /** Javap-style name for a method-handle tag. */
    static String handleKind(int tag) {
        switch (tag) {
            case Opcodes.H_GETFIELD: return "getfield";
            case Opcodes.H_GETSTATIC: return "getstatic";
            case Opcodes.H_PUTFIELD: return "putfield";
            case Opcodes.H_PUTSTATIC: return "putstatic";
            case Opcodes.H_INVOKEVIRTUAL: return "invokevirtual";
            case Opcodes.H_INVOKESTATIC: return "invokestatic";
            case Opcodes.H_INVOKESPECIAL: return "invokespecial";
            case Opcodes.H_NEWINVOKESPECIAL: return "newinvokespecial";
            case Opcodes.H_INVOKEINTERFACE: return "invokeinterface";
            default: return "handle_tag_" + tag;
        }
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
