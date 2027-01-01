package io.github.abdurazaaqmohammed.data.apk.optimize;

import android.content.Context;

import com.reandroid.apk.APKLogger;
import com.reandroid.apkeditor.compile.BuildOptions;

import java.io.File;
import java.io.IOException;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptAapt2BuildPort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptBuildEnginePort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptBuildHelperPort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptLogCallback;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptTaskControl;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

/** AAPT2 full-folder APK build adapter. */
public final class ApkOptAapt2BuildImpl implements ApkOptAapt2BuildPort {
    private final Context context;
    private final ApkOptBuildHelperPort buildHelper;
    private final ApkOptBuildEnginePort buildEngine;

    public ApkOptAapt2BuildImpl(Context context, ApkOptBuildHelperPort buildHelper,
                                ApkOptBuildEnginePort buildEngine) {
        Context app = context.getApplicationContext();
        this.context = app != null ? app : context;
        this.buildHelper = buildHelper;
        this.buildEngine = buildEngine;
    }

    @Override
    public File buildApk(File folder, File outputFile, String resDirName,
                         ApkOptLogCallback logger, ApkOptTaskControl control) throws Exception {
        BuildOptions options = new BuildOptions();
        options.inputFile = folder;
        options.outputFile = outputFile;
        options.resDirName = resDirName;
        TransferControl transfer = new TransferControl();
        ApkOptDataSupport.checkpoint(transfer, control);
        APKLogger apkLogger = ApkOptDataSupport.logger(logger, null, transfer, control);
        return buildEngine.buildApkEngine(options, apkLogger, transfer);
    }

    @Override
    public File resolveResDir(File folder, String resDirName) {
        return buildHelper.resolveResDir(folder, resDirName);
    }

    @Override
    public File assetsDir(File folder) {
        return buildHelper.assetsDir(folder);
    }

    @Override
    public Integer parseFrameworkApi(String fileName) {
        return buildHelper.parseFrameworkApi(fileName);
    }

    @Override
    public List<File> frameworkCandidates(int preferredApi) throws IOException {
        return buildHelper.frameworkCandidates(preferredApi);
    }
}
