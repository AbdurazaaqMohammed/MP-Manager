package io.github.abdurazaaqmohammed.feature.jasm;

import org.junit.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * Host-side tests for the ASM-backed disassembler. Fixtures are generated
 * with ASM at test time, so no binary class file is checked in.
 */
public class BytecodeDisassemblerTest {

    private static byte[] fixtureClass() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL,
                "com/example/BytecodeFixture", null, "java/lang/Object", null);

        MethodVisitor ctor = writer.visitMethod(
                Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        ctor.visitCode();
        ctor.visitVarInsn(Opcodes.ALOAD, 0);
        ctor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object",
                "<init>", "()V", false);
        ctor.visitInsn(Opcodes.RETURN);
        ctor.visitMaxs(1, 1);
        ctor.visitEnd();

        MethodVisitor add = writer.visitMethod(
                Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                "add", "(II)I", null, null);
        add.visitCode();
        add.visitVarInsn(Opcodes.ILOAD, 0);
        add.visitVarInsn(Opcodes.ILOAD, 1);
        add.visitInsn(Opcodes.IADD);
        add.visitInsn(Opcodes.IRETURN);
        add.visitMaxs(2, 2);
        add.visitEnd();

        writer.visitEnd();
        return writer.toByteArray();
    }

    @Test
    public void listsClassHeaderAndMethodBodies() throws Exception {
        String listing = BytecodeDisassembler.disassemble(fixtureClass(),
                BytecodeDisassembler.DEFAULT_MAX_CHARS);

        assertTrue(listing, listing.contains("com/example/BytecodeFixture"));
        assertTrue(listing, listing.contains("java/lang/Object"));
        assertTrue(listing, listing.contains("add"));
        assertTrue(listing, listing.contains("(II)I"));
        assertTrue(listing, listing.contains("ILOAD"));
        assertTrue(listing, listing.contains("IADD"));
        assertTrue(listing, listing.contains("IRETURN"));
    }

    @Test
    public void capsOutputAndReportsTruncation() throws Exception {
        String listing = BytecodeDisassembler.disassemble(fixtureClass(), 64);

        assertTrue(listing.length() > 64);
        assertTrue(listing, listing.contains("listing truncated at 64 characters"));
        assertTrue(listing, listing.contains("the class file disassembles to more than"));
    }

    @Test
    public void readsFromFile() throws Exception {
        File file = File.createTempFile("bytecode-fixture", ".class");
        try {
            Files.write(file.toPath(), fixtureClass());
            String listing = BytecodeDisassembler.disassemble(file);
            assertTrue(listing, listing.contains("IADD"));
        } finally {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    @Test
    public void rejectsGarbageWithReadableMessage() {
        try {
            BytecodeDisassembler.disassemble(new byte[]{1, 2, 3, 4}, 1024);
            fail("expected IOException");
        } catch (IOException e) {
            assertTrue(String.valueOf(e.getMessage()),
                    e.getMessage().startsWith("Cannot read class file:"));
        }
    }

    @Test
    public void rejectsMissingFile() throws Exception {
        try {
            BytecodeDisassembler.disassemble(new File("does-not-exist.class"), 1024);
            fail("expected IOException");
        } catch (IOException e) {
            assertTrue(e.getMessage().startsWith("Not a file:"));
        }
    }

    @Test
    public void rejectsNonPositiveCap() throws Exception {
        try {
            BytecodeDisassembler.disassemble(fixtureClass(), 0);
            fail("expected IllegalArgumentException");
        } catch (IllegalArgumentException e) {
            assertEquals("maxChars must be positive", e.getMessage());
        }
    }

    @Test
    public void listingIsUtf8Safe() throws Exception {
        byte[] bytes = fixtureClass();
        String listing = BytecodeDisassembler.disassemble(bytes, 1024);
        // Round-trip the listing through UTF-8 to make sure the viewer text
        // never carries unpaired surrogates from ASM.
        byte[] roundTrip = listing.getBytes(StandardCharsets.UTF_8);
        assertEquals(listing, new String(roundTrip, StandardCharsets.UTF_8));
    }
}
