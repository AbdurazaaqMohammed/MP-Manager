package io.github.abdurazaaqmohammed.domain.privacy;

import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21c;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction;
import com.android.tools.smali.dexlib2.iface.reference.FieldReference;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableFieldReference;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import io.github.abdurazaaqmohammed.domain.privacy.PrivacyBytecodeEngine;
import io.github.abdurazaaqmohammed.domain.privacy.PrivacyStats;

/**
 * Heuristics and bytecode transformation rules for Module B: Generative AI & Assistant Nullification.
 * <p>
 * Handles:
 * 1. Universal Boolean eligibility stubs (isEligible, isEnabled, supportsAssistant, getSupportsAssistant,
 *    isAiEnabled, isRufusEnabled) on AI controller/manager classes.
 * 2. Object eligibility stubs for Amazon SavX (evaluateEligibility() -> NOT_ELIGIBLE), only when the
 *    target class actually declares that static field (see savxNotEligibleFieldPresent).
 * 3. UI tab and activity ingress neutralization (BottomTabsBarSavXController, Rufus ingress points).
 * <p>Experiment-name forcing ("C"/false by method-name regex) is intentionally absent: eligibility
 * stubbing above is the AI mechanism, and reachability never gates a patch.</p>
 */
public final class AiBytecodeRules {

    private AiBytecodeRules() {}

    public static final String SAVX_ELIGIBILITY_STATE_CLASS =
            "Lcom/amazon/mShop/savX/manager/eligibility/SavXEligibilityState;";

