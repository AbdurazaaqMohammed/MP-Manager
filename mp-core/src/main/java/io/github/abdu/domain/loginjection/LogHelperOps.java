package io.github.abdu.domain.loginjection;

import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.builder.BuilderInstruction;
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21c;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction22x;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction31c;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableTypeReference;
import java.util.ArrayList;
import java.util.List;
import io.github.abdu.domain.apk.LogFilterRules;
import io.github.abdu.domain.apk.LogInjectionRules;

// LogInjector typed call blocks, name formatting and the AutoLog helper class build. Bodies move verbatim from LogInjector.
public final class LogHelperOps {
    static List<BuilderInstruction> typedBlock(int tagRegister, String tag, String message,
                                                       LogInjector.TypedSource source, int locals, int extra) {
        boolean wide = LogClassPatchOps.isWideType(source.type());
        boolean object = source.type().startsWith("L") || source.type().startsWith("[");
        String helperName;
        String helperParam;
        if (wide) {
            helperName = "D".equals(source.type()) ? "x" : "j";
            helperParam = source.type();
        } else if (object) {
            helperName = "l";
            helperParam = "Ljava/lang/Object;";
        } else if ("F".equals(source.type())) {
            helperName = "f";
            helperParam = "F";
        } else {
            helperName = "i";
            helperParam = "I";
        }
        List<BuilderInstruction> block = new ArrayList<>(4);
        block.add(new BuilderInstruction31c(Opcode.CONST_STRING_JUMBO, tagRegister,
                new ImmutableStringReference(tag)));
        block.add(new BuilderInstruction31c(Opcode.CONST_STRING_JUMBO, tagRegister + 1,
                new ImmutableStringReference(message)));
        MethodReference reference = helperReference(helperName,
                List.of("Ljava/lang/String;", "Ljava/lang/String;", helperParam));
        int shifted = LogClassPatchOps.shiftRegister(source.register(), locals, extra);
        if (LogClassPatchOps.directFeasible(source, locals, extra)) {
            int[] registers = wide
                    ? new int[]{tagRegister, tagRegister + 1, shifted, shifted + 1}
                    : new int[]{tagRegister, tagRegister + 1, shifted};
            int[] padded = new int[5];
            System.arraycopy(registers, 0, padded, 0, registers.length);
            block.add(new BuilderInstruction35c(Opcode.INVOKE_STATIC, registers.length,
                    padded[0], padded[1], padded[2], padded[3], padded[4], reference));
        } else {
            int copyDest = tagRegister + 2;
            if (shifted != copyDest) {
                Opcode move = wide ? Opcode.MOVE_WIDE_FROM16
                        : object ? Opcode.MOVE_OBJECT_FROM16 : Opcode.MOVE_FROM16;
                block.add(new BuilderInstruction22x(move, copyDest, shifted));
            }
            block.add(new BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, tagRegister,
                    wide ? 4 : 3, reference));
        }
        return block;
    }

    static MethodReference helperReference(String name, List<String> params) {
        return new ImmutableMethodReference(LogInjector.HELPER_TYPE, name, params, "V");
    }

    static boolean isReturn(Opcode opcode) {
        return opcode == Opcode.RETURN || opcode == Opcode.RETURN_WIDE
                || opcode == Opcode.RETURN_OBJECT || opcode == Opcode.RETURN_VOID;
    }

    static boolean isFieldRead(Opcode opcode) {
        switch (opcode) {
            case IGET:
            case IGET_WIDE:
            case IGET_OBJECT:
            case IGET_BOOLEAN:
            case IGET_BYTE:
            case IGET_CHAR:
            case IGET_SHORT:
            case SGET:
            case SGET_WIDE:
            case SGET_OBJECT:
            case SGET_BOOLEAN:
            case SGET_BYTE:
            case SGET_CHAR:
            case SGET_SHORT:
                return true;
            default:
                return false;
        }
    }

    static boolean isFieldWrite(Opcode opcode) {
        switch (opcode) {
            case IPUT:
            case IPUT_WIDE:
            case IPUT_OBJECT:
            case IPUT_BOOLEAN:
            case IPUT_BYTE:
            case IPUT_CHAR:
            case IPUT_SHORT:
            case SPUT:
            case SPUT_WIDE:
            case SPUT_OBJECT:
            case SPUT_BOOLEAN:
            case SPUT_BYTE:
            case SPUT_CHAR:
            case SPUT_SHORT:
                return true;
            default:
                return false;
        }
    }

    static int parameterWords(List<String> paramTypes, boolean isStatic) {
        int words = isStatic ? 0 : 1;
        for (String type : paramTypes) words += typeWords(type);
        return words;
    }

    static int typeWords(String type) {
        return LogInjectionRules.defaultInstance.typeWords(type);
    }

    static String prettyOwner(String type) {
        return LogInjectionRules.defaultInstance.prettyOwner(type);
    }

    static String prettyType(String desc) {
        int arrays = 0;
        int i = 0;
        while (i < desc.length() && desc.charAt(i) == '[') {
            arrays++;
            i++;
        }
        String base;
        if (i < desc.length() && desc.charAt(i) == 'L' && desc.endsWith(";")) {
            base = desc.substring(i + 1, desc.length() - 1)
                    .replace('/', '.').replace('$', '.');
        } else if (i < desc.length()) {
            base = primitiveName(desc.charAt(i));
        } else {
            base = desc;
        }
        StringBuilder out = new StringBuilder(base);
        for (int a = 0; a < arrays; a++) out.append("[]");
        return out.toString();
    }

    static String logTag(String type) {
        return LogFilterRules.defaultInstance.logTag(type);
    }

    static String prettyParams(List<String> paramTypes) {
        List<String> out = new ArrayList<>(paramTypes.size());
        for (String type : paramTypes) out.add(prettyType(type));
        return String.join(", ", out);
    }

    static String primitiveName(char c) {
        return LogInjectionRules.defaultInstance.primitiveName(c);
    }

    /** Builds the AutoLog helper once per injection run; the level is baked in. */
    static ClassDef buildHelper(LogInjector.Options options) {
        String level = LogInjectOptionPathOps.logLevel(options.logLevel);
        List<Method> methods = new ArrayList<>();
        methods.add(helperConstructor());
        methods.add(helperEntry(level));
        methods.add(helperTyped("i", "I", level));
        methods.add(helperTyped("j", "J", level));
        methods.add(helperTyped("f", "F", level));
        methods.add(helperTyped("x", "D", level));
        methods.add(helperTyped("l", "Ljava/lang/Object;", level));
        return new ImmutableClassDef(LogInjector.HELPER_TYPE, 0x0011, "Ljava/lang/Object;",
                null, null, null, null, methods);
    }

    static ImmutableMethod helperConstructor() {
        MutableMethodImplementation impl = new MutableMethodImplementation(1);
        impl.addInstruction(new BuilderInstruction35c(Opcode.INVOKE_DIRECT, 1, 0, 0, 0, 0, 0,
                new ImmutableMethodReference("Ljava/lang/Object;", "<init>", List.of(), "V")));
        impl.addInstruction(new BuilderInstruction10x(Opcode.RETURN_VOID));
        return new ImmutableMethod(LogInjector.HELPER_TYPE, "<init>", List.of(), "V",
                0x0002 | 0x10000, null, null, impl);
    }

    static ImmutableMethod helperEntry(String level) {
        MutableMethodImplementation impl = new MutableMethodImplementation(2);
        impl.addInstruction(new BuilderInstruction35c(Opcode.INVOKE_STATIC, 2, 0, 1, 0, 0, 0,
                logReference(level)));
        impl.addInstruction(new BuilderInstruction10x(Opcode.RETURN_VOID));
        return helperMethod("d", List.of("Ljava/lang/String;", "Ljava/lang/String;"), 0x0009, impl);
    }

    static ImmutableMethod helperTyped(String name, String valueType, String level) {
        boolean wide = LogClassPatchOps.isWideType(valueType);
        int registers = 2 + (wide ? 4 : 3);
        int p0 = 2;
        int p1 = 3;
        int p2 = 4;
        MutableMethodImplementation impl = new MutableMethodImplementation(registers);
        impl.addInstruction(new BuilderInstruction21c(Opcode.NEW_INSTANCE, 0,
                new ImmutableTypeReference("Ljava/lang/StringBuilder;")));
        impl.addInstruction(new BuilderInstruction35c(Opcode.INVOKE_DIRECT, 1, 0, 0, 0, 0, 0,
                new ImmutableMethodReference("Ljava/lang/StringBuilder;", "<init>", List.of(), "V")));
        impl.addInstruction(new BuilderInstruction35c(Opcode.INVOKE_VIRTUAL, 2, 0, p1, 0, 0, 0,
                new ImmutableMethodReference("Ljava/lang/StringBuilder;", "append",
                        List.of("Ljava/lang/String;"), "Ljava/lang/StringBuilder;")));
        impl.addInstruction(new BuilderInstruction35c(Opcode.INVOKE_VIRTUAL, wide ? 3 : 2,
                0, p2, wide ? p2 + 1 : 0, 0, 0,
                new ImmutableMethodReference("Ljava/lang/StringBuilder;", "append",
                        List.of(valueType), "Ljava/lang/StringBuilder;")));
        impl.addInstruction(new BuilderInstruction35c(Opcode.INVOKE_VIRTUAL, 1, 0, 0, 0, 0, 0,
                new ImmutableMethodReference("Ljava/lang/StringBuilder;", "toString",
                        List.of(), "Ljava/lang/String;")));
        impl.addInstruction(new BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, 1));
        impl.addInstruction(new BuilderInstruction35c(Opcode.INVOKE_STATIC, 2, p0, 1, 0, 0, 0,
                logReference(level)));
        impl.addInstruction(new BuilderInstruction10x(Opcode.RETURN_VOID));
        return helperMethod(name,
                List.of("Ljava/lang/String;", "Ljava/lang/String;", valueType), 0x0009, impl);
    }

    static ImmutableMethod helperMethod(String name, List<String> params, int flags,
                                                MutableMethodImplementation impl) {
        List<ImmutableMethodParameter> parameters = new ArrayList<>(params.size());
        for (String param : params) {
            parameters.add(new ImmutableMethodParameter(param, null, null));
        }
        return new ImmutableMethod(LogInjector.HELPER_TYPE, name, parameters, "V", flags, null, null, impl);
    }

    static MethodReference logReference(String level) {
        return new ImmutableMethodReference("Landroid/util/Log;", level,
                List.of("Ljava/lang/String;", "Ljava/lang/String;"), "I");
    }
}
