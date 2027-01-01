package io.github.abdurazaaqmohammed.re.apk.deepopt;

import io.github.abdurazaaqmohammed.re.apk.deepopt.DexIndex;
import io.github.abdurazaaqmohammed.re.apk.deepopt.ResourceTableIndex;

import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.Annotation;
import com.android.tools.smali.dexlib2.iface.AnnotationElement;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Field;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.MethodParameter;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.SwitchElement;
import com.android.tools.smali.dexlib2.iface.instruction.SwitchPayload;
import com.android.tools.smali.dexlib2.iface.instruction.formats.ArrayPayload;
import com.android.tools.smali.dexlib2.iface.reference.FieldReference;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.dexlib2.iface.reference.Reference;
import com.android.tools.smali.dexlib2.iface.value.AnnotationEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.ArrayEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.EncodedValue;
import com.android.tools.smali.dexlib2.iface.value.IntEncodedValue;

import io.github.abdurazaaqmohammed.util.io.TransferControl;

import java.util.Collections;
import java.util.Set;
import java.util.function.IntPredicate;

/**
 * Extracts resource roots from all surviving code and metadata:
 * {@code R$<type>} field references, inlined {@code const} literals, {@code fill-array-data}
 * payloads, {@code switch} payloads, static/instance {@link Field#getInitialValue()} (R8
 * minified {@code R$*} fields live in {@code static_values}), and annotation values.
 * Also reports whether kept code resolves resources by NAME at runtime.
 */
public final class ResourceRootScanner {

    private ResourceRootScanner() {
    }

    public static boolean scan(DexIndex index, Set<String> keptClasses, Set<String> keptMethodKeys,
                               Set<Integer> resourceRoots, Set<String> nameRefKeys,
                               ResourceTableIndex tableIndex) {
        return scan(index, keptClasses, keptMethodKeys, Collections.emptySet(),
                true, false, resourceRoots, nameRefKeys, tableIndex);
    }

    public static boolean scan(DexIndex index, Set<String> keptClasses, Set<String> keptMethodKeys,
                               Set<String> keptFieldKeys, boolean removeMethods, boolean removeFields,
                               Set<Integer> resourceRoots, Set<String> nameRefKeys,
                               ResourceTableIndex tableIndex) {
        boolean dynamicLookup = false;
        Set<String> resourceSubclasses = index.getDescendants("Landroid/content/res/Resources;");
        for (String type : keptClasses) {
            ClassDef classDef = index.classByType.get(type);
            if (classDef == null) continue;
            scanAnnotations(classDef.getAnnotations(), tableIndex, resourceRoots);
            for (Field field : classDef.getFields()) {
                boolean keptField = !removeFields
                        || keptFieldKeys.contains(DexIndex.fieldKey(field))
                        || (field.getAccessFlags() & AccessFlags.PRIVATE.getValue()) == 0;
                if (!keptField) continue;
                scanAnnotations(field.getAnnotations(), tableIndex, resourceRoots);
                scanEncodedValueForResIds(field.getInitialValue(), tableIndex, resourceRoots);
            }
            for (Method method : classDef.getMethods()) {
                boolean keptMethod = !removeMethods
                        || keptMethodKeys.contains(DexIndex.methodKey(method))
                        || (method.getAccessFlags() & AccessFlags.PRIVATE.getValue()) == 0;
                if (!keptMethod) continue;
                scanAnnotations(method.getAnnotations(), tableIndex, resourceRoots);
                for (MethodParameter param : method.getParameters()) {
                    scanAnnotations(param.getAnnotations(), tableIndex, resourceRoots);
                }
                MethodImplementation impl = method.getImplementation();
                if (impl == null) continue;
                for (Instruction instruction : impl.getInstructions()) {
                    if (instruction instanceof ReferenceInstruction refIns) {
                        Reference ref = refIns.getReference();
                        if (ref instanceof FieldReference fieldRef) {
                            String resourceType = resourceType(fieldRef.getDefiningClass());
                            if (resourceType != null) {
                                nameRefKeys.add(resourceType + ":" + fieldRef.getName());
                            }
                        } else if (ref instanceof MethodReference methodRef) {
                            String defining = methodRef.getDefiningClass();
                            if (("Landroid/content/res/Resources;".equals(defining)
                                    || resourceSubclasses.contains(defining))
                                    && DexIndex.DYNAMIC_RESOURCE_METHODS.contains(methodRef.getName())) {
                                dynamicLookup = true;
                            }
                        }
                    }
                    scanInstructionForResIds(instruction, tableIndex, resourceRoots);
                }
            }
        }
        return dynamicLookup;
    }

