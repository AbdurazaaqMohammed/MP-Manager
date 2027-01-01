package io.github.abdurazaaqmohammed.domain.viewer.image;

/**
 * Immutable metadata for a rendered drawable XML. Field meanings and source
 * labels match the existing drawable renderer result ("APK resources" or
 * "XML renderer" in {@link #source}).
 */
public final class DrawableInfo {
    public final String xml;
    public final String rootTag;
    public final String source;
    public final String resourceRef;
    public final String note;
    public final int intrinsicWidth;
    public final int intrinsicHeight;

    public DrawableInfo(String xml, String rootTag, String source, String resourceRef,
                        String note, int intrinsicWidth, int intrinsicHeight) {
        this.xml = xml;
        this.rootTag = rootTag;
        this.source = source;
        this.resourceRef = resourceRef;
        this.note = note;
        this.intrinsicWidth = intrinsicWidth;
        this.intrinsicHeight = intrinsicHeight;
    }
}
