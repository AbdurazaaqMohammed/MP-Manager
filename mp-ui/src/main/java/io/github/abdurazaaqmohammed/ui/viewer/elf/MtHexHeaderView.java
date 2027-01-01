package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.content.Context;
import android.graphics.Typeface;
import android.view.View;

/** Fixed column header matching MT Manager: 0..F | 0123456789ABCDEF. */
final class MtHexHeaderView extends View {
    private final android.graphics.Paint paint =
            new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
    private final android.graphics.Paint divPaint = new android.graphics.Paint();
    private final int bgColor;
    private static final String[] HEX_DIGITS = {
            "0", "1", "2", "3", "4", "5", "6", "7",
            "8", "9", "A", "B", "C", "D", "E", "F"
    };

    MtHexHeaderView(Context ctx, int textColor, int bgColor, int divColor) {
        super(ctx);
        this.bgColor = bgColor;
        paint.setColor(textColor);
        paint.setTypeface(Typeface.MONOSPACE);
        divPaint.setColor(divColor);
        divPaint.setStrokeWidth(1f);
    }

    @Override
    protected void onDraw(android.graphics.Canvas c) {
        super.onDraw(c);
        c.drawColor(bgColor);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0) return;

        float addrW = w * 0.145f;
        float hexW = w * 0.575f;
        float asciiX = addrW + hexW;
        float cellW = hexW / 16f;
        float asciiCellW = (w - asciiX - 4f) / 16f;

        paint.setTextSize(Math.min(h * 0.62f, cellW * 0.78f));
        paint.setTextAlign(android.graphics.Paint.Align.CENTER);
        float baseY = h * 0.73f;

        for (int i = 0; i < 16; i++) {
            c.drawText(HEX_DIGITS[i], addrW + cellW * (i + 0.5f), baseY, paint);
            c.drawText(HEX_DIGITS[i], asciiX + 2f + asciiCellW * (i + 0.5f), baseY, paint);
        }
        c.drawLine(addrW, 0, addrW, h, divPaint);
        c.drawLine(asciiX, 0, asciiX, h, divPaint);
    }
}
