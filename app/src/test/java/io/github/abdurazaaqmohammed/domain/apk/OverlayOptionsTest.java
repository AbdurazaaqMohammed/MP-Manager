package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.List;
import io.github.abdu.domain.apk.OverlayOptions;

/** Bake test SE.md card 1 test case 1. Mirrors OverlaySmaliAuditTest.java:318,340. */
public class OverlayOptionsTest {
    @Test
    public void copyWidget_deepCopiesAnimColors() {
        OverlayOptions.AdvWidget w = new OverlayOptions.AdvWidget();
        w.kind = "text";
        w.btnAnimColors = List.of(0xFF0000FF, 0xFFFF0000);
        OverlayOptions.AdvWidget c = OverlayOptions.copyWidget(w);
        assertNotSame(c, w);
        assertEquals(w.kind, c.kind);
        assertEquals(w.btnAnimColors, c.btnAnimColors);
        assertNotSame(w.btnAnimColors, c.btnAnimColors);
        assertNull(OverlayOptions.copyWidget(null));
    }
}