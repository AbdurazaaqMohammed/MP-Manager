package io.github.abdurazaaqmohammed.feature.jasm;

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
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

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
    public void invokesDynamicMethodIsReadOnly() throws Exception {
        File dyn = new File(temp.getRoot(), "com/example/Dyn.class");
        Files.write(dyn.toPath(), buildInvokeDynamicFixture());
        try {
            ClassAssembler.readMethod(dyn, "make", "()Ljava/lang/Runnable;");
            fail("expected unsupported");
        } catch (JasmUnsupportedException expected) {
            assertTrue(expected.getMessage().contains("INVOKEDYNAMIC")
                    || expected.getMessage().contains("has no editable text form"));
        }
        List<ClassAssembler.MethodEntry> methods = ClassAssembler.listMethods(dyn);
        ClassAssembler.MethodEntry make = null;
        for (ClassAssembler.MethodEntry entry : methods) {
            if ("make".equals(entry.name)) make = entry;
        }
        assertNotNull(make);
        assertFalse(make.editable);
        assertNotNull(make.reason);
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
        URL url = temp.getRoot().toURI().toURL();
        try (URLClassLoader loader = new URLClassLoader(new URL[]{url},
                getClass().getClassLoader())) {
            return Class.forName("com.example.Sample", true, loader);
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

        MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL,
                "java/lang/Object", "<init>", "()V", false));
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        node.methods.add(init);

        MethodNode make = new MethodNode(Opcodes.ACC_PUBLIC, "make",
                "()Ljava/lang/Runnable;", null, null);
        make.instructions.add(new InvokeDynamicInsnNode("run", "()Ljava/lang/Runnable;",
                new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory",
                        "metafactory",
                        "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;"
                                + "Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;"
                                + "Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)"
                                + "Ljava/lang/invoke/CallSite;", false)));
        node.methods.add(make);

        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES
                | ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }
}
