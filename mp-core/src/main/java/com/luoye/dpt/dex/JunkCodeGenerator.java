package com.luoye.dpt.dex;

import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21c;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableDexFile;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableTypeReference;
import com.luoye.dpt.config.ShellConfig;
import com.luoye.dpt.util.LogUtils;
import com.luoye.dpt.util.StringUtils;

import java.io.File;
import java.io.IOException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Generates decoy classes that are merged into classes.dex.
 * Ported to dexlib2 so the processor does not need dexmaker.
 *
 * @author luoyesiqiu
 */
public class JunkCodeGenerator {
    private static final int MAX_GENERATE_COUNT = 100;
    private static final Set<String> classNameSet = new HashSet<>();
    private static final String JAVA_LANG_OBJECT = "Ljava/lang/Object;";
    private static final String JAVA_LANG_SYSTEM = "Ljava/lang/System;";
    private static final String JAVA_LANG_NPE = "Ljava/lang/NullPointerException;";

    private static final ImmutableMethodReference SYSTEM_EXIT = new ImmutableMethodReference(
            JAVA_LANG_SYSTEM, "exit", Collections.singletonList("I"), "V");
    private static final ImmutableMethodReference OBJECT_INIT = new ImmutableMethodReference(
            JAVA_LANG_OBJECT, "<init>", Collections.emptyList(), "V");
    private static final ImmutableMethodReference NPE_INIT = new ImmutableMethodReference(
            JAVA_LANG_NPE, "<init>", Collections.emptyList(), "V");

    private JunkCodeGenerator() {
    }

    private static MutableMethodImplementation buildExitImplementation(boolean returnVoid) {
        MutableMethodImplementation impl = new MutableMethodImplementation(2);
        impl.addInstruction(new BuilderInstruction11n(Opcode.CONST_4, 0, 0));
        impl.addInstruction(new BuilderInstruction35c(Opcode.INVOKE_STATIC, 1, 0, 0, 0, 0, 0, SYSTEM_EXIT));
        if (returnVoid) {
            impl.addInstruction(new BuilderInstruction10x(Opcode.RETURN_VOID));
        } else {
            // System.exit never returns, but the verifier needs a return at the end.
            impl.addInstruction(new BuilderInstruction10x(Opcode.RETURN_VOID));
        }
        return impl;
    }

    private static MutableMethodImplementation buildThrowImplementation() {
        MutableMethodImplementation impl = new MutableMethodImplementation(2);
        impl.addInstruction(new BuilderInstruction21c(Opcode.NEW_INSTANCE, 0,
                new ImmutableTypeReference(JAVA_LANG_NPE)));
        impl.addInstruction(new BuilderInstruction35c(Opcode.INVOKE_DIRECT, 1, 0, 0, 0, 0, 0, NPE_INIT));
        impl.addInstruction(new BuilderInstruction11x(Opcode.THROW, 0));
        return impl;
    }

    private static MutableMethodImplementation buildCtorImplementation() {
        MutableMethodImplementation impl = new MutableMethodImplementation(2);
        impl.addInstruction(new BuilderInstruction35c(Opcode.INVOKE_DIRECT, 1, 0, 0, 0, 0, 0, OBJECT_INIT));
        impl.addInstruction(new BuilderInstruction11n(Opcode.CONST_4, 0, 0));
        impl.addInstruction(new BuilderInstruction35c(Opcode.INVOKE_STATIC, 1, 0, 0, 0, 0, 0, SYSTEM_EXIT));
        impl.addInstruction(new BuilderInstruction10x(Opcode.RETURN_VOID));
        return impl;
    }

    private static String generateJunkClassBaseName() {
        return String.format(Locale.US, "%s/%s/%s",
                StringUtils.generateIdentifier(3),
                StringUtils.generateIdentifier(3),
                StringUtils.generateIdentifier(3));
    }

    private static String generateBaseClassName(String baseClassName) {
        return String.format(Locale.US, "L%s;", baseClassName);
    }

    private static String generateClassName(String baseClassName) {
        SecureRandom secureRandom = new SecureRandom();
        int number = Math.abs(secureRandom.nextInt() % (MAX_GENERATE_COUNT * 10));
        return String.format(Locale.US, "L%s%d;", baseClassName, number);
    }

    public static void generateJunkCodeDex(File file) throws IOException {
        SecureRandom secureRandom = new SecureRandom();
        final int generateClassCount = secureRandom.nextInt(MAX_GENERATE_COUNT / 2)
                + (MAX_GENERATE_COUNT / 2);

        String baseClassName = generateJunkClassBaseName();
        ShellConfig.getInstance().setJunkClassName(baseClassName);

        List<com.android.tools.smali.dexlib2.iface.ClassDef> classes = new ArrayList<>();
        int publicFlag = AccessFlags.PUBLIC.getValue();
        for (int i = 0; i < generateClassCount; i++) {
            String className;
            if (i == 0) {
                className = generateBaseClassName(baseClassName);
            } else {
                do {
                    className = generateClassName(baseClassName);
                } while (!classNameSet.add(className));
            }

            List<com.android.tools.smali.dexlib2.iface.Method> methods = new ArrayList<>();
            methods.add(new ImmutableMethod(className, "<clinit>", Collections.emptyList(), "V",
                    publicFlag | AccessFlags.STATIC.getValue() | AccessFlags.CONSTRUCTOR.getValue(),
                    null, null, buildExitImplementation(false)));
            methods.add(new ImmutableMethod(className, "<init>", Collections.emptyList(), "V",
                    publicFlag | AccessFlags.CONSTRUCTOR.getValue(), null, null,
                    buildCtorImplementation()));

            int methodCount = secureRandom.nextInt(2) + 2;
            for (int j = 0; j < methodCount; j++) {
                String methodName = StringUtils.generateIdentifier(3);
                methods.add(new ImmutableMethod(className, methodName,
                        Collections.emptyList(), "V", publicFlag, null, null,
                        j % 2 == 0 ? buildExitImplementation(true) : buildThrowImplementation()));
            }

            classes.add(new ImmutableClassDef(className, publicFlag, JAVA_LANG_OBJECT,
                    null, null, null, null, methods));
        }

        ImmutableDexFile dexFile = new ImmutableDexFile(Opcodes.getDefault(), classes);
        DexFileFactory.writeDexFile(file.getAbsolutePath(), dexFile);
        LogUtils.info("generated junk class count: %d", generateClassCount);
    }
}
