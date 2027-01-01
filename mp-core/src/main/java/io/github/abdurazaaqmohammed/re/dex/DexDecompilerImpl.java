package io.github.abdurazaaqmohammed.re.dex;

import io.github.abdurazaaqmohammed.domain.dex.Smali2Java;

import java.io.File;
import java.io.IOException;
import java.util.List;

import io.github.abdurazaaqmohammed.re.api.DexDecompiler;
import jadx.api.JavaClass;
import jadx.api.JadxDecompiler;

/** Default {@link DexDecompiler} backed by the JADX engine. */
public final class DexDecompilerImpl implements DexDecompiler {

    @Override
    public String decompileClass(List<File> inputFiles, String classNameOrDesc) throws IOException {
        try (JadxDecompiler decompiler = JadxLoader.openDecompiler(inputFiles)) {
            JavaClass match = JadxLoader.findClass(decompiler, classNameOrDesc);
            if (match == null) return null;
            return JadxLoader.decompileSource(match);
        }
    }

    @Override
    public String decompileClassFromFile(File dexFile, String className) throws IOException {
        return Smali2Java.decompileClassFromFile(dexFile, className);
    }

    @Override
    public BatchResult decompileAll(List<File> inputFiles, ClassExportConsumer consumer,
                                    CancellationCheck cancellation, Runnable checkpoint) throws IOException {
        JadxDecompileHelper.BatchResult result = JadxDecompileHelper.decompileAllTo(
                inputFiles,
                consumer::accept,
                cancellation == null ? null : cancellation::isCancelled,
                checkpoint);
        return new BatchResult(result.totalClasses, result.exportedCount, result.failedCount,
                result.cancelled, result.firstError);
    }
}
