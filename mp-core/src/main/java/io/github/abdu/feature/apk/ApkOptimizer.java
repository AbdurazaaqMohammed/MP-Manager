package io.github.abdu.feature.apk;

import io.github.abdu.re.api.RepackOptimizeBridgeHolder;
import io.github.abdu.util.io.FileUtils;
import io.github.abdu.util.io.TransferControl;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;


import android.content.Context;
import android.content.SharedPreferences;

import com.reandroid.apk.APKLogger;


import java.io.File;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;

/**
 * Fast repack of an APK: strip signatures, drop the junk-file set, enforce installer
 * alignment - a raw single-pass copy (no extraction, no re-deflation). Deep optimization
 * owns recompression; this path finishes in seconds.
 */
public class ApkOptimizer {

    public static final String[] DEFAULT_FILES_TO_DELETE = {
            "assets/audience_network.dex",
            "androidsupportmultidexversion.txt", "DebugProbesKt.bin", "stamp-cert-sha256",
            "user-messaging-platform.properties", "transport-runtime.properties",
            "transport-backend-cct.properties", "transport-api.properties",
            "protolite-well-known-types.properties", "play-services-tasks.properties",
            "play-services-stats.properties", "play-services-measurement-sdk-api.properties",
            "play-services-measurement-sdk.properties", "play-services-measurement-impl.properties",
            "play-services-measurement-base.properties", "play-services-measurement-api.properties",
            "play-services-measurement.properties", "play-services-cloud-messaging.properties",
            "play-services-basement.properties", "play-services-base.properties",
            "play-services-appset.properties", "play-services-ads-lite.properties",
            "play-services-ads-identifier.properties", "play-services-ads-base.properties",
            "play-services-ads.properties", "firebase-abt.properties",
            "firebase-analytics-ktx.properties", "firebase-analytics.properties",
            "firebase-annotations.properties", "firebase-common-ktx.properties",
            "firebase-common.properties", "firebase-components.properties",
            "firebase-config-ktx.properties", "firebase-config.properties",
            "firebase-crashlytics-ktx.properties", "firebase-crashlytics.properties",
            "firebase-datatransport.properties", "firebase-encoders-json.properties",
            "firebase-encoders-proto.properties", "firebase-encoders.properties",
            "firebase-iid-interop.properties", "firebase-installations-interop.properties",
            "firebase-installations.properties", "firebase-measurement-connector.properties",
            "firebase-messaging-ktx.properties", "firebase-messaging.properties",
            "firebase-perf-ktx.properties", "firebase-perf.properties"
    };

    public static Set<String> resolveFilesToDelete(SharedPreferences settings) {
        if (settings != null) {
            Set<String> saved = settings.getStringSet("filesToDelete", null);
            if (saved != null) return new HashSet<>(saved);
        }
        return new HashSet<>(Arrays.asList(DEFAULT_FILES_TO_DELETE));
    }

    public static File optimize(Context context, File apk, boolean deleteFiles,
                                SharedPreferences settings, APKLogger logger) throws Exception {
        return optimize(context, apk, deleteFiles, settings, logger, null, null);
    }

    public static File optimize(Context context, File apk, boolean deleteFiles,
                                SharedPreferences settings, APKLogger logger,
                                TransferControl control,
                                ApkZipAlignUtil.ProgressCallback progress) throws Exception {
        Set<String> filesToDelete = deleteFiles ? resolveFilesToDelete(settings) : null;
        String base = apk.getName().replaceFirst("(?i)\\.apk$", "");
        if (base.equals(apk.getName())) base = apk.getName();
        File optFile = FileUtils.getUnusedFile(new File(apk.getParentFile(), base + "_opt.apk"));
        RepackOptimizeBridgeHolder.bridge().repack(apk, optFile, filesToDelete, logger, control, progress);
        return optFile;
    }
}
