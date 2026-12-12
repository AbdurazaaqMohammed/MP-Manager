package io.github.abdurazaaqmohammed.feature.jasm;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.TryCatchBlockNode;

import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads, assembles and saves one method body inside a JVM class file.
 *
 * <p>Only constant substitutions of the same verifier type are supported.
 * The original instructions, labels, frames, handlers and debug tables remain
 * in place. Unedited methods are copied directly by ClassReader/ClassWriter;
 * no hierarchy is resolved and no stack-map frame is recomputed.</p>
 *
 * <p>Saving is atomic: the original is copied to {@code name.class.bak} once,
 * the assembled class is written to a sibling temp file and moved into place.</p>
 */
public final class ClassAssembler {

    public static final long MAX_FILE_BYTES = 64L * 1024 * 1024;

    /** One selectable method row for the editor picker. */
    public static final class MethodEntry {
        public final String name;
        public final String descriptor;
        public final boolean editable;
        public final String reason;

        MethodEntry(String name, String descriptor, boolean editable, String reason) {
            this.name = name;
            this.descriptor = descriptor;
            this.editable = editable;
            this.reason = reason;
        }

        public String signature() {
            return name + descriptor;
        }
    }

    private ClassAssembler() {}

    /** Lists every method in declaration order with its editability. */
    public static List<MethodEntry> listMethods(File file) throws IOException {
        ClassNode node = readClass(file);
        List<MethodEntry> out = new ArrayList<>(node.methods.size());
        for (MethodNode method : node.methods) {
            boolean hasCode = (method.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) == 0;
            if (!hasCode) {
                out.add(new MethodEntry(method.name, method.desc, false, "no code"));
            } else if (!JasmMethodWriter.canWrite(method)) {
                out.add(new MethodEntry(method.name, method.desc, false,
                        unsupportedReason(method)));
            } else {
                out.add(new MethodEntry(method.name, method.desc, true, null));
            }
        }
        return out;
    }

    /** Returns the current body text of one method. */
    public static String readMethod(File file, String name, String descriptor)
            throws IOException, JasmUnsupportedException {
        MethodNode method = findMethod(readClass(file), name, descriptor);
        return JasmMethodWriter.write(method);
    }

