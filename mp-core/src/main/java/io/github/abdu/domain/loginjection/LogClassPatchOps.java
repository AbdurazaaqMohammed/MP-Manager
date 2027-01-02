// LogInjector per-class and per-method body rewriting. Bodies move verbatim from LogInjector.
package io.github.abdu.domain.loginjection;

import com.android.tools.smali.dexlib2.Format;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.builder.BuilderInstruction;
import com.android.tools.smali.dexlib2.builder.BuilderOffsetInstruction;
import com.android.tools.smali.dexlib2.builder.BuilderTryBlock;
import com.android.tools.smali.dexlib2.builder.Label;
import com.android.tools.smali.dexlib2.builder.MethodLocation;
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21c;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction22c;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction31c;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction11x;
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction21c;
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction22c;
import com.android.tools.smali.dexlib2.iface.reference.FieldReference;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.dexlib2.iface.reference.Reference;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
public final class LogClassPatchOps {

    /**
     * Rewrites every eligible method of one class in memory. Returns the
     * original class when nothing changed.
     */
    public static LogInjector.ClassPatch patchClassDef(ClassDef classDef, LogInjector.Options options) {
        String tag = LogHelperOps.logTag(classDef.getType());
        int methods = 0;
        int returns = 0;
        int fields = 0;
        int touched = 0;
        List<String> skipped = new ArrayList<>();
        List<Method> direct = new ArrayList<>();
        List<Method> virtual = new ArrayList<>();
        for (Method method : classDef.getDirectMethods()) {
            LogInjector.MethodOutcome outcome = patchMethod(method, classDef, tag, options);
            direct.add(outcome.method());
            methods += outcome.patch().methods();
            returns += outcome.patch().returns();
            fields += outcome.patch().fields();
            touched += outcome.patch().touchedMethods();
            skipped.addAll(outcome.patch().skipped());
        }
        for (Method method : classDef.getVirtualMethods()) {
            LogInjector.MethodOutcome outcome = patchMethod(method, classDef, tag, options);
            virtual.add(outcome.method());
            methods += outcome.patch().methods();
            returns += outcome.patch().returns();
            fields += outcome.patch().fields();
            touched += outcome.patch().touchedMethods();
            skipped.addAll(outcome.patch().skipped());
        }
        LogInjector.Patch patch = new LogInjector.Patch(methods, returns, fields, touched, skipped);
        if (!patch.changed()) return new LogInjector.ClassPatch(classDef, patch);
        ClassDef rewritten = new ImmutableClassDef(
                classDef.getType(),
                classDef.getAccessFlags(),
                classDef.getSuperclass(),
                classDef.getInterfaces(),
                classDef.getSourceFile(),
                classDef.getAnnotations(),
                classDef.getStaticFields(),
                classDef.getInstanceFields(),
                direct,
                virtual);
        return new LogInjector.ClassPatch(rewritten, patch);
    }

    static LogInjector.MethodOutcome unchanged(Method method) {
        return new LogInjector.MethodOutcome(method, new LogInjector.Patch(0, 0, 0, 0, List.of()));
    }

    static LogInjector.MethodOutcome skipped(Method method, String reason) {
        return new LogInjector.MethodOutcome(method,
                new LogInjector.Patch(0, 0, 0, 0, List.of(signature(method) + ": " + reason)));
    }

    static String signature(Method method) {
        StringBuilder signature = new StringBuilder(method.getName()).append('(');
        for (CharSequence type : method.getParameterTypes()) signature.append(type);
        return signature.append(')').append(method.getReturnType()).toString();
    }

