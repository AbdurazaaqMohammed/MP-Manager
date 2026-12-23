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
    private static final float LANE_STEP_DP = 12f;
    private static final float CORNER_DP = 10f;
    private static final float HEADER_H_DP = 22f;
    private static final float MINIMAP_W_DP = 62f;
    private static final float MINIMAP_H_DP = 84f;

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
    private final Paint loopRegionPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint loopRegionBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint loopLabelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint minimapBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint minimapNodePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint minimapViewPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Path path = new Path();
    private final Path headerClip = new Path();
    private final RectF tempRect = new RectF();
    private final Map<CfgGraph.Node, RectF> boxes = new HashMap<>();
    private final Map<CfgGraph.Edge, Integer> backEdgeTrack = new HashMap<>();
    private final Map<CfgGraph.Edge, Integer> corridorTrack = new HashMap<>();
    private final Map<CfgGraph.Edge, float[]> edgeRoutes = new HashMap<>();
    private final Map<CfgGraph.NaturalLoop, RectF> loopBounds = new HashMap<>();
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

        loopRegionPaint.setColor(COLOR_LOOP);
        loopRegionPaint.setAlpha(18);
        loopRegionPaint.setStyle(Paint.Style.FILL);

        loopRegionBorderPaint.setColor(COLOR_LOOP);
        loopRegionBorderPaint.setAlpha(125);
        loopRegionBorderPaint.setStyle(Paint.Style.STROKE);
        loopRegionBorderPaint.setStrokeWidth(1.1f * density);
        loopRegionBorderPaint.setPathEffect(new DashPathEffect(
                new float[]{4f * density, 3f * density}, 0f));

        loopLabelPaint.setColor(COLOR_LOOP);
        loopLabelPaint.setTextSize(8.5f * scaledDensity);
        loopLabelPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));

        minimapBgPaint.setColor(blend(nodeFillColor, 0xFF000000, 0.25f));
        minimapBgPaint.setAlpha(215);
        minimapBgPaint.setStyle(Paint.Style.FILL);

        minimapNodePaint.setColor(secondaryColor);
        minimapNodePaint.setAlpha(150);
        minimapNodePaint.setStyle(Paint.Style.FILL);

        minimapViewPaint.setColor(primaryColor);
        minimapViewPaint.setStyle(Paint.Style.STROKE);
        minimapViewPaint.setStrokeWidth(1.2f * density);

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
        corridorTrack.clear();
        edgeRoutes.clear();
        loopBounds.clear();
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

    /** Focuses the block that contains the address, or the nearest block below it. */
    public boolean focusAddress(long address) {
        CfgGraph.Node best = null;
        for (CfgGraph.Node node : nodes) {
            if (address >= node.start && address < node.end) {
                best = node;
                break;
            }
            if (node.start <= address) best = node;
        }
        if (best == null) return false;
        focusNode(best);
        return true;
    }

    /** Focuses a block by label, hexadecimal address, or instruction text. */
    public boolean focusQuery(String query) {
        if (query == null) return false;
        String q = query.trim();
        if (q.isEmpty()) return false;
        String low = q.toLowerCase(Locale.ROOT);
        for (CfgGraph.Node node : nodes) {
            if (node.label().equalsIgnoreCase(q)
                    || Long.toHexString(node.start).equalsIgnoreCase(q.replace("0x", ""))) {
                focusNode(node);
                return true;
            }
        }
        try {
            String hex = low.startsWith("0x") ? low.substring(2) : low;
            long address = Long.parseLong(hex, 16);
            return focusAddress(address);
        } catch (NumberFormatException ignored) {
            // Try instruction text match below.
        }
        for (CfgGraph.Node node : nodes) {
            for (io.github.abdurazaaqmohammed.re.disasm.DisasmInsn insn : node.instructions) {
                if (insn.text != null && insn.text.toLowerCase(Locale.ROOT).contains(low)) {
                    focusNode(node);
                    return true;
                }
            }
        }
        return false;
    }

    public void focusNode(CfgGraph.Node node) {
        if (node == null) return;
        selected = node;
        RectF box = boxes.get(node);
        if (box != null && getWidth() > 0 && getHeight() > 0) {
            float target = Math.max(scale, 0.92f);
            target = Math.min(target, 2.4f);
            scale = target;
            offsetX = getWidth() / 2f - box.centerX() * scale;
            offsetY = getHeight() / 2f - box.centerY() * scale;
        }
        if (listener != null) listener.onNodeSelected(node);
        invalidate();
    }

    /**
     * Vertical top-to-bottom Sugiyama layered layout:
     * 1. Bucket nodes by topological layer (top -> bottom along Y axis).
     * 2. Run 2 barycenter sweeps to reduce edge crossings.
     * 3. Reserve horizontal lanes in each layer gap for orthogonal edges.
     * 4. Route loop edges and long edges in outer gutter tracks.
     */
    private void layoutNodesTopToBottom() {
        boxes.clear();
        backEdgeTrack.clear();
        corridorTrack.clear();
        edgeRoutes.clear();
        loopBounds.clear();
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
            for (int l = 1; l <= maxLayer; l++) {
                sortByBarycenter(layers.get(l), orderIdx, true);
                for (int i = 0; i < layers.get(l).size(); i++) orderIdx.put(layers.get(l).get(i), i);
            }
            for (int l = maxLayer - 1; l >= 0; l--) {
                sortByBarycenter(layers.get(l), orderIdx, false);
                for (int i = 0; i < layers.get(l).size(); i++) orderIdx.put(layers.get(l).get(i), i);
            }
        }

        int[] laneCounts = new int[maxLayer + 1];
        for (CfgGraph.Node node : nodes) {
            for (CfgGraph.Edge edge : node.outgoing) {
                if (!edge.back && edge.to.layer == node.layer + 1
                        && node.layer >= 0 && node.layer <= maxLayer) {
                    laneCounts[node.layer]++;
                }
            }
        }

        float[] layerTop = new float[maxLayer + 1];
        float[] layerBottom = new float[maxLayer + 1];
        for (int i = 0; i <= maxLayer; i++) {
            layerTop[i] = Float.NaN;
            layerBottom[i] = Float.NaN;
        }

        minX = Float.MAX_VALUE;
        minY = Float.MAX_VALUE;
        maxX = -Float.MAX_VALUE;
        maxY = -Float.MAX_VALUE;

        float currentY = 0f;
        int prevNonEmpty = -1;
        for (int l = 0; l <= maxLayer; l++) {
            List<CfgGraph.Node> layer = layers.get(l);
            if (layer.isEmpty()) continue;
            if (prevNonEmpty >= 0 && l > prevNonEmpty + 1) {
                // Separate unreachable islands from the reachable graph.
                currentY += gapY;
            }
            layerTop[l] = currentY;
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
                if (box.top < minY) minY = box.top;
                if (box.bottom > maxY) maxY = box.bottom;
            }
            layerBottom[l] = currentY + nodeH;
            int lanes = laneCounts[l];
            float gapAfter = Math.max(gapY, (lanes + 1) * LANE_STEP_DP * density
                    + 12f * density);
            currentY += nodeH + gapAfter;
            prevNonEmpty = l;
        }

        float nodeMinX = minX;
        float nodeMaxX = maxX;

        // Assign gutter tracks for loop back-edges first, then long forward edges.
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
        for (CfgGraph.Node node : nodes) {
            RectF from = boxes.get(node);
            if (from == null) continue;
            for (CfgGraph.Edge e : node.outgoing) {
                if (e.back) continue;
                boolean adjacent = e.to.layer == node.layer + 1;
                if (adjacent) continue;
                RectF toBox = boxes.get(e.to);
                float targetCenter = toBox == null ? from.centerX() : toBox.centerX();
                boolean goRight = from.centerX() >= targetCenter;
                int track = goRight ? ++rightTrack : -(++leftTrack);
                corridorTrack.put(e, track);
            }
        }
        if (leftTrack > 0) minX -= (leftTrack + 1) * gutterStep;
        if (rightTrack > 0) maxX += (rightTrack + 1) * gutterStep;

        // Route adjacent-layer edges with one horizontal lane per edge.
        for (int l = 0; l <= maxLayer; l++) {
            final int gapLayer = l;
            if (l >= maxLayer || l + 1 > maxLayer) continue;
            List<CfgGraph.Edge> gapEdges = new ArrayList<>();
            for (CfgGraph.Node node : layers.get(gapLayer)) {
                for (CfgGraph.Edge edge : node.outgoing) {
                    if (!edge.back && edge.to.layer == gapLayer + 1) gapEdges.add(edge);
                }
            }
            if (gapEdges.isEmpty()) continue;
            Collections.sort(gapEdges, (a, b) -> {
                RectF af = boxes.get(a.from);
                RectF at = boxes.get(a.to);
                RectF bf = boxes.get(b.from);
                RectF bt = boxes.get(b.to);
                float aa = Math.min(af == null ? 0f : af.centerX(), at == null ? 0f : at.centerX());
                float bb = Math.min(bf == null ? 0f : bf.centerX(), bt == null ? 0f : bt.centerX());
                int cmp = Float.compare(aa, bb);
                if (cmp != 0) return cmp;
                return Long.compare(a.from.start, b.from.start);
            });
            float topY = layerBottom[gapLayer];
            float bottomY = layerTop[gapLayer + 1];
            if (Float.isNaN(topY) || Float.isNaN(bottomY)) continue;
            float gapHeight = Math.max(8f * density, bottomY - topY);
            for (int i = 0; i < gapEdges.size(); i++) {
                CfgGraph.Edge edge = gapEdges.get(i);
                RectF from = boxes.get(edge.from);
                RectF to = boxes.get(edge.to);
                if (from == null || to == null) continue;
                float sx = from.centerX() + portOffset(edge);
                float ex = to.centerX();
                float laneY = topY + gapHeight * (i + 1) / (gapEdges.size() + 1);
                edgeRoutes.put(edge, new float[]{sx, from.bottom, sx, laneY, ex, laneY, ex, to.top});
            }
        }

        // Route loop and long edges along outer gutter tracks.
        for (CfgGraph.Node node : nodes) {
            RectF from = boxes.get(node);
            if (from == null) continue;
            for (CfgGraph.Edge e : node.outgoing) {
                RectF to = boxes.get(e.to);
                if (to == null) continue;
                if (e.back) {
                    Integer trackObj = backEdgeTrack.get(e);
                    int track = trackObj == null ? 1 : trackObj;
                    boolean right = track > 0;
                    float gutterX = right ? nodeMaxX + track * gutterStep
                            : nodeMinX + track * gutterStep;
                    if (e.from == e.to) {
                        float loopY = from.top - 14f * density;
                        edgeRoutes.put(e, new float[]{
                                right ? from.right : from.left, from.centerY(),
                                gutterX, from.centerY(),
                                gutterX, loopY,
                                from.centerX(), loopY,
                                from.centerX(), from.top});
                    } else {
                        float sx = right ? from.right : from.left;
                        float ex = right ? to.right : to.left;
                        edgeRoutes.put(e, new float[]{
                                sx, from.centerY(),
                                gutterX, from.centerY(),
                                gutterX, to.centerY(),
                                ex, to.centerY()});
                    }
                } else if (corridorTrack.containsKey(e)) {
                    Integer trackObj = corridorTrack.get(e);
                    int track = trackObj == null ? 1 : trackObj;
                    boolean right = track > 0;
                    float gutterX = right ? nodeMaxX + track * gutterStep
                            : nodeMinX + track * gutterStep;
                    if (e.to == e.from || e.to.layer == e.from.layer) {
                        boolean rightSide = right;
                        float sx = rightSide ? from.right : from.left;
                        float ex = rightSide ? to.right : to.left;
                        edgeRoutes.put(e, new float[]{
                                sx, from.centerY(),
                                gutterX, from.centerY(),
                                gutterX, to.centerY(),
                                ex, to.centerY()});
                    } else {
                        float sx = from.centerX() + portOffset(e);
                        float dropY = from.bottom + Math.min(12f * density,
                                Math.max(4f * density, (to.top - from.bottom) * 0.25f));
                        float riseY = to.top - Math.min(12f * density,
                                Math.max(4f * density, (to.top - from.bottom) * 0.25f));
                        edgeRoutes.put(e, new float[]{
                                sx, from.bottom,
                                sx, dropY,
                                gutterX, dropY,
                                gutterX, riseY,
                                to.centerX(), riseY,
                                to.centerX(), to.top});
                    }
                }
            }
        }

        // Group natural loop bodies into background region boxes.
        List<CfgGraph.NaturalLoop> loopList = new ArrayList<>(graph.loops);
        Collections.sort(loopList, (a, b) -> Integer.compare(b.body.size(), a.body.size()));
        for (CfgGraph.NaturalLoop loop : loopList) {
            float left = Float.MAX_VALUE;
            float top = Float.MAX_VALUE;
            float right = -Float.MAX_VALUE;
            float bottom = -Float.MAX_VALUE;
            for (CfgGraph.Node member : loop.body) {
                RectF box = boxes.get(member);
                if (box == null) continue;
                left = Math.min(left, box.left);
                top = Math.min(top, box.top);
                right = Math.max(right, box.right);
                bottom = Math.max(bottom, box.bottom);
            }
            if (left > right) continue;
            float pad = (loop.depth <= 1 ? 18f : 9f) * density;
            RectF region = new RectF(left - pad, top - pad - 10f * density,
                    right + pad, bottom + pad);
            loopBounds.put(loop, region);
            minX = Math.min(minX, region.left);
            minY = Math.min(minY, region.top);
            maxX = Math.max(maxX, region.right);
            maxY = Math.max(maxY, region.bottom);
        }

        minX -= 12f * density;
        maxX += 12f * density;
        minY -= 12f * density;
        maxY += 16f * density;
    }

    private float portOffset(CfgGraph.Edge edge) {
        if (edge.kind == CfgGraph.EdgeKind.TRUE) return -14f * density;
        if (edge.kind == CfgGraph.EdgeKind.FALSE) return 14f * density;
        return 0f;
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

        // Pass 0: Draw natural loop region backgrounds.
        List<CfgGraph.NaturalLoop> loopList = new ArrayList<>(graph.loops);
        Collections.sort(loopList, (a, b) -> Integer.compare(b.body.size(), a.body.size()));
        for (CfgGraph.NaturalLoop loop : loopList) {
            RectF region = loopBounds.get(loop);
            if (region == null) continue;
            canvas.drawRoundRect(region, cornerRadius * 1.15f, cornerRadius * 1.15f,
                    loopRegionPaint);
            canvas.drawRoundRect(region, cornerRadius * 1.15f, cornerRadius * 1.15f,
                    loopRegionBorderPaint);
            canvas.drawText(getContext().getString(R.string.native_re_cfg_loop_region,
                    loop.id, loop.body.size()), region.left + 7f * density,
                    region.top + 12f * density, loopLabelPaint);
        }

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
            if (nodes.size() > 8) drawMinimap(canvas);
        }
    }

    private void drawMinimap(Canvas canvas) {
        float mw = MINIMAP_W_DP * density;
        float mh = MINIMAP_H_DP * density;
        float margin = 10f * density;
        float left = getWidth() - mw - margin;
        float top = getHeight() - mh - margin - 20f * density;
        if (left <= margin || top <= margin) return;
        RectF frame = new RectF(left, top, left + mw, top + mh);
        canvas.drawRoundRect(frame, 6f * density, 6f * density, minimapBgPaint);
        float cw = Math.max(1f, maxX - minX);
        float ch = Math.max(1f, maxY - minY);
        float pad = 4f * density;
        float sx = (mw - pad * 2f) / cw;
        float sy = (mh - pad * 2f) / ch;
        float s = Math.min(sx, sy);
        float ox = left + (mw - cw * s) / 2f - minX * s;
        float oy = top + (mh - ch * s) / 2f - minY * s;
        for (CfgGraph.Node node : nodes) {
            RectF box = boxes.get(node);
            if (box == null) continue;
            minimapNodePaint.setColor(node == selected ? COLOR_TRUE
                    : node == graph.entry ? COLOR_ENTRY : secondaryColor);
            minimapNodePaint.setAlpha(node.reachable ? 170 : 90);
            tempRect.set(ox + box.left * s, oy + box.top * s,
                    ox + box.right * s, oy + box.bottom * s);
            tempRect.top = Math.max(frame.top, tempRect.top);
            tempRect.left = Math.max(frame.left, tempRect.left);
            tempRect.right = Math.min(frame.right, tempRect.right);
            tempRect.bottom = Math.min(frame.bottom, tempRect.bottom);
            if (tempRect.right > tempRect.left && tempRect.bottom > tempRect.top) {
                canvas.drawRoundRect(tempRect, 1.5f * density, 1.5f * density, minimapNodePaint);
            }
        }
        float vx0 = (0f - offsetX) / scale;
        float vy0 = (0f - offsetY) / scale;
        float vx1 = (getWidth() - offsetX) / scale;
        float vy1 = (getHeight() - offsetY) / scale;
        float vl = Math.max(left, ox + Math.max(minX, vx0) * s);
        float vt = Math.max(top, oy + Math.max(minY, vy0) * s);
        float vr = Math.min(left + mw, ox + Math.min(maxX, vx1) * s);
        float vb = Math.min(top + mh, oy + Math.min(maxY, vy1) * s);
        if (vr > vl && vb > vt) {
            canvas.drawRect(vl, vt, vr, vb, minimapViewPaint);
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

        float[] pts = edgeRoutes.get(edge);
        if (pts == null || pts.length < 4) {
            float sx = from.centerX() + portOffset(edge);
            float ex = to.centerX();
            pts = new float[]{sx, from.bottom, sx, (from.bottom + to.top) / 2f,
                    ex, (from.bottom + to.top) / 2f, ex, to.top};
        }
        path.reset();
        addRoundedPolyline(path, pts, cornerRadius * 0.65f);

        int last = pts.length;
        float ex = pts[last - 2];
        float ey = pts[last - 1];
        float px = pts[last - 4];
        float py = pts[last - 3];
        float dx = ex - px;
        float dy = ey - py;
        float dirX = 0f;
        float dirY = 1f;
        if (Math.abs(dx) >= Math.abs(dy) && Math.abs(dx) > 0.01f) {
            dirX = Math.signum(dx);
            dirY = 0f;
        } else if (Math.abs(dy) > 0.01f) {
            dirY = Math.signum(dy);
            dirX = 0f;
        }

        // Draw T / F pill badge near the source branch port.
        if (highlighted && !edge.back
                && (edge.kind == CfgGraph.EdgeKind.TRUE || edge.kind == CfgGraph.EdgeKind.FALSE)) {
            float bx = pts[0];
            float by = pts[1] + (pts[3] - pts[1]) * 0.45f;
            float pr = 7.5f * density;
            pillBgPaint.setColor(baseColor);
            pillBgPaint.setAlpha(235);
            canvas.drawCircle(bx, by, pr, pillBgPaint);
            pillTextPaint.setAlpha(255);
            canvas.drawText(edge.kind == CfgGraph.EdgeKind.TRUE ? "T" : "F",
                    bx, by + 3f * density, pillTextPaint);
        }

        canvas.drawPath(path, paint);
        drawArrow(canvas, ex, ey, dirX, dirY, baseColor, highlighted ? 235 : 55);
    }

    private void addRoundedPolyline(Path target, float[] pts, float radius) {
        int n = pts.length / 2;
        if (n < 2) return;
        target.moveTo(pts[0], pts[1]);
        if (n == 2) {
            target.lineTo(pts[2], pts[3]);
            return;
        }
        for (int i = 1; i < n - 1; i++) {
            float cx = pts[i * 2];
            float cy = pts[i * 2 + 1];
            float ppx = pts[(i - 1) * 2];
            float ppy = pts[(i - 1) * 2 + 1];
            float npx = pts[(i + 1) * 2];
            float npy = pts[(i + 1) * 2 + 1];
            float d1x = cx - ppx;
            float d1y = cy - ppy;
            float d2x = npx - cx;
            float d2y = npy - cy;
            float l1 = (float) Math.hypot(d1x, d1y);
            float l2 = (float) Math.hypot(d2x, d2y);
            if (l1 < 0.01f || l2 < 0.01f) continue;
            float r = Math.min(radius, Math.min(l1, l2) * 0.45f);
            float bx = cx - d1x / l1 * r;
            float by = cy - d1y / l1 * r;
            float ax = cx + d2x / l2 * r;
            float ay = cy + d2y / l2 * r;
            target.lineTo(bx, by);
            target.quadTo(cx, cy, ax, ay);
        }
        target.lineTo(pts[(n - 1) * 2], pts[(n - 1) * 2 + 1]);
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
