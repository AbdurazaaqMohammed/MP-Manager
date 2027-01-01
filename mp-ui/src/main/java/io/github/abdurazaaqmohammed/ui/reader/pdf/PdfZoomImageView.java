package io.github.abdurazaaqmohammed.ui.reader.pdf;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.PointF;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.widget.ImageView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatImageView;

/**
 * Dedicated PDF page view supporting:
 * - Edge-to-edge fit-width (or fit-page) rendering via ScaleType.MATRIX.
 * - Two-finger pinch-to-zoom (1x to 5x) with snap-back to 1x below 1.08x.
 * - Smooth vertical scrolling for tall pages at 1x fit-width when enabled.
 * - Free single-finger panning when zoomed in.
 * - Parent ViewPager2/RecyclerView touch coordination.
 * - Hardware-accelerated inverted dark mode and contrast color filtering.
 */
public class PdfZoomImageView extends AppCompatImageView {

    public interface ScaleChangeListener {
        void onScaleChanged(float scale);
    }

    private static final float MIN_SCALE = 1.0f;
    private static final float MAX_SCALE = 5.0f;
    private static final float ZOOMED_THRESHOLD = 1.05f;
    private static final float SNAP_TO_MIN_THRESHOLD = 1.08f;

    private final Matrix baseMatrix = new Matrix();
    private final Matrix suppMatrix = new Matrix();
    private final Matrix drawMatrix = new Matrix();
    private final float[] matrixValues = new float[9];

    private final PointF lastTouch = new PointF();
    private int activePointerId = MotionEvent.INVALID_POINTER_ID;
    private boolean isDragging = false;
    private boolean hadMultiTouch = false;

    private ScaleGestureDetector scaleDetector;
    private GestureDetector gestureDetector;
    private ScaleChangeListener scaleChangeListener;

    private boolean isNightMode = false;
    private float contrast = 1.0f;
    private boolean fitPage = false;
    private boolean allowUnzoomedVerticalScroll = true;

    public PdfZoomImageView(@NonNull Context context) {
        super(context);
        init(context);
    }

    public PdfZoomImageView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public PdfZoomImageView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        setScaleType(ImageView.ScaleType.MATRIX);
        setClickable(true);
        setFocusable(true);

        scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScaleBegin(@NonNull ScaleGestureDetector detector) {
                if (getDrawable() == null) return false;
                isDragging = false;
                disallowParentIntercept(true);
                return true;
            }

            @Override
            public boolean onScale(@NonNull ScaleGestureDetector detector) {
                if (getDrawable() == null) return false;
                float current = getCurrentScale();
                float factor = detector.getScaleFactor();
                if (current <= 0f || Float.isNaN(factor) || Float.isInfinite(factor) || factor <= 0f) {
                    return false;
                }
                float target = current * factor;
                if (target > MAX_SCALE) {
                    factor = MAX_SCALE / current;
                } else if (target < MIN_SCALE) {
                    factor = MIN_SCALE / current;
                }
                if (Math.abs(factor - 1f) < 0.0001f) {
                    return true;
                }
                suppMatrix.postScale(factor, factor, detector.getFocusX(), detector.getFocusY());
                clampAndApplyMatrix();
                notifyScaleChanged();
                return true;
            }