    static LogInjector.MethodOutcome patchMethod(Method method, ClassDef owner, String tag, LogInjector.Options options) {
        MethodImplementation impl = method.getImplementation();
        if (impl == null) return unchanged(method);
        if (!LogEligibilityOps.isEligible(method.getName(), method.getAccessFlags(), options)) return unchanged(method);
        if (!(options.logEntry || options.logExit || options.logFieldReads || options.logFieldWrites)) {
            return unchanged(method);
        }

        boolean isStatic = (method.getAccessFlags() & LogInjector.FLAG_STATIC) != 0;
        List<String> paramTypes = new ArrayList<>();
        for (CharSequence type : method.getParameterTypes()) paramTypes.add(type.toString());
        int paramWords = LogHelperOps.parameterWords(paramTypes, isStatic);
        int origRegisters = impl.getRegisterCount();
        int locals = origRegisters - paramWords;
        if (locals < 0) return skipped(method, "register count is smaller than the parameter window");

        // Lite scan over the backed instructions: decide whether any site can
        // exist and which typed sources the window decision needs. The same
        // pass detects a prior helper reference, so patching decodes each
        // method once here and once in the builder conversion.
        boolean entry = options.logEntry;
        boolean hasReturn = false;
        boolean sawHelperReference = false;
        List<LogInjector.TypedSource> fieldSources = new ArrayList<>();
        List<LogInjector.TypedSource> returnSources = new ArrayList<>();
        for (Instruction instruction : impl.getInstructions()) {
            Opcode opcode = instruction.getOpcode();
            if (!sawHelperReference && instruction instanceof ReferenceInstruction) {
                Reference reference = ((ReferenceInstruction) instruction).getReference();
                if (reference instanceof MethodReference
                        && LogInjector.HELPER_TYPE.equals(((MethodReference) reference).getDefiningClass())) {
                    sawHelperReference = true;
                }
            }
            if (LogHelperOps.isReturn(opcode)) {
                hasReturn = true;
                if (instruction instanceof Instruction11x && opcode != Opcode.RETURN_VOID) {
                    returnSources.add(new LogInjector.TypedSource(((Instruction11x) instruction).getRegisterA(),
                            method.getReturnType()));
                }
            } else if (options.logFieldReads && LogHelperOps.isFieldRead(opcode)
                    || options.logFieldWrites && LogHelperOps.isFieldWrite(opcode)) {
                // Instance accesses are Format22c (value, object); static
                // accesses are Format21c (value only).
                Integer register = null;
                if (instruction instanceof Instruction21c) {
                    register = ((Instruction21c) instruction).getRegisterA();
                } else if (instruction instanceof Instruction22c) {
                    register = ((Instruction22c) instruction).getRegisterA();
                }
                if (register != null
                        && ((ReferenceInstruction) instruction).getReference() instanceof FieldReference) {
                    fieldSources.add(new LogInjector.TypedSource(register,
                            ((FieldReference) ((ReferenceInstruction) instruction).getReference()).getType()));
                }
            }
        }
        if (sawHelperReference) return unchanged(method);
        boolean exit = options.logExit && hasReturn;
        boolean logArgs = entry && options.logArguments && !paramTypes.isEmpty();
        if (!entry && !exit && fieldSources.isEmpty()) return unchanged(method);

        // Parameter registers in the original numbering.
        List<LogInjector.TypedSource> argSources = new ArrayList<>(paramTypes.size());
        int paramRegister = locals + (isStatic ? 0 : 1);
        for (String type : paramTypes) {
            argSources.add(new LogInjector.TypedSource(paramRegister, type));
            paramRegister += LogHelperOps.typeWords(type);
        }

        List<LogInjector.TypedSource> valueSources = new ArrayList<>();
        if (logArgs) valueSources.addAll(argSources);
        if (exit && options.logReturnValues && !"V".equals(method.getReturnType())) {
            valueSources.addAll(returnSources);
        }
        valueSources.addAll(fieldSources);

        int extra = 2;
        boolean needCopy = false;
        for (LogInjector.TypedSource source : valueSources) {
            if (!directFeasible(source, locals, extra)) {
                needCopy = true;
                break;
            }
        }
        if (needCopy) extra = 4;
        if (origRegisters + extra > 0xFFFF) {
            return skipped(method, "DEX register count would exceed 65535");
        }
        if (locals > 255 || locals + 1 > 255 || (needCopy && locals + 2 > 255)) {
            return skipped(method, "injected const-string/jumbo destination would exceed v255");
        }

        try {
            return patchMethodBody(method, owner, impl, tag, options, locals, extra,
                    entry, paramTypes, argSources);
        } catch (LogInjector.SkipMethod skip) {
            return skipped(method, skip.reason);
        } catch (RuntimeException e) {
            return skipped(method, "unsupported method encoding (" + e.getClass().getSimpleName() + ")");
        }
    }

