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
 * <p>An abstract class rather than an interface only because existing callers
 * outside the port migration scope still dereference the live public fields
 * {@code classMap}, {@code dexFiles} and {@code classDefList} on the tree handle;
 * Java interfaces cannot declare instance fields. Port consumers call the
 * methods below; field access remains for legacy callers on the same instance.</p>
 */
public abstract class DexTreePort {
    /** Legacy live-field view kept for callers outside this slice; prefer port methods. */
    public HashMap<String, ClassDef> classMap;
    /** Legacy live-field view kept for callers outside this slice. */
    public List<DexBackedDexFile> dexFiles;
    /** Legacy live-field view kept for callers outside this slice. */
    public final List<ClassDef> classDefList = new ArrayList<>();

    public abstract CompilationOptions getCompilationOptions();

    public abstract void setCompilationOptions(CompilationOptions options);

    public abstract boolean optionsWouldChangeOutput(CompilationOptions options);

    /** Instance counterpart of the legacy static options copy helper. */
    public CompilationOptions copyOptions(CompilationOptions src) {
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
    public abstract Map<String, ClassDef> getClassMap();

    public abstract Map<String, ClassDef> snapshotClassMap();

    public abstract void setSaveStateListener(BiConsumer<Boolean, Boolean> listener);

    public abstract void removeClasses(List<String> classNames);

    public abstract RemovalSnapshot removeClassesWithSnapshot(List<String> classNames);

    public abstract int restoreRemovedClasses(RemovalSnapshot snapshot);

    public abstract void removeClass(String className);

    public abstract void saveSmali(String type, String smali);

    public abstract void saveClassDef(ClassDef classDef);

    public abstract void applyClassRenames(Map<String, String> renameMap,
                                           Map<String, ClassDef> assembledDefs,
                                           Map<String, String> rawPendingSmali);

    public abstract void saveClassDefIfChanged(ClassDef classDef, String code);

    public abstract boolean isSameAsCachedSmali(String typeKey, String smaliWithHeader);

    public abstract String getSmaliByType(ClassDef classDef) throws Exception;

    public abstract String getPureSmaliCached(ClassDef classDef, String typeKey) throws Exception;

    public abstract void invalidateSmaliCache(String typeKey);

    public abstract String getPureSmaliFromClassDef(ClassDef classDef) throws Exception;

    public abstract String findDexFileNameForClass(ClassDef classDef);

    public abstract void saveAllDexFiles(DexSaveProgress dexSaveProgress) throws Exception;

    public abstract void setAutoSaveEnabled(boolean enabled);

    public abstract boolean isAutoSaveEnabled();

    public abstract void scheduleAutoSave();

    public abstract long dexGeneration(String fileName);

    public abstract byte[] compileDexImage(String fileName, long generationSnapshot) throws Exception;

    public abstract byte[] compileDexImage(String fileName, long generationSnapshot,
                                           DexSaveProgress progress) throws Exception;

    public abstract String deletedClassesJson();

    /** Raw element type because the UI {@code TreeNode} model lives outside the domain layer. */
    public abstract List buildFullTree();

    public abstract Map<String, String> getPendingSmaliMap();

    /** Raw element type because the UI {@code TreeNode} model lives outside the domain layer. */
    public abstract List buildEditedFullTree();

    public abstract void clearAll();

    public abstract byte[] read(String fileName) throws IOException;

    public abstract void saveFile(byte[] bfile, String filePath) throws Exception;

    public abstract int getOpenedDexVersion();

    public abstract List<String> getAllStrings();
}
