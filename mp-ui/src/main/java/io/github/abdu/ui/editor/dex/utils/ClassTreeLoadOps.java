// ClassTree dex loading, path setup and deleted-class JSON persistence. Bodies move verbatim from ClassTree.
package io.github.abdu.ui.editor.dex.utils;

import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.util.DexUtil;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import io.github.abdu.domain.editor.dex.ClassNameRules;
import io.github.abdu.util.misc.AppExecutors;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;

public final class ClassTreeLoadOps {
    public static void initPaths(ClassTree host) {
        File dir = new File(host.workDir);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        host.DELETED_CLASSES_JSON = new File(dir, "deletedclasses.json").getAbsolutePath();
        host.EDITED_CLASSES_JSON = new File(dir, "editedclasses.json").getAbsolutePath();
    }

    @Deprecated
    public static void initMultiDex(ClassTree host) throws Exception {
        host.dexFiles = new ArrayList<>();
        host.classDefList.clear();
        host.typeToDexMap.clear();
        host.dexClassMap.clear();
        host.dexFileByName.clear();

        final int n = host.paths.size();
        List<ClassTree.DexLoadResult> results;
        if (n == 1) {
            results = Collections.singletonList(loadSingleDex(host, host.paths.get(0)));
        } else {
            int numThreads = Math.min(n, Math.max(1, Runtime.getRuntime().availableProcessors()));
            ExecutorService pool = AppExecutors.fixedWorkerPool(numThreads);
            List<Future<ClassTree.DexLoadResult>> futures = new ArrayList<>(n);
            try {
                for (String path : host.paths) {
                    futures.add(pool.submit(() -> loadSingleDex(host, path)));
                }
                results = new ArrayList<>(n);
                for (Future<ClassTree.DexLoadResult> f : futures) {
                    try {
                        results.add(f.get());
                    } catch (Exception e) {
                        Throwable c = e.getCause() != null ? e.getCause() : e;
                        for (Future<ClassTree.DexLoadResult> rest : futures) rest.cancel(true);
                        if (c instanceof Exception) throw (Exception) c;
                        throw new Exception(c);
                    }
                }
            } finally {
                pool.shutdown();
            }
        }

        // Merge once, single threaded. Each dex was parsed into its own private maps by
        // loadSingleDex(), so no locking is needed here and no lock is taken per class.
        int totalClasses = 0;
        for (ClassTree.DexLoadResult result : results) totalClasses += result.defs.size();
        ((ArrayList<ClassDef>) host.classDefList).ensureCapacity(totalClasses);

        for (ClassTree.DexLoadResult result : results) {
            if (result.dexVersion > host.dexVersion) host.dexVersion = result.dexVersion;
            host.dexFiles.add(result.dexFile);
            host.dexFileByName.put(result.fileName, result.dexFile);
            host.dexClassMap.put(result.fileName, result.classNames);
            host.classDefList.addAll(result.defs);
            host.typeToDexMap.putAll(result.typeToDex);
        }

        // Size the map for the real class count. The old sizing (paths.size() * 4096) forced a
        // long chain of HashMap rehashes for any dex holding more than a few thousand classes.
        host.classMap = new HashMap<>((int) (totalClasses / 0.75f) + 16);
        for (ClassTree.DexLoadResult result : results) host.classMap.putAll(result.classMap);

        host.classDefIndex.clear();
        int index = 0;
        for (ClassDef classDef : host.classDefList) {
            host.classDefIndex.put(classDef.getType(), index++);
        }
        // initClassMap() is now integrated into the merge above.
        // saveAllClassesJson() was removed: it Gson-serialised every class name to a multi-megabyte
        // JSON file on each open and nothing ever read that file back.
    }

    public static ClassTree.DexLoadResult loadSingleDex(ClassTree host, String path) throws Exception {
        byte[] buf = ClassTreeTreeBuildOps.read(host, path);
        int verifyDexHeader = DexUtil.verifyDexHeader(buf, 0);

        // Build the dex straight from the buffer we already hold. DexBackedDexFile.fromInputStream()
        // copies the whole stream into a second byte[], doubling peak memory and the load time.
        // The 3-arg constructor is the public form of (opcodes, buf, offset, verifyMagic=false),
        // so it behaves identically to fromInputStream() minus the redundant copy.
        DexBackedDexFile file = new DexBackedDexFile(Opcodes.forDexVersion(verifyDexHeader), buf, 0);

        Set<? extends ClassDef> classes = file.getClasses();
        int classCount = classes.size();
        List<ClassDef> defs = new ArrayList<>(classCount);
        List<String> classNames = new ArrayList<>(classCount);
        int capacity = (int) (classCount / 0.75f) + 16;
        Map<String, ClassDef> localClassMap = new HashMap<>(capacity);
        Map<String, String> localTypeToDex = new HashMap<>(capacity);

        // Same test as the old isClassDeleted(), but resolved once per dex instead of a
        // descriptor wrap plus a typeToDexMap lookup plus a typeToDexMap lookup for every single class.
        // NOTE: preserved as-is. loadDeletedClasses() runs *after* initMultiDex() in the
        // constructor, so deletedClassJson is still empty here and this lookup never matches -
        // exactly like the isClassDeleted() call it replaced. Re-ordering those two calls would
        // make reopened sessions hide deleted classes from the tree; that is a behaviour change,
        // so it is deliberately left for a separate decision.
        String fileName = new File(path).getName();
        HashSet<String> deleted = host.deletedClassJson.get(fileName);

        for (ClassDef classDef : classes) {
            String type = classDef.getType();
            defs.add(classDef);
            classNames.add(type);
            localTypeToDex.put(type, fileName);
            String typeName = ClassNameRules.defaultInstance.descriptorToTypeName(type);
            if (deleted == null || !deleted.contains(typeName)) {
                localClassMap.put(typeName, classDef);
            }
        }
        return new ClassTree.DexLoadResult(file, fileName, verifyDexHeader,
                defs, classNames, localClassMap, localTypeToDex);
    }

    public static void loadDeletedClasses(ClassTree host) {
        try {
            File file = new File(host.DELETED_CLASSES_JSON);
            if (file.exists()) {
                String json = new String(ClassTreeTreeBuildOps.read(host, host.DELETED_CLASSES_JSON));
                Map<String, List<String>> loaded = new Gson().fromJson(json, new TypeToken<Map<String, List<String>>>() {}.getType());
                host.deletedClassJson.clear();
                for (Entry<String, List<String>> entry : loaded.entrySet()) {
                    host.deletedClassJson.put(entry.getKey(), new HashSet<>(entry.getValue()));
                }
            } else {
                host.deletedClassJson.clear();
            }
        } catch (Exception e) {
            host.deletedClassJson.clear();
        }
    }

    public static void saveDeletedClasses(ClassTree host) {
        try {
            File file = new File(host.DELETED_CLASSES_JSON);
            File parent = file.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            if (file.exists()) {
                file.delete();
            }

            String json = ClassTreeDexCompileOps.deletedClassesJson(host);
            FileWriter writer = new FileWriter(host.DELETED_CLASSES_JSON);
            writer.write(json);
            writer.close();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}