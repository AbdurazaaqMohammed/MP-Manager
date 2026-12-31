package io.github.abdurazaaqmohammed.feature.apk;
import io.github.abdurazaaqmohammed.ui.apk.ApkOptimizeDialog;
import io.github.abdurazaaqmohammed.ui.apk.MergeUtil;
import io.github.abdurazaaqmohammed.feature.apk.DptShellPack;

import android.content.Context;

import com.reandroid.apk.ApkModule;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CancellationException;

import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptBuildHelperPort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptFolderHelperPort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptMergeHelperPort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptPackSpec;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProtectHelperPort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptResourceEntryPort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptSettingsRulePort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptSpecQueryPort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptSpecs;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptStagingEnginePort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptStagingProgress;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptTaskControl;
import io.github.abdurazaaqmohammed.privilege.api.ShellProgress;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

/**
 * Bridges APK optimize domain ports to the owning feature engines.
 * Same-package package-private members are called directly. Private members use
 * class-literal member lookups because Java denies same-package access to them.
 */
public final class ApkOptEngineBridge implements ApkOptBuildHelperPort, ApkOptResourceEntryPort,
        ApkOptSpecQueryPort, ApkOptFolderHelperPort, ApkOptMergeHelperPort,
        ApkOptStagingEnginePort, ApkOptProtectHelperPort, ApkOptSettingsRulePort {

    public ApkOptEngineBridge() {
    }

    static Context bridgeContext() {
        Context app = io.github.ratul.topactivity.App.getInstance();
        if (app != null && app.getApplicationContext() != null) {
            return app.getApplicationContext();
        }
        return ServiceLocator.get().appContext();
    }

    @Override
    public File resolveResDir(File folder, String resDirName) {
        try {
            return Aapt2ApkBuilder.resolveResDir(folder, resDirName);
        } catch (Exception e) {
            if (e instanceof RuntimeException) throw (RuntimeException) e;
            throw new IllegalStateException("resolveResDir failed", e);
        }
    }

    @Override
    public File assetsDir(File folder) {
        try {
            return Aapt2ApkBuilder.assetsDir(folder);
        } catch (Exception e) {
            if (e instanceof RuntimeException) throw (RuntimeException) e;
            throw new IllegalStateException("assetsDir failed", e);
        }
    }

    @Override
    public Integer parseFrameworkApi(String fileName) {
        try {
            return Aapt2ApkBuilder.parseFrameworkApi(fileName);
        } catch (Exception e) {
            if (e instanceof RuntimeException) throw (RuntimeException) e;
            throw new IllegalStateException("parseFrameworkApi failed", e);
        }
    }

    @Override
    public List<File> frameworkCandidates(int preferredApi) throws IOException {
        try {
            Integer preferred = preferredApi > 0 ? preferredApi : null;
            return Aapt2ApkBuilder.frameworkCandidates(bridgeContext(), preferred);
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("frameworkCandidates failed", e);
        }
    }

    @Override
    public File unusedResourceOutputDir(File input) {
        try {
            return Aapt2ResourceDecompiler.unusedOutputDir(input);
        } catch (Exception e) {
            if (e instanceof RuntimeException) throw (RuntimeException) e;
            throw new IllegalStateException("unusedOutputDir failed", e);
        }
    }

    @Override
    public boolean isBinaryXmlEntry(String name) {
        try {
            return Aapt2ResourceDecompiler.isBinaryXmlEntry(name);
        } catch (Exception e) {
            if (e instanceof RuntimeException) throw (RuntimeException) e;
            throw new IllegalStateException("isBinaryXmlEntry failed", e);
        }
    }

    @Override
    public boolean isCopiedResourceEntry(String name) {
        try {
            return Aapt2ResourceDecompiler.isCopiedResourceEntry(name);
        } catch (Exception e) {
            if (e instanceof RuntimeException) throw (RuntimeException) e;
            throw new IllegalStateException("isCopiedResourceEntry failed", e);
        }
    }

    @Override
    public ApkOptSpecs scanSpecs(File apk) throws IOException {
        try {
            Aapt2ApkSpecs.Specs scanned = Aapt2ApkSpecs.scan(apk);
            Collection<String> densities = castStrings(scanned.densities);
            Collection<String> languages = castStrings(scanned.languages);
            Collection<String> abis = castStrings(scanned.abis);
            return new ApkOptSpecs(densities, languages, abis);
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("Cannot scan APK specs", e);
        }
    }

    private static Collection<String> castStrings(Object value) {
        List<String> result = new ArrayList<>();
        if (value instanceof Collection<?>) {
            for (Object item : (Collection<?>) value) {
                if (item instanceof String) result.add((String) item);
            }
        }
        return result;
    }

    @Override
    public String densityBucket(int dpi) {
        try {
            return Aapt2ApkSpecs.densityBucket(dpi);
        } catch (Exception e) {
            throw new IllegalStateException("densityBucket failed", e);
        }
    }

    @Override
    public List<String> split(String csv) {
        try {
            return new ArrayList<>(Aapt2ApkSpecs.split(csv));
        } catch (Exception e) {
            throw new IllegalStateException("split failed", e);
        }
    }

    @Override
    public String dexNameFor(String smaliDirName) {
        try {
            return FolderCompiler.dexNameFor(smaliDirName);
        } catch (Exception e) {
            if (e instanceof RuntimeException) throw (RuntimeException) e;
            throw new IllegalStateException("dexNameFor failed", e);
        }
    }

    @Override
    public File findManifest(File folder) {
        try {
            return FolderCompiler.findManifest(folder);
        } catch (Exception e) {
            if (e instanceof RuntimeException) throw (RuntimeException) e;
            throw new IllegalStateException("findManifest failed", e);
        }
    }

    @Override
    public File resolveCompileResDir(File folder) {
        try {
            return FolderCompiler.resolveCompileResDir(folder);
        } catch (Exception e) {
            if (e instanceof RuntimeException) throw (RuntimeException) e;
            throw new IllegalStateException("resolveCompileResDir failed", e);
        }
    }

    /**
     * MergeUtil.findBaseSplit is a private method, so Java denies direct same-package calls.
     * Use a class-literal method lookup and keep the original cause mapping.
     */
    @Override
    public String findBaseSplit(File archive) throws IOException {
        List<FileHeader> splits = new ArrayList<>();
        try (ZipFile zf = new ZipFile(archive)) {
            for (FileHeader fh : zf.getFileHeaders()) {
                if (!fh.isDirectory()
                        && fh.getFileName().toLowerCase(Locale.US).endsWith(".apk")) {
                    splits.add(fh);
                }
            }
        }
        if (splits.isEmpty()) return null;
        try {
            Method method = MergeUtil.class.getDeclaredMethod("findBaseSplit", List.class);
            method.setAccessible(true);
            return (String) method.invoke(null, splits);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException) throw (RuntimeException) cause;
            if (cause instanceof IOException) throw (IOException) cause;
            throw new IOException("findBaseSplit failed", cause);
        } catch (Exception e) {
            if (e instanceof RuntimeException) throw (RuntimeException) e;
            throw new IOException("findBaseSplit failed", e);
        }
    }

    /**
     * MergeUtil.sanitizeManifest is a private method, so Java denies direct same-package calls.
     * Use a class-literal method lookup and keep the original cause mapping.
     */
    @Override
    public void sanitizeMergedModule(Object module) throws Exception {
        Method method = MergeUtil.class.getDeclaredMethod("sanitizeManifest", ApkModule.class);
        method.setAccessible(true);
        try {
            method.invoke(null, module);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof Exception) throw (Exception) cause;
            if (cause instanceof Error) throw (Error) cause;
            throw new IOException(cause);
        }
    }

    @Override
    public File createStageDir() throws IOException {
        try {
            return ApkDecompileStaging.create(bridgeContext());
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("Cannot create decompile staging dir", e);
        }
    }

    @Override
    public void cleanupStageDir(File stageDir) {
        try {
            ApkDecompileStaging.cleanup(stageDir);
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Cannot clean decompile staging dir", e);
        }
    }

    @Override
    public void publishStageDir(File staged, File destination,
                                final ApkOptStagingProgress progress,
                                final ApkOptTaskControl control) throws IOException {
        final TransferControl transfer = new TransferControl();
        checkpoint(transfer, control);
        ShellProgress.Listener listener = new ShellProgress.Listener() {
            @Override
            public void onProgress(int filesDone, long bytesDone) {
                checkpoint(transfer, control);
                if (progress != null) progress.onProgress(filesDone, bytesDone);
            }
        };
        try {
            ApkDecompileStaging.publish(bridgeContext(), staged, destination, transfer, listener);
        } catch (IOException e) {
            throw e;
        } catch (CancellationException e) {
            throw e;
        } catch (Exception e) {
            if (TransferCancelledException.isCancellation(e)) {
                throw new CancellationException("Operation cancelled");
            }
            throw new IOException("Cannot publish staged decompile output", e);
        }
        checkpoint(transfer, control);
    }

    private static void checkpoint(TransferControl transfer, ApkOptTaskControl control) {
        if (control != null && control.isCancelled()) {
            if (transfer != null) transfer.cancel();
            throw new CancellationException("Operation cancelled");
        }
        if (transfer != null) transfer.checkpoint();
    }

    /**
     * DptShellPack declares the pinned pack constants as private fields.
     * Read them through a class-literal field lookup so values keep one owner.
     */
    @Override
    public ApkOptPackSpec dptPackSpec() throws Exception {
        return new ApkOptPackSpec(
                (String) staticField("PACK_URL"),
                ((Number) staticField("PACK_SIZE")).longValue(),
                (String) staticField("PACK_SHA256"),
                (String) staticField("PACK_CACHE_NAME"));
    }

    private static Object staticField(String name) throws Exception {
        Field field = DptShellPack.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(null);
    }

    /**
     * ApkOptimizeDialog.regexRuleBody is a private method, so Java denies direct same-package calls.
     * Use a class-literal method lookup and keep the original exception mapping.
     */
    @Override
    public String regexRuleBody(String entry) {
        try {
            Method method = ApkOptimizeDialog.class.getDeclaredMethod("regexRuleBody", String.class);
            method.setAccessible(true);
            return (String) method.invoke(null, entry);
        } catch (Exception e) {
            if (e instanceof RuntimeException) throw (RuntimeException) e;
            throw new IllegalStateException("regexRuleBody failed", e);
        }
    }
}