    /** Assembles {@code text} and replaces the method body in {@code file}. */
    public static void saveMethod(File file, String name, String descriptor, String text)
            throws IOException, JasmMethodParser.JasmSyntaxException {
        if (file == null || !file.isFile()) {
            throw new IOException("Not a file: " + file);
        }
        if (file.length() > MAX_FILE_BYTES) {
            throw new IOException("File is larger than " + MAX_FILE_BYTES + " bytes");
        }

        ClassReader reader = new ClassReader(Files.readAllBytes(file.toPath()));
        ClassNode node = new ClassNode();
        reader.accept(node, 0);
        MethodNode method = findMethod(node, name, descriptor);
        if ((method.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) != 0) {
            throw new IOException("Method has no body: " + name + descriptor);
        }

        if (!JasmMethodWriter.canWrite(method)) {
            throw new IOException("Method has no supported editable text form");
        }
        JasmMethodParser.Parsed parsed = JasmMethodParser.parse(
                text, name, descriptor, interfaceHints(method));
        int expectedInstructions = countInstructions(parsed.instructions);
        applySupportedEdit(method, parsed);

        // Using the reader-backed writer and returning its MethodVisitor for
        // unrelated methods enables ASM's exact Code/StackMapTable copy path.
        ClassWriter writer = new ClassWriter(reader, 0);
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String methodName, String desc,
                                             String signature, String[] exceptions) {
                if (name.equals(methodName) && descriptor.equals(desc)) {
                    method.accept(writer);
                    return null;
                }
                return super.visitMethod(access, methodName, desc, signature, exceptions);
            }
        }, 0);
        byte[] bytes = writer.toByteArray();
        verifyRoundTrip(bytes, name, descriptor, expectedInstructions);
        writeAtomically(file, bytes);
    }

    private static void applySupportedEdit(MethodNode method, JasmMethodParser.Parsed parsed)
            throws IOException {
        List<AbstractInsnNode> original = executable(method.instructions);
        List<AbstractInsnNode> edited = executable(parsed.instructions);
        if (method.maxLocals != parsed.maxLocals || method.maxStack != parsed.maxStack
                || original.size() != edited.size()) {
            throw unsafeEdit();
        }
        Map<LabelNode, String> oldLabels = labelsAtInstructions(method.instructions);
        Map<LabelNode, String> newLabels = labelsAtInstructions(parsed.instructions);
        if (method.tryCatchBlocks.size() != parsed.tryCatchBlocks.size()) throw unsafeEdit();
        for (int i = 0; i < method.tryCatchBlocks.size(); i++) {
            TryCatchBlockNode a = method.tryCatchBlocks.get(i);
            TryCatchBlockNode b = parsed.tryCatchBlocks.get(i);
            if (!java.util.Objects.equals(a.type, b.type)
                    || !java.util.Objects.equals(oldLabels.get(a.start), newLabels.get(b.start))
                    || !java.util.Objects.equals(oldLabels.get(a.end), newLabels.get(b.end))
                    || !java.util.Objects.equals(oldLabels.get(a.handler), newLabels.get(b.handler))) {
                throw unsafeEdit();
            }
        }
        for (int i = 0; i < original.size(); i++) {
            AbstractInsnNode a = original.get(i);
            AbstractInsnNode b = edited.get(i);
            Object before = constant(a);
            Object after = constant(b);
            if (before != null && after != null && before.getClass() == after.getClass()) {
                if (before instanceof org.objectweb.asm.Type
                        && ((org.objectweb.asm.Type) before).getSort()
                        != ((org.objectweb.asm.Type) after).getSort()) {
                    throw unsafeEdit();
                }
                // Labels still surround this instruction, even if ldc becomes
                // ldc_w or an integer push changes width. ASM relocates offsets.
                AbstractInsnNode replacement = b.clone(new HashMap<>());
                replacement.visibleTypeAnnotations = a.visibleTypeAnnotations;
                replacement.invisibleTypeAnnotations = a.invisibleTypeAnnotations;
                method.instructions.set(a, replacement);
            } else if (a instanceof InvokeDynamicInsnNode || b instanceof InvokeDynamicInsnNode) {
                if (!(a instanceof InvokeDynamicInsnNode && b instanceof InvokeDynamicInsnNode)
                        || !compatibleCallSite((InvokeDynamicInsnNode) a,
                        (InvokeDynamicInsnNode) b)) {
                    throw unsafeEdit();
                }
                AbstractInsnNode replacement = b.clone(new HashMap<>());
                replacement.visibleTypeAnnotations = a.visibleTypeAnnotations;
                replacement.invisibleTypeAnnotations = a.invisibleTypeAnnotations;
                method.instructions.set(a, replacement);
            } else {
                try {
                    if (!JasmMethodWriter.instructionText(a, oldLabels).equals(
                            JasmMethodWriter.instructionText(b, newLabels))) throw unsafeEdit();
                } catch (JasmUnsupportedException e) {
                    throw new IOException(e.getMessage(), e);
                }
            }
        }
    }

    /**
     * True when both call sites keep the same name, descriptor, handle kind and
     * argument types, so only constant content may have changed.
     */
    private static boolean compatibleCallSite(InvokeDynamicInsnNode a,
                                              InvokeDynamicInsnNode b) {
        if (!a.name.equals(b.name) || !a.desc.equals(b.desc)) return false;
        // Pin the whole bootstrap handle, not just its kind: retargeting
        // the bootstrap method would redirect every call through this site.
        if (!a.bsm.equals(b.bsm)) {
            return false;
        }
        Object[] first = a.bsmArgs == null ? new Object[0] : a.bsmArgs;
        Object[] second = b.bsmArgs == null ? new Object[0] : b.bsmArgs;
        if (first.length != second.length) return false;
        for (int i = 0; i < first.length; i++) {
            if (first[i].getClass() != second[i].getClass()) return false;
            if (first[i] instanceof org.objectweb.asm.Handle) {
                // Pin the whole handle (owner/name/descriptor/kind): a
                // lambda impl-method handle must not be retargetable here.
                if (!first[i].equals(second[i])) {
                    return false;
                }
            } else if (first[i] instanceof org.objectweb.asm.Type) {
                if (((org.objectweb.asm.Type) first[i]).getSort()
                        != ((org.objectweb.asm.Type) second[i]).getSort()) {
                    return false;
                }
            }
        }
        return true;
    }

    private static IOException unsafeEdit() {
        return new IOException("Only constants of the same type may be changed. "
                + "Keep instructions, branches, calls, handlers, .locals and .stack unchanged; "
                + "structural edits require hierarchy-aware verification. File not written.");
    }

    private static List<AbstractInsnNode> executable(org.objectweb.asm.tree.InsnList list) {
        List<AbstractInsnNode> result = new ArrayList<>();
        for (AbstractInsnNode insn : list) if (insn.getOpcode() >= 0) result.add(insn);
        return result;
    }

    private static Map<LabelNode, String> labelsAtInstructions(org.objectweb.asm.tree.InsnList list) {
        Map<LabelNode, String> labels = new HashMap<>();
        int index = 0;
        for (AbstractInsnNode insn : list) {
            if (insn instanceof LabelNode) labels.put((LabelNode) insn, "I" + index);
            if (insn.getOpcode() >= 0) index++;
        }
        return labels;
    }

    private static Object constant(AbstractInsnNode insn) throws IOException {
        int op = insn.getOpcode();
        if (op >= Opcodes.ICONST_M1 && op <= Opcodes.ICONST_5) return op - Opcodes.ICONST_0;
        if (op >= Opcodes.LCONST_0 && op <= Opcodes.LCONST_1) return (long) (op - Opcodes.LCONST_0);
        if (op >= Opcodes.FCONST_0 && op <= Opcodes.FCONST_2) return (float) (op - Opcodes.FCONST_0);
        if (op >= Opcodes.DCONST_0 && op <= Opcodes.DCONST_1) return (double) (op - Opcodes.DCONST_0);
        if (op == Opcodes.BIPUSH || op == Opcodes.SIPUSH) {
            int value = ((IntInsnNode) insn).operand;
            if (value < (op == Opcodes.BIPUSH ? -128 : -32768)
                    || value > (op == Opcodes.BIPUSH ? 127 : 32767)) throw unsafeEdit();
            return value;
        }
        if (insn instanceof LdcInsnNode) {
            Object value = ((LdcInsnNode) insn).cst;
            if (value instanceof String || value instanceof Integer || value instanceof Long
                    || value instanceof Float || value instanceof Double
                    || value instanceof org.objectweb.asm.Type) return value;
        }
        return null;
    }

    private static int countInstructions(org.objectweb.asm.tree.InsnList list) {
        int count = 0;
        for (AbstractInsnNode insn : list) {
            if (!(insn instanceof org.objectweb.asm.tree.LabelNode)
                    && !(insn instanceof org.objectweb.asm.tree.LineNumberNode)
                    && !(insn instanceof org.objectweb.asm.tree.FrameNode)) {
                count++;
            }
        }
        return count;
    }

    private static void verifyRoundTrip(byte[] bytes, String name, String descriptor,
                                        int expectedInstructions)
            throws IOException {
        try {
            ClassNode check = new ClassNode();
            new ClassReader(bytes).accept(check, 0);
            MethodNode method = findMethod(check, name, descriptor);
            int actual = 0;
            for (AbstractInsnNode insn : method.instructions) {
                if (!(insn instanceof org.objectweb.asm.tree.LabelNode)
                        && !(insn instanceof org.objectweb.asm.tree.LineNumberNode)
                        && !(insn instanceof org.objectweb.asm.tree.FrameNode)) {
                    actual++;
                }
            }
            if (actual != expectedInstructions) {
                throw new IOException("Assembled method lost instructions ("
                        + actual + " of " + expectedInstructions + "); file not written");
            }
        } catch (RuntimeException e) {
            throw new IOException("Assembled class failed to re-read: " + e.getMessage(), e);
        }
    }

    static void writeAtomically(File file, byte[] bytes) throws IOException {
        Path target = file.toPath().toAbsolutePath();
        Path dir = target.getParent();
        File backup = new File(file.getPath() + ".bak");
        if (!backup.exists()) {
            Files.copy(target, backup.toPath(), StandardCopyOption.COPY_ATTRIBUTES);
        }
        Path temp = Files.createTempFile(dir, file.getName() + ".", ".tmp");
        try {
            Files.write(temp, bytes);
            try {
                Files.move(temp, target,
                        StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    static ClassNode readClass(File file) throws IOException {
        if (file == null || !file.isFile()) {
            throw new IOException("Not a file: " + file);
        }
        if (file.length() > MAX_FILE_BYTES) {
            throw new IOException("File is larger than " + MAX_FILE_BYTES + " bytes");
        }
        try {
            ClassNode node = new ClassNode();
            new ClassReader(Files.readAllBytes(file.toPath())).accept(node, 0);
            return node;
        } catch (RuntimeException e) {
            throw new IOException("Not a readable class file: " + e.getMessage(), e);
        }
    }

    private static MethodNode findMethod(ClassNode node, String name, String descriptor)
            throws IOException {
        for (MethodNode method : node.methods) {
            if (method.name.equals(name) && method.desc.equals(descriptor)) {
                return method;
            }
        }
        throw new IOException("Method not found: " + name + descriptor);
    }

    private static String unsupportedReason(MethodNode method) {
        try {
            JasmMethodWriter.write(method);
            return null;
        } catch (JasmUnsupportedException e) {
            return e.getMessage();
        }
    }

    /**
     * ASM has to know whether a call target is an interface to emit the right
     * constant-pool entry. The original body is the only reliable source for
     * calls that were already present, so hand those flags to the parser.
     */
    private static Map<String, Boolean> interfaceHints(MethodNode method) {
        Map<String, Boolean> hints = new HashMap<>();
        for (AbstractInsnNode insn : method.instructions) {
            if (insn instanceof MethodInsnNode) {
                MethodInsnNode call = (MethodInsnNode) insn;
                hints.put(call.getOpcode() + " " + call.owner + "." + call.name + call.desc,
                        call.itf);
            }
        }
        return hints;
    }

}
