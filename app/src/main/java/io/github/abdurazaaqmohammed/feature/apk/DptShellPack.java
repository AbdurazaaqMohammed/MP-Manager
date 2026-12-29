package io.github.abdurazaaqmohammed.feature.apk;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;

import io.github.abdurazaaqmohammed.feature.reader.ReaderPackDownloader;

/**
 * Downloadable runtime files for the dpt-shell protector.
 *
 * <p>The shell dex and the per-ABI shell libraries are not in the APK. The
 * app downloads one verified ZIP pack on first use and extracts it into
 * private storage. The pinned size and SHA-256 reject any other file.</p>
 */
public final class DptShellPack {

    /** Release asset with dex/classes.dex and libs/&lt;abi&gt;/libd6ffc260aec818c8.so. */
    private static final String PACK_URL =
            "https://github.com/AbdurazaaqMohammed/MP-Manager/releases/download/tool-packs-v1/dpt-shell-pack.zip";
    private static final long PACK_SIZE = 1106886L;
    private static final String PACK_SHA256 =
            "08fb981eb2c37579ff0657955dd3d7df4ce736566c9e08013a4594a1a0c3916a";
    private static final String PACK_CACHE_NAME = "dpt-shell-pack";

    private static final String RUNTIME_DIR = "dpt-shell-runtime";
    private static final String SHELL_DIR = "shell-files";
    private static final String MARKER = "pack.sha256";

    private static final String[] ENTRIES = {
            "dex/classes.dex",
            "libs/arm/libd6ffc260aec818c8.so",
            "libs/arm64/libd6ffc260aec818c8.so",
            "libs/x86/libd6ffc260aec818c8.so",
            "libs/x86_64/libd6ffc260aec818c8.so",
    };

    private DptShellPack() {
    }

    /** Directory that holds shell-files/dex and shell-files/libs. */
    public static File runtimeBase(Context context) {
        return new File(context.getFilesDir(), RUNTIME_DIR);
    }

    public static File shellDir(Context context) {
        return new File(runtimeBase(context), SHELL_DIR);
    }

    public static boolean isInstalled(Context context) {
        try {
            File marker = new File(runtimeBase(context), MARKER);
            if (!marker.isFile() || !PACK_SHA256.equals(readText(marker).trim())) return false;
            for (String entry : ENTRIES) {
                if (!new File(shellDir(context), entry).isFile()) return false;
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Run onReady now when the pack is installed, otherwise ask the user to
     * download it first. onReady runs on the main thread.
     */

    /** Verify and extract a pack ZIP into private storage. */
    public static synchronized void install(Context context, File zip) throws IOException {
        if (!ReaderPackDownloader.verify(zip, PACK_SIZE, PACK_SHA256)) {
            throw new IOException("dpt-shell pack integrity check failed");
        }
        File dir = shellDir(context);
        for (String entry : ENTRIES) {
            if (!ReaderPackDownloader.extractEntry(zip, entry, new File(dir, entry))) {
                throw new IOException("dpt-shell pack is missing " + entry);
            }
        }
        File marker = new File(runtimeBase(context), MARKER);
        File parent = marker.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("Cannot create dpt-shell runtime directory");
        }
        try (FileOutputStream out = new FileOutputStream(marker)) {
            out.write(PACK_SHA256.getBytes("US-ASCII"));
        }
    }

    private static String readText(File file) throws IOException {
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] data = new byte[(int) file.length()];
            int offset = 0;
            while (offset < data.length) {
                int read = in.read(data, offset, data.length - offset);
                if (read < 0) break;
                offset += read;
            }
            return new String(data, 0, offset, "US-ASCII");
        }
    }
}
