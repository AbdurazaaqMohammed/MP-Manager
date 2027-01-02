package io.github.abdurazaaqmohammed.ui.database.graph;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

import java.util.Collections;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.database.graph.EdgeAnnotations;
import io.github.abdurazaaqmohammed.domain.database.graph.EdgeRoute;
import io.github.abdurazaaqmohammed.domain.database.graph.GraphMetrics;
import io.github.abdurazaaqmohammed.domain.database.graph.LayoutResult;
import io.github.abdurazaaqmohammed.domain.database.graph.NodeBox;
import io.github.abdurazaaqmohammed.domain.database.graph.SchemaColumn;
import io.github.abdurazaaqmohammed.domain.database.graph.SchemaNode;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

/** Custom canvas that draws and navigates one schema or record graph layout. */
public final class SchemaGraphView extends View {

    /** Receives the node tapped in the canvas, or null for empty space. */
    public interface NodeTapListener {
        void onNodeTap(@Nullable SchemaNode node);
    }

    private static final float MIN_SCALE = 0.01f;
    private static final float MAX_SCALE = 4f;
    private static final float MAX_FIT_SCALE = 1.4f;
    private static final float DOUBLE_TAP_ZOOM = 1.8f;
    private static final float DIM_EDGE_ALPHA = 48f;
    private static final float DIM_LABEL_FILL_ALPHA = 140f;
    private static final float DIM_LABEL_TEXT_ALPHA = 64f;

    private final GraphPalette palette;
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path edgePath = new Path();
    private final Path markerPath = new Path();
    private final Path cardPath = new Path();
    private final RectF rect = new RectF();
    private final Typeface regularTypeface;
    private final Typeface boldTypeface;
    private final ScaleGestureDetector scaleDetector;
    private final GestureDetector gestureDetector;

    private LayoutResult layout;
    private List<EdgeAnnotations.LabelPlacement> labelPlacements = Collections.emptyList();
    private NodeTapListener tapListener;
    private String selectedName;
    private float scale = 1f;
    private float tx;
    private float ty;
    private boolean atFit = true;
    private boolean pendingFit;
    private float dashDensity = -1f;
    private DashPathEffect dashEffect;

    public SchemaGraphView(Context context) {
        this(context, null);
    }

