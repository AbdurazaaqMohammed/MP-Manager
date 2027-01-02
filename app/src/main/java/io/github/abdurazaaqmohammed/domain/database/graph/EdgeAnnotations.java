package io.github.abdurazaaqmohammed.domain.database.graph;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Shared edge-label placement and endpoint marker helpers for UI and SVG export. */
public final class EdgeAnnotations {

    /** Bounds of one drawn edge label pill. */
    public static final class LabelPlacement {
        public final float centerX;
        public final float centerY;
        public final float width;
        public final float height;

        public LabelPlacement(float centerX, float centerY, float width, float height) {
            this.centerX = centerX;
            this.centerY = centerY;
            this.width = width;
            this.height = height;
        }

        public float left() {
            return centerX - width / 2f;
        }

        public float top() {
            return centerY - height / 2f;
        }

        public float right() {
            return centerX + width / 2f;
        }

        public float bottom() {
            return centerY + height / 2f;
        }
    }

    private EdgeAnnotations() {
    }

    /** Places one pill per routed edge, preferring clear mid-segment positions. */
    public static List<LabelPlacement> placeLabels(LayoutResult layout) {
        int count = layout.edges.size();
        if (count == 0) return Collections.emptyList();
        float d = layout.density <= 0f ? 1f : layout.density;
        float margin = GraphMetrics.dp(GraphMetrics.EDGE_LABEL_MARGIN_DP, d);
        List<EdgeCandidates> edges = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            EdgeRoute route = layout.edges.get(i);
            List<EdgeCandidates.Candidate> candidates = candidates(route, d, margin);
            if (!candidates.isEmpty()) edges.add(new EdgeCandidates(i, candidates));
        }
        edges.sort((a, b) -> {
            int compare = Float.compare(b.bestScore(), a.bestScore());
            return compare != 0 ? compare : Integer.compare(a.index, b.index);
        });
        LabelPlacement[] placed = new LabelPlacement[count];
        List<float[]> accepted = new ArrayList<>();
        for (EdgeCandidates edge : edges) {
            EdgeCandidates.Candidate chosen = null;
            for (EdgeCandidates.Candidate candidate : edge.candidates) {
                if (!hitsBoxes(candidate, layout.boxes)
                        && !hitsAccepted(candidate, accepted, margin)) {
                    chosen = candidate;
                    break;
                }
            }
            if (chosen == null) chosen = edge.candidates.get(0);
            placed[edge.index] = new LabelPlacement(chosen.centerX, chosen.centerY,
                    chosen.width, chosen.height);
            accepted.add(new float[]{chosen.left(), chosen.top(), chosen.right(),
                    chosen.bottom()});
        }
        List<LabelPlacement> out = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            if (placed[i] == null) {
                EdgeRoute route = layout.edges.get(i);
                float x = (route.startX() + route.endX()) / 2f;
                float y = (route.startY() + route.endY()) / 2f;
                out.add(new LabelPlacement(x, y,
                        GraphMetrics.edgeLabelWidth(route.relation, d),
                        GraphMetrics.edgeLabelHeight(d)));
            } else {
                out.add(placed[i]);
            }
        }
        return out;
    }

    private static List<EdgeCandidates.Candidate> candidates(EdgeRoute route, float d,
                                                              float margin) {
        float width = GraphMetrics.edgeLabelWidth(route.relation, d);
        float height = GraphMetrics.edgeLabelHeight(d);
        List<EdgeCandidates.Candidate> out = new ArrayList<>();
        List<EdgeRoute.Point> points = route.points;
        float[] fractions = {0.5f, 0.38f, 0.62f, 0.26f, 0.74f};
        for (int i = 0; i + 1 < points.size(); i++) {
            EdgeRoute.Point a = points.get(i);
            EdgeRoute.Point b = points.get(i + 1);
            float dx = b.x - a.x;
            float dy = b.y - a.y;
            float length = (float) Math.hypot(dx, dy);
            if (length < 0.5f) continue;
            boolean horizontal = Math.abs(dx) >= Math.abs(dy);
            for (int f = 0; f < fractions.length; f++) {
                float t = fractions[f];
                float cx = a.x + dx * t;
                float cy = a.y + dy * t;
                float score = length * (horizontal ? 1.15f : 1f);
                if (f > 0) score *= 0.92f;
                out.add(new EdgeCandidates.Candidate(cx, cy, width, height, margin, score));
            }
        }
        if (out.isEmpty()) {
            float cx = (route.startX() + route.endX()) / 2f;
            float cy = (route.startY() + route.endY()) / 2f;
            out.add(new EdgeCandidates.Candidate(cx, cy, width, height, margin, 0f));
        }
        out.sort((a, b) -> Float.compare(b.score, a.score));
        return out;
    }

    private static boolean hitsBoxes(EdgeCandidates.Candidate candidate,
                                     List<NodeBox> boxes) {
        float l = candidate.left() - candidate.margin;
        float t = candidate.top() - candidate.margin;
        float r = candidate.right() + candidate.margin;
        float b = candidate.bottom() + candidate.margin;
        for (NodeBox box : boxes) {
            if (l < box.right() && r > box.left() && t < box.bottom() && b > box.top()) {
                return true;
            }
        }
        return false;
    }

    private static boolean hitsAccepted(EdgeCandidates.Candidate candidate,
                                        List<float[]> accepted, float margin) {
        float l = candidate.left() - margin;
        float t = candidate.top() - margin;
        float r = candidate.right() + margin;
        float b = candidate.bottom() + margin;
        for (float[] rect : accepted) {
            if (l < rect[2] && r > rect[0] && t < rect[3] && b > rect[1]) return true;
        }
        return false;
    }

    /** Unit vector pointing from the child/source endpoint along the routed edge. */
    public static float[] sourceOutward(EdgeRoute route) {
        List<EdgeRoute.Point> points = route.points;
        if (points.size() >= 2) {
            EdgeRoute.Point first = points.get(0);
            for (int i = 1; i < points.size(); i++) {
                float dx = points.get(i).x - first.x;
                float dy = points.get(i).y - first.y;
                float length = (float) Math.hypot(dx, dy);
                if (length > 0.001f) return new float[]{dx / length, dy / length};
            }
        }
        return new float[]{route.endX() >= route.startX() ? 1f : -1f, 0f};
    }

    /** Unit vector pointing from the parent/target endpoint back along the route. */
    public static float[] targetInward(EdgeRoute route) {
        List<EdgeRoute.Point> points = route.points;
        if (points.size() >= 2) {
            EdgeRoute.Point last = points.get(points.size() - 1);
            for (int i = points.size() - 2; i >= 0; i--) {
                float dx = points.get(i).x - last.x;
                float dy = points.get(i).y - last.y;
                float length = (float) Math.hypot(dx, dy);
                if (length > 0.001f) return new float[]{dx / length, dy / length};
            }
        }
        return new float[]{route.startX() >= route.endX() ? 1f : -1f, 0f};
    }

    private static final class EdgeCandidates {
        final int index;
        final List<Candidate> candidates;

        EdgeCandidates(int index, List<Candidate> candidates) {
            this.index = index;
            this.candidates = candidates;
            this.candidates.sort(Comparator.comparingDouble((Candidate c) -> -c.score));
        }

        float bestScore() {
            return candidates.isEmpty() ? 0f : candidates.get(0).score;
        }

        static final class Candidate {
            final float centerX;
            final float centerY;
            final float width;
            final float height;
            final float margin;
            final float score;

            Candidate(float centerX, float centerY, float width, float height,
                      float margin, float score) {
                this.centerX = centerX;
                this.centerY = centerY;
                this.width = width;
                this.height = height;
                this.margin = margin;
                this.score = score;
            }

            float left() {
                return centerX - width / 2f;
            }

            float top() {
                return centerY - height / 2f;
            }

            float right() {
                return centerX + width / 2f;
            }

            float bottom() {
                return centerY + height / 2f;
            }
        }
    }
}
