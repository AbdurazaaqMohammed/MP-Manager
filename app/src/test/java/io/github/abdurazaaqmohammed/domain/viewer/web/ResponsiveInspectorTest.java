package io.github.abdurazaaqmohammed.domain.viewer.web;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import io.github.abdu.domain.viewer.web.ResponsiveInspector;

public class ResponsiveInspectorTest {

    @Test
    public void presets_select_and_custom_clamps() {
        ResponsiveInspector inspector = new ResponsiveInspector();
        assertEquals(375, inspector.getWidthPx());
        assertEquals("mobile_m", inspector.getProfileId());
        inspector.selectPreset(ResponsiveInspector.PRESETS.get(0));
        assertEquals("mobile_s", inspector.getProfileId());
        assertEquals(320, inspector.getWidthPx());
        assertEquals(568, inspector.getHeightPx());
        assertEquals(false, inspector.isLandscape());
        inspector.setCustomDimensions(5000, 100);
        assertEquals(2560, inspector.getWidthPx());
        assertEquals(240, inspector.getHeightPx());
        assertEquals(true, inspector.isLandscape());
        inspector.setCustomDimensions(-5, -1);
        assertEquals(200, inspector.getWidthPx());
        assertEquals(240, inspector.getHeightPx());
    }

    @Test
    public void toggle_dpr_zoom_and_fit_zoom() {
        ResponsiveInspector inspector = new ResponsiveInspector();
        assertEquals(200, inspector.computeFitZoom(4000, 4000, 2f));
        assertEquals(92, inspector.computeFitZoom(750, 1334, 2f));
        assertEquals(100, inspector.computeFitZoom(0, 100, 2f));
        inspector.toggleOrientation();
        assertEquals(667, inspector.getWidthPx());
        assertEquals(375, inspector.getHeightPx());
        assertEquals(true, inspector.isLandscape());
        inspector.setDpr(9f);
        assertEquals(4f, inspector.getDpr(), 0f);
        inspector.setDpr(0.5f);
        assertEquals(1f, inspector.getDpr(), 0f);
        inspector.setZoomPercent(500);
        assertEquals(200, inspector.getZoomPercent());
        inspector.setZoomPercent(10);
        assertEquals(25, inspector.getZoomPercent());
    }
}