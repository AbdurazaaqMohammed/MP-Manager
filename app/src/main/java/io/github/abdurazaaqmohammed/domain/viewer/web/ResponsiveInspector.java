package io.github.abdurazaaqmohammed.feature.webpreview.tools;

import java.util.Arrays;
import java.util.List;

import io.github.abdurazaaqmohammed.feature.webpreview.model.ViewportProfile;

/**
 * Manages Responsive Inspector viewport dimensions, presets, orientation,
 * zoom percentage, and simulated device pixel ratio (DPR).
 */
public final class ResponsiveInspector {

    public static final List<ViewportProfile> PRESETS = Arrays.asList(
            new ViewportProfile("mobile_s", "Mobile S", 320, 568, 2.0f, false),
            new ViewportProfile("mobile_m", "Mobile M", 375, 667, 2.0f, false),
            new ViewportProfile("mobile_l", "Mobile L", 412, 915, 3.0f, false),
            new ViewportProfile("tablet", "Tablet", 768, 1024, 2.0f, false),
            new ViewportProfile("desktop", "Desktop", 1280, 720, 1.0f, false)
    );

    private String profileId = "mobile_m";
    private int widthPx = 375;
    private int heightPx = 667;
    private float dpr = 2.0f;
    private int zoomPercent = 100;
    private boolean landscape = false;

    public void selectPreset(ViewportProfile profile) {
        if (profile == null) return;
        this.profileId = profile.id;
        this.widthPx = profile.widthPx;
        this.heightPx = profile.heightPx;
        this.dpr = profile.dpr;
        this.landscape = widthPx > heightPx;
    }

    public void setCustomDimensions(int width, int height) {
        this.profileId = "custom";
        this.widthPx = clamp(width, 200, 2560);
        this.heightPx = clamp(height, 240, 2560);
        this.landscape = this.widthPx > this.heightPx;
    }

    public void toggleOrientation() {
        int tmp = widthPx;
        widthPx = heightPx;
        heightPx = tmp;
        landscape = widthPx > heightPx;
    }

    public void setDpr(float dpr) {
        this.dpr = Math.max(1.0f, Math.min(4.0f, dpr));
    }

    public void setZoomPercent(int zoomPercent) {
        this.zoomPercent = clamp(zoomPercent, 25, 200);
    }

    public int computeFitZoom(int availableWidthPx, int availableHeightPx, float density) {
        if (availableWidthPx <= 0 || availableHeightPx <= 0 || density <= 0f) return 100;
        float targetW = widthPx * density;
        float targetH = heightPx * density;
        float scale = Math.min((availableWidthPx * 0.92f) / targetW, (availableHeightPx * 0.92f) / targetH);
        int pct = Math.round(scale * 100f);
        return clamp(pct, 25, 200);
    }

    public String getProfileId() { return profileId; }
    public int getWidthPx() { return widthPx; }
    public int getHeightPx() { return heightPx; }
    public float getDpr() { return dpr; }
    public int getZoomPercent() { return zoomPercent; }
    public boolean isLandscape() { return landscape; }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