    public SchemaGraphView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        palette = new GraphPalette(this);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);
        fillPaint.setStyle(Paint.Style.FILL);
        Typeface base = AppFont.typeface(context);
        if (base != null) {
            regularTypeface = base;
            boldTypeface = Typeface.create(base, Typeface.BOLD);
        } else {
            regularTypeface = Typeface.create("sans-serif", Typeface.NORMAL);
            boldTypeface = Typeface.create("sans-serif", Typeface.BOLD);
        }
        setFocusable(true);
        setClickable(true);
        scaleDetector = new ScaleGestureDetector(context, new ScaleListener());
        gestureDetector = new GestureDetector(context, new GestureListener());
    }

    public void setLayoutResult(@Nullable LayoutResult result) {
        layout = result;
        selectedName = null;
        labelPlacements = result == null
                ? Collections.emptyList() : EdgeAnnotations.placeLabels(result);
        if (result == null || result.boxes.isEmpty()) {
            pendingFit = false;
            invalidate();
            return;
        }
        if (getWidth() > 0 && getHeight() > 0) {
            fit();
        } else {
            pendingFit = true;
            invalidate();
        }
    }

    public void setNodeTapListener(@Nullable NodeTapListener listener) {
        tapListener = listener;
    }

    public void clearSelection() {
        if (selectedName == null) return;
        selectedName = null;
        invalidate();
    }

    public void fit() {
        if (layout == null || layout.boxes.isEmpty() || getWidth() <= 0 || getHeight() <= 0) {
            return;
        }
        float d = density();
        float pad = GraphMetrics.dp(16f, d);
        float availableW = Math.max(1f, getWidth() - pad * 2f);
        float availableH = Math.max(1f, getHeight() - pad * 2f);
        float[] bounds = contentBounds();
        float contentW = Math.max(1f, bounds[2] - bounds[0]);
        float contentH = Math.max(1f, bounds[3] - bounds[1]);
        float fitScale = Math.min(availableW / contentW, availableH / contentH);
        scale = Math.max(MIN_SCALE, Math.min(MAX_FIT_SCALE, Math.min(MAX_SCALE, fitScale)));
        float centerX = (bounds[0] + bounds[2]) / 2f;
        float centerY = (bounds[1] + bounds[3]) / 2f;
        tx = getWidth() / 2f - centerX * scale;
        ty = getHeight() / 2f - centerY * scale;
        atFit = true;
        pendingFit = false;
        invalidate();
    }

    private float[] contentBounds() {
        float minX = layout.minX;
        float minY = layout.minY;
        float maxX = layout.maxX;
        float maxY = layout.maxY;
        for (EdgeAnnotations.LabelPlacement placement : labelPlacements) {
            minX = Math.min(minX, placement.left());
            minY = Math.min(minY, placement.top());
            maxX = Math.max(maxX, placement.right());
            maxY = Math.max(maxY, placement.bottom());
        }
        return new float[]{minX, minY, maxX, maxY};
    }

    public void zoomBy(float factor) {
        zoomAround(getWidth() / 2f, getHeight() / 2f, factor);
    }

    private void zoomAround(float focusX, float focusY, float factor) {
        if (layout == null) return;
        float next = scale * factor;
        next = Math.max(MIN_SCALE, Math.min(MAX_SCALE, next));
        if (next == scale) return;
        float actual = next / scale;
        tx = focusX - (focusX - tx) * actual;
        ty = focusY - (focusY - ty) * actual;
        scale = next;
        atFit = false;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (pendingFit) fit();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        boolean scaled = scaleDetector.onTouchEvent(event);
        boolean gestured = gestureDetector.onTouchEvent(event);
        return scaled || gestured || super.onTouchEvent(event);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawColor(palette.canvas);
        if (layout == null || layout.boxes.isEmpty()) return;
        canvas.save();
        canvas.translate(tx, ty);
        canvas.scale(scale, scale);
        drawEdges(canvas);
        drawCards(canvas);
        drawEdgeLabels(canvas);
        canvas.restore();
    }

    private void drawEdges(Canvas canvas) {
        float d = density();
        boolean hasSelection = selectedName != null;
        for (EdgeRoute route : layout.edges) {
            boolean incident = hasSelection && isIncident(route);
            boolean dim = hasSelection && !incident;
            int color = incident ? palette.selectedEdge
                    : route.relation.inferred ? palette.inferred : palette.edge;
            if (dim) color = ColorUtils.setAlphaComponent(color, (int) DIM_EDGE_ALPHA);
            float width = GraphMetrics.dp(incident ? 2.8f : GraphMetrics.EDGE_STROKE_DP, d);
            strokePaint.setColor(color);
            strokePaint.setStrokeWidth(width);
            if (route.relation.inferred) {
                ensureDash(d);
                strokePaint.setPathEffect(dashEffect);
            } else {
                strokePaint.setPathEffect(null);
            }
            edgePath.reset();
            List<EdgeRoute.Point> points = route.points;
            if (points.isEmpty()) continue;
            edgePath.moveTo(points.get(0).x, points.get(0).y);
            for (int i = 1; i < points.size(); i++) {
                edgePath.lineTo(points.get(i).x, points.get(i).y);
            }
            canvas.drawPath(edgePath, strokePaint);
            drawEdgeMarkers(canvas, route, color, width, d);
        }
        strokePaint.setPathEffect(null);
    }

    private void drawEdgeMarkers(Canvas canvas, EdgeRoute route, int color, float width,
                                 float d) {
        List<EdgeRoute.Point> points = route.points;
        if (points.isEmpty()) return;
        EdgeRoute.Point start = points.get(0);
        float[] outward = EdgeAnnotations.sourceOutward(route);
        float size = GraphMetrics.dp(GraphMetrics.CROWS_FOOT_SIZE_DP, d);
        float spread = GraphMetrics.dp(GraphMetrics.CROWS_FOOT_SPREAD_DP, d);
        float baseX = start.x + outward[0] * size;
        float baseY = start.y + outward[1] * size;
        float nx = -outward[1];
        float ny = outward[0];
        markerPath.reset();
        markerPath.moveTo(baseX, baseY);
        markerPath.lineTo(start.x, start.y);
        markerPath.moveTo(baseX, baseY);
        markerPath.lineTo(start.x + nx * spread, start.y + ny * spread);
        markerPath.moveTo(baseX, baseY);
        markerPath.lineTo(start.x - nx * spread, start.y - ny * spread);
        strokePaint.setPathEffect(null);
        strokePaint.setColor(color);
        strokePaint.setStrokeWidth(width);
        canvas.drawPath(markerPath, strokePaint);

        EdgeRoute.Point target = points.get(points.size() - 1);
        float[] inward = EdgeAnnotations.targetInward(route);
        float offset = GraphMetrics.dp(GraphMetrics.ONE_BAR_OFFSET_DP, d);
        float half = GraphMetrics.dp(GraphMetrics.ONE_BAR_HALF_DP, d);
        float cx = target.x + inward[0] * offset;
        float cy = target.y + inward[1] * offset;
        float px = -inward[1];
        float py = inward[0];
        markerPath.reset();
        markerPath.moveTo(cx + px * half, cy + py * half);
        markerPath.lineTo(cx - px * half, cy - py * half);
        canvas.drawPath(markerPath, strokePaint);
    }

    private void drawEdgeLabels(Canvas canvas) {
        if (labelPlacements.isEmpty()) return;
        float d = density();
        boolean hasSelection = selectedName != null;
        float textSize = GraphMetrics.EDGE_LABEL_TEXT_SP * d;
        int count = Math.min(layout.edges.size(), labelPlacements.size());
        for (int i = 0; i < count; i++) {
            EdgeRoute route = layout.edges.get(i);
            EdgeAnnotations.LabelPlacement placement = labelPlacements.get(i);
            boolean incident = hasSelection && isIncident(route);
            boolean dim = hasSelection && !incident;
            int border = incident ? palette.selectedEdge
                    : route.relation.inferred ? palette.inferred : palette.edge;
            if (dim) border = ColorUtils.setAlphaComponent(border, (int) DIM_EDGE_ALPHA);
            int fillColor = ColorUtils.setAlphaComponent(palette.card,
                    dim ? (int) DIM_LABEL_FILL_ALPHA : 255);
            float radius = placement.height / 2f;
            rect.set(placement.left(), placement.top(), placement.right(), placement.bottom());
            fillPaint.setColor(fillColor);
            canvas.drawRoundRect(rect, radius, radius, fillPaint);
            strokePaint.setPathEffect(null);
            strokePaint.setColor(border);
            strokePaint.setStrokeWidth(Math.max(1f, GraphMetrics.dp(incident ? 1.8f : 1.2f, d)));
            canvas.drawRoundRect(rect, radius, radius, strokePaint);
            textPaint.setTypeface(incident ? boldTypeface : regularTypeface);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(textSize);
            textPaint.setColor(dim
                    ? ColorUtils.setAlphaComponent(palette.text, (int) DIM_LABEL_TEXT_ALPHA)
                    : palette.text);
            canvas.drawText(GraphMetrics.edgeLabel(route.relation), placement.centerX,
                    placement.centerY + textSize * 0.35f, textPaint);
        }
    }

    private boolean isIncident(EdgeRoute route) {
        return route.relation.from.equals(selectedName)
                || route.relation.to.equals(selectedName);
    }

    private void drawCards(Canvas canvas) {
        float d = density();
        float radius = GraphMetrics.dp(GraphMetrics.CORNER_RADIUS_DP, d);
        float headerH = GraphMetrics.dp(GraphMetrics.HEADER_HEIGHT_DP, d);
        float rowH = GraphMetrics.dp(GraphMetrics.COLUMN_ROW_HEIGHT_DP, d);
        float padH = GraphMetrics.dp(GraphMetrics.CARD_PADDING_H_DP, d);
        for (NodeBox box : layout.boxes) {
            SchemaNode node = box.node;
            boolean selected = node.name.equals(selectedName);
            int rows = visibleRowCount(node);
            rect.set(box.left(), box.top(), box.right(), box.bottom());
            cardPath.reset();
            cardPath.addRoundRect(rect, radius, radius, Path.Direction.CW);
            fillPaint.setColor(node.view ? palette.viewCard : palette.card);
            canvas.drawRoundRect(rect, radius, radius, fillPaint);
            canvas.save();
            canvas.clipPath(cardPath);
            fillPaint.setColor(palette.header);
            canvas.drawRect(box.left(), box.top(), box.right(), box.top() + headerH, fillPaint);
            for (int i = 1; i < rows; i += 2) {
                float rowTop = box.top() + headerH + i * rowH;
                fillPaint.setColor(palette.rowAlt);
                canvas.drawRect(box.left(), rowTop, box.right(), rowTop + rowH, fillPaint);
            }
            canvas.restore();
            strokePaint.setPathEffect(null);
            strokePaint.setColor(selected ? palette.strokeSelected : palette.stroke);
            strokePaint.setStrokeWidth(GraphMetrics.dp(selected ? 2.6f : 1.2f, d));
            canvas.drawRoundRect(rect, radius, radius, strokePaint);
            strokePaint.setColor(palette.stroke);
            strokePaint.setStrokeWidth(Math.max(1f, d));
            canvas.drawLine(box.left(), box.top() + headerH, box.right(),
                    box.top() + headerH, strokePaint);
            drawCardText(canvas, box, d, headerH, rowH, padH);
        }
    }

    private int visibleRowCount(SchemaNode node) {
        int rows = GraphMetrics.displayColumns(node).size();
        if (GraphMetrics.overflowLabel(node) != null) rows++;
        return Math.max(1, rows);
    }

    private void drawCardText(Canvas canvas, NodeBox box, float d, float headerH,
                              float rowH, float padH) {
        SchemaNode node = box.node;
        textPaint.setTypeface(boldTypeface);
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTextSize(GraphMetrics.NAME_TEXT_SP * d);
        textPaint.setColor(palette.text);
        float baseline = box.y + headerH * 0.64f;
        canvas.drawText(node.displayTitle(), box.left() + padH, baseline, textPaint);

        String badge = node.badge();
        float badgeW = GraphMetrics.badgeWidth(badge, d);
        float badgeH = GraphMetrics.dp(GraphMetrics.BADGE_HEIGHT_DP, d);
        float badgeX = box.right() - padH - badgeW;
        float badgeY = box.y + (headerH - badgeH) / 2f;
        rect.set(badgeX, badgeY, badgeX + badgeW, badgeY + badgeH);
        fillPaint.setColor(palette.badgeBackground(node));
        canvas.drawRoundRect(rect, badgeH / 2f, badgeH / 2f, fillPaint);
        textPaint.setTypeface(boldTypeface);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(GraphMetrics.BADGE_TEXT_SP * d);
        textPaint.setColor(palette.badgeText(node));
        canvas.drawText(badge, badgeX + badgeW / 2f,
                badgeY + badgeH * 0.68f, textPaint);

        if (node.record) drawRecordRows(canvas, box, node, d, headerH, rowH, padH);
        else drawSchemaRows(canvas, box, node, d, headerH, rowH, padH);
    }

    private void drawSchemaRows(Canvas canvas, NodeBox box, SchemaNode node, float d,
                                float headerH, float rowH, float padH) {
        float maxName = GraphMetrics.maxColumnNameWidth(node, d);
        float maxType = GraphMetrics.maxColumnTypeWidth(node, d);
        float gap = GraphMetrics.dp(GraphMetrics.COLUMN_GAP_DP, d);
        float typeX = box.left() + padH + maxName + gap;
        float indicatorX = typeX + maxType + gap;
        float indicatorH = GraphMetrics.dp(GraphMetrics.INDICATOR_HEIGHT_DP, d);
        List<SchemaColumn> columns = GraphMetrics.displayColumns(node);
        for (int i = 0; i < columns.size(); i++) {
            SchemaColumn column = columns.get(i);
            float rowTop = box.y + headerH + i * rowH;
            float rowBaseline = rowTop + rowH * 0.68f;
            textPaint.setTextAlign(Paint.Align.LEFT);
            textPaint.setTypeface(regularTypeface);
            textPaint.setTextSize(GraphMetrics.COLUMN_TEXT_SP * d);
            textPaint.setColor(palette.text);
            canvas.drawText(column.name, box.left() + padH, rowBaseline, textPaint);
            textPaint.setTextSize(GraphMetrics.TYPE_TEXT_SP * d);
            textPaint.setColor(palette.muted);
            canvas.drawText(column.typeLabel(), typeX, rowBaseline, textPaint);
            float chipX = indicatorX;
            float chipY = rowTop + (rowH - indicatorH) / 2f;
            List<String> indicators = column.indicators();
            for (int j = 0; j < indicators.size(); j++) {
                String label = indicators.get(j);
                float chipW = GraphMetrics.indicatorChipWidth(label, d);
                int chipColor = palette.indicatorColor(label, column);
                rect.set(chipX, chipY, chipX + chipW, chipY + indicatorH);
                fillPaint.setColor(ColorUtils.setAlphaComponent(chipColor, 52));
                canvas.drawRoundRect(rect, indicatorH / 2f, indicatorH / 2f, fillPaint);
                textPaint.setTextAlign(Paint.Align.CENTER);
                textPaint.setTypeface(boldTypeface);
                textPaint.setTextSize(GraphMetrics.INDICATOR_TEXT_SP * d);
                textPaint.setColor(chipColor);
                canvas.drawText(label, chipX + chipW / 2f,
                        chipY + indicatorH * 0.72f, textPaint);
                chipX += chipW + GraphMetrics.dp(GraphMetrics.INDICATOR_GAP_DP, d);
            }
        }
        String overflow = GraphMetrics.overflowLabel(node);
        if (overflow != null) {
            drawMutedRow(canvas, box, overflow, columns.size(), headerH, rowH, padH, d);
        } else if (node.columns.isEmpty()) {
            drawMutedRow(canvas, box, "No columns", 0, headerH, rowH, padH, d);
        }
    }

    private void drawRecordRows(Canvas canvas, NodeBox box, SchemaNode node, float d,
                                float headerH, float rowH, float padH) {
        float maxLabel = GraphMetrics.recordLabelWidth(node, d);
        float gap = GraphMetrics.dp(GraphMetrics.COLUMN_GAP_DP, d);
        float valueX = box.left() + padH + maxLabel + gap;
        List<SchemaColumn> columns = GraphMetrics.displayColumns(node);
        for (int i = 0; i < columns.size(); i++) {
            SchemaColumn column = columns.get(i);
            float rowTop = box.y + headerH + i * rowH;
            float rowBaseline = rowTop + rowH * 0.68f;
            textPaint.setTextAlign(Paint.Align.LEFT);
            textPaint.setTypeface(regularTypeface);
            textPaint.setTextSize(GraphMetrics.COLUMN_TEXT_SP * d);
            textPaint.setColor(palette.muted);
            canvas.drawText(column.name, box.left() + padH, rowBaseline, textPaint);
            textPaint.setTextSize(GraphMetrics.RECORD_VALUE_TEXT_SP * d);
            textPaint.setColor(palette.text);
            canvas.drawText(GraphMetrics.cardValue(column), valueX, rowBaseline, textPaint);
        }
        String overflow = GraphMetrics.overflowLabel(node);
        if (overflow != null) {
            drawMutedRow(canvas, box, overflow, columns.size(), headerH, rowH, padH, d);
        } else if (node.columns.isEmpty()) {
            drawMutedRow(canvas, box, "No columns", 0, headerH, rowH, padH, d);
        }
    }

    private void drawMutedRow(Canvas canvas, NodeBox box, String label, int rowIndex,
                              float headerH, float rowH, float padH, float d) {
        float rowTop = box.y + headerH + rowIndex * rowH;
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTypeface(regularTypeface);
        textPaint.setTextSize(GraphMetrics.COLUMN_TEXT_SP * d);
        textPaint.setColor(palette.muted);
        canvas.drawText(label, box.left() + padH, rowTop + rowH * 0.68f, textPaint);
    }

    private void ensureDash(float d) {
        if (dashEffect == null || Math.abs(dashDensity - d) > 0.001f) {
            dashDensity = d;
            dashEffect = new DashPathEffect(new float[]{6f * d, 5f * d}, 0f);
        }
    }

    private float density() {
        return layout == null || layout.density <= 0f
                ? getResources().getDisplayMetrics().density : layout.density;
    }

    private void selectNodeAt(float screenX, float screenY) {
        if (layout == null) return;
        float contentX = (screenX - tx) / scale;
        float contentY = (screenY - ty) / scale;
        SchemaNode hit = null;
        for (NodeBox box : layout.boxes) {
            if (box.containsPoint(contentX, contentY)) {
                hit = box.node;
                break;
            }
        }
        selectedName = hit == null ? null : hit.name;
        invalidate();
        if (tapListener != null) tapListener.onNodeTap(hit);
    }

    private final class ScaleListener extends ScaleGestureDetector.SimpleOnScaleGestureListener {
        @Override
        public boolean onScale(ScaleGestureDetector detector) {
            zoomAround(detector.getFocusX(), detector.getFocusY(), detector.getScaleFactor());
            return true;
        }
    }

    private final class GestureListener extends GestureDetector.SimpleOnGestureListener {
        @Override
        public boolean onDown(MotionEvent e) {
            return true;
        }

        @Override
        public boolean onScroll(MotionEvent e1, MotionEvent e2, float distanceX, float distanceY) {
            if (scaleDetector.isInProgress()) return false;
            tx -= distanceX;
            ty -= distanceY;
            atFit = false;
            invalidate();
            return true;
        }

        @Override
        public boolean onSingleTapConfirmed(MotionEvent e) {
            performClick();
            selectNodeAt(e.getX(), e.getY());
            return true;
        }

        @Override
        public boolean onDoubleTap(MotionEvent e) {
            if (atFit) {
                zoomAround(e.getX(), e.getY(), DOUBLE_TAP_ZOOM);
            } else {
                fit();
            }
            return true;
        }
    }
}
