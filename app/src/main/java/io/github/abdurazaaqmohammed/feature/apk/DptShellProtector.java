package io.github.abdurazaaqmohammed.feature.apk;

import android.content.Context;

import com.luoye.dpt.builder.Apk;
import com.luoye.dpt.builder.AndroidPackage;
import com.luoye.dpt.config.Const;
import com.luoye.dpt.util.FileUtils;
import com.luoye.dpt.util.LogUtils;
import com.luoye.dpt.util.ProgressListener;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

import io.github.abdurazaaqmohammed.MPManager.R;

/**
 * Runs the ported dpt-shell APK protection processor on device.
 *
 * <p>The shell dex and per-ABI shell libraries ship in assets/dpt-shell and
 * are extracted to app storage once. The processor works in the cache
 * directory and writes the protected APK next to the source APK.</p>
 *
 * <p>Signing is abstracted behind {@link Signer} so this class stays outside
 * the re/ domain boundary (ArchRulesTest rule 1); the caller supplies the
 * signer from its own composition point.</p>
 */
public final class DptShellProtector {

    /** Signs one APK before alignment. The caller owns the implementation. */
    public interface Signer {
        void signApkPreAligned(File unsignedApk, File signedApk,
                               io.github.abdurazaaqmohammed.util.io.ProgressManager pm)
                throws Exception;
    }


    private static final String ASSET_ROOT = "dpt-shell";
    private static final String SHELL_SO_NAME = "libd6ffc260aec818c8.so";
    private static final String[] SHELL_ABIS = {"arm", "arm64", "x86", "x86_64"};
    private static final String RUNTIME_DIR = "dpt-shell-runtime";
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
        public Signer signer;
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
        if (options.sign && options.signer == null) {
            throw new IOException("Missing signing key");
        }
        File output = options.outputFile != null
                ? options.outputFile : generateOutputFile(options.inputFile);
        if (output.exists()) {
            if (!options.force) {
                throw new IOException(context.getString(R.string.dpt_output_exists, output.getName()));
            }
            //noinspection ResultOfMethodCallIgnored
            output.delete();
        }
        synchronized (DptShellProtector.class) {
            prepareRuntime(context);
            LogUtils.setOpenLog(true);
            LogUtils.setOpenNoisyLog(false);

            final Signer signer = options.signer;
            final boolean sign = options.sign;
            final ProgressManager pm = options.progressManager;
            AndroidPackage.ApkSigner apkSigner = sign
                    ? (unsignedApk, signedApk) -> {
                        if (pm != null) {
                            signer.signApkPreAligned(unsignedApk, signedApk, pm);
                        } else {
                            signer.signApkPreAligned(unsignedApk, signedApk, null);
                        }
                    }
                    : null;

            new Apk.Builder()
                    .filePath(options.inputFile.getAbsolutePath())
                    .outputPath(output.getAbsolutePath())
                    .sign(sign)
                    .signer(apkSigner)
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
        File base = new File(context.getFilesDir(), RUNTIME_DIR);
        File shellFiles = new File(base, "shell-files");
        copyAssetIfNeeded(context, ASSET_ROOT + "/dex/classes.dex",
                new File(shellFiles, "dex/classes.dex"));
        for (String abi : SHELL_ABIS) {
            copyAssetIfNeeded(context,
                    ASSET_ROOT + "/libs/" + abi + "/" + SHELL_SO_NAME,
                    new File(shellFiles, "libs/" + abi + "/" + SHELL_SO_NAME));
        }
        File work = new File(context.getCacheDir(), WORK_DIR);
        if (!work.exists() && !work.mkdirs()) {
            throw new IOException("Cannot create work directory");
        }
        FileUtils.setBaseDir(base.getAbsolutePath());
        Const.ROOT_OF_OUT_DIR = work.getAbsolutePath();
    }

    private static void copyAssetIfNeeded(Context context, String assetPath, File target)
            throws IOException {
        long assetSize;
        try (InputStream probe = context.getAssets().open(assetPath)) {
            assetSize = probe.available();
        }
        if (target.isFile() && target.length() == assetSize) {
            return;
        }
        File parent = target.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IOException("Cannot create asset directory");
        }
        try (InputStream in = context.getAssets().open(assetPath);
             FileOutputStream out = new FileOutputStream(target)) {
            byte[] buffer = new byte[16384];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
        }
    }
}
