package io.github.abdurazaaqmohammed.ui.reader.pdf;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

import java.util.Collections;
import java.util.List;

/**
 * Draws MuPDF search-match rectangles over a rendered PDF page.
 * Rectangles are stored in bitmap pixels and mapped through the page
 * image's own matrix, so they track zoom and pan exactly.
 */
public final class PdfHighlightOverlay extends View {
    private final PdfZoomImageView image;
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private List<float[]> bitmapRects = Collections.emptyList();

    public PdfHighlightOverlay(Context context, PdfZoomImageView image) {
        super(context);
        this.image = image;
        fillPaint.setColor(0x66FFC107);
        fillPaint.setStyle(Paint.Style.FILL);
        strokePaint.setColor(0xCCFF8F00);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(2f);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        setClickable(false);
        setFocusable(false);
    }

    public void setBitmapRects(List<float[]> rects) {
        bitmapRects = rects == null ? Collections.emptyList() : rects;
        invalidate();
    }

    public List<float[]> getBitmapRects() {
        return bitmapRects;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (bitmapRects.isEmpty() || image.getDrawable() == null) return;
        android.graphics.Matrix matrix = image.getImageMatrix();
        float[] points = new float[8];
        for (float[] rect : bitmapRects) {
            points[0] = rect[0];
            points[1] = rect[1];
            points[2] = rect[2];
            points[3] = rect[1];
            points[4] = rect[2];
            points[5] = rect[3];
            points[6] = rect[0];
            points[7] = rect[3];
            matrix.mapPoints(points);
            path.reset();
            path.moveTo(points[0], points[1]);
            path.lineTo(points[2], points[3]);
            path.lineTo(points[4], points[5]);
            path.lineTo(points[6], points[7]);
            path.close();
            canvas.drawPath(path, fillPaint);
            canvas.drawPath(path, strokePaint);
        }
    }
}
