package io.github.abdurazaaqmohammed.data.viewer.web;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.viewer.web.ViewportProfile;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebPreviewViewportPort;
import io.github.abdurazaaqmohammed.feature.webpreview.tools.ResponsiveInspector;

/** Viewport state adapter delegating to the existing ResponsiveInspector state machine. */
public final class WebPreviewViewportPortImpl implements WebPreviewViewportPort {

    private final ResponsiveInspector inspector = new ResponsiveInspector();

    public WebPreviewViewportPortImpl() {}

    @Override
    public List<ViewportProfile> getPresets() {
        List<ViewportProfile> out = new ArrayList<>();
        for (io.github.abdurazaaqmohammed.feature.webpreview.model.ViewportProfile p : ResponsiveInspector.PRESETS) {
            out.add(WebPreviewDataMapper.toDomainViewportProfile(p));
        }
        return out;
    }

    @Override
    public void selectPreset(ViewportProfile profile) {
        inspector.selectPreset(WebPreviewDataMapper.toFeatureViewportProfile(profile));
    }

    @Override
    public void setCustomDimensions(int width, int height) {
        inspector.setCustomDimensions(width, height);
    }

    @Override
    public void toggleOrientation() {
        inspector.toggleOrientation();
    }

    @Override
    public void setDpr(float dpr) {
        inspector.setDpr(dpr);
    }

    @Override
    public void setZoomPercent(int zoomPercent) {
        inspector.setZoomPercent(zoomPercent);
    }

    @Override
    public int computeFitZoom(int availableWidthPx, int availableHeightPx, float density) {
        return inspector.computeFitZoom(availableWidthPx, availableHeightPx, density);
    }

    @Override
    public String getProfileId() {
        return inspector.getProfileId();
    }

    @Override
    public int getWidthPx() {
        return inspector.getWidthPx();
    }

    @Override
    public int getHeightPx() {
        return inspector.getHeightPx();
    }

    @Override
    public float getDpr() {
        return inspector.getDpr();
    }

    @Override
    public int getZoomPercent() {
        return inspector.getZoomPercent();
    }

    @Override
    public boolean isLandscape() {
        return inspector.isLandscape();
    }
}
