package io.github.abdurazaaqmohammed.domain.viewer.web;

import java.util.List;

/**
 * Stateful viewport preset, orientation, DPR, and zoom rules for the responsive
 * inspector screen. Each screen session obtains its own port instance.
 */
public interface WebPreviewViewportPort {

    List<ViewportProfile> getPresets();

    void selectPreset(ViewportProfile profile);

    void setCustomDimensions(int width, int height);

    void toggleOrientation();

    void setDpr(float dpr);

    void setZoomPercent(int zoomPercent);

    int computeFitZoom(int availableWidthPx, int availableHeightPx, float density);

    String getProfileId();

    int getWidthPx();

    int getHeightPx();

    float getDpr();

    int getZoomPercent();

    boolean isLandscape();
}
