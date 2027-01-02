package io.github.abdu.re.jasm;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.LookupSwitchInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TableSwitchInsnNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.IntInsnNode;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import io.github.abdu.re.jasm.ClassAssembler;
import io.github.abdu.re.jasm.JasmMethodParser;
import io.github.abdu.re.jasm.JasmMethodWriter;
import io.github.abdu.re.jasm.JasmUnsupportedException;

/**
 * End-to-end tests for the restricted Jasm method editor: generate a class
 * with ASM, render one method, replace its body, and load the result in a
 * throwaway class loader to prove the bytecode still runs.
 */
public class ClassAssemblerTest {

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    private File classFile;

    @Before
    public void setUp() throws Exception {
        classFile = new File(temp.getRoot(), "com/example/Sample.class");
        assertTrue(classFile.getParentFile().mkdirs());
        Files.write(classFile.toPath(), buildFixture());
    }

    @Test
    public void readRendersBodyInRestrictedFormat() throws Exception {
        String text = ClassAssembler.readMethod(classFile, "run", "()I");
        assertTrue(text.startsWith(".method run ()I"));
        assertTrue(text.contains(".locals 1"));
        assertTrue(text.contains("    iconst_1"));
        assertTrue(text.contains("    ireturn"));
        assertTrue(text.endsWith(".end method\n"));
    }

    @Test
    public void editedMethodRuns() throws Exception {
        String text = ClassAssembler.readMethod(classFile, "run", "()I");
        String edited = text.replace("    iconst_1", "    bipush 42");
        ClassAssembler.saveMethod(classFile, "run", "()I", edited);

        Object instance = instantiate();
        assertEquals(42, invoke(instance, "run"));
    }

    @Test
    public void branchLabelsRoundTripAndRerun() throws Exception {
        String text = ClassAssembler.readMethod(classFile, "pick", "(I)I");
        assertTrue(text.contains("ifle L"));
        assertTrue(text.contains("L0:")
                || text.contains("L1:"));
        ClassAssembler.saveMethod(classFile, "pick", "(I)I", text);

        Object instance = instantiate();
        assertEquals(1, invoke(instance, "pick", 5));
        assertEquals(2, invoke(instance, "pick", 0));
    }

    @Test
    public void switchMethodsRenderRoundTripAndRerun() throws Exception {
        String table = ClassAssembler.readMethod(classFile, "table", "(I)I");
        assertTrue(table.contains("    tableswitch L"));
        ClassAssembler.saveMethod(classFile, "table", "(I)I", table);
        Object instance = instantiate();
        assertEquals(10, invoke(instance, "table", 0));
        assertEquals(12, invoke(instance, "table", 2));
        assertEquals(-1, invoke(instance, "table", 9));

        String lookup = ClassAssembler.readMethod(classFile, "lookup", "(I)I");
        assertTrue(lookup.contains("    lookupswitch L"));
        assertTrue(lookup.contains("10:L"));
        assertTrue(lookup.contains("1000:L"));
        ClassAssembler.saveMethod(classFile, "lookup", "(I)I", lookup);
        Object after = instantiate();
        assertEquals(20, invoke(after, "lookup", 10));
        assertEquals(22, invoke(after, "lookup", 1000));
        assertEquals(-2, invoke(after, "lookup", 7));
    }

    @Test
    public void constantEditInsideSwitchCaseRuns() throws Exception {
        String text = ClassAssembler.readMethod(classFile, "table", "(I)I")
                .replace("    bipush 11", "    bipush 41");
        ClassAssembler.saveMethod(classFile, "table", "(I)I", text);
        assertEquals(41, invoke(instantiate(), "table", 1));
    }

