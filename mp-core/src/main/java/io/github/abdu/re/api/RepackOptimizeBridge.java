package io.github.abdu.re.api;

import com.reandroid.apk.APKLogger;
import com.reandroid.apk.ApkBundle;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Set;

import io.github.abdu.util.io.TransferControl;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;

/**
 * Operation-level bridge over the fast repack and ABI pruning engines.
 *
 * <p>Screen code calls these methods instead of the engine classes. The
 * engines stay inside the re domain. Signatures expose files, strings,
 * sets, and the progress types that the callers already hold.
 */
public interface RepackOptimizeBridge {

    /** Returns the native library ABIs of the APK, in first-seen order. */
    Set<String> availableAbis(File apk) throws IOException;

    /** Returns true when a native library entry misses the target ABIs. */
    boolean shouldPruneAbi(String entryName, Set<String> targetAbis);

    /**
     * Repacks the APK in one raw pass. The pass strips signatures, drops
     * the junk-file set, and enforces installer alignment.
     */
    void repack(File inputApk, File outFile, Set<String> filesToDelete,
                APKLogger logger, TransferControl control,
                ApkZipAlignUtil.ProgressCallback progress) throws IOException;

    /** Returns the protection names of a loaded split bundle. Never null. */
    List<String> detectProtections(ApkBundle bundle);
}
