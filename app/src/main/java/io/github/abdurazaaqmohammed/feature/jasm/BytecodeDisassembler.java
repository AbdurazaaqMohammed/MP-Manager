package io.github.abdurazaaqmohammed.feature.jasm;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.util.Textifier;
import org.objectweb.asm.util.TraceClassVisitor;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;

/** Read-only disassembly with a budget on ASM's model, before final printing. */
public final class BytecodeDisassembler {
    public static final long MAX_FILE_BYTES = ClassFileParser.MAX_FILE_BYTES;
    public static final int DEFAULT_MAX_CHARS = 256 * 1024;

    private BytecodeDisassembler() {}

    public static String disassemble(File file) throws IOException {
        return disassemble(file, DEFAULT_MAX_CHARS);
    }

    public static String disassemble(File file, int maxChars) throws IOException {
        if (file == null || !file.isFile()) throw new IOException("Not a file: " + file);
        if (file.length() > MAX_FILE_BYTES) throw new IOException("File is larger than " + MAX_FILE_BYTES + " bytes");
        return disassemble(Files.readAllBytes(file.toPath()), maxChars);
    }

    public static String disassemble(byte[] data, int maxChars) throws IOException {
        if (data == null) throw new IOException("No data");
        if (data.length > MAX_FILE_BYTES) throw new IOException("File is larger than " + MAX_FILE_BYTES + " bytes");
        if (maxChars <= 0) throw new IllegalArgumentException("maxChars must be positive");
        int limit = Math.min(maxChars, DEFAULT_MAX_CHARS);
        ModelBudget budget = new ModelBudget(limit);
        BoundedTextifier printer = new BoundedTextifier(budget, 0);
        boolean truncated = false;
        try {
            new ClassReader(data).accept(new TraceClassVisitor(null, printer, null), ClassReader.SKIP_FRAMES);
        } catch (ModelLimit reached) {
            // Stop visitation itself: a capped Writer at visitEnd is too late.
            truncated = true;
        } catch (RuntimeException e) {
            throw new IOException("Cannot read class file: " + e.getMessage(), e);
        }
        CappedWriter writer = new CappedWriter(limit);
        printer.print(new PrintWriter(writer));
        return writer.toString() + (truncated || writer.truncated
                ? "\n// … listing truncated at " + limit + " characters (model budget reached).\n" : "");
    }

    private static final class ModelLimit extends RuntimeException {
        ModelLimit() { super(null, null, false, false); }
    }

    /** Shared across every nested Textifier; counts text and empty model nodes. */
    private static final class ModelBudget {
        long remaining;
        ModelBudget(int limit) { remaining = limit; }
        void take(long size) {
            remaining -= Math.max(1, size);
            if (remaining < 0) throw new ModelLimit();
        }
    }

    /**
     * Every event is checked as it appends to the tree. Large individual events
     * are checked before Textifier expands them (notably repeated bootstrap
     * strings, switches and annotation arrays). No whole-class text tree is
     * allowed to grow beyond the requested budget plus one bounded event.
     */
    private static final class BoundedTextifier extends Textifier {
        private final ModelBudget budget;
        private final int depth;
        private int counted;

        BoundedTextifier(ModelBudget budget, int depth) {
            super(Opcodes.ASM9);
            this.budget = budget;
            this.depth = depth;
        }

        private void check() {
            while (counted < text.size()) {
                Object entry = text.get(counted++);
                budget.take(entry instanceof String ? ((String) entry).length() : 1);
            }
        }

        // Textifier may expand strings to six characters per UTF-16 unit.
        private void preflight(Object value) {
            if (estimatedSize(value) > Math.max(1024, budget.remaining)) throw new ModelLimit();
        }

        private long estimatedSize(Object value) {
            if (value == null) return 0;
            if (value instanceof org.objectweb.asm.ConstantDynamic) throw new ModelLimit();
            if (value instanceof String) return 6L * ((String) value).length();
            if (value instanceof org.objectweb.asm.Type) return 6L * ((org.objectweb.asm.Type) value).getDescriptor().length();
            if (value instanceof org.objectweb.asm.Handle) {
                org.objectweb.asm.Handle handle = (org.objectweb.asm.Handle) value;
                return 128L + estimatedSize(handle.getOwner()) + estimatedSize(handle.getName()) + estimatedSize(handle.getDesc());
            }
            if (value instanceof Object[]) {
                long size = 0;
                for (Object element : (Object[]) value) {
                    size += 32 + estimatedSize(element);
                    if (size > Math.max(1024, budget.remaining)) throw new ModelLimit();
                }
                return size;
            }
            if (value.getClass().isArray()) return 32L * java.lang.reflect.Array.getLength(value);
            return 64;
        }

