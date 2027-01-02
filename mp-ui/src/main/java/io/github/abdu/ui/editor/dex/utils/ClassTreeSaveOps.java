package io.github.abdu.ui.editor.dex.utils;

import com.android.tools.smali.dexlib2.iface.ClassDef;
import io.github.abdu.domain.editor.dex.ClassNameRules;
import io.github.abdu.domain.editor.dex.SharedSmaliUtils;
import io.github.abdu.ui.editor.dex.smali.SmaliHelper;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

// ClassTree class-save, rename, and smali-cache operations. Bodies move verbatim from ClassTree.
public final class ClassTreeSaveOps {

    public static void saveClassDef(ClassTree host, ClassDef classDef) {
        String type = classDef.getType().substring(1, classDef.getType().length() - 1);
        synchronized (host.editLock) {
            // Bump before mutating, so a pass that is compiling this dex from an earlier
            // generation will discard its (now stale) result instead of overwriting this save.
            ClassTreeAutoSaveOps.bumpDexForType(host, type);
            host.pendingSmaliMap.remove(type);
            host.pureSmaliCache.remove(type);

            host.classMap.put(type, classDef);

            String rawType = ClassNameRules.defaultInstance.typeNameToDescriptor(type);
            Integer index = host.classDefIndex.get(rawType);
            if (index != null && index >= 0 && index < host.classDefList.size()) {
                host.classDefList.set(index, classDef);
            } else {
                synchronized (host.classDefList) {
                    boolean found = false;
                    for (int i = 0; i < host.classDefList.size(); i++) {
                        ClassDef existingDef = host.classDefList.get(i);
                        String existingType = existingDef.getType();
                        if (existingType.equals(rawType)) {
                            host.classDefList.set(i, classDef);
                            host.classDefIndex.put(rawType, i);
                            found = true;
                            break;
                        }
                    }
                    if (!found) {
                        host.classDefIndex.put(rawType, host.classDefList.size());
                        host.classDefList.add(classDef);
                    }
                }
            }

            recordEditedClass(host, type);
        }
        host.saveStateListener.accept(true, false);
    }

    public static Map<String, ClassDef> snapshotClassMap(ClassTree host) {
        synchronized (host.editLock) {
            return host.classMap != null ? new LinkedHashMap<>(host.classMap) : Collections.emptyMap();
        }
    }

