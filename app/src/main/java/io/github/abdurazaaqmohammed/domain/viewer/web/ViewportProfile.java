package io.github.abdurazaaqmohammed.domain.viewer.web;

/** Immutable viewport preset descriptor for the responsive inspector. */
public final class ViewportProfile {
    public final String id;
    public final String label;
    public final int widthPx;
    public final int heightPx;
    public final float dpr;
    public final boolean isCustom;

    public ViewportProfile(String id, String label, int widthPx, int heightPx, float dpr, boolean isCustom) {
        this.id = id;
        this.label = label;
        this.widthPx = widthPx;
        this.heightPx = heightPx;
        this.dpr = dpr;
        this.isCustom = isCustom;
    }
}
