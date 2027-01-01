package io.github.abdurazaaqmohammed.re.impl.viewers;

import android.content.Context;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.viewer.dex.DexBrowsePort;
import io.github.abdurazaaqmohammed.re.dex.DexAnalyzer;
import io.github.abdurazaaqmohammed.re.dex.DexBrowserDecompiler;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;

/**
 * Bridges the DEX browser port to the multi-DEX indexer and single-class
 * decompiler. Holds only the application context for cache directory lookups.
 */
public final class DexBrowseBridge implements DexBrowsePort {

    private final Context appContext;

    public DexBrowseBridge(Context context) {
        Context app = context == null ? null : context.getApplicationContext();
        this.appContext = app != null ? app : context;
    }

    @Override
    public Report analyze(File source, final Progress progress) {
        DexAnalyzer.Progress engineProgress = progress == null ? null : new DexAnalyzer.Progress() {
            @Override
            public void onProgress(int done, int total, String dexName) {
                progress.onProgress(done, total, dexName);
            }
        };
        DexAnalyzer.Report r = DexAnalyzer.analyze(appContext, source, engineProgress);
        List<ClassInfo> classes = new ArrayList<>(r.classes.size());
        for (DexAnalyzer.ClassInfo c : r.classes) {
            classes.add(new ClassInfo(c.type, c.dex, c.methods, c.fields,
                    c.superType, c.simpleName()));
        }
        return new Report(r.apk, r.dexNames, classes, r.errors,
                r.methodCount, r.fieldCount, r.summary());
    }

    @Override
    public Detail describe(File source, String type) {
        DexAnalyzer.Detail d = DexAnalyzer.describe(appContext, source, type);
        if (d == null) return null;
        return new Detail(d.type, d.superType, d.interfaces, d.methods, d.fields, d.dex);
    }

    @Override
    public Backend[] backends() {
        return Backend.values();
    }

    @Override
    public String decompileClass(File containerOrDexFile, String dexEntryName,
                                 String classDescriptorOrDotName, Backend backend)
            throws IOException {
        Backend target = backend == null ? Backend.JADX : backend;
        return DexBrowserDecompiler.decompileDexEntryClass(
                containerOrDexFile, dexEntryName, classDescriptorOrDotName, target);
    }

    @Override
    public String descriptorToDotName(String name) {
        return DexBrowserDecompiler.descriptorToDotName(name);
    }

    @Override
    public String truncateForPreview(String javaCode, int maxChars) {
        return DexBrowserDecompiler.truncateForPreview(javaCode, maxChars);
    }

    @Override
    public int maxPreviewChars() {
        return DexBrowserDecompiler.MAX_PREVIEW_CHARS;
    }

    @Override
    public File resolveWritableOutputDir(File preferredDir, File fallbackDir) {
        return DexBrowserDecompiler.resolveWritableOutputDir(preferredDir, fallbackDir);
    }

    @Override
    public File buildSafeOutputFile(File parentDir, String classDescriptorOrDotName) {
        return DexBrowserDecompiler.buildSafeOutputFile(parentDir, classDescriptorOrDotName);
    }

    @Override
    public boolean isCancellation(Throwable error) {
        return TransferCancelledException.isCancellation(error);
    }
}