    public static void applyClassRenames(ClassTree host, Map<String, String> renameMap,
                                  Map<String, ClassDef> assembledDefs,
                                  Map<String, String> rawPendingSmali) {
        if (renameMap == null || renameMap.isEmpty() || assembledDefs == null) {
            return;
        }
        Set<String> touchedDexes = new HashSet<>();
        synchronized (host.editLock) {
            String fallbackDex = !host.dexClassMap.isEmpty() ? host.dexClassMap.keySet().iterator().next() : "classes.dex";
            Map<String, String> oldDexByOldSlash = new HashMap<>(renameMap.size() * 2);
            Map<String, String> newDexOwnership = new HashMap<>(renameMap.size() * 2);
            Map<String, Set<String>> removedRawTypesByDex = new HashMap<>();
            Map<String, List<String>> addedRawTypesByDex = new HashMap<>();
            Set<String> renamedTargets = new HashSet<>(renameMap.values());

            // Phase 0: compute all affected DEX files first so we can bump generations
            // BEFORE mutating any shared collection.
            for (Map.Entry<String, String> e : renameMap.entrySet()) {
                String oldSlash = e.getKey();
                String newSlash = e.getValue();
                String fileName = host.typeToDexMap.get("L" + oldSlash + ";");
                if (fileName == null) fileName = fallbackDex;
                oldDexByOldSlash.put(oldSlash, fileName);
                newDexOwnership.put(newSlash, fileName);
                touchedDexes.add(fileName);
                removedRawTypesByDex.computeIfAbsent(fileName, k -> new HashSet<>()).add("L" + oldSlash + ";");
                if (assembledDefs.containsKey(newSlash)) {
                    addedRawTypesByDex.computeIfAbsent(fileName, k -> new ArrayList<>()).add("L" + newSlash + ";");
                }
            }
            for (String cls : assembledDefs.keySet()) {
                if (!renamedTargets.contains(cls)) {
                    String dex = host.typeToDexMap.get(ClassNameRules.defaultInstance.typeNameToDescriptor(cls));
                    if (dex != null) touchedDexes.add(dex);
                }
            }
            if (rawPendingSmali != null) {
                for (String cls : rawPendingSmali.keySet()) {
                    if (!renamedTargets.contains(cls)) {
                        String dex = host.typeToDexMap.get(ClassNameRules.defaultInstance.typeNameToDescriptor(cls));
                        if (dex != null) touchedDexes.add(dex);
                    }
                }
            }

            // Bump generations BEFORE any mutation so any in-flight background autosave discards itself.
            for (String dex : touchedDexes) {
                ClassTreeAutoSaveOps.dexGen(host, dex).incrementAndGet();
            }

            // Step A & B: evict all old entries first so overlapping package renames cannot collide.
            Deque<Integer> freeIndices = new ArrayDeque<>();
            for (Map.Entry<String, String> e : renameMap.entrySet()) {
                String oldSlash = e.getKey();
                String rawOld = "L" + oldSlash + ";";
                String fileName = oldDexByOldSlash.getOrDefault(oldSlash, fallbackDex);

                host.typeToDexMap.remove(rawOld);
                host.classMap.remove(oldSlash);
                host.pendingSmaliMap.remove(oldSlash);
                host.pureSmaliCache.remove(oldSlash);
                HashSet<String> editedSet = host.editedClassMap.get(fileName);
                if (editedSet != null) editedSet.remove(oldSlash);

                Integer oldIdx = host.classDefIndex.remove(rawOld);
                if (oldIdx != null && oldIdx >= 0 && oldIdx < host.classDefList.size()) {
                    freeIndices.addLast(oldIdx);
                }
            }

            // Swap a fresh class-name list per affected DEX so any concurrent reader finishes safely.
            Set<String> dexesWithListChanges = new HashSet<>(removedRawTypesByDex.keySet());
            dexesWithListChanges.addAll(addedRawTypesByDex.keySet());
            for (String dexName : dexesWithListChanges) {
                List<String> oldList = host.dexClassMap.get(dexName);
                Set<String> removed = removedRawTypesByDex.getOrDefault(dexName, Collections.emptySet());
                List<String> added = addedRawTypesByDex.getOrDefault(dexName, Collections.emptyList());
                int initCap = (oldList != null ? oldList.size() : 0) + added.size() + 4;
                List<String> updatedList = new ArrayList<>(initCap);
                Set<String> seen = new HashSet<>(initCap * 2);
                if (oldList != null) {
                    for (String raw : oldList) {
                        if (!removed.contains(raw) && seen.add(raw)) {
                            updatedList.add(raw);
                        }
                    }
                }
                for (String rawNew : added) {
                    if (seen.add(rawNew)) {
                        updatedList.add(rawNew);
                    }
                }
                host.dexClassMap.put(dexName, updatedList);
            }

            // Step C: insert all renamed classes preserving their original DEX assignment.
            for (String newSlash : renameMap.values()) {
                ClassDef newDef = assembledDefs.get(newSlash);
                if (newDef == null) continue;
                String fileName = newDexOwnership.getOrDefault(newSlash, fallbackDex);
                String rawNew = "L" + newSlash + ";";

                HashSet<String> deleted = host.deletedClassJson.get(fileName);
                if (deleted != null) {
                    synchronized (deleted) {
                        deleted.remove(newSlash);
                    }
                }

                host.typeToDexMap.put(rawNew, fileName);
                host.classMap.put(newSlash, newDef);
                host.pendingSmaliMap.remove(newSlash);
                host.pureSmaliCache.remove(newSlash);

                synchronized (host.classDefList) {
                    Integer existingIdx = host.classDefIndex.get(rawNew);
                    if (existingIdx != null && existingIdx >= 0 && existingIdx < host.classDefList.size()) {
                        host.classDefList.set(existingIdx, newDef);
                    } else if (!freeIndices.isEmpty()) {
                        int idx = freeIndices.removeFirst();
                        host.classDefList.set(idx, newDef);
                        host.classDefIndex.put(rawNew, idx);
                    } else {
                        host.classDefIndex.put(rawNew, host.classDefList.size());
                        host.classDefList.add(newDef);
                    }
                }
                recordEditedClass(host, newSlash);
            }

            // Clean up any leftover dead slots when renamed targets reused previously-deleted entries.
            if (!freeIndices.isEmpty()) {
                synchronized (host.classDefList) {
                    List<Integer> deadIndices = new ArrayList<>(freeIndices);
                    Collections.sort(deadIndices, Collections.reverseOrder());
                    for (int deadIdx : deadIndices) {
                        if (deadIdx >= 0 && deadIdx < host.classDefList.size()) {
                            host.classDefList.remove(deadIdx);
                        }
                    }
                    host.classDefIndex.clear();
                    for (int i = 0; i < host.classDefList.size(); i++) {
                        host.classDefIndex.put(host.classDefList.get(i).getType(), i);
                    }
                }
            }

            // Step D: update non-renamed referencing classes.
            for (Map.Entry<String, ClassDef> e : assembledDefs.entrySet()) {
                String cls = e.getKey();
                if (renamedTargets.contains(cls)) continue;
                ClassDef def = e.getValue();
                host.pendingSmaliMap.remove(cls);
                host.pureSmaliCache.remove(cls);
                host.classMap.put(cls, def);
                String rawType = ClassNameRules.defaultInstance.typeNameToDescriptor(cls);
                Integer idx = host.classDefIndex.get(rawType);
                if (idx != null && idx >= 0 && idx < host.classDefList.size()) {
                    host.classDefList.set(idx, def);
                }
                recordEditedClass(host, cls);
            }

            if (rawPendingSmali != null) {
                for (Map.Entry<String, String> e : rawPendingSmali.entrySet()) {
                    String cls = e.getKey();
                    if (renamedTargets.contains(cls)) continue;
                    host.pendingSmaliMap.put(cls, e.getValue());
                    host.pureSmaliCache.remove(cls);
                    recordEditedClass(host, cls);
                }
            }

            host.tree = host.new Tree(host.classMap);
            ClassTreeLoadOps.saveDeletedClasses(host);
        }
        host.saveStateListener.accept(true, false);
        ClassTreeAutoSaveOps.scheduleAutoSave(host);
    }

