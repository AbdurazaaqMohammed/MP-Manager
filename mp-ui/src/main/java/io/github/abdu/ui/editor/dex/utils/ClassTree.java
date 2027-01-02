/*
 * Dex-Editor-Android an Advanced Dex Editor for Android
 * Copyright 2024-26, developer-krushna
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are
 * met:
 *
 *     * Redistributions of source code must retain the above copyright
 * notice, this list of conditions and the following disclaimer.
 *     * Redistributions in binary form must reproduce the above
 * copyright notice, this list of conditions and the following disclaimer
 * in the documentation and/or other materials provided with the
 * distribution.
 *     * Neither the name of developer-krushna nor the names of its
 * contributors may be used to endorse or promote products derived from
 * this software without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS
 * "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT
 * LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR
 * A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT
 * OWNER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL,
 * SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT
 * LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE,
 * DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY
 * THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
 * OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.


 *     Please contact Krushna by email mt.modder.hub@gmail.com if you need
 *     additional information or have any questions
 */

package io.github.abdu.ui.editor.dex.utils;

import android.annotation.SuppressLint;
import androidx.annotation.NonNull;
import com.android.tools.smali.dexlib2.DebugItemType;
import com.android.tools.smali.dexlib2.HiddenApiRestriction;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.Annotation;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.ExceptionHandler;
import com.android.tools.smali.dexlib2.iface.Field;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.MethodParameter;
import com.android.tools.smali.dexlib2.iface.TryBlock;
import com.android.tools.smali.dexlib2.iface.debug.DebugItem;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.dexlib2.iface.reference.Reference;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter;
import java.io.File;
import java.io.IOException;
import io.github.abdu.util.misc.AppExecutors;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import java.util.Stack;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import io.github.abdu.ui.editor.dex.model.TreeNode;
import io.github.abdu.domain.editor.dex.CompilationOptions;
import io.github.abdu.domain.editor.dex.DexTreePort;
import io.github.abdu.domain.editor.dex.RemovedClassState;
import io.github.abdu.domain.editor.dex.ClassNameRules;






public class ClassTree implements DexTreePort {
    public HashMap<String, ClassDef> classMap;
    public List<DexBackedDexFile> dexFiles;
    public final List<ClassDef> classDefList = new ArrayList<>();

    @Override
    public List<DexBackedDexFile> getDexFiles() {
        return dexFiles;
    }

    @Override
    public List<ClassDef> getClassDefList() {
        return classDefList;
    }
    public BiConsumer<Boolean, Boolean> saveStateListener = (changed, saved) -> {};
	
	/*
	Author @developer-krushna
	Orginally replicate from Flying-Yu AE Manager on github
	*/
    /*
     * There are some major advancement and enhancement are made by me. From loading of multi dex to
     faster batch class deletion and even really  fatser dex compilatin .

     * There is so many usefull tricks for advancing your smali assembly and disaembly knowledge
     * Here I have made significant improvement in loading/ compiling/ editing of dexes
     */


    String DELETED_CLASSES_JSON;
    String EDITED_CLASSES_JSON;
    final String workDir;
    // Concurrent so the hot edit path (saveClassDef / saveAllDexFiles) needs no monitor, and so a
    // background auto-save pass can read them while the user keeps editing.
    final Map<String, HashSet<String>> editedClassMap = new ConcurrentHashMap<>();
    final Map<String, String> pendingSmaliMap = new ConcurrentHashMap<>();
    public Tree tree;
    public DexBackedDexFile dexFile;
    public String Path;
    public ClassDef curClassDef;
    public int dep;
    public Stack<String> path;
    public String curFile;
    public final List<String> paths;
    public int dexVersion;
    final Map<String, List<String>> dexClassMap = new LinkedHashMap<>();
    byte[] input;

    Map<String, HashSet<String>> deletedClassJson = new ConcurrentHashMap<>();
    final Map<String, String> typeToDexMap = new HashMap<>();
    final Map<String, DexBackedDexFile> dexFileByName = new HashMap<>();
    // Concurrent so the hot edit path (saveClassDef / saveAllDexFiles) needs no monitor.
    final ConcurrentMap<String, Integer> classDefIndex = new ConcurrentHashMap<>(1 << 14);

