package io.github.abdurazaaqmohammed.feature.jasm;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * Edits the access flags of a class header, one field or one method without
 * touching any other structure.
 *
 * <p>Only flags that do not change the meaning of existing code can be edited:
 * visibility, {@code final}, {@code synthetic} for the class; visibility,
 * {@code volatile}, {@code transient}, {@code synthetic} for fields; visibility,
 * {@code final}, {@code synchronized}, {@code bridge}, {@code varargs},
 * {@code strictfp}, {@code synthetic} for methods. {@code static},
 * {@code abstract} and {@code native} are preserved as-is because they change
 * register or code-presence semantics that this editor does not verify.</p>
 *
 * <p>All other members and every code attribute are copied through the
 * reader-backed {@link ClassWriter}, so unrelated methods keep their original
 * byte-level form. Saves are atomic and keep the once-only {@code .bak}.</p>
 */
public final class ClassAccessEditor {

    /** Which row of the class file the flags belong to. */
    public enum Target { CLASS, FIELD, METHOD }

    /** One selectable row with its current flags and rendered summary. */
    public static final class Entry {
        public final Target target;
        public final String name;
        public final String descriptor;
        public final int access;
        public final String display;
        public final boolean editable;
        public final String reason;

        Entry(Target target, String name, String descriptor, int access,
              String display, boolean editable, String reason) {
            this.target = target;
            this.name = name;
            this.descriptor = descriptor;
            this.access = access;
            this.display = display;
            this.editable = editable;
            this.reason = reason;
        }
    }

    private static final int VISIBILITY =
            Opcodes.ACC_PUBLIC | Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED;

    private static final int CLASS_MASK =
            Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL | Opcodes.ACC_SYNTHETIC;

    private static final int FIELD_MASK = VISIBILITY
            | Opcodes.ACC_VOLATILE | Opcodes.ACC_TRANSIENT | Opcodes.ACC_SYNTHETIC;

    private static final int METHOD_MASK = VISIBILITY
            | Opcodes.ACC_FINAL | Opcodes.ACC_SYNCHRONIZED | Opcodes.ACC_BRIDGE
            | Opcodes.ACC_VARARGS | Opcodes.ACC_STRICT | Opcodes.ACC_SYNTHETIC;

    private ClassAccessEditor() {
    }

    /** Lists the class header, then every field and method in declaration order. */
    public static List<Entry> list(File file) throws IOException {
        ClassNode node = ClassAssembler.readClass(file);
        List<Entry> out = new ArrayList<>(1 + node.fields.size() + node.methods.size());
        String className = node.name == null ? "?" : node.name.replace('/', '.');
        out.add(new Entry(Target.CLASS, node.name, null, node.access,
                "class " + ClassFileInfo.describeAccess(node.access, ClassFileInfo.AccessTarget.CLASS)
                        + " " + className,
                true, null));
        for (FieldNode field : node.fields) {
            out.add(new Entry(Target.FIELD, field.name, field.desc, field.access,
                    prefix(field.access, ClassFileInfo.AccessTarget.FIELD)
                            + ClassFileInfo.typeName(field.desc) + " " + field.name,
                    true, null));
        }
        for (MethodNode method : node.methods) {
            boolean hasCode = (method.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) == 0;
            out.add(new Entry(Target.METHOD, method.name, method.desc, method.access,
                    prefix(method.access, ClassFileInfo.AccessTarget.METHOD)
                            + ClassFileInfo.methodName(method.name)
                            + ClassFileInfo.methodParameters(method.desc)
                            + " : " + ClassFileInfo.returnType(method.desc),
                    hasCode, hasCode ? null : "abstract or native method keeps its flags"));
        }
        return out;
    }

    /** Flags this target may toggle; all other bits are preserved unchanged. */
    public static int editableMask(Target target) {
        switch (target) {
            case CLASS:
                return CLASS_MASK;
            case FIELD:
                return FIELD_MASK;
            default:
                return METHOD_MASK;
        }
    }

