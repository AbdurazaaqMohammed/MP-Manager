package io.github.abdurazaaqmohammed.data.apk.optimize;

import android.content.Context;

import com.reandroid.apk.APKLogger;
import com.reandroid.apkeditor.compile.BuildOptions;

import java.io.File;
import java.io.IOException;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptAapt2BuildPort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptLogCallback;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptTaskControl;
import io.github.abdurazaaqmohammed.feature.apk.Aapt2ApkBuilder;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

/** AAPT2 full-folder APK build adapter. */
public final class ApkOptAapt2BuildImpl implements ApkOptAapt2BuildPort {
    private final Context context;

    public ApkOptAapt2BuildImpl(Context context) {
        Context app = context.getApplicationContext();
        this.context = app != null ? app : context;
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
        return Aapt2ApkBuilder.build(context, options, apkLogger, transfer);
    }

    @Override
    public File resolveResDir(File folder, String resDirName) {
        try {
            return (File) ApkOptDataSupport.invokeStatic(Aapt2ApkBuilder.class, "resolveResDir",
                    new Class<?>[]{File.class, String.class}, folder, resDirName);
        } catch (Exception e) {
            if (e instanceof RuntimeException) throw (RuntimeException) e;
            throw new IllegalStateException("resolveResDir failed", e);
        }
    }

    @Override
    public File assetsDir(File folder) {
        try {
            return (File) ApkOptDataSupport.invokeStatic(Aapt2ApkBuilder.class, "assetsDir",
                    new Class<?>[]{File.class}, folder);
        } catch (Exception e) {
            if (e instanceof RuntimeException) throw (RuntimeException) e;
            throw new IllegalStateException("assetsDir failed", e);
        }
    }

    @Override
    public Integer parseFrameworkApi(String fileName) {
        try {
            return (Integer) ApkOptDataSupport.invokeStatic(Aapt2ApkBuilder.class,
                    "parseFrameworkApi", new Class<?>[]{String.class}, fileName);
        } catch (Exception e) {
            if (e instanceof RuntimeException) throw (RuntimeException) e;
            throw new IllegalStateException("parseFrameworkApi failed", e);
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<File> frameworkCandidates(int preferredApi) throws IOException {
        try {
            Integer preferred = preferredApi > 0 ? preferredApi : null;
            return (List<File>) ApkOptDataSupport.invokeStatic(Aapt2ApkBuilder.class,
                    "frameworkCandidates", new Class<?>[]{Context.class, Integer.class},
                    context, preferred);
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("frameworkCandidates failed", e);
        }
    }
}
