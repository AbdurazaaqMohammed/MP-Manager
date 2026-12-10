package io.github.abdurazaaqmohammed.feature.jasm;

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
