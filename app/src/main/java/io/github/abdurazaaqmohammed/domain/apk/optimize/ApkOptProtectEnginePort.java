package io.github.abdurazaaqmohammed.domain.apk.optimize;

import com.luoye.dpt.util.ProgressListener;

import java.io.File;
import java.io.IOException;

/** dpt-shell protection and runtime pack entries of the protect engine. */
public interface ApkOptProtectEnginePort {
    File dptOutputFile(File input);

    File protectWithDpt(File input, File outputOrNull, ApkOptDptProtectOptions opts,
                        ProgressListener listener) throws Exception;

    boolean isDptPackInstalled();

    File dptRuntimeBaseDir();

    File dptShellDir();

    void installDptPack(File zipFile) throws IOException;

    File downloadPack(String url, long size, String sha256, String cacheName,
                      PackDownloadListener progress) throws Exception;

    /** Domain mirror of the engine pack download progress callback. */
    interface PackDownloadListener {
        void onProgress(long done, long total);
    }
}