    @Test
    public void switchedCaseOrderIsRejectedBeforeWrite() throws Exception {
        byte[] before = Files.readAllBytes(classFile.toPath());
        String text = ClassAssembler.readMethod(classFile, "table", "(I)I");
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("(tableswitch L\\d+ 0 2) L(\\d+) L(\\d+)").matcher(text);
        assertTrue(matcher.find());
        text = matcher.replaceFirst("$1 L" + matcher.group(3) + " L" + matcher.group(2));
        try {
            ClassAssembler.saveMethod(classFile, "table", "(I)I", text);
            fail("swapped switch targets accepted");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("Only constants"));
        }
        assertArrayEquals(before, Files.readAllBytes(classFile.toPath()));
    }

    @Test
    public void switchAboveCaseLimitStaysReadOnly() throws Exception {
        ClassNode node = new ClassNode();
        new org.objectweb.asm.ClassReader(Files.readAllBytes(classFile.toPath())).accept(node, 0);
        LabelNode shared = new LabelNode();
        LabelNode[] labels = new LabelNode[JasmMethodWriter.MAX_SWITCH_CASES + 1];
        java.util.Arrays.fill(labels, shared);
        MethodNode huge = new MethodNode(Opcodes.ACC_PUBLIC, "huge", "(I)I", null, null);
        huge.instructions.add(new VarInsnNode(Opcodes.ILOAD, 1));
        huge.instructions.add(new TableSwitchInsnNode(0, labels.length - 1, shared, labels));
        huge.instructions.add(shared);
        huge.instructions.add(new InsnNode(Opcodes.ICONST_0));
        huge.instructions.add(new InsnNode(Opcodes.IRETURN));
        node.methods.add(huge);
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES
                | ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        Files.write(classFile.toPath(), writer.toByteArray());

        try {
            ClassAssembler.readMethod(classFile, "huge", "(I)I");
            fail("oversized switch rendered");
        } catch (JasmUnsupportedException expected) {
            assertTrue(expected.getMessage().contains("at most " + JasmMethodWriter.MAX_SWITCH_CASES));
        }
        ClassAssembler.MethodEntry entry = null;
        for (ClassAssembler.MethodEntry candidate : ClassAssembler.listMethods(classFile)) {
            if ("huge".equals(candidate.name)) entry = candidate;
        }
        assertNotNull(entry);
        assertFalse(entry.editable);
    }

    @Test
    public void editedConstructorStillCreatesInstance() throws Exception {
        String text = ClassAssembler.readMethod(classFile, "<init>", "()V");
        assertTrue(text.contains("invokespecial java/lang/Object.<init>()V"));
        ClassAssembler.saveMethod(classFile, "<init>", "()V", text);
        assertNotNull(instantiate());
    }

    @Test
    public void tryCatchBlockSurvivesAssembly() throws Exception {
        String text = ClassAssembler.readMethod(classFile, "guarded", "()I");
        assertTrue(text.contains(".catch java/lang/RuntimeException from "));
        assertTrue(text.contains(" using "));
        ClassAssembler.saveMethod(classFile, "guarded", "()I", text);

        Object instance = instantiate();
        assertEquals(7, invoke(instance, "guarded"));
    }

    @Test
    public void interfaceFlagSurvivesAssembly() throws Exception {
        String text = ClassAssembler.readMethod(classFile, "size", "(Ljava/util/List;)I");
        assertTrue(text.contains("invokeinterface java/util/List.size()I"));
        ClassAssembler.saveMethod(classFile, "size", "(Ljava/util/List;)I", text);

        Object instance = instantiate();
        assertEquals(3, invoke(instance, "size", new java.util.ArrayList<>(
                java.util.Arrays.asList(1, 2, 3))));
    }

    @Test
    public void badMnemonicIsRejectedAndFileUntouched() throws Exception {
        byte[] before = Files.readAllBytes(classFile.toPath());
        String text = ClassAssembler.readMethod(classFile, "run", "()I")
                .replace("    iconst_1", "    frobnicate 42");
        try {
            ClassAssembler.saveMethod(classFile, "run", "()I", text);
            fail("expected a syntax error");
        } catch (JasmMethodParser.JasmSyntaxException e) {
            assertTrue(e.getMessage().contains("unknown mnemonic"));
        }
        assertTrue(java.util.Arrays.equals(before, Files.readAllBytes(classFile.toPath())));
    }

    @Test
    public void undefinedLabelIsRejected() throws Exception {
        String text = ClassAssembler.readMethod(classFile, "run", "()I")
                .replace("    ireturn", "    goto Lmissing\n    ireturn");
        try {
            ClassAssembler.saveMethod(classFile, "run", "()I", text);
            fail("expected a syntax error");
        } catch (JasmMethodParser.JasmSyntaxException e) {
            assertTrue(e.getMessage().contains("unknown label"));
        }
    }

    @Test
    public void invokeDynamicRoundTripsAndLambdaRuns() throws Exception {
        File dyn = new File(temp.getRoot(), "com/example/Dyn.class");
        Files.write(dyn.toPath(), buildInvokeDynamicFixture());

        String text = ClassAssembler.readMethod(dyn, "make", "()Ljava/lang/Runnable;");
        assertTrue(text.contains("invokedynamic run ()Ljava/lang/Runnable; handle(invokestatic,"
                + "java/lang/invoke/LambdaMetafactory.metafactory("));
        assertTrue(text.contains("handle(invokestatic,com/example/Dyn.body()V)"));
        assertTrue(text.contains("type(()V)"));
        ClassAssembler.saveMethod(dyn, "make", "()Ljava/lang/Runnable;", text);

        Object instance = loadNamed("com.example.Dyn").getDeclaredConstructor().newInstance();
        Object runnable = invoke(instance, "make");
        ((Runnable) runnable).run();
        assertEquals(1, instance.getClass().getField("hits").getInt(null));
    }

    @Test
    public void bootstrapArgumentConstantEditIsSaved() throws Exception {
        File fake = new File(temp.getRoot(), "com/example/FakeIndy.class");
        Files.write(fake.toPath(), buildBootstrapArgumentFixture());
        String text = ClassAssembler.readMethod(fake, "site", "()V");
        String indyLine = null;
        for (String line : text.split("\n")) {
            if (line.trim().startsWith("invokedynamic ")) indyLine = line.trim();
        }
        assertNotNull(indyLine);
        assertTrue(indyLine.endsWith(" 7"));
        String edited = text.replace(indyLine, indyLine.substring(0, indyLine.length() - 1) + "9");
        ClassAssembler.saveMethod(fake, "site", "()V", edited);

        ClassNode after = new ClassNode();
        new org.objectweb.asm.ClassReader(Files.readAllBytes(fake.toPath())).accept(after, 0);
        InvokeDynamicInsnNode indy = null;
        for (org.objectweb.asm.tree.AbstractInsnNode insn : after.methods.get(1).instructions) {
            if (insn instanceof InvokeDynamicInsnNode) indy = (InvokeDynamicInsnNode) insn;
        }
        assertNotNull(indy);
        assertEquals(9, ((Integer) indy.bsmArgs[0]).intValue());
    }

    @Test
    public void callSiteNameAndHandleKindChangesAreRejected() throws Exception {
        File fake = new File(temp.getRoot(), "com/example/FakeIndy.class");
        Files.write(fake.toPath(), buildBootstrapArgumentFixture());
        String original = ClassAssembler.readMethod(fake, "site", "()V");
        byte[] before = Files.readAllBytes(fake.toPath());
        for (String edited : new String[]{
                original.replace("invokedynamic site ", "invokedynamic renamed "),
                original.replace("handle(invokestatic,com/example/FakeIndy.boot()V)",
                        "handle(getstatic,com/example/FakeIndy.hits:I)")}) {
            try {
                ClassAssembler.saveMethod(fake, "site", "()V", edited);
                fail("call-site structure change accepted: " + edited);
            } catch (IOException expected) {
                assertTrue(expected.getMessage().contains("Only constants"));
            }
            assertArrayEquals(before, Files.readAllBytes(fake.toPath()));
        }
    }

    @Test
    public void classLiteralLdcRoundTripsAndCanChange() throws Exception {
        File lit = new File(temp.getRoot(), "com/example/Lit.class");
        Files.write(lit.toPath(), buildClassLiteralFixture());
        String text = ClassAssembler.readMethod(lit, "kind", "()Ljava/lang/Class;");
        assertTrue(text.contains("ldc type(Ljava/lang/String;)"));
        ClassAssembler.saveMethod(lit, "kind", "()Ljava/lang/Class;",
                text.replace("type(Ljava/lang/String;)", "type(Ljava/lang/Integer;)"));

        Object instance = loadNamed("com.example.Lit").getDeclaredConstructor().newInstance();
        assertEquals(Integer.class, invoke(instance, "kind"));
    }

    @Test
    public void constantDynamicLdcStaysReadOnly() throws Exception {
        File condy = new File(temp.getRoot(), "com/example/Condy.class");
        Files.write(condy.toPath(), buildConstantDynamicFixture());
        try {
            ClassAssembler.readMethod(condy, "value", "()I");
            fail("ConstantDynamic must stay read-only");
        } catch (JasmUnsupportedException expected) {
            assertTrue(expected.getMessage().contains("ConstantDynamic"));
        }
        List<ClassAssembler.MethodEntry> methods = ClassAssembler.listMethods(condy);
        for (ClassAssembler.MethodEntry entry : methods) {
            if ("value".equals(entry.name)) {
                assertFalse(entry.editable);
                assertNotNull(entry.reason);
                return;
            }
        }
        fail("value method missing");
    }

    @Test
    public void headerCannotBeRenamedThroughBodyText() throws Exception {
        String text = ClassAssembler.readMethod(classFile, "run", "()I")
                .replace(".method run ()I", ".method renamed ()I");
        try {
            ClassAssembler.saveMethod(classFile, "run", "()I", text);
            fail("expected a syntax error");
        } catch (JasmMethodParser.JasmSyntaxException e) {
            assertTrue(e.getMessage().contains("header must stay"));
        }
    }

    @Test
    public void quotedHashEscapesAndTrailingCommentPreserveLiteralOnLoad() throws Exception {
        String original = "a#b \\\" quoted \\ path \n\t\ud800";
        addLiteralMethod(original);
        assertEquals(original, invoke(instantiate(), "literal"));
        String edited = "changed#value \\\" \\ \n\udfff";
        String body = ClassAssembler.readMethod(classFile, "literal", "()Ljava/lang/String;");
        body = body.replace(JasmMethodWriter.quote(original), JasmMethodWriter.quote(edited) + " # trailing comment");
        ClassAssembler.saveMethod(classFile, "literal", "()Ljava/lang/String;", body);
        assertEquals(edited, invoke(instantiate(), "literal"));
        assertEquals(original, literalFromBackup());
    }

    @Test
    public void unsafeStructuralAndVerifierTypeChangesLeaveBytesAndBackupUntouched() throws Exception {
        String original = ClassAssembler.readMethod(classFile, "run", "()I");
        byte[] before = Files.readAllBytes(classFile.toPath());
        for (String edited : new String[]{
                original.replace("iconst_1", "aconst_null"),
                original.replace("iconst_1", "ldc 1L"),
                original.replace("iconst_1", "bipush 256"),
                original.replace("ireturn", "pop\n    iconst_2\n    ireturn"),
                original.replace(".locals 1", ".locals 2"),
                original.replace(".stack 1", ".stack 2")}) {
            try {
                ClassAssembler.saveMethod(classFile, "run", "()I", edited);
                fail("unsafe edit accepted: " + edited);
            } catch (IOException expected) {
                assertTrue(expected.getMessage(), expected.getMessage().contains("Only constants"));
            }
            assertArrayEquals(before, Files.readAllBytes(classFile.toPath()));
            assertFalse(new File(classFile + ".bak").exists());
        }
        assertEquals(1, invoke(instantiate(), "run"));
    }

    @Test
    public void changedBranchTargetIsRejectedBeforeWrite() throws Exception {
        byte[] before = Files.readAllBytes(classFile.toPath());
        String text = ClassAssembler.readMethod(classFile, "pick", "(I)I");
        text = text.replace("    iconst_1", "Lnew:\n    iconst_1").replaceAll("ifle L\\d+", "ifle Lnew");
        try {
            ClassAssembler.saveMethod(classFile, "pick", "(I)I", text);
            fail("changed branch target accepted");
        } catch (IOException expected) { assertTrue(expected.getMessage().contains("Only constants")); }
        assertArrayEquals(before, Files.readAllBytes(classFile.toPath()));
    }

    @Test
    public void unrelatedMissingHierarchyAndInterfaceArrayFramesStillLoadAfterConstantEdit() throws Exception {
        ClassNode node = new ClassNode();
        new org.objectweb.asm.ClassReader(Files.readAllBytes(classFile.toPath())).accept(node, 0);
        MethodNode merge = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "merge", "(Z)Ljava/lang/CharSequence;", null, null);
        LabelNode right = new LabelNode();
        LabelNode joined = new LabelNode();
        merge.instructions.add(new VarInsnNode(Opcodes.ILOAD, 0));
        merge.instructions.add(new JumpInsnNode(Opcodes.IFEQ, right));
        newInstance(merge, "fixture/Left");
        merge.instructions.add(new JumpInsnNode(Opcodes.GOTO, joined));
        merge.instructions.add(right);
        merge.instructions.add(new org.objectweb.asm.tree.FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        newInstance(merge, "fixture/Right");
        merge.instructions.add(joined);
        merge.instructions.add(new org.objectweb.asm.tree.FrameNode(Opcodes.F_SAME1, 0, null, 1, new Object[]{"java/lang/CharSequence"}));
        merge.instructions.add(new InsnNode(Opcodes.ARETURN));
        merge.maxStack = 2; merge.maxLocals = 1;
        node.methods.add(merge);

        MethodNode arrays = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "arrays", "(Z)[Ljava/lang/CharSequence;", null, null);
        LabelNode alternate = new LabelNode();
        LabelNode arrayJoin = new LabelNode();
        arrays.instructions.add(new VarInsnNode(Opcodes.ILOAD, 0));
        arrays.instructions.add(new JumpInsnNode(Opcodes.IFEQ, alternate));
        arrays.instructions.add(new InsnNode(Opcodes.ICONST_1));
        arrays.instructions.add(new TypeInsnNode(Opcodes.ANEWARRAY, "fixture/Left"));
        arrays.instructions.add(new JumpInsnNode(Opcodes.GOTO, arrayJoin));
        arrays.instructions.add(alternate);
        arrays.instructions.add(new org.objectweb.asm.tree.FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        arrays.instructions.add(new InsnNode(Opcodes.ICONST_1));
        arrays.instructions.add(new TypeInsnNode(Opcodes.ANEWARRAY, "fixture/Right"));
        arrays.instructions.add(arrayJoin);
        arrays.instructions.add(new org.objectweb.asm.tree.FrameNode(Opcodes.F_SAME1, 0, null, 1, new Object[]{"[Ljava/lang/CharSequence;"}));
        arrays.instructions.add(new InsnNode(Opcodes.ARETURN));
        arrays.maxStack = 1; arrays.maxLocals = 1;
        node.methods.add(arrays);
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        Files.write(classFile.toPath(), writer.toByteArray());
        writeHierarchyClass("fixture/Left");
        writeHierarchyClass("fixture/Right");
        try { Class.forName("fixture.Left"); fail("Fixture must be absent from the assembler classpath"); }
        catch (ClassNotFoundException expected) {}

        assertHierarchyMethodsLoad();
        byte[] untouchedBefore = methodBytes(Files.readAllBytes(classFile.toPath()), "merge");
        byte[] arraysBefore = methodBytes(Files.readAllBytes(classFile.toPath()), "arrays");
        String run = ClassAssembler.readMethod(classFile, "run", "()I").replace("iconst_1", "bipush 42");
        ClassAssembler.saveMethod(classFile, "run", "()I", run);
        assertHierarchyMethodsLoad();
        assertEquals(42, invoke(instantiate(), "run"));
        assertArrayEquals(untouchedBefore, methodBytes(Files.readAllBytes(classFile.toPath()), "merge"));
        assertArrayEquals(arraysBefore, methodBytes(Files.readAllBytes(classFile.toPath()), "arrays"));

        // Same method can retain its precise frames while an int push changes width.
        String arrayText = ClassAssembler.readMethod(classFile, "arrays", "(Z)[Ljava/lang/CharSequence;")
                .replace("iconst_1", "bipush 42");
        ClassAssembler.saveMethod(classFile, "arrays", "(Z)[Ljava/lang/CharSequence;", arrayText);
        assertHierarchyMethodsLoad();
    }

    @Test
    public void negationRoundTripDoesNotBecomeReadOnlyOrLoseInstructions() throws Exception {
        ClassNode node = new ClassNode();
        new org.objectweb.asm.ClassReader(Files.readAllBytes(classFile.toPath())).accept(node, 0);
        MethodNode run = node.methods.stream().filter(m -> m.name.equals("run")).findFirst().get();
        run.instructions.insertBefore(run.instructions.getLast(), new InsnNode(Opcodes.INEG));
        ClassWriter writer = new ClassWriter(0); node.accept(writer);
        Files.write(classFile.toPath(), writer.toByteArray());
        assertEquals(-1, invoke(instantiate(), "run"));
        ClassAssembler.saveMethod(classFile, "run", "()I", ClassAssembler.readMethod(classFile, "run", "()I"));
        assertEquals(-1, invoke(instantiate(), "run"));
    }

    private void addLiteralMethod(String value) throws Exception {
        ClassNode node = new ClassNode();
        new org.objectweb.asm.ClassReader(Files.readAllBytes(classFile.toPath())).accept(node, 0);
        MethodNode literal = new MethodNode(Opcodes.ACC_PUBLIC, "literal", "()Ljava/lang/String;", null, null);
        literal.instructions.add(new LdcInsnNode(value)); literal.instructions.add(new InsnNode(Opcodes.ARETURN));
        literal.maxStack = 1; literal.maxLocals = 1;
        node.methods.add(literal);
        ClassWriter writer = new ClassWriter(0); node.accept(writer);
        Files.write(classFile.toPath(), writer.toByteArray());
    }

    private Object literalFromBackup() throws Exception {
        byte[] bytes = Files.readAllBytes(new File(classFile + ".bak").toPath());
        Class<?> type = new ClassLoader() {
            Class<?> loadFixture() { return defineClass("com.example.Sample", bytes, 0, bytes.length); }
        }.loadFixture();
        return type.getMethod("literal").invoke(type.getDeclaredConstructor().newInstance());
    }

    private static void newInstance(MethodNode method, String owner) {
        method.instructions.add(new TypeInsnNode(Opcodes.NEW, owner));
        method.instructions.add(new InsnNode(Opcodes.DUP));
        method.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, owner, "<init>", "()V", false));
    }

    private void writeHierarchyClass(String name) throws Exception {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, name, null,
                "java/lang/Object", new String[]{"java/lang/CharSequence"});
        // Implement directly so the fixture hierarchy is absent from the assembler classpath.
        writer.visitEnd();
        ClassNode node = new ClassNode();
        new org.objectweb.asm.ClassReader(writer.toByteArray()).accept(node, 0);
        node.access &= ~Opcodes.ACC_ABSTRACT;
        MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false));
        init.instructions.add(new InsnNode(Opcodes.RETURN)); init.maxStack = 1; init.maxLocals = 1;
        node.methods.add(init);
        for (String signature : new String[]{"length ()I", "charAt (I)C", "subSequence (II)Ljava/lang/CharSequence;"}) {
            String[] parts = signature.split(" ");
            MethodNode method = new MethodNode(Opcodes.ACC_PUBLIC, parts[0], parts[1], null, null);
            method.instructions.add(new InsnNode(parts[0].equals("subSequence") ? Opcodes.ACONST_NULL : Opcodes.ICONST_0));
            method.instructions.add(new InsnNode(parts[0].equals("subSequence") ? Opcodes.ARETURN : Opcodes.IRETURN));
            method.maxStack = 1; method.maxLocals = 3; node.methods.add(method);
        }
        ClassWriter result = new ClassWriter(0); node.accept(result);
        File file = new File(temp.getRoot(), name + ".class");
        file.getParentFile().mkdirs(); Files.write(file.toPath(), result.toByteArray());
    }

    private void assertHierarchyMethodsLoad() throws Exception {
        try (URLClassLoader loader = new URLClassLoader(new URL[]{temp.getRoot().toURI().toURL()}, getClass().getClassLoader())) {
            Class<?> sample = Class.forName("com.example.Sample", true, loader);
            for (boolean condition : new boolean[]{true, false}) {
                assertTrue(sample.getMethod("merge", boolean.class).invoke(null, condition) instanceof CharSequence);
                assertTrue(sample.getMethod("arrays", boolean.class).invoke(null, condition) instanceof CharSequence[]);
            }
        }
    }

    private static byte[] methodBytes(byte[] bytes, String name) {
        org.objectweb.asm.ClassReader reader = new org.objectweb.asm.ClassReader(bytes);
        ClassNode node = new ClassNode(); reader.accept(node, 0);
        MethodNode method = node.methods.stream().filter(m -> m.name.equals(name)).findFirst().get();
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, "MethodSnapshot", null, "java/lang/Object", null);
        method.accept(writer); writer.visitEnd();
        return writer.toByteArray();
    }

    private Object instantiate() throws Exception {
        Class<?> type = load();
        return type.getDeclaredConstructor().newInstance();
    }

    private Object invoke(Object instance, String name, Object... args) throws Exception {
        for (Method method : instance.getClass().getDeclaredMethods()) {
            if (method.getName().equals(name) && method.getParameterCount() == args.length) {
                method.setAccessible(true);
                return method.invoke(instance, args);
            }
        }
        throw new AssertionError("no method " + name);
    }

    private Class<?> load() throws Exception {
        return loadNamed("com.example.Sample");
    }

    private Class<?> loadNamed(String binaryName) throws Exception {
        URL url = temp.getRoot().toURI().toURL();
        try (URLClassLoader loader = new URLClassLoader(new URL[]{url},
                getClass().getClassLoader())) {
            return Class.forName(binaryName, true, loader);
        }
    }

    private byte[] buildFixture() {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V1_8;
        node.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER;
        node.name = "com/example/Sample";
        node.superName = "java/lang/Object";

        MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL,
                "java/lang/Object", "<init>", "()V", false));
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(init);

        MethodNode run = new MethodNode(Opcodes.ACC_PUBLIC, "run", "()I", null, null);
        run.instructions.add(new InsnNode(Opcodes.ICONST_1));
        run.instructions.add(new InsnNode(Opcodes.IRETURN));
        node.methods.add(run);

        MethodNode pick = new MethodNode(Opcodes.ACC_PUBLIC, "pick", "(I)I", null, null);
        LabelNode elseLabel = new LabelNode();
        pick.instructions.add(new VarInsnNode(Opcodes.ILOAD, 1));
        pick.instructions.add(new JumpInsnNode(Opcodes.IFLE, elseLabel));
        pick.instructions.add(new InsnNode(Opcodes.ICONST_1));
        pick.instructions.add(new InsnNode(Opcodes.IRETURN));
        pick.instructions.add(elseLabel);
        pick.instructions.add(new InsnNode(Opcodes.ICONST_2));
        pick.instructions.add(new InsnNode(Opcodes.IRETURN));
        node.methods.add(pick);

        MethodNode guarded = new MethodNode(Opcodes.ACC_PUBLIC, "guarded", "()I", null, null);
        LabelNode start = new LabelNode();
        LabelNode end = new LabelNode();
        LabelNode handler = new LabelNode();
        guarded.instructions.add(start);
        guarded.instructions.add(new IntInsnNode(Opcodes.BIPUSH, 7));
        guarded.instructions.add(new InsnNode(Opcodes.IRETURN));
        guarded.instructions.add(end);
        guarded.instructions.add(handler);
        guarded.instructions.add(new TypeInsnNode(Opcodes.NEW,
                "java/lang/RuntimeException"));
        guarded.instructions.add(new InsnNode(Opcodes.DUP));
        guarded.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL,
                "java/lang/RuntimeException", "<init>", "()V", false));
        guarded.instructions.add(new InsnNode(Opcodes.ATHROW));
        guarded.tryCatchBlocks.add(new TryCatchBlockNode(start, end, handler,
                "java/lang/RuntimeException"));
        node.methods.add(guarded);

        MethodNode size = new MethodNode(Opcodes.ACC_PUBLIC, "size",
                "(Ljava/util/List;)I", null, null);
        size.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        size.instructions.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE,
                "java/util/List", "size", "()I", true));
        size.instructions.add(new InsnNode(Opcodes.IRETURN));
        node.methods.add(size);

        MethodNode table = new MethodNode(Opcodes.ACC_PUBLIC, "table",
                "(I)I", null, null);
        LabelNode[] tableCases = {new LabelNode(), new LabelNode(), new LabelNode()};
        LabelNode tableDefault = new LabelNode();
        table.instructions.add(new VarInsnNode(Opcodes.ILOAD, 1));
        table.instructions.add(new TableSwitchInsnNode(0, 2, tableDefault, tableCases));
        for (int i = 0; i < tableCases.length; i++) {
            table.instructions.add(tableCases[i]);
            table.instructions.add(new IntInsnNode(Opcodes.BIPUSH, 10 + i));
            table.instructions.add(new InsnNode(Opcodes.IRETURN));
        }
        table.instructions.add(tableDefault);
        table.instructions.add(new IntInsnNode(Opcodes.BIPUSH, -1));
        table.instructions.add(new InsnNode(Opcodes.IRETURN));
        node.methods.add(table);

        MethodNode lookup = new MethodNode(Opcodes.ACC_PUBLIC, "lookup",
                "(I)I", null, null);
        LabelNode lookupDefault = new LabelNode();
        lookup.instructions.add(new VarInsnNode(Opcodes.ILOAD, 1));
        lookup.instructions.add(new LookupSwitchInsnNode(lookupDefault,
                new int[]{10, 100, 1000},
                new LabelNode[]{new LabelNode(), new LabelNode(), new LabelNode()}));
        LookupSwitchInsnNode lookupNode = (LookupSwitchInsnNode) lookup.instructions.get(1);
        for (int i = 0; i < lookupNode.labels.size(); i++) {
            lookup.instructions.add(lookupNode.labels.get(i));
            lookup.instructions.add(new IntInsnNode(Opcodes.SIPUSH, 20 + i));
            lookup.instructions.add(new InsnNode(Opcodes.IRETURN));
        }
        lookup.instructions.add(lookupDefault);
        lookup.instructions.add(new IntInsnNode(Opcodes.SIPUSH, -2));
        lookup.instructions.add(new InsnNode(Opcodes.IRETURN));
        node.methods.add(lookup);

        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES
                | ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    private byte[] buildInvokeDynamicFixture() {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V1_8;
        node.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER;
        node.name = "com/example/Dyn";
        node.superName = "java/lang/Object";
        node.fields.add(new org.objectweb.asm.tree.FieldNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                "hits", "I", null, null));

        MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL,
                "java/lang/Object", "<init>", "()V", false));
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(init);

        MethodNode body = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "body",
                "()V", null, null);
        body.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(Opcodes.GETSTATIC,
                "com/example/Dyn", "hits", "I"));
        body.instructions.add(new InsnNode(Opcodes.ICONST_1));
        body.instructions.add(new InsnNode(Opcodes.IADD));
        body.instructions.add(new org.objectweb.asm.tree.FieldInsnNode(Opcodes.PUTSTATIC,
                "com/example/Dyn", "hits", "I"));
        body.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(body);

        MethodNode make = new MethodNode(Opcodes.ACC_PUBLIC, "make",
                "()Ljava/lang/Runnable;", null, null);
        make.instructions.add(new InvokeDynamicInsnNode("run", "()Ljava/lang/Runnable;",
                new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory",
                        "metafactory",
                        "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;"
                                + "Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;"
                                + "Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)"
                                + "Ljava/lang/invoke/CallSite;", false),
                new Object[]{
                        org.objectweb.asm.Type.getMethodType("()V"),
                        new Handle(Opcodes.H_INVOKESTATIC, "com/example/Dyn", "body", "()V", false),
                        org.objectweb.asm.Type.getMethodType("()V")
                }));
        make.instructions.add(new InsnNode(Opcodes.ARETURN));
        make.maxStack = 1;
        make.maxLocals = 1;
        node.methods.add(make);

        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES
                | ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    private byte[] buildBootstrapArgumentFixture() {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V1_8;
        node.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER;
        node.name = "com/example/FakeIndy";
        node.superName = "java/lang/Object";

        MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL,
                "java/lang/Object", "<init>", "()V", false));
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(init);

        MethodNode site = new MethodNode(Opcodes.ACC_PUBLIC, "site", "()V", null, null);
        site.instructions.add(new InvokeDynamicInsnNode("site", "()V",
                new Handle(Opcodes.H_INVOKESTATIC, "com/example/FakeIndy", "boot",
                        "()V", false), new Object[]{7}));
        site.instructions.add(new InsnNode(Opcodes.RETURN));
        site.maxStack = 1;
        site.maxLocals = 1;
        node.methods.add(site);

        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES
                | ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    private byte[] buildClassLiteralFixture() {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V1_8;
        node.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER;
        node.name = "com/example/Lit";
        node.superName = "java/lang/Object";

        MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL,
                "java/lang/Object", "<init>", "()V", false));
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(init);

        MethodNode kind = new MethodNode(Opcodes.ACC_PUBLIC, "kind",
                "()Ljava/lang/Class;", null, null);
        kind.instructions.add(new LdcInsnNode(org.objectweb.asm.Type.getType(String.class)));
        kind.instructions.add(new InsnNode(Opcodes.ARETURN));
        kind.maxStack = 1;
        kind.maxLocals = 1;
        node.methods.add(kind);

        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES
                | ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    private byte[] buildConstantDynamicFixture() {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V11;
        node.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER;
        node.name = "com/example/Condy";
        node.superName = "java/lang/Object";
        MethodNode value = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "value",
                "()I", null, null);
        value.instructions.add(new LdcInsnNode(new org.objectweb.asm.ConstantDynamic(
                "c", "I", new Handle(Opcodes.H_INVOKESTATIC, "com/example/Condy", "boot",
                "()Ljava/lang/Object;", false))));
        value.instructions.add(new InsnNode(Opcodes.IRETURN));
        value.maxStack = 1;
        value.maxLocals = 0;
        node.methods.add(value);
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }
}
