package io.github.abdurazaaqmohammed.re.apk.deepopt;

import io.github.abdurazaaqmohammed.re.apk.deepopt.ReferenceExtractor;

import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.Annotation;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Field;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.reference.FieldReference;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.dexlib2.iface.reference.Reference;
import com.android.tools.smali.dexlib2.iface.reference.TypeReference;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Global index over every dex in the module: type -> ClassDef, per-dex ordering,
 * subclass/ancestor closures, method/field lookup maps, string pool harvest,
 * {@code @Keep} precomputation and reflection/dynamic-resource detection.
 * {@link #classByType} is a mutable working map: the empty-method cascade rebuilds
 * classes (fewer members) and puts them back so later passes see the current shape.
 */
public class DexIndex {

    public static final Set<String> REFLECTION_METHOD_NAMES = new HashSet<>(Arrays.asList(
            "forName", "getMethod", "getDeclaredMethod", "getMethods", "getDeclaredMethods",
            "getField", "getDeclaredField", "getFields", "getDeclaredFields",
            "newInstance", "getConstructor", "getDeclaredConstructor", "getConstructors",
            "getDeclaredConstructors"));
    /**
     * Resources methods that resolve resources by NAME at runtime. Only these force the
     * dynamic-resource mode; typed accessors like getString(int) use inlined IDs that the
     * const-scan already tracks.
     */
    public static final Set<String> DYNAMIC_RESOURCE_METHODS = new HashSet<>(Arrays.asList(
            "getIdentifier", "getResourceName", "getResourceEntryName", "getResourceTypeName"));
    private static final int MAX_RESOLVE_CACHE = 16384;
    private static final int MAX_CLOSURE_CACHE = 4096;
    private static final Set<String> KEEP_ANNOTATIONS = new HashSet<>(Arrays.asList(
            "Landroidx/annotation/Keep;", "Landroid/support/annotation/Keep;"));

    public final Map<String, ClassDef> classByType = new LinkedHashMap<>();
    public final Map<String, ClassDef> originalClasses = new HashMap<>();
    private final Set<String> originalClassTypes = new HashSet<>();
    private final Map<String, String> superclassByType = new HashMap<>();
    private final Map<String, List<String>> interfacesByType = new HashMap<>();
    public final Map<String, String> classToDex = new HashMap<>();
    public final Map<String, List<String>> typesByDex = new LinkedHashMap<>();
    public final Map<String, Opcodes> dexOpcodes = new HashMap<>();
    public final Map<String, Set<String>> subclasses = new HashMap<>();
    public final Map<String, Set<String>> allDescendants = new HashMap<>();
    public final Map<String, Set<String>> allAncestors = new HashMap<>();
    public final Map<String, Method> methodByKey = new HashMap<>();
    public final Map<String, Field> fieldByKey = new HashMap<>();
    public final Map<String, Map<String, Set<String>>> methodsBySig = new HashMap<>();
    public final Map<String, Map<String, Set<String>>> fieldsBySig = new HashMap<>();
    private final Map<String, String> resolvedMethodCache = new HashMap<>();
    private final Map<String, String> resolvedFieldCache = new HashMap<>();
    /** Every string in every dex string pool - the source for dynamic-name keeps. */
    public final Set<String> allStrings = new HashSet<>();
    /** Classes containing a call to a {@link #DYNAMIC_RESOURCE_METHODS} method. */
    public final Set<String> dynamicResourceClasses = new HashSet<>();
    /** Classes carrying {@code @Keep} - always kept with all their members. */
    public final Set<String> keepAnnotatedClasses = new HashSet<>();
    public final Set<String> keepAnnotatedMethodKeys = new HashSet<>();
    public final Set<String> keepAnnotatedFieldKeys = new HashSet<>();
    /** Classes that declare at least one {@code native} method - JNI bridges. */
    public final Set<String> nativeDeclaringClasses = new HashSet<>();

    public boolean reflectionMode;
    public int classesTotal;

    public static Opcodes opcodesForDex(byte[] dexBytes) {
        try {
            if (dexBytes != null && dexBytes.length >= 8) {
                int version = (dexBytes[4] - '0') * 100 + (dexBytes[5] - '0') * 10 + (dexBytes[6] - '0');
                if (version >= 35 && version <= 999) return Opcodes.forDexVersion(version);
            }
        } catch (Exception ignored) {
        }
        return Opcodes.forDexVersion(35);
    }

    public void build(Map<String, DexBackedDexFile> dexFiles) {
        for (Map.Entry<String, DexBackedDexFile> entry : dexFiles.entrySet()) {
            String dexName = entry.getKey();
            DexBackedDexFile dex = entry.getValue();
            dexOpcodes.put(dexName, dex.getOpcodes());
            List<String> types = new ArrayList<>();
            for (ClassDef classDef : dex.getClasses()) {
                String type = classDef.getType();
                classByType.put(type, classDef);
                originalClasses.put(type, classDef);
                originalClassTypes.add(type);
                String sup = classDef.getSuperclass();
                if (sup != null) superclassByType.put(type, sup);
                List<String> ifaces = classDef.getInterfaces();
                if (ifaces != null && !ifaces.isEmpty()) interfacesByType.put(type, new ArrayList<>(ifaces));
                classToDex.put(type, dexName);
                types.add(type);
            }
            typesByDex.put(dexName, types);
        }
        classesTotal = classByType.size();
        buildClosures();
        buildMemberMaps();
    }

    /** Populates {@link #allStrings} on demand so normal runs avoid copying every DEX string pool. */
    public void harvestStrings(Map<String, DexBackedDexFile> dexFiles) {
        if (dexFiles == null) return;
        for (DexBackedDexFile dex : dexFiles.values()) {
            harvestStrings(dex);
        }
    }

    /** Collects only DEX strings whose exact text appears in {@code allowedNames}. */
    public Set<String> harvestMatchingStrings(Map<String, DexBackedDexFile> dexFiles, Set<String> allowedNames) {
        Set<String> out = new HashSet<>();
        if (dexFiles == null || allowedNames == null || allowedNames.isEmpty()) return out;
        for (DexBackedDexFile dex : dexFiles.values()) {
            harvestMatchingStrings(dex, allowedNames, out);
        }
        return out;
    }

    /** Streaming string filter for a single DEX file. */
    public static void harvestMatchingStrings(DexBackedDexFile dex, Set<String> allowedNames, Set<String> out) {
        if (dex == null || allowedNames == null || allowedNames.isEmpty() || out == null) return;
        try {
            for (String s : dex.getStringSection()) {
                if (s != null && allowedNames.contains(s)) out.add(s);
            }
        } catch (Throwable ignored) {
        }
    }

    /** Builds only member signature maps and hierarchy tables for post-build validation. */
    public void indexForValidation(DexBackedDexFile dex) {
        if (dex == null) return;
        for (ClassDef classDef : dex.getClasses()) {
            String type = classDef.getType();
            originalClassTypes.add(type);
            String sup = classDef.getSuperclass();
            if (sup != null) superclassByType.put(type, sup);
            List<String> ifaces = classDef.getInterfaces();
            if (ifaces != null && !ifaces.isEmpty()) interfacesByType.put(type, new ArrayList<>(ifaces));

            Map<String, Set<String>> sigIndex = new HashMap<>();
            for (Method m : classDef.getMethods()) {
                addMemberKey(sigIndex, methodSigKey(m), methodKey(m));
            }
            methodsBySig.put(type, sigIndex);

            Map<String, Set<String>> fieldSigIndex = new HashMap<>();
            for (Field f : classDef.getFields()) {
                addMemberKey(fieldSigIndex, f.getName() + ":" + f.getType(), fieldKey(f));
            }
            fieldsBySig.put(type, fieldSigIndex);
        }
        classesTotal = originalClassTypes.size();
    }

    public boolean hasOriginalClass(String type) {
        return type != null && (classByType.containsKey(type) || originalClassTypes.contains(type));
    }

    /** Frees heavy DEX backing structures before post-build validation while keeping minimal lookup tables. */
    public void releaseForValidation() {
        classByType.clear();
        originalClasses.clear();
        subclasses.clear();
        allDescendants.clear();
        allAncestors.clear();
        methodByKey.clear();
        fieldByKey.clear();
        allStrings.clear();
        dynamicResourceClasses.clear();
        keepAnnotatedClasses.clear();
        keepAnnotatedMethodKeys.clear();
        keepAnnotatedFieldKeys.clear();
        nativeDeclaringClasses.clear();
        typesByDex.clear();
        classToDex.clear();
        dexOpcodes.clear();
        resolvedMethodCache.clear();
        resolvedFieldCache.clear();
    }

    /** Whole dex string pool - far cheaper than walking every instruction. */
    private void harvestStrings(DexBackedDexFile dex) {
        try {
            for (String s : dex.getStringSection()) {
                if (s != null) allStrings.add(s);
            }
        } catch (Throwable ignored) {
        }
    }

    private void buildClosures() {
        for (Map.Entry<String, ClassDef> e : classByType.entrySet()) {
            String sup = e.getValue().getSuperclass();
            if (sup != null) subclasses.computeIfAbsent(sup, k -> new HashSet<>()).add(e.getKey());
            for (String iface : e.getValue().getInterfaces())
                subclasses.computeIfAbsent(iface, k -> new HashSet<>()).add(e.getKey());
        }
    }

    /** Returns transitive subclass types lazily without materializing closures for every class upfront. */
    public Set<String> getDescendants(String type) {
        if (type == null || !subclasses.containsKey(type)) return Collections.emptySet();
        Set<String> cached = allDescendants.get(type);
        if (cached != null) return cached;
        Set<String> desc = collectDescendants(type);
        if (desc.isEmpty()) return Collections.emptySet();
        if (allDescendants.size() < MAX_CLOSURE_CACHE) allDescendants.put(type, desc);
        return desc;
    }

    /** Returns transitive superclasses and interfaces lazily. */
    public Set<String> getAncestors(String type) {
        if (type == null) return Collections.emptySet();
        Set<String> cached = allAncestors.get(type);
        if (cached != null) return cached;
        String sup = superclassByType.get(type);
        List<String> ifaces = interfacesByType.get(type);
        if (sup == null && (ifaces == null || ifaces.isEmpty())) return Collections.emptySet();
        if ((ifaces == null || ifaces.isEmpty())
                && superclassByType.get(sup) == null
                && interfacesByType.get(sup) == null) {
            return Collections.singleton(sup);
        }
        Set<String> anc = collectAncestors(type);
        if (anc.isEmpty()) return Collections.emptySet();
        if (allAncestors.size() < MAX_CLOSURE_CACHE) allAncestors.put(type, anc);
        return anc;
    }

    /** Single pass: member signature maps, {@code @Keep} flags and reflection/dynamic-resource detection. */
    private void buildMemberMaps() {
        for (ClassDef classDef : classByType.values()) {
            String type = classDef.getType();
            Map<String, Set<String>> sigIndex = new HashMap<>();
            for (Method m : classDef.getMethods()) {
                String key = methodKey(m);
                addMemberKey(sigIndex, methodSigKey(m), key);
                if (hasKeep(m.getAnnotations())) keepAnnotatedMethodKeys.add(key);
            }
            methodsBySig.put(type, sigIndex);
            Map<String, Set<String>> fieldSigIndex = new HashMap<>();
            for (Field f : classDef.getFields()) {
                String key = fieldKey(f);
                addMemberKey(fieldSigIndex, f.getName() + ":" + f.getType(), key);
                if (hasKeep(f.getAnnotations())) keepAnnotatedFieldKeys.add(key);
            }
            fieldsBySig.put(type, fieldSigIndex);
            if (hasKeep(classDef.getAnnotations())) keepAnnotatedClasses.add(type);
            scanClassCode(classDef);
        }
    }

    private static void addMemberKey(Map<String, Set<String>> sigIndex, String sig, String key) {
        Set<String> existing = sigIndex.get(sig);
        if (existing == null) {
            sigIndex.put(sig, Collections.singleton(key));
        } else if (existing.size() == 1) {
            if (!existing.contains(key)) {
                Set<String> merged = new HashSet<>(4);
                merged.addAll(existing);
                merged.add(key);
                sigIndex.put(sig, merged);
            }
        } else {
            existing.add(key);
        }
    }

    private void scanClassCode(ClassDef classDef) {
        boolean dynamicResource = false;
        boolean reflect = false;
        for (Method method : classDef.getMethods()) {
            if ((method.getAccessFlags() & AccessFlags.NATIVE.getValue()) != 0)
                nativeDeclaringClasses.add(classDef.getType());
            MethodImplementation impl = method.getImplementation();
            if (impl == null) continue;
            for (Instruction instruction : impl.getInstructions()) {
                if (!(instruction instanceof ReferenceInstruction)) continue;
                Reference reference = ((ReferenceInstruction) instruction).getReference();
                if (reference instanceof MethodReference ref) {
                    String defining = ref.getDefiningClass();
                    String name = ref.getName();
                    if ("Landroid/content/res/Resources;".equals(defining)
                            && DYNAMIC_RESOURCE_METHODS.contains(name)) {
                        dynamicResource = true;
                    } else if (("Ljava/lang/Class;".equals(defining) && REFLECTION_METHOD_NAMES.contains(name))
                            || defining.startsWith("Ljava/lang/reflect/")) {
                        reflect = true;
                    }
                } else if (reference instanceof TypeReference) {
                    if (((TypeReference) reference).getType().startsWith("Ljava/lang/reflect/"))
                        reflect = true;
                }
            }
        }
        if (dynamicResource) dynamicResourceClasses.add(classDef.getType());
        if (reflect) reflectionMode = true;
    }

    private static boolean hasKeep(Set<? extends Annotation> annotations) {
        if (annotations == null) return false;
        for (Annotation annotation : annotations) {
            if (KEEP_ANNOTATIONS.contains(annotation.getType())) return true;
        }
        return false;
    }

    public boolean isKeepAnnotated(ClassDef classDef) {
        return keepAnnotatedClasses.contains(classDef.getType());
    }

    public boolean isKeepAnnotated(Method method) {
        return keepAnnotatedMethodKeys.contains(methodKey(method));
    }

    public boolean isKeepAnnotated(Field field) {
        return keepAnnotatedFieldKeys.contains(fieldKey(field));
    }

    /** Extracts method references directly to avoid retaining every method batch in heap. */
    public ReferenceExtractor.ReferenceBatch extractMethodBatch(Method method) {
        return ReferenceExtractor.extractMethod(method);
    }

    public ReferenceExtractor.ReferenceBatch extractClassBatch(ClassDef classDef) {
        return ReferenceExtractor.extractClass(classDef);
    }

    /** Kept for caller compatibility; batches are no longer cached in heap. */
    public void clearBatchCaches() {
    }

    private Set<String> collectDescendants(String type) {
        Set<String> out = new HashSet<>();
        Deque<String> stack = new ArrayDeque<>();
        stack.add(type);
        while (!stack.isEmpty()) {
            String current = stack.pop();
            Set<String> children = subclasses.get(current);
            if (children == null) continue;
            for (String child : children) if (out.add(child)) stack.add(child);
        }
        out.remove(type);
        return out;
    }

    private Set<String> collectAncestors(String type) {
        Set<String> out = new HashSet<>();
        Deque<String> stack = new ArrayDeque<>();
        stack.add(type);
        while (!stack.isEmpty()) {
            String current = stack.pop();
            String sup = superclassByType.get(current);
            if (sup != null && out.add(sup)) stack.add(sup);
            List<String> ifaces = interfacesByType.get(current);
            if (ifaces != null) {
                for (String iface : ifaces) if (out.add(iface)) stack.add(iface);
            }
        }
        out.remove(type);
        return out;
    }

    public static String methodKey(Method method) {
        StringBuilder sb = new StringBuilder(64);
        sb.append(method.getDefiningClass()).append("->").append(method.getName()).append('(');
        appendParams(sb, method.getParameterTypes());
        return sb.append(')').append(method.getReturnType()).toString();
    }

    public static String methodRefKey(MethodReference reference) {
        StringBuilder sb = new StringBuilder(64);
        sb.append(reference.getDefiningClass()).append("->").append(reference.getName()).append('(');
        appendParams(sb, reference.getParameterTypes());
        return sb.append(')').append(reference.getReturnType()).toString();
    }

    public static String methodSigKey(MethodReference reference) {
        StringBuilder sb = new StringBuilder(32);
        sb.append(reference.getName()).append('(');
        appendParams(sb, reference.getParameterTypes());
        return sb.append(')').append(reference.getReturnType()).toString();
    }

    public static String methodSigKey(Method method) {
        StringBuilder sb = new StringBuilder(32);
        sb.append(method.getName()).append('(');
        appendParams(sb, method.getParameterTypes());
        return sb.append(')').append(method.getReturnType()).toString();
    }

    private static void appendParams(StringBuilder sb, List<? extends CharSequence> params) {
        if (params == null) return;
        for (int i = 0, size = params.size(); i < size; i++) {
            sb.append(params.get(i));
        }
    }

    public static String fieldKey(Field field) {
        return field.getDefiningClass() + "->" + field.getName() + ":" + field.getType();
    }

    public static String fieldRefKey(FieldReference reference) {
        return reference.getDefiningClass() + "->" + reference.getName() + ":" + reference.getType();
    }

    public static String toType(String dotted) {
        if (dotted == null) return null;
        if (dotted.startsWith("L") && dotted.endsWith(";")) return dotted;
        if (!dotted.contains(".")) return null;
        return "L" + dotted.replace('.', '/') + ";";
    }

    /**
     * Resolves a method reference over the ORIGINAL class hierarchy (Kotlin multifile
     * facades reference an empty class whose methods live in its superclass). Returns the
     * key of the declaring method, or null when resolution reaches a framework class.
     */
    public String resolveMethodKey(MethodReference reference) {
        String refKey = methodRefKey(reference);
        String cached = resolvedMethodCache.get(refKey);
        if (cached != null) return cached.isEmpty() ? null : cached;
        String resolved = resolveMethodKeyUncached(reference);
        if (resolvedMethodCache.size() >= MAX_RESOLVE_CACHE) resolvedMethodCache.clear();
        resolvedMethodCache.put(refKey, resolved == null ? "" : resolved);
        return resolved;
    }

    private String resolveMethodKeyUncached(MethodReference reference) {
        String sig = methodSigKey(reference);
        return resolveMemberKeyUncached(reference.getDefiningClass(), sig, methodsBySig);
    }

    public String resolveFieldKey(FieldReference reference) {
        String refKey = fieldRefKey(reference);
        String cached = resolvedFieldCache.get(refKey);
        if (cached != null) return cached.isEmpty() ? null : cached;
        String resolved = resolveFieldKeyUncached(reference);
        if (resolvedFieldCache.size() >= MAX_RESOLVE_CACHE) resolvedFieldCache.clear();
        resolvedFieldCache.put(refKey, resolved == null ? "" : resolved);
        return resolved;
    }

    private String resolveFieldKeyUncached(FieldReference reference) {
        String sig = reference.getName() + ":" + reference.getType();
        return resolveMemberKeyUncached(reference.getDefiningClass(), sig, fieldsBySig);
    }

    private String resolveMemberKeyUncached(String definingClass, String sig,
                                            Map<String, Map<String, Set<String>>> memberMap) {
        String current = definingClass;
        Deque<String> ifaceQueue = new ArrayDeque<>();
        Set<String> visitedIfaces = new HashSet<>();
        int guard = 0;
        while (current != null && guard++ < 128) {
            if (!hasOriginalClass(current)) break;
            Set<String> keys = memberMap.getOrDefault(current, Collections.emptyMap()).get(sig);
            if (keys != null && !keys.isEmpty()) return keys.iterator().next();
            for (String iface : interfacesByType.getOrDefault(current, Collections.emptyList())) {
                if (visitedIfaces.add(iface)) ifaceQueue.add(iface);
            }
            current = superclassByType.get(current);
        }
        int ifaceGuard = 0;
        while (!ifaceQueue.isEmpty() && ifaceGuard++ < 256) {
            String iface = ifaceQueue.poll();
            if (!hasOriginalClass(iface)) continue;
            Set<String> keys = memberMap.getOrDefault(iface, Collections.emptyMap()).get(sig);
            if (keys != null && !keys.isEmpty()) return keys.iterator().next();
            for (String parentIface : interfacesByType.getOrDefault(iface, Collections.emptyList())) {
                if (visitedIfaces.add(parentIface)) ifaceQueue.add(parentIface);
            }
        }
        return null;
    }
}
