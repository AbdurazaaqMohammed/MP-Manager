package io.github.abdurazaaqmohammed.domain.apk.optimize;

import java.io.File;
import java.io.IOException;

/** APK protection operations (APKEditor protector and dpt-shell protector plus its runtime pack). */
public interface ApkOptProtectPort {
    File editorProtectOutputFile(File input);

    /** Runs APKEditor protection; cleans up newly created output on OOM or cancellation. Blocking. */
    File protectWithEditor(File input, ApkOptEditorProtectOptions options,
                           ApkOptLogCallback logger, ApkOptProgressCallback progress,
                           ApkOptTaskControl control) throws Exception;

    File dptOutputFile(File input);

    /**
     * Runs dpt-shell protection; when {@code options.isSign()} is true signs the pre-aligned
     * output with {@code signer.signPreAligned}. Deletes output when cancelled during run.
     * Blocking; call off the UI thread.
     */
    File protectWithDpt(File input, File outputOrNull, ApkOptDptProtectOptions options,
                        ApkOptSigner signer, ApkOptProgressCallback progress,
                        ApkOptLogCallback logger, ApkOptTaskControl control) throws Exception;

    boolean isDptPackInstalled();

    File dptRuntimeBaseDir();

    File dptShellDir();

    void installDptPack(File zipFile) throws IOException;

    /** Downloads and verifies the pinned dpt-shell runtime pack, then extracts it. Blocking. */
    void downloadAndInstallDptPack(ApkOptProgressCallback progress,
                                   ApkOptTaskControl control) throws Exception;
}
