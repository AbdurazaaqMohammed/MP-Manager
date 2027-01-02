// LogInjector class and method eligibility checks. Bodies move verbatim from LogInjector.
package io.github.abdu.domain.loginjection;

import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.dexlib2.iface.reference.Reference;
import java.util.Collections;
public final class LogEligibilityOps {

    static boolean shouldConsiderClass(ClassDef classDef, LogInjector.Options options) {
        String type = classDef.getType();
        if (LogInjector.HELPER_TYPE.equals(type)) return false;
        if (!options.skipLibraries) return true;
        for (String prefix : LogInjector.LIBRARY_PREFIXES) {
            if (type.startsWith(prefix)) return false;
        }
        return true;
    }

    /**
     * True when some method reference in this DEX can define the helper type.
     * Type ids are sorted by string in a valid DEX, so one binary search over
     * the type section replaces a full instruction decode of every method.
     * Any failure falls back to the expensive per-class check.
     */
    static boolean dexMayReferenceHelper(DexBackedDexFile dex) {
        try {
            return Collections.binarySearch(dex.getTypeSection(), LogInjector.HELPER_TYPE) >= 0;
        } catch (RuntimeException e) {
            return true;
        }
    }

    static int countEligibleMethods(ClassDef classDef, LogInjector.Options options,
                                            boolean mayReferenceHelper) {
        // Classes already referencing the helper were injected by an earlier
        // run; patchClassDef skips them wholesale, so scan and patch selection
        // must agree or the dialog summary overstates.
        if (mayReferenceHelper && classReferencesHelper(classDef)) return 0;
        int count = 0;
        for (Method method : classDef.getMethods()) {
            if (method.getImplementation() == null) continue;
            if (isEligible(method.getName(), method.getAccessFlags(), options)) count++;
        }
        return count;
    }

    static boolean classReferencesHelper(ClassDef classDef) {
        for (Method method : classDef.getMethods()) {
            MethodImplementation implementation = method.getImplementation();
            if (implementation == null) continue;
            if (methodReferencesHelper(implementation)) return true;
        }
        return false;
    }

    static boolean methodReferencesHelper(MethodImplementation implementation) {
        for (Instruction instruction : implementation.getInstructions()) {
            if (!(instruction instanceof ReferenceInstruction)) continue;
            Reference reference = ((ReferenceInstruction) instruction).getReference();
            if (reference instanceof MethodReference
                    && LogInjector.HELPER_TYPE.equals(((MethodReference) reference).getDefiningClass())) {
                return true;
            }
        }
        return false;
    }

    static boolean isEligible(String name, int flags, LogInjector.Options options) {
        boolean constructor = "<init>".equals(name);
        boolean clinit = "<clinit>".equals(name);
        if (constructor && !options.includeConstructors) return false;
        if (clinit && !options.includeStaticInitializers) return false;
        if (!constructor && !clinit && (name.startsWith("access$") || name.isEmpty())) return false;
        if ((flags & LogInjector.FLAG_SYNTHETIC) != 0 && !options.includeSynthetic) return false;
        if ((flags & LogInjector.FLAG_BRIDGE) != 0 && !options.includeSynthetic) return false;
        return true;
    }

}