    /**
     * Streams a single DEX file for resource references and dynamic-lookup calls without
     * retaining any {@link DexIndex} structures in memory.
     */
    public static boolean scanDexForResources(DexBackedDexFile dex, Set<Integer> resourceRoots,
                                              Set<String> nameRefKeys, ResourceTableIndex tableIndex,
                                              TransferControl control) {
        if (dex == null || tableIndex == null) return false;
        boolean dynamicLookup = false;
        int checked = 0;
        for (ClassDef classDef : dex.getClasses()) {
            if (control != null && (++checked & 0x7F) == 0) control.checkpoint();
            scanAnnotations(classDef.getAnnotations(), tableIndex, resourceRoots);
            for (Field field : classDef.getFields()) {
                scanAnnotations(field.getAnnotations(), tableIndex, resourceRoots);
                scanEncodedValueForResIds(field.getInitialValue(), tableIndex, resourceRoots);
            }
            for (Method method : classDef.getMethods()) {
                scanAnnotations(method.getAnnotations(), tableIndex, resourceRoots);
                for (MethodParameter param : method.getParameters()) {
                    scanAnnotations(param.getAnnotations(), tableIndex, resourceRoots);
                }
                MethodImplementation impl = method.getImplementation();
                if (impl == null) continue;
                for (Instruction instruction : impl.getInstructions()) {
                    if (instruction instanceof ReferenceInstruction refIns) {
                        Reference ref = refIns.getReference();
                        if (ref instanceof FieldReference fieldRef) {
                            String resourceType = resourceType(fieldRef.getDefiningClass());
                            if (resourceType != null) {
                                nameRefKeys.add(resourceType + ":" + fieldRef.getName());
                            }
                        } else if (ref instanceof MethodReference methodRef) {
                            String defining = methodRef.getDefiningClass();
                            if (("Landroid/content/res/Resources;".equals(defining)
                                    && DexIndex.DYNAMIC_RESOURCE_METHODS.contains(methodRef.getName()))
                                    || isDynamicResourceMethodSignature(methodRef)) {
                                dynamicLookup = true;
                            }
                        }
                    }
                    scanInstructionForResIds(instruction, tableIndex, resourceRoots);
                }
            }
        }
        return dynamicLookup;
    }

    private static boolean isDynamicResourceMethodSignature(MethodReference methodRef) {
        String name = methodRef.getName();
        if (!DexIndex.DYNAMIC_RESOURCE_METHODS.contains(name)) return false;
        java.util.List<? extends CharSequence> params = methodRef.getParameterTypes();
        if ("getIdentifier".equals(name)) {
            return params.size() == 3
                    && "I".equals(methodRef.getReturnType())
                    && "Ljava/lang/String;".contentEquals(params.get(0))
                    && "Ljava/lang/String;".contentEquals(params.get(1))
                    && "Ljava/lang/String;".contentEquals(params.get(2));
        }
        return params.size() == 1
                && "I".equals(params.get(0).toString())
                && "Ljava/lang/String;".equals(methodRef.getReturnType());
    }

    static void scanClassForResIds(ClassDef classDef, ResourceTableIndex tableIndex, Set<Integer> out) {
        if (classDef == null || tableIndex == null) return;
        scanClassForResIds(classDef, id -> isTableResourceId(id, tableIndex), out);
    }

