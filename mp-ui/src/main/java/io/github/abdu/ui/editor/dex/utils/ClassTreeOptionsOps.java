// ClassTree compilation option copying and change detection. Bodies move verbatim from ClassTree.
package io.github.abdu.ui.editor.dex.utils;

import com.android.tools.smali.dexlib2.DebugItemType;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.MethodParameter;
import com.android.tools.smali.dexlib2.iface.debug.DebugItem;
import io.github.abdu.domain.editor.dex.CompilationOptions;

public final class ClassTreeOptionsOps {
    public static CompilationOptions getCompilationOptions(ClassTree host) {
        return host.compilationOptions;
    }

    public static CompilationOptions copyOf(CompilationOptions src) {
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

    public static void setCompilationOptions(ClassTree host, CompilationOptions options) {
        CompilationOptions old = host.compilationOptions;
        host.compilationOptions = options;
        if (optionsChanged(old, options)) {
            // The bytes a save would produce just changed for every dex, not just edited ones
            // (e.g. removing debug info rewrites every class), so every dex becomes dirty.
            synchronized (host.editLock) {
                for (String fileName : host.dexClassMap.keySet()) {
                    ClassTreeAutoSaveOps.dexGen(host, fileName).incrementAndGet();
                }
            }
            ClassTreeAutoSaveOps.scheduleAutoSave(host);
        }
    }

    public static boolean optionsChanged(CompilationOptions a, CompilationOptions b) {
        return a == null || b == null
                || a.removeAllDebug != b.removeAllDebug
                || a.removeDebugSource != b.removeDebugSource
                || a.removeDebugLine != b.removeDebugLine
                || a.removeDebugParam != b.removeDebugParam
                || a.removeDebugPrologue != b.removeDebugPrologue
                || a.removeDebugLocal != b.removeDebugLocal
                || a.dexVersion != b.dexVersion;
    }

    public static boolean optionsWouldChangeOutput(ClassTree host, CompilationOptions options) {
        if (options == null) return false;
        int target = host.dexVersion;
        if (options.dexVersion.rewritesVersion()) {
            target = options.dexVersion.dexVersion();
        }
        if (target != host.dexVersion) return true;
        boolean stripping = options.removeAllDebug || options.removeDebugSource ||
                options.removeDebugLine || options.removeDebugParam ||
                options.removeDebugPrologue || options.removeDebugLocal;
        if (!stripping || host.dexFiles == null) return false;
        for (DexBackedDexFile dex : host.dexFiles) {
            if (dex == null) continue;
            for (ClassDef classDef : dex.getClasses()) {
                if (hasStrippableDebug(classDef, options)) return true;
            }
        }
        return false;
    }

    public static boolean hasStrippableDebug(ClassDef classDef, CompilationOptions options) {
        if ((options.removeDebugSource || options.removeAllDebug) && classDef.getSourceFile() != null) {
            return true;
        }
        for (Method method : classDef.getMethods()) {
            if (options.removeDebugParam || options.removeAllDebug) {
                for (MethodParameter parameter : method.getParameters()) {
                    if (parameter.getName() != null) return true;
                }
            }
            MethodImplementation impl = method.getImplementation();
            if (impl == null) continue;
            for (DebugItem item : impl.getDebugItems()) {
                switch (item.getDebugItemType()) {
                    case DebugItemType.SET_SOURCE_FILE:
                        if (options.removeDebugSource || options.removeAllDebug) return true;
                        break;
                    case DebugItemType.LINE_NUMBER:
                        if (options.removeDebugLine || options.removeAllDebug) return true;
                        break;
                    case DebugItemType.PROLOGUE_END:
                    case DebugItemType.EPILOGUE_BEGIN:
                        // The stripper also drops these alongside line-number removal.
                        if (options.removeDebugPrologue || options.removeDebugLine || options.removeAllDebug) return true;
                        break;
                    case DebugItemType.START_LOCAL:
                    case DebugItemType.END_LOCAL:
                    case DebugItemType.RESTART_LOCAL:
                    case DebugItemType.START_LOCAL_EXTENDED:
                        if (options.removeDebugLocal || options.removeAllDebug) return true;
                        break;
                }
            }
        }
        return false;
    }
}