package io.github.abdurazaaqmohammed.re.jasm;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.File;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.util.List;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import io.github.abdu.re.jasm.ClassAccessEditor;
import io.github.abdu.re.jasm.JasmMethodWriter;

/**
 * End-to-end tests for the class/field/method access-flag editor: build a
 * class with ASM, rewrite one flag set, and check the file both structurally
 * and through a class loader.
 */
public class ClassAccessEditorTest {

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    private File classFile;

    @Before
    public void setUp() throws Exception {
        classFile = new File(temp.getRoot(), "com/example/Access.class");
        assertTrue(classFile.getParentFile().mkdirs());
        Files.write(classFile.toPath(), buildFixture());
    }

    @Test
    public void listShowsClassFieldAndMethodRows() throws Exception {
        List<ClassAccessEditor.Entry> entries = ClassAccessEditor.list(classFile);
        // class header + count field + <init> + answer
        assertEquals(4, entries.size());

        ClassAccessEditor.Entry header = entries.get(0);
        assertEquals(ClassAccessEditor.Target.CLASS, header.target);
        assertEquals("com/example/Access", header.name);
        assertTrue(header.display.startsWith("class public "));
        assertTrue(header.display.contains("com.example.Access"));

        ClassAccessEditor.Entry field = entries.get(1);
        assertEquals(ClassAccessEditor.Target.FIELD, field.target);
        assertEquals("count", field.name);
        assertEquals("I", field.descriptor);
        assertTrue(field.display.contains("public int count"));

        ClassAccessEditor.Entry method = null;
        for (ClassAccessEditor.Entry entry : entries) {
            if ("answer".equals(entry.name)) method = entry;
        }
        assertNotNull(method);
        assertEquals(ClassAccessEditor.Target.METHOD, method.target);
        assertEquals("()I", method.descriptor);
        assertTrue(method.display.contains("private"));
        assertTrue(method.display.contains("answer()"));
    }

    @Test
    public void abstractAndNativeMethodsAreReadOnly() throws Exception {
        File fixture = new File(temp.getRoot(), "com/example/Nativey.class");
        Files.write(fixture.toPath(), buildNativeFixture());
        List<ClassAccessEditor.Entry> entries = ClassAccessEditor.list(fixture);
        ClassAccessEditor.Entry nativeEntry = null;
        for (ClassAccessEditor.Entry entry : entries) {
            if ("ping".equals(entry.name)) nativeEntry = entry;
        }
        assertNotNull(nativeEntry);
        assertFalse(nativeEntry.editable);
        try {
            ClassAccessEditor.save(fixture, ClassAccessEditor.Target.METHOD,
                    "ping", "()V", Opcodes.ACC_PUBLIC);
            fail("native method flags must be rejected");
        } catch (Exception expected) {
            assertTrue(expected.getMessage().contains("Abstract and native"));
        }
    }

    @Test
    public void classFinalFlagIsWrittenAndCodeStaysIdentical() throws Exception {
        ClassNode originalNode = read(classFile);
        String beforeText = JasmMethodWriter.write(findMethod(originalNode, "answer"));
        List<ClassAccessEditor.Entry> entries = ClassAccessEditor.list(classFile);
        int original = entries.get(0).access;

        ClassAccessEditor.save(classFile, ClassAccessEditor.Target.CLASS,
                "com/example/Access", null, original | Opcodes.ACC_FINAL);

        ClassNode after = read(classFile);
        assertTrue((after.access & Opcodes.ACC_FINAL) != 0);
        MethodNode method = findMethod(after, "answer");
        assertEquals(1, method.maxStack);
        assertEquals(1, method.maxLocals);
        assertArrayEquals(new int[]{Opcodes.BIPUSH, Opcodes.IRETURN}, opcodes(method));
        assertEquals(beforeText, JasmMethodWriter.write(method));
    }

    @Test
    public void methodVisibilityChangeStillRuns() throws Exception {
        ClassAccessEditor.save(classFile, ClassAccessEditor.Target.METHOD,
                "answer", "()I", Opcodes.ACC_PROTECTED);

        ClassNode after = read(classFile);
        int access = findMethod(after, "answer").access;
        assertEquals(Opcodes.ACC_PROTECTED, access & (Opcodes.ACC_PUBLIC
                | Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED));

        Object instance = instantiate();
        Method answer = instance.getClass().getDeclaredMethod("answer");
        answer.setAccessible(true);
        assertEquals(42, answer.invoke(instance));
    }

