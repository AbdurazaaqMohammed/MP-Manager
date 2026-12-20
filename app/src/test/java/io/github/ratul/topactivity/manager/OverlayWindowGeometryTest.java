package io.github.ratul.topactivity.manager;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class OverlayWindowGeometryTest {

    @Test
    public void clampKeepsWholePanelInsideScreen() {
        OverlayWindowGeometry.Position topLeft = OverlayWindowGeometry.clamp(
                -30, -50, 120, 200, 300, 600);
        assertEquals(0, topLeft.x);
        assertEquals(0, topLeft.y);

        OverlayWindowGeometry.Position bottomRight = OverlayWindowGeometry.clamp(
                500, 700, 120, 200, 300, 600);
        assertEquals(180, bottomRight.x);
        assertEquals(400, bottomRight.y);

        OverlayWindowGeometry.Position inside = OverlayWindowGeometry.clamp(
                40, 60, 120, 200, 300, 600);
        assertEquals(40, inside.x);
        assertEquals(60, inside.y);
    }

    @Test
    public void oversizedOrZeroSizePanelClampsToOrigin() {
        OverlayWindowGeometry.Position oversized = OverlayWindowGeometry.clamp(
                20, 30, 400, 700, 300, 600);
        assertEquals(0, oversized.x);
        assertEquals(0, oversized.y);

        OverlayWindowGeometry.Position zero = OverlayWindowGeometry.clamp(
                999, 999, 0, 0, 300, 600);
        assertEquals(300, zero.x);
        assertEquals(600, zero.y);

        OverlayWindowGeometry.Position emptyScreen = OverlayWindowGeometry.clamp(
                20, 30, 120, 200, 0, 0);
        assertEquals(0, emptyScreen.x);
        assertEquals(0, emptyScreen.y);
    }

    @Test
    public void centeredAndDragMatchClampedCoordinates() {
        OverlayWindowGeometry.Position centered = OverlayWindowGeometry.centered(
                100, 200, 300, 600);
        assertEquals(100, centered.x);
        assertEquals(200, centered.y);

        OverlayWindowGeometry.Position dragged = OverlayWindowGeometry.drag(
                100, 200, 500, -400, 100, 200, 300, 600);
        assertEquals(200, dragged.x);
        assertEquals(0, dragged.y);

        OverlayWindowGeometry.Position odd = OverlayWindowGeometry.centered(
                101, 201, 300, 600);
        assertEquals(99, odd.x);
        assertEquals(199, odd.y);

        assertEquals(5, OverlayWindowGeometry.clampValue(5, 0, 10));
        assertEquals(10, OverlayWindowGeometry.clampValue(15, 0, 10));
        assertEquals(0, OverlayWindowGeometry.clampValue(-5, 0, 10));
    }
}