    // =====================================================================
    // Background auto-save (pipelined dex compilation)
    //
    // Every modification bumps the touched dex's generation (before any state is mutated,
    // under editLock). A background pass compiles dirty dexes into session-scoped autosave
    // files; the foreground save applies any autosave whose generation still matches - a file
    // copy instead of a multi-second recompile - and compiles the rest exactly as before.
    //
    // A generation mismatch means the dex changed while that autosave was being produced, so
    // the autosave is discarded and the dex recompiled: an edit made during a background save
    // can never be silently lost. Autosave files live under the session workDir, which is
    // deleted when the editor exits, so nothing accumulates on the user's storage and an
    // exit-without-saving leaves the original dexes untouched.
    // =====================================================================

    /**
     * Orders state mutations (bump generation, update pendingSmaliMap / classMap / classDefList)
     * against a compiling pass's generation snapshot. Writers hold it briefly; a compiling pass
     * takes its snapshot under it and then works lock-free, re-checking the generation before
     * using its result.
     */
    final Object editLock = new Object();

    /** Only one save pass (background or foreground) may run at a time. */
    final Object saveCoordinator = new Object();

    /** Set while the user is waiting on the real save; a background pass yields between dexes. */
    volatile boolean foregroundWaiting = false;

    /** Current generation of each dex file; bumped (under editLock) before any state mutation. */
    final ConcurrentHashMap<String, AtomicLong> dexGenerations = new ConcurrentHashMap<>();

    /** Generation of each dex as last persisted - to the real file (foreground) or an autosave. */
    final ConcurrentHashMap<String, Long> persistedGenerations = new ConcurrentHashMap<>();

    /** A completed background compilation of one dex, usable by the foreground save if still current. */
    static final class AutosavedDex {
        final long generation;
        final File file;
        AutosavedDex(long generation, File file) {
            this.generation = generation;
            this.file = file;
        }
    }

    final ConcurrentHashMap<String, AutosavedDex> autosavedDexes = new ConcurrentHashMap<>();

    volatile boolean autoSaveEnabled = false;
    volatile boolean closed;

    /** Debounce: coalesces bursts of edits (typing, batch replace) into one background pass. */
    static final long AUTO_SAVE_DEBOUNCE_MS = 1500;

    final ScheduledExecutorService autoSaveExecutor =
            AppExecutors.dedicatedScheduler("dex-autosave");

    final AtomicBoolean autoSaveScheduled = new AtomicBoolean(false);

    /**
     * Byte-budgeted LRU cache of disassembled classes.
     *
     * <p>The previous implementation was a {@link ConcurrentHashMap} that called {@code clear()}
     * the moment it reached {@code SMALI_CACHE_MAX} entries. That is the worst possible policy for
     * a full-dex search or browse: after 256 classes it throws away <em>everything</em>, including
     * the entries it is actively re-reading, so classes get disassembled over and over. An LRU keeps
     * the hot working set instead of flushing it wholesale.
     *
     * <p>The budget is measured in characters (the real cost of a cached smali text on ART, where a
     * char is two bytes) rather than entries, so a device with a large heap can afford to keep the
     * disassembly of a whole dex resident - which makes a repeat search a pure scan - while a small
     * heap degrades gracefully to the hottest subset instead of OOM-ing. Evicting or clearing only
     * changes speed, never results.
     *
     * <p>Thread-safe: search fans out over a pool of workers that all read through this cache.
     */
    private long smaliCacheChars = 0;

