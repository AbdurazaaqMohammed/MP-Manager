package io.github.abdurazaaqmohammed.feature.jasm;

import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.LookupSwitchInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.TableSwitchInsnNode;
import org.objectweb.asm.tree.MultiANewArrayInsnNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.util.Printer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Parses the restricted Jasm text format produced by {@link JasmMethodWriter}
 * back into a {@link MethodNode} instruction list.
 *
 * <p>Grammar, one construct per line:</p>
 * <pre>
 *   .method name descriptor
 *       .locals N
 *       .stack N
 *       .catch type|all from LABEL to LABEL using LABEL
 *   LABEL:
 *       mnemonic [operands]
 *   .end method
 * </pre>
 *
 * <p>Operands follow javap: {@code invokevirtual java/io/PrintStream.println:(Ljava/lang/String;)V},
 * {@code getstatic java/lang/System.out:Ljava/io/PrintStream;},
 * {@code goto L0}, {@code iinc 1 2}, {@code ldc "text"},
 * {@code ldc type(Ljava/lang/String;)},
 * {@code invokedynamic run ()Ljava/lang/Runnable; handle(invokestatic,com/example/F.body()V)},
 * {@code tableswitch Ldefault 0 2 L0 L1 L2}, {@code lookupswitch Ldefault 1:L0 3:L1}.
 * Handle arguments use {@code handle(kind,owner.name desc)}, field handles
 * {@code handle(getfield,owner.name:desc)}, and types {@code type(desc)}.</p>
 */
public final class JasmMethodParser {

    /** A method body ready to install into a {@link org.objectweb.asm.tree.MethodNode}. */
    public static final class Parsed {
        public final String name;
        public final String descriptor;
        public final int maxLocals;
        public final int maxStack;
        public final InsnList instructions;
        public final List<TryCatchBlockNode> tryCatchBlocks;

        Parsed(String name, String descriptor, int maxLocals, int maxStack,
               InsnList instructions, List<TryCatchBlockNode> tryCatchBlocks) {
            this.name = name;
            this.descriptor = descriptor;
            this.maxLocals = maxLocals;
            this.maxStack = maxStack;
            this.instructions = instructions;
            this.tryCatchBlocks = tryCatchBlocks;
        }
    }

    /** Parse failure carrying the 1-based source line for the editor caret. */
    public static final class JasmSyntaxException extends Exception {
        public final int line;

        JasmSyntaxException(int line, String message) {
            super(line > 0 ? "line " + line + ": " + message : message);
            this.line = line;
        }
    }

    private static final Map<String, Integer> OPCODES = buildOpcodeMap();
    private static final Map<Integer, String> NAMES = buildNameMap();
    private static final Map<String, Integer> HANDLE_KINDS = buildHandleKinds();

    private JasmMethodParser() {}

