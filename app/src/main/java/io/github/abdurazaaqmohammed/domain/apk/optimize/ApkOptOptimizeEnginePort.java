package io.github.abdurazaaqmohammed.domain.apk.optimize;

import android.content.SharedPreferences;

import com.reandroid.apk.APKLogger;

import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;

import java.io.File;
import java.util.Set;

/** Fast repack entries of the APK optimize engine. */
public interface ApkOptOptimizeEnginePort {
    File optimize(File apk, boolean deleteFiles, SharedPreferences settings, APKLogger logger,
                  TransferControl control, ApkZipAlignUtil.ProgressCallback progress)
            throws Exception;

    Set<String> resolveFilesToDelete(SharedPreferences settings);
}