    @Test
    public void fieldTransientFlagIsWritten() throws Exception {
        ClassAccessEditor.save(classFile, ClassAccessEditor.Target.FIELD,
                "count", "I", Opcodes.ACC_PUBLIC | Opcodes.ACC_TRANSIENT);

        ClassNode after = read(classFile);
        int access = after.fields.get(0).access;
        assertTrue((access & Opcodes.ACC_TRANSIENT) != 0);
        assertFalse((access & Opcodes.ACC_VOLATILE) != 0);
    }

    @Test
    public void twoVisibilityFlagsAreRejected() throws Exception {
        try {
            ClassAccessEditor.save(classFile, ClassAccessEditor.Target.METHOD,
                    "answer", "()I", Opcodes.ACC_PUBLIC | Opcodes.ACC_PRIVATE);
            fail("two visibility flags must be rejected");
        } catch (Exception expected) {
            assertTrue(expected.getMessage().contains("at most one"));
        }
        assertEquals(Opcodes.ACC_PRIVATE, findMethod(read(classFile), "answer").access
                & (Opcodes.ACC_PUBLIC | Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED));
    }

    @Test
    public void staticAndCodeSemanticFlagsArePreserved() throws Exception {
        ClassAccessEditor.save(classFile, ClassAccessEditor.Target.METHOD,
                "answer", "()I", Opcodes.ACC_STATIC | Opcodes.ACC_PUBLIC);
        int methodAccess = findMethod(read(classFile), "answer").access;
        assertFalse((methodAccess & Opcodes.ACC_STATIC) != 0);
        assertFalse((methodAccess & Opcodes.ACC_PRIVATE) != 0);

        ClassAccessEditor.save(classFile, ClassAccessEditor.Target.FIELD,
                "count", "I", Opcodes.ACC_STATIC | Opcodes.ACC_PUBLIC);
        int fieldAccess = read(classFile).fields.get(0).access;
        assertFalse((fieldAccess & Opcodes.ACC_STATIC) != 0);
        assertTrue((fieldAccess & Opcodes.ACC_PUBLIC) != 0);
    }

    @Test
    public void backupIsCreatedOnceAndKeepsOriginalBytes() throws Exception {
        byte[] original = Files.readAllBytes(classFile.toPath());
        File backup = new File(classFile.getPath() + ".bak");
        assertFalse(backup.exists());

        ClassAccessEditor.save(classFile, ClassAccessEditor.Target.FIELD,
                "count", "I", Opcodes.ACC_PUBLIC | Opcodes.ACC_VOLATILE);
        assertTrue(backup.isFile());
        assertArrayEquals(original, Files.readAllBytes(backup.toPath()));

        ClassAccessEditor.save(classFile, ClassAccessEditor.Target.FIELD,
                "count", "I", Opcodes.ACC_PUBLIC);
        assertArrayEquals(original, Files.readAllBytes(backup.toPath()));
        assertFalse((read(classFile).fields.get(0).access & Opcodes.ACC_VOLATILE) != 0);
    }

    private Object instantiate() throws Exception {
        URLClassLoader loader = new URLClassLoader(new URL[]{temp.getRoot().toURI().toURL()},
                getClass().getClassLoader());
        Class<?> type = Class.forName("com.example.Access", true, loader);
        return type.getDeclaredConstructor().newInstance();
    }

    private static ClassNode read(File file) throws Exception {
        ClassNode node = new ClassNode();
        new ClassReader(Files.readAllBytes(file.toPath())).accept(node, 0);
        return node;
    }

    private static MethodNode findMethod(ClassNode node, String name) {
        for (MethodNode method : node.methods) {
            if (method.name.equals(name)) return method;
        }
        return null;
    }

    private static int[] opcodes(MethodNode method) {
        int[] out = new int[method.instructions.size()];
        for (int i = 0; i < out.length; i++) out[i] = method.instructions.get(i).getOpcode();
        return out;
    }

    private static byte[] buildFixture() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, "com/example/Access",
                null, "java/lang/Object", null);
        writer.visitField(Opcodes.ACC_PUBLIC, "count", "I", null, null).visitEnd();
        MethodVisitor init = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V",
                null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>",
                "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(1, 1);
        init.visitEnd();
        MethodVisitor answer = writer.visitMethod(Opcodes.ACC_PRIVATE, "answer", "()I",
                null, null);
        answer.visitCode();
        answer.visitIntInsn(Opcodes.BIPUSH, 42);
        answer.visitInsn(Opcodes.IRETURN);
        answer.visitMaxs(1, 1);
        answer.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] buildNativeFixture() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, "com/example/Nativey",
                null, "java/lang/Object", null);
        writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_NATIVE, "ping", "()V",
                null, null).visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