    public static Parsed parse(String text, String expectedName, String expectedDesc,
                               Map<String, Boolean> interfaceHints)
            throws JasmSyntaxException {
        if (text == null || text.length() > JasmMethodWriter.MAX_METHOD_CHARS) {
            throw new JasmSyntaxException(1, "method text is missing or too large");
        }
        String[] lines = text.split("\n", -1);
        String name = null;
        String desc = null;
        int maxLocals = -1;
        int maxStack = 0;
        InsnList out = new InsnList();
        List<TryCatchBlockNode> tryCatch = new ArrayList<>();
        Map<String, LabelNode> labels = new LinkedHashMap<>();
        java.util.Set<String> declaredLabels = new java.util.LinkedHashSet<>();
        boolean ended = false;

        for (int i = 0; i < lines.length; i++) {
            int lineNo = i + 1;
             String line = withoutComment(lines[i]).trim();
            if (line.isEmpty()) continue;
            if (ended) {
                throw new JasmSyntaxException(lineNo, "content after .end method");
            }

            if (line.startsWith(".method")) {
                if (name != null) {
                    throw new JasmSyntaxException(lineNo, "duplicate .method header");
                }
                String[] parts = line.split("\\s+");
                if (parts.length != 3) {
                    throw new JasmSyntaxException(lineNo,
                            "expected .method <name> <descriptor>");
                }
                name = parts[1];
                desc = parts[2];
                if (!name.equals(expectedName) || !desc.equals(expectedDesc)) {
                    throw new JasmSyntaxException(lineNo,
                            "header must stay .method " + expectedName + " " + expectedDesc);
                }
                continue;
            }
            if (name == null) {
                throw new JasmSyntaxException(lineNo, "body must start with .method");
            }
            if (line.equals(".end method")) {
                ended = true;
                continue;
            }
            if (line.startsWith(".locals ")) {
                maxLocals = parseInt(line.substring(8).trim(), lineNo, ".locals");
                continue;
            }
            if (line.startsWith(".stack ")) {
                maxStack = parseInt(line.substring(7).trim(), lineNo, ".stack");
                continue;
            }
            if (line.startsWith(".catch ")) {
                tryCatch.add(parseCatch(line.substring(7).trim(), labels, lineNo));
                continue;
            }
            if (line.startsWith(".")) {
                throw new JasmSyntaxException(lineNo, "unknown directive: " + line);
            }

            if (line.endsWith(":") && line.indexOf(' ') < 0) {
                String labelName = line.substring(0, line.length() - 1);
                if (!isLabelName(labelName)) {
                    throw new JasmSyntaxException(lineNo, "bad label name: " + labelName);
                }
                if (!declaredLabels.add(labelName)) {
                    throw new JasmSyntaxException(lineNo, "duplicate label: " + labelName);
                }
                LabelNode label = labels.get(labelName);
                if (label == null) {
                    label = new LabelNode();
                    labels.put(labelName, label);
                }
                out.add(label);
                continue;
            }

            parseInstruction(line, lineNo, out, labels, interfaceHints);
        }

        if (name == null) {
            throw new JasmSyntaxException(1, "missing .method header");
        }
        if (!ended) {
            throw new JasmSyntaxException(lines.length, "missing .end method");
        }
        if (maxLocals < 0) {
            throw new JasmSyntaxException(1, "missing .locals directive");
        }
        if (out.size() == 0) {
            throw new JasmSyntaxException(1, "method body has no instructions");
        }
        for (String label : labels.keySet()) {
            if (!declaredLabels.contains(label)) {
                throw new JasmSyntaxException(1, "unknown label: " + label);
            }
        }
        return new Parsed(name, desc, maxLocals, maxStack, out, tryCatch);
    }

