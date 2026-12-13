package io.github.abdurazaaqmohammed.feature.apk.deepopt;

import io.github.abdurazaaqmohammed.feature.apk.deepopt.DexIndex;
import io.github.abdurazaaqmohammed.feature.apk.deepopt.OptimizerReport;

import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Field;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.MethodParameter;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.writer.io.MemoryDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.reandroid.apk.ApkModule;
import com.reandroid.archive.ByteInputSource;
import com.reandroid.archive.InputSource;

import io.github.abdurazaaqmohammed.feature.apk.DexDebugStripper;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * Rebuilds the dexes from the kept sets. Per dex, in original order, only dexes that
 * actually changed are rewritten (a {@link DexPool} interned through a
 * {@link MemoryDataStore}); untouched dexes keep their original bytes. Dexes with no kept
 * classes are dropped — except {@code classes.dex}, which is always kept present (empty
 * but valid) while any other dex exists, for legacy ART safety.
 */
public final class DexRebuilder {

    private DexRebuilder() {
    }

    public static void rebuild(ApkModule module, DexIndex index, Set<String> keptClasses,
                               Set<String> keptMethodKeys, Set<String> keptFieldKeys,
                               Set<String> modifiedClasses, boolean removeClasses,
                               boolean removeMethods, boolean removeFields,
                               OptimizerReport report) throws IOException {
        rebuild(module, index, keptClasses, keptMethodKeys, keptFieldKeys, modifiedClasses,
                removeClasses, removeMethods, removeFields, true, report);
    }

    public static void rebuild(ApkModule module, DexIndex index, Set<String> keptClasses,
                               Set<String> keptMethodKeys, Set<String> keptFieldKeys,
                               Set<String> modifiedClasses, boolean removeClasses,
                               boolean removeMethods, boolean removeFields, boolean preserveDebug,
                               OptimizerReport report) throws IOException {
        rebuild(module, index, keptClasses, keptMethodKeys, keptFieldKeys, modifiedClasses,
                removeClasses, removeMethods, removeFields, preserveDebug, report, null);
    }

    public static void rebuild(ApkModule module, DexIndex index, Set<String> keptClasses,
                               Set<String> keptMethodKeys, Set<String> keptFieldKeys,
                               Set<String> modifiedClasses, boolean removeClasses,
                               boolean removeMethods, boolean removeFields, boolean preserveDebug,
                               OptimizerReport report, TransferControl control) throws IOException {
        if (!removeClasses && !removeMethods && !removeFields && preserveDebug
                && (modifiedClasses == null || modifiedClasses.isEmpty())) {
            report.log("No DEX modifications requested - keeping original DEXes");
            return;
        }
        int removedClasses = 0;
        int removedMethods = 0;
        int removedFields = 0;
        boolean multiDex = index.typesByDex.size() > 1;
        List<String> dexOrder = new ArrayList<>(index.typesByDex.keySet());
        for (int dexIndex2 = 0; dexIndex2 < dexOrder.size(); dexIndex2++) {
            if (control != null) control.checkpoint();
            String dexName = dexOrder.get(dexIndex2);
            List<String> types = index.typesByDex.get(dexName);
            List<ClassDef> kept = new ArrayList<>(types.size());
            boolean dexModified = false;
            int processed = 0;
            for (String type : types) {
                if (control != null && (++processed & 0x7F) == 0) control.checkpoint();
                if (removeClasses && !keptClasses.contains(type)) {
                    removedClasses++;
                    dexModified = true;
                    continue;
                }
                ClassDef classDef = index.classByType.get(type);
                if (classDef == null) {
                    removedClasses++;
                    dexModified = true;
                    continue;
                }
                List<Method> direct = new ArrayList<>();
                List<Method> virtual = new ArrayList<>();
                boolean memberRemoved = false;
                for (Method m : classDef.getDirectMethods()) {
                    if (!removeMethods
                            || keptMethodKeys.contains(DexIndex.methodKey(m))
                            || (m.getAccessFlags() & AccessFlags.PRIVATE.getValue()) == 0) direct.add(m);
                    else { removedMethods++; memberRemoved = true; }
                }
                for (Method m : classDef.getVirtualMethods()) {
                    if (!removeMethods
                            || keptMethodKeys.contains(DexIndex.methodKey(m))
                            || (m.getAccessFlags() & AccessFlags.PRIVATE.getValue()) == 0) virtual.add(m);
                    else { removedMethods++; memberRemoved = true; }
                }
                List<Field> staticFields = new ArrayList<>();
                List<Field> instanceFields = new ArrayList<>();
                for (Field f : classDef.getStaticFields()) {
                    if (!removeFields
                            || keptFieldKeys.contains(DexIndex.fieldKey(f))
                            || (f.getAccessFlags() & AccessFlags.PRIVATE.getValue()) == 0) staticFields.add(f);
                    else { removedFields++; memberRemoved = true; }
                }
                for (Field f : classDef.getInstanceFields()) {
                    if (!removeFields
                            || keptFieldKeys.contains(DexIndex.fieldKey(f))
                            || (f.getAccessFlags() & AccessFlags.PRIVATE.getValue()) == 0) instanceFields.add(f);
                    else { removedFields++; memberRemoved = true; }
                }
                ClassDef built;
                if (memberRemoved || modifiedClasses.contains(type)) {
                    dexModified = true;
                    built = new ImmutableClassDef(type, classDef.getAccessFlags(), classDef.getSuperclass(),
                            classDef.getInterfaces(), classDef.getSourceFile(), classDef.getAnnotations(),
                            staticFields, instanceFields, direct, virtual);
                } else {
                    built = classDef;
                }
                if (!preserveDebug && hasDebugInfo(built)) {
                    dexModified = true;
                    built = DexDebugStripper.strip(built);
                }
                kept.add(built);
            }
            if (kept.isEmpty()) {
                // ART's multidex enumeration opens classesN.dex strictly sequentially and
                // stops at the first missing number - a deleted middle dex makes every
                // later dex invisible. Only drop an empty dex when nothing follows it.
                boolean hasLaterDex = dexIndex2 < dexOrder.size() - 1;
                if (multiDex && hasLaterDex) {
                    writeEmptyDex(module, dexName, index);
                    report.log("Rewrote empty " + dexName + " (multidex numbering must stay contiguous)");
                } else {
                    module.getZipEntryMap().remove(dexName);
                    report.log("Removed empty dex: " + dexName);
                }
                continue;
            }
            if (!dexModified) {
                kept.clear();
                continue;
            }
            DexPool pool = new DexPool(index.dexOpcodes.getOrDefault(dexName, Opcodes.forDexVersion(35)));
            for (ClassDef classDef : kept) pool.internClass(classDef);
            kept.clear();
            MemoryDataStore store = new MemoryDataStore();
            pool.writeTo(store);
            module.add(new ByteInputSource(Arrays.copyOf(store.getData(), store.getSize()), dexName));
            report.log("Rewrote " + dexName + " (" + types.size() + " scanned)");
        }
        report.classesRemoved = removedClasses;
        report.methodsRemoved += removedMethods;
        report.fieldsRemoved += removedFields;
    }

