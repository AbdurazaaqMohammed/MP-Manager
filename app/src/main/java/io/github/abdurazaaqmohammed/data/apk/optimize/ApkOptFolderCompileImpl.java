package io.github.abdurazaaqmohammed.data.apk.optimize;

import android.content.Context;

import com.reandroid.apk.APKLogger;

import java.io.File;

import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptFolderCompilePort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptFolderKind;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptLogCallback;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptTaskControl;
import io.github.abdurazaaqmohammed.feature.apk.FolderCompiler;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

/** Single-folder resource/smali compile adapter. */
public final class ApkOptFolderCompileImpl implements ApkOptFolderCompilePort {
    private final Context context;

    public ApkOptFolderCompileImpl(Context context) {
        Context app = context.getApplicationContext();
        this.context = app != null ? app : context;
    }

    @Override
    public ApkOptFolderKind kindOf(File folder) {
        FolderCompiler.Kind kind = FolderCompiler.kindOf(folder);
        if (kind == FolderCompiler.Kind.RESOURCES) return ApkOptFolderKind.RESOURCES;
        if (kind == FolderCompiler.Kind.SMALI) return ApkOptFolderKind.SMALI;
        return null;
    }

    @Override
    public boolean isResourceFolder(File folder) {
        return FolderCompiler.isResourceFolder(folder);
    }

    @Override
    public boolean isSmaliFolder(File folder) {
        return FolderCompiler.isSmaliFolder(folder);
    }

    @Override
    public String dexNameFor(String smaliDirName) {
        try {
            return (String) ApkOptDataSupport.invokeStatic(FolderCompiler.class, "dexNameFor",
                    new Class<?>[]{String.class}, smaliDirName);
        } catch (Exception e) {
            if (e instanceof RuntimeException) throw (RuntimeException) e;
            throw new IllegalStateException("dexNameFor failed", e);
        }
    }

    @Override
    public File findManifest(File folder) {
        try {
            return (File) ApkOptDataSupport.invokeStatic(FolderCompiler.class, "findManifest",
                    new Class<?>[]{File.class}, folder);
        } catch (Exception e) {
            if (e instanceof RuntimeException) throw (RuntimeException) e;
            throw new IllegalStateException("findManifest failed", e);
        }
    }

    @Override
    public File resolveCompileResDir(File folder) {
        try {
            return (File) ApkOptDataSupport.invokeStatic(FolderCompiler.class,
                    "resolveCompileResDir", new Class<?>[]{File.class}, folder);
        } catch (Exception e) {
            if (e instanceof RuntimeException) throw (RuntimeException) e;
            throw new IllegalStateException("resolveCompileResDir failed", e);
        }
    }

    @Override
    public File compileResources(File resFolder, ApkOptLogCallback logger,
                                 ApkOptTaskControl control) throws Exception {
        TransferControl transfer = new TransferControl();
        ApkOptDataSupport.checkpoint(transfer, control);
        APKLogger apkLogger = ApkOptDataSupport.logger(logger, null, transfer, control);
        File result = FolderCompiler.compileResources(context, resFolder, apkLogger, transfer);
        ApkOptDataSupport.checkpoint(transfer, control);
        return result;
    }

    @Override
    public File compileSmali(File smaliDir, ApkOptLogCallback logger) throws Exception {
        TransferControl transfer = new TransferControl();
        APKLogger apkLogger = ApkOptDataSupport.logger(logger, null, transfer, null);
        return FolderCompiler.compileSmali(smaliDir, apkLogger);
    }
}