    private static void parseInstruction(String line, int lineNo, InsnList out,
                                         Map<String, LabelNode> labels,
                                         Map<String, Boolean> interfaceHints)
            throws JasmSyntaxException {
        int space = line.indexOf(' ');
        String mnemonic = space < 0 ? line : line.substring(0, space);
        String operand = space < 0 ? "" : line.substring(space + 1).trim();
        Integer boxed = OPCODES.get(mnemonic.toUpperCase(java.util.Locale.ROOT));
        if (boxed == null) {
            throw new JasmSyntaxException(lineNo, "unknown mnemonic: " + mnemonic);
        }
        int op = boxed;
        if (op == Opcodes.TABLESWITCH) {
            out.add(parseTableSwitch(operand, lineNo, labels));
            return;
        }
        if (op == Opcodes.LOOKUPSWITCH) {
            out.add(parseLookupSwitch(operand, lineNo, labels));
            return;
        }
        if (op == Opcodes.INVOKEDYNAMIC) {
            out.add(parseInvokeDynamic(operand, lineNo));
            return;
        }

        if (isNoOperand(op)) {
            expectNoOperand(operand, lineNo, mnemonic);
            out.add(new InsnNode(op));
            return;
        }
        if (isShortVar(op)) {
            expectNoOperand(operand, lineNo, mnemonic);
            out.add(new InsnNode(op));
            return;
        }
        if (isVarInsn(op)) {
            out.add(new VarInsnNode(op, parseInt(operand, lineNo, mnemonic)));
            return;
        }
        if (op == Opcodes.BIPUSH || op == Opcodes.SIPUSH || op == Opcodes.NEWARRAY) {
            out.add(new IntInsnNode(op, parseInt(operand, lineNo, mnemonic)));
            return;
        }
        if (op == Opcodes.LDC || op == 19 || op == 20) {
            out.add(new LdcInsnNode(parseConstant(operand, lineNo)));
            return;
        }
        if (op == Opcodes.IINC) {
            String[] parts = operand.split("\\s+");
            if (parts.length != 2) {
                throw new JasmSyntaxException(lineNo, "iinc needs <var> <increment>");
            }
            out.add(new IincInsnNode(parseInt(parts[0], lineNo, mnemonic),
                    parseInt(parts[1], lineNo, mnemonic)));
            return;
        }
        if (isJump(op)) {
            LabelNode label = labelRef(operand, lineNo, labels);
            out.add(new JumpInsnNode(op, label));
            return;
        }
        if (op == Opcodes.INVOKEVIRTUAL || op == Opcodes.INVOKESPECIAL
                || op == Opcodes.INVOKESTATIC || op == Opcodes.INVOKEINTERFACE) {
            int paren = operand.indexOf('(');
            if (paren <= 0) {
                throw new JasmSyntaxException(lineNo,
                        "expected owner.name(descriptor)");
            }
            String qualified = operand.substring(0, paren);
            int dot = qualified.lastIndexOf('.');
            if (dot <= 0) {
                throw new JasmSyntaxException(lineNo, "expected owner.name(descriptor)");
            }
            String owner = qualified.substring(0, dot);
            String callName = qualified.substring(dot + 1);
            String callDesc = operand.substring(paren).trim();
            boolean itf = op == Opcodes.INVOKEINTERFACE;
            if (!itf && interfaceHints != null) {
                Boolean hint = interfaceHints.get(op + " " + owner + "." + callName + callDesc);
                if (hint != null) itf = hint;
            }
            out.add(new MethodInsnNode(op, owner, callName, callDesc, itf));
            return;
        }
        if (isField(op)) {
            int colon = operand.lastIndexOf(':');
            int dot = colon < 0 ? -1 : operand.lastIndexOf('.', colon);
            if (colon <= 0 || dot <= 0) {
                throw new JasmSyntaxException(lineNo, "expected owner.name:type");
            }
            out.add(new FieldInsnNode(op, operand.substring(0, dot),
                    operand.substring(dot + 1, colon), operand.substring(colon + 1)));
            return;
        }
        if (op == Opcodes.NEW || op == Opcodes.ANEWARRAY
                || op == Opcodes.CHECKCAST || op == Opcodes.INSTANCEOF) {
            if (operand.isEmpty()) {
                throw new JasmSyntaxException(lineNo, "missing type on " + mnemonic);
            }
            out.add(new TypeInsnNode(op, operand));
            return;
        }
        if (op == Opcodes.MULTIANEWARRAY) {
            String[] parts = operand.split("\\s+");
            if (parts.length != 2) {
                throw new JasmSyntaxException(lineNo, "expected <type> <dimensions>");
            }
            out.add(new MultiANewArrayInsnNode(parts[0], parseInt(parts[1], lineNo, mnemonic)));
            return;
        }
        throw new JasmSyntaxException(lineNo, mnemonic + " is not editable here");
    }

