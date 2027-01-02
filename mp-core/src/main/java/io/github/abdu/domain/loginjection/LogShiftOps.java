package io.github.abdu.domain.loginjection;

import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.builder.BuilderDebugItem;
import com.android.tools.smali.dexlib2.builder.BuilderInstruction;
import com.android.tools.smali.dexlib2.builder.MethodLocation;
import com.android.tools.smali.dexlib2.builder.debug.BuilderEndLocal;
import com.android.tools.smali.dexlib2.builder.debug.BuilderRestartLocal;
import com.android.tools.smali.dexlib2.builder.debug.BuilderStartLocal;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderArrayPayload;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10t;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction12x;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction20bc;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction20t;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21c;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21ih;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21lh;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21s;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21t;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction22b;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction22c;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction22cs;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction22s;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction22t;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction22x;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction23x;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction30t;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction31c;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction31i;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction31t;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction32x;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35mi;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35ms;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rmi;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rms;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction45cc;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction4rcc;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction51l;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderPackedSwitchPayload;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderSparseSwitchPayload;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

// LogInjector register shifting, operand tests and debug local shifting. Bodies move verbatim from LogInjector.
public final class LogShiftOps {
    /** Returns a shifted/widened replacement, or null when the instruction is unchanged. */
    static BuilderInstruction shiftInstruction(BuilderInstruction instruction, int locals, int extra) {
        Opcode opcode = instruction.getOpcode();
        if (instruction instanceof BuilderPackedSwitchPayload
                || instruction instanceof BuilderSparseSwitchPayload
                || instruction instanceof BuilderArrayPayload
                || instruction instanceof BuilderInstruction10t
                || instruction instanceof BuilderInstruction10x
                || instruction instanceof BuilderInstruction20bc
                || instruction instanceof BuilderInstruction20t
                || instruction instanceof BuilderInstruction30t) {
            return null;
        }
        if (instruction instanceof BuilderInstruction11n) {
            BuilderInstruction11n original = (BuilderInstruction11n) instruction;
            int a = original.getRegisterA();
            if (a < locals) return null;
            int shifted = a + extra;
            if (shifted <= 15) return new BuilderInstruction11n(opcode, shifted, original.getNarrowLiteral());
            if (shifted > 255) throw new LogInjector.SkipMethod(v255Reason());
            if (opcode != Opcode.CONST_4) throw new LogInjector.SkipMethod(v15Reason());
            return new BuilderInstruction21s(Opcode.CONST_16, shifted, original.getNarrowLiteral());
        }
        if (instruction instanceof BuilderInstruction11x) {
            BuilderInstruction11x original = (BuilderInstruction11x) instruction;
            int a = original.getRegisterA();
            if (a < locals) return null;
            int shifted = a + extra;
            if (shifted > 255) throw new LogInjector.SkipMethod(v255Reason());
            return new BuilderInstruction11x(opcode, shifted);
        }
        if (instruction instanceof BuilderInstruction12x) {
            BuilderInstruction12x original = (BuilderInstruction12x) instruction;
            if (original.getRegisterA() < locals && original.getRegisterB() < locals) return null;
            int a = LogClassPatchOps.shiftRegister(original.getRegisterA(), locals, extra);
            int b = LogClassPatchOps.shiftRegister(original.getRegisterB(), locals, extra);
            if (a <= 15 && b <= 15) return new BuilderInstruction12x(opcode, a, b);
            Opcode widened;
            switch (opcode) {
                case MOVE: widened = Opcode.MOVE_FROM16; break;
                case MOVE_WIDE: widened = Opcode.MOVE_WIDE_FROM16; break;
                case MOVE_OBJECT: widened = Opcode.MOVE_OBJECT_FROM16; break;
                default: throw new LogInjector.SkipMethod(v15Reason());
            }
            if (a > 255) throw new LogInjector.SkipMethod(v255Reason());
            return new BuilderInstruction22x(widened, a, b);
        }
        if (instruction instanceof BuilderInstruction21c) {
            BuilderInstruction21c original = (BuilderInstruction21c) instruction;
            int a = original.getRegisterA();
            if (a < locals) return null;
            int shifted = a + extra;
            if (shifted > 255) throw new LogInjector.SkipMethod(v255Reason());
            return new BuilderInstruction21c(opcode, shifted, original.getReference());
        }
        if (instruction instanceof BuilderInstruction21ih) {
            BuilderInstruction21ih original = (BuilderInstruction21ih) instruction;
            int a = original.getRegisterA();
            if (a < locals) return null;
            int shifted = a + extra;
            if (shifted > 255) throw new LogInjector.SkipMethod(v255Reason());
            return new BuilderInstruction21ih(opcode, shifted, original.getNarrowLiteral());
        }
        if (instruction instanceof BuilderInstruction21lh) {
            BuilderInstruction21lh original = (BuilderInstruction21lh) instruction;
            int a = original.getRegisterA();
            if (a < locals) return null;
            int shifted = a + extra;
            if (shifted > 255) throw new LogInjector.SkipMethod(v255Reason());
            return new BuilderInstruction21lh(opcode, shifted, original.getWideLiteral());
        }
        if (instruction instanceof BuilderInstruction21s) {
            BuilderInstruction21s original = (BuilderInstruction21s) instruction;
            int a = original.getRegisterA();
            if (a < locals) return null;
            int shifted = a + extra;
            if (shifted > 255) throw new LogInjector.SkipMethod(v255Reason());
            return new BuilderInstruction21s(opcode, shifted, original.getNarrowLiteral());
        }
        if (instruction instanceof BuilderInstruction51l) {
            BuilderInstruction51l original = (BuilderInstruction51l) instruction;
            int a = original.getRegisterA();
            if (a < locals) return null;
            int shifted = a + extra;
            if (shifted > 255) throw new LogInjector.SkipMethod(v255Reason());
            return new BuilderInstruction51l(opcode, shifted, original.getWideLiteral());
        }
        if (instruction instanceof BuilderInstruction21t) {
            BuilderInstruction21t original = (BuilderInstruction21t) instruction;
            int a = original.getRegisterA();
            if (a < locals) return null;
            int shifted = a + extra;
            if (shifted > 255) throw new LogInjector.SkipMethod(v255Reason());
            return new BuilderInstruction21t(opcode, shifted, original.getTarget());
        }
        if (instruction instanceof BuilderInstruction22t) {
            BuilderInstruction22t original = (BuilderInstruction22t) instruction;
            if (original.getRegisterA() < locals && original.getRegisterB() < locals) return null;
            int a = LogClassPatchOps.shiftRegister(original.getRegisterA(), locals, extra);
            int b = LogClassPatchOps.shiftRegister(original.getRegisterB(), locals, extra);
            if (a > 15 || b > 15) throw new LogInjector.SkipMethod(v15Reason());
            return new BuilderInstruction22t(opcode, a, b, original.getTarget());
        }
        if (instruction instanceof BuilderInstruction22b) {
            BuilderInstruction22b original = (BuilderInstruction22b) instruction;
            if (original.getRegisterA() < locals && original.getRegisterB() < locals) return null;
            int a = LogClassPatchOps.shiftRegister(original.getRegisterA(), locals, extra);
            int b = LogClassPatchOps.shiftRegister(original.getRegisterB(), locals, extra);
            if (a > 255 || b > 255) throw new LogInjector.SkipMethod(v255Reason());
            return new BuilderInstruction22b(opcode, a, b, original.getNarrowLiteral());
        }
        if (instruction instanceof BuilderInstruction22s) {
            BuilderInstruction22s original = (BuilderInstruction22s) instruction;
            if (original.getRegisterA() < locals && original.getRegisterB() < locals) return null;
            int a = LogClassPatchOps.shiftRegister(original.getRegisterA(), locals, extra);
            int b = LogClassPatchOps.shiftRegister(original.getRegisterB(), locals, extra);
            if (a > 15 || b > 15) throw new LogInjector.SkipMethod(v15Reason());
            return new BuilderInstruction22s(opcode, a, b, original.getNarrowLiteral());
        }
        if (instruction instanceof BuilderInstruction22c) {
            BuilderInstruction22c original = (BuilderInstruction22c) instruction;
            if (original.getRegisterA() < locals && original.getRegisterB() < locals) return null;
            int a = LogClassPatchOps.shiftRegister(original.getRegisterA(), locals, extra);
            int b = LogClassPatchOps.shiftRegister(original.getRegisterB(), locals, extra);
            if (a > 15 || b > 15) throw new LogInjector.SkipMethod(v15Reason());
            return new BuilderInstruction22c(opcode, a, b, original.getReference());
        }
        if (instruction instanceof BuilderInstruction22cs) {
            BuilderInstruction22cs original = (BuilderInstruction22cs) instruction;
            if (original.getRegisterA() < locals && original.getRegisterB() < locals) return null;
            int a = LogClassPatchOps.shiftRegister(original.getRegisterA(), locals, extra);
            int b = LogClassPatchOps.shiftRegister(original.getRegisterB(), locals, extra);
            if (a > 15 || b > 15) throw new LogInjector.SkipMethod(v15Reason());
            return new BuilderInstruction22cs(opcode, a, b, original.getFieldOffset());
        }
        if (instruction instanceof BuilderInstruction22x) {
            BuilderInstruction22x original = (BuilderInstruction22x) instruction;
            if (original.getRegisterA() < locals && original.getRegisterB() < locals) return null;
            int a = LogClassPatchOps.shiftRegister(original.getRegisterA(), locals, extra);
            int b = LogClassPatchOps.shiftRegister(original.getRegisterB(), locals, extra);
            if (a > 255) throw new LogInjector.SkipMethod(v255Reason());
            if (b > 0xFFFF) throw new LogInjector.SkipMethod(shortReason());
            return new BuilderInstruction22x(opcode, a, b);
        }
        if (instruction instanceof BuilderInstruction23x) {
            BuilderInstruction23x original = (BuilderInstruction23x) instruction;
            if (original.getRegisterA() < locals && original.getRegisterB() < locals
                    && original.getRegisterC() < locals) return null;
            int a = LogClassPatchOps.shiftRegister(original.getRegisterA(), locals, extra);
            int b = LogClassPatchOps.shiftRegister(original.getRegisterB(), locals, extra);
            int c = LogClassPatchOps.shiftRegister(original.getRegisterC(), locals, extra);
            if (a > 255 || b > 255 || c > 255) throw new LogInjector.SkipMethod(v255Reason());
            return new BuilderInstruction23x(opcode, a, b, c);
        }
        if (instruction instanceof BuilderInstruction31c) {
            BuilderInstruction31c original = (BuilderInstruction31c) instruction;
            int a = original.getRegisterA();
            if (a < locals) return null;
            int shifted = a + extra;
            if (shifted > 255) throw new LogInjector.SkipMethod(v255Reason());
            return new BuilderInstruction31c(opcode, shifted, original.getReference());
        }
        if (instruction instanceof BuilderInstruction31i) {
            BuilderInstruction31i original = (BuilderInstruction31i) instruction;
            int a = original.getRegisterA();
            if (a < locals) return null;
            int shifted = a + extra;
            if (shifted > 255) throw new LogInjector.SkipMethod(v255Reason());
            return new BuilderInstruction31i(opcode, shifted, original.getNarrowLiteral());
        }
        if (instruction instanceof BuilderInstruction31t) {
            BuilderInstruction31t original = (BuilderInstruction31t) instruction;
            int a = original.getRegisterA();
            if (a < locals) return null;
            int shifted = a + extra;
            if (shifted > 255) throw new LogInjector.SkipMethod(v255Reason());
            return new BuilderInstruction31t(opcode, shifted, original.getTarget());
        }
        if (instruction instanceof BuilderInstruction32x) {
            BuilderInstruction32x original = (BuilderInstruction32x) instruction;
            if (original.getRegisterA() < locals && original.getRegisterB() < locals) return null;
            int a = LogClassPatchOps.shiftRegister(original.getRegisterA(), locals, extra);
            int b = LogClassPatchOps.shiftRegister(original.getRegisterB(), locals, extra);
            if (a > 0xFFFF || b > 0xFFFF) throw new LogInjector.SkipMethod(shortReason());
            return new BuilderInstruction32x(opcode, a, b);
        }
        if (instruction instanceof BuilderInstruction35c) {
            BuilderInstruction35c original = (BuilderInstruction35c) instruction;
            int[] regs = {original.getRegisterC(), original.getRegisterD(), original.getRegisterE(),
                    original.getRegisterF(), original.getRegisterG()};
            int[] shifted = shiftedUsed(regs, original.getRegisterCount(), locals, extra);
            if (shifted == null) return null;
            if (fitsNibbles(regs, shifted, original.getRegisterCount())) {
                return new BuilderInstruction35c(opcode, original.getRegisterCount(),
                        regs[0], regs[1], regs[2], regs[3], regs[4], original.getReference());
            }
            Opcode rangeOpcode = rangeOpcode(opcode);
            if (rangeOpcode != null && isConsecutive(shifted, original.getRegisterCount())) {
                return new BuilderInstruction3rc(rangeOpcode, shifted[0],
                        original.getRegisterCount(), original.getReference());
            }
            throw new LogInjector.SkipMethod(v15Reason());
        }
        if (instruction instanceof BuilderInstruction35mi) {
            BuilderInstruction35mi original = (BuilderInstruction35mi) instruction;
            int[] regs = {original.getRegisterC(), original.getRegisterD(), original.getRegisterE(),
                    original.getRegisterF(), original.getRegisterG()};
            int[] shifted = shiftedUsed(regs, original.getRegisterCount(), locals, extra);
            if (shifted == null) return null;
            if (!fitsNibbles(regs, shifted, original.getRegisterCount())) throw new LogInjector.SkipMethod(v15Reason());
            return new BuilderInstruction35mi(opcode, original.getRegisterCount(),
                    regs[0], regs[1], regs[2], regs[3], regs[4], original.getInlineIndex());
        }
        if (instruction instanceof BuilderInstruction35ms) {
            BuilderInstruction35ms original = (BuilderInstruction35ms) instruction;
            int[] regs = {original.getRegisterC(), original.getRegisterD(), original.getRegisterE(),
                    original.getRegisterF(), original.getRegisterG()};
            int[] shifted = shiftedUsed(regs, original.getRegisterCount(), locals, extra);
            if (shifted == null) return null;
            if (!fitsNibbles(regs, shifted, original.getRegisterCount())) throw new LogInjector.SkipMethod(v15Reason());
            return new BuilderInstruction35ms(opcode, original.getRegisterCount(),
                    regs[0], regs[1], regs[2], regs[3], regs[4], original.getVtableIndex());
        }
        if (instruction instanceof BuilderInstruction45cc) {
            BuilderInstruction45cc original = (BuilderInstruction45cc) instruction;
            int[] regs = {original.getRegisterC(), original.getRegisterD(), original.getRegisterE(),
                    original.getRegisterF(), original.getRegisterG()};
            int[] shifted = shiftedUsed(regs, original.getRegisterCount(), locals, extra);
            if (shifted == null) return null;
            if (fitsNibbles(regs, shifted, original.getRegisterCount())) {
                return new BuilderInstruction45cc(opcode, original.getRegisterCount(),
                        regs[0], regs[1], regs[2], regs[3], regs[4],
                        original.getReference(), original.getReference2());
            }
            if (opcode == Opcode.INVOKE_POLYMORPHIC && isConsecutive(shifted, original.getRegisterCount())) {
                return new BuilderInstruction4rcc(Opcode.INVOKE_POLYMORPHIC_RANGE, shifted[0],
                        original.getRegisterCount(), original.getReference(), original.getReference2());
            }
            throw new LogInjector.SkipMethod(v15Reason());
        }
        if (instruction instanceof BuilderInstruction3rc) {
            BuilderInstruction3rc original = (BuilderInstruction3rc) instruction;
            int start = shiftRangeStart(original.getStartRegister(), original.getRegisterCount(), locals, extra);
            if (start < 0) return null;
            return new BuilderInstruction3rc(opcode, start, original.getRegisterCount(), original.getReference());
        }
        if (instruction instanceof BuilderInstruction3rmi) {
            BuilderInstruction3rmi original = (BuilderInstruction3rmi) instruction;
            int start = shiftRangeStart(original.getStartRegister(), original.getRegisterCount(), locals, extra);
            if (start < 0) return null;
            return new BuilderInstruction3rmi(opcode, start, original.getRegisterCount(), original.getInlineIndex());
        }
        if (instruction instanceof BuilderInstruction3rms) {
            BuilderInstruction3rms original = (BuilderInstruction3rms) instruction;
            int start = shiftRangeStart(original.getStartRegister(), original.getRegisterCount(), locals, extra);
            if (start < 0) return null;
            return new BuilderInstruction3rms(opcode, start, original.getRegisterCount(), original.getVtableIndex());
        }
        if (instruction instanceof BuilderInstruction4rcc) {
            BuilderInstruction4rcc original = (BuilderInstruction4rcc) instruction;
            int start = shiftRangeStart(original.getStartRegister(), original.getRegisterCount(), locals, extra);
            if (start < 0) return null;
            return new BuilderInstruction4rcc(opcode, start, original.getRegisterCount(),
                    original.getReference(), original.getReference2());
        }
        if (usesRegisterAtLeast(instruction, locals)) {
            throw new LogInjector.SkipMethod("unsupported instruction format for register shifting");
        }
        return null;
    }

