package io.github.abdurazaaqmohammed.re.impl;

import com.reandroid.apk.APKLogger;
import com.reandroid.apk.ApkBundle;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Set;

import io.github.abdurazaaqmohammed.re.api.RepackOptimizeBridge;
import io.github.abdurazaaqmohammed.re.apk.ApkProtectionDetector;
import io.github.abdurazaaqmohammed.re.apk.deepopt.AbiFilter;
import io.github.abdurazaaqmohammed.re.apk.deepopt.RepackUtil;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;

/** Adapter over AbiFilter, RepackUtil, and ApkProtectionDetector. See RepackOptimizeBridge. */
public final class RepackOptimizeBridgeImpl implements RepackOptimizeBridge {

    @Override
    public Set<String> availableAbis(File apk) throws IOException {
        return AbiFilter.getAvailableAbis(apk);
    }

    @Override
    public boolean shouldPruneAbi(String entryName, Set<String> targetAbis) {
        return AbiFilter.shouldPruneAbi(entryName, targetAbis);
    }

    @Override
    public void repack(File inputApk, File outFile, Set<String> filesToDelete,
                       APKLogger logger, TransferControl control,
                       ApkZipAlignUtil.ProgressCallback progress) throws IOException {
        RepackUtil.repack(inputApk, outFile, filesToDelete, logger, control, progress);
    }

    @Override
    public List<String> detectProtections(ApkBundle bundle) {
        ApkProtectionDetector.Result result = ApkProtectionDetector.detect(bundle);
        if (result == null || result.protections == null) return List.of();
        return List.copyOf(result.protections);
    }
}
