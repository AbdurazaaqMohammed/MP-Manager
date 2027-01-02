package io.github.abdurazaaqmohammed.domain.database.graph;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/** Routes orthogonal edges around card boxes on a sparse visibility grid. */
public final class GraphEdgeRouter {

    private static final int[] STEP_X = {1, 0, -1, 0};
    private static final int[] STEP_Y = {0, 1, 0, -1};

    private GraphEdgeRouter() {
    }

    private enum Side {
        LEFT(-1, 0), RIGHT(1, 0), TOP(0, -1), BOTTOM(0, 1);

        final int dx;
        final int dy;

        Side(int dx, int dy) {
            this.dx = dx;
            this.dy = dy;
        }

        int direction() {
            if (dx > 0) return 0;
            if (dy > 0) return 1;
            if (dx < 0) return 2;
            return 3;
        }
    }

    private static final class Endpoint {
        final SchemaRelation relation;
        final boolean source;
        final NodeBox box;
        final NodeBox other;
        final Side side;
        float anchorX;
        float anchorY;
        float stubX;
        float stubY;

        Endpoint(SchemaRelation relation, boolean source, NodeBox box, NodeBox other,
                 Side side) {
            this.relation = relation;
            this.source = source;
            this.box = box;
            this.other = other;
            this.side = side;
        }
    }

    private static final class Pair {
        Endpoint source;
        Endpoint target;
    }

    public static List<EdgeRoute> route(List<SchemaRelation> relations,
                                        List<NodeBox> boxes, float density) {
        float d = density <= 0f ? 1f : density;
        Map<String, NodeBox> boxByName = new LinkedHashMap<>();
        for (NodeBox box : boxes) boxByName.put(box.node.name, box);
        List<Pair> pairs = new ArrayList<>();
        Map<String, List<Endpoint>> groups = new LinkedHashMap<>();
        for (SchemaRelation relation : relations) {
            NodeBox from = boxByName.get(relation.from);
            NodeBox to = boxByName.get(relation.to);
            if (from == null || to == null) continue;
            Side sourceSide;
            Side targetSide;
            if (from.node.name.equals(to.node.name)) {
                sourceSide = Side.TOP;
                targetSide = Side.TOP;
            } else if (from.right() <= to.left()) {
                sourceSide = Side.RIGHT;
                targetSide = Side.LEFT;
            } else if (to.right() <= from.left()) {
                sourceSide = Side.LEFT;
                targetSide = Side.RIGHT;
            } else if (from.bottom() <= to.top()) {
                sourceSide = Side.BOTTOM;
                targetSide = Side.TOP;
            } else if (to.bottom() <= from.top()) {
                sourceSide = Side.TOP;
                targetSide = Side.BOTTOM;
            } else {
                sourceSide = Side.RIGHT;
                targetSide = Side.LEFT;
            }
            Endpoint source = new Endpoint(relation, true, from, to, sourceSide);
            Endpoint target = new Endpoint(relation, false, to, from, targetSide);
            Pair pair = new Pair();
            pair.source = source;
            pair.target = target;
            pairs.add(pair);
            addGroup(groups, source);
            addGroup(groups, target);
        }
        if (pairs.isEmpty()) return Collections.emptyList();
        assignAnchors(groups, d);

        float margin = GraphMetrics.dp(GraphMetrics.EDGE_MARGIN_DP, d);
        for (Pair pair : pairs) {
            pair.source.stubX = pair.source.anchorX + pair.source.side.dx * margin;
            pair.source.stubY = pair.source.anchorY + pair.source.side.dy * margin;
            pair.target.stubX = pair.target.anchorX + pair.target.side.dx * margin;
            pair.target.stubY = pair.target.anchorY + pair.target.side.dy * margin;
        }

        Grid grid = new Grid(boxes, pairs, margin);
        List<EdgeRoute> routes = new ArrayList<>(pairs.size());
        for (Pair pair : pairs) {
            routes.add(routeOne(pair, grid, d, margin));
        }
        return routes;
    }

    private static void addGroup(Map<String, List<Endpoint>> groups, Endpoint endpoint) {
        String key = endpoint.box.node.name + "\u0000" + endpoint.side.name();
        groups.computeIfAbsent(key, k -> new ArrayList<>()).add(endpoint);
    }

