package io.github.abdurazaaqmohammed.data.apk.optimize;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import com.reandroid.apk.ApkBundle;
import com.reandroid.apk.ApkModule;
import com.reandroid.apkeditor.Util;

import net.lingala.zip4j.model.enums.CompressionLevel;

import java.io.File;
import java.io.IOException;
import java.util.function.Supplier;

import io.github.abdurazaaqmohammed.domain.apk.ApkOptCompressionRules;
import io.github.abdurazaaqmohammed.domain.apk.SplitBaseHelper;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkMergeEnginePort;
import io.github.abdurazaaqmohammed.util.io.FileUtils;

/**
 * Data engine for bundle merge and preferred compression.
 * Owns the prefs read moved verbatim from ui.apk.MergeUtil.
 */
public final class ApkMergeEngineImpl implements ApkMergeEnginePort {
    private final SharedPreferences prefs;
    private final Supplier<File> outputFolder;

    public ApkMergeEngineImpl(Context context, Supplier<File> outputFolder) {
        Context app = context.getApplicationContext();
        Context ctx = app != null ? app : context;
        this.prefs = PreferenceManager.getDefaultSharedPreferences(ctx);
        this.outputFolder = outputFolder;
    }

    @Override
    public String compressionLevelKey() {
        return ApkOptCompressionRules.APK_COMPRESS_LEVEL_KEY;
    }

    @Override
    public CompressionLevel preferredCompressionLevel() {
        try {
            String s = prefs.getString(compressionLevelKey(), CompressionLevel.NORMAL.name());
            return CompressionLevel.valueOf(s);
        } catch (Exception e) {
            return CompressionLevel.NORMAL;
        }
    }

    @Override
    public String preferredCompressionLevelName() {
        return preferredCompressionLevel().name();
    }

    @Override
    public int toDeflaterLevel(CompressionLevel level) {
        return ApkOptCompressionRules.toDeflaterLevel(level);
    }

    @Override
    public int preferredDeflaterLevel() {
        return ApkOptCompressionRules.toDeflaterLevel(preferredCompressionLevel());
    }

    @Override
    public void applyPreferredCompression(ApkBundle bundle) {
        try {
            bundle.setCompressionLevel(
                    ApkOptCompressionRules.defaultInstance.toDeflaterLevel(preferredCompressionLevel()));
        } catch (Exception ignored) {
        }
    }

    @Override
    public File mergeBundle(ApkBundle bundle) throws IOException {
        for (ApkModule apkModule : bundle.getApkModuleList()) {
            String protect = Util.isProtected(apkModule);
            if (protect != null) {

            }
        }
        System.gc();
        try (ApkModule mergedModule = bundle.mergeModules(false)) {
            SplitBaseHelper.sanitizeManifest(mergedModule);
            try {
                mergedModule.setCompressionLevel(
                        ApkOptCompressionRules.defaultInstance.toDeflaterLevel(preferredCompressionLevel()));
            } catch (Exception ignored) {
            }
            mergedModule.refreshTable();
            mergedModule.refreshManifest();
            File outputFile = FileUtils.getUnusedFile(
                    outputFolder.get(), mergedModule.getPackageName() + ".apk");
            mergedModule.writeApk(outputFile);
            return outputFile;
        }
    }
}