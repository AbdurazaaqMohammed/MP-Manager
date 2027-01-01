package io.github.abdurazaaqmohammed.data.apk.optimize;

import android.content.Context;

import java.io.File;
import java.io.IOException;
import java.util.UUID;

import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptAapt2Filter;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptAapt2OptimizeEnginePort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptAapt2OptimizePort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProgressCallback;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptSigner;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptTaskControl;

/** Delegates AAPT2 optimization and handles output signing file lifecycle. */
public final class ApkOptAapt2OptimizeImpl implements ApkOptAapt2OptimizePort {
    private final Context context;
    private final ApkOptAapt2OptimizeEnginePort optimizeEngine;

    public ApkOptAapt2OptimizeImpl(Context context, ApkOptAapt2OptimizeEnginePort optimizeEngine) {
        Context app = context.getApplicationContext();
        this.context = app != null ? app : context;
        this.optimizeEngine = optimizeEngine;
    }

    @Override
    public void validateOptions(String densities, String configurations, String abis,
                                String minSdk, String targetSdk) {
        optimizeEngine.validateOptions(densities, configurations, abis, minSdk, targetSdk);
    }

    @Override
    public File optimize(File input, ApkOptAapt2Filter options, boolean sign, ApkOptSigner signer,
                         ApkOptProgressCallback progress, ApkOptTaskControl control)
            throws Exception {
        if (options == null) throw new IllegalArgumentException("Missing optimization options");
        ApkOptDataSupport.checkpoint(null, control);
        optimizeEngine.validateOptions(options.getDensities(), options.getConfigurations(),
                options.getAbis(), options.getMinSdk(), options.getTargetSdk());
        report(progress, 10, 100);
        File output = null;
        try {
            output = optimizeEngine.optimize(input, options, new ApkOptAapt2OptimizeEnginePort.OptimizeBridge() {
                @Override public void checkpoint() {
                    ApkOptDataSupport.checkpoint(null, control);
                }

                @Override public void setProgress(int done, int total) {
                    report(progress, done, total);
                }
            });
            ApkOptDataSupport.checkpoint(null, control);
            report(progress, 75, 100);
            if (sign) {
                if (signer == null) throw new IOException("Missing signing key");
                signOutput(output, signer, control);
            }
            ApkOptDataSupport.checkpoint(null, control);
            report(progress, 100, 100);
            return output;
        } catch (Throwable t) {
            if (output != null) {
                //noinspection ResultOfMethodCallIgnored
                output.delete();
            }
            if (t instanceof Exception) throw (Exception) t;
            if (t instanceof Error) throw (Error) t;
            throw new IOException(t);
        }
    }

    private static void report(ApkOptProgressCallback progress, long done, long total) {
        if (progress != null) progress.onProgress(done, total);
    }

    /** Mirrors AAPT2 signOutput workspace and .idsig sidecar handling around the domain signer. */
    private void signOutput(File output, ApkOptSigner signer, ApkOptTaskControl control)
            throws Exception {
        ApkOptDataSupport.checkpoint(null, control);
        File dir = new File(context.getCacheDir(), "aapt2-sign-" + UUID.randomUUID());
        if (!dir.mkdir()) throw new IOException("Cannot create signing workspace");
        File sidecar = null;
        boolean sidecarCreated = false;
        boolean complete = false;
        try {
            File signed = new File(dir, "signed.apk");
            signer.sign(output, signed);
            ApkOptDataSupport.checkpoint(null, control);
            String name = output.getName();
            String sidecarName = name.substring(0, name.length() - 4) + ".idsig";
            File generatedSidecar = new File(dir, sidecarName);
            if (generatedSidecar.isFile()) {
                sidecar = new File(output.getParentFile(), sidecarName);
                if (!sidecar.createNewFile()) {
                    throw new IOException("Signature sidecar already exists: " + sidecar);
                }
                sidecarCreated = true;
                ApkOptDataSupport.copyFile(generatedSidecar, sidecar);
            }
            ApkOptDataSupport.copyFile(signed, output);
            complete = true;
        } finally {
            if (!complete && sidecarCreated && sidecar != null) sidecar.delete();
            File[] files = dir.listFiles();
            if (files != null) {
                for (File file : files) file.delete();
            }
            dir.delete();
        }
    }
}
