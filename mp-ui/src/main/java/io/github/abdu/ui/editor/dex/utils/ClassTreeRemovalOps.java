// ClassTree class removal, snapshot undo and removed-class bookkeeping. Bodies move verbatim from ClassTree.
package io.github.abdu.ui.editor.dex.utils;

import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.google.common.collect.ImmutableList;
import io.github.abdu.domain.editor.dex.ClassNameRules;
import io.github.abdu.domain.editor.dex.RemovedClassState;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ClassTreeRemovalOps {
    public static void removeClasses(ClassTree host, List<String> classNames) {
        removeClassesWithSnapshot(host, classNames);
    }

    public static ClassTree.RemovalSnapshot removeClassesWithSnapshot(ClassTree host, List<String> classNames) {
        if (classNames == null || classNames.isEmpty()) {
            return new ClassTree.RemovalSnapshot(Collections.emptyList());
        }
        ClassTree.RemovalSnapshot snapshot;
        synchronized (host.editLock) {
            List<String> folderPrefixes = new ArrayList<>();
            Set<String> individualClasses = new HashSet<>();
            for (String name : classNames) {
                if (name == null || name.isEmpty()) continue;
                if (name.endsWith("/")) folderPrefixes.add(name);
                else individualClasses.add(name);
            }
            Set<String> matched = new HashSet<>();
            for (String cls : host.classMap.keySet()) {
                if (shouldRemove(host, cls, individualClasses, folderPrefixes)) matched.add(cls);
            }
            for (String cls : host.pendingSmaliMap.keySet()) {
                if (shouldRemove(host, cls, individualClasses, folderPrefixes)) matched.add(cls);
            }
            List<String> ordered = new ArrayList<>(matched);
            Collections.sort(ordered);
            List<RemovedClassState> states = new ArrayList<>(ordered.size());
            for (String cls : ordered) {
                states.add(new RemovedClassState(cls, host.classMap.get(cls), host.pendingSmaliMap.get(cls)));
            }
            snapshot = new ClassTree.RemovalSnapshot(states);
            removeClassesLocked(host, classNames);
        }
        ClassTreeAutoSaveOps.scheduleAutoSave(host);
        return snapshot;
    }

    public static int restoreRemovedClasses(ClassTree host, ClassTree.RemovalSnapshot snapshot) {
        return restoreRemovedClasses(host,
                (io.github.abdu.domain.editor.dex.RemovalSnapshot) snapshot);
    }

    public static int restoreRemovedClasses(ClassTree host, io.github.abdu.domain.editor.dex.RemovalSnapshot snapshot) {
        if (snapshot == null || snapshot.entries().isEmpty()) return 0;
        int restored = 0;
        synchronized (host.editLock) {
            for (RemovedClassState state : snapshot.entries()) {
                String cls = state.className;
                if (host.classMap.containsKey(cls) || host.pendingSmaliMap.containsKey(cls)) continue;
                if (state.def != null) {
                    host.classMap.put(cls, state.def);
                    String rawType = ClassNameRules.defaultInstance.typeNameToDescriptor(cls);
                    Integer idx = host.classDefIndex.get(rawType);
                    if (idx == null || idx < 0 || idx >= host.classDefList.size()) {
                        synchronized (host.classDefList) {
                            boolean found = false;
                            for (int i = 0; i < host.classDefList.size(); i++) {
                                ClassDef existing = host.classDefList.get(i);
                                if (existing != null && rawType.equals(existing.getType())) {
                                    host.classDefList.set(i, state.def);
                                    host.classDefIndex.put(rawType, i);
                                    found = true;
                                    break;
                                }
                            }
                            if (!found) {
                                host.classDefIndex.put(rawType, host.classDefList.size());
                                host.classDefList.add(state.def);
                            }
                        }
                    }
                }
                if (state.pendingSmali != null) {
                    host.pendingSmaliMap.put(cls, state.pendingSmali);
                }
                host.pureSmaliCache.remove(cls);
                String fileName = host.typeToDexMap.get(ClassNameRules.defaultInstance.typeNameToDescriptor(cls));
                if (fileName != null) {
                    HashSet<String> deleted = host.deletedClassJson.get(fileName);
                    if (deleted != null) {
                        synchronized (deleted) {
                            deleted.remove(cls);
                        }
                    }
                }
                ClassTreeSaveOps.recordEditedClass(host, cls);
                ClassTreeAutoSaveOps.bumpDexForType(host, cls);
                restored++;
            }
            host.tree = host.new Tree(host.classMap);
            ClassTreeLoadOps.saveDeletedClasses(host);
        }
        host.saveStateListener.accept(true, false);
        ClassTreeAutoSaveOps.scheduleAutoSave(host);
        return restored;
    }

    public static void removeClassesLocked(ClassTree host, List<String> classNames) {

        List<String> folderPrefixes = new ArrayList<>();
        Set<String> individualClasses = new HashSet<>();

        for (String name : classNames) {
            if (name.endsWith("/")) {
                folderPrefixes.add(name);
            } else {
                individualClasses.add(name);
            }
        }
        // Go through pureSmaliCache.remove (not keySet().removeAll/removeIf) so the cache's
        // byte bookkeeping sees every eviction; the keySet views bypass the overridden remove.
        for (String name : individualClasses) {
            host.pureSmaliCache.remove(name);
        }
        for (String prefix : folderPrefixes) {
            for (String key : new ArrayList<>(host.pureSmaliCache.keySet())) {
                if (key.startsWith(prefix)) {
                    host.pureSmaliCache.remove(key);
                }
            }
        }

        // Optimization: Use a single pass over the map when folders are involved (O(N))
        if (!folderPrefixes.isEmpty()) {
            Iterator<Map.Entry<String, ClassDef>> it = host.classMap.entrySet().iterator();
            while (it.hasNext()) {
                String className = it.next().getKey();
                if (shouldRemove(host, className, individualClasses, folderPrefixes)) {
                    recordRemovedClass(host, className);
                    it.remove();
                    host.pendingSmaliMap.remove(className);
                    ClassTreeSaveOps.unrecordEditedClass(host, className);
                }
            }

            // Cleanup for classes that might only exist in edited maps
            for (HashSet<String> set : host.editedClassMap.values()) {
                Iterator<String> setIt = set.iterator();
                while (setIt.hasNext()) {
                    if (shouldRemove(host, setIt.next(), individualClasses, folderPrefixes)) {
                        setIt.remove();
                    }
                }
            }

            Iterator<String> pendingIt = host.pendingSmaliMap.keySet().iterator();
            while (pendingIt.hasNext()) {
                if (shouldRemove(host, pendingIt.next(), individualClasses, folderPrefixes)) {
                    pendingIt.remove();
                }
            }
        } else {
            // High-performance path for individual class removals (O(1) lookups)
            for (String name : individualClasses) {
                if (host.classMap.remove(name) != null) {
                    recordRemovedClass(host, name);
                }
                host.pendingSmaliMap.remove(name);
                ClassTreeSaveOps.unrecordEditedClass(host, name);
            }
        }

        host.tree = host.new Tree(host.classMap);
        ClassTreeLoadOps.saveDeletedClasses(host);
    }

    public static boolean shouldRemove(ClassTree host, String className, Set<String> individualClasses, List<String> folderPrefixes) {
        if (individualClasses.contains(className)) return true;
        for (String prefix : folderPrefixes) {
            if (className.startsWith(prefix)) return true;
        }
        return false;
    }

    public static void removeClass(ClassTree host, String className) {
        removeClasses(host, ImmutableList.of(className));
    }

    public static void recordRemovedClass(ClassTree host, String type) {
        String fileName = host.typeToDexMap.get(ClassNameRules.defaultInstance.typeNameToDescriptor(type));
        if (fileName != null) {
            ClassTreeAutoSaveOps.dexGen(host, fileName).incrementAndGet();
            HashSet<String> deleted = host.deletedClassJson.get(fileName);
            if (deleted == null) {
                deleted = new HashSet<>();
                host.deletedClassJson.put(fileName, deleted);
            }
            synchronized (deleted) {
                deleted.add(type);
            }
        }
    }
}