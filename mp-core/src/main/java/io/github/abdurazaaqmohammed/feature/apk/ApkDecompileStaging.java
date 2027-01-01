package io.github.abdurazaaqmohammed.feature.apk;

import android.content.Context;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import io.github.abdurazaaqmohammed.feature.api.FeaturePortsHolder;
import io.github.abdurazaaqmohammed.privilege.api.FileOpsSession.CopyOp;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellProgress;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

/**
 * Stages a decompile into the app cache and publishes it to the real folder.
 *
 * <p>Writing the thousands of small output files through the public storage
 * FUSE layer is the slow part of a decompile. The cache is on the data
 * partition, so the decompile writes there. The result then moves once with
 * the native I/O daemon ({@code mpio}), which maps public storage to
 * {@code /data/media} when it runs as root and skips FUSE entirely.</p>
 */
final public class ApkDecompileStaging {

    private static final String STAGE_DIR = "apk_decompile";

    private ApkDecompileStaging() {
    }

    /** Creates a new empty staging directory under the app cache. */
    public static File create(Context context) throws IOException {
        File root = new File(FeaturePortsHolder.get().filesDirs().cacheDir(), STAGE_DIR);
        File dir = new File(root, UUID.randomUUID().toString());
        if (!dir.mkdirs() && !dir.isDirectory()) {
            throw new IOException("Cannot create decompile staging dir: " + dir);
        }
        pruneOldStages(root, dir);
        return dir;
    }

    /** Removes leftovers of an earlier run that was killed mid-decompile. */
    private static void pruneOldStages(File root, File keep) {
        File[] children = root.listFiles();
        if (children == null) return;
        long cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L;
        for (File child : children) {
            if (child.equals(keep) || child.lastModified() >= cutoff) continue;
            FileUtils.deleteTree(child, null);
        }
    }

    /** Removes a staging directory and all of its files. */
    public static void cleanup(File stageDir) {
        if (stageDir != null) FileUtils.deleteTree(stageDir, null);
    }

    /**
     * Moves the staged output to the destination folder.
     *
     * <p>The destination is deleted first. Without that, a directory move
     * would land inside the existing folder instead of replacing it. The move
     * uses rename when both paths share a filesystem. Otherwise the elevated
     * backend copies with {@code mpio}, or a plain copy runs as fallback.</p>
     */
    public static void publish(Context context, File staged, File destination,
                        TransferControl control, ShellProgress.Listener progress) throws IOException {
        String destPath = destination.getAbsolutePath();
        boolean elevated = PrivilegeManager.Files.needsElevated(context, destPath);
        if (PrivilegeManager.Files.exists(context, destPath)) {
            try {
                PrivilegeManager.Files.delete(context, destPath, elevated);
            } catch (IOException plainFailure) {
                // An earlier elevated move can leave entries this uid cannot
                // remove. Retry through the elevated backend before giving up.
                if (elevated || !PrivilegeManager.Files.fileOpsOn(context)) throw plainFailure;
                PrivilegeManager.Files.delete(context, destPath, true);
            }
        }
        List<CopyOp> ops = Collections.singletonList(
                new CopyOp(staged.getAbsolutePath(), destPath, true, false));
        try {
            PrivilegeManager.Files.moveAll(context, ops, progress, control);
        } catch (IOException nativeFailure) {
            if (TransferCancelledException.isCancellation(nativeFailure)) throw nativeFailure;
            // The elevated helper can fail to read the app-private staging
            // folder. For example, the Shizuku shell cannot enter the app
            // cache. Remove a partial destination and copy from this process.
            try {
                PrivilegeManager.Files.delete(context, destPath,
                        PrivilegeManager.Files.fileOpsOn(context));
            } catch (Exception ignored) {
            }
            copyFromApp(staged, destination, control, progress);
        }
    }

    /** Fallback copy that runs as the app uid and then removes the staging tree. */
    private static void copyFromApp(File staged, File destination,
                                    TransferControl control,
                                    ShellProgress.Listener progress) throws IOException {
        long[] files = {0L};
        long[] bytes = {0L};
        FileUtils.copyFolder(staged, destination, new FileUtils.TransferListener() {
            @Override
            public void onFile(File source, File target) {
                files[0]++;
                if (progress != null) {
                    progress.onProgress((int) Math.min(Integer.MAX_VALUE, files[0]), bytes[0],
                            source == null ? "" : source.getName());
                }
            }

            @Override
            public void onBytes(long count) {
                if (count > 0L) bytes[0] += count;
            }

            @Override
            public void checkpoint() {
                if (control != null) control.checkpoint();
            }
        });
        FileUtils.deleteTree(staged, null);
    }
}
