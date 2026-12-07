package io.github.abdurazaaqmohammed.feature.dex;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import jadx.api.JadxArgs;
import jadx.api.JadxDecompiler;
import jadx.api.JavaClass;
import jadx.api.impl.NoOpCodeCache;
import jadx.api.impl.SimpleCodeWriter;
import jadx.api.plugins.input.data.ILoadResult;
import jadx.core.dex.attributes.AType;
import jadx.core.dex.attributes.IAttributeNode;
import jadx.core.dex.nodes.ClassNode;
import jadx.core.dex.nodes.MethodNode;
import jadx.plugins.input.dex.DexInputPlugin;

/**
 * Shared Android-safe JADX decompiler loader and ART ServiceLoader recovery helper.
 *
 * <p>Android-safe configuration and {@link DexInputPlugin} fallback recovery adapted
 * from OpenManager (GPL-3.0, uamo11/OpenManager).</p>
 */
public final class JadxLoader {

    private JadxLoader() {
    }

    public static JadxDecompiler openDecompiler(List<File> inputFiles) {
        List<File> safeInputs = inputFiles == null ? Collections.emptyList() : inputFiles;
        JadxArgs args = createAndroidSafeArgs(safeInputs);
        JadxDecompiler decompiler = new JadxDecompiler(args);
        try {
            decompiler.load();
            if (!safeInputs.isEmpty()
                    && decompiler.getClasses().isEmpty()
                    && decompiler.getPluginManager().getInputPlugins().isEmpty()) {
                ILoadResult directLoad = loadDirectDex(safeInputs);
                if (directLoad != null && !directLoad.isEmpty()) {
                    closeQuietly(decompiler);
                    JadxDecompiler recovered = new JadxDecompiler(
                            createAndroidSafeArgs(Collections.emptyList()));
                    recovered.addCustomLoad(directLoad);
                    recovered.load();
                    return recovered;
                }
            }
            return decompiler;
        } catch (RuntimeException | LinkageError loadFailure) {
            closeQuietly(decompiler);
            ILoadResult directLoad = loadDirectDex(safeInputs);
            if (directLoad != null && !directLoad.isEmpty()) {
                JadxDecompiler recovered = new JadxDecompiler(
                        createAndroidSafeArgs(Collections.emptyList()));
                try {
                    recovered.addCustomLoad(directLoad);
                    recovered.load();
                    return recovered;
                } catch (RuntimeException | LinkageError ignored) {
                    closeQuietly(recovered);
                }
            }
            throw loadFailure;
        }
    }

    public static JadxArgs createAndroidSafeArgs(List<File> inputFiles) {
        JadxArgs args = new JadxArgs();
        args.setInputFiles(inputFiles);
        args.setSkipResources(true);
        args.setShowInconsistentCode(true);
        args.setThreadsCount(1);
        args.setCodeCache(NoOpCodeCache.INSTANCE);
        args.setCodeWriterProvider(SimpleCodeWriter::new);
        return args;
    }

    public static ILoadResult loadDirectDex(List<File> inputFiles) {
        try {
            ArrayList<Path> paths = new ArrayList<>(inputFiles.size());
            for (File f : inputFiles) {
                if (f != null && f.exists()) {
                    paths.add(f.toPath());
                }
            }
            return paths.isEmpty() ? null : new DexInputPlugin().loadFiles(paths);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static JavaClass findClass(JadxDecompiler decompiler, String classNameOrDesc) {
        if (decompiler == null || classNameOrDesc == null || classNameOrDesc.trim().isEmpty()) {
            return null;
        }
        String dotName = toDotName(classNameOrDesc);
        // Prefer the exact DEX name, including '$' for inner classes. JADX's parent
        // lookup can substitute an outer class when an inner class is not generated.
        for (JavaClass cls : decompiler.getClassesWithInners()) {
            if (dotName.equals(cls.getRawName())) {
                return cls;
            }
        }
        for (JavaClass cls : decompiler.getClassesWithInners()) {
            if (dotName.equals(cls.getFullName())) {
                return cls;
            }
        }
        return null;
    }

    public static String decompileSource(JavaClass cls) throws IOException {
        String code = cls.getCode();
        // JADX can return an error stub instead of throwing for a failed method.
        if (code == null || code.trim().isEmpty()
                || hasErrors(cls.getClassNode(), new HashSet<>())) {
            throw new IOException("JADX failed to decompile " + cls.getRawName());
        }
        return code;
    }

    private static boolean hasErrors(ClassNode cls, Set<ClassNode> visited) {
        if (!visited.add(cls)) return false;
        // Code generation unloads per-node error attributes; the root's error
        // registry retains the failed nodes until the decompiler is closed.
        Set<IAttributeNode> errors = cls.root().getErrorsCounter().getErrorNodes();
        if (errors.contains(cls) || cls.contains(AType.JADX_ERROR)) return true;
        for (MethodNode method : cls.getMethods()) {
            if (errors.contains(method) || method.contains(AType.JADX_ERROR)) return true;
        }
        for (ClassNode inner : cls.getInnerClasses()) {
            if (hasErrors(inner, visited)) return true;
        }
        for (ClassNode inlined : cls.getInlinedClasses()) {
            if (hasErrors(inlined, visited)) return true;
        }
        return false;
    }

    public static String toDotName(String name) {
        String s = name == null ? "" : name.trim();
        if (s.startsWith("L") && s.endsWith(";") && s.length() > 2) {
            s = s.substring(1, s.length() - 1);
        }
        return s.replace('/', '.');
    }

    public static String toDescriptor(String name) {
        String s = name == null ? "" : name.trim();
        if (s.startsWith("L") && s.endsWith(";")) {
            return s;
        }
        return "L" + s.replace('.', '/') + ";";
    }

    public static void closeQuietly(JadxDecompiler decompiler) {
        if (decompiler != null) {
            try {
                decompiler.close();
            } catch (Throwable ignored) {
            }
        }
    }
}
