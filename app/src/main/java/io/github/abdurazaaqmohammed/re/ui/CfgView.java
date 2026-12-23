package io.github.abdurazaaqmohammed.re.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.widget.OverScroller;

import com.google.android.material.color.MaterialColors;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.re.cfg.CfgGraph;

/**
 * Mobile-optimized, top-to-bottom Sugiyama layered control-flow graph canvas.
 * Supports barycenter crossing reduction, centered vertical layers, outer-gutter
 * loop back-edge routing, color-coded True/False branches, interactive path
 * highlighting, smooth pinch-zoom, double-tap zoom, fling panning, and
 * tap-to-fullscreen expansion without third-party dependencies.
 */
public final class CfgView extends View {

    public interface OnNodeSelected {
        void onNodeSelected(CfgGraph.Node node);
    }

    public interface OnExpandRequested {
        void onExpandRequested();
    }

    private static final float NODE_W_DP = 176f;
    private static final float NODE_H_FULL_DP = 76f;
    private static final float NODE_H_COMPACT_DP = 54f;
    private static final float GAP_X_DP = 28f;
    private static final float GAP_Y_DP = 46f;
    private static final float GUTTER_STEP_DP = 16f;
    private static final float CORNER_DP = 10f;
    private static final float HEADER_H_DP = 22f;

    // Color palette matching modern dark/light mobile CFG design
    private static final int COLOR_TRUE = 0xFF22C55E;     // Emerald green
    private static final int COLOR_FALSE = 0xFFEF4444;    // Coral red
    private static final int COLOR_LOOP = 0xFFA855F7;     // Purple loop edge
    private static final int COLOR_NORMAL = 0xFF38BDF8;   // Cyan/sky flow edge
    private static final int COLOR_ENTRY = 0xFF22C55E;    // Entry block accent
    private static final int COLOR_EXIT = 0xFFF59E0B;     // Exit block accent

    private final float density;
    private final float scaledDensity;
    private final float nodeW;
    private float nodeH;
    private final float gapX;
    private final float gapY;
    private final float gutterStep;
    private final float cornerRadius;
    private final float headerH;

    private final int bgColor;
    private final int nodeFillColor;
    private final int nodeHeaderBg;
    private final int nodeBorderColor;
    private final int primaryColor;
    private final int onSurfaceColor;
    private final int secondaryColor;
    private final int defaultEdgeColor;

    private final Paint bgPaint = new Paint();
    private final Paint nodePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint headerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint nodeTitlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint insnPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint metaPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint loopEdgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint summaryPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Path path = new Path();
    private final Path headerClip = new Path();
    private final RectF tempRect = new RectF();
    private final Map<CfgGraph.Node, RectF> boxes = new HashMap<>();
    private final Map<CfgGraph.Edge, Integer> backEdgeTrack = new HashMap<>();
    private final Map<CfgGraph.Node, List<CfgGraph.Node>> incomingMap = new HashMap<>();
    private final List<CfgGraph.Node> nodes = new ArrayList<>();

    private CfgGraph graph;
    private OnNodeSelected listener;
    private OnExpandRequested expandListener;
    private boolean previewMode = false;

    private float scale = 1f;
    private float fitScale = 1f;
    private float offsetX;
    private float offsetY;
    private float minX;
    private float minY;
    private float maxX;
    private float maxY;
    private CfgGraph.Node selected;

    private final OverScroller scroller;
    private final ScaleGestureDetector scaleDetector;
    private final GestureDetector gestureDetector;

    public CfgView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        scaledDensity = getResources().getDisplayMetrics().scaledDensity;
        nodeW = NODE_W_DP * density;
        nodeH = NODE_H_FULL_DP * density;
        gapX = GAP_X_DP * density;
        gapY = GAP_Y_DP * density;
        gutterStep = GUTTER_STEP_DP * density;
        cornerRadius = CORNER_DP * density;
        headerH = HEADER_H_DP * density;

        setFocusable(true);
        setContentDescription(getContext().getString(R.string.native_re_cfg_description));