    private static void assignAnchors(Map<String, List<Endpoint>> groups, float density) {
        for (List<Endpoint> endpoints : groups.values()) {
            Side side = endpoints.get(0).side;
            endpoints.sort((a, b) -> {
                int compare;
                if (side == Side.LEFT || side == Side.RIGHT) {
                    compare = Float.compare(a.other.centerY(), b.other.centerY());
                    if (compare != 0) return compare;
                    compare = Float.compare(
                            Math.abs(a.other.centerX() - a.box.centerX()),
                            Math.abs(b.other.centerX() - b.box.centerX()));
                } else {
                    compare = Float.compare(a.other.centerX(), b.other.centerX());
                    if (compare != 0) return compare;
                    compare = Float.compare(
                            Math.abs(a.other.centerY() - a.box.centerY()),
                            Math.abs(b.other.centerY() - b.box.centerY()));
                }
                if (compare != 0) return compare;
                compare = a.relation.id.compareTo(b.relation.id);
                if (compare != 0) return compare;
                return Boolean.compare(a.source, b.source);
            });
            int count = endpoints.size();
            for (int i = 0; i < count; i++) {
                Endpoint endpoint = endpoints.get(i);
                float fraction = (i + 1f) / (count + 1f);
                NodeBox box = endpoint.box;
                if (side == Side.LEFT || side == Side.RIGHT) {
                    endpoint.anchorX = side == Side.LEFT ? box.left() : box.right();
                    endpoint.anchorY = box.top() + box.height * fraction;
                } else {
                    endpoint.anchorX = box.left() + box.width * fraction;
                    endpoint.anchorY = side == Side.TOP ? box.top() : box.bottom();
                }
            }
        }
    }

    private static EdgeRoute routeOne(Pair pair, Grid grid, float density, float margin) {
        Endpoint source = pair.source;
        Endpoint target = pair.target;
        int start = grid.pointIndex(source.stubX, source.stubY);
        int goal = grid.pointIndex(target.stubX, target.stubY);
        int startDir = source.side.direction();
        int goalDir = (target.side.direction() + 2) % 4;
        List<Integer> path = grid.search(start, goal, startDir, goalDir, density);
        if (path == null) path = fallbackPath(start, goal, grid);
        List<EdgeRoute.Point> raw = new ArrayList<>();
        raw.add(new EdgeRoute.Point(source.anchorX, source.anchorY));
        for (int index : path) raw.add(grid.point(index));
        raw.add(new EdgeRoute.Point(target.anchorX, target.anchorY));
        List<EdgeRoute.Point> simplified = simplify(raw);
        float dx = target.anchorX - target.stubX;
        float dy = target.anchorY - target.stubY;
        float length = (float) Math.sqrt(dx * dx + dy * dy);
        if (length < 0.0001f) {
            dx = -target.side.dx;
            dy = -target.side.dy;
            length = 1f;
        }
        grid.mark(path);
        return new EdgeRoute(pair.source.relation, simplified,
                target.anchorX, target.anchorY, dx / length, dy / length);
    }

    private static List<Integer> fallbackPath(int start, int goal, Grid grid) {
        List<Integer> path = new ArrayList<>();
        int sx = start % grid.width;
        int sy = start / grid.width;
        int gx = goal % grid.width;
        int gy = goal / grid.width;
        path.add(start);
        int x = sx;
        while (x != gx) {
            x += x < gx ? 1 : -1;
            path.add(sy * grid.width + x);
        }
        int y = sy;
        while (y != gy) {
            y += y < gy ? 1 : -1;
            path.add(y * grid.width + x);
        }
        return path;
    }

    private static List<EdgeRoute.Point> simplify(List<EdgeRoute.Point> raw) {
        List<EdgeRoute.Point> out = new ArrayList<>();
        for (EdgeRoute.Point point : raw) {
            if (!out.isEmpty()) {
                EdgeRoute.Point last = out.get(out.size() - 1);
                if (Math.abs(last.x - point.x) < 0.001f
                        && Math.abs(last.y - point.y) < 0.001f) {
                    continue;
                }
            }
            if (out.size() >= 2) {
                EdgeRoute.Point a = out.get(out.size() - 2);
                EdgeRoute.Point b = out.get(out.size() - 1);
                boolean sameX = Math.abs(a.x - b.x) < 0.001f
                        && Math.abs(b.x - point.x) < 0.001f;
                boolean sameY = Math.abs(a.y - b.y) < 0.001f
                        && Math.abs(b.y - point.y) < 0.001f;
                if (sameX || sameY) {
                    out.set(out.size() - 1, point);
                    continue;
                }
            }
            out.add(point);
        }
        if (out.size() == 1) {
            EdgeRoute.Point only = out.get(0);
            out.add(new EdgeRoute.Point(only.x, only.y));
        }
        return out;
    }

