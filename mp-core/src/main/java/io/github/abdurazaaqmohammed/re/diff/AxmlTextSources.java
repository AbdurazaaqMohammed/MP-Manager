package io.github.abdurazaaqmohammed.re.diff;

import java.io.File;
import java.io.IOException;

/**
 * Creates the best available AXML text source for an APK. ARSCLib is preferred
 * because it resolves framework attribute names and enum values; the in-repo
 * decoder remains as a fallback for devices where framework resources cannot
 * be read.
 */
public final class AxmlTextSources {

    private AxmlTextSources() {
    }

    public static AxmlTextSource open(File apk) throws IOException {
        long started = android.os.SystemClock.elapsedRealtime();
        if (ArscLibAxmlTextSource.isFrameworkAvailable()) {
            try {
                AxmlTextSource source = new ArscLibAxmlTextSource(apk);
                android.util.Log.d("AxmlDiffPerf", "ARSCLib source " + apk.getName()
                        + " in " + (android.os.SystemClock.elapsedRealtime() - started) + "ms");
                return source;
            } catch (Throwable ignored) {
                // Fall through to the in-repo pipeline.
            }
        }
        // Enrich the in-repo decoder with framework attribute names and enum
        // values. The reader only loads attr chunks and string pools, so it
        // stays safe on devices whose framework table cannot fit in the heap.
        FrameworkAttrTable.installFromDevice();
        AxmlTextSource source = new LegacyAxmlTextSource(apk);
        android.util.Log.d("AxmlDiffPerf", "legacy source " + apk.getName()
                + " in " + (android.os.SystemClock.elapsedRealtime() - started) + "ms");
        return source;
    }

    /** Preloads the shared framework table; call from a background thread. */
    public static void warmUp() {
        ArscLibAxmlTextSource.warmUp();
    }
}
