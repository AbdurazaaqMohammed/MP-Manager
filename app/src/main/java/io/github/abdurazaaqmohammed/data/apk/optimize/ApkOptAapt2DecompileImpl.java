package io.github.abdurazaaqmohammed.data.apk.optimize;

import android.content.Context;

import com.reandroid.apk.APKLogger;

import java.io.File;

import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptAapt2DecompilePort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptDecompileEnginePort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptDecompileResult;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptLogCallback;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProgressCallback;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptResourceEntryPort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptTaskControl;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

/** Resource-only AAPT2 decompile adapter. */
public final class ApkOptAapt2DecompileImpl implements ApkOptAapt2DecompilePort {
    private final Context context;
    private final ApkOptResourceEntryPort entryHelper;
    private final ApkOptDecompileEnginePort decompileEngine;

    public ApkOptAapt2DecompileImpl(Context context, ApkOptResourceEntryPort entryHelper,
                                    ApkOptDecompileEnginePort decompileEngine) {
        Context app = context.getApplicationContext();
        this.context = app != null ? app : context;
        this.entryHelper = entryHelper;
        this.decompileEngine = decompileEngine;
    }

    @Override
    public ApkOptDecompileResult decompileResources(File input, ApkOptLogCallback logger,
                                                    ApkOptProgressCallback progress,
                                                    ApkOptTaskControl control) throws Exception {
        TransferControl transfer = new TransferControl();
        ApkOptDataSupport.checkpoint(transfer, control);
        APKLogger apkLogger = ApkOptDataSupport.logger(logger, progress, transfer, control);
        ApkOptDecompileResult result = decompileEngine.decompileResources(input, apkLogger, transfer);
        ApkOptDataSupport.checkpoint(transfer, control);
        return result;
    }

    @Override
    public ApkOptDecompileResult decompileResourcesInto(File input, File decompiledFolder,
                                                        ApkOptLogCallback logger,
                                                        ApkOptProgressCallback progress,
                                                        ApkOptTaskControl control)
            throws Exception {
        TransferControl transfer = new TransferControl();
        ApkOptDataSupport.checkpoint(transfer, control);
        APKLogger apkLogger = ApkOptDataSupport.logger(logger, progress, transfer, control);
        ApkOptDecompileResult result = decompileEngine.decompileResourcesInto(
                input, decompiledFolder, apkLogger, transfer);
        ApkOptDataSupport.checkpoint(transfer, control);
        return result;
    }

    @Override
    public File unusedResourceOutputDir(File input) {
        return entryHelper.unusedResourceOutputDir(input);
    }

    @Override
    public boolean isBinaryXmlEntry(String name) {
        return entryHelper.isBinaryXmlEntry(name);
    }

    @Override
    public boolean isCopiedResourceEntry(String name) {
        return entryHelper.isCopiedResourceEntry(name);
    }
}
