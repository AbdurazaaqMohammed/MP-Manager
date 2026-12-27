package io.github.abdurazaaqmohammed.domain.reader.settings;

/** Resolved reader palette colors; field names match the legacy Palette DTO. */
public final class PaletteColors {
    public final int background;
    public final int foreground;
    public final int muted;
    public final int link;
    public final int selection;

    public PaletteColors(int background, int foreground, int muted, int link, int selection) {
        this.background = background;
        this.foreground = foreground;
        this.muted = muted;
        this.link = link;
        this.selection = selection;
    }
}
