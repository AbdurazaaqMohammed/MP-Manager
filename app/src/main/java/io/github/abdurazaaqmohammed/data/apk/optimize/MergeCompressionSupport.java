package io.github.abdurazaaqmohammed.data.apk.optimize;

import android.content.Context;
import com.reandroid.apk.APKLogger;
import com.reandroid.apk.ApkModule;
import com.reandroid.apk.UncompressedFiles;
import com.reandroid.archive.InputSource;
import com.reandroid.arsc.chunk.xml.AndroidManifestBlock;
import com.reandroid.arsc.chunk.xml.ResXmlElement;
import com.reandroid.arsc.chunk.xml.ResXmlAttribute;
import com.reandroid.arsc.value.ValueType;
import java.util.zip.Deflater;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.util.archive.CompressionLevelLabels;

/** Applies compression to merged APK entries. */
public final class MergeCompressionSupport {
    private MergeCompressionSupport() {}

    public static void applyUltraMergeCompression(ApkModule mergedModule, Context context) {
        applyUltraMergeCompression(mergedModule, context, null);
    }

    /** Keeps embedded DEX stored and enables native extraction before compression. */
    public static void applyUltraMergeCompression(ApkModule module, Context context, APKLogger logger) {
        if (module == null || context == null) return;
        String saved = ServiceLocator.get().appSettingsPrefs().getString("apk_compress_level", "NORMAL");
        if (!"ULTRA".equals(CompressionLevelLabels.normalizeApkLevel(saved))) return;
        apply(module);
        if (logger != null) logger.logMessage(context.getString(R.string.logger_extract_native_libs, "true (ULTRA)"));
    }

    static void apply(ApkModule module) {
        boolean embedded = isUseEmbeddedDexEnabled(module);
        boolean hasNative = false;
        for (InputSource source : module.getInputSources()) {
            if (isNative(source.getAlias())) hasNative = true;
        }
        if (hasNative) {
            if (!module.hasAndroidManifest()) throw new IllegalStateException("Missing Android manifest");
            module.getAndroidManifest().setExtractNativeLibs(true);
            module.setExtractNativeLibs(true);
        }
        UncompressedFiles rules = module.getUncompressedFiles();
        java.util.Map<InputSource, Boolean> stored = new java.util.LinkedHashMap<>();
        for (InputSource source : module.getInputSources()) {
            String name = source.getAlias();
            if (name == null) name = source.getName();
            boolean keep = source.isUncompressed() || rules.isUncompressed(name) || rules.isUncompressed(source.getName());
            if (name != null && name.matches("classes(?:[2-9]|[1-9][0-9]+)?\\.dex")) keep = embedded;
            if (isNative(name)) keep = false;
            stored.put(source, keep);
        }
        rules.clearPaths();
        rules.clearExtensions();
        for (java.util.Map.Entry<InputSource, Boolean> entry : stored.entrySet()) {
            InputSource source = entry.getKey();
            source.setUncompressed(entry.getValue());
            if (entry.getValue()) rules.addPath(source.getAlias());
        }
        module.setCompressionLevel(Deflater.BEST_COMPRESSION);
    }

    private static boolean isNative(String name) {
        return name != null && name.matches("lib/[^/]+/[^/]+\\.so");
    }

    private static boolean isUseEmbeddedDexEnabled(ApkModule module) {
        try {
            if (!module.hasAndroidManifest()) return false;
            AndroidManifestBlock manifest = module.getAndroidManifest();
            ResXmlElement app = manifest != null ? manifest.getApplicationElement() : null;
            ResXmlAttribute attr = app != null ? app.searchAttributeByResourceId(0x0101059E) : null;
            return attr != null && attr.getValueType() == ValueType.BOOLEAN && attr.getValueAsBoolean();
        } catch (Exception ignored) {
            return false;
        }
    }

}
