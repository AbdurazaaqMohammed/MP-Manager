package io.github.abdurazaaqmohammed.data.apk.optimize;

import android.content.Context;

import com.reandroid.apk.APKLogger;

import java.io.File;

import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptAapt2DecompilePort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptDecompileResult;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptLogCallback;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProgressCallback;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptTaskControl;
import io.github.abdurazaaqmohammed.feature.apk.Aapt2ResourceDecompiler;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

/** Resource-only AAPT2 decompile adapter. */
public final class ApkOptAapt2DecompileImpl implements ApkOptAapt2DecompilePort {
    private final Context context;

    public ApkOptAapt2DecompileImpl(Context context) {
        Context app = context.getApplicationContext();
        this.context = app != null ? app : context;
    }

    @Override
    public ApkOptDecompileResult decompileResources(File input, ApkOptLogCallback logger,
                                                    ApkOptProgressCallback progress,
                                                    ApkOptTaskControl control) throws Exception {
        TransferControl transfer = new TransferControl();
        ApkOptDataSupport.checkpoint(transfer, control);
        APKLogger apkLogger = ApkOptDataSupport.logger(logger, progress, transfer, control);
        Aapt2ResourceDecompiler.Result result = Aapt2ResourceDecompiler.decompile(
                context, input, apkLogger, transfer);
        ApkOptDataSupport.checkpoint(transfer, control);
        return toDomain(result);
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
        Aapt2ResourceDecompiler.Result result = Aapt2ResourceDecompiler.decompileInto(
                context, input, decompiledFolder, apkLogger, transfer);
        ApkOptDataSupport.checkpoint(transfer, control);
        return toDomain(result);
    }

    private static ApkOptDecompileResult toDomain(Aapt2ResourceDecompiler.Result result) {
        return new ApkOptDecompileResult(result.dir, result.xmlFiles, result.copiedFiles,
                result.failedXml);
    }

    @Override
    public File unusedResourceOutputDir(File input) {
        try {
            return (File) ApkOptDataSupport.invokeStatic(
                    Aapt2ResourceDecompiler.class, "unusedOutputDir",
                    new Class<?>[]{File.class}, input);
        } catch (Exception e) {
            if (e instanceof RuntimeException) throw (RuntimeException) e;
            throw new IllegalStateException("unusedOutputDir failed", e);
        }
    }

    @Override
    public boolean isBinaryXmlEntry(String name) {
        try {
            return Boolean.TRUE.equals(ApkOptDataSupport.invokeStatic(
                    Aapt2ResourceDecompiler.class, "isBinaryXmlEntry",
                    new Class<?>[]{String.class}, name));
        } catch (Exception e) {
            if (e instanceof RuntimeException) throw (RuntimeException) e;
            throw new IllegalStateException("isBinaryXmlEntry failed", e);
        }
    }

    @Override
    public boolean isCopiedResourceEntry(String name) {
        try {
            return Boolean.TRUE.equals(ApkOptDataSupport.invokeStatic(
                    Aapt2ResourceDecompiler.class, "isCopiedResourceEntry",
                    new Class<?>[]{String.class}, name));
        } catch (Exception e) {
            if (e instanceof RuntimeException) throw (RuntimeException) e;
            throw new IllegalStateException("isCopiedResourceEntry failed", e);
        }
    }
}
