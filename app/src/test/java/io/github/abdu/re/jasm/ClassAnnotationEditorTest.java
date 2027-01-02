package io.github.abdu.re.jasm;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import java.io.File;
import java.io.IOException;
import java.lang.annotation.Annotation;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import io.github.abdu.re.jasm.ClassAnnotationEditor;

/**
 * End-to-end tests for the annotation element editor: build a class carrying a
 * RUNTIME annotation, list its rows, replace one scalar element, and prove the
 * result still loads and reports the new value through reflection.
 */
public class ClassAnnotationEditorTest {

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    private File classFile;

    @Before
    public void setUp() throws Exception {
        writeClass("com/example/Meta", buildMeta());
        classFile = new File(temp.getRoot(), "com/example/Annotated.class");
        writeClass("com/example/Annotated", buildAnnotated());
    }

    @Test
    public void listsClassFieldAndMethodRows() throws Exception {
        List<ClassAnnotationEditor.Entry> entries = ClassAnnotationEditor.list(classFile);
        List<String> headers = new ArrayList<>();
        List<String> elements = new ArrayList<>();
        for (ClassAnnotationEditor.Entry entry : entries) {
            if (entry.header) headers.add(entry.display);
            else elements.add(entry.elementName);
        }
        assertEquals(3, headers.size());
        assertTrue(headers.get(0).startsWith("class @Lcom/example/Meta;"));
        assertTrue(headers.get(1).startsWith("field tag"));
        assertTrue(headers.get(2).startsWith("method run"));
        assertEquals(15, elements.size());
        assertTrue(elements.contains("count"));
        assertTrue(elements.contains("name"));
        assertTrue(elements.contains("letter"));
        assertTrue(elements.contains("kind"));
        assertTrue(elements.contains("items"));
    }