    /**
     * Streams DEX files one by one when only debug info needs to be stripped (no class/member
     * pruning), keeping peak heap usage proportional to a single DEX.
     */
    public static void stripDebugStreaming(ApkModule module, OptimizerReport report,
                                           TransferControl control) throws IOException {
        if (module == null) return;
        List<String> dexNames = new ArrayList<>();
        for (InputSource source : module.getInputSources()) {
            String name = source.getName();
            if (name != null && name.matches("classes\\d*\\.dex")) dexNames.add(name);
        }
        for (String dexName : dexNames) {
            if (control != null) control.checkpoint();
            InputSource source = module.getInputSource(dexName);
            if (source == null) continue;
            byte[] bytes;
            try (InputStream is = source.openStream(); ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                byte[] buf = new byte[8192];
                int len;
                while ((len = is.read(buf)) != -1) bos.write(buf, 0, len);
                bytes = bos.toByteArray();
            }
            Opcodes opcodes = DexIndex.opcodesForDex(bytes);
            DexBackedDexFile dex = new DexBackedDexFile(opcodes, bytes);
            boolean anyDebug = false;
            int checked = 0;
            for (ClassDef classDef : dex.getClasses()) {
                if (control != null && (++checked & 0x7F) == 0) control.checkpoint();
                if (hasDebugInfo(classDef)) {
                    anyDebug = true;
                    break;
                }
            }
            if (!anyDebug) continue;
            DexPool pool = new DexPool(opcodes);
            checked = 0;
            for (ClassDef classDef : dex.getClasses()) {
                if (control != null && (++checked & 0x7F) == 0) control.checkpoint();
                pool.internClass(DexDebugStripper.strip(classDef));
            }
            MemoryDataStore store = new MemoryDataStore();
            pool.writeTo(store);
            module.add(new ByteInputSource(Arrays.copyOf(store.getData(), store.getSize()), dexName));
            if (report != null) report.log("Stripped debug info from " + dexName);
        }
    }

    private static void writeEmptyDex(ApkModule module, String dexName, DexIndex index) throws IOException {
        DexPool pool = new DexPool(index.dexOpcodes.getOrDefault(dexName, Opcodes.forDexVersion(35)));
        MemoryDataStore store = new MemoryDataStore();
        pool.writeTo(store);
        module.add(new ByteInputSource(Arrays.copyOf(store.getData(), store.getSize()), dexName));
    }

    private static boolean hasDebugInfo(ClassDef classDef) {
        if (classDef.getSourceFile() != null) return true;
        for (Method m : classDef.getMethods()) {
            for (MethodParameter p : m.getParameters()) {
                if (p.getName() != null) return true;
            }
            MethodImplementation impl = m.getImplementation();
            if (impl != null && impl.getDebugItems().iterator().hasNext()) return true;
        }
        return false;
    }
}