    /** Shifts the used operands in place; returns null when nothing moved. */
    static int[] shiftedUsed(int[] regs, int count, int locals, int extra) {
        boolean changed = false;
        for (int i = 0; i < count; i++) {
            if (regs[i] >= locals) changed = true;
        }
        if (!changed) return null;
        int[] shifted = regs.clone();
        for (int i = 0; i < count; i++) shifted[i] = LogClassPatchOps.shiftRegister(regs[i], locals, extra);
        return shifted;
    }

    static boolean fitsNibbles(int[] regs, int[] shifted, int count) {
        for (int i = 0; i < count; i++) {
            if (shifted[i] > 15) return false;
        }
        System.arraycopy(shifted, 0, regs, 0, count);
        return true;
    }

    static boolean isConsecutive(int[] shifted, int count) {
        for (int i = 1; i < count; i++) {
            if (shifted[i] != shifted[i - 1] + 1) return false;
        }
        return true;
    }

    static Opcode rangeOpcode(Opcode opcode) {
        switch (opcode) {
            case INVOKE_VIRTUAL: return Opcode.INVOKE_VIRTUAL_RANGE;
            case INVOKE_SUPER: return Opcode.INVOKE_SUPER_RANGE;
            case INVOKE_DIRECT: return Opcode.INVOKE_DIRECT_RANGE;
            case INVOKE_STATIC: return Opcode.INVOKE_STATIC_RANGE;
            case INVOKE_INTERFACE: return Opcode.INVOKE_INTERFACE_RANGE;
            case INVOKE_CUSTOM: return Opcode.INVOKE_CUSTOM_RANGE;
            default: return null;
        }
    }