    static LogInjector.MethodOutcome patchMethodBody(Method method, ClassDef owner, MethodImplementation impl,
                                                 String tag, LogInjector.Options options, int locals, int extra,
                                                 boolean entry, List<String> paramTypes,
                                                 List<LogInjector.TypedSource> argSources) {
        MutableMethodImplementation mutable =
                new MutableMethodImplementation(impl, impl.getRegisterCount() + extra);
        // Settled list: goto widening and payload alignment happen here, so
        // site indices below refer to this exact list.
        List<BuilderInstruction> settled = new ArrayList<>(mutable.getInstructions());
        if (settled.isEmpty()) return unchanged(method);
        List<MethodLocation> locations = new ArrayList<>(settled.size());
        Map<Integer, Integer> indexByAddress = new HashMap<>();
        for (int i = 0; i < settled.size(); i++) {
            MethodLocation location = settled.get(i).getLocation();
            locations.add(location);
            indexByAddress.put(location.getCodeAddress(), i);
        }

        Set<Integer> handlerStarts = new HashSet<>();
        for (BuilderTryBlock tryBlock : mutable.getTryBlocks()) {
            for (Object handler : tryBlock.getExceptionHandlers()) {
                Integer index = indexByAddress.get(
                        ((com.android.tools.smali.dexlib2.builder.BuilderExceptionHandler) handler)
                                .getHandlerCodeAddress());
                if (index != null) handlerStarts.add(index);
            }
        }

        boolean isConstructor = "<init>".equals(method.getName());
        String returnType = method.getReturnType();
        boolean exit = options.logExit;
        List<Integer> returns = new ArrayList<>();
        List<LogInjector.FieldSite> fieldSites = new ArrayList<>();
        for (int i = 0; i < settled.size(); i++) {
            BuilderInstruction instruction = settled.get(i);
            Opcode opcode = instruction.getOpcode();
            if (LogHelperOps.isReturn(opcode)) {
                if (!handlerStarts.contains(i)) returns.add(i);
            } else if (options.logFieldReads && LogHelperOps.isFieldRead(opcode)
                    || options.logFieldWrites && LogHelperOps.isFieldWrite(opcode)) {
                Integer register = null;
                if (instruction instanceof BuilderInstruction21c) {
                    register = ((BuilderInstruction21c) instruction).getRegisterA();
                } else if (instruction instanceof BuilderInstruction22c) {
                    register = ((BuilderInstruction22c) instruction).getRegisterA();
                }
                if (register != null
                        && ((ReferenceInstruction) instruction).getReference() instanceof FieldReference) {
                    FieldReference field =
                            (FieldReference) ((ReferenceInstruction) instruction).getReference();
                    String message = "field " + LogHelperOps.prettyOwner(field.getDefiningClass())
                            + "." + field.getName() + ":" + LogHelperOps.prettyType(field.getType()) + " = ";
                    fieldSites.add(new LogInjector.FieldSite(i, LogHelperOps.isFieldRead(opcode),
                            register, field.getType(), message));
                }
            }
        }
        boolean hasExit = exit && !returns.isEmpty();
        if (!entry && !hasExit && fieldSites.isEmpty()) return unchanged(method);

        int constructorAt = -1;
        if (isConstructor) {
            int p0 = locals;
            int calls = 0;
            for (int i = 0; i < settled.size(); i++) {
                BuilderInstruction instruction = settled.get(i);
                Opcode opcode = instruction.getOpcode();
                if (opcode != Opcode.INVOKE_DIRECT && opcode != Opcode.INVOKE_DIRECT_RANGE) continue;
                Reference reference = ((ReferenceInstruction) instruction).getReference();
                if (!(reference instanceof MethodReference)) continue;
                MethodReference target = (MethodReference) reference;
                if (!"<init>".equals(target.getName())) continue;
                if (!target.getDefiningClass().equals(owner.getType())
                        && !target.getDefiningClass().equals(owner.getSuperclass())) continue;
                Integer receiver = null;
                if (instruction instanceof BuilderInstruction35c
                        && ((BuilderInstruction35c) instruction).getRegisterCount() >= 1) {
                    receiver = ((BuilderInstruction35c) instruction).getRegisterC();
                } else if (instruction instanceof BuilderInstruction3rc) {
                    receiver = ((BuilderInstruction3rc) instruction).getStartRegister();
                }
                if (receiver != null && receiver == p0) {
                    constructorAt = i;
                    calls++;
                }
            }
            if (calls != 1) {
                throw new LogInjector.SkipMethod("requires one direct p0 super/this constructor call");
            }
            for (LogInjector.FieldSite field : fieldSites) {
                int insertAt = field.read() ? field.index() + 1 : field.index();
                if (insertAt <= constructorAt) {
                    throw new LogInjector.SkipMethod("field logging before this is initialized");
                }
            }
            for (int i = 0; i < constructorAt; i++) {
                BuilderInstruction instruction = settled.get(i);
                Opcode opcode = instruction.getOpcode();
                String name = opcode.name;
                if (name.startsWith("if-") || name.startsWith("goto") || name.endsWith("-switch")
                        || LogHelperOps.isReturn(opcode) || opcode == Opcode.MOVE_EXCEPTION
                        || LogShiftOps.usesRegister(instruction, p0)) {
                    throw new LogInjector.SkipMethod(
                            "control flow or this use/alias before direct initialization is unsupported");
                }
            }
            int constructorAddress = locations.get(constructorAt).getCodeAddress();
            int constructorEnd = constructorAddress + settled.get(constructorAt).getCodeUnits();
            for (BuilderTryBlock tryBlock : mutable.getTryBlocks()) {
                int start = tryBlock.getStartCodeAddress();
                int end = start + tryBlock.getCodeUnitCount();
                if (start < constructorAddress && end <= constructorEnd) {
                    throw new LogInjector.SkipMethod("exception handler before this initialization is unsupported");
                }
            }
        }

        // Shift the parameter window: every operand at or above the old locals
        // count moves up by the scratch window size.
        for (int i = 0; i < settled.size(); i++) {
            BuilderInstruction replacement = LogShiftOps.shiftInstruction(settled.get(i), locals, extra);
            if (replacement != null) mutable.replaceInstruction(i, replacement);
        }
        LogShiftOps.shiftDebugLocals(locations, locals, extra);

        int tagRegister = locals;
        String prefix = "->" + method.getName() + "(" + LogHelperOps.prettyParams(paramTypes) + ")";
        Map<Integer, List<BuilderInstruction>> inserts = new HashMap<>();
        int entryBlockSizeAtZero = 0;
        if (entry) {
            List<BuilderInstruction> block = plainBlock(tagRegister, tag, prefix);
            if (options.logArguments) {
                for (int i = 0; i < argSources.size(); i++) {
                    LogInjector.TypedSource arg = argSources.get(i);
                    block.addAll(LogHelperOps.typedBlock(tagRegister, tag, prefix + " arg" + i + "=",
                            arg, locals, extra));
                }
            }
            int entryPosition = isConstructor ? constructorAt + 1 : 0;
            inserts.put(entryPosition, block);
            if (entryPosition == 0) entryBlockSizeAtZero = block.size();
        }
        for (LogInjector.FieldSite field : fieldSites) {
            int at = field.read() ? field.index() + 1 : field.index();
            inserts.computeIfAbsent(at, key -> new ArrayList<>())
                    .addAll(LogHelperOps.typedBlock(tagRegister, tag, field.message(),
                            new LogInjector.TypedSource(field.sourceRegister(), field.type()), locals, extra));
        }
        if (hasExit) {
            for (int at : returns) {
                BuilderInstruction instruction = settled.get(at);
                List<BuilderInstruction> block;
                if (options.logReturnValues && !"V".equals(returnType)
                        && instruction instanceof BuilderInstruction11x) {
                    int source = ((BuilderInstruction11x) instruction).getRegisterA();
                    block = LogHelperOps.typedBlock(tagRegister, tag, prefix + " return=",
                            new LogInjector.TypedSource(source, returnType), locals, extra);
                } else {
                    block = plainBlock(tagRegister, tag, prefix + " exit");
                }
                inserts.computeIfAbsent(at, key -> new ArrayList<>()).addAll(block);
            }
        }

        // Branch labels move to the inserted block so a branch to the original
        // instruction still executes the logging placed before it. Try labels
        // stay on the original instruction, so inserted blocks do not extend
        // or shrink any protected range.
        Set<Label> tryLabels = new HashSet<>();
        for (BuilderTryBlock tryBlock : mutable.getTryBlocks()) {
            tryLabels.add(tryBlock.start);
            tryLabels.add(tryBlock.end);
            for (Object handler : tryBlock.getExceptionHandlers()) {
                tryLabels.add(((com.android.tools.smali.dexlib2.builder.BuilderExceptionHandler) handler)
                        .getHandler());
            }
        }
        List<Integer> positions = new ArrayList<>(inserts.keySet());
        positions.sort(Comparator.reverseOrder());
        for (int position : positions) {
            List<BuilderInstruction> block = inserts.get(position);
            MethodLocation targetLocation = position < locations.size() ? locations.get(position) : null;
            List<Label> moveLabels = new ArrayList<>();
            if (targetLocation != null) {
                for (Label label : targetLocation.getLabels()) {
                    if (!tryLabels.contains(label)
                            && !"SwitchPayloadReferenceLabel".equals(label.getClass().getSimpleName())) {
                        moveLabels.add(label);
                    }
                }
            }
            for (int i = 0; i < block.size(); i++) {
                mutable.addInstruction(position + i, block.get(i));
            }
            // A branch back to the first instruction must not re-run the entry
            // block, so labels at position zero stay on the original
            // instruction (or move past the entry block to a field block that
            // shares the position).
            BuilderInstruction labelTarget = block.get(0);
            if (position == 0 && entryBlockSizeAtZero > 0) {
                labelTarget = block.size() > entryBlockSizeAtZero
                        ? block.get(entryBlockSizeAtZero) : null;
            }
            if (targetLocation != null && labelTarget != null && !moveLabels.isEmpty()) {
                MethodLocation firstLocation = labelTarget.getLocation();
                for (Label label : moveLabels) {
                    targetLocation.getLabels().remove(label);
                    firstLocation.getLabels().add(label);
                }
            }
        }

        List<BuilderInstruction> finished = new ArrayList<>(mutable.getInstructions());
        int codeUnits = 0;
        for (BuilderInstruction instruction : finished) {
            codeUnits += instruction.getCodeUnits();
            if (instruction instanceof BuilderOffsetInstruction) {
                Format format = instruction.getFormat();
                if (format == Format.Format21t || format == Format.Format22t
                        || format == Format.Format10t || format == Format.Format20t) {
                    try {
                        ((BuilderOffsetInstruction) instruction).getCodeOffset();
                    } catch (RuntimeException e) {
                        throw new LogInjector.SkipMethod("conditional branch may exceed signed 16-bit offset "
                                + "(branch rewriting unsupported)");
                    }
                }
            }
        }
        if (codeUnits > 0xFFFF) {
            throw new LogInjector.SkipMethod("code size would exceed 65535 code units");
        }

        Method rewritten = new ImmutableMethod(
                method.getDefiningClass(),
                method.getName(),
                method.getParameters(),
                method.getReturnType(),
                method.getAccessFlags(),
                method.getAnnotations(),
                method.getHiddenApiRestrictions(),
                mutable);
        LogInjector.Patch patch = new LogInjector.Patch(entry ? 1 : 0, hasExit ? returns.size() : 0,
                fieldSites.size(), 1, List.of());
        return new LogInjector.MethodOutcome(rewritten, patch);
    }

