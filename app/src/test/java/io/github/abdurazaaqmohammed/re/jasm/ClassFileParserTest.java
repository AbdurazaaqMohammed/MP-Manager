package io.github.abdurazaaqmohammed.re.jasm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import io.github.abdu.re.jasm.ClassFileInfo;
import io.github.abdu.re.jasm.ClassFileParser;

/**
 * Parses real class files produced by the build's javac, so the test covers
 * the exact bytes the feature sees in a jar instead of a hand-crafted fake.
 */
public class ClassFileParserTest {

    private interface Marker {
    }

    private static final class Fixture implements Marker {
        private static final int VALUE = 7;
        private final String name;

        Fixture(String name) {
            this.name = name;
        }

        @Override
        public String toString() {
            return name + VALUE;
        }
    }

    private static byte[] readResource(String name) throws IOException {
        try (InputStream in = ClassFileParserTest.class.getResourceAsStream(name)) {
            assertNotNull("missing test resource " + name, in);
            ByteArrayOutputStream out = new ByteArrayOutputStream(4096);
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            return out.toByteArray();
        }
    }

    private static ClassFileInfo parseFixture() throws IOException {
        return ClassFileParser.parse(readResource("ClassFileParserTest$Fixture.class"));
    }

    @Test
    public void parsesClassHeaderFromRealJavacOutput() throws Exception {
        ClassFileInfo info = parseFixture();
        assertEquals(ClassFileParserTest.class.getName() + "$Fixture", info.className);
        assertEquals("java.lang.Object", info.superName);
        assertTrue("expected modern class version",
                info.majorVersion >= 52 && info.majorVersion <= 70);
        assertTrue(info.constantPoolCount > 1);
    }

    @Test
    public void listsImplementedInterfaces() throws Exception {
        ClassFileInfo info = parseFixture();
        assertEquals(1, info.interfaces.size());
        assertEquals(ClassFileParserTest.class.getName() + "$Marker", info.interfaces.get(0));
    }

    @Test
    public void listsFieldsWithDescriptors() throws Exception {
        ClassFileInfo info = parseFixture();
        ClassFileInfo.Member value = null;
        ClassFileInfo.Member name = null;
        for (ClassFileInfo.Member field : info.fields) {
            if ("VALUE".equals(field.name)) value = field;
            if ("name".equals(field.name)) name = field;
        }
        assertNotNull("missing VALUE field", value);
        assertEquals("I", value.descriptor);
        assertTrue("VALUE should be private static final",
                (value.accessFlags & 0x0002) != 0
                        && (value.accessFlags & 0x0008) != 0
                        && (value.accessFlags & 0x0010) != 0);
        assertTrue("static final int keeps ConstantValue", value.attributes.contains("ConstantValue"));
        assertNotNull("missing name field", name);
        assertEquals("Ljava/lang/String;", name.descriptor);
    }

    @Test
    public void listsMethodsWithDescriptors() throws Exception {
        ClassFileInfo info = parseFixture();
        ClassFileInfo.Member ctor = null;
        ClassFileInfo.Member toString = null;
        for (ClassFileInfo.Member method : info.methods) {
            if ("<init>".equals(method.name)) ctor = method;
            if ("toString".equals(method.name)) toString = method;
        }
        assertNotNull("missing constructor", ctor);
        assertNotNull("missing toString", toString);
        assertEquals("()Ljava/lang/String;", toString.descriptor);
        assertEquals(0x0001, toString.accessFlags & 0x0001);
        assertTrue("real method bodies carry Code", toString.attributes.contains("Code"));
    }

    @Test
    public void rendersReadableSummary() throws Exception {
        String text = parseFixture().toDisplayText();
        assertTrue(text.contains("Class: " + ClassFileParserTest.class.getName() + "$Fixture"));
        assertTrue(text.contains("Super: java.lang.Object"));
        assertTrue(text.contains("Fields (2):"));
        assertTrue(text.contains("int VALUE"));
        assertTrue(text.contains("java.lang.String name"));
        assertTrue(text.contains("toString() : java.lang.String"));
        assertTrue(text.contains("constructor(java.lang.String)"));
        assertTrue(text.contains("Java "));
    }

