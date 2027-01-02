package io.github.abdu.ui.apk;

import io.github.abdu.app.UiPortsApkTools;
import io.github.abdu.domain.apk.tools.ApkArchiveFacts;
import io.github.abdu.util.misc.AppExecutors;

import java.io.File;
import java.util.function.Consumer;

// ApkInfoDialogs native-feature scan cache. Bodies move verbatim from ApkInfoDialogs.
public final class ApkInfoNativeScanOps {
    private ApkInfoNativeScanOps() {}

    /**
     * Last known availability for the native/Flutter More entries:
     * [0] = APK contains libil2cpp.so (il2cppdumper), [1] = APK contains any
     * lib/*.so (LibPatcher), [2] = Flutter artifacts. Published by the info
     * loader, or refreshed in the background by {@link #nativeScanAsync(File, Consumer)}
     * when the More menu is opened before the loader has finished.
     */
    static boolean[] nativeScanCached(ApkInfoDialogs host, File file) {
        synchronized (host) {
            if (host.nativeScanResult != null && host.nativeScanFile != null && host.nativeScanFile.equals(file)
                    && host.nativeScanSize == file.length() && host.nativeScanModified == file.lastModified()) {
                return host.nativeScanResult;
            }
            return null;
        }
    }

    /** Records a fresh triple with the file identity it was derived from. */
    static void setNativeScan(ApkInfoDialogs host, File file, boolean[] result) {
        synchronized (host) {
            host.nativeScanFile = file;
            host.nativeScanSize = file.length();
            host.nativeScanModified = file.lastModified();
            host.nativeScanResult = result;
        }
    }

    /**
     * Ensures {@link #nativeScanCached(File)} has a result for {@code file}
     * without doing ZIP I/O on the caller's thread. The scan reuses the info
     * loader's single central-directory pass, so detection stays identical to
     * the info dialog. {@code onDone} always runs on the main thread, whether
     * the result was already cached or a fresh scan was needed.
     */
    static void nativeScanAsync(ApkInfoDialogs host, File file, Consumer<boolean[]> onDone) {
        boolean[] cached = nativeScanCached(host, file);
        if (cached != null) {
            AppExecutors.runOnUiIfAlive(host.context, () -> onDone.accept(cached));
            return;
        }
        AppExecutors.io().execute(() -> {
            boolean[] r = new boolean[3];
            try {
                ApkArchiveFacts facts = UiPortsApkTools.apkToolsInfoQuery().scanArchive(file);
                if (facts != null) {
                    r[0] = facts.il2cpp();
                    r[1] = facts.nativeLibs();
                    r[2] = facts.flutter();
                }
            } catch (Exception ignored) {
                // Keep all-false fallback, same as the previous synchronous scan.
            }
            setNativeScan(host, file, r);
            AppExecutors.runOnUiIfAlive(host.context, () -> onDone.accept(r));
        });
    }
}
