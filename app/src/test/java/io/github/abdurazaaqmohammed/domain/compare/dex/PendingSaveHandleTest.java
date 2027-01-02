package io.github.abdurazaaqmohammed.domain.compare.dex;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import io.github.abdu.domain.compare.dex.PendingSaveHandle;
import io.github.abdu.domain.compare.dex.PendingSaveExport;

public class PendingSaveHandleTest {

    @Test
    public void target_first_then_generation_moves() {
        PendingSaveHandle h = new PendingSaveHandle(new File("cache.bin"));
        assertEquals(PendingSaveExport.Action.WAIT_FOR_CACHE,
                h.onTargetChosen(new File("out.bin")));
        assertTrue(h.attachWaitingDismiss(() -> { }));
        assertEquals(PendingSaveExport.Action.MOVE_TO_TARGET, h.onCacheGenerated(null));
        assertEquals(PendingSaveExport.Action.NONE, h.onCacheGenerated(null));
        assertFalse(h.attachWaitingDismiss(() -> { }));
        assertEquals("out.bin", h.getChosenTarget().getName());
        assertNull(h.getError());
    }

    @Test
    public void error_and_cancel_paths() {
        PendingSaveHandle err = new PendingSaveHandle(new File("c2.bin"));
        assertEquals(PendingSaveExport.Action.NONE,
                err.onCacheGenerated(new Exception("x")));
        assertEquals(PendingSaveExport.Action.SHOW_ERROR,
                err.onTargetChosen(new File("t.bin")));
        assertTrue(err.getError() instanceof Exception);
        PendingSaveHandle cancel = new PendingSaveHandle(new File("c3.bin"));
        assertEquals(PendingSaveExport.Action.NONE, cancel.onUserCancelled());
        assertEquals(PendingSaveExport.Action.CLEANUP_CACHE, cancel.onCacheGenerated(null));
        assertTrue(cancel.isCancelled());
        PendingSaveHandle waiting = new PendingSaveHandle(new File("c4.bin"));
        assertEquals(PendingSaveExport.Action.NONE, waiting.onWaitingCancelled());
        assertEquals(PendingSaveExport.Action.CLEANUP_CACHE, waiting.onCacheGenerated(null));
    }
}