package io.github.ratul.topactivity.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.text.TextPaint;
import android.util.AttributeSet;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatTextView;

/**
 * Floating-overlay TextView that draws bold text with a solid rounded outline and soft shadow
 * so labels remain crisp over light or dark screens without needing an opaque background box.
 */
public class OutlinedTextView extends AppCompatTextView {

    private static final float STROKE_WIDTH_DP = 2.6f;
    private static final float SHADOW_RADIUS_DP = 1.5f;

    private final float strokeWidthPx;
    private final float shadowRadiusPx;
    private boolean drawingOutline;

    public OutlinedTextView(@NonNull Context context) {
        this(context, null);
    }

    public OutlinedTextView(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, android.R.attr.textViewStyle);
    }

    public OutlinedTextView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        float density = context.getResources().getDisplayMetrics().density;
        strokeWidthPx = STROKE_WIDTH_DP * density;
        shadowRadiusPx = SHADOW_RADIUS_DP * density;
        setIncludeFontPadding(true);
    }

    @Override
    public void invalidate() {
        // Avoid re-invalidating when temporarily swapping paint/color during onDraw passes.
        if (!drawingOutline) {
            super.invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        ColorStateList savedColors = getTextColors();
        TextPaint paint = getPaint();
        Paint.Style savedStyle = paint.getStyle();
        Paint.Join savedJoin = paint.getStrokeJoin();
        Paint.Cap savedCap = paint.getStrokeCap();
        float savedStroke = paint.getStrokeWidth();
        float savedMiter = paint.getStrokeMiter();

        drawingOutline = true;
        try {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(strokeWidthPx);
            paint.setStrokeMiter(2f);
            paint.setShadowLayer(shadowRadiusPx, 0f, 0f, 0xCC000000);
            setTextColor(Color.BLACK);
            super.onDraw(canvas);

            paint.setStyle(Paint.Style.FILL);
            paint.setShadowLayer(0f, 0f, 0f, 0);
            setTextColor(savedColors);
            super.onDraw(canvas);
        } finally {
            paint.setStyle(savedStyle);
            paint.setStrokeJoin(savedJoin);
            paint.setStrokeCap(savedCap);
            paint.setStrokeWidth(savedStroke);
            paint.setStrokeMiter(savedMiter);
            paint.setShadowLayer(0f, 0f, 0f, 0);
            setTextColor(savedColors);
            drawingOutline = false;
        }
    }
}