    /**
     * Merges the requested flags into the original, restricted to the target's
     * editable mask, and rejects more than one visibility flag.
     */
    public static int merge(Target target, int original, int requested) throws IOException {
        int mask = editableMask(target);
        int merged = (original & ~mask) | (requested & mask);
        if (Integer.bitCount(merged & VISIBILITY) > 1) {
            throw new IOException(
                    "Choose at most one of public, private or protected.");
        }
        // JVMS-invalid combinations the loader rejects: a final class may
        // not be an interface, abstract, annotation or module, and a field
        // may not be both final and volatile.
        if (target == Target.CLASS && (merged & Opcodes.ACC_FINAL) != 0
                && (merged & (Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT
                        | Opcodes.ACC_ANNOTATION | Opcodes.ACC_MODULE)) != 0) {
            throw new IOException(
                    "A final class cannot be an interface, abstract, annotation or module.");
        }
        if (target == Target.FIELD && (merged & Opcodes.ACC_FINAL) != 0
                && (merged & Opcodes.ACC_VOLATILE) != 0) {
            throw new IOException("A field cannot be both final and volatile.");
        }
        return merged;
    }

    /** Saves the merged flags back into {@code file} atomically. */
    public static void save(File file, Target target, String name, String descriptor,
                            int requested) throws IOException {
        if (file == null || !file.isFile()) {
            throw new IOException("Not a file: " + file);
        }
        if (file.length() > ClassAssembler.MAX_FILE_BYTES) {
            throw new IOException("File is larger than " + ClassAssembler.MAX_FILE_BYTES + " bytes");
        }

        ClassReader reader = new ClassReader(Files.readAllBytes(file.toPath()));
        ClassNode node = new ClassNode();
        reader.accept(node, 0);
        int current = existingAccess(node, target, name, descriptor);
        if (target == Target.METHOD) {
            MethodNode method = findMethod(node, name, descriptor);
            if ((method.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) != 0) {
                throw new IOException("Abstract and native methods keep their flags.");
            }
        }
        int merged = merge(target, current, requested);

        ClassWriter writer = new ClassWriter(reader, 0);
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public void visit(int version, int access, String internalName, String signature,
                              String superName, String[] interfaces) {
                if (target == Target.CLASS) access = merged;
                super.visit(version, access, internalName, signature, superName, interfaces);
            }

            @Override
            public FieldVisitor visitField(int access, String fieldName, String fieldDesc,
                                           String signature, Object value) {
                if (target == Target.FIELD && fieldName.equals(name)
                        && fieldDesc.equals(descriptor)) {
                    access = merged;
                }
                return super.visitField(access, fieldName, fieldDesc, signature, value);
            }

            @Override
            public MethodVisitor visitMethod(int access, String methodName, String methodDesc,
                                             String signature, String[] exceptions) {
                if (target == Target.METHOD && methodName.equals(name)
                        && methodDesc.equals(descriptor)) {
                    access = merged;
                }
                return super.visitMethod(access, methodName, methodDesc, signature, exceptions);
            }
        }, 0);

        byte[] bytes = writer.toByteArray();
        verify(bytes, target, name, descriptor, merged);
        ClassAssembler.writeAtomically(file, bytes);
    }

    private static int existingAccess(ClassNode node, Target target, String name,
                                      String descriptor) throws IOException {
        switch (target) {
            case CLASS:
                return node.access;
            case FIELD:
                for (FieldNode field : node.fields) {
                    if (field.name.equals(name) && field.desc.equals(descriptor)) return field.access;
                }
                throw new IOException("Field not found: " + name + " " + descriptor);
            default:
                return findMethod(node, name, descriptor).access;
        }
    }

    private static MethodNode findMethod(ClassNode node, String name, String descriptor)
            throws IOException {
        for (MethodNode method : node.methods) {
            if (method.name.equals(name) && method.desc.equals(descriptor)) return method;
        }
        throw new IOException("Method not found: " + name + descriptor);
    }

    private static void verify(byte[] bytes, Target target, String name, String descriptor,
                               int expected) throws IOException {
        try {
            ClassNode check = new ClassNode();
            new ClassReader(bytes).accept(check, 0);
            int actual = existingAccess(check, target, name, descriptor);
            if (actual != expected) {
                throw new IOException("Assembled flags do not match (" + actual + " of "
                        + expected + "); file not written");
            }
        } catch (RuntimeException e) {
            throw new IOException("Assembled class failed to re-read: " + e.getMessage(), e);
        }
    }

    private static String prefix(int access, ClassFileInfo.AccessTarget target) {
        String words = ClassFileInfo.describeAccess(access, target);
        return words.isEmpty() ? "" : words + " ";
    }
}