    private static final class Grid {
        final float[] xs;
        final float[] ys;
        final int width;
        final int height;
        final boolean[] blocked;
        final byte[] usedH;
        final byte[] usedV;
        final Map<Float, Integer> xIndex = new HashMap<>();
        final Map<Float, Integer> yIndex = new HashMap<>();

        Grid(List<NodeBox> boxes, List<Pair> pairs, float margin) {
            List<Float> xValues = new ArrayList<>();
            List<Float> yValues = new ArrayList<>();
            float minX = Float.POSITIVE_INFINITY;
            float minY = Float.POSITIVE_INFINITY;
            float maxX = Float.NEGATIVE_INFINITY;
            float maxY = Float.NEGATIVE_INFINITY;
            for (NodeBox box : boxes) {
                xValues.add(box.left() - margin);
                xValues.add(box.right() + margin);
                xValues.add(box.centerX());
                yValues.add(box.top() - margin);
                yValues.add(box.bottom() + margin);
                yValues.add(box.centerY());
                minX = Math.min(minX, box.left());
                minY = Math.min(minY, box.top());
                maxX = Math.max(maxX, box.right());
                maxY = Math.max(maxY, box.bottom());
            }
            for (Pair pair : pairs) {
                xValues.add(pair.source.stubX);
                yValues.add(pair.source.stubY);
                xValues.add(pair.target.stubX);
                yValues.add(pair.target.stubY);
                xValues.add(pair.source.anchorX);
                yValues.add(pair.source.anchorY);
                xValues.add(pair.target.anchorX);
                yValues.add(pair.target.anchorY);
            }
            float outer = margin * 2f;
            xValues.add(minX - outer);
            xValues.add(maxX + outer);
            yValues.add(minY - outer);
            yValues.add(maxY + outer);
            float[] bx = uniqueSorted(xValues);
            float[] by = uniqueSorted(yValues);
            float gapThreshold = margin * 1.5f;
            xs = withMidpoints(bx, gapThreshold);
            ys = withMidpoints(by, gapThreshold);
            width = xs.length;
            height = ys.length;
            blocked = new boolean[width * height];
            usedH = new byte[width * height];
            usedV = new byte[width * height];
            for (int i = 0; i < xs.length; i++) xIndex.put(xs[i], i);
            for (int i = 0; i < ys.length; i++) yIndex.put(ys[i], i);
            for (Pair pair : pairs) {
                markStub(pair.source);
                markStub(pair.target);
            }
            float epsilon = 0.001f;
            for (int yi = 0; yi < height; yi++) {
                float y = ys[yi];
                for (int xi = 0; xi < width; xi++) {
                    float x = xs[xi];
                    boolean inside = false;
                    for (NodeBox box : boxes) {
                        if (x > box.left() - margin + epsilon
                                && x < box.right() + margin - epsilon
                                && y > box.top() - margin + epsilon
                                && y < box.bottom() + margin - epsilon) {
                            inside = true;
                            break;
                        }
                    }
                    blocked[yi * width + xi] = inside;
                }
            }
        }

        private static float[] uniqueSorted(List<Float> values) {
            Collections.sort(values);
            List<Float> unique = new ArrayList<>(values.size());
            for (Float value : values) {
                if (unique.isEmpty() || Float.compare(unique.get(unique.size() - 1), value) != 0) {
                    unique.add(value);
                }
            }
            float[] result = new float[unique.size()];
            for (int i = 0; i < result.length; i++) result[i] = unique.get(i);
            return result;
        }

        private static float[] withMidpoints(float[] base, float minGap) {
            List<Float> values = new ArrayList<>(base.length * 4);
            for (int i = 0; i < base.length; i++) {
                values.add(base[i]);
                if (i + 1 < base.length) {
                    float gap = base[i + 1] - base[i];
                    if (gap > minGap) {
                        int parts = Math.min(4, (int) Math.ceil(gap / minGap));
                        for (int p = 1; p < parts; p++) {
                            values.add(base[i] + gap * p / parts);
                        }
                    }
                }
            }
            float[] result = new float[values.size()];
            for (int i = 0; i < result.length; i++) result[i] = values.get(i);
            return result;
        }

        int pointIndex(float x, float y) {
            Integer xi = xIndex.get(x);
            Integer yi = yIndex.get(y);
            if (xi == null) xi = nearest(xs, x);
            if (yi == null) yi = nearest(ys, y);
            return yi * width + xi;
        }

        private static int nearest(float[] values, float target) {
            int best = 0;
            float distance = Float.MAX_VALUE;
            for (int i = 0; i < values.length; i++) {
                float diff = Math.abs(values[i] - target);
                if (diff < distance) {
                    distance = diff;
                    best = i;
                }
            }
            return best;
        }

