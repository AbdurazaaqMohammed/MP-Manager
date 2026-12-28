package io.github.abdurazaaqmohammed.data.apk.optimize;

import android.content.Context;

import com.luoye.dpt.util.ProgressListener;
import com.reandroid.apk.APKLogger;
import com.reandroid.apkeditor.protect.ProtectorOptions;

import java.io.File;
import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.CancellationException;

import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptDptProtectOptions;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptEditorProtectOptions;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptLogCallback;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProgressCallback;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProtectPort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptSigner;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptTaskControl;
import io.github.abdurazaaqmohammed.feature.apk.DptShellPack;
import io.github.abdurazaaqmohammed.feature.apk.DptShellProtector;
import io.github.abdurazaaqmohammed.feature.reader.ReaderPackDownloader;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

/** Protection adapter for APKEditor protector, dpt-shell protector and dpt runtime pack. */
public final class ApkOptProtectImpl implements ApkOptProtectPort {
    private final Context context;

    public ApkOptProtectImpl(Context context) {
        Context app = context.getApplicationContext();
        this.context = app != null ? app : context;
    }

    @Override
    public File editorProtectOutputFile(File input) {
        ProtectorOptions options = new ProtectorOptions();
        options.inputFile = input;
        return options.generateOutputFromInput(input);
    }

    @Override
    public File protectWithEditor(File input, ApkOptEditorProtectOptions opts,
                                  ApkOptLogCallback logger, ApkOptProgressCallback progress,
                                  ApkOptTaskControl control) throws Exception {
        if (opts == null) throw new IllegalArgumentException("Missing protection options");
        ProtectorOptions options = new ProtectorOptions();
        options.inputFile = input;
        options.skipManifest = opts.isSkipManifest();
        options.confuse_zip = opts.isConfuseZip();
        options.dexLevel = opts.getDexLevel();
        options.force = opts.isForce();
        options.outputFile = options.generateOutputFromInput(input);
        boolean existedBefore = options.outputFile != null && options.outputFile.exists();
        TransferControl transfer = new TransferControl();
        APKLogger apkLogger = ApkOptDataSupport.logger(logger, progress, transfer, control);
        try {
            ApkOptDataSupport.checkpoint(transfer, control);
            if (!options.force && existedBefore) {
                throw new IOException("Output file already exists: " + options.outputFile.getName());
            }
            options.validateValues();
            options.newCommandExecutor(apkLogger).runCommand();
            ApkOptDataSupport.checkpoint(transfer, control);
            return options.outputFile;
        } catch (OutOfMemoryError oom) {
            if (!existedBefore && options.outputFile != null) {
                //noinspection ResultOfMethodCallIgnored
                options.outputFile.delete();
            }
            System.gc();
            throw oom;
        } catch (Exception e) {
            if (TransferCancelledException.isCancellation(e)
                    || ApkOptDataSupport.isCancelled(control)) {
                if (!existedBefore && options.outputFile != null) {
                    //noinspection ResultOfMethodCallIgnored
                    options.outputFile.delete();
                }
            }
            throw e;
        }
    }

    @Override
    public File dptOutputFile(File input) {
        return DptShellProtector.generateOutputFile(input);
    }

