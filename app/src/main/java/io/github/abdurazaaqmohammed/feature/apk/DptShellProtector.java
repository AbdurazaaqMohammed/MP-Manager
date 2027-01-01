package io.github.abdurazaaqmohammed.feature.apk;
import io.github.abdurazaaqmohammed.feature.api.FeaturePortsHolder;
import io.github.abdurazaaqmohammed.feature.apk.DptShellPack;

import android.content.Context;

import com.luoye.dpt.builder.Apk;
import com.luoye.dpt.builder.AndroidPackage;
import com.luoye.dpt.config.Const;
import com.luoye.dpt.util.FileUtils;
import com.luoye.dpt.util.LogUtils;
import com.luoye.dpt.util.ProgressListener;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;

import java.io.File;
import java.io.IOException;


import io.github.abdurazaaqmohammed.re.api.ApkSigningApi.SigningKey;

/**
 * Runs the ported dpt-shell APK protection processor on device.
 *
 * <p>The shell dex and per-ABI shell libraries come from a downloaded
 * runtime pack and are extracted to app storage once. The processor works in
 * the cache directory and writes the protected APK next to the source APK.</p>
 */
public final class DptShellProtector {

    /** DPT texts; the composition root binds them via {@link #setTexts}. */
    private static volatile java.util.function.Supplier<io.github.abdurazaaqmohammed.domain.apk.DptShellTexts> texts =
            () -> { throw new IllegalStateException("DptShellTexts not bound"); };

    /** Binds the DPT texts at the composition root. */
    public static void setTexts(java.util.function.Supplier<io.github.abdurazaaqmohammed.domain.apk.DptShellTexts> supplier) { texts = supplier; }

    private static final String WORK_DIR = "dpt-work";
    private static final String OUTPUT_SUFFIX = "_dpt.apk";

    private DptShellProtector() {
    }

    public static final class Options {
        public File inputFile;
        public File outputFile;
        public boolean sign = true;
        public boolean keepClasses = false;
        public boolean smaller = false;
        public boolean debuggable = false;
        public boolean force = false;
        public int riskCheckFlags = 0;
        public SigningKey signWrapper;
        public ProgressListener progressListener;
        public ProgressManager progressManager;
    }

    public static File generateOutputFile(File input) {
        String name = input.getName();
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        File parent = input.getParentFile();
        return parent == null ? new File(base + OUTPUT_SUFFIX)
                : new File(parent, base + OUTPUT_SUFFIX);
    }

    public static File protect(Context context, Options options) throws Exception {
        if (context == null) {
            throw new IOException("Missing context");
        }
        if (options == null || options.inputFile == null || !options.inputFile.isFile()) {
            throw new IOException("Input APK does not exist");
        }
        if (options.sign && options.signWrapper == null) {
            throw new IOException("Missing signing key");
        }
        File output = options.outputFile != null
                ? options.outputFile : generateOutputFile(options.inputFile);
        if (output.exists()) {
            if (!options.force) {
                throw new IOException(String.format(texts.get().outputExists(), output.getName()));
            }
            //noinspection ResultOfMethodCallIgnored
            output.delete();
        }
        synchronized (DptShellProtector.class) {
            prepareRuntime(context);
            LogUtils.setOpenLog(true);
            LogUtils.setOpenNoisyLog(false);

            final SigningKey signWrapper = options.signWrapper;
            final boolean sign = options.sign;
            final ProgressManager pm = options.progressManager;
            AndroidPackage.ApkSigner signer = sign
                    ? (unsignedApk, signedApk) -> {
                        if (pm != null) {
                            signWrapper.signApkPreAligned(unsignedApk, signedApk, pm, 96, 100);
                        } else {
                            signWrapper.signApkPreAligned(unsignedApk, signedApk);
                        }
                    }
                    : null;

            new Apk.Builder()
                    .filePath(options.inputFile.getAbsolutePath())
                    .outputPath(output.getAbsolutePath())
                    .sign(sign)
                    .signer(signer)
                    .debuggable(options.debuggable)
                    .appComponentFactory(true)
                    .keepClasses(options.keepClasses)
                    .smaller(options.smaller)
                    .riskCheckFlags(options.riskCheckFlags)
                    .context(context)
                    .progressListener(options.progressListener)
                    .build()
                    .protect();
        }
        if (!output.isFile() || output.length() == 0) {
            throw new IOException("Protected APK was not created");
        }
        return output;
    }

    private static void prepareRuntime(Context context) throws IOException {
        if (!DptShellPack.isInstalled(context)) {
            throw new IOException(texts.get().packMissing());
        }
        File base = DptShellPack.runtimeBase(context);
        File work = new File(FeaturePortsHolder.get().filesDirs().cacheDir(), WORK_DIR);
        if (!work.exists() && !work.mkdirs()) {
            throw new IOException("Cannot create work directory");
        }
        FileUtils.setBaseDir(base.getAbsolutePath());
        Const.ROOT_OF_OUT_DIR = work.getAbsolutePath();
    }
}
