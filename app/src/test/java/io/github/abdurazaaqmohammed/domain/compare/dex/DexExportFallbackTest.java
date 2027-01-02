package io.github.abdurazaaqmohammed.domain.compare.dex;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import io.github.abdu.domain.compare.dex.DexExportFallback;
import io.github.abdu.domain.compare.dex.PendingSaveHandle;
import io.github.abdu.domain.compare.dex.PendingSaveExport;
import io.github.abdu.domain.compare.dex.PendingSaveExport;

public class DexExportFallbackTest {

    @Test
    public void pending_save_handle_delegation() {
        DexExportFallback port = new DexExportFallback();
        PendingSaveExport save = port.newPendingSave(new File("cache.bin"));
        assertTrue(save instanceof PendingSaveHandle);
        assertEquals("cache.bin", save.getCacheFile().getName());
        assertEquals(PendingSaveExport.Action.WAIT_FOR_CACHE,
                save.onTargetChosen(new File("out.bin")));
        port.deleteQuietly(null);
        port.deleteQuietly(new File("/tmp/opencode/testgap-missing.bin"));
        port.cleanupStaleExportCache(null);
    }

    @Test
    public void mtcr_ports_reject_without_engine() {
        DexExportFallback port = new DexExportFallback();
        IllegalStateException e1 = assertThrows(IllegalStateException.class,
                () -> port.openMtcr(null, false, null, null));
        assertEquals("MTCR IO needs the engine-backed export port", e1.getMessage());
        IllegalStateException e2 = assertThrows(IllegalStateException.class,
                () -> port.writeMtcr(null, null, null, null));
        assertEquals("MTCR IO needs the engine-backed export port", e2.getMessage());
    }
}