        EdgeRoute.Point point(int index) {
            int yi = index / width;
            int xi = index % width;
            return new EdgeRoute.Point(xs[xi], ys[yi]);
        }

        private void markStub(Endpoint endpoint) {
            int anchor = pointIndex(endpoint.anchorX, endpoint.anchorY);
            int stub = pointIndex(endpoint.stubX, endpoint.stubY);
            boolean horizontal = endpoint.side == Side.LEFT || endpoint.side == Side.RIGHT;
            if (horizontal) {
                usedH[anchor] = 1;
                usedH[stub] = 1;
            } else {
                usedV[anchor] = 1;
                usedV[stub] = 1;
            }
        }

        void mark(List<Integer> path) {
            for (int i = 0; i + 1 < path.size(); i++) {
                int a = path.get(i);
                int b = path.get(i + 1);
                int ax = a % width;
                int ay = a / width;
                int bx = b % width;
                int by = b / width;
                if (ay == by) {
                    usedH[a] = 1;
                    usedH[b] = 1;
                } else {
                    usedV[a] = 1;
                    usedV[b] = 1;
                }
            }
        }

        List<Integer> search(int start, int goal, int startDir, int goalDir, float density) {
            int states = width * height * 4;
            float[] dist = new float[states];
            int[] prev = new int[states];
            Arrays.fill(dist, Float.POSITIVE_INFINITY);
            Arrays.fill(prev, -1);
            float bendPenalty = 30f * density;
            float overlapPenalty = 700f * density;
            float crossPenalty = 1800f * density;
            PriorityQueue<QueueNode> queue = new PriorityQueue<>();
            int startState = start * 4 + startDir;
            dist[startState] = 0f;
            queue.add(new QueueNode(startState, 0f, Manhattan(start, goal)));
            int goalState = -1;
            while (!queue.isEmpty()) {
                QueueNode current = queue.poll();
                if (current.g > dist[current.state] + 0.0001f) continue;
                int point = current.state / 4;
                int dir = current.state % 4;
                if (point == goal && (dir == goalDir || start == goal)) {
                    goalState = current.state;
                    break;
                }
                int xi = point % width;
                int yi = point / width;
                for (int ndir = 0; ndir < 4; ndir++) {
                    int nx = xi + STEP_X[ndir];
                    int ny = yi + STEP_Y[ndir];
                    if (nx < 0 || ny < 0 || nx >= width || ny >= height) continue;
                    int nextPoint = ny * width + nx;
                    if (blocked[nextPoint] && nextPoint != goal) continue;
                    float length = ndir % 2 == 0
                            ? Math.abs(xs[nx] - xs[xi]) : Math.abs(ys[ny] - ys[yi]);
                    float cost = current.g + length;
                    if (ndir != dir) cost += bendPenalty;
                    if (nextPoint != goal && (usedH[nextPoint] != 0 || usedV[nextPoint] != 0)) {
                        boolean horizontal = ndir % 2 == 0;
                        if (horizontal) {
                            if (usedH[nextPoint] != 0) cost += overlapPenalty;
                            if (usedV[nextPoint] != 0) cost += crossPenalty;
                        } else {
                            if (usedV[nextPoint] != 0) cost += overlapPenalty;
                            if (usedH[nextPoint] != 0) cost += crossPenalty;
                        }
                    }
                    int nextState = nextPoint * 4 + ndir;
                    if (cost < dist[nextState]) {
                        dist[nextState] = cost;
                        prev[nextState] = current.state;
                        queue.add(new QueueNode(nextState, cost, cost + Manhattan(nextPoint, goal)));
                    }
                }
            }
            if (goalState < 0) return null;
            List<Integer> reversed = new ArrayList<>();
            int state = goalState;
            while (state >= 0) {
                reversed.add(state / 4);
                state = prev[state];
            }
            Collections.reverse(reversed);
            return reversed;
        }

        private float Manhattan(int from, int to) {
            int fx = from % width;
            int fy = from / width;
            int tx = to % width;
            int ty = to / width;
            return Math.abs(xs[fx] - xs[tx]) + Math.abs(ys[fy] - ys[ty]);
        }
    }

    private static final class QueueNode implements Comparable<QueueNode> {
        final int state;
        final float g;
        final float f;

        QueueNode(int state, float g, float f) {
            this.state = state;
            this.g = g;
            this.f = f;
        }

        @Override
        public int compareTo(QueueNode other) {
            int compare = Float.compare(f, other.f);
            return compare != 0 ? compare : Integer.compare(state, other.state);
        }
    }
}