    @Test
    public void rejectsNonClassBytes() {
        byte[] notAClass = new byte[]{0, 0, 0, 0, 0, 0, 0, 52, 0, 1};
        try {
            ClassFileParser.parse(notAClass);
            fail("expected parse failure");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("magic"));
        }
    }

    @Test
    public void rejectsTruncatedClassFile() throws Exception {
        byte[] full = readResource("ClassFileParserTest$Fixture.class");
        byte[] cut = Arrays.copyOf(full, full.length / 2);
        try {
            ClassFileParser.parse(cut);
            fail("expected parse failure");
        } catch (IOException expected) {
            // Truncation surfaces as EOF, wrapped with a readable message.
            assertTrue(expected.getMessage().contains("Truncated"));
        }
    }

    @Test
    public void rejectsMissingFile() {
        try {
            ClassFileParser.parse(new java.io.File("does-not-exist-class-file.class"));
            fail("expected parse failure");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("Not a file"));
        }
    }

    // --- Synthetic coverage (§8.72): tag kinds the javac fixture may not emit.

    private static byte[] syntheticClass(byte[][] poolEntries, int poolCount,
                                         int thisClass, int superClass) throws IOException {
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        try (java.io.DataOutputStream out = new java.io.DataOutputStream(bytes)) {
            out.writeInt(0xCAFEBABE);
            out.writeShort(0);
            out.writeShort(52);
            out.writeShort(poolCount);
            for (byte[] entry : poolEntries) out.write(entry);
            out.writeShort(0x0021);
            out.writeShort(thisClass);
            out.writeShort(superClass);
            out.writeShort(0);
            out.writeShort(0);
            out.writeShort(0);
            out.writeShort(0);
        }
        return bytes.toByteArray();
    }

    private static byte[] utf8Entry(String value) throws IOException {
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        try (java.io.DataOutputStream out = new java.io.DataOutputStream(bytes)) {
            out.writeByte(1);
            out.writeUTF(value);
        }
        return bytes.toByteArray();
    }

    private static byte[] classEntry(int nameIndex) throws IOException {
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        try (java.io.DataOutputStream out = new java.io.DataOutputStream(bytes)) {
            out.writeByte(7);
            out.writeShort(nameIndex);
        }
        return bytes.toByteArray();
    }

    private static byte[] taggedEntry(int tag, byte[] payload) throws IOException {
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        try (java.io.DataOutputStream out = new java.io.DataOutputStream(bytes)) {
            out.writeByte(tag);
            out.write(payload);
        }
        return bytes.toByteArray();
    }

    @Test
    public void syntheticTwoSlotAndModernTagsParse() throws Exception {
        // Pool: 1 Utf8(name) 2 Class 3-4 Long 5 InvokeDynamic 6 MethodHandle
        // 7 Module 8 Utf8(super) 9 Class -> poolCount 10.
        byte[][] pool = {
                utf8Entry("com/example/Foo"),
                classEntry(1),
                taggedEntry(5, new byte[8]),
                taggedEntry(18, new byte[4]),
                taggedEntry(15, new byte[3]),
                taggedEntry(19, new byte[]{0, 1}),
                utf8Entry("java/lang/Object"),
                classEntry(8),
        };
        ClassFileInfo info = ClassFileParser.parse(syntheticClass(pool, 10, 2, 9));
        assertEquals("com.example.Foo", info.className);
        assertEquals("java.lang.Object", info.superName);
        assertEquals(10, info.constantPoolCount);
    }

    @Test
    public void syntheticUnknownTagRejected() throws Exception {
        byte[][] pool = {taggedEntry(99, new byte[0])};
        try {
            ClassFileParser.parse(syntheticClass(pool, 2, 1, 0));
            fail("expected unknown-tag rejection");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("Unknown constant-pool tag 99"));
        }
    }

    @Test
    public void syntheticOutOfRangeClassIndexRejected() throws Exception {
        byte[][] pool = {
                utf8Entry("com/example/Foo"),
                classEntry(1),
                utf8Entry("java/lang/Object"),
                classEntry(3),
        };
        try {
            ClassFileParser.parse(syntheticClass(pool, 5, 99, 4));
            fail("expected out-of-range rejection");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("out of range"));
        }
    }

    @Test
    public void syntheticClassIndexPointingAtUtf8Rejected() throws Exception {
        byte[][] pool = {
                utf8Entry("com/example/Foo"),
                classEntry(1),
        };
        try {
            // this_class -> slot 1 (Utf8, not a Class entry)
            ClassFileParser.parse(syntheticClass(pool, 3, 1, 0));
            fail("expected class-entry rejection");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("is not Class"));
        }
    }

    @Test
    public void objectHasNoSuperName() throws Exception {
        // java.lang.Object ships with the JVM; parse it when the runtime makes
        // its bytes visible (module systems usually do). Skipped otherwise.
        byte[] objectBytes = null;
        try (InputStream in = ClassLoader.getSystemResourceAsStream("java/lang/Object.class")) {
            if (in != null) {
                ByteArrayOutputStream out = new ByteArrayOutputStream(8192);
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
                objectBytes = out.toByteArray();
            }
        }
        if (objectBytes == null) return;
        ClassFileInfo info = ClassFileParser.parse(objectBytes);
        assertEquals("java.lang.Object", info.className);
        assertNull(info.superName);
    }
}
