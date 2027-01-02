package io.github.abdurazaaqmohammed.domain.viewer.image;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;
import io.github.abdu.domain.viewer.image.SvgVectorInfo;

public class SvgVectorInfoTest {

    @Test
    public void null_defaults_and_has_paths() {
        SvgVectorInfo bare = new SvgVectorInfo("<vector/>", 24f, 24f, 0, null);
        assertTrue(bare.warnings().isEmpty());
        assertFalse(bare.hasPaths());
        assertEquals("<vector/>", bare.vectorXml());
        assertEquals(24f, bare.widthDp(), 0.0f);
        assertEquals(24f, bare.heightDp(), 0.0f);
        assertEquals(0, bare.pathCount());
    }

    @Test
    public void has_paths_true_and_defense() {
        List<String> warnings = new ArrayList<>();
        warnings.add("clip unsupported");
        SvgVectorInfo s = new SvgVectorInfo("<vector><path/></vector>", 48f, 64f, 2, warnings);
        warnings.add("leak");
        assertEquals(1, s.warnings().size());
        assertEquals("clip unsupported", s.warnings().get(0));
        try {
            s.warnings().add("x");
            fail("warnings must be unmodifiable");
        } catch (UnsupportedOperationException expected) {
            // target contract
        }
        assertTrue(s.hasPaths());
        assertEquals(2, s.pathCount());
        assertEquals(48f, s.widthDp(), 0.0f);
        assertEquals(64f, s.heightDp(), 0.0f);
    }
}
