package io.github.abdurazaaqmohammed.feature.re.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.re.cfg.CfgGraph;

/**
 * Read-only control-flow graph canvas. Nodes are laid out in layers; edges use
 * straight or curved paths and closed loops are dashed. Pan, pinch-zoom and tap
 * work without a third-party graph dependency.
 */
public final class CfgView extends View {

    public interface OnNodeSelected {
        void onNodeSelected(CfgGraph.Node node);
    }

    private static final float NODE_W_DP = 148f;
    private static final float NODE_H_DP = 46f;
    private static final float GAP_X_DP = 58f;
    private static final float GAP_Y_DP = 16f;

    private final float density;
    private final float scaledDensity;
    private final float nodeW;
    private final float nodeH;
    private final float gapX;
    private final float gapY;
    private final int nodeFillColor;

    private final Paint nodePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint nodeText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint backEdgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bgPaint = new Paint();
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private final Map<CfgGraph.Node, RectF> boxes = new HashMap<>();
    private final List<CfgGraph.Node> nodes = new ArrayList<>();

    private CfgGraph graph;
    private OnNodeSelected listener;
    private float scale = 1f;
    private float offsetX;
    private float offsetY;
    private float contentW;
    private float contentH;
    private float lastX;
    private float lastY;
    private CfgGraph.Node selected;

    private final ScaleGestureDetector scaleDetector;
    private final GestureDetector tapDetector;

