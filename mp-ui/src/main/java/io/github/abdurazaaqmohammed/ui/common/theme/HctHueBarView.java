package io.github.abdurazaaqmohammed.ui.common.theme;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewParent;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.color.utilities.Hct;

/**
 * Horizontal Material 3 HCT hue slider (0 to 360 degrees) with a cached
 * perceptually uniform gradient track and clamped drag capture.
 */
@SuppressLint("RestrictedApi")
public class HctHueBarView extends View {

    private static final int GRADIENT_STOPS = 37;
    private static final float TRACK_HEIGHT_DP = 32f;
    private static final float THUMB_RADIUS_DP = 14f;
    private static final float MIN_HEIGHT_DP = 48f;

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF trackRect = new RectF();
    private final float density;
    private final float trackHeight;
    private final float thumbRadius;
    private final float horizontalPad;
    private final int outlineColor;

    private float hue = 195f;
    private double previewChroma = 48.0;
    private boolean dragging;
    private Shader trackShader;
    private Runnable onHueChangedListener;

    public HctHueBarView(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        trackHeight = TRACK_HEIGHT_DP * density;
        thumbRadius = THUMB_RADIUS_DP * density;
        horizontalPad = thumbRadius + 2f * density;
        outlineColor = MaterialColors.getColor(
                context, com.google.android.material.R.attr.colorOutlineVariant, 0x44808080);
        setMinimumHeight(Math.round(MIN_HEIGHT_DP * density));
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(1f * density);
        strokePaint.setColor(outlineColor);
    }

    public void setHue(float hueDegrees) {
        float clamped = (hueDegrees >= 0f && hueDegrees <= 360f)
                ? hueDegrees : normalizeHue(hueDegrees);
        if (Math.abs(hue - clamped) < 0.01f) return;
        hue = clamped;
        invalidate();
    }

    public float getHue() {
        return hue;
    }

    public void setPreviewChroma(double chroma) {
        if (Math.abs(previewChroma - chroma) < 0.01) return;
        previewChroma = chroma;
        rebuildShader();
        invalidate();
    }

    public void setOnHueChangedListener(Runnable listener) {
        onHueChangedListener = listener;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int desiredH = Math.round(MIN_HEIGHT_DP * density);
        int h = resolveSize(desiredH, heightMeasureSpec);
        setMeasuredDimension(getDefaultSize(getSuggestedMinimumWidth(), widthMeasureSpec), h);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        float left = getPaddingLeft() + horizontalPad;
        float right = Math.max(left + 1f, w - getPaddingRight() - horizontalPad);
        float cy = h / 2f;
        trackRect.set(left, cy - trackHeight / 2f, right, cy + trackHeight / 2f);
        rebuildShader();
    }

    private void rebuildShader() {
        if (trackRect.width() <= 0f) return;
        int[] colors = new int[GRADIENT_STOPS];
        for (int i = 0; i < GRADIENT_STOPS; i++) {
            double h = i * (360.0 / (GRADIENT_STOPS - 1));
            colors[i] = Hct.from(h, previewChroma, 50.0).toInt() | 0xFF000000;
        }
        trackShader = new LinearGradient(
                trackRect.left, 0f, trackRect.right, 0f, colors, null, Shader.TileMode.CLAMP);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (trackShader == null || trackRect.width() <= 0f) return;
        float corner = trackHeight / 2f;
        trackPaint.setStyle(Paint.Style.FILL);
        trackPaint.setShader(trackShader);
        canvas.drawRoundRect(trackRect, corner, corner, trackPaint);
        trackPaint.setShader(null);
        canvas.drawRoundRect(trackRect, corner, corner, strokePaint);

        float t = hue / 360f;
        float tx = trackRect.left + t * trackRect.width();
        float ty = trackRect.centerY();
        double hctHue = hue >= 360f ? 0.0 : hue;
        int liveColor = Hct.from(hctHue, previewChroma, 50.0).toInt() | 0xFF000000;

        thumbPaint.setStyle(Paint.Style.FILL);
        thumbPaint.setColor(liveColor);
        canvas.drawCircle(tx, ty, thumbRadius, thumbPaint);

        thumbPaint.setStyle(Paint.Style.STROKE);
        thumbPaint.setStrokeWidth(4.5f * density);
        thumbPaint.setColor(0x55000000);
        canvas.drawCircle(tx, ty, thumbRadius, thumbPaint);

        thumbPaint.setStrokeWidth(3f * density);
        thumbPaint.setColor(Color.WHITE);
        canvas.drawCircle(tx, ty, thumbRadius, thumbPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled() || trackRect.width() <= 0f) return super.onTouchEvent(event);
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            dragging = true;
            ViewParent parent = getParent();
            if (parent != null) parent.requestDisallowInterceptTouchEvent(true);
            updateHueFromX(event.getX());
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE && dragging) {
            updateHueFromX(event.getX());
            return true;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (dragging) {
                dragging = false;
                ViewParent parent = getParent();
                if (parent != null) parent.requestDisallowInterceptTouchEvent(false);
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

    private void updateHueFromX(float x) {
        float clamped = Math.max(trackRect.left, Math.min(trackRect.right, x));
        float fraction = (clamped - trackRect.left) / trackRect.width();
        float next = Math.max(0f, Math.min(360f, fraction * 360f));
        if (Math.abs(next - hue) >= 0.05f) {
            hue = next;
            invalidate();
            if (onHueChangedListener != null) onHueChangedListener.run();
        }
    }

    private static float normalizeHue(float h) {
        float r = h % 360f;
        return r < 0f ? r + 360f : r;
    }
}
