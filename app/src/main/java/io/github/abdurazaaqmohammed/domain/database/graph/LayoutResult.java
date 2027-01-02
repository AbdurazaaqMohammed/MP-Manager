package io.github.abdurazaaqmohammed.domain.database.graph;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Immutable node boxes, routed edges, and bounds for one graph rendering. */
public final class LayoutResult {

    public final SchemaGraph graph;
    public final List<NodeBox> boxes;
    public final List<EdgeRoute> edges;
    public final float minX;
    public final float minY;
    public final float maxX;
    public final float maxY;
    public final float density;
    private final Map<String, NodeBox> boxesByName;

    public LayoutResult(SchemaGraph graph, List<NodeBox> boxes, List<EdgeRoute> edges,
                        float density) {
        this.graph = graph;
        this.boxes = Collections.unmodifiableList(new ArrayList<>(boxes));
        this.edges = Collections.unmodifiableList(new ArrayList<>(edges));
        this.density = density;
        Map<String, NodeBox> map = new LinkedHashMap<>();
        float minXv = Float.POSITIVE_INFINITY;
        float minYv = Float.POSITIVE_INFINITY;
        float maxXv = Float.NEGATIVE_INFINITY;
        float maxYv = Float.NEGATIVE_INFINITY;
        for (NodeBox box : boxes) {
            map.put(box.node.name, box);
            minXv = Math.min(minXv, box.left());
            minYv = Math.min(minYv, box.top());
            maxXv = Math.max(maxXv, box.right());
            maxYv = Math.max(maxYv, box.bottom());
        }
        for (EdgeRoute edge : this.edges) {
            for (EdgeRoute.Point point : edge.points) {
                minXv = Math.min(minXv, point.x);
                minYv = Math.min(minYv, point.y);
                maxXv = Math.max(maxXv, point.x);
                maxYv = Math.max(maxYv, point.y);
            }
        }
        if (boxes.isEmpty()) {
            minXv = minYv = maxXv = maxYv = 0f;
        }
        this.minX = minXv;
        this.minY = minYv;
        this.maxX = maxXv;
        this.maxY = maxYv;
        this.boxesByName = Collections.unmodifiableMap(map);
    }

    public NodeBox box(String nodeName) {
        return boxesByName.get(nodeName);
    }

    public float width() {
        return maxX - minX;
    }

    public float height() {
        return maxY - minY;
    }

    public List<EdgeRoute> edgesFor(String nodeName) {
        List<EdgeRoute> out = new ArrayList<>();
        for (EdgeRoute edge : edges) {
            if (edge.relation.from.equals(nodeName) || edge.relation.to.equals(nodeName)) {
                out.add(edge);
            }
        }
        return out;
    }
}
