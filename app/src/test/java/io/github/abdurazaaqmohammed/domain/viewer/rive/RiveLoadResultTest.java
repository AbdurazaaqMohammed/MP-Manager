package io.github.abdurazaaqmohammed.domain.viewer.rive;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;
import io.github.abdu.domain.viewer.rive.RiveArtboardInfo;
import io.github.abdu.domain.viewer.rive.RiveLoadResult;

public class RiveLoadResultTest {

    @Test
    public void null_defaults() {
        RiveLoadResult bare = new RiveLoadResult(null, null, null, null);
        assertEquals(RiveLoadResult.Status.FAILED, bare.status);
        assertEquals("", bare.message);
        assertNull(bare.bytes);
        assertTrue(bare.artboards.isEmpty());
        try {
            bare.artboards.add(new RiveArtboardInfo("a", null, null));
            fail("artboards must be unmodifiable");
        } catch (UnsupportedOperationException expected) {
            // target contract
        }
    }

    @Test
    public void ok_ofError_factories_and_defense() {
        List<RiveArtboardInfo> boards = new ArrayList<>();
        boards.add(new RiveArtboardInfo("root", null, null));
        byte[] bytes = {1, 2, 3};
        RiveLoadResult ok = RiveLoadResult.ok(bytes, boards);
        assertEquals(RiveLoadResult.Status.OK, ok.status);
        assertEquals("", ok.message);
        assertEquals(bytes, ok.bytes);
        assertEquals(1, ok.artboards.size());
        boards.clear();
        assertEquals(1, ok.artboards.size());
        RiveLoadResult err = RiveLoadResult.ofError(RiveLoadResult.Status.RUNTIME_NOT_DOWNLOADED, "no runtime");
        assertEquals(RiveLoadResult.Status.RUNTIME_NOT_DOWNLOADED, err.status);
        assertEquals("no runtime", err.message);
        assertNull(err.bytes);
        assertTrue(err.artboards.isEmpty());
    }
}