package io.github.abdu.feature.rive;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;

/**
 * Device probe for the download-on-demand Rive runtime (emulator x86_64).
 * Network-dependent: downloads the pinned rive-android AAR from Maven
 * Central on first run in a fresh install, exactly like
 * {@code DatabaseRuntimeLibs} device tests download their AARs.
 */
public class RiveRuntimeLibsDeviceTest {

    @Test
    public void ensureLoadedDownloadsAndSecondCallIsNoOp() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();

        RiveRuntimeLibs.LoadResult result =
                RiveRuntimeLibs.ensureLoaded(context, true, null);
        assertNotNull(result);
        assertTrue("Rive runtime must report loaded after ensureLoaded(true)",
                RiveRuntimeLibs.isLoaded());
        assertTrue("downloaded library must be installed after ensureLoaded(true)",
                RiveRuntimeLibs.isInstalled(context)
                        || result == RiveRuntimeLibs.LoadResult.LOADED_BUNDLED);

        // Second call: loaded fast path, no network and no re-load.
        long start = System.nanoTime();
        RiveRuntimeLibs.LoadResult second =
                RiveRuntimeLibs.ensureLoaded(context, true, null);
        long elapsedMs = (System.nanoTime() - start) / 1_000_000L;
        assertEquals(result, second);
        assertTrue("second ensureLoaded must be a no-network no-op, took "
                + elapsedMs + "ms", elapsedMs < 5000L);
    }
}
