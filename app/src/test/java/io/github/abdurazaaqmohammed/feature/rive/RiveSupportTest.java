package io.github.abdurazaaqmohammed.feature.rive;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import io.github.abdu.feature.rive.RiveSupport;

public class RiveSupportTest {

    @Test
    public void headerMatchesExactMagic() {
        assertTrue(RiveSupport.hasRiveHeader(new byte[]{'R', 'I', 'V', 'E'}, 4));
        assertTrue(RiveSupport.hasRiveHeader(new byte[]{'R', 'I', 'V', 'E', 0, 7}, 6));
        assertFalse(RiveSupport.hasRiveHeader(new byte[]{'r', 'i', 'v', 'e'}, 4));
        assertFalse(RiveSupport.hasRiveHeader(new byte[]{'R', 'I', 'V'}, 3));
        assertFalse(RiveSupport.hasRiveHeader(new byte[]{'R', 'I', 'V', 'F'}, 4));
        assertFalse(RiveSupport.hasRiveHeader(new byte[]{'R', 'I', 'V', 'E'}, 2));
        assertFalse(RiveSupport.hasRiveHeader(null, 4));
    }

    @Test
    public void summaryCountsSingularAndPlural() {
        assertEquals("1 artboard", RiveSupport.summary(1, 0, 0));
        assertEquals("2 artboards · 1 animation",
                RiveSupport.summary(2, 1, 0));
        assertEquals("1 artboard · 1 state machine · 2 animations",
                RiveSupport.summary(1, 2, 1));
        assertEquals("3 artboards · 2 state machines · 1 animation",
                RiveSupport.summary(3, 1, 2));
    }
}
