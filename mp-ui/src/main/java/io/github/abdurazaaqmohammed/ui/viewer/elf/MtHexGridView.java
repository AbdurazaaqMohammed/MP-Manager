package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

import java.util.Arrays;
import java.util.Locale;

/** 16-byte-per-row Hex + ASCII Canvas grid matching MT Manager. */
final class MtHexGridView extends View {

    interface OnHexOffsetSelected {
        void onSelected(long fileOffset);
    }

    private final byte[] data;
    private final int length;
    private final long baseOff;
    private final long fnStart;
    private final long fnEnd;
    private final int rows;
    private final float density;
    private final float rowH;
    private final int onSurface;
    private final int onSurfaceVariant;
    private final int divColor;
    private final int gutterColor;
    private final int dimColor;
    private final int selBgColor;
    private final int selTextColor;
    private final int searchBgColor;
    private final int currentSearchBgColor;
    private long selectedOff;
    private OnHexOffsetSelected listener;

    private long[] searchStarts = new long[0];
    private int searchPatternLen;
    private long currentSearchStart = -1L;
    private boolean[] matchMask = new boolean[0];
    private boolean[] currentMask = new boolean[0];

    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint addrPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint();
    private final Paint divPaint = new Paint();
    private static final char[] HEX = "0123456789ABCDEF".toCharArray();

    MtHexGridView(Context ctx, byte[] data, int length, long baseOff, long fnStart, long fnEnd,
                  int onSurface, int onSurfaceVariant, int divColor,
                  int gutterColor, int dimColor, int selBgColor, int selTextColor,
                  int searchBgColor, int currentSearchBgColor) {
        super(ctx);
        this.data = data;
        this.length = Math.min(Math.max(0, length), data == null ? 0 : data.length);
        this.baseOff = baseOff;
        this.fnStart = fnStart;
        this.fnEnd = fnEnd;
        this.rows = (this.length + 15) / 16;
        this.density = getResources().getDisplayMetrics().density;
        this.rowH = 19f * density;
        this.onSurface = onSurface;
        this.onSurfaceVariant = onSurfaceVariant;
        this.divColor = divColor;
        this.gutterColor = gutterColor;
        this.dimColor = dimColor;
        this.selBgColor = selBgColor;
        this.selTextColor = selTextColor;
        this.searchBgColor = searchBgColor;
        this.currentSearchBgColor = currentSearchBgColor;
        this.selectedOff = fnStart;

        textPaint.setTypeface(Typeface.MONOSPACE);
        addrPaint.setTypeface(Typeface.MONOSPACE);
        addrPaint.setColor(onSurfaceVariant);
        divPaint.setColor(divColor);
        divPaint.setStrokeWidth(1f);
    }

    void setOnOffsetSelected(OnHexOffsetSelected l) {
        this.listener = l;
    }

    /** Sets highlighted match ranges as absolute file offsets. */
    void setSearchHighlights(long[] starts, int patternLength, long currentStart) {
        this.searchStarts = starts == null ? new long[0] : starts;
        this.searchPatternLen = Math.max(0, patternLength);
        this.currentSearchStart = currentStart;
        this.matchMask = new boolean[length];
        this.currentMask = new boolean[length];
        if (searchPatternLen > 0) {
            boolean[] match = new boolean[length];
            boolean[] current = new boolean[length];
            for (long start : searchStarts) {
                if (start < baseOff) continue;
                long rel = start - baseOff;
                if (rel >= length) continue;
                long end = rel + searchPatternLen;
                int from = (int) rel;
                int to = (int) Math.min((long) length, end);
                if (to <= from) continue;
                Arrays.fill(match, from, to, true);
                if (start == currentStart) Arrays.fill(current, from, to, true);
            }
            matchMask = match;
            currentMask = current;
        }
        invalidate();
    }

    /** Returns the vertical pixel offset of the row containing a file offset. */
    int getRowTopForOffset(long fileOffset) {
        long rel = fileOffset - baseOff;
        if (rel <= 0 || rows <= 0) return 0;
        int row = (int) Math.min(rows - 1, rel / 16L);
        return Math.round(row * rowH);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int h = Math.max(1, Math.round(rows * rowH + 4f * density));
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || length <= 0) return;

        float addrW = w * 0.145f;
        float hexW = w * 0.575f;
        float asciiX = addrW + hexW;
        float cellW = hexW / 16f;
        float asciiCellW = (w - asciiX - 4f) / 16f;