    public CfgView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        scaledDensity = getResources().getDisplayMetrics().scaledDensity;
        nodeW = NODE_W_DP * density;
        nodeH = NODE_H_DP * density;
        gapX = GAP_X_DP * density;
        gapY = GAP_Y_DP * density;
        setFocusable(true);
        setContentDescription(getContext().getString(R.string.native_re_cfg_description));
        int bg = MaterialColors.getColor(this, android.R.attr.colorBackground, 0xFF121212);
        int surface = MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurface,
                bg);
        nodeFillColor = surface;
        int onSurface = MaterialColors.getColor(this, android.R.attr.textColorPrimary, 0xFFFFFFFF);
        int secondary = MaterialColors.getColor(this, android.R.attr.textColorSecondary, 0xFF9E9E9E);
        int outline = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutline,
                0xFF6B7280);
        int primary = MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary,
                0xFF22C55E);
        bgPaint.setColor(bg);
        nodePaint.setColor(surface);
        nodePaint.setStyle(Paint.Style.FILL);
        nodeText.setColor(onSurface);
        nodeText.setTextSize(11f * scaledDensity);
        nodeText.setTypeface(android.graphics.Typeface.MONOSPACE);
        subText.setColor(secondary);
        subText.setTextSize(8.5f * scaledDensity);
        subText.setTypeface(android.graphics.Typeface.MONOSPACE);
        edgePaint.setColor(outline);
        edgePaint.setStyle(Paint.Style.STROKE);
        edgePaint.setStrokeWidth(1.4f);
        backEdgePaint.setColor(primary);
        backEdgePaint.setStyle(Paint.Style.STROKE);
        backEdgePaint.setStrokeWidth(1.6f);
        backEdgePaint.setPathEffect(new DashPathEffect(new float[]{6f, 4f}, 0f));
        labelPaint.setColor(secondary);
        labelPaint.setTextSize(8f * scaledDensity);

        scaleDetector = new ScaleGestureDetector(context,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override
                    public boolean onScale(ScaleGestureDetector detector) {
                        float factor = detector.getScaleFactor();
                        float next = Math.max(0.25f, Math.min(3.5f, scale * factor));
                        float focusX = detector.getFocusX();
                        float focusY = detector.getFocusY();
                        offsetX = focusX - (focusX - offsetX) * (next / scale);
                        offsetY = focusY - (focusY - offsetY) * (next / scale);
                        scale = next;
                        invalidate();
                        return true;
                    }
                });
        tapDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onSingleTapUp(MotionEvent e) {
                selectAt(e.getX(), e.getY());
                return true;
            }

            @Override
            public boolean onDown(MotionEvent e) {
                return true;
            }
        });
    }

    public void setGraph(CfgGraph graph) {
        this.graph = graph;
        nodes.clear();
        boxes.clear();
        selected = null;
        if (graph != null) nodes.addAll(graph.nodes);
        layoutNodes();
        fit();
        invalidate();
    }

    public void setOnNodeSelected(OnNodeSelected listener) {
        this.listener = listener;
    }

    public CfgGraph.Node selectedNode() {
        return selected;
    }

    public void selectNode(CfgGraph.Node node) {
        selected = node;
        invalidate();
    }

    private void layoutNodes() {
        boxes.clear();
        if (nodes.isEmpty()) {
            contentW = 0;
            contentH = 0;
            return;
        }
        int maxLayer = 0;
        Map<Integer, Integer> countPerLayer = new HashMap<>();
        for (CfgGraph.Node node : nodes) {
            maxLayer = Math.max(maxLayer, node.layer);
            Integer n = countPerLayer.get(node.layer);
            countPerLayer.put(node.layer, n == null ? 1 : n + 1);
        }
        int maxRows = 1;
        for (Integer count : countPerLayer.values()) maxRows = Math.max(maxRows, count);
        contentW = (maxLayer + 1) * (nodeW + gapX) - gapX;
        contentH = maxRows * (nodeH + gapY) - gapY;
        int[] used = new int[maxLayer + 1];
        for (CfgGraph.Node node : nodes) {
            int layer = Math.max(0, Math.min(maxLayer, node.layer));
            int row = used[layer]++;
            float x = layer * (nodeW + gapX);
            float y = row * (nodeH + gapY);
            boxes.put(node, new RectF(x, y, x + nodeW, y + nodeH));
        }
    }

    public void fit() {
        if (getWidth() == 0 || getHeight() == 0 || contentW <= 0 || contentH <= 0) return;
        float sx = (getWidth() - 24f) / contentW;
        float sy = (getHeight() - 24f) / contentH;
        // Keep block text legible on high-density screens: fitting the whole
        // graph is allowed to overflow horizontally, panning covers the rest.
        scale = Math.max(0.5f * density, Math.min(1.4f, Math.min(sx, sy)));
        offsetX = contentW * scale <= getWidth() - 24f
                ? (getWidth() - contentW * scale) / 2f
                : 12f * density;
        offsetY = Math.max(12f, (getHeight() - contentH * scale) / 2f);
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        fit();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawColor(bgPaint.getColor());
        if (graph == null || nodes.isEmpty()) {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(subText.getColor());
            p.setTextSize(12f);
            canvas.drawText(getContext().getString(R.string.native_re_cfg_empty), 24f, 40f, p);
            return;
        }
        canvas.save();
        canvas.translate(offsetX, offsetY);
        canvas.scale(scale, scale);

        for (CfgGraph.Node node : nodes) {
            RectF from = boxes.get(node);
            if (from == null) continue;
            for (CfgGraph.Edge edge : node.outgoing) {
                RectF to = boxes.get(edge.to);
                if (to == null) continue;
                drawEdge(canvas, from, to, edge);
            }
        }
        for (CfgGraph.Node node : nodes) {
            RectF box = boxes.get(node);
            if (box == null) continue;
            boolean isSelected = node == selected;
            nodePaint.setStyle(Paint.Style.FILL);
            nodePaint.setColor(isSelected ? blend(nodeFillColor, 0xFF22C55E, 0.35f)
                    : nodeFillColor);
            canvas.drawRoundRect(box, 6f, 6f, nodePaint);
            nodePaint.setStyle(Paint.Style.STROKE);
            nodePaint.setStrokeWidth(isSelected ? 2f : 1f);
            nodePaint.setColor(isSelected ? 0xFF22C55E : 0xFF4B5563);
            canvas.drawRoundRect(box, 6f, 6f, nodePaint);
            nodePaint.setStyle(Paint.Style.FILL);
            nodePaint.setColor(nodeFillColor);
            nodePaint.setStrokeWidth(1f);

            String label = node.label();
            canvas.drawText(label, box.left + 7f * density, box.top + 17f * density, nodeText);
            String first = node.instructions.isEmpty() ? ""
                    : node.instructions.get(0).text.replace('\t', ' ');
            if (first.length() > 26) first = first.substring(0, 25) + "\u2026";
            canvas.drawText(first, box.left + 7f * density, box.top + 31f * density, subText);
            String meta = getContext().getString(R.string.native_re_cfg_insn_meta,
                    node.instructions.size())
                    + (node.reachable ? ""
                            : getContext().getString(R.string.native_re_cfg_unreachable_suffix));
            canvas.drawText(meta, box.left + 7f * density, box.top + 43f * density, subText);
        }
        canvas.restore();

        String summary = getContext().getString(R.string.native_re_cfg_summary,
                graph.nodes.size(), graph.edgeCount(), graph.backEdgeCount)
                + (graph.truncated
                        ? getContext().getString(R.string.native_re_cfg_capped_short_suffix)
                        : "");
        labelPaint.setTextSize(9f * scaledDensity);
        canvas.drawText(summary, 12f, getHeight() - 10f, labelPaint);
    }

    private void drawEdge(Canvas canvas, RectF from, RectF to, CfgGraph.Edge edge) {
        Paint paint = edge.back ? backEdgePaint : edgePaint;
        float startX = from.centerX();
        float startY = from.bottom;
        float endX = to.centerX();
        float endY = to.top;
        if (to.top < from.top) {
            startY = from.top;
            endY = to.bottom;
        } else if (Math.abs(to.left - from.left) < 2f && to.top > from.bottom) {
            endY = to.top;
        }
        path.reset();
        path.moveTo(startX, startY);
        if (Math.abs(startX - endX) < 4f) {
            path.lineTo(endX, endY);
        } else {
            float midY = (startY + endY) / 2f;
            path.cubicTo(startX, midY, endX, midY, endX, endY);
        }
        canvas.drawPath(path, paint);
        drawArrow(canvas, endX, endY, startY > endY ? -1 : 1, paint);
        if (edge.kind == CfgGraph.EdgeKind.TRUE || edge.kind == CfgGraph.EdgeKind.FALSE) {
            String label = edge.kind == CfgGraph.EdgeKind.TRUE ? "T" : "F";
            canvas.drawText(label, (startX + endX) / 2f + 3f, (startY + endY) / 2f, labelPaint);
        }
    }

    private void drawArrow(Canvas canvas, float x, float y, int direction, Paint paint) {
        float size = 5f * density;
        path.reset();
        path.moveTo(x, y);
        path.lineTo(x - size, y - direction * size * 1.5f);
        path.lineTo(x + size, y - direction * size * 1.5f);
        path.close();
        Paint fill = new Paint(paint);
        fill.setStyle(Paint.Style.FILL);
        canvas.drawPath(path, fill);
    }

    private void selectAt(float screenX, float screenY) {
        if (nodes.isEmpty()) return;
        float x = (screenX - offsetX) / scale;
        float y = (screenY - offsetY) / scale;
        for (CfgGraph.Node node : nodes) {
            RectF box = boxes.get(node);
            if (box != null && box.contains(x, y)) {
                selected = node;
                if (listener != null) listener.onNodeSelected(node);
                invalidate();
                return;
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        scaleDetector.onTouchEvent(event);
        tapDetector.onTouchEvent(event);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastX = event.getX();
                lastY = event.getY();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!scaleDetector.isInProgress()) {
                    offsetX += event.getX() - lastX;
                    offsetY += event.getY() - lastY;
                    lastX = event.getX();
                    lastY = event.getY();
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                performClick();
                return true;
            default:
                return true;
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    private static int blend(int a, int b, float ratio) {
        float inverse = 1f - ratio;
        int r = (int) (Color.red(a) * inverse + Color.red(b) * ratio);
        int g = (int) (Color.green(a) * inverse + Color.green(b) * ratio);
        int bl = (int) (Color.blue(a) * inverse + Color.blue(b) * ratio);
        return Color.rgb(r, g, bl);
    }

    /** Localized one-line block text for the detail strip. */
    public static String describeBlock(Context context, CfgGraph.Node node) {
        if (node == null) return "";
        StringBuilder sb = new StringBuilder(256);
        sb.append(context.getString(R.string.native_re_cfg_block_detail, node.label(),
                node.start, node.instructions.size()));
        if (!node.reachable) {
            sb.append(context.getString(R.string.native_re_cfg_unreachable_suffix));
        }
        for (io.github.abdurazaaqmohammed.feature.re.disasm.DisasmInsn insn : node.instructions) {
            sb.append('\n').append(String.format(Locale.US, "%08x  ", insn.address))
                    .append(insn.text.replace('\t', ' '));
        }
        return sb.toString();
    }

    /** One-line block text for the detail strip. */
    public static String describeBlock(CfgGraph.Node node) {
        if (node == null) return "";
        StringBuilder sb = new StringBuilder(256);
        sb.append(String.format(Locale.US, "%s · 0x%x · %d instructions",
                node.label(), node.start, node.instructions.size()));
        if (!node.reachable) sb.append(" · unreachable");
        for (io.github.abdurazaaqmohammed.feature.re.disasm.DisasmInsn insn : node.instructions) {
            sb.append('\n').append(String.format(Locale.US, "%08x  ", insn.address))
                    .append(insn.text.replace('\t', ' '));
        }
        return sb.toString();
    }
}