    /** Returns the shifted range start, or -1 when the range is unchanged. */
    static int shiftRangeStart(int start, int count, int locals, int extra) {
        if (start + count <= locals) return -1;
        if (start < locals) {
            throw new LogInjector.SkipMethod("register range crosses the locals/parameters boundary");
        }
        int shifted = start + extra;
        if (shifted + count - 1 > 0xFFFF) throw new LogInjector.SkipMethod(shortReason());
        return shifted;
    }

    static String v15Reason() {
        return "shifted register would exceed v15 (opcode rewriting unsupported)";
    }

    static String v255Reason() {
        return "shifted register would exceed v255 (opcode rewriting unsupported)";
    }

    static String shortReason() {
        return "shifted register would exceed the 16-bit register limit";
    }

    static boolean usesRegisterAtLeast(BuilderInstruction instruction, int threshold) {
        return registerOperands(instruction, threshold, true);
    }

    static boolean usesRegister(BuilderInstruction instruction, int register) {
        return registerOperands(instruction, register, false);
    }

    /**
     * Tests operands against a threshold: at-least mode for shifting, exact
     * register mode for the constructor prefix check. Range operands test the
     * whole span.
     */
    static boolean registerOperands(BuilderInstruction instruction, int value, boolean atLeast) {
        if (instruction instanceof BuilderInstruction35c) {
            BuilderInstruction35c i = (BuilderInstruction35c) instruction;
            return test35c(i.getRegisterCount(), value, atLeast,
                    i.getRegisterC(), i.getRegisterD(), i.getRegisterE(), i.getRegisterF(), i.getRegisterG());
        }
        if (instruction instanceof BuilderInstruction35mi) {
            BuilderInstruction35mi i = (BuilderInstruction35mi) instruction;
            return test35c(i.getRegisterCount(), value, atLeast,
                    i.getRegisterC(), i.getRegisterD(), i.getRegisterE(), i.getRegisterF(), i.getRegisterG());
        }
        if (instruction instanceof BuilderInstruction35ms) {
            BuilderInstruction35ms i = (BuilderInstruction35ms) instruction;
            return test35c(i.getRegisterCount(), value, atLeast,
                    i.getRegisterC(), i.getRegisterD(), i.getRegisterE(), i.getRegisterF(), i.getRegisterG());
        }
        if (instruction instanceof BuilderInstruction45cc) {
            BuilderInstruction45cc i = (BuilderInstruction45cc) instruction;
            return test35c(i.getRegisterCount(), value, atLeast,
                    i.getRegisterC(), i.getRegisterD(), i.getRegisterE(), i.getRegisterF(), i.getRegisterG());
        }
        if (instruction instanceof BuilderInstruction3rc) {
            BuilderInstruction3rc i = (BuilderInstruction3rc) instruction;
            return testRange(i.getStartRegister(), i.getRegisterCount(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction3rmi) {
            BuilderInstruction3rmi i = (BuilderInstruction3rmi) instruction;
            return testRange(i.getStartRegister(), i.getRegisterCount(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction3rms) {
            BuilderInstruction3rms i = (BuilderInstruction3rms) instruction;
            return testRange(i.getStartRegister(), i.getRegisterCount(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction4rcc) {
            BuilderInstruction4rcc i = (BuilderInstruction4rcc) instruction;
            return testRange(i.getStartRegister(), i.getRegisterCount(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction12x) {
            BuilderInstruction12x i = (BuilderInstruction12x) instruction;
            return test(i.getRegisterA(), value, atLeast) || test(i.getRegisterB(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction22x) {
            BuilderInstruction22x i = (BuilderInstruction22x) instruction;
            return test(i.getRegisterA(), value, atLeast) || test(i.getRegisterB(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction22t) {
            BuilderInstruction22t i = (BuilderInstruction22t) instruction;
            return test(i.getRegisterA(), value, atLeast) || test(i.getRegisterB(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction22c) {
            BuilderInstruction22c i = (BuilderInstruction22c) instruction;
            return test(i.getRegisterA(), value, atLeast) || test(i.getRegisterB(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction22b) {
            BuilderInstruction22b i = (BuilderInstruction22b) instruction;
            return test(i.getRegisterA(), value, atLeast) || test(i.getRegisterB(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction22s) {
            BuilderInstruction22s i = (BuilderInstruction22s) instruction;
            return test(i.getRegisterA(), value, atLeast) || test(i.getRegisterB(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction22cs) {
            BuilderInstruction22cs i = (BuilderInstruction22cs) instruction;
            return test(i.getRegisterA(), value, atLeast) || test(i.getRegisterB(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction23x) {
            BuilderInstruction23x i = (BuilderInstruction23x) instruction;
            return test(i.getRegisterA(), value, atLeast) || test(i.getRegisterB(), value, atLeast)
                    || test(i.getRegisterC(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction32x) {
            BuilderInstruction32x i = (BuilderInstruction32x) instruction;
            return test(i.getRegisterA(), value, atLeast) || test(i.getRegisterB(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction11n) {
            return test(((BuilderInstruction11n) instruction).getRegisterA(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction11x) {
            return test(((BuilderInstruction11x) instruction).getRegisterA(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction21c) {
            return test(((BuilderInstruction21c) instruction).getRegisterA(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction21ih) {
            return test(((BuilderInstruction21ih) instruction).getRegisterA(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction21lh) {
            return test(((BuilderInstruction21lh) instruction).getRegisterA(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction21s) {
            return test(((BuilderInstruction21s) instruction).getRegisterA(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction21t) {
            return test(((BuilderInstruction21t) instruction).getRegisterA(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction31c) {
            return test(((BuilderInstruction31c) instruction).getRegisterA(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction31i) {
            return test(((BuilderInstruction31i) instruction).getRegisterA(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction31t) {
            return test(((BuilderInstruction31t) instruction).getRegisterA(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction51l) {
            return test(((BuilderInstruction51l) instruction).getRegisterA(), value, atLeast);
        }
        return false;
    }

    static boolean test(int register, int value, boolean atLeast) {
        return atLeast ? register >= value : register == value;
    }

    static boolean test35c(int count, int value, boolean atLeast, int... registers) {
        for (int i = 0; i < count; i++) {
            if (test(registers[i], value, atLeast)) return true;
        }
        return false;
    }

    static boolean testRange(int start, int count, int value, boolean atLeast) {
        return atLeast ? start + count - 1 >= value && count > 0
                : value >= start && value < start + count;
    }

    static void shiftDebugLocals(List<MethodLocation> locations, int locals, int extra) {
        try {
            for (MethodLocation location : locations) {
                Set<BuilderDebugItem> items = location.getDebugItems();
                if (items.isEmpty()) continue;
                List<BuilderDebugItem> snapshot = new ArrayList<>(items);
                for (BuilderDebugItem item : snapshot) {
                    BuilderDebugItem replacement = shiftedDebugItem(item, locals, extra);
                    if (replacement != null) {
                        items.remove(item);
                        items.add(replacement);
                    }
                }
            }
        } catch (RuntimeException ignored) {
            // Debug locals do not affect execution. Keep the shifted code.
        }
    }

    static BuilderDebugItem shiftedDebugItem(BuilderDebugItem item, int locals, int extra) {
        if (item instanceof BuilderStartLocal) {
            BuilderStartLocal start = (BuilderStartLocal) item;
            if (start.getRegister() < locals) return null;
            return new BuilderStartLocal(start.getRegister() + extra,
                    start.getNameReference(), start.getTypeReference(), start.getSignatureReference());
        }
        if (item instanceof BuilderEndLocal) {
            BuilderEndLocal end = (BuilderEndLocal) item;
            if (end.getRegister() < locals) return null;
            return new BuilderEndLocal(end.getRegister() + extra);
        }
        if (item instanceof BuilderRestartLocal) {
            BuilderRestartLocal restart = (BuilderRestartLocal) item;
            if (restart.getRegister() < locals) return null;
            return new BuilderRestartLocal(restart.getRegister() + extra);
        }
        return null;
    }
}