    @Test
    public void arrayElementStaysReadOnly() throws Exception {
        ClassAnnotationEditor.Entry array = find("items");
        assertFalse(array.editable);
        assertNotNull(array.reason);
        try {
            ClassAnnotationEditor.save(classFile, array, "3");
            fail("array element rows must not save");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("editable"));
        }
    }

    @Test
    public void headerRowsStayReadOnly() throws Exception {
        ClassAnnotationEditor.Entry header = null;
        for (ClassAnnotationEditor.Entry entry : ClassAnnotationEditor.list(classFile)) {
            if (entry.header) header = entry;
        }
        assertNotNull(header);
        try {
            ClassAnnotationEditor.save(classFile, header, "1");
            fail("header rows must not save");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("editable"));
        }
    }

    @Test
    public void editsScalarElementsAndReflectionSeesThem() throws Exception {
        save("count", "42");
        save("name", "\"bye\"");
        save("letter", "'\\u0041'");
        save("kind", "type(Ljava/lang/Integer;)");

        Object value = readClassAnnotation("com.example.Annotated");
        assertEquals(42, (int) (Integer) value.getClass().getMethod("count").invoke(value));
        assertEquals("bye", value.getClass().getMethod("name").invoke(value));
        assertEquals('A', value.getClass().getMethod("letter").invoke(value));
        assertEquals(Integer.class, value.getClass().getMethod("kind").invoke(value));
    }

    @Test
    public void valueTextRoundTripsThroughParse() throws Exception {
        for (ClassAnnotationEditor.Entry entry : ClassAnnotationEditor.list(classFile)) {
            if (entry.header || !entry.editable) continue;
            String text = ClassAnnotationEditor.valueText(entry.value);
            Object parsed = ClassAnnotationEditor.parseValue(entry.value, text);
            assertEquals(entry.elementName, entry.value, parsed);
        }
    }

    @Test
    public void backupIsKeptOnceAtOriginalContent() throws Exception {
        byte[] original = Files.readAllBytes(classFile.toPath());
        save("count", "42");
        save("count", "43");
        File backup = new File(classFile.getPath() + ".bak");
        assertTrue(backup.isFile());
        assertArrayEquals(original, Files.readAllBytes(backup.toPath()));

        Object value = readClassAnnotation("com.example.Annotated");
        assertEquals(43, (int) (Integer) value.getClass().getMethod("count").invoke(value));
    }

    @Test
    public void badValuesLeaveFileUntouched() throws Exception {
        byte[] before = Files.readAllBytes(classFile.toPath());
        String[][] cases = {
                {"count", "abc"},
                {"count", "1.5"},
                {"name", "unquoted"},
                {"name", "\"unterminated"},
                {"name", "\""},
                {"name", "\"\\\""},
                {"name", "\"\\u12\""},
                {"letter", "xy"},
                {"kind", "Ljava/lang/String;"},
                {"kind", "type()"},
                {"kind", "type((I)V)"},
                {"kind", "type(Integer)"},
                {"kind", "type(Ljava/lang/String)"},
                {"kind", "type([)"},
                {"kind", "type([V)"},
                {"kind", "type(Ljava/lang/String;extra)"},
                {"count", "99999999999"}
        };
        for (String[] item : cases) {
            try {
                save(item[0], item[1]);
                fail("accepted bad value " + item[1] + " for " + item[0]);
            } catch (IOException expected) {
                // expected
            }
            assertArrayEquals(before, Files.readAllBytes(classFile.toPath()));
            assertFalse(new File(classFile.getPath() + ".bak").exists());
        }
    }

    @Test
    public void duplicateDescriptorRowsStayReadOnly() throws Exception {
        File dup = new File(temp.getRoot(), "com/example/Dup.class");
        writeClass("com/example/Dup", buildDuplicate());
        ClassAnnotationEditor.Entry target = null;
        for (ClassAnnotationEditor.Entry entry : ClassAnnotationEditor.list(dup)) {
            if (!entry.header) target = entry;
        }
        assertNotNull(target);
        assertFalse(target.editable);
        try {
            ClassAnnotationEditor.save(dup, target, "2");
            fail("duplicate annotation descriptors must stay read-only");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("editable"));
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    public void fieldAndMethodElementsSave() throws Exception {
        ClassAnnotationEditor.Entry field = null;
        ClassAnnotationEditor.Entry method = null;
        for (ClassAnnotationEditor.Entry entry : ClassAnnotationEditor.list(classFile)) {
            if (entry.header) continue;
            if (entry.target == ClassAnnotationEditor.Target.FIELD && "count".equals(entry.elementName)) {
                field = entry;
            }
            if (entry.target == ClassAnnotationEditor.Target.METHOD && "count".equals(entry.elementName)) {
                method = entry;
            }
        }
        assertNotNull(field);
        assertNotNull(method);
        ClassAnnotationEditor.save(classFile, field, "17");
        ClassAnnotationEditor.save(classFile, method, "18");

        try (URLClassLoader loader = loader()) {
            Class<?> type = Class.forName("com.example.Annotated", true, loader);
            Class<? extends Annotation> meta = (Class<? extends Annotation>)
                    Class.forName("com.example.Meta", true, loader);
            Annotation onField = type.getField("tag").getAnnotation(meta);
            assertEquals(17, (int) (Integer) onField.getClass().getMethod("count").invoke(onField));
            Annotation onMethod = type.getMethod("run").getAnnotation(meta);
            assertEquals(18, (int) (Integer) onMethod.getClass().getMethod("count").invoke(onMethod));
        }
    }

    private ClassAnnotationEditor.Entry find(String element) throws IOException {
        for (ClassAnnotationEditor.Entry entry : ClassAnnotationEditor.list(classFile)) {
            if (!entry.header && element.equals(entry.elementName)) return entry;
        }
        fail("missing element row " + element);
        return null;
    }

    private void save(String element, String text) throws IOException {
        ClassAnnotationEditor.save(classFile, find(element), text);
    }

    private void writeClass(String name, byte[] bytes) throws IOException {
        File file = new File(temp.getRoot(), name + ".class");
        assertTrue(file.getParentFile().mkdirs() || file.getParentFile().isDirectory());
        Files.write(file.toPath(), bytes);
    }

    private URLClassLoader loader() throws Exception {
        return new URLClassLoader(new URL[]{temp.getRoot().toURI().toURL()},
                getClass().getClassLoader());
    }

    private Class<?> load(String binaryName) throws Exception {
        try (URLClassLoader loader = loader()) {
            return Class.forName(binaryName, true, loader);
        }
    }

    @SuppressWarnings("unchecked")
    private Class<? extends Annotation> annotationType(String binaryName) throws Exception {
        try (URLClassLoader loader = loader()) {
            return (Class<? extends Annotation>) Class.forName(binaryName, true, loader);
        }
    }

    @SuppressWarnings("unchecked")
    private Object readClassAnnotation(String binaryName) throws Exception {
        try (URLClassLoader loader = loader()) {
            Class<?> meta = Class.forName("com.example.Meta", true, loader);
            Class<?> type = Class.forName(binaryName, true, loader);
            return type.getAnnotation((Class<? extends Annotation>) meta);
        }
    }

    private static AnnotationVisitor retainRuntime(ClassWriter writer) {
        AnnotationVisitor retention = writer.visitAnnotation(
                "Ljava/lang/annotation/Retention;", true);
        retention.visitEnum("value", "Ljava/lang/annotation/RetentionPolicy;", "RUNTIME");
        retention.visitEnd();
        return null;
    }

    private static byte[] buildMeta() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC | Opcodes.ACC_ANNOTATION
                        | Opcodes.ACC_ABSTRACT | Opcodes.ACC_INTERFACE,
                "com/example/Meta", null, "java/lang/Object",
                new String[]{"java/lang/annotation/Annotation"});
        retainRuntime(writer);
        writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "count", "()I",
                null, null).visitEnd();
        writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "name",
                "()Ljava/lang/String;", null, null).visitEnd();
        writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "letter", "()C",
                null, null).visitEnd();
        writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "kind",
                "()Ljava/lang/Class;", null, null).visitEnd();
        writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "items", "()[I",
                null, null).visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] buildAnnotated() {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES
                | ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER,
                "com/example/Annotated", null, "java/lang/Object", null);

        AnnotationVisitor classAnnotation = writer.visitAnnotation("Lcom/example/Meta;", true);
        classAnnotation.visit("count", 41);
        classAnnotation.visit("name", "hi");
        classAnnotation.visit("letter", 'x');
        classAnnotation.visit("kind", Type.getType(String.class));
        AnnotationVisitor items = classAnnotation.visitArray("items");
        items.visit(null, 1);
        items.visit(null, 2);
        items.visitEnd();
        classAnnotation.visitEnd();

        MethodVisitor init = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V",
                null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>",
                "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();

        FieldVisitor field = writer.visitField(Opcodes.ACC_PUBLIC, "tag", "I", null, null);
        AnnotationVisitor fieldAnnotation = field.visitAnnotation("Lcom/example/Meta;", true);
        fieldAnnotation.visit("count", 7);
        fieldAnnotation.visit("name", "f");
        fieldAnnotation.visit("letter", 'f');
        fieldAnnotation.visit("kind", Type.getType(String.class));
        fieldAnnotation.visit("items", new int[]{3});
        fieldAnnotation.visitEnd();
        field.visitEnd();

        MethodVisitor run = writer.visitMethod(Opcodes.ACC_PUBLIC, "run", "()V", null, null);
        AnnotationVisitor methodAnnotation = run.visitAnnotation("Lcom/example/Meta;", true);
        methodAnnotation.visit("count", 9);
        methodAnnotation.visit("name", "m");
        methodAnnotation.visit("letter", 'm');
        methodAnnotation.visit("kind", Type.getType(String.class));
        methodAnnotation.visit("items", new int[]{4});
        methodAnnotation.visitEnd();
        run.visitCode();
        run.visitInsn(Opcodes.RETURN);
        run.visitMaxs(0, 0);
        run.visitEnd();

        writer.visitEnd();
        return writer.toByteArray();
    }

    private static byte[] buildDuplicate() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER,
                "com/example/Dup", null, "java/lang/Object", null);
        for (int i = 0; i < 2; i++) {
            AnnotationVisitor annotation = writer.visitAnnotation("Lcom/example/Meta;", true);
            annotation.visit("count", 1);
            annotation.visit("name", "x");
            annotation.visit("letter", 'x');
            annotation.visit("kind", Type.getType(String.class));
            AnnotationVisitor items = annotation.visitArray("items");
            items.visit(null, 1);
            items.visitEnd();
            annotation.visitEnd();
        }
        writer.visitEnd();
        return writer.toByteArray();
    }
}