    @Override
    public File protectWithDpt(File input, File outputOrNull, ApkOptDptProtectOptions opts,
                               ApkOptSigner signer, ApkOptProgressCallback progress,
                               final ApkOptLogCallback logger, final ApkOptTaskControl control)
            throws Exception {
        if (opts == null || input == null || !input.isFile()) {
            throw new IOException("Input APK does not exist");
        }
        if (opts.isSign() && signer == null) {
            throw new IOException("Missing signing key");
        }
        final TransferControl transfer = new TransferControl();
        DptShellProtector.Options legacy = new DptShellProtector.Options();
        legacy.inputFile = input;
        legacy.outputFile = outputOrNull;
        // Run dpt unsigned first, then sign the pre-aligned result via the domain signer.
        legacy.sign = false;
        legacy.keepClasses = opts.isKeepClasses();
        legacy.smaller = opts.isSmaller();
        legacy.debuggable = opts.isDebuggable();
        legacy.force = opts.isForce();
        legacy.riskCheckFlags = opts.getRiskCheckFlags();
        legacy.progressManager = null;
        legacy.progressListener = new ProgressListener() {
            @Override
            public void onProgress(int percent, String message) {
                ApkOptDataSupport.checkpoint(transfer, control);
                if (progress != null) progress.onProgress(percent, 100);
                if (logger != null && message != null && !message.isEmpty()) {
                    logger.onLog(message);
                }
            }
        };

        File output;
        try {
            output = DptShellProtector.protect(context, legacy);
        } catch (OutOfMemoryError oom) {
            System.gc();
            throw oom;
        } catch (Exception e) {
            if (TransferCancelledException.isCancellation(e)
                    || ApkOptDataSupport.isCancelled(control)) {
                File expected = outputOrNull != null ? outputOrNull
                        : DptShellProtector.generateOutputFile(input);
                if (expected.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    expected.delete();
                }
                if (e instanceof CancellationException) throw e;
                CancellationException cancel = new CancellationException("Operation cancelled");
                cancel.initCause(e);
                throw cancel;
            }
            throw e;
        }
        try {
            if (ApkOptDataSupport.isCancelled(control)) {
                //noinspection ResultOfMethodCallIgnored
                output.delete();
                throw new CancellationException("Operation cancelled");
            }
            if (opts.isSign()) {
                signPreAlignedOutput(output, signer, control);
            }
            if (ApkOptDataSupport.isCancelled(control)) {
                //noinspection ResultOfMethodCallIgnored
                output.delete();
                throw new CancellationException("Operation cancelled");
            }
            legacy.progressListener.onProgress(100, "Protected APK ready");
            return output;
        } catch (Exception e) {
            if (ApkOptDataSupport.isCancelled(control)
                    || TransferCancelledException.isCancellation(e)) {
                //noinspection ResultOfMethodCallIgnored
                output.delete();
                if (e instanceof CancellationException) throw e;
                CancellationException cancel = new CancellationException("Operation cancelled");
                cancel.initCause(e);
                throw cancel;
            }
            throw e;
        }
    }

    private void signPreAlignedOutput(File output, ApkOptSigner signer, ApkOptTaskControl control)
            throws Exception {
        File dir = new File(context.getCacheDir(), "dpt-sign-" + UUID.randomUUID());
        if (!dir.mkdir()) throw new IOException("Cannot create signing workspace");
        try {
            File signed = new File(dir, "signed.apk");
            signer.signPreAligned(output, signed);
            ApkOptDataSupport.checkpoint(null, control);
            ApkOptDataSupport.copyFile(signed, output);
        } finally {
            File[] files = dir.listFiles();
            if (files != null) {
                for (File file : files) file.delete();
            }
            dir.delete();
        }
    }

    @Override
    public boolean isDptPackInstalled() {
        return DptShellPack.isInstalled(context);
    }

    @Override
    public File dptRuntimeBaseDir() {
        return DptShellPack.runtimeBase(context);
    }

    @Override
    public File dptShellDir() {
        return DptShellPack.shellDir(context);
    }

    @Override
    public void installDptPack(File zipFile) throws IOException {
        DptShellPack.install(context, zipFile);
    }

    @Override
    public void downloadAndInstallDptPack(final ApkOptProgressCallback progress,
                                          final ApkOptTaskControl control) throws Exception {
        try {
            final String url = (String) ApkOptDataSupport.getStaticField(DptShellPack.class, "PACK_URL");
            final long size = ((Number) ApkOptDataSupport.getStaticField(
                    DptShellPack.class, "PACK_SIZE")).longValue();
            final String sha256 = (String) ApkOptDataSupport.getStaticField(
                    DptShellPack.class, "PACK_SHA256");
            final String cacheName = (String) ApkOptDataSupport.getStaticField(
                    DptShellPack.class, "PACK_CACHE_NAME");
            ApkOptDataSupport.checkpoint(null, control);
            ReaderPackDownloader.Progress rp = new ReaderPackDownloader.Progress() {
                @Override
                public void onProgress(long done, long total) {
                    ApkOptDataSupport.checkpoint(null, control);
                    if (progress != null) progress.onProgress(done, total);
                }
            };
            File zip = ReaderPackDownloader.downloadAar(
                    context, url, size, sha256, cacheName, rp, true);
            ApkOptDataSupport.checkpoint(null, control);
            DptShellPack.install(context, zip);
            ApkOptDataSupport.checkpoint(null, control);
            if (progress != null) progress.onProgress(size, size);
        } catch (Exception e) {
            if (ApkOptDataSupport.isCancelled(control)
                    || TransferCancelledException.isCancellation(e)) {
                throw new CancellationException("Operation cancelled");
            }
            throw e;
        }
    }
}