        float hexTextSize = Math.min(rowH * 0.64f, cellW * 0.68f);
        float addrTextSize = Math.min(rowH * 0.58f, addrW * 0.245f);
        float asciiTextSize = Math.min(rowH * 0.64f, asciiCellW * 1.15f);

        // Subtle gutter behind address column
        fillPaint.setColor(gutterColor);
        c.drawRect(0, 0, addrW, h, fillPaint);

        for (int r = 0; r < rows; r++) {
            float yTop = r * rowH;
            float baseY = yTop + rowH * 0.72f;
            long rowOff = baseOff + (long) r * 16L;

            // Left address label (e.g. AD4350)
            addrPaint.setTextSize(addrTextSize);
            addrPaint.setTextAlign(Paint.Align.RIGHT);
            c.drawText(String.format(Locale.US, "%06X", rowOff & 0xFFFFFFL),
                    addrW - 4f * density, baseY, addrPaint);

            int rowStart = r * 16;
            int rowEnd = Math.min(length, rowStart + 16);
            for (int col = 0; col < (rowEnd - rowStart); col++) {
                int idx = rowStart + col;
                long byteOff = baseOff + idx;
                int val = data[idx] & 0xFF;
                boolean inFn = byteOff >= fnStart && byteOff < fnEnd;
                boolean isSel = byteOff == selectedOff;
                boolean isMatch = idx < matchMask.length && matchMask[idx];
                boolean isCurrent = idx < currentMask.length && currentMask[idx];

                float hx = addrW + col * cellW;
                float ax = asciiX + 2f + col * asciiCellW;

                // Dim out-of-function context bytes (MT Manager style)
                if (!inFn) {
                    fillPaint.setColor(dimColor);
                    c.drawRect(hx, yTop, hx + cellW, yTop + rowH, fillPaint);
                    c.drawRect(ax, yTop, ax + asciiCellW, yTop + rowH, fillPaint);
                }
                // Highlight search matches in both Hex and ASCII columns
                if (isMatch) {
                    fillPaint.setColor(isCurrent ? currentSearchBgColor : searchBgColor);
                    c.drawRect(hx, yTop + 1f, hx + cellW, yTop + rowH - 1f, fillPaint);
                    c.drawRect(ax, yTop + 1f, ax + asciiCellW, yTop + rowH - 1f, fillPaint);
                }
                // Highlight selected byte in both Hex and ASCII columns
                if (isSel) {
                    fillPaint.setColor(selBgColor);
                    c.drawRect(hx, yTop + 1f, hx + cellW, yTop + rowH - 1f, fillPaint);
                    c.drawRect(ax, yTop + 1f, ax + asciiCellW, yTop + rowH - 1f, fillPaint);
                }

                // Hex byte
                textPaint.setTextSize(hexTextSize);
                textPaint.setTextAlign(Paint.Align.CENTER);
                textPaint.setColor(isSel ? selTextColor : (inFn ? onSurface : onSurfaceVariant));
                String pair = "" + HEX[(val >> 4) & 0xF] + HEX[val & 0xF];
                c.drawText(pair, hx + cellW * 0.5f, baseY, textPaint);

                // ASCII / Latin-1 char
                textPaint.setTextSize(asciiTextSize);
                char ch = (val >= 0x20 && val <= 0x7E) ? (char) val
                        : (val >= 0xA0 ? (char) val : ' ');
                if (ch != ' ') {
                    c.drawText(String.valueOf(ch), ax + asciiCellW * 0.5f, baseY, textPaint);
                }
            }
        }

        // Crisp vertical column dividers
        c.drawLine(addrW, 0, addrW, h, divPaint);
        c.drawLine(asciiX, 0, asciiX, h, divPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            int w = getWidth();
            if (w <= 0) return true;
            float addrW = w * 0.145f;
            float hexW = w * 0.575f;
            float asciiX = addrW + hexW;
            float cellW = hexW / 16f;
            float asciiCellW = (w - asciiX - 4f) / 16f;

            int row = (int) (e.getY() / rowH);
            int col = -1;
            if (e.getX() >= addrW && e.getX() < asciiX) {
                col = (int) ((e.getX() - addrW) / cellW);
            } else if (e.getX() >= asciiX) {
                col = (int) ((e.getX() - asciiX - 2f) / asciiCellW);
            }
            if (row >= 0 && row < rows && col >= 0 && col < 16) {
                int idx = row * 16 + col;
                if (idx < length) {
                    selectedOff = baseOff + idx;
                    if (listener != null) listener.onSelected(selectedOff);
                    invalidate();
                    performClick();
                }
            }
            return true;
        }
        return super.onTouchEvent(e);
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }
}