    static boolean directFeasible(LogInjector.TypedSource source, int locals, int extra) {
        int shifted = shiftRegister(source.register(), locals, extra);
        if (locals > 15 || locals + 1 > 15 || shifted > 15) return false;
        return !isWideType(source.type()) || shifted + 1 <= 15;
    }

    static int shiftRegister(int register, int locals, int extra) {
        return register >= locals ? register + extra : register;
    }

    static boolean isWideType(String type) {
        return "J".equals(type) || "D".equals(type);
    }

    static List<BuilderInstruction> plainBlock(int tagRegister, String tag, String message) {
        List<BuilderInstruction> block = new ArrayList<>(3);
        block.add(new BuilderInstruction31c(Opcode.CONST_STRING_JUMBO, tagRegister,
                new ImmutableStringReference(tag)));
        block.add(new BuilderInstruction31c(Opcode.CONST_STRING_JUMBO, tagRegister + 1,
                new ImmutableStringReference(message)));
        MethodReference reference = LogHelperOps.helperReference("d",
                List.of("Ljava/lang/String;", "Ljava/lang/String;"));
        if (tagRegister <= 15) {
            block.add(new BuilderInstruction35c(Opcode.INVOKE_STATIC, 2,
                    tagRegister, tagRegister + 1, 0, 0, 0, reference));
        } else {
            block.add(new BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, tagRegister, 2, reference));
        }
        return block;
    }

}