        bgColor = MaterialColors.getColor(this, android.R.attr.colorBackground, 0xFF0F1117);
        nodeFillColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurface, 0xFF1A1D26);
        nodeHeaderBg = blend(nodeFillColor, 0xFFFFFFFF, 0.06f);
        nodeBorderColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutline, 0xFF3A4152);
        primaryColor = MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary, COLOR_TRUE);
        onSurfaceColor = MaterialColors.getColor(this, android.R.attr.textColorPrimary, 0xFFF1F5F9);
        secondaryColor = MaterialColors.getColor(this, android.R.attr.textColorSecondary, 0xFF94A3B8);
        defaultEdgeColor = blend(secondaryColor, COLOR_NORMAL, 0.45f);

        bgPaint.setColor(bgColor);

        shadowPaint.setColor(0x33000000);
        shadowPaint.setStyle(Paint.Style.FILL);

        nodePaint.setColor(nodeFillColor);
        nodePaint.setStyle(Paint.Style.FILL);

        headerPaint.setColor(nodeHeaderBg);
        headerPaint.setStyle(Paint.Style.FILL);

        borderPaint.setColor(nodeBorderColor);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(1.2f * density);

        nodeTitlePaint.setColor(onSurfaceColor);
        nodeTitlePaint.setTextSize(11f * scaledDensity);
        nodeTitlePaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));

        insnPaint.setColor(blend(onSurfaceColor, secondaryColor, 0.25f));
        insnPaint.setTextSize(9.5f * scaledDensity);
        insnPaint.setTypeface(Typeface.MONOSPACE);

        metaPaint.setColor(secondaryColor);
        metaPaint.setTextSize(8.5f * scaledDensity);
        metaPaint.setTypeface(Typeface.MONOSPACE);

        edgePaint.setColor(defaultEdgeColor);
        edgePaint.setStyle(Paint.Style.STROKE);
        edgePaint.setStrokeWidth(1.8f * density);
        edgePaint.setStrokeCap(Paint.Cap.ROUND);
        edgePaint.setStrokeJoin(Paint.Join.ROUND);

        loopEdgePaint.setColor(COLOR_LOOP);
        loopEdgePaint.setStyle(Paint.Style.STROKE);
        loopEdgePaint.setStrokeWidth(1.8f * density);
        loopEdgePaint.setStrokeCap(Paint.Cap.ROUND);
        loopEdgePaint.setStrokeJoin(Paint.Join.ROUND);
        loopEdgePaint.setPathEffect(new DashPathEffect(new float[]{6f * density, 4f * density}, 0f));

        arrowPaint.setStyle(Paint.Style.FILL);

        pillBgPaint.setStyle(Paint.Style.FILL);
        pillTextPaint.setColor(0xFFFFFFFF);
        pillTextPaint.setTextSize(8.5f * scaledDensity);
        pillTextPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        pillTextPaint.setTextAlign(Paint.Align.CENTER);

        summaryPaint.setColor(secondaryColor);
        summaryPaint.setTextSize(9.5f * scaledDensity);

        scroller = new OverScroller(context);

        scaleDetector = new ScaleGestureDetector(context,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override
                    public boolean onScale(ScaleGestureDetector detector) {
                        if (previewMode) return false;
                        scroller.forceFinished(true);
                        float factor = detector.getScaleFactor();
                        float next = Math.max(0.2f, Math.min(4.0f, scale * factor));
                        float focusX = detector.getFocusX();
                        float focusY = detector.getFocusY();
                        offsetX = focusX - (focusX - offsetX) * (next / scale);
                        offsetY = focusY - (focusY - offsetY) * (next / scale);
                        scale = next;
                        invalidate();
                        return true;
                    }
                });

        gestureDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                scroller.forceFinished(true);
                return true;
            }

            @Override
            public boolean onScroll(MotionEvent e1, MotionEvent e2, float dx, float dy) {
                if (previewMode || scaleDetector.isInProgress()) return false;
                offsetX -= dx;
                offsetY -= dy;
                invalidate();
                return true;
            }

            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
                if (previewMode || scaleDetector.isInProgress()) return false;
                scroller.fling(
                        Math.round(offsetX), Math.round(offsetY),
                        Math.round(vx), Math.round(vy),
                        Integer.MIN_VALUE / 4, Integer.MAX_VALUE / 4,
                        Integer.MIN_VALUE / 4, Integer.MAX_VALUE / 4);
                postInvalidateOnAnimation();
                return true;
            }

            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                if (previewMode) {
                    if (expandListener != null) expandListener.onExpandRequested();
                    return true;
                }
                boolean hit = selectAt(e.getX(), e.getY());
                if (!hit && expandListener != null) {
                    expandListener.onExpandRequested();
                }
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                if (previewMode) {
                    if (expandListener != null) expandListener.onExpandRequested();
                    return true;
                }
                if (Math.abs(scale - fitScale) < 0.08f && fitScale < 0.92f) {
                    // Zoom in smoothly to legible 1.0x centered at tap point
                    float target = 1.0f;
                    offsetX = e.getX() - (e.getX() - offsetX) * (target / scale);
                    offsetY = e.getY() - (e.getY() - offsetY) * (target / scale);
                    scale = target;
                    invalidate();
                } else {
                    fit();
                }
                return true;
            }
        });
    }

    public void setGraph(CfgGraph graph) {
        this.graph = graph;
        nodes.clear();
        boxes.clear();
        backEdgeTrack.clear();
        incomingMap.clear();
        selected = null;
        if (graph != null) {
            nodes.addAll(graph.nodes);
            for (CfgGraph.Node n : nodes) incomingMap.put(n, new ArrayList<>());
            for (CfgGraph.Node n : nodes) {
                for (CfgGraph.Edge e : n.outgoing) {
                    List<CfgGraph.Node> inc = incomingMap.get(e.to);
                    if (inc != null) inc.add(n);
                }
            }
        }
        nodeH = (nodes.size() > 60 ? NODE_H_COMPACT_DP : NODE_H_FULL_DP) * density;
        layoutNodesTopToBottom();
        fit();
        invalidate();
    }

    public void setPreviewMode(boolean preview) {
        this.previewMode = preview;
        invalidate();
    }

    public void setOnNodeSelected(OnNodeSelected listener) {
        this.listener = listener;
    }

    public void setOnExpandRequested(OnExpandRequested listener) {
        this.expandListener = listener;
    }

    public CfgGraph.Node selectedNode() {
        return selected;
    }

    public void selectNode(CfgGraph.Node node) {
        selected = node;
        invalidate();
    }

    /**
     * Vertical top-to-bottom Sugiyama layered layout:
     * 1. Bucket nodes by topological layer (top -> bottom along Y axis).
     * 2. Run 2 barycenter sweeps (down then up) to reduce edge crossings.
     * 3. Center every layer horizontally around X = 0 for clean mobile balance.
     * 4. Assign outer left/right gutter tracks for back edges (loops).
     */
    private void layoutNodesTopToBottom() {
        boxes.clear();
        backEdgeTrack.clear();
        if (nodes.isEmpty()) {
            minX = minY = maxX = maxY = 0;
            return;
        }

        int maxLayer = 0;
        for (CfgGraph.Node n : nodes) {
            if (n.layer > maxLayer) maxLayer = n.layer;
        }

        List<List<CfgGraph.Node>> layers = new ArrayList<>(maxLayer + 1);
        for (int i = 0; i <= maxLayer; i++) layers.add(new ArrayList<>());
        for (CfgGraph.Node n : nodes) {
            int l = Math.max(0, Math.min(maxLayer, n.layer));
            layers.get(l).add(n);
        }

        // Initial deterministic ordering by address inside each layer
        for (List<CfgGraph.Node> layer : layers) {
            Collections.sort(layer, Comparator.comparingLong(n -> n.start));
        }

        // Two barycenter crossing-reduction sweeps (top-down, bottom-up)
        Map<CfgGraph.Node, Integer> orderIdx = new HashMap<>();
        for (int sweep = 0; sweep < 2; sweep++) {
            orderIdx.clear();
            for (List<CfgGraph.Node> layer : layers) {
                for (int i = 0; i < layer.size(); i++) orderIdx.put(layer.get(i), i);
            }
            // Downward sweep using predecessors
            for (int l = 1; l <= maxLayer; l++) {
                sortByBarycenter(layers.get(l), orderIdx, true);
                for (int i = 0; i < layers.get(l).size(); i++) orderIdx.put(layers.get(l).get(i), i);
            }
            // Upward sweep using successors
            for (int l = maxLayer - 1; l >= 0; l--) {
                sortByBarycenter(layers.get(l), orderIdx, false);
                for (int i = 0; i < layers.get(l).size(); i++) orderIdx.put(layers.get(l).get(i), i);
            }
        }

        // Assign centered (x, y) coordinates flowing TOP -> BOTTOM
        minX = Float.MAX_VALUE;
        minY = 0f;
        maxX = -Float.MAX_VALUE;
        maxY = 0f;

        float currentY = 0f;
        for (int l = 0; l <= maxLayer; l++) {
            List<CfgGraph.Node> layer = layers.get(l);
            if (layer.isEmpty()) continue;
            float rowWidth = layer.size() * nodeW + Math.max(0, layer.size() - 1) * gapX;
            float startX = -rowWidth / 2f;
            for (int i = 0; i < layer.size(); i++) {
                CfgGraph.Node node = layer.get(i);
                node.orderInLayer = i;
                float x = startX + i * (nodeW + gapX);
                RectF box = new RectF(x, currentY, x + nodeW, currentY + nodeH);
                boxes.put(node, box);
                if (box.left < minX) minX = box.left;
                if (box.right > maxX) maxX = box.right;
                if (box.bottom > maxY) maxY = box.bottom;
            }
            currentY += nodeH + gapY;
        }

        // Assign gutter tracks for loop back-edges so they route cleanly around outer margins
        int leftTrack = 0;
        int rightTrack = 0;
        for (CfgGraph.Node node : nodes) {
            RectF from = boxes.get(node);
            if (from == null) continue;
            for (CfgGraph.Edge e : node.outgoing) {
                if (!e.back) continue;
                boolean goRight = from.centerX() >= 0f;
                int track = goRight ? ++rightTrack : -(++leftTrack);
                backEdgeTrack.put(e, track);
            }
        }
        if (leftTrack > 0) minX -= (leftTrack + 1) * gutterStep;
        if (rightTrack > 0) maxX += (rightTrack + 1) * gutterStep;
        minY -= 12f * density;
        maxY += 16f * density;
    }

    private void sortByBarycenter(List<CfgGraph.Node> layer,
                                  Map<CfgGraph.Node, Integer> orderIdx,
                                  boolean useIncoming) {
        if (layer.size() <= 1) return;
        Map<CfgGraph.Node, Float> weights = new HashMap<>(layer.size());
        for (int i = 0; i < layer.size(); i++) {
            CfgGraph.Node n = layer.get(i);
            float sum = 0f;
            int cnt = 0;
            if (useIncoming) {
                List<CfgGraph.Node> inc = incomingMap.get(n);
                if (inc != null) {
                    for (CfgGraph.Node p : inc) {
                        Integer idx = orderIdx.get(p);
                        if (idx != null && p.layer < n.layer) {
                            sum += idx;
                            cnt++;
                        }
                    }
                }
            } else {
                for (CfgGraph.Edge e : n.outgoing) {
                    if (e.back) continue;
                    Integer idx = orderIdx.get(e.to);
                    if (idx != null && e.to.layer > n.layer) {
                        sum += idx;
                        cnt++;
                    }
                }
            }
            weights.put(n, cnt > 0 ? sum / cnt : i);
        }
        Collections.sort(layer, (a, b) -> Float.compare(weights.get(a), weights.get(b)));
    }

    public void fit() {
        float w = getWidth();
        float h = getHeight();
        float cw = maxX - minX;
        float ch = maxY - minY;
        if (w <= 0 || h <= 0 || cw <= 0 || ch <= 0) return;

        float pad = (previewMode ? 12f : 20f) * density;
        float sx = (w - pad * 2f) / cw;
        float sy = (h - pad * 2f) / ch;
        float ideal = Math.min(sx, sy);
        if (previewMode) {
            scale = Math.max(0.28f, Math.min(1.05f, ideal));
        } else {
            scale = Math.max(0.32f, Math.min(1.15f, ideal));
        }
        fitScale = scale;

        float scaledW = cw * scale;
        float scaledH = ch * scale;
        offsetX = (w - scaledW) / 2f - minX * scale;
        // Anchor top-to-bottom graphs near the top when taller than viewport
        offsetY = scaledH < h - pad * 2f
                ? (h - scaledH) / 2f - minY * scale
                : pad - minY * scale;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        fit();
    }

    @Override
    public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            offsetX = scroller.getCurrX();
            offsetY = scroller.getCurrY();
            postInvalidateOnAnimation();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawColor(bgColor);
        if (graph == null || nodes.isEmpty()) {
            summaryPaint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(getContext().getString(R.string.native_re_cfg_empty),
                    getWidth() / 2f, getHeight() / 2f, summaryPaint);
            summaryPaint.setTextAlign(Paint.Align.LEFT);
            return;
        }

        // Compute connected set when a node is selected for crisp path highlighting
        Set<CfgGraph.Node> connected = null;
        if (selected != null) {
            connected = new HashSet<>();
            connected.add(selected);
            for (CfgGraph.Edge e : selected.outgoing) connected.add(e.to);
            List<CfgGraph.Node> inc = incomingMap.get(selected);
            if (inc != null) connected.addAll(inc);
        }

        canvas.save();
        canvas.translate(offsetX, offsetY);
        canvas.scale(scale, scale);

        // Pass 1: Draw all edges beneath nodes
        for (CfgGraph.Node node : nodes) {
            RectF from = boxes.get(node);
            if (from == null) continue;
            for (CfgGraph.Edge edge : node.outgoing) {
                RectF to = boxes.get(edge.to);
                if (to == null) continue;
                boolean highlighted = selected == null
                        || node == selected
                        || edge.to == selected;
                drawEdge(canvas, from, to, edge, highlighted);
            }
        }

        // Pass 2: Draw styled vertical node cards
        boolean showTwoInsns = nodeH >= NODE_H_FULL_DP * density * 0.9f;
        for (CfgGraph.Node node : nodes) {
            RectF box = boxes.get(node);
            if (box == null) continue;
            boolean isSelected = node == selected;
            boolean isDimmed = connected != null && !connected.contains(node);
            drawNodeCard(canvas, node, box, isSelected, isDimmed, showTwoInsns);
        }

        canvas.restore();

        if (!previewMode) {
            String summary = getContext().getString(R.string.native_re_cfg_summary,
                    graph.nodes.size(), graph.edgeCount(), graph.backEdgeCount)
                    + (graph.truncated
                    ? getContext().getString(R.string.native_re_cfg_capped_short_suffix)
                    : "");
            canvas.drawText(summary, 14f * density, getHeight() - 12f * density, summaryPaint);
        }
    }

    private void drawNodeCard(Canvas canvas, CfgGraph.Node node, RectF box,
                              boolean isSelected, boolean isDimmed, boolean showTwoInsns) {
        int alpha = isDimmed ? 90 : 255;
        boolean isEntry = graph != null && node == graph.entry;
        boolean isExit = node.outgoing.isEmpty();

        int accent = isSelected ? COLOR_TRUE
                : (isEntry ? COLOR_ENTRY
                : (isExit ? COLOR_EXIT
                : (!node.reachable ? COLOR_FALSE : COLOR_NORMAL)));

        // Subtle drop shadow
        tempRect.set(box.left, box.top + 2f * density, box.right, box.bottom + 2.5f * density);
        shadowPaint.setAlpha(isDimmed ? 16 : 55);
        canvas.drawRoundRect(tempRect, cornerRadius, cornerRadius, shadowPaint);

        // Card fill
        nodePaint.setColor(isSelected ? blend(nodeFillColor, COLOR_TRUE, 0.22f) : nodeFillColor);
        nodePaint.setAlpha(alpha);
        canvas.drawRoundRect(box, cornerRadius, cornerRadius, nodePaint);

        // Header band (top rounded corners only via clip)
        canvas.save();
        headerClip.reset();
        headerClip.addRoundRect(box, cornerRadius, cornerRadius, Path.Direction.CW);
        canvas.clipPath(headerClip);
        headerPaint.setColor(blend(nodeFillColor, accent, isSelected ? 0.30f : 0.14f));
        headerPaint.setAlpha(alpha);
        canvas.drawRect(box.left, box.top, box.right, box.top + headerH, headerPaint);
        // Left vertical accent stripe
        headerPaint.setColor(accent);
        headerPaint.setAlpha(alpha);
        canvas.drawRect(box.left, box.top, box.left + 3.5f * density, box.bottom, headerPaint);
        canvas.restore();

        // Border
        borderPaint.setColor(isSelected ? COLOR_TRUE : blend(nodeBorderColor, accent, 0.35f));
        borderPaint.setStrokeWidth((isSelected ? 2.2f : 1.1f) * density);
        borderPaint.setAlpha(alpha);
        canvas.drawRoundRect(box, cornerRadius, cornerRadius, borderPaint);

        // Header text: block label + instruction count badge
        float tx = box.left + 10f * density;
        nodeTitlePaint.setColor(onSurfaceColor);
        nodeTitlePaint.setAlpha(alpha);
        canvas.drawText(node.label(), tx, box.top + 15f * density, nodeTitlePaint);

        String countTag = node.instructions.size() + "i";
        metaPaint.setColor(accent);
        metaPaint.setAlpha(alpha);
        metaPaint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(countTag, box.right - 8f * density, box.top + 14.5f * density, metaPaint);
        metaPaint.setTextAlign(Paint.Align.LEFT);

        // Instruction preview lines
        insnPaint.setColor(blend(onSurfaceColor, secondaryColor, 0.25f));
        insnPaint.setAlpha(alpha);
        if (!node.instructions.isEmpty()) {
            String line1 = ellipsize(node.instructions.get(0).text.replace('\t', ' '), 24);
            canvas.drawText(line1, tx, box.top + headerH + 15f * density, insnPaint);
        }
        if (showTwoInsns && node.instructions.size() > 1) {
            String line2 = ellipsize(node.instructions.get(1).text.replace('\t', ' '), 24);
            canvas.drawText(line2, tx, box.top + headerH + 30f * density, insnPaint);
        }
        if (showTwoInsns && node.instructions.size() > 2) {
            metaPaint.setColor(secondaryColor);
            metaPaint.setAlpha(alpha);
            canvas.drawText("+" + (node.instructions.size() - 2) + " more",
                    tx, box.top + headerH + 44f * density, metaPaint);
        } else if (!showTwoInsns && !node.reachable) {
            metaPaint.setColor(COLOR_FALSE);
            metaPaint.setAlpha(alpha);
            canvas.drawText("unreachable", tx, box.top + headerH + 27f * density, metaPaint);
        }
    }

    private void drawEdge(Canvas canvas, RectF from, RectF to, CfgGraph.Edge edge, boolean highlighted) {
        int baseColor;
        if (edge.back) {
            baseColor = COLOR_LOOP;
        } else if (edge.kind == CfgGraph.EdgeKind.TRUE) {
            baseColor = COLOR_TRUE;
        } else if (edge.kind == CfgGraph.EdgeKind.FALSE) {
            baseColor = COLOR_FALSE;
        } else {
            baseColor = defaultEdgeColor;
        }

        Paint paint = edge.back ? loopEdgePaint : edgePaint;
        paint.setColor(baseColor);
        paint.setStrokeWidth((highlighted ? 2.1f : 1.3f) * density);
        paint.setAlpha(highlighted ? 235 : 55);

        path.reset();
        float arrowX;
        float arrowY;
        float dirX = 0f;
        float dirY = 1f;

        if (edge.back) {
            // Route loop back-edges cleanly along the outer left or right gutter
            Integer trackObj = backEdgeTrack.get(edge);
            int track = trackObj != null ? trackObj : 1;
            float gutterX = track > 0
                    ? (Math.max(from.right, to.right) + track * gutterStep)
                    : (Math.min(from.left, to.left) + track * gutterStep);
            float sx = track > 0 ? from.right : from.left;
            float sy = from.centerY();
            float ex = track > 0 ? to.right : to.left;
            float ey = to.centerY();
            path.moveTo(sx, sy);
            path.cubicTo(gutterX, sy, gutterX, ey, ex, ey);
            arrowX = ex;
            arrowY = ey;
            dirX = track > 0 ? -1f : 1f;
            dirY = 0f;
        } else {
            // Standard vertical top-to-bottom edge with smooth cubic Bezier curve
            float offsetPort = 0f;
            if (edge.kind == CfgGraph.EdgeKind.TRUE) offsetPort = -14f * density;
            else if (edge.kind == CfgGraph.EdgeKind.FALSE) offsetPort = 14f * density;

            float sx = from.centerX() + offsetPort;
            float sy = from.bottom;
            float ex = to.centerX();
            float ey = to.top;
            path.moveTo(sx, sy);
            float distY = Math.max(24f * density, Math.abs(ey - sy) * 0.5f);
            path.cubicTo(sx, sy + distY, ex, ey - distY, ex, ey);
            arrowX = ex;
            arrowY = ey;
            dirX = 0f;
            dirY = 1f;

            // Draw T / F pill badge near source branch port
            if (highlighted && (edge.kind == CfgGraph.EdgeKind.TRUE || edge.kind == CfgGraph.EdgeKind.FALSE)) {
                float px = sx + (ex - sx) * 0.22f;
                float py = sy + (ey - sy) * 0.22f;
                float pr = 7.5f * density;
                pillBgPaint.setColor(baseColor);
                pillBgPaint.setAlpha(235);
                canvas.drawCircle(px, py, pr, pillBgPaint);
                pillTextPaint.setAlpha(255);
                canvas.drawText(edge.kind == CfgGraph.EdgeKind.TRUE ? "T" : "F",
                        px, py + 3f * density, pillTextPaint);
            }
        }

        canvas.drawPath(path, paint);
        drawArrow(canvas, arrowX, arrowY, dirX, dirY, baseColor, highlighted ? 235 : 55);
    }

    private void drawArrow(Canvas canvas, float x, float y, float dirX, float dirY, int color, int alpha) {
        float len = 7f * density;
        float half = 4.2f * density;
        float perpX = -dirY;
        float perpY = dirX;
        path.reset();
        path.moveTo(x, y);
        path.lineTo(x - dirX * len + perpX * half, y - dirY * len + perpY * half);
        path.lineTo(x - dirX * len - perpX * half, y - dirY * len - perpY * half);
        path.close();
        arrowPaint.setColor(color);
        arrowPaint.setAlpha(alpha);
        canvas.drawPath(path, arrowPaint);
    }

    private boolean selectAt(float screenX, float screenY) {
        if (nodes.isEmpty()) return false;
        float x = (screenX - offsetX) / scale;
        float y = (screenY - offsetY) / scale;
        for (CfgGraph.Node node : nodes) {
            RectF box = boxes.get(node);
            if (box != null && box.contains(x, y)) {
                selected = node;
                if (listener != null) listener.onNodeSelected(node);
                invalidate();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        scaleDetector.onTouchEvent(event);
        gestureDetector.onTouchEvent(event);
        if (event.getActionMasked() == MotionEvent.ACTION_UP) {
            performClick();
        }
        return true;
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    private static String ellipsize(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 1) + "\u2026";
    }

    private static int blend(int a, int b, float ratio) {
        float inv = 1f - ratio;
        int r = (int) (Color.red(a) * inv + Color.red(b) * ratio);
        int g = (int) (Color.green(a) * inv + Color.green(b) * ratio);
        int bl = (int) (Color.blue(a) * inv + Color.blue(b) * ratio);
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
        for (io.github.abdurazaaqmohammed.re.disasm.DisasmInsn insn : node.instructions) {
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
        for (io.github.abdurazaaqmohammed.re.disasm.DisasmInsn insn : node.instructions) {
            sb.append('\n').append(String.format(Locale.US, "%08x  ", insn.address))
                    .append(insn.text.replace('\t', ' '));
        }
        return sb.toString();
    }
}
