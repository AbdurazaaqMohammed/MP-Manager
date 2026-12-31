package io.github.abdurazaaqmohammed.feature.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import io.github.abdurazaaqmohammed.domain.apk.extract.FrameworkFiles;
import android.content.Context;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;

import java.io.File;

import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;

/**
 * Device probe for the download-on-demand framework APKs (emulator).
 * Network-dependent: downloads the pinned {@code framework-apks.zip} from
 * GitHub releases on first run in a fresh install, exactly like the
 * {@code RiveRuntimeLibsDeviceTest} AAR download.
 */
public class FrameworkExtractorDeviceTest {

    @Test
    public void downloadFrameworksExtractsAndroid31AndSecondEnsureHitsCache() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();

        File frameworksDir = UiPrefs.frameworkDir(context);
        File android31 = new File(frameworksDir, "android_31.apk");
        // Start from a clean slate for this API so the download path is
        // exercised even on a reused emulator install.
        if (android31.exists() && !android31.delete()) {
            throw new AssertionError("could not remove pre-existing " + android31);
        }
        assertFalse("android_31 must start uncached", FrameworkExtractor.isFrameworkAvailable(context, 31));

        FrameworkExtractor.downloadFrameworks(context, null);

        assertTrue("android_31.apk must be extracted after downloadFrameworks",
                FrameworkExtractor.isFrameworkAvailable(context, 31));
        assertTrue("downloaded android_31.apk must exist", android31.isFile());
        assertEquals("extracted android_31.apk must match its pinned SHA-256",
                FrameworkFiles.sha256ForApi(31), FrameworkExtractor.sha256(android31));

        File ensured = FrameworkExtractor.ensureFrameworkExtracted(context, 31);
        assertEquals(android31.getAbsolutePath(), ensured.getAbsolutePath());

        // Second ensure: cached file, hash-verified, no network.
        long start = System.nanoTime();
        File second = FrameworkExtractor.ensureFrameworkExtracted(context, 31);
        long elapsedMs = (System.nanoTime() - start) / 1_000_000L;
        assertEquals(ensured.getAbsolutePath(), second.getAbsolutePath());
        assertTrue("second ensureFrameworkExtracted must hit the cache, took "
                + elapsedMs + "ms", elapsedMs < 5000L);
    }
}
