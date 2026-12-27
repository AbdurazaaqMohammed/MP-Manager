package io.github.abdurazaaqmohammed.domain.editor.dex;

import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * Domain port for the DEX class tree engine.
 *
 */
public interface DexTreePort {

    CompilationOptions getCompilationOptions();

    void setCompilationOptions(CompilationOptions options);

    boolean optionsWouldChangeOutput(CompilationOptions options);

    /** Instance counterpart of the legacy static options copy helper. */
    default CompilationOptions copyOptions(CompilationOptions src) {
        CompilationOptions copy = new CompilationOptions();
        if (src != null) {
            copy.dexVersion = src.dexVersion;
            copy.removeAllDebug = src.removeAllDebug;
            copy.removeDebugSource = src.removeDebugSource;
            copy.removeDebugLine = src.removeDebugLine;
            copy.removeDebugParam = src.removeDebugParam;
            copy.removeDebugPrologue = src.removeDebugPrologue;
            copy.removeDebugLocal = src.removeDebugLocal;
        }
        return copy;
    }

    /** Live map accessor; prefer {@link #snapshotClassMap()} for cross-thread iteration. */
    Map<String, ClassDef> getClassMap();

    List<DexBackedDexFile> getDexFiles();

    List<ClassDef> getClassDefList();

    Map<String, ClassDef> snapshotClassMap();

    void setSaveStateListener(BiConsumer<Boolean, Boolean> listener);

    void removeClasses(List<String> classNames);

    RemovalSnapshot removeClassesWithSnapshot(List<String> classNames);

    int restoreRemovedClasses(RemovalSnapshot snapshot);

    void removeClass(String className);

    void saveSmali(String type, String smali);

    void saveClassDef(ClassDef classDef);

    void applyClassRenames(Map<String, String> renameMap,
                                           Map<String, ClassDef> assembledDefs,
                                           Map<String, String> rawPendingSmali);

    void saveClassDefIfChanged(ClassDef classDef, String code);

    boolean isSameAsCachedSmali(String typeKey, String smaliWithHeader);

    String getSmaliByType(ClassDef classDef) throws Exception;

    String getPureSmaliCached(ClassDef classDef, String typeKey) throws Exception;

    void invalidateSmaliCache(String typeKey);

    String getPureSmaliFromClassDef(ClassDef classDef) throws Exception;

    String findDexFileNameForClass(ClassDef classDef);

    void saveAllDexFiles(DexSaveProgress dexSaveProgress) throws Exception;

    void setAutoSaveEnabled(boolean enabled);

    boolean isAutoSaveEnabled();

    void scheduleAutoSave();

    long dexGeneration(String fileName);

    byte[] compileDexImage(String fileName, long generationSnapshot) throws Exception;

    byte[] compileDexImage(String fileName, long generationSnapshot,
                                           DexSaveProgress progress) throws Exception;

    String deletedClassesJson();

    /** Raw element type because the UI {@code TreeNode} model lives outside the domain layer. */
    List buildFullTree();

    Map<String, String> getPendingSmaliMap();

    /** Raw element type because the UI {@code TreeNode} model lives outside the domain layer. */
    List buildEditedFullTree();

    void clearAll();

    byte[] read(String fileName) throws IOException;

    void saveFile(byte[] bfile, String filePath) throws Exception;

    int getOpenedDexVersion();

    List<String> getAllStrings();
}