    private static InvokeDynamicInsnNode parseInvokeDynamic(String operand, int lineNo)
            throws JasmSyntaxException {
        List<String> tokens = splitTokens(operand, lineNo);
        if (tokens.size() < 3) {
            throw new JasmSyntaxException(lineNo,
                    "invokedynamic needs <name> <descriptor> <handle> [argument]...");
        }
        String name = tokens.get(0);
        if (name.isEmpty() || name.indexOf('(') >= 0 || name.indexOf('.') >= 0
                || name.indexOf(';') >= 0 || name.indexOf('[') >= 0) {
            throw new JasmSyntaxException(lineNo, "bad invokedynamic name: " + name);
        }
        String desc = tokens.get(1);
        try {
            Type.getMethodType(desc);
        } catch (RuntimeException e) {
            throw new JasmSyntaxException(lineNo, "bad invokedynamic descriptor: " + desc);
        }
        Handle bsm = parseHandle(tokens.get(2), lineNo);
        int argCount = tokens.size() - 3;
        if (argCount > JasmMethodWriter.MAX_BOOTSTRAP_ARGS) {
            throw new JasmSyntaxException(lineNo, "invokedynamic has " + argCount
                    + " bootstrap arguments; editable text allows at most "
                    + JasmMethodWriter.MAX_BOOTSTRAP_ARGS);
        }
        Object[] args = new Object[argCount];
        for (int i = 0; i < argCount; i++) {
            args[i] = parseBootstrapArgument(tokens.get(i + 3), lineNo);
        }
        return new InvokeDynamicInsnNode(name, desc, bsm, args);
    }

    private static Object parseBootstrapArgument(String token, int lineNo)
            throws JasmSyntaxException {
        if (token.startsWith("handle(")) return parseHandle(token, lineNo);
        if (token.startsWith("type(")) return parseType(token, lineNo);
        return parseConstant(token, lineNo);
    }

    private static Handle parseHandle(String token, int lineNo) throws JasmSyntaxException {
        if (!token.startsWith("handle(") || !token.endsWith(")")) {
            throw new JasmSyntaxException(lineNo, "expected handle(kind,owner.name desc)");
        }
        String inner = token.substring(7, token.length() - 1);
        int comma = inner.indexOf(',');
        if (comma <= 0 || comma == inner.length() - 1) {
            throw new JasmSyntaxException(lineNo, "expected handle(kind,owner.name desc)");
        }
        String kind = inner.substring(0, comma);
        boolean itf = kind.endsWith("|itf");
        if (itf) kind = kind.substring(0, kind.length() - 4);
        Integer tag = HANDLE_KINDS.get(kind);
        if (tag == null) {
            throw new JasmSyntaxException(lineNo, "unknown handle kind: " + kind);
        }
        if (itf && JasmMethodWriter.isFieldHandle(tag)) {
            throw new JasmSyntaxException(lineNo, "field handles cannot be interface handles");
        }
        String member = inner.substring(comma + 1);
        String owner;
        String memberName;
        String memberDesc;
        int dot;
        if (JasmMethodWriter.isFieldHandle(tag)) {
            int colon = member.lastIndexOf(':');
            dot = colon < 0 ? -1 : member.lastIndexOf('.', colon);
            if (colon <= 0 || dot <= 0) {
                throw new JasmSyntaxException(lineNo,
                        "expected handle(getfield,owner.name:desc)");
            }
            owner = member.substring(0, dot);
            memberName = member.substring(dot + 1, colon);
            memberDesc = member.substring(colon + 1);
        } else {
            int paren = member.indexOf('(');
            dot = paren < 0 ? -1 : member.lastIndexOf('.', paren);
            if (paren <= 0 || dot <= 0) {
                throw new JasmSyntaxException(lineNo,
                        "expected handle(invokestatic,owner.name desc)");
            }
            owner = member.substring(0, dot);
            memberName = member.substring(dot + 1, paren);
            memberDesc = member.substring(paren);
            try {
                Type.getMethodType(memberDesc);
            } catch (RuntimeException e) {
                throw new JasmSyntaxException(lineNo, "bad handle descriptor: " + memberDesc);
            }
        }
        return new Handle(tag, owner, memberName, memberDesc, itf);
    }

    private static Type parseType(String token, int lineNo) throws JasmSyntaxException {
        if (!token.startsWith("type(") || !token.endsWith(")")) {
            throw new JasmSyntaxException(lineNo, "expected type(descriptor)");
        }
        String desc = token.substring(5, token.length() - 1);
        try {
            return Type.getType(desc);
        } catch (RuntimeException e) {
            throw new JasmSyntaxException(lineNo, "bad type descriptor: " + desc);
        }
    }

