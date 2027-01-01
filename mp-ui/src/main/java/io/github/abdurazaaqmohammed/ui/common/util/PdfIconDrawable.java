package io.github.abdurazaaqmohammed.ui.common.util;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Flat-mode artwork for PDF files: a white page with a folded corner and a
 * crimson PDF banner, instead of the old glyph-on-a-red-tile rendering. The
 * square tile hid the "PDF" cutout once tinted, so rows showed a white square
 * on red with no readable format mark.
 */
final class PdfIconDrawable extends Drawable {

    private static final int PAPER = 0xFFFFFFFF;
    private static final int PAPER_EDGE = 0xFFD7DEE8;
    private static final int FOLD = 0xFFE3E9F1;
    private static final int BANNER_TOP = 0xFFEF5350;
    private static final int BANNER_BOTTOM = 0xFFC62828;
    private static final int INK = 0xFF90A4AE;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path page = new Path();
    private final Path fold = new Path();
    private final RectF banner = new RectF();
    private final float density;

    PdfIconDrawable(float density) {
        this.density = density;
        textPaint.setColor(Color.WHITE);
        textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        textPaint.setTextAlign(Paint.Align.CENTER);
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        Rect bounds = getBounds();
        if (bounds.isEmpty()) return;
        float size = Math.min(bounds.width(), bounds.height());
        float left = bounds.left + (bounds.width() - size) / 2f;
        float top = bounds.top + (bounds.height() - size) / 2f;

        canvas.save();
        canvas.translate(left, top);
        float s = size / 48f;

        // Page silhouette with a folded top-right corner.
        float foldSize = 10f * s;
        float radius = 4f * s;
        float padding = 6f * s;
        float pageRight = size - padding;
        float pageBottom = size - padding;
        page.reset();
        page.moveTo(padding + radius, padding);
        page.lineTo(pageRight - foldSize, padding);
        page.lineTo(pageRight, padding + foldSize);
        page.lineTo(pageRight, pageBottom - radius);
        page.quadTo(pageRight, pageBottom, pageRight - radius, pageBottom);
        page.lineTo(padding + radius, pageBottom);
        page.quadTo(padding, pageBottom, padding, pageBottom - radius);
        page.lineTo(padding, padding + radius);
        page.quadTo(padding, padding, padding + radius, padding);
        page.close();

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x33000000);
        canvas.save();
        canvas.translate(0f, 1.2f * s);
        canvas.drawPath(page, paint);
        canvas.restore();

        paint.setColor(PAPER);
        canvas.drawPath(page, paint);

        // Folded flap sits on top of the page edge.
        fold.reset();
        fold.moveTo(pageRight - foldSize, padding);
        fold.lineTo(pageRight - foldSize, padding + foldSize - 2f * s);
        fold.quadTo(pageRight - foldSize, padding + foldSize, pageRight - foldSize + 2f * s, padding + foldSize);
        fold.lineTo(pageRight, padding + foldSize);
        fold.close();
        paint.setColor(FOLD);
        canvas.drawPath(fold, paint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(0.9f * s);
        paint.setColor(PAPER_EDGE);
        canvas.drawPath(page, paint);
        paint.setStyle(Paint.Style.FILL);

        // Crimson format banner with white "PDF".
        banner.set(padding + 2.5f * s, size * 0.42f,
                pageRight - 2.5f * s, size * 0.62f);
        paint.setColor(BANNER_TOP);
        canvas.drawRoundRect(banner, 2.6f * s, 2.6f * s, paint);
        paint.setColor(BANNER_BOTTOM);
        canvas.drawRoundRect(new RectF(banner.left, banner.centerY(),
                banner.right, banner.bottom), 2.6f * s, 2.6f * s, paint);
        paint.setColor(BANNER_TOP);
        canvas.drawRoundRect(new RectF(banner.left, banner.top,
                banner.right, banner.centerY() + 0.6f * s), 2.6f * s, 2.6f * s, paint);

        textPaint.setTextSize(9.6f * s);
        Paint.FontMetrics metrics = textPaint.getFontMetrics();
        float baseline = banner.centerY() - (metrics.ascent + metrics.descent) / 2f;
        canvas.drawText("PDF", banner.centerX(), baseline, textPaint);

        // Two faint text rules under the banner.
        paint.setColor(INK);
        paint.setAlpha(0x66);
        canvas.drawRoundRect(new RectF(padding + 3f * s, size * 0.69f,
                pageRight - 3f * s, size * 0.72f), 1.2f * s, 1.2f * s, paint);
        canvas.drawRoundRect(new RectF(padding + 3f * s, size * 0.76f,
                pageRight - 10f * s, size * 0.79f), 1.2f * s, 1.2f * s, paint);
        paint.setAlpha(0xFF);
        canvas.restore();
    }

    @Override
    public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
        textPaint.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(@Nullable ColorFilter colorFilter) {
        paint.setColorFilter(colorFilter);
        textPaint.setColorFilter(colorFilter);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }

    @Override
    public int getIntrinsicWidth() {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 48f,
                android.content.res.Resources.getSystem().getDisplayMetrics()));
    }

    @Override
    public int getIntrinsicHeight() {
        return getIntrinsicWidth();
    }
}