    public static void saveClassDefIfChanged(ClassTree host, ClassDef classDef, String code) {
        String type = classDef.getType().substring(1, classDef.getType().length() - 1);
        if (isSameAsCachedSmali(host, type, code)) {
            return;
        }
        saveClassDef(host, classDef);
    }

    public static boolean isSameAsCachedSmali(ClassTree host, String typeKey, String smaliWithHeader) {
        String cached = host.pureSmaliCache.get(typeKey);
        if (cached == null || host.pendingSmaliMap.containsKey(typeKey)) return false;
        return cached.equals(SmaliHelper.stripSmaliHeader(smaliWithHeader));
    }

    public static String getSmaliByType(ClassTree host, ClassDef classDef) throws Exception {
        String type = classDef.getType();
        String typeKey = ClassNameRules.defaultInstance.descriptorToTypeName(type);
        String smali;
        
        // Check if we have unsaved smali in memory
        // MEMEORY WORKS are really not good especially for android. MT Manager never do this it save all as files and retrive them from
        // files only and there will be IO exception and even background kill
        if (host.pendingSmaliMap.containsKey(typeKey)) {
            smali = host.pendingSmaliMap.get(typeKey);
        } else {
            smali = getPureSmaliCached(host, classDef, typeKey);
        }

        // We strip any existing header to avoid "# classes.dex" appearing multiple times
        // This usually happens during search and replace operations
        if (smali != null) {
            smali = SmaliHelper.stripSmaliHeader(smali);
        }

        String dexFileName = findDexFileNameForClass(host, classDef);
        return "# " + dexFileName + "\n\n" + smali;
    }

    public static String getPureSmaliCached(ClassTree host, ClassDef classDef, String typeKey) throws Exception {
        String cached = host.pureSmaliCache.get(typeKey);
        if (cached != null) return cached;
        String fresh = getPureSmaliFromClassDef(host, classDef);
        // The cache evicts itself: pureSmaliCache is an access-ordered LinkedHashMap that drops
        // the least-recently-used entry once it exceeds smaliCacheMax(). No clear(), no manual
        // size bookkeeping, and the classes actually being re-read stay resident.
        host.pureSmaliCache.put(typeKey, fresh);
        return fresh;
    }

    public static void invalidateSmaliCache(ClassTree host, String typeKey) {
        if (typeKey == null) return;
        host.pureSmaliCache.remove(typeKey);
    }

    public static String getPureSmaliFromClassDef(ClassTree host, ClassDef classDef) throws Exception {
        return SharedSmaliUtils.disassembleClass(classDef);
    }

    public static String findDexFileNameForClass(ClassTree host, ClassDef classDef) {
        String fileName = host.typeToDexMap.get(classDef.getType());
        if (fileName != null) {
            return fileName;
        }
        return "unknown.dex";
    }

    public static void recordEditedClass(ClassTree host, String type) {
        String rawType = ClassNameRules.defaultInstance.typeNameToDescriptor(type);
        String fileName = host.typeToDexMap.get(rawType);
        if (fileName == null) {
            if (!host.dexClassMap.isEmpty()) {
                fileName = host.dexClassMap.keySet().iterator().next();
            } else {
                fileName = "classes.dex";
            }
            host.typeToDexMap.put(rawType, fileName);
            List<String> list = host.dexClassMap.get(fileName);
            if (list == null) {
                list = new ArrayList<>();
                host.dexClassMap.put(fileName, list);
            }
            if (!list.contains(rawType)) {
                list.add(rawType);
            }
        }
        HashSet<String> edited = host.editedClassMap.get(fileName);
        if (edited == null) {
            edited = new HashSet<>();
            host.editedClassMap.put(fileName, edited);
        }
        edited.add(type);
    }

    public static void unrecordEditedClass(ClassTree host, String type) {
        String fileName = host.typeToDexMap.get(ClassNameRules.defaultInstance.typeNameToDescriptor(type));
        if (fileName != null) {
            HashSet<String> edited = host.editedClassMap.get(fileName);
            if (edited != null) {
                edited.remove(type);
            }
        }
    }

    static Exception asException(Throwable t) {
        if (t instanceof Exception) return (Exception) t;
        return new Exception(t);
    }

}