    /** Splits an operand list, keeping quoted strings and parenthesised groups whole. */
    private static List<String> splitTokens(String text, int lineNo)
            throws JasmSyntaxException {
        List<String> out = new ArrayList<>();
        StringBuilder token = new StringBuilder();
        boolean quoted = false;
        boolean escaped = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                token.append(c);
                if (escaped) {
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if (c == '"') {
                    quoted = false;
                }
                continue;
            }
            if (c == '"') {
                quoted = true;
                token.append(c);
            } else if (c == ' ' || c == '\t') {
                if (token.length() > 0) {
                    out.add(token.toString());
                    token.setLength(0);
                }
            } else {
                token.append(c);
            }
        }
        if (quoted) {
            throw new JasmSyntaxException(lineNo, "unterminated string constant");
        }
        if (token.length() > 0) out.add(token.toString());
        return out;
    }

    private static TableSwitchInsnNode parseTableSwitch(String operand, int lineNo,
                                                        Map<String, LabelNode> labels)
            throws JasmSyntaxException {
        String[] parts = operand.isEmpty() ? new String[0] : operand.split("\\s+");
        if (parts.length < 4) {
            throw new JasmSyntaxException(lineNo,
                    "tableswitch needs <default> <low> <high> <label>...");
        }
        int low = parseInt(parts[1], lineNo, "tableswitch low");
        int high = parseInt(parts[2], lineNo, "tableswitch high");
        if (low > high) {
            throw new JasmSyntaxException(lineNo, "tableswitch low is above high");
        }
        long cases = (long) high - low + 1;
        if (cases > JasmMethodWriter.MAX_SWITCH_CASES) {
            throw new JasmSyntaxException(lineNo, "tableswitch has " + cases
                    + " cases; editable text allows at most "
                    + JasmMethodWriter.MAX_SWITCH_CASES);
        }
        if (parts.length != 3 + cases) {
            throw new JasmSyntaxException(lineNo, "tableswitch needs " + cases
                    + " labels for " + low + ".." + high + ", got " + (parts.length - 3));
        }
        LabelNode[] targets = new LabelNode[(int) cases];
        for (int i = 0; i < cases; i++) {
            targets[i] = labelRef(parts[3 + i], lineNo, labels);
        }
        return new TableSwitchInsnNode(low, high, labelRef(parts[0], lineNo, labels), targets);
    }

    private static LookupSwitchInsnNode parseLookupSwitch(String operand, int lineNo,
                                                          Map<String, LabelNode> labels)
            throws JasmSyntaxException {
        String[] parts = operand.isEmpty() ? new String[0] : operand.split("\\s+");
        if (parts.length < 2) {
            throw new JasmSyntaxException(lineNo,
                    "lookupswitch needs <default> <key>:<label>...");
        }
        int pairs = parts.length - 1;
        if (pairs > JasmMethodWriter.MAX_SWITCH_CASES) {
            throw new JasmSyntaxException(lineNo, "lookupswitch has " + pairs
                    + " cases; editable text allows at most "
                    + JasmMethodWriter.MAX_SWITCH_CASES);
        }
        List<Integer> keys = new ArrayList<>(pairs);
        List<LabelNode> targets = new ArrayList<>(pairs);
        int previous = Integer.MIN_VALUE;
        for (int i = 0; i < pairs; i++) {
            String token = parts[1 + i];
            int colon = token.indexOf(':');
            if (colon <= 0 || colon == token.length() - 1) {
                throw new JasmSyntaxException(lineNo, "expected <key>:<label>, got '" + token + "'");
            }
            int key = parseInt(token.substring(0, colon), lineNo, "lookupswitch key");
            if (i > 0 && key <= previous) {
                throw new JasmSyntaxException(lineNo,
                        "lookupswitch keys must strictly increase");
            }
            previous = key;
            keys.add(key);
            targets.add(labelRef(token.substring(colon + 1), lineNo, labels));
        }
        int[] keyArray = new int[pairs];
        for (int i = 0; i < pairs; i++) keyArray[i] = keys.get(i);
        return new LookupSwitchInsnNode(labelRef(parts[0], lineNo, labels), keyArray,
                targets.toArray(new LabelNode[0]));
    }

    private static String withoutComment(String line) {
        boolean quoted = false;
        boolean escaped = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (escaped) {
                escaped = false;
            } else if (quoted && c == '\\') {
                escaped = true;
            } else if (c == '"') {
                quoted = !quoted;
            } else if (c == '#' && !quoted) {
                return line.substring(0, i);
            }
        }
        return line;
    }

    private static TryCatchBlockNode parseCatch(String rest, Map<String, LabelNode> labels,
                                                int lineNo) throws JasmSyntaxException {
        String[] parts = rest.split("\\s+");
        if (parts.length != 7 || !"from".equals(parts[1]) || !"to".equals(parts[3])
                || !"using".equals(parts[5])) {
            throw new JasmSyntaxException(lineNo,
                    "expected .catch <type|all> from <label> to <label> using <label>");
        }
        String type = "all".equals(parts[0]) ? null : parts[0];
        return new TryCatchBlockNode(labelRef(parts[2], lineNo, labels),
                labelRef(parts[4], lineNo, labels),
                labelRef(parts[6], lineNo, labels), type);
    }

    private static LabelNode labelRef(String name, int lineNo, Map<String, LabelNode> labels)
            throws JasmSyntaxException {
        if (!isLabelName(name)) {
            throw new JasmSyntaxException(lineNo, "bad label name: " + name);
        }
        LabelNode label = labels.get(name);
        if (label == null) {
            label = new LabelNode();
            labels.put(name, label);
        }
        return label;
    }

    private static Object parseConstant(String token, int lineNo) throws JasmSyntaxException {
        if (token.startsWith("\"")) {
            return parseQuoted(token, lineNo);
        }
        if (token.startsWith("type(")) {
            return parseType(token, lineNo);
        }
        try {
            if (token.endsWith("f") || token.endsWith("F")) {
                return Float.parseFloat(token.substring(0, token.length() - 1));
            }
            if (token.endsWith("L")) {
                return Long.parseLong(token.substring(0, token.length() - 1));
            }
            if (token.endsWith("d") || token.endsWith("D")) {
                return Double.parseDouble(token.substring(0, token.length() - 1));
            }
            return Integer.parseInt(token);
        } catch (NumberFormatException e) {
            throw new JasmSyntaxException(lineNo, "bad constant: " + token);
        }
    }

    private static String parseQuoted(String token, int lineNo) throws JasmSyntaxException {
        if (token.length() < 2 || !token.endsWith("\"")) {
            throw new JasmSyntaxException(lineNo, "unterminated string constant");
        }
        StringBuilder sb = new StringBuilder(token.length());
        for (int i = 1; i < token.length() - 1; i++) {
            char c = token.charAt(i);
            if (c == '"') throw new JasmSyntaxException(lineNo, "unexpected quote in string constant");
            if (c != '\\') {
                sb.append(c);
                continue;
            }
            if (++i >= token.length() - 1) {
                throw new JasmSyntaxException(lineNo, "dangling escape");
            }
            char e = token.charAt(i);
            switch (e) {
                case '"': sb.append('"'); break;
                case '\\': sb.append('\\'); break;
                case 'n': sb.append('\n'); break;
                case 'r': sb.append('\r'); break;
                case 't': sb.append('\t'); break;
                case 'u':
                    if (i + 4 >= token.length()) {
                        throw new JasmSyntaxException(lineNo, "bad \\u escape");
                    }
                    try {
                        sb.append((char) Integer.parseInt(
                                token.substring(i + 1, i + 5), 16));
                    } catch (NumberFormatException ex) {
                        throw new JasmSyntaxException(lineNo, "bad \\u escape");
                    }
                    i += 4;
                    break;
                default:
                    throw new JasmSyntaxException(lineNo, "unknown escape: \\" + e);
            }
        }
        return sb.toString();
    }

    private static void expectNoOperand(String operand, int lineNo, String mnemonic)
            throws JasmSyntaxException {
        if (!operand.isEmpty()) {
            throw new JasmSyntaxException(lineNo, mnemonic + " takes no operand");
        }
    }

    private static int parseInt(String value, int lineNo, String what)
            throws JasmSyntaxException {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new JasmSyntaxException(lineNo, what + ": expected an integer, got '" + value + "'");
        }
    }

    private static boolean isLabelName(String name) {
        if (name.isEmpty()) return false;
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (!(Character.isLetterOrDigit(c) || c == '_')) return false;
        }
        return true;
    }

    private static Map<String, Integer> buildHandleKinds() {
        Map<String, Integer> map = new HashMap<>();
        map.put("getfield", Opcodes.H_GETFIELD);
        map.put("getstatic", Opcodes.H_GETSTATIC);
        map.put("putfield", Opcodes.H_PUTFIELD);
        map.put("putstatic", Opcodes.H_PUTSTATIC);
        map.put("invokevirtual", Opcodes.H_INVOKEVIRTUAL);
        map.put("invokestatic", Opcodes.H_INVOKESTATIC);
        map.put("invokespecial", Opcodes.H_INVOKESPECIAL);
        map.put("newinvokespecial", Opcodes.H_NEWINVOKESPECIAL);
        map.put("invokeinterface", Opcodes.H_INVOKEINTERFACE);
        return map;
    }

    private static boolean isNoOperand(int op) {
        if (op == Opcodes.NOP || op == Opcodes.ACONST_NULL) return true;
        if (op >= Opcodes.ICONST_M1 && op <= Opcodes.DCONST_1) return true;
        if (op >= Opcodes.IALOAD && op <= Opcodes.SALOAD) return true;
        if (op >= Opcodes.IASTORE && op <= Opcodes.SASTORE) return true;
        if (op >= Opcodes.POP && op <= Opcodes.SWAP) return true;
        if (op >= Opcodes.IADD && op <= Opcodes.DNEG) return true;
        if (op >= Opcodes.ISHL && op <= Opcodes.LXOR) return true;
        if (op >= Opcodes.I2L && op <= Opcodes.I2S) return true;
        if (op >= Opcodes.LCMP && op <= Opcodes.DCMPG) return true;
        if (op >= Opcodes.IRETURN && op <= Opcodes.RETURN) return true;
        return op == Opcodes.ARRAYLENGTH || op == Opcodes.ATHROW
                || op == Opcodes.MONITORENTER || op == Opcodes.MONITOREXIT;
    }

    private static boolean isShortVar(int op) {
        // ILOAD_0..ALOAD_3 = 26..45, ISTORE_0..ASTORE_3 = 59..78.
        return (op >= 26 && op <= 45) || (op >= 59 && op <= 78);
    }

    private static boolean isVarInsn(int op) {
        return (op >= Opcodes.ILOAD && op <= Opcodes.ALOAD)
                || (op >= Opcodes.ISTORE && op <= Opcodes.ASTORE)
                || op == Opcodes.RET;
    }

    private static boolean isJump(int op) {
        return (op >= Opcodes.IFEQ && op <= Opcodes.JSR)
                || op == Opcodes.IFNULL || op == Opcodes.IFNONNULL;
    }

    private static boolean isField(int op) {
        return op >= Opcodes.GETSTATIC && op <= Opcodes.PUTFIELD;
    }

    private static Map<String, Integer> buildOpcodeMap() {
        Map<String, Integer> map = new HashMap<>();
        for (int i = 0; i < Printer.OPCODES.length; i++) {
            String name = Printer.OPCODES[i];
            if (name != null) map.put(name, i);
        }
        return map;
    }

    private static Map<Integer, String> buildNameMap() {
        Map<Integer, String> map = new HashMap<>();
        for (int i = 0; i < Printer.OPCODES.length; i++) {
            if (Printer.OPCODES[i] != null) map.put(i, Printer.OPCODES[i]);
        }
        return map;
    }

    static String mnemonicOf(int opcode) {
        return NAMES.get(opcode);
    }
}
