package io.github.abdurazaaqmohammed.re.diff;

import com.reandroid.apk.ApkModule;
import io.github.abdurazaaqmohammed.domain.apk.ArscHeapGuard;
import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.arsc.chunk.xml.ResXmlDocument;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * AXML decoder backed by ARSCLib (Apache 2.0, github.com/REAndroid/ARSCLib).
 *
 * <p>ARSCLib needs the Android framework resource table to spell attribute
 * names and enum values ({@code fill_parent}, {@code versionCode}, ...). The
 * table is read once per process from the device's
 * {@code /system/framework/framework-res.apk} and shared by both APK modules.
 * When that file is unreadable or the library cannot initialise, the caller
 * falls back to the in-repo decoder.
 */
final class ArscLibAxmlTextSource implements AxmlTextSource {

    private static final String FRAMEWORK_APK = "/system/framework/framework-res.apk";
    private static final Object FRAMEWORK_LOCK = new Object();

    private static boolean frameworkAttempted;
    private static TableBlock frameworkTable;

    private final ApkModule module;
    private boolean closed;

    ArscLibAxmlTextSource(File apk) throws IOException {
        ArscHeapGuard.ensureLoadable(apk);
        TableBlock table = framework();
        if (table == null) throw new IOException("Framework resources unavailable");
        ApkModule loaded = ApkModule.loadApkFile(apk);
        try {
            loaded.setLoadDefaultFramework(false);
            loaded.getTableBlock(false);
            loaded.addExternalFramework(table);
        } catch (Throwable error) {
            try {
                loaded.close();
            } catch (Throwable ignored) {
            }
            if (error instanceof IOException) throw (IOException) error;
            throw new IOException("ARSCLib could not open " + apk.getName(), error);
        }
        this.module = loaded;
    }

    /** Loads the framework table in the background so the first open is fast. */
    static void warmUp() {
        framework();
    }

    static boolean isFrameworkAvailable() {
        return framework() != null;
    }

    private static synchronized TableBlock framework() {
        if (frameworkAttempted) return frameworkTable;
        frameworkAttempted = true;
        File file = new File(FRAMEWORK_APK);
        if (!file.canRead()) {
            android.util.Log.d("AxmlDiffPerf", "framework-res.apk not readable");
            return null;
        }
        long started = android.os.SystemClock.elapsedRealtime();
        long maxHeap = Runtime.getRuntime().maxMemory();
        try (ZipFile zip = new ZipFile(file)) {
            ZipEntry entry = zip.getEntry("resources.arsc");
            if (entry == null) return null;
            // Full ARSCLib parsing still amplifies large framework tables;
            // fall back to the attr-only source when the heap budget is exceeded.
            long tableBytes = entry.getSize();
            if (!ArscHeapGuard.canLoadFullTable(tableBytes)) {
                android.util.Log.d("AxmlDiffPerf", "framework table too large for heap: "
                        + tableBytes + " bytes, maxHeap=" + maxHeap + "; use attr-only source");
                return null;
            }
            try (InputStream in = zip.getInputStream(entry)) {
                TableBlock table = new TableBlock();
                table.readBytes(in);
                frameworkTable = table;
            }
            android.util.Log.d("AxmlDiffPerf", "framework table loaded in "
                    + (android.os.SystemClock.elapsedRealtime() - started) + "ms pkgs="
                    + frameworkTable.size());
        } catch (Throwable ignored) {
            frameworkTable = null;
            android.util.Log.d("AxmlDiffPerf", "framework table failed in "
                    + (android.os.SystemClock.elapsedRealtime() - started) + "ms: " + ignored);
            android.util.Log.e("AxmlDiffPerf", "framework table load", ignored);
        }
        return frameworkTable;
    }

    @Override
    public synchronized String read(String entryName) throws Exception {
        if (closed) throw new IOException("AXML text source is closed");
        // Serialize decoding because both ApkModule instances share the static framework TableBlock.
        synchronized (FRAMEWORK_LOCK) {
            if (closed) throw new IOException("AXML text source is closed");
            ResXmlDocument document = module.loadResXmlDocument(entryName);
            if (document == null) throw new IOException("Entry not found: " + entryName);
            return document.serializeToXml();
        }
    }

    @Override
    public boolean isArscLib() {
        return true;
    }

    @Override
    public synchronized void close() throws IOException {
        if (closed) return;
        closed = true;
        module.close();
    }
}
