package io.github.abdurazaaqmohammed.domain.reader.library;

/** Immutable quote/highlight value with optional anchor context and page rect. */
public final class Quote {
    public final int unit;
    public final String text;
    public final String note;
    public final int colorIndex;
    public final long createdAt;
    /** Chapter text before the quote (anchor context; may be empty). */
    public final String prefix;
    /** Chapter text after the quote (anchor context; may be empty). */
    public final String suffix;
    /** Page-point rect {x0,y0,x1,y1} for PDF selections; NaN when absent. */
    public final float rectX0;
    public final float rectY0;
    public final float rectX1;
    public final float rectY1;

    public Quote(int unit, String text, String note, int colorIndex, long createdAt) {
        this(unit, text, note, colorIndex, createdAt, "", "", null);
    }

    public Quote(int unit, String text, String note, int colorIndex, long createdAt,
                 String prefix, String suffix) {
        this(unit, text, note, colorIndex, createdAt, prefix, suffix, null);
    }

    public Quote(int unit, String text, String note, int colorIndex, long createdAt,
                 String prefix, String suffix, float[] rect) {
        this.unit = unit;
        this.text = text == null ? "" : text;
        this.note = note == null ? "" : note;
        this.colorIndex = colorIndex;
        this.createdAt = createdAt;
        this.prefix = prefix == null ? "" : prefix;
        this.suffix = suffix == null ? "" : suffix;
        if (rect != null && rect.length == 4) {
            rectX0 = rect[0];
            rectY0 = rect[1];
            rectX1 = rect[2];
            rectY1 = rect[3];
        } else {
            rectX0 = rectY0 = rectX1 = rectY1 = Float.NaN;
        }
    }

    public boolean hasRect() {
        return !Float.isNaN(rectX0);
    }

    public float[] rect() {
        return hasRect() ? new float[]{rectX0, rectY0, rectX1, rectY1} : null;
    }
}
