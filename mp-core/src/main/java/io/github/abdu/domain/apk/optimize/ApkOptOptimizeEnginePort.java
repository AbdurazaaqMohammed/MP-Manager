package io.github.abdu.domain.apk.optimize;

import com.reandroid.apk.APKLogger;

import io.github.abdu.util.io.TransferControl;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;

import java.io.File;
import java.util.Set;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;

/** Fast repack entries of the APK optimize engine. */
public interface ApkOptOptimizeEnginePort {
    File optimize(File apk, boolean deleteFiles, APKLogger logger,
                  TransferControl control, ApkZipAlignUtil.ProgressCallback progress)
            throws Exception;

    Set<String> resolveFilesToDelete();
}
