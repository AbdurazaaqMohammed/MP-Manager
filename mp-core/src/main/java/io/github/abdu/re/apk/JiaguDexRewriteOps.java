package io.github.abdu.re.apk;

// Extracted from JiaguUnpackEngine: StubApp hook NOP rewrite of dumped dex bytecode.

import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.VersionMap;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedClassDef;
import com.android.tools.smali.dexlib2.dexbacked.raw.HeaderItem;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.reference.FieldReference;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.dexlib2.iface.reference.Reference;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction10x;
import com.android.tools.smali.dexlib2.writer.io.MemoryDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class JiaguDexRewriteOps {

    /**
     * NOP-patch injected StubApp hook calls. Every removed invoke is replaced with
     * the same number of 1-unit NOP instructions so all following code addresses
     * (try blocks, debug items) stay valid; the move-result consuming
     * getOrigApplicationContext() is NOPed too, leaving the original context in place.
     */
    static byte[] rewriteDex(JiaguUnpackEngine.LoadedDex ld, JiaguUnpackEngine.Result out, int[] patched) throws IOException {
        DexPool pool = new DexPool(Opcodes.forApi(
                VersionMap.mapDexVersionToApi(HeaderItem.getVersion(ld.bytes, 0))));
        boolean dexModified = false;
        for (DexBackedClassDef classDef : ld.classes) {
            List<Method> direct = new ArrayList<>();
            boolean changed = false;
            for (Method m : classDef.getDirectMethods()) {
                Method r = rewriteMethod(m, patched);
                if (r != m) { changed = true; dexModified = true; }
                direct.add(r);
            }
            List<Method> virtual = new ArrayList<>();
            for (Method m : classDef.getVirtualMethods()) {
                Method r = rewriteMethod(m, patched);
                if (r != m) { changed = true; dexModified = true; }
                virtual.add(r);
            }
            if (changed) {
                pool.internClass(new ImmutableClassDef(classDef.getType(), classDef.getAccessFlags(),
                        classDef.getSuperclass(), classDef.getInterfaces(), classDef.getSourceFile(),
                        classDef.getAnnotations(),
                        classDef.getStaticFields(), classDef.getInstanceFields(), direct, virtual));
            } else {
                pool.internClass(classDef);
            }
        }
        if (dexModified) {
            out.log("Patched hook calls in " + ld.name);
        }
        MemoryDataStore store = new MemoryDataStore();
        pool.writeTo(store);
        return Arrays.copyOf(store.getData(), store.getSize());
    }

    private static Method rewriteMethod(Method m, int[] patched) {
        MethodImplementation impl = m.getImplementation();
        if (impl == null) return m;
        List<Instruction> outIns = new ArrayList<>();
        boolean modified = false;
        boolean skipMoveResult = false;
        for (Instruction ins : impl.getInstructions()) {
            if (skipMoveResult) {
                if (isMoveResult(ins)) {
                    addNops(outIns, ins.getCodeUnits());
                    skipMoveResult = false;
                    modified = true;
                    patched[0]++;
                    continue;
                }
            }
            if (ins instanceof ReferenceInstruction) {
                Reference ref =
                        ((ReferenceInstruction) ins).getReference();
                if (ref instanceof MethodReference mr && JiaguUnpackEngine.STUB_APP_DESCRIPTOR.equals(mr.getDefiningClass())) {
                    addNops(outIns, ins.getCodeUnits());
                    modified = true;
                    patched[0]++;
                    if (!"V".equals(mr.getReturnType())) skipMoveResult = true;
                    continue;
                }
                if (ref instanceof FieldReference fr && JiaguUnpackEngine.STUB_APP_DESCRIPTOR.equals(fr.getDefiningClass())) {
                    addNops(outIns, ins.getCodeUnits());
                    modified = true;
                    patched[0]++;
                    continue;
                }
            }
            outIns.add(ins);
        }
        if (!modified) return m;
        ImmutableMethodImplementation newImpl = new ImmutableMethodImplementation(
                impl.getRegisterCount(), outIns, impl.getTryBlocks(), impl.getDebugItems());
        return new ImmutableMethod(m.getDefiningClass(), m.getName(), m.getParameters(),
                m.getReturnType(), m.getAccessFlags(), m.getAnnotations(),
                m.getHiddenApiRestrictions(), newImpl);
    }

    private static boolean isMoveResult(Instruction ins) {
        return ins.getOpcode().name.startsWith("move-result");
    }

    private static void addNops(List<Instruction> outIns, int codeUnits) {
        int n = Math.max(1, codeUnits);
        for (int i = 0; i < n; i++) outIns.add(new ImmutableInstruction10x(Opcode.NOP));
    }
}