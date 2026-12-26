package io.github.abdurazaaqmohammed.ui.common.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewParent;

/**
 * HSV color wheel (hue ring + saturation/value square) extracted from the
 * Toast/Dialog overlay maker so settings and other features can reuse it.
 * Callbacks: {@link #setListener(Runnable)} fires after every change;
 * {@link #getColor(int)} reads the current ARGB.
 */
public class ColorWheelView extends View {
    private static final int DRAG_NONE = 0;
    private static final int DRAG_HUE = 1;
    private static final int DRAG_SV = 2;

    private float hue;
    private float sat = 1f;
    private float val = 1f;
    private int dragMode = DRAG_NONE;
    private Runnable listener;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private final float hitSlop;
    private Shader hueSweep;
    private Shader svBlackOverlay;
    private float cx;
    private float cy;
    private float ringOuter;
    private float ringWidth;
    private float sqLeft;
    private float sqTop;
    private float sqSize;

    public ColorWheelView(Context ctx) {
        super(ctx);
        density = ctx.getResources().getDisplayMetrics().density;
        hitSlop = 14f * density;
    }

    public void setListener(Runnable listener) {
        this.listener = listener;
    }

    public void setColor(int argb) {
        float[] hsv = new float[3];
        Color.colorToHSV(argb, hsv);
        hue = hsv[0];
        sat = hsv[1];
        val = hsv[2];
        invalidate();
        if (listener != null) listener.run();
    }

    public int getColor(int alpha) {
        return Color.HSVToColor(alpha, new float[]{hue, sat, val});
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        float size = Math.min(w, h);
        cx = w / 2f;
        cy = h / 2f;
        ringOuter = size / 2f - 6f * density;
        ringWidth = Math.max(24f * density, size * 0.13f);
        float inner = Math.max(0f, ringOuter - ringWidth);
        sqSize = (float) (inner * 1.18);
        sqLeft = cx - sqSize / 2f;
        sqTop = cy - sqSize / 2f;

        int[] hueColors = new int[361];
        for (int i = 0; i <= 360; i++) {
            hueColors[i] = Color.HSVToColor(new float[]{i, 1f, 1f});
        }
        hueSweep = new SweepGradient(cx, cy, hueColors, null);
        svBlackOverlay = new LinearGradient(0, sqTop, 0, sqTop + sqSize,
                Color.TRANSPARENT, Color.BLACK, Shader.TileMode.CLAMP);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (hueSweep == null || svBlackOverlay == null || sqSize <= 0f) return;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(ringWidth);
        paint.setShader(hueSweep);
        canvas.drawCircle(cx, cy, ringOuter - ringWidth / 2f, paint);

        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        int hueColor = Color.HSVToColor(new float[]{hue, 1f, 1f});
        paint.setShader(new LinearGradient(sqLeft, 0, sqLeft + sqSize, 0,
                Color.WHITE, hueColor, Shader.TileMode.CLAMP));
        canvas.drawRect(sqLeft, sqTop, sqLeft + sqSize, sqTop + sqSize, paint);
        paint.setShader(svBlackOverlay);
        canvas.drawRect(sqLeft, sqTop, sqLeft + sqSize, sqTop + sqSize, paint);
        paint.setShader(null);

        double rad = Math.toRadians(hue);
        float hr = ringOuter - ringWidth / 2f;
        float hx = cx + (float) Math.cos(rad) * hr;
        float hy = cy + (float) Math.sin(rad) * hr;
        drawHandle(canvas, hx, hy, Math.max(6f * density, ringWidth / 2f - 2f * density));

        float sx = sqLeft + sat * sqSize;
        float sy = sqTop + (1f - val) * sqSize;
        drawHandle(canvas, sx, sy, 7f * density);
    }

    private void drawHandle(Canvas canvas, float x, float y, float radius) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3.5f * density);
        paint.setColor(0x88000000);
        canvas.drawCircle(x, y, radius, paint);
        paint.setStrokeWidth(2f * density);
        paint.setColor(Color.WHITE);
        canvas.drawCircle(x, y, radius, paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        float x = event.getX();
        float y = event.getY();
        float dx = x - cx;
        float dy = y - cy;
        if (action == MotionEvent.ACTION_DOWN) {
            boolean inSq = x >= sqLeft && x <= sqLeft + sqSize
                    && y >= sqTop && y <= sqTop + sqSize;
            float dist = (float) Math.sqrt(dx * dx + dy * dy);
            boolean onRing = dist >= ringOuter - ringWidth - hitSlop
                    && dist <= ringOuter + hitSlop;
            boolean nearSq = x >= sqLeft - hitSlop && x <= sqLeft + sqSize + hitSlop
                    && y >= sqTop - hitSlop && y <= sqTop + sqSize + hitSlop;
            if (inSq) {
                dragMode = DRAG_SV;
            } else if (onRing) {
                dragMode = DRAG_HUE;
            } else if (nearSq) {
                dragMode = DRAG_SV;
            } else {
                dragMode = DRAG_NONE;
                return super.onTouchEvent(event);
            }
            ViewParent parent = getParent();
            if (parent != null) parent.requestDisallowInterceptTouchEvent(true);
            applyDrag(x, y, dx, dy);
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE && dragMode != DRAG_NONE) {
            applyDrag(x, y, dx, dy);
            return true;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (dragMode != DRAG_NONE) {
                ViewParent parent = getParent();
                if (parent != null) parent.requestDisallowInterceptTouchEvent(false);
                dragMode = DRAG_NONE;
                if (action == MotionEvent.ACTION_UP) performClick();
                return true;
            }
        }
        return super.onTouchEvent(event);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private void applyDrag(float x, float y, float dx, float dy) {
        if (dragMode == DRAG_HUE) {
            if (dx != 0f || dy != 0f) {
                hue = (float) ((Math.toDegrees(Math.atan2(dy, dx)) + 360.0) % 360.0);
                invalidate();
                if (listener != null) listener.run();
            }
        } else if (dragMode == DRAG_SV && sqSize > 0f) {
            sat = Math.max(0f, Math.min(1f, (x - sqLeft) / sqSize));
            val = Math.max(0f, Math.min(1f, 1f - (y - sqTop) / sqSize));
            invalidate();
            if (listener != null) listener.run();
        }
    }
}