            @Override
            public void onScaleEnd(@NonNull ScaleGestureDetector detector) {
                snapOrReleaseIfUnzoomed();
            }
        });
        scaleDetector.setQuickScaleEnabled(false);

        gestureDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onSingleTapUp(@NonNull MotionEvent e) {
                performClick();
                return true;
            }
        });
    }

    public void setScaleChangeListener(ScaleChangeListener listener) {
        this.scaleChangeListener = listener;
    }

    public void setNightMode(boolean night) {
        this.isNightMode = night;
        applyColorFilter();
    }

    public boolean isNightMode() {
        return isNightMode;
    }

    /** 0.5x to 2.0x; 1.0 leaves the page untouched. */
    public void setContrast(float contrast) {
        this.contrast = Math.max(0.5f, Math.min(2.0f, contrast));
        applyColorFilter();
    }

    /** When true the page is scaled to fit entirely inside the viewport. */
    public void setFitPage(boolean fitPage) {
        // Reapplying the reading style must not discard the user's zoom or pan.
        if (this.fitPage == fitPage) return;
        this.fitPage = fitPage;
        updateBaseMatrix();
    }

    private void applyColorFilter() {
        ColorMatrix result = new ColorMatrix();
        if (isNightMode) {
            ColorMatrix invert = new ColorMatrix(new float[]{
                    -1.0f, 0.0f, 0.0f, 0.0f, 255.0f,
                    0.0f, -1.0f, 0.0f, 0.0f, 255.0f,
                    0.0f, 0.0f, -1.0f, 0.0f, 255.0f,
                    0.0f, 0.0f, 0.0f, 1.0f, 0.0f
            });
            result.set(invert);
        }
        if (contrast != 1.0f) {
            float offset = 128f * (1f - contrast);
            ColorMatrix adjust = new ColorMatrix(new float[]{
                    contrast, 0f, 0f, 0f, offset,
                    0f, contrast, 0f, 0f, offset,
                    0f, 0f, contrast, 0f, offset,
                    0f, 0f, 0f, 1f, 0f
            });
            adjust.preConcat(result);
            result.set(adjust);
        }
        if (isNightMode || contrast != 1.0f) {
            setColorFilter(new ColorMatrixColorFilter(result));
        } else {
            clearColorFilter();
        }
        invalidate();
    }

    @Override
    public void setImageBitmap(Bitmap bm) {
        super.setImageBitmap(bm);
        updateBaseMatrix();
    }

    @Override
    public void setImageDrawable(Drawable drawable) {
        super.setImageDrawable(drawable);
        updateBaseMatrix();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        boolean keepZoom = w > 0 && w == oldw && getCurrentScale() > ZOOMED_THRESHOLD;
        updateBaseMatrix(!keepZoom);
    }

    /**
     * Calculates the baseline matrix to ensure the PDF page spans 100% of the viewport width
     * (fit-width) with zero lateral letterboxing, top-aligned when taller than the viewport.
     */
    public void updateBaseMatrix() {
        updateBaseMatrix(true);
    }

    private void updateBaseMatrix(boolean resetZoom) {
        Drawable d = getDrawable();
        int vw = getWidth();
        int vh = getHeight();
        if (d == null || vw <= 0 || vh <= 0) return;

        int dw = d.getIntrinsicWidth();
        int dh = d.getIntrinsicHeight();
        if (dw <= 0 || dh <= 0) return;

        baseMatrix.reset();
        float scale;
        if (fitPage) {
            // Whole page inside the viewport with letterboxing.
            scale = Math.min((float) vw / (float) dw, (float) vh / (float) dh);
            float dx = (vw - dw * scale) / 2f;
            float dy = (vh - dh * scale) / 2f;
            baseMatrix.postScale(scale, scale);
            baseMatrix.postTranslate(dx, dy);
        } else {
            // Fit width edge-to-edge
            scale = (float) vw / (float) dw;
            baseMatrix.postScale(scale, scale);
            float scaledHeight = dh * scale;
            // If content fits vertically, center it; otherwise top-align (y = 0)
            float translateY = (scaledHeight <= vh) ? (vh - scaledHeight) / 2f : 0f;
            baseMatrix.postTranslate(0f, translateY);
        }

        if (resetZoom) {
            suppMatrix.reset();
        }
        clampAndApplyMatrix();
        notifyScaleChanged();
    }

    public void setAllowUnzoomedVerticalScroll(boolean allow) {
        this.allowUnzoomedVerticalScroll = allow;
    }

    public void resetZoom() {
        suppMatrix.reset();
        clampAndApplyMatrix();
        notifyScaleChanged();
    }

    private void snapOrReleaseIfUnzoomed() {
        float scale = getCurrentScale();
        if (scale <= SNAP_TO_MIN_THRESHOLD) {
            if (Math.abs(scale - MIN_SCALE) > 0.0001f) {
                resetZoom();
            }
            disallowParentIntercept(false);
        }
    }

    public float getCurrentScale() {
        suppMatrix.getValues(matrixValues);
        return matrixValues[Matrix.MSCALE_X];
    }

    private void notifyScaleChanged() {
        if (scaleChangeListener != null) {
            scaleChangeListener.onScaleChanged(getCurrentScale());
        }
    }

    /**
     * Clamps the supplemental matrix so content cannot be pulled past viewport edges.
     */
    private void clampAndApplyMatrix() {
        drawMatrix.set(baseMatrix);
        drawMatrix.postConcat(suppMatrix);

        Drawable d = getDrawable();
        int vw = getWidth();
        int vh = getHeight();
        if (d != null && vw > 0 && vh > 0) {
            RectF rect = new RectF(0, 0, d.getIntrinsicWidth(), d.getIntrinsicHeight());
            drawMatrix.mapRect(rect);

            float dx = 0f;
            float dy = 0f;

            if (rect.width() <= vw) {
                dx = (vw - rect.width()) / 2f - rect.left;
            } else if (rect.left > 0) {
                dx = -rect.left;
            } else if (rect.right < vw) {
                dx = vw - rect.right;
            }

            if (rect.height() <= vh) {
                dy = (vh - rect.height()) / 2f - rect.top;
            } else if (rect.top > 0) {
                dy = -rect.top;
            } else if (rect.bottom < vh) {
                dy = vh - rect.bottom;
            }

            if (dx != 0f || dy != 0f) {
                suppMatrix.postTranslate(dx, dy);
                drawMatrix.set(baseMatrix);
                drawMatrix.postConcat(suppMatrix);
            }
        }

        setImageMatrix(drawMatrix);
    }

    private void disallowParentIntercept(boolean disallow) {
        if (getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(disallow);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        int pointerCount = event.getPointerCount();

        if (action == MotionEvent.ACTION_DOWN) {
            hadMultiTouch = false;
        } else if (action == MotionEvent.ACTION_POINTER_DOWN) {
            hadMultiTouch = true;
        }

        scaleDetector.onTouchEvent(event);
        if (!hadMultiTouch && !scaleDetector.isInProgress()) {
            gestureDetector.onTouchEvent(event);
        }

        switch (action) {
            case MotionEvent.ACTION_DOWN:
                activePointerId = event.getPointerId(0);
                lastTouch.set(event.getX(0), event.getY(0));
                isDragging = false;
                if (getCurrentScale() > ZOOMED_THRESHOLD) {
                    disallowParentIntercept(true);
                }
                break;

            case MotionEvent.ACTION_POINTER_DOWN:
                isDragging = false;
                disallowParentIntercept(true);
                break;

            case MotionEvent.ACTION_POINTER_UP:
                if (pointerCount > 1) {
                    int liftedIndex = event.getActionIndex();
                    int newIndex = liftedIndex == 0 ? 1 : 0;
                    activePointerId = event.getPointerId(newIndex);
                    lastTouch.set(event.getX(newIndex), event.getY(newIndex));
                }
                break;

            case MotionEvent.ACTION_MOVE: {
                if (pointerCount > 1 || scaleDetector.isInProgress()) {
                    disallowParentIntercept(true);
                    int idx = event.findPointerIndex(activePointerId);
                    if (idx < 0) idx = 0;
                    lastTouch.set(event.getX(idx), event.getY(idx));
                    return true;
                }
                int idx = event.findPointerIndex(activePointerId);
                if (idx < 0) {
                    idx = 0;
                    activePointerId = event.getPointerId(0);
                    lastTouch.set(event.getX(0), event.getY(0));
                    break;
                }
                float x = event.getX(idx);
                float y = event.getY(idx);
                float dx = x - lastTouch.x;
                float dy = y - lastTouch.y;
                lastTouch.set(x, y);

                float scale = getCurrentScale();
                if (scale > ZOOMED_THRESHOLD) {
                    disallowParentIntercept(true);
                    suppMatrix.postTranslate(dx, dy);
                    clampAndApplyMatrix();
                    isDragging = true;
                } else if (allowUnzoomedVerticalScroll) {
                    Drawable d = getDrawable();
                    if (d != null && getHeight() > 0) {
                        RectF rect = new RectF(0, 0, d.getIntrinsicWidth(), d.getIntrinsicHeight());
                        drawMatrix.mapRect(rect);

                        if (rect.height() > getHeight() + 2f) {
                            boolean canScroll = (dy < 0f && rect.bottom > getHeight() + 1f)
                                    || (dy > 0f && rect.top < -1f);
                            if (canScroll && (isDragging || Math.abs(dy) > Math.abs(dx))) {
                                disallowParentIntercept(true);
                                suppMatrix.postTranslate(0f, dy);
                                clampAndApplyMatrix();
                                isDragging = true;
                            } else if (!canScroll) {
                                disallowParentIntercept(false);
                                isDragging = false;
                            }
                        } else {
                            disallowParentIntercept(false);
                            isDragging = false;
                        }
                    }
                } else {
                    disallowParentIntercept(false);
                    isDragging = false;
                }
                break;
            }

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                activePointerId = MotionEvent.INVALID_POINTER_ID;
                isDragging = false;
                hadMultiTouch = false;
                snapOrReleaseIfUnzoomed();
                break;
        }

        return true;
    }
}
