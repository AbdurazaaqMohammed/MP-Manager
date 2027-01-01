package io.github.abdurazaaqmohammed.domain.reader.pack;

/**
 * One word hit by point: its text and page-point rectangle {x0, y0, x1, y1}.
 */
public final class WordHitInfo {
    public final String text;
    public final float[] rect;

    public WordHitInfo(String text, float[] rect) {
        this.text = text;
        this.rect = rect;
    }
}