        @Override protected Textifier createTextifier() {
            check();
            budget.take(1);
            if (depth >= 32) throw new ModelLimit();
            return new BoundedTextifier(budget, depth + 1);
        }

        @Override protected void appendDescriptor(int type, String value) {
            preflight(value);
            if (value != null && (type == FIELD_SIGNATURE || type == METHOD_SIGNATURE || type == CLASS_SIGNATURE)) {
                int nesting = 0;
                if (value.length() > 2048) throw new ModelLimit();
                for (int i = 0; i < value.length(); i++) {
                    char c = value.charAt(i);
                    if (c == '<' && ++nesting > 32) throw new ModelLimit();
                    if (c == '>') nesting--;
                }
            }
            if (value != null && stringBuilder.length() + 6L * value.length()
                    > Math.max(1024, budget.remaining)) throw new ModelLimit();
            super.appendDescriptor(type, value);
        }

        @Override public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
            preflight(interfaces);
            super.visit(version, access, name, signature, superName, interfaces); check();
        }
        @Override public void visitSource(String file, String debug) {
            preflight(file); preflight(debug); super.visitSource(file, debug); check();
        }
        @Override public org.objectweb.asm.util.Printer visitModule(String name, int access, String version) {
            preflight(name); preflight(version); org.objectweb.asm.util.Printer p = super.visitModule(name, access, version); check(); return p;
        }
        @Override public void visitNestHost(String host) { super.visitNestHost(host); check(); }
        @Override public void visitOuterClass(String owner, String name, String desc) { super.visitOuterClass(owner, name, desc); check(); }
        @Override public Textifier visitClassAnnotation(String desc, boolean visible) { Textifier p = super.visitClassAnnotation(desc, visible); check(); return p; }
        @Override public org.objectweb.asm.util.Printer visitClassTypeAnnotation(int ref, org.objectweb.asm.TypePath path, String desc, boolean visible) { org.objectweb.asm.util.Printer p = super.visitClassTypeAnnotation(ref, path, desc, visible); check(); return p; }
        @Override public void visitClassAttribute(org.objectweb.asm.Attribute attr) { super.visitClassAttribute(attr); check(); }
        @Override public void visitNestMember(String member) { super.visitNestMember(member); check(); }
        @Override public void visitPermittedSubclass(String subclass) { super.visitPermittedSubclass(subclass); check(); }
        @Override public void visitInnerClass(String name, String outer, String inner, int access) { preflight(inner); super.visitInnerClass(name, outer, inner, access); check(); }
        @Override public org.objectweb.asm.util.Printer visitRecordComponent(String name, String desc, String signature) { org.objectweb.asm.util.Printer p = super.visitRecordComponent(name, desc, signature); check(); return p; }
        @Override public Textifier visitField(int access, String name, String desc, String signature, Object value) { preflight(value); Textifier p = super.visitField(access, name, desc, signature, value); check(); return p; }
        @Override public Textifier visitMethod(int access, String name, String desc, String signature, String[] exceptions) { preflight(exceptions); Textifier p = super.visitMethod(access, name, desc, signature, exceptions); check(); return p; }
        @Override public void visitClassEnd() { super.visitClassEnd(); check(); }
        @Override public void visitMainClass(String name) { super.visitMainClass(name); check(); }
        @Override public void visitPackage(String name) { super.visitPackage(name); check(); }
        @Override public void visitRequire(String module, int access, String version) { preflight(version); super.visitRequire(module, access, version); check(); }
        @Override public void visitExport(String name, int access, String... modules) { preflight(modules); super.visitExport(name, access, modules); check(); }
        @Override public void visitOpen(String name, int access, String... modules) { preflight(modules); super.visitOpen(name, access, modules); check(); }
        @Override public void visitUse(String service) { super.visitUse(service); check(); }
        @Override public void visitProvide(String service, String... providers) { preflight(providers); super.visitProvide(service, providers); check(); }
        @Override public void visitModuleEnd() { super.visitModuleEnd(); check(); }
        @Override public void visit(String name, Object value) { preflight(value); super.visit(name, value); check(); }
        @Override public void visitEnum(String name, String desc, String value) { preflight(name); preflight(value); super.visitEnum(name, desc, value); check(); }
        @Override public Textifier visitAnnotation(String name, String desc) { Textifier p = super.visitAnnotation(name, desc); check(); return p; }
        @Override public Textifier visitArray(String name) { preflight(name); Textifier p = super.visitArray(name); check(); return p; }
        @Override public void visitAnnotationEnd() { super.visitAnnotationEnd(); check(); }
        @Override public Textifier visitRecordComponentAnnotation(String desc, boolean visible) { Textifier p = super.visitRecordComponentAnnotation(desc, visible); check(); return p; }
        @Override public org.objectweb.asm.util.Printer visitRecordComponentTypeAnnotation(int ref, org.objectweb.asm.TypePath path, String desc, boolean visible) { org.objectweb.asm.util.Printer p = super.visitRecordComponentTypeAnnotation(ref, path, desc, visible); check(); return p; }
        @Override public void visitRecordComponentAttribute(org.objectweb.asm.Attribute attr) { super.visitRecordComponentAttribute(attr); check(); }
        @Override public void visitRecordComponentEnd() { super.visitRecordComponentEnd(); check(); }
        @Override public Textifier visitFieldAnnotation(String desc, boolean visible) { Textifier p = super.visitFieldAnnotation(desc, visible); check(); return p; }
        @Override public org.objectweb.asm.util.Printer visitFieldTypeAnnotation(int ref, org.objectweb.asm.TypePath path, String desc, boolean visible) { org.objectweb.asm.util.Printer p = super.visitFieldTypeAnnotation(ref, path, desc, visible); check(); return p; }
        @Override public void visitFieldAttribute(org.objectweb.asm.Attribute attr) { super.visitFieldAttribute(attr); check(); }
        @Override public void visitFieldEnd() { super.visitFieldEnd(); check(); }
        @Override public void visitParameter(String name, int access) { preflight(name); super.visitParameter(name, access); check(); }
        @Override public Textifier visitAnnotationDefault() { Textifier p = super.visitAnnotationDefault(); check(); return p; }
        @Override public Textifier visitMethodAnnotation(String desc, boolean visible) { Textifier p = super.visitMethodAnnotation(desc, visible); check(); return p; }
        @Override public org.objectweb.asm.util.Printer visitMethodTypeAnnotation(int ref, org.objectweb.asm.TypePath path, String desc, boolean visible) { org.objectweb.asm.util.Printer p = super.visitMethodTypeAnnotation(ref, path, desc, visible); check(); return p; }
        @Override public Textifier visitAnnotableParameterCount(int count, boolean visible) { Textifier p = super.visitAnnotableParameterCount(count, visible); check(); return p; }
        @Override public Textifier visitParameterAnnotation(int parameter, String desc, boolean visible) { Textifier p = super.visitParameterAnnotation(parameter, desc, visible); check(); return p; }
        @Override public void visitMethodAttribute(org.objectweb.asm.Attribute attr) { super.visitMethodAttribute(attr); check(); }
        @Override public void visitCode() { super.visitCode(); check(); }
        @Override public void visitInsn(int opcode) { super.visitInsn(opcode); check(); }
        @Override public void visitIntInsn(int opcode, int operand) { super.visitIntInsn(opcode, operand); check(); }
        @Override public void visitVarInsn(int opcode, int index) { super.visitVarInsn(opcode, index); check(); }
        @Override public void visitTypeInsn(int opcode, String type) { super.visitTypeInsn(opcode, type); check(); }
        @Override public void visitFieldInsn(int opcode, String owner, String name, String desc) { super.visitFieldInsn(opcode, owner, name, desc); check(); }
        @Override public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean itf) { super.visitMethodInsn(opcode, owner, name, desc, itf); check(); }
        @Override public void visitInvokeDynamicInsn(String name, String desc, org.objectweb.asm.Handle handle, Object... args) {
            preflight(args);
            preflight(handle);
            super.visitInvokeDynamicInsn(name, desc, handle, args); check();
        }
        @Override public void visitJumpInsn(int opcode, org.objectweb.asm.Label label) { super.visitJumpInsn(opcode, label); check(); }
        @Override public void visitLabel(org.objectweb.asm.Label label) { super.visitLabel(label); check(); }
        @Override public void visitLdcInsn(Object value) { preflight(value); super.visitLdcInsn(value); check(); }
        @Override public void visitIincInsn(int index, int increment) { super.visitIincInsn(index, increment); check(); }
        @Override public void visitTableSwitchInsn(int min, int max, org.objectweb.asm.Label dflt, org.objectweb.asm.Label... labels) { preflight(labels); super.visitTableSwitchInsn(min, max, dflt, labels); check(); }
        @Override public void visitLookupSwitchInsn(org.objectweb.asm.Label dflt, int[] keys, org.objectweb.asm.Label[] labels) { preflight(labels); super.visitLookupSwitchInsn(dflt, keys, labels); check(); }
        @Override public void visitMultiANewArrayInsn(String desc, int dimensions) { super.visitMultiANewArrayInsn(desc, dimensions); check(); }
        @Override public org.objectweb.asm.util.Printer visitInsnAnnotation(int ref, org.objectweb.asm.TypePath path, String desc, boolean visible) { org.objectweb.asm.util.Printer p = super.visitInsnAnnotation(ref, path, desc, visible); check(); return p; }
        @Override public void visitTryCatchBlock(org.objectweb.asm.Label start, org.objectweb.asm.Label end, org.objectweb.asm.Label handler, String type) { super.visitTryCatchBlock(start, end, handler, type); check(); }
        @Override public org.objectweb.asm.util.Printer visitTryCatchAnnotation(int ref, org.objectweb.asm.TypePath path, String desc, boolean visible) { org.objectweb.asm.util.Printer p = super.visitTryCatchAnnotation(ref, path, desc, visible); check(); return p; }
        @Override public void visitLocalVariable(String name, String desc, String signature, org.objectweb.asm.Label start, org.objectweb.asm.Label end, int index) { preflight(name); super.visitLocalVariable(name, desc, signature, start, end, index); check(); }
        @Override public org.objectweb.asm.util.Printer visitLocalVariableAnnotation(int ref, org.objectweb.asm.TypePath path, org.objectweb.asm.Label[] start, org.objectweb.asm.Label[] end, int[] index, String desc, boolean visible) { preflight(start); org.objectweb.asm.util.Printer p = super.visitLocalVariableAnnotation(ref, path, start, end, index, desc, visible); check(); return p; }
        @Override public void visitLineNumber(int line, org.objectweb.asm.Label start) { super.visitLineNumber(line, start); check(); }
        @Override public void visitMaxs(int stack, int locals) { super.visitMaxs(stack, locals); check(); }
        @Override public void visitMethodEnd() { super.visitMethodEnd(); check(); }
        @Override public Textifier visitAnnotation(String desc, boolean visible) { Textifier p = super.visitAnnotation(desc, visible); check(); return p; }
        @Override public Textifier visitTypeAnnotation(int ref, org.objectweb.asm.TypePath path, String desc, boolean visible) { Textifier p = super.visitTypeAnnotation(ref, path, desc, visible); check(); return p; }
        @Override public void visitAttribute(org.objectweb.asm.Attribute attr) { preflight(attr.type); super.visitAttribute(attr); check(); }
    }

    /** Last-stage cap also bounds a partially appended event at budget expiry. */
    private static final class CappedWriter extends StringWriter {
        private final int limit;
        private boolean truncated;
        CappedWriter(int limit) { this.limit = limit; }
        @Override public void write(String text, int off, int len) {
            int count = Math.min(len, limit - getBuffer().length());
            super.write(text, off, count);
            truncated |= count < len;
        }
        @Override public void write(char[] text, int off, int len) {
            int count = Math.min(len, limit - getBuffer().length());
            super.write(text, off, count);
            truncated |= count < len;
        }
        @Override public void write(int value) {
            if (getBuffer().length() < limit) super.write(value); else truncated = true;
        }
    }
}