    public static final Pattern AI_CONTROLLER_CLASS_PATTERN = Pattern.compile(
            ".*(savx|rufus|assistant|sparky|copilot|genai|ai_?chat|userfeaturemanager).*",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern EXCLUDED_SYSTEM_ASSISTANT_PATTERN = Pattern.compile(
            ".*(setupassistant|autofillassistant|migrationassistant|accessibilityassistant).*",
            Pattern.CASE_INSENSITIVE
    );

    public static final Pattern TAB_INGRESS_CLASS_PATTERN = Pattern.compile(
            ".*(BottomTabsBarSavXController|SavXTabBar|RufusTab|RufusIngress).*",
            Pattern.CASE_INSENSITIVE
    );

    public static final Pattern TAB_INGRESS_METHOD_PATTERN = Pattern.compile(
            "(?i).*(selectRufusTab.*|showRufusIngress.*).*"
    );

    private static final Set<String> UNIVERSAL_BOOLEAN_ELIGIBILITY_METHODS = new HashSet<>(Arrays.asList(
            "isEligible", "isEnabled", "supportsAssistant", "getSupportsAssistant", "isAiEnabled", "isRufusEnabled"
    ));

    private static final Set<String> ASSISTANT_SPECIFIC_BOOLEAN_METHODS = new HashSet<>(Arrays.asList(
            "supportsAssistant", "getSupportsAssistant", "isAiEnabled", "isRufusEnabled"
    ));

    /**
     * Checks if a class descriptor or name represents an AI controller or manager class.
     */
    public static boolean isAiControllerClass(String classType) {
        if (classType == null) return false;
        if (classType.contains("SavXEligibilityState") || classType.endsWith("State;") || classType.endsWith("Status;")) {
            return false;
        }
        if (EXCLUDED_SYSTEM_ASSISTANT_PATTERN.matcher(classType).matches()) {
            return false;
        }
        return AI_CONTROLLER_CLASS_PATTERN.matcher(classType).matches();
    }

    /**
     * Checks if a ClassDef represents an AI controller, examining type or defined AI methods.
     */
    public static boolean isAiControllerClass(ClassDef classDef) {
        if (classDef == null) return false;
        if ((classDef.getAccessFlags() & (AccessFlags.ENUM.getValue() | AccessFlags.INTERFACE.getValue())) != 0) {
            return false;
        }
        if ("Ljava/lang/Enum;".equals(classDef.getSuperclass())) return false;
        if (isAiControllerClass(classDef.getType())) return true;
        for (Method m : classDef.getMethods()) {
            String name = m.getName();
            if (ASSISTANT_SPECIFIC_BOOLEAN_METHODS.contains(name)
                    || isSavXEligibilityReturn(m.getReturnType())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Checks if a return type descriptor represents SavXEligibilityState.
     */
    public static boolean isSavXEligibilityReturn(String returnType) {
        if (returnType == null || returnType.startsWith("[")) return false;
        String norm = PrivacyBytecodeEngine.normalizeClassType(returnType);
        return SAVX_ELIGIBILITY_STATE_CLASS.equals(norm);
    }

    /**
     * Determines whether a method is an AI eligibility method on an AI controller class.
     */
    public static boolean isEligibilityMethod(Method method, boolean isAiClass) {
        if (method == null) return false;
        String name = method.getName();
        if ("<init>".equals(name) || "<clinit>".equals(name) || "values".equals(name) || "valueOf".equals(name) || name.startsWith("$")) return false;

        String returnType = method.getReturnType();
        if (returnType == null || returnType.startsWith("[")) return false;

        // 1. Amazon SavX evaluateEligibility() -> SavXEligibilityState
        if (isSavXEligibilityReturn(returnType)) {
            if (isAiClass || "evaluateEligibility".equals(name) || name.toLowerCase().contains("eligib")) {
                return true;
            }
        }

        // 2. Universal Boolean eligibility methods returning 'Z'
        if ("Z".equals(returnType)) {
            if (ASSISTANT_SPECIFIC_BOOLEAN_METHODS.contains(name)) {
                return true;
            }
            if (UNIVERSAL_BOOLEAN_ELIGIBILITY_METHODS.contains(name) && isAiClass) {
                return true;
            }
        }

        return false;
    }

    /**
     * Determines whether a method is an AI eligibility method given the class descriptor.
     */
    public static boolean isEligibilityMethod(Method method, String classType) {
        return isEligibilityMethod(method, isAiControllerClass(classType));
    }

    /**
     * Stubs an AI eligibility method to return false (for boolean) or NOT_ELIGIBLE (for SavX).
     * The SavX sget stub is only emitted when {@code savxNotEligibleFieldPresent} is true, i.e. some
     * ClassDef in dex declares {@code SavXEligibilityState.NOT_ELIGIBLE} with its own type; without
     * that field the sget would reference a missing field and fail verification at runtime.
     */
    public static Method nullifyEligibilityMethod(Method method, PrivacyStats stats, boolean isAiClass, boolean savxNotEligibleFieldPresent) {
        if (method == null) return null;
        if (method.getImplementation() == null
                || (method.getAccessFlags() & (AccessFlags.ABSTRACT.getValue() | AccessFlags.NATIVE.getValue())) != 0) {
            return method;
        }
        if (!isEligibilityMethod(method, isAiClass)) {
            return method;
        }
        if (isSavXEligibilityReturn(method.getReturnType()) && !savxNotEligibleFieldPresent) {
            return method;
        }

        String returnType = method.getReturnType();
        boolean isWide = "J".equals(returnType) || "D".equals(returnType);
        int requiredLocals = isWide ? 2 : 1;
        int paramRegs = computeParameterRegisters(method);
        int origRegs = method.getImplementation() != null ? method.getImplementation().getRegisterCount() : 0;
        int regCount = Math.max(paramRegs + requiredLocals, origRegs);

        MutableMethodImplementation newImpl = new MutableMethodImplementation(regCount);

        if (isSavXEligibilityReturn(returnType)) {
            String enumClass = (returnType.startsWith("L") && returnType.endsWith(";") && !returnType.startsWith("["))
                    ? returnType
                    : SAVX_ELIGIBILITY_STATE_CLASS;
            FieldReference fieldRef = new ImmutableFieldReference(
                    enumClass,
                    "NOT_ELIGIBLE",
                    enumClass
            );
            newImpl.addInstruction(new BuilderInstruction21c(Opcode.SGET_OBJECT, 0, fieldRef));
            newImpl.addInstruction(new BuilderInstruction11x(Opcode.RETURN_OBJECT, 0));
        } else {
            // Boolean stub: const/4 v0, 0 -> return v0
            newImpl.addInstruction(PrivacyBytecodeEngine.createConstInt(0, 0));
            newImpl.addInstruction(new BuilderInstruction11x(Opcode.RETURN, 0));
        }

        if (stats != null) {
            stats.aiEligibilityManagersStubbed++;
        }

        int flags = method.getAccessFlags() & ~(AccessFlags.ABSTRACT.getValue() | AccessFlags.NATIVE.getValue());
        return new ImmutableMethod(
                method.getDefiningClass(),
                method.getName(),
                method.getParameters(),
                method.getReturnType(),
                flags,
                method.getAnnotations(),
                method.getHiddenApiRestrictions(),
                newImpl
        );
    }

    /**
     * Overload deriving the AI-class flag from the defining class. The SavX field is assumed
     * absent, so SavX-returning methods are left untouched by this overload.
     */
    public static Method nullifyEligibilityMethod(Method method, PrivacyStats stats) {
        return nullifyEligibilityMethod(method, stats, isAiControllerClass(method != null ? method.getDefiningClass() : null), false);
    }

    /**
     * Checks if a class is an AI UI tab or ingress controller.
     */
    public static boolean isTabIngressClass(String classType) {
        if (classType == null) return false;
        return TAB_INGRESS_CLASS_PATTERN.matcher(classType).matches();
    }

    /**
     * Checks if a method is a UI tab or ingress trigger.
     */
    public static boolean isTabIngressMethod(Method method, String classType) {
        if (method == null) return false;
        String name = method.getName();
        if ("<init>".equals(name) || "<clinit>".equals(name)) return false;

        // Restrict tab ingress neutralization to void and primitive returns to avoid NPE on objects
        String returnType = method.getReturnType();
        if (returnType == null || returnType.startsWith("L") || returnType.startsWith("[")) {
            return false;
        }

        if (TAB_INGRESS_METHOD_PATTERN.matcher(name).matches()) {
            return true;
        }

        if (isTabIngressClass(classType)) {
            return name.startsWith("selectRufus")
                    || name.startsWith("showRufus")
                    || name.startsWith("populateRufus")
                    || name.contains("RufusTab");
        }

        return false;
    }

    /**
     * Neutralizes a tab ingress or activity ingress method to a safe no-op return.
     */
    public static Method nullifyTabIngressMethod(Method method, PrivacyStats stats) {
        if (method == null) return null;
        if (method.getImplementation() == null
                || (method.getAccessFlags() & (AccessFlags.ABSTRACT.getValue() | AccessFlags.NATIVE.getValue())) != 0) {
            return method;
        }
        if (!isTabIngressMethod(method, method.getDefiningClass())) {
            return method;
        }

        String returnType = method.getReturnType();
        boolean isWide = "J".equals(returnType) || "D".equals(returnType);
        int requiredLocals = isWide ? 2 : 1;
        int paramRegs = computeParameterRegisters(method);
        int origRegs = method.getImplementation() != null ? method.getImplementation().getRegisterCount() : 0;
        int regCount = Math.max(paramRegs + requiredLocals, origRegs);

        MutableMethodImplementation newImpl = new MutableMethodImplementation(regCount);

        if ("V".equals(returnType)) {
            newImpl.addInstruction(new BuilderInstruction10x(Opcode.RETURN_VOID));
        } else if ("Z".equals(returnType) || "B".equals(returnType) || "C".equals(returnType)
                || "S".equals(returnType) || "I".equals(returnType) || "F".equals(returnType)) {
            newImpl.addInstruction(PrivacyBytecodeEngine.createConstInt(0, 0));
            newImpl.addInstruction(new BuilderInstruction11x(Opcode.RETURN, 0));
        } else if ("J".equals(returnType) || "D".equals(returnType)) {
            newImpl.addInstruction(PrivacyBytecodeEngine.createConstWide(0, 0L));
            newImpl.addInstruction(new BuilderInstruction11x(Opcode.RETURN_WIDE, 0));
        } else {
            // Complex object or unsupported type - do not mutate to avoid NPE / VerifyError
            return method;
        }

        if (stats != null) {
            stats.aiTabIngressNeutralized++;
        }

        int flags = method.getAccessFlags() & ~(AccessFlags.ABSTRACT.getValue() | AccessFlags.NATIVE.getValue());
        return new ImmutableMethod(
                method.getDefiningClass(),
                method.getName(),
                method.getParameters(),
                method.getReturnType(),
                flags,
                method.getAnnotations(),
                method.getHiddenApiRestrictions(),
                newImpl
        );
    }

    // --- Helper Utilities ---

    public static int computeParameterRegisters(Method method) {
        if (method == null) return 0;
        int count = 0;
        if ((method.getAccessFlags() & AccessFlags.STATIC.getValue()) == 0) {
            count += 1; // 'this' register
        }
        List<? extends CharSequence> params = method.getParameters();
        if (params != null) {
            for (CharSequence param : params) {
                String type = param.toString();
                if ("J".equals(type) || "D".equals(type)) {
                    count += 2;
                } else {
                    count += 1;
                }
            }
        }
        return count;
    }

    public static List<Integer> getArgumentRegisters(Instruction inst) {
        List<Integer> regs = new ArrayList<>();
        if (inst instanceof FiveRegisterInstruction) {
            FiveRegisterInstruction fri = (FiveRegisterInstruction) inst;
            int count = fri.getRegisterCount();
            if (count > 0) regs.add(fri.getRegisterC());
            if (count > 1) regs.add(fri.getRegisterD());
            if (count > 2) regs.add(fri.getRegisterE());
            if (count > 3) regs.add(fri.getRegisterF());
            if (count > 4) regs.add(fri.getRegisterG());
        } else if (inst instanceof RegisterRangeInstruction) {
            RegisterRangeInstruction rri = (RegisterRangeInstruction) inst;
            int start = rri.getStartRegister();
            int count = rri.getRegisterCount();
            for (int i = 0; i < count; i++) {
                regs.add(start + i);
            }
        }
        return regs;
    }

}
