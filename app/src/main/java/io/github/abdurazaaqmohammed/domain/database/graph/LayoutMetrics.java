package io.github.abdurazaaqmohammed.domain.database.graph;

import java.util.List;

/** Geometric validation counts for a layout result. */
public final class LayoutMetrics {

    public final int nodeCount;
    public final int edgeCount;
    public final int overlaps;
    public final int edgeNodeCrossings;
    public final int edgeCrossings;
    public final int edgeOverlaps;
    public final int invalidEndpoints;
    public final int nonFinite;

    private LayoutMetrics(int nodeCount, int edgeCount, int overlaps,
                          int edgeNodeCrossings, int edgeCrossings, int edgeOverlaps,
                          int invalidEndpoints, int nonFinite) {
        this.nodeCount = nodeCount;
        this.edgeCount = edgeCount;
        this.overlaps = overlaps;
        this.edgeNodeCrossings = edgeNodeCrossings;
        this.edgeCrossings = edgeCrossings;
        this.edgeOverlaps = edgeOverlaps;
        this.invalidEndpoints = invalidEndpoints;
        this.nonFinite = nonFinite;
    }

    public static LayoutMetrics analyze(LayoutResult result) {
        int nonFinite = 0;
        for (NodeBox box : result.boxes) {
            if (!finite(box.x) || !finite(box.y) || !finite(box.width)
                    || !finite(box.height) || box.width <= 0f || box.height <= 0f) {
                nonFinite++;
            }
        }
        for (EdgeRoute edge : result.edges) {
            if (edge.points.size() < 2) nonFinite++;
            for (EdgeRoute.Point point : edge.points) {
                if (!finite(point.x) || !finite(point.y)) nonFinite++;
            }
        }
        int overlaps = 0;
        for (int i = 0; i < result.boxes.size(); i++) {
            for (int j = i + 1; j < result.boxes.size(); j++) {
                if (result.boxes.get(i).overlapsStrictly(result.boxes.get(j))) overlaps++;
            }
        }
        int invalidEndpoints = 0;
        for (EdgeRoute edge : result.edges) {
            if (edge.points.isEmpty()) {
                invalidEndpoints += 2;
                continue;
            }
            NodeBox fromBox = result.box(edge.relation.from);
            NodeBox toBox = result.box(edge.relation.to);
            float eps = Math.max(0.75f, result.density * 0.75f);
            if (fromBox == null || !fromBox.onBoundary(edge.startX(), edge.startY(), eps)) {
                invalidEndpoints++;
            }
            if (toBox == null || !toBox.onBoundary(edge.endX(), edge.endY(), eps)) {
                invalidEndpoints++;
            }
        }
        int edgeNodeCrossings = 0;
        for (EdgeRoute edge : result.edges) {
            for (int i = 0; i + 1 < edge.points.size(); i++) {
                EdgeRoute.Point a = edge.points.get(i);
                EdgeRoute.Point b = edge.points.get(i + 1);
                for (NodeBox box : result.boxes) {
                    if (segmentCrossesInterior(a, b, box)) edgeNodeCrossings++;
                }
            }
        }
        int edgeCrossings = 0;
        int edgeOverlaps = 0;
        for (int i = 0; i < result.edges.size(); i++) {
            EdgeRoute first = result.edges.get(i);
            for (int j = i + 1; j < result.edges.size(); j++) {
                EdgeRoute second = result.edges.get(j);
                for (int a = 0; a + 1 < first.points.size(); a++) {
                    EdgeRoute.Point p1 = first.points.get(a);
                    EdgeRoute.Point p2 = first.points.get(a + 1);
                    for (int b = 0; b + 1 < second.points.size(); b++) {
                        EdgeRoute.Point q1 = second.points.get(b);
                        EdgeRoute.Point q2 = second.points.get(b + 1);
                        if (segmentsCross(p1, p2, q1, q2)) edgeCrossings++;
                        else if (collinearOverlap(p1, p2, q1, q2)) edgeOverlaps++;
                    }
                }
            }
        }
        return new LayoutMetrics(result.boxes.size(), result.edges.size(), overlaps,
                edgeNodeCrossings, edgeCrossings, edgeOverlaps, invalidEndpoints, nonFinite);
    }

    private static boolean finite(float value) {
        return !Float.isNaN(value) && !Float.isInfinite(value);
    }

    private static boolean segmentCrossesInterior(EdgeRoute.Point a, EdgeRoute.Point b,
                                                  NodeBox box) {
        float minX = Math.min(a.x, b.x);
        float maxX = Math.max(a.x, b.x);
        float minY = Math.min(a.y, b.y);
        float maxY = Math.max(a.y, b.y);
        float eps = 0.05f;
        return maxX > box.left() + eps && minX < box.right() - eps
                && maxY > box.top() + eps && minY < box.bottom() - eps;
    }

    private static boolean segmentsCross(EdgeRoute.Point p1, EdgeRoute.Point p2,
                                         EdgeRoute.Point q1, EdgeRoute.Point q2) {
        boolean pH = Math.abs(p1.y - p2.y) <= 0.05f;
        boolean pV = Math.abs(p1.x - p2.x) <= 0.05f;
        boolean qH = Math.abs(q1.y - q2.y) <= 0.05f;
        boolean qV = Math.abs(q1.x - q2.x) <= 0.05f;
        if (pH && qV) {
            return straddles(p1.x, p2.x, q1.x) && straddles(q1.y, q2.y, p1.y);
        }
        if (pV && qH) {
            return straddles(p1.y, p2.y, q1.y) && straddles(q1.x, q2.x, p1.x);
        }
        return false;
    }

    private static boolean straddles(float low, float high, float value) {
        float min = Math.min(low, high);
        float max = Math.max(low, high);
        return value > min + 0.05f && value < max - 0.05f;
    }

    private static boolean collinearOverlap(EdgeRoute.Point p1, EdgeRoute.Point p2,
                                            EdgeRoute.Point q1, EdgeRoute.Point q2) {
        if (Math.abs(p1.y - p2.y) <= 0.05f && Math.abs(q1.y - q2.y) <= 0.05f
                && Math.abs(p1.y - q1.y) <= 0.05f) {
            return Math.min(Math.max(p1.x, p2.x), Math.max(q1.x, q2.x))
                    > Math.max(Math.min(p1.x, p2.x), Math.min(q1.x, q2.x)) + 0.05f;
        }
        if (Math.abs(p1.x - p2.x) <= 0.05f && Math.abs(q1.x - q2.x) <= 0.05f
                && Math.abs(p1.x - q1.x) <= 0.05f) {
            return Math.min(Math.max(p1.y, p2.y), Math.max(q1.y, q2.y))
                    > Math.max(Math.min(p1.y, p2.y), Math.min(q1.y, q2.y)) + 0.05f;
        }
        return false;
    }
}
