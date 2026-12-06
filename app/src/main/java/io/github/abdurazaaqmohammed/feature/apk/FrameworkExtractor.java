package io.github.abdurazaaqmohammed.feature.apk;

import android.content.Context;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;
import io.github.abdurazaaqmohammed.util.io.FileUtils;

/**
 * Atomically extracts bundled Android framework APKs on startup and on demand before decompiling (#26).
 */
public final class FrameworkExtractor {

    public static final int MIN_API = 23;
    public static final int MAX_API = 36;

    private static final int[] RESOURCE_IDS = {
            R.raw.android_23, R.raw.android_24, R.raw.android_25,
            R.raw.android_26, R.raw.android_27, R.raw.android_28,
            R.raw.android_29, R.raw.android_30, R.raw.android_31,
            R.raw.android_32, R.raw.android_33, R.raw.android_34,
            R.raw.android_35, R.raw.android_36
    };

    private FrameworkExtractor() {
    }

    /** Ensures {@code android_<apiLevel>.apk} exists inside {@link UiPrefs#frameworkDir(Context)}. */
    public static synchronized File ensureFrameworkExtracted(Context context, int apiLevel) throws IOException {
        File frameworks = UiPrefs.frameworkDir(context);
        if (!frameworks.exists() && !frameworks.mkdirs() && !frameworks.isDirectory()) {
            throw new IOException("Cannot create frameworks directory: " + frameworks);
        }
        File out = new File(frameworks, "android_" + apiLevel + ".apk");
        if (out.isFile() && out.length() > 0) {
            return out;
        }
        int clamped = Math.max(MIN_API, Math.min(MAX_API, apiLevel));
        int rawResId = RESOURCE_IDS[clamped - MIN_API];
        File tmp = new File(frameworks, out.getName() + ".tmp");
        try (InputStream in = context.getResources().openRawResource(rawResId)) {
            FileUtils.copyFile(in, tmp);
            if (!tmp.renameTo(out)) {
                FileUtils.copyFile(tmp, out);
            }
            return out;
        } finally {
            if (tmp.exists()) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
        }
    }

    /** Best-effort background extraction of all bundled frameworks on app startup. */
    public static void extractAllMissing(Context context) {
        for (int api = MIN_API; api <= MAX_API; api++) {
            try {
                ensureFrameworkExtracted(context, api);
            } catch (Exception ignored) {
            }
        }
    }
}