    static void scanClassForResIds(ClassDef classDef, IntPredicate idFilter, Set<Integer> out) {
        if (classDef == null || idFilter == null) return;
        scanAnnotations(classDef.getAnnotations(), idFilter, out);
        for (Field field : classDef.getFields()) {
            scanAnnotations(field.getAnnotations(), idFilter, out);
            scanEncodedValueForResIds(field.getInitialValue(), idFilter, out);
        }
        for (Method method : classDef.getMethods()) {
            scanAnnotations(method.getAnnotations(), idFilter, out);
            for (MethodParameter param : method.getParameters()) {
                scanAnnotations(param.getAnnotations(), idFilter, out);
            }
            MethodImplementation impl = method.getImplementation();
            if (impl == null) continue;
            for (Instruction instruction : impl.getInstructions()) {
                scanInstructionForResIds(instruction, idFilter, out);
            }
        }
    }

    private static void scanInstructionForResIds(Instruction instruction, ResourceTableIndex tableIndex, Set<Integer> out) {
        scanInstructionForResIds(instruction, id -> isTableResourceId(id, tableIndex), out);
    }

    private static void scanInstructionForResIds(Instruction instruction, IntPredicate idFilter, Set<Integer> out) {
        if (instruction instanceof NarrowLiteralInstruction narrow) {
            int lit = narrow.getNarrowLiteral();
            if (idFilter.test(lit)) out.add(lit);
        } else if (instruction instanceof ArrayPayload payload) {
            try {
                if (payload.getElementWidth() == 4) {
                    for (Number n : payload.getArrayElements()) {
                        int lit = n.intValue();
                        if (idFilter.test(lit)) out.add(lit);
                    }
                }
            } catch (Exception ignored) {
            }
        } else if (instruction instanceof SwitchPayload payload) {
            try {
                for (SwitchElement elem : payload.getSwitchElements()) {
                    int lit = elem.getKey();
                    if (idFilter.test(lit)) out.add(lit);
                }
            } catch (Exception ignored) {
            }
        }
    }

    private static void scanAnnotations(Set<? extends Annotation> annotations,
                                        ResourceTableIndex tableIndex, Set<Integer> out) {
        scanAnnotations(annotations, id -> isTableResourceId(id, tableIndex), out);
    }

    private static void scanAnnotations(Set<? extends Annotation> annotations,
                                        IntPredicate idFilter, Set<Integer> out) {
        if (annotations == null || idFilter == null) return;
        for (Annotation annotation : annotations) {
            for (AnnotationElement element : annotation.getElements()) {
                scanEncodedValueForResIds(element.getValue(), idFilter, out);
            }
        }
    }

    private static void scanEncodedValueForResIds(EncodedValue value, ResourceTableIndex tableIndex, Set<Integer> out) {
        scanEncodedValueForResIds(value, id -> isTableResourceId(id, tableIndex), out);
    }

    private static void scanEncodedValueForResIds(EncodedValue value, IntPredicate idFilter, Set<Integer> out) {
        if (value == null || idFilter == null) return;
        if (value instanceof IntEncodedValue iv) {
            int lit = iv.getValue();
            if (idFilter.test(lit)) out.add(lit);
        } else if (value instanceof ArrayEncodedValue av) {
            for (EncodedValue item : av.getValue()) {
                scanEncodedValueForResIds(item, idFilter, out);
            }
        } else if (value instanceof AnnotationEncodedValue ann) {
            for (AnnotationElement element : ann.getElements()) {
                scanEncodedValueForResIds(element.getValue(), idFilter, out);
            }
        }
    }

    private static boolean isTableResourceId(int literal, ResourceTableIndex tableIndex) {
        return tableIndex != null
                && (literal >>> 24) >= 0x02
                && tableIndex.packageFor(literal) != null
                && tableIndex.byId(literal) != null;
    }

    /** "Lcom/foo/R$string;" -> "string"; null for anything else. */
    private static String resourceType(String definingClass) {
        if (definingClass == null) return null;
        int idx = definingClass.lastIndexOf("R$");
        if (idx < 0) return null;
        String rest = definingClass.substring(idx + 2);
        if (!rest.endsWith(";")) return null;
        String typeName = rest.substring(0, rest.length() - 1);
        if (typeName.isEmpty() || typeName.length() > 12) return null;
        for (int i = 0; i < typeName.length(); i++) {
            char c = typeName.charAt(i);
            if (!Character.isLetterOrDigit(c) && c != '_') return null;
        }
        return typeName;
    }
}
