package io.github.abdurazaaqmohammed.data.apk.optimize;

import android.content.Context;

import com.reandroid.apk.APKLogger;

import java.io.File;

import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptFolderCompileEnginePort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptFolderCompilePort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptFolderHelperPort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptFolderKind;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptLogCallback;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptTaskControl;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

/** Single-folder resource/smali compile adapter. */
public final class ApkOptFolderCompileImpl implements ApkOptFolderCompilePort {
    private final Context context;
    private final ApkOptFolderHelperPort folderHelper;
    private final ApkOptFolderCompileEnginePort folderEngine;

    public ApkOptFolderCompileImpl(Context context, ApkOptFolderHelperPort folderHelper,
                                   ApkOptFolderCompileEnginePort folderEngine) {
        Context app = context.getApplicationContext();
        this.context = app != null ? app : context;
        this.folderHelper = folderHelper;
        this.folderEngine = folderEngine;
    }

    @Override
    public ApkOptFolderKind kindOf(File folder) {
        return folderEngine.kindOf(folder);
    }

    @Override
    public boolean isResourceFolder(File folder) {
        return folderEngine.isResourceFolder(folder);
    }

    @Override
    public boolean isSmaliFolder(File folder) {
        return folderEngine.isSmaliFolder(folder);
    }

    @Override
    public String dexNameFor(String smaliDirName) {
        return folderHelper.dexNameFor(smaliDirName);
    }

    @Override
    public File findManifest(File folder) {
        return folderHelper.findManifest(folder);
    }

    @Override
    public File resolveCompileResDir(File folder) {
        return folderHelper.resolveCompileResDir(folder);
    }

    @Override
    public File compileResources(File resFolder, ApkOptLogCallback logger,
                                 ApkOptTaskControl control) throws Exception {
        TransferControl transfer = new TransferControl();
        ApkOptDataSupport.checkpoint(transfer, control);
        APKLogger apkLogger = ApkOptDataSupport.logger(logger, null, transfer, control);
        File result = folderEngine.compileResources(resFolder, apkLogger, transfer);
        ApkOptDataSupport.checkpoint(transfer, control);
        return result;
    }

    @Override
    public File compileSmali(File smaliDir, ApkOptLogCallback logger) throws Exception {
        TransferControl transfer = new TransferControl();
        APKLogger apkLogger = ApkOptDataSupport.logger(logger, null, transfer, null);
        return folderEngine.compileSmali(smaliDir, apkLogger);
    }
}
