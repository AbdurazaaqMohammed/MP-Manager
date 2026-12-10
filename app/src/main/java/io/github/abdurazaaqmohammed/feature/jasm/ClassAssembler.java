package io.github.abdurazaaqmohammed.feature.jasm;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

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
 * <p>Everything outside the edited method is preserved byte-for-byte in
 * meaning: the class goes through ASM's tree API, one {@link MethodNode} gets a
 * new instruction list, and the rest is re-emitted untouched. Frames and max
 * values are recomputed because instruction offsets move; as a consequence,
 * debug line tables and local-variable tables for the edited method are
 * dropped (they describe the old offsets).</p>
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

        ClassNode node = readClass(file);
        MethodNode method = findMethod(node, name, descriptor);
        if ((method.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) != 0) {
            throw new IOException("Method has no body: " + name + descriptor);
        }

        JasmMethodParser.Parsed parsed = JasmMethodParser.parse(
                text, name, descriptor, interfaceHints(method));
        int expectedInstructions = countInstructions(parsed.instructions);

        method.instructions.clear();
        method.instructions.add(parsed.instructions);
        method.tryCatchBlocks = new ArrayList<>(parsed.tryCatchBlocks);
        method.maxLocals = parsed.maxLocals;
        method.maxStack = parsed.maxStack;
        // These describe offsets that no longer exist after assembly.
        method.localVariables = null;
        method.visibleLocalVariableAnnotations = null;
        method.invisibleLocalVariableAnnotations = null;

        ClassWriter writer = new FrameClassWriter();
        node.accept(writer);
        byte[] bytes = writer.toByteArray();
        verifyRoundTrip(bytes, name, descriptor, expectedInstructions);
        writeAtomically(file, bytes);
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

    private static void writeAtomically(File file, byte[] bytes) throws IOException {
        Path target = file.toPath();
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

    private static ClassNode readClass(File file) throws IOException {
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

    /**
     * Frame computation resolves common superclasses reflectively. Target
     * classes are usually not on this process's classpath, so anything
     * unresolvable merges to {@code java/lang/Object}, which the verifier
     * accepts; precise array merges are the one place this can be stricter
     * than the original code.
     */
    private static final class FrameClassWriter extends ClassWriter {
        FrameClassWriter() {
            super(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        }

        @Override
        protected String getCommonSuperClass(String type1, String type2) {
            try {
                ClassLoader loader = Thread.currentThread().getContextClassLoader();
                Class<?> a = Class.forName(type1.replace('/', '.'), false, loader);
                Class<?> b = Class.forName(type2.replace('/', '.'), false, loader);
                if (a.isAssignableFrom(b)) return type1;
                if (b.isAssignableFrom(a)) return type2;
                if (a.isInterface() || b.isInterface()) return "java/lang/Object";
                Class<?> cursor = a;
                while (cursor != null && !cursor.isAssignableFrom(b)) {
                    cursor = cursor.getSuperclass();
                }
                return cursor == null ? "java/lang/Object"
                        : cursor.getName().replace('.', '/');
            } catch (Throwable t) {
                return "java/lang/Object";
            }
        }
    }
}
