package io.github.abdurazaaqmohammed.re.apk.deepopt;

import io.github.abdurazaaqmohammed.re.apk.deepopt.DexIndex;
import io.github.abdurazaaqmohammed.re.apk.deepopt.OptimizerReport;
import io.github.abdurazaaqmohammed.re.apk.deepopt.ReferenceExtractor;

import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Field;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.reference.FieldReference;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.dexlib2.iface.reference.Reference;
import com.android.tools.smali.dexlib2.iface.reference.StringReference;

import io.github.abdurazaaqmohammed.util.io.TransferControl;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Seeds + worklist reachability fixpoint over the working classes ({@link DexIndex#classByType}).
 * Kept sets are recomputed from the roots on every {@link #run()}; this is what lets the
 * empty-method cascade drop now-unreachable members between passes.
 *
 * Beyond instruction references, class-level batches (annotations, field initial values)
 * also keep classes whose fully-qualified name appears as an annotation/value string, and
 * {@code @Keep}-annotated classes/members are always kept.
 */
public class ReachabilityAnalyzer {

    private final DexIndex index;
    private final Set<String> keptClasses;
    private final Set<String> keptMethodKeys;
    private final Set<String> keptFieldKeys;
    private final OptimizerReport report;
    private final Deque<ReferenceExtractor.ReferenceBatch> pendingClassBatches = new ArrayDeque<>();
    private final Set<String> dispatchedVirtualSigs = new HashSet<>();
    private final Set<String> dispatchedDirectSigs = new HashSet<>();
    private TransferControl control;

    private Set<String> componentClasses = Collections.emptySet();
    private Set<String> classRoots = Collections.emptySet();
    private Set<String> methodRoots = Collections.emptySet();
    private Set<String> nativeKeepClasses = Collections.emptySet();
    private Set<String> nativeStrings = Collections.emptySet();
    private boolean forceReflectionMode;

    public ReachabilityAnalyzer(DexIndex index, Set<String> keptClasses, Set<String> keptMethodKeys,
                                Set<String> keptFieldKeys, OptimizerReport report) {
        this.index = index;
        this.keptClasses = keptClasses;
        this.keptMethodKeys = keptMethodKeys;
        this.keptFieldKeys = keptFieldKeys;
        this.report = report;
    }

    public void setRoots(Set<String> componentClasses, Set<String> classRoots, Set<String> methodRoots) {
        this.componentClasses = componentClasses;
        this.classRoots = classRoots;
        this.methodRoots = methodRoots;
    }

    /** Set when packers/plugin payloads are detected - apply the string-literal conservative pass. */
    public void setForceReflectionMode(boolean force) {
        this.forceReflectionMode = force;
    }

    /** Classes found in native libraries: JNI can reach any member, private included. */
    public void setNativeKeepClasses(Set<String> types) {
        this.nativeKeepClasses = types == null ? Collections.emptySet() : types;
    }

    /** Printable strings from native libraries: member names JNI may look up by name. */
    public void setNativeStrings(Set<String> strings) {
        this.nativeStrings = strings == null ? Collections.emptySet() : strings;
    }

    public void setControl(TransferControl control) {
        this.control = control;
    }

    /** Frees working queues and root references once reachability and cascade passes complete. */
    public void release() {
        pendingClassBatches.clear();
        dispatchedVirtualSigs.clear();
        dispatchedDirectSigs.clear();
        componentClasses = Collections.emptySet();
        classRoots = Collections.emptySet();
        methodRoots = Collections.emptySet();
        nativeKeepClasses = Collections.emptySet();
        nativeStrings = Collections.emptySet();
    }

    public void run() {
        if (control != null) control.checkpoint();
        keptClasses.clear();
        keptMethodKeys.clear();
        keptFieldKeys.clear();
        pendingClassBatches.clear();
        dispatchedVirtualSigs.clear();
        dispatchedDirectSigs.clear();
        Deque<Method> worklist = new ArrayDeque<>();

        for (String dotted : classRoots) {
            String type = DexIndex.toType(dotted);
            if (type != null) addKeptClass(type, worklist);
        }
        for (String type : componentClasses) addKeptClass(type, worklist);
        for (String type : index.keepAnnotatedClasses) addKeptClass(type, worklist);
        for (ClassDef classDef : index.classByType.values()) {
            for (Method method : classDef.getMethods()) {
                if (methodRoots.contains(method.getName())) keepMethod(method, worklist);
            }
        }
        fixpoint(worklist);

        if (index.reflectionMode || forceReflectionMode) {
            if (control != null) control.checkpoint();
            report.reflectionMode = true;
            reflectionSeeds(worklist);
            fixpoint(worklist);
        }
    }

    private void fixpoint(Deque<Method> worklist) {
        Set<String> processed = new HashSet<>();
        int steps = 0;
        while (!worklist.isEmpty() || !pendingClassBatches.isEmpty()) {
            if (control != null && (++steps & 0xFF) == 0) control.checkpoint();
            if (!pendingClassBatches.isEmpty()) {
                handleClassBatch(pendingClassBatches.poll(), worklist);
                continue;
            }
            Method method = worklist.poll();
            if (!processed.add(DexIndex.methodKey(method))) continue;
            ReferenceExtractor.ReferenceBatch batch = index.extractMethodBatch(method);
            handleBatch(batch, worklist);
        }
    }

    private void handleBatch(ReferenceExtractor.ReferenceBatch batch, Deque<Method> worklist) {
        for (ReferenceExtractor.MethodCall call : batch.calls) dispatchMethod(call, worklist);
        for (FieldReference ref : batch.fields) keepField(ref, worklist);
        for (String type : batch.types) addKeptClass(type, worklist);
    }

    /**
     * Class-level batch: annotations, field initial values and class-name strings they
     * carry. A string that resolves to an app class keeps that class (Room/Glide-style
     * frameworks read class names from annotation values).
     */
    private void handleClassBatch(ReferenceExtractor.ReferenceBatch batch, Deque<Method> worklist) {
        handleBatch(batch, worklist);
        for (String s : batch.strings) {
            String type = DexIndex.toType(s);
            if (type != null && index.classByType.containsKey(type)) addKeptClass(type, worklist);
        }
    }

    private void dispatchMethod(ReferenceExtractor.MethodCall call, Deque<Method> worklist) {
        MethodReference ref = call.reference;
        String defClass = ref.getDefiningClass();
        String sig = DexIndex.methodSigKey(ref);
        String name = call.opcode == null ? null : call.opcode.name;
        if (call.opcode == null || name.startsWith("invoke-custom") || name.startsWith("invoke-polymorphic")
                || (!name.startsWith("invoke-direct") && !name.startsWith("invoke-static") && !name.startsWith("invoke-super"))) {
            keepSignatureIn(defClass, sig, worklist);
            if (defClass != null && dispatchedVirtualSigs.add(defClass + "#" + sig)) {
                for (String sub : index.getDescendants(defClass)) {
                    if (keptClasses.contains(sub)) keepSignatureInKeptType(sub, sig, worklist);
                }
            }
        } else {
            keepSignatureIn(defClass, sig, worklist);
        }
    }

    /**
     * Keeps the matching method in the defining class and every app ancestor, because
     * ART resolves method references up the superclass chain (e.g. Kotlin multifile
     * facades emit invoke-static against an empty facade class).
     */
    private void keepSignatureIn(String type, String sig, Deque<Method> worklist) {
        if (type == null) return;
        addKeptClass(type, worklist);
        if (!dispatchedDirectSigs.add(type + "#" + sig)) return;
        keepSignatureInKeptType(type, sig, worklist);
        for (String ancestor : index.getAncestors(type)) {
            keepSignatureInKeptType(ancestor, sig, worklist);
        }
    }

    private void keepSignatureInKeptType(String type, String sig, Deque<Method> worklist) {
        Set<String> keys = index.methodsBySig.getOrDefault(type, Collections.emptyMap()).get(sig);
        if (keys == null) return;
        ClassDef classDef = null;
        for (String key : keys) {
            if (keptMethodKeys.add(key)) {
                if (classDef == null) classDef = index.classByType.get(type);
                if (classDef != null) {
                    Method method = findMethodByKey(classDef, key);
                    if (method != null) worklist.add(method);
                }
            }
        }
    }

    private static Method findMethodByKey(ClassDef classDef, String targetKey) {
        for (Method m : classDef.getMethods()) {
            if (DexIndex.methodKey(m).equals(targetKey)) return m;
        }
        return null;
    }

    private void keepField(FieldReference ref, Deque<Method> worklist) {
        addKeptClass(ref.getDefiningClass(), worklist);
        addKeptClass(ref.getType(), worklist);
        keptFieldKeys.add(DexIndex.fieldRefKey(ref));
        String resolved = index.resolveFieldKey(ref);
        if (resolved != null) keptFieldKeys.add(resolved);
    }

    private void keepMethod(Method method, Deque<Method> worklist) {
        addKeptClass(method.getDefiningClass(), worklist);
        String key = DexIndex.methodKey(method);
        if (keptMethodKeys.add(key)) worklist.add(method);
    }

    private void addKeptClass(String type, Deque<Method> worklist) {
        if (type == null) return;
        int i = 0;
        while (i < type.length() && type.charAt(i) == '[') i++;
        if (i > 0) type = type.substring(i);
        if (!type.startsWith("L")) return;
        if (!keptClasses.add(type)) return;
        ClassDef classDef = index.classByType.get(type);
        if (classDef == null) return;
        keepEntryMembers(classDef, worklist);
        for (Method method : classDef.getMethods()) {
            if ((method.getAccessFlags() & AccessFlags.PRIVATE.getValue()) != 0) continue;
            keepMethod(method, worklist);
        }
        pendingClassBatches.add(index.extractClassBatch(classDef));
        if (classDef.getSuperclass() != null) addKeptClass(classDef.getSuperclass(), worklist);
        for (String iface : classDef.getInterfaces()) addKeptClass(iface, worklist);
        if (type.startsWith("L") && type.endsWith(";") && !type.endsWith("Parcelizer;")) {
            String parcelizer = type.substring(0, type.length() - 1) + "Parcelizer;";
            if (index.classByType.containsKey(parcelizer)) {
                addKeptClass(parcelizer, worklist);
            }
        }
    }

    private void keepEntryMembers(ClassDef classDef, Deque<Method> worklist) {
        String type = classDef.getType();
        boolean component = componentClasses.contains(type);
        boolean serializable = classDef.getInterfaces().contains("Ljava/io/Serializable;");
        boolean externalizable = classDef.getInterfaces().contains("Ljava/io/Externalizable;");
        boolean parcelable = classDef.getInterfaces().contains("Landroid/os/Parcelable;");
        Set<String> ancestors = index.getAncestors(type);
        boolean versionedParcelable = classDef.getInterfaces().contains("Landroidx/versionedparcelable/VersionedParcelable;")
                || ancestors.contains("Landroidx/versionedparcelable/VersionedParcelable;");
        boolean enumType = "Ljava/lang/Enum;".equals(classDef.getSuperclass());
        boolean keepAll = index.isKeepAnnotated(classDef)
                || nativeKeepClasses.contains(type)
                || type.endsWith("Parcelizer;");
        for (Method method : classDef.getMethods()) {
            String name = method.getName();
            boolean entry = keepAll || index.isKeepAnnotated(method)
                    || name.equals("<init>") || name.equals("<clinit>")
                    || (method.getAccessFlags() & AccessFlags.NATIVE.getValue()) != 0
                    || name.startsWith("on")
                    || name.equals("attachBaseContext") || name.equals("finalize")
                    || component || enumType
                    || isMain(method)
                    || (serializable && (name.equals("writeObject") || name.equals("readObject")
                    || name.equals("readObjectNoData") || name.equals("readResolve")))
                    || (externalizable && (name.equals("readExternal") || name.equals("writeExternal")))
                    || (parcelable && (name.equals("writeToParcel") || name.equals("describeContents")));
            if (entry) keepMethod(method, worklist);
        }
        for (Field field : classDef.getFields()) {
            String name = field.getName();
            boolean entryField = keepAll || index.isKeepAnnotated(field)
                    || component || enumType || serializable || externalizable
                    || parcelable || versionedParcelable
                    || name.equals("serialVersionUID")
                    || (parcelable && name.equals("CREATOR"));
            if (entryField) {
                keptFieldKeys.add(DexIndex.fieldKey(field));
                addKeptClass(field.getType(), worklist);
            }
        }
    }

    private boolean isMain(Method method) {
        if (!"main".equals(method.getName())) return false;
        List<? extends CharSequence> params = method.getParameterTypes();
        return params.size() == 1 && "[Ljava/lang/String;".equals(params.get(0).toString())
                && "V".equals(method.getReturnType());
    }

    private void reflectionSeeds(Deque<Method> worklist) {
        Set<String> strings = new HashSet<>();
        for (String s : nativeStrings) addIfReflectionCandidate(s, strings);
        Set<String> scannedClasses = new HashSet<>();
        Set<String> scannedMethods = new HashSet<>();
        boolean changed = true;
        int steps = 0;
        while (changed) {
            changed = false;
            collectNewKeptStrings(scannedClasses, scannedMethods, strings);
            for (String s : strings) {
                if (control != null && (++steps & 0xFF) == 0) control.checkpoint();
                String type = DexIndex.toType(s);
                if (type != null && index.classByType.containsKey(type) && !keptClasses.contains(type)) {
                    addKeptClass(type, worklist);
                    changed = true;
                }
            }
            for (String type : new HashSet<>(keptClasses)) {
                if (control != null && (++steps & 0xFF) == 0) control.checkpoint();
                ClassDef classDef = index.classByType.get(type);
                if (classDef == null) continue;
                for (Method method : classDef.getMethods()) {
                    if (strings.contains(method.getName())
                            && keptMethodKeys.add(DexIndex.methodKey(method))) {
                        worklist.add(method);
                        changed = true;
                    }
                }
                for (Field field : classDef.getFields()) {
                    if (strings.contains(field.getName())
                            && keptFieldKeys.add(DexIndex.fieldKey(field))) {
                        addKeptClass(field.getType(), worklist);
                        changed = true;
                    }
                }
            }
            if (changed) fixpoint(worklist);
        }
    }

    /** Incrementally gathers only class-name / identifier strings from newly kept classes and methods. */
    private void collectNewKeptStrings(Set<String> scannedClasses, Set<String> scannedMethods,
                                       Set<String> out) {
        int steps = 0;
        for (String type : keptClasses) {
            if (control != null && (++steps & 0xFF) == 0) control.checkpoint();
            ClassDef classDef = index.classByType.get(type);
            if (classDef == null) continue;
            if (scannedClasses.add(type)) {
                for (String s : index.extractClassBatch(classDef).strings) {
                    addIfReflectionCandidate(s, out);
                }
            }
            for (Method method : classDef.getMethods()) {
                String key = DexIndex.methodKey(method);
                if (!keptMethodKeys.contains(key) || !scannedMethods.add(key)) continue;
                collectMethodStrings(method, out);
            }
        }
    }

    private void collectMethodStrings(Method method, Set<String> out) {
        MethodImplementation impl = method.getImplementation();
        if (impl == null) return;
        for (Instruction instruction : impl.getInstructions()) {
            if (!(instruction instanceof ReferenceInstruction)) continue;
            Reference reference = ((ReferenceInstruction) instruction).getReference();
            if (reference instanceof StringReference) {
                addIfReflectionCandidate(((StringReference) reference).getString(), out);
            }
        }
    }

    private void addIfReflectionCandidate(String s, Set<String> out) {
        if (s == null || s.isEmpty() || s.length() > 200) return;
        String type = DexIndex.toType(s);
        if (type != null && index.classByType.containsKey(type)) {
            out.add(s);
            return;
        }
        if (isJavaIdentifier(s)) out.add(s);
    }

    private static boolean isJavaIdentifier(String s) {
        if (!Character.isJavaIdentifierStart(s.charAt(0))) return false;
        for (int i = 1; i < s.length(); i++) {
            if (!Character.isJavaIdentifierPart(s.charAt(i))) return false;
        }
        return true;
    }
}
