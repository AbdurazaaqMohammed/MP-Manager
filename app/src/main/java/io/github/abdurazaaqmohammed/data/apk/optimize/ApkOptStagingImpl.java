package io.github.abdurazaaqmohammed.data.apk.optimize;

import android.content.Context;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.CancellationException;

import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptStagingPort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptStagingProgress;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptTaskControl;
import io.github.abdurazaaqmohammed.privilege.api.ShellProgress;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

/** Cache staging and elevated publish adapter for APK decompile output. */
public final class ApkOptStagingImpl implements ApkOptStagingPort {
    private final Context context;

    public ApkOptStagingImpl(Context context) {
        Context app = context.getApplicationContext();
        this.context = app != null ? app : context;
    }

    @Override
    public File createStageDir() throws IOException {
        try {
            return (File) ApkOptDataSupport.invokeStatic(stagingClass(), "create",
                    new Class<?>[]{Context.class}, context);
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("Cannot create decompile staging dir", e);
        }
    }

    @Override
    public void cleanupStageDir(File stageDir) {
        try {
            ApkOptDataSupport.invokeStatic(stagingClass(), "cleanup",
                    new Class<?>[]{File.class}, stageDir);
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Cannot clean decompile staging dir", e);
        }
    }

    @Override
    public int measureFileCount(File staged) {
        return FileUtils.measure(staged, 200000).files;
    }

    @Override
    public void publishStageDir(File staged, File destination,
                                final ApkOptStagingProgress progress,
                                final ApkOptTaskControl control) throws IOException {
        final TransferControl transfer = new TransferControl();
        ApkOptDataSupport.checkpoint(transfer, control);
        ShellProgress.Listener listener = new ShellProgress.Listener() {
            @Override
            public void onProgress(int filesDone, long bytesDone) {
                ApkOptDataSupport.checkpoint(transfer, control);
                if (progress != null) progress.onProgress(filesDone, bytesDone);
            }
        };
        try {
            ApkOptDataSupport.invokeStatic(stagingClass(), "publish",
                    new Class<?>[]{Context.class, File.class, File.class,
                            TransferControl.class, ShellProgress.Listener.class},
                    context, staged, destination, transfer, listener);
        } catch (IOException e) {
            throw e;
        } catch (CancellationException e) {
            throw e;
        } catch (Exception e) {
            if (io.github.abdurazaaqmohammed.util.io.TransferCancelledException
                    .isCancellation(e)) {
                throw new CancellationException("Operation cancelled");
            }
            throw new IOException("Cannot publish staged decompile output", e);
        }
        ApkOptDataSupport.checkpoint(transfer, control);
    }

    private static Class<?> stagingClass() throws ClassNotFoundException {
        return ApkOptDataSupport.featureClass("ApkDecompileStaging");
    }
}