    final Map<String, String> pureSmaliCache =
            Collections.synchronizedMap(new LinkedHashMap<String, String>(256, 0.75f, true) {
                private void addCost(String key, String value, int sign) {
                    smaliCacheChars += sign * (key.length() + value.length() + 64L);
                }

                @Override
                public String put(String key, String value) {
                    String prev = super.put(key, value);
                    if (prev == null) {
                        addCost(key, value, 1);
                    } else {
                        smaliCacheChars += value.length() - prev.length();
                    }
                    return prev;
                }

                @Override
                public String remove(Object key) {
                    String prev = super.remove(key);
                    if (prev != null && key instanceof String) {
                        addCost((String) key, prev, -1);
                    }
                    return prev;
                }

                @Override
                public void clear() {
                    super.clear();
                    smaliCacheChars = 0;
                }

                @Override
                protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
                    if (smaliCacheChars > smaliCacheBudget()) {
                        smaliCacheChars -= eldest.getKey().length() + eldest.getValue().length() + 64L;
                        return true;
                    }
                    return false;
                }
            });

    private static long smaliCacheBudget() { return ClassTreeSmaliCacheOps.smaliCacheBudget(); }

    @Override
    public void setSaveStateListener(BiConsumer<Boolean, Boolean> listener) {
        this.saveStateListener = listener != null ? listener : (changed, saved) -> {};
    }

    @Override
    public Map<String, ClassDef> getClassMap() {
        return classMap;
    }

    volatile CompilationOptions compilationOptions = new CompilationOptions();

    public CompilationOptions getCompilationOptions() { return ClassTreeOptionsOps.getCompilationOptions(this); }
    public static CompilationOptions copyOf(CompilationOptions src) { return ClassTreeOptionsOps.copyOf(src); }
    public void setCompilationOptions(CompilationOptions options) { ClassTreeOptionsOps.setCompilationOptions(this, options); }
    public boolean optionsWouldChangeOutput(CompilationOptions options) { return ClassTreeOptionsOps.optionsWouldChangeOutput(this, options); }

    public ClassTree(List<String> mPaths, String cacheDir) throws Exception {
        this.paths = mPaths;
        this.workDir = cacheDir;
        initPaths();
        initMultiDex();
        loadDeletedClasses();
    }

    private void initPaths() { ClassTreeLoadOps.initPaths(this); }
    @Deprecated
    private void initMultiDex() throws Exception { ClassTreeLoadOps.initMultiDex(this); }

    /** Per-dex parse result. Each dex is built independently so no shared collection is touched
     *  until the single-threaded merge in {@link #initMultiDex()}. */
    static final class DexLoadResult {
        final DexBackedDexFile dexFile;
        final String fileName;
        final int dexVersion;
        final List<ClassDef> defs;
        final List<String> classNames;
        final Map<String, ClassDef> classMap;
        final Map<String, String> typeToDex;

        DexLoadResult(DexBackedDexFile dexFile, String fileName, int dexVersion,
                      List<ClassDef> defs, List<String> classNames,
                      Map<String, ClassDef> classMap, Map<String, String> typeToDex) {
            this.dexFile = dexFile;
            this.fileName = fileName;
            this.dexVersion = dexVersion;
            this.defs = defs;
            this.classNames = classNames;
            this.classMap = classMap;
            this.typeToDex = typeToDex;
        }
    }

    private void loadDeletedClasses() { ClassTreeLoadOps.loadDeletedClasses(this); }


    // checking if the class is beigh deleted usefull in case of searching


    /** Compatibility subtype retaining the legacy nested class name for reflective callers. */
    public static final class RemovalSnapshot extends io.github.abdu.domain.editor.dex.RemovalSnapshot {
        RemovalSnapshot(List<RemovedClassState> entries) {
            super(entries);
        }
    }

    @Override
    public RemovalSnapshot removeClassesWithSnapshot(List<String> classNames) { return ClassTreeRemovalOps.removeClassesWithSnapshot(this, classNames); }
    public int restoreRemovedClasses(RemovalSnapshot snapshot) { return ClassTreeRemovalOps.restoreRemovedClasses(this, snapshot); }
    @Override
    public int restoreRemovedClasses(io.github.abdu.domain.editor.dex.RemovalSnapshot snapshot) { return ClassTreeRemovalOps.restoreRemovedClasses(this, snapshot); }
    public void saveSmali(String type, String smali) { ClassTreeSmaliCacheOps.saveSmali(this, type, smali); }

    // save class def to the main node o the dex and record the changes classes
    public void saveClassDef(ClassDef classDef) { ClassTreeSaveOps.saveClassDef(this, classDef); }

    /** Thread-safe snapshot of current {@code classMap} entries. */
    public Map<String, ClassDef> snapshotClassMap() { return ClassTreeSaveOps.snapshotClassMap(this); }

    @Override
    public void saveFile(byte[] bfile, String filePath) throws Exception {
        ClassTreeTreeBuildOps.saveFile(this, bfile, filePath);
    }

    @Override
    public void clearAll() { ClassTreeTreeBuildOps.clearAll(this); }

    @Override
    public boolean isAutoSaveEnabled() { return ClassTreeAutoSaveOps.isAutoSaveEnabled(this); }

    @Override
    public void removeClasses(List<String> classNames) { ClassTreeRemovalOps.removeClasses(this, classNames); }

    @Override
    public void removeClass(String className) { ClassTreeRemovalOps.removeClass(this, className); }

    @Override
    public String getPureSmaliCached(ClassDef classDef, String typeKey) throws Exception {
        return ClassTreeSaveOps.getPureSmaliCached(this, classDef, typeKey);
    }

    @Override
    public void invalidateSmaliCache(String typeKey) { ClassTreeSaveOps.invalidateSmaliCache(this, typeKey); }

    @Override
    public String getPureSmaliFromClassDef(ClassDef classDef) throws Exception {
        return ClassTreeSaveOps.getPureSmaliFromClassDef(this, classDef);
    }

    @Override
    public String findDexFileNameForClass(ClassDef classDef) { return ClassTreeSaveOps.findDexFileNameForClass(this, classDef); }

    /**
     * Atomically applies class/package renames and reference updates while preserving each class's
     * original backing DEX file assignment and updating caches and edited-class tracking.
     */
    public void applyClassRenames(Map<String, String> renameMap,
                                  Map<String, ClassDef> assembledDefs,
                                  Map<String, String> rawPendingSmali) {
        ClassTreeSaveOps.applyClassRenames(this, renameMap, assembledDefs, rawPendingSmali);
    }

    // save class def without invalidating caches when the code text did not change
    public void saveClassDefIfChanged(ClassDef classDef, String code) { ClassTreeSaveOps.saveClassDefIfChanged(this, classDef, code); }
    public boolean isSameAsCachedSmali(String typeKey, String smaliWithHeader) { return ClassTreeSaveOps.isSameAsCachedSmali(this, typeKey, smaliWithHeader); }
    public String getSmaliByType(ClassDef classDef) throws Exception { return ClassTreeSaveOps.getSmaliByType(this, classDef); }







    // save all loaded dexes
    /** Raised when the user cancelled a save; never surfaced as a build failure. */
    public static class SaveCancelledException extends RuntimeException {
        public SaveCancelledException() {
            super("CANCELLED");
        }
    }


    @SuppressLint("SdCardPath")
    public void saveAllDexFiles(io.github.abdu.domain.editor.dex.DexSaveProgress dexSaveProgress) throws Exception { ClassTreeAutoSaveOps.saveAllDexFiles(this, dexSaveProgress); }

    /** Progress listener for background passes: no UI, cannot cancel. */
    static final io.github.abdu.domain.editor.dex.DexSaveProgress SILENT_PROGRESS = new io.github.abdu.domain.editor.dex.DexSaveProgress() {
        @Override public void onProgress(int progress, int total) { }
        @Override public void onMessage(String name) { }
        @Override public void onTitle(String title) { }
    };

    /** Runs one background pass: compiles dirty dexes into autosave files. Never touches UI state. */
    private void runAutoSavePass() { ClassTreeAutoSaveOps.runAutoSavePass(this); }



    /** Enables or disables pipelined background compilation. Enabling catches up immediately. */
    public void setAutoSaveEnabled(boolean enabled) { ClassTreeAutoSaveOps.setAutoSaveEnabled(this, enabled); }


    /** Debounced request for a background pass; bursts of edits coalesce into one pass. */
    public void scheduleAutoSave() { ClassTreeAutoSaveOps.scheduleAutoSave(this); }
    private void scheduleAutoSave(long delayMs) { ClassTreeAutoSaveOps.scheduleAutoSave(this, delayMs); }





    /** In-memory result of one dex compilation: interned state plus the serialized bytes. */
    static final class DexCompilation {
        final Map<String, ClassDef> assembledDefs;
        final byte[] buffer;
        final int size;

        DexCompilation(Map<String, ClassDef> assembledDefs, byte[] buffer, int size) {
            this.assembledDefs = assembledDefs;
            this.buffer = buffer;
            this.size = size;
        }
    }



    // =====================================================================
    // Save seams for the data/editor/dex adapter (DexImageCompiler wiring).
    // They expose compile and sidecar state without writing anything; the
    // repository owns the atomic file replace.
    // =====================================================================

    public long dexGeneration(String fileName) { return ClassTreeDexCompileOps.dexGeneration(this, fileName); }
    public byte[] compileDexImage(String fileName, long generationSnapshot) throws Exception { return ClassTreeDexCompileOps.compileDexImage(this, fileName, generationSnapshot); }

    public byte[] compileDexImage(String fileName, long generationSnapshot,
                                  io.github.abdu.domain.editor.dex.DexSaveProgress progress) throws Exception {
        return ClassTreeDexCompileOps.compileDexImage(this, fileName, generationSnapshot, progress);
    }


    public String deletedClassesJson() { return ClassTreeDexCompileOps.deletedClassesJson(this); }
    public List<TreeNode> buildFullTree() { return ClassTreeTreeBuildOps.buildFullTree(this); }
    public Map<String, String> getPendingSmaliMap() { return ClassTreeTreeBuildOps.getPendingSmaliMap(this); }
    public List<TreeNode> buildEditedFullTree() { return ClassTreeTreeBuildOps.buildEditedFullTree(this); }





    public byte[] read(String fileName) throws IOException { return ClassTreeTreeBuildOps.read(this, fileName); }


    public int getOpenedDexVersion() { return ClassTreeTreeBuildOps.getOpenedDexVersion(this); }
    public List<String> getAllStrings() { return ClassTreeStringScanOps.getAllStrings(this); }




    /** Compatibility subinterface extending the domain save-progress port. */
    public interface DexSaveProgress extends io.github.abdu.domain.editor.dex.DexSaveProgress {
    }

    public class Tree {
        private final List<Map<String, String>> node;
        private final Comparator<String> sortByType = (a, b) -> {
            if (isDirectory(a) && !isDirectory(b)) return -1;
            if (!isDirectory(a) && isDirectory(b)) return 1;
            return a.toLowerCase().compareTo(b.toLowerCase());
        };

        @SuppressLint("SuspiciousIndentation")
        public Tree(HashMap<String, ClassDef> classMap) {
            if (path == null) {
                path = new Stack<>();
                dep = 0;
            }
            Set<String> names = classMap.keySet();
            node = new ArrayList<>();

            for (String name : names) {
                String[] token = name.split("/");
                String tmp = "";
                for (int i = 0; i < token.length; i++) {
                    String value = token[i];
                    if (i >= node.size()) node.add(new HashMap<>());
                    Map<String, String> map = node.get(i);
                    if (classMap.containsKey(tmp + value) && i + 1 == token.length)
                        map.put(tmp + value, tmp);
                    else
                        map.put(tmp + value + "/", tmp);
                    tmp += value + "/";
                }
            }
        }

        public ArrayList<String> list(String parent) {
            ArrayList<String> str = new ArrayList<>();
            while (dep >= 0 && node.size() > 0) {
                Map<String, String> map = node.get(dep);
                if (map != null) {
                    for (String key : map.keySet()) {
                        if (parent.equals(map.get(key))) {
                            str.add(ClassNameRules.defaultInstance.getSimpleNameFromPath(key));
                        }
                    }
                    break;
                }
                pop();
            }
            Collections.sort(str, sortByType);
            return str;
        }

        public ArrayList<String> list() {
            return list(getCurPath());
        }

        private void push(String name) {
            dep++;
            path.push(name);
        }

        private String pop() {
            if (dep > 0) {
                dep--;
                return path.pop();
            }
            return null;
        }

        public String getCurPath() {
            return join(path, "/");
        }

        public boolean isDirectory(String name) {
            return name.endsWith("/");
        }

        private String join(Stack<String> stack, String d) {
            StringBuilder sb = new StringBuilder();
            for (String s : stack) sb.append(s);
            return sb.toString();
        }
    }




}
