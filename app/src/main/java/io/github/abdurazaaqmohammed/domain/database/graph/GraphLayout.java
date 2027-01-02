package io.github.abdurazaaqmohammed.domain.database.graph;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Deterministic layered graph layout with separated connected components. */
public final class GraphLayout {

    private GraphLayout() {
    }

    public static LayoutResult layout(SchemaGraph graph, float density) {
        float d = density <= 0f ? 1f : density;
        if (graph.nodes.isEmpty()) {
            return new LayoutResult(graph, Collections.emptyList(), Collections.emptyList(), d);
        }
        List<SchemaNode> sortedNodes = new ArrayList<>(graph.nodes);
        sortedNodes.sort(Comparator.comparing((SchemaNode n) -> n.name.toLowerCase())
                .thenComparing(n -> n.name));
        Map<String, SchemaNode> nodeMap = new LinkedHashMap<>();
        for (SchemaNode node : sortedNodes) nodeMap.put(node.name, node);

        List<SchemaRelation> active = new ArrayList<>();
        for (SchemaRelation relation : graph.relations) {
            if (nodeMap.containsKey(relation.from) && nodeMap.containsKey(relation.to)) {
                active.add(relation);
            }
        }

        List<List<String>> components = buildComponents(sortedNodes, active);
        components.sort(Comparator
                .comparingInt((List<String> c) -> -c.size())
                .thenComparing(c -> c.get(0).toLowerCase()));

        List<ComponentLayout> layouts = new ArrayList<>();
        for (List<String> component : components) {
            layouts.add(layoutComponent(component, nodeMap, active, d));
        }

        float maxHeight = 0f;
        float totalWidth = 0f;
        float gap = GraphMetrics.dp(GraphMetrics.COMPONENT_GAP_DP, d);
        for (ComponentLayout layout : layouts) {
            maxHeight = Math.max(maxHeight, layout.height);
            totalWidth += layout.width;
        }
        totalWidth += gap * Math.max(0, layouts.size() - 1);
        float pad = GraphMetrics.dp(GraphMetrics.CANVAS_PAD_DP, d);
        float cursor = pad;
        Map<String, NodeBox> placed = new LinkedHashMap<>();
        for (ComponentLayout layout : layouts) {
            float offsetY = pad + (maxHeight - layout.height) / 2f;
            for (NodeBox box : layout.boxes) {
                float x = box.x + cursor;
                float y = box.y + offsetY;
                placed.put(box.node.name,
                        new NodeBox(box.node, x, y, box.width, box.height));
            }
            cursor += layout.width + gap;
        }
        List<NodeBox> boxes = new ArrayList<>();
        for (SchemaNode node : sortedNodes) boxes.add(placed.get(node.name));
        List<EdgeRoute> routes = GraphEdgeRouter.route(active, boxes, d);
        return new LayoutResult(graph, boxes, routes, d);
    }

    private static List<List<String>> buildComponents(List<SchemaNode> nodes,
                                                       List<SchemaRelation> relations) {
        Map<String, Set<String>> adjacency = new LinkedHashMap<>();
        for (SchemaNode node : nodes) adjacency.put(node.name, new LinkedHashSet<>());
        for (SchemaRelation relation : relations) {
            if (!relation.from.equals(relation.to)) {
                adjacency.get(relation.from).add(relation.to);
                adjacency.get(relation.to).add(relation.from);
            }
        }
        Set<String> visited = new HashSet<>();
        List<List<String>> components = new ArrayList<>();
        for (SchemaNode node : nodes) {
            if (!visited.add(node.name)) continue;
            List<String> component = new ArrayList<>();
            ArrayDeque<String> queue = new ArrayDeque<>();
            queue.add(node.name);
            while (!queue.isEmpty()) {
                String current = queue.removeFirst();
                component.add(current);
                List<String> neighbors = new ArrayList<>(adjacency.get(current));
                neighbors.sort(Comparator.comparing(String::toLowerCase));
                for (String neighbor : neighbors) {
                    if (visited.add(neighbor)) queue.addLast(neighbor);
                }
            }
            component.sort(Comparator.comparing(String::toLowerCase));
            components.add(component);
        }
        return components;
    }

    private static ComponentLayout layoutComponent(List<String> names,
                                                   Map<String, SchemaNode> nodeMap,
                                                   List<SchemaRelation> relations, float d) {
        Map<String, Float> widths = new HashMap<>();
        Map<String, Float> heights = new HashMap<>();
        for (String name : names) {
            SchemaNode node = nodeMap.get(name);
            widths.put(name, GraphMetrics.cardWidth(node, d));
            heights.put(name, GraphMetrics.cardHeight(node, d));
        }
        if (names.size() == 1) {
            String name = names.get(0);
            float w = widths.get(name);
            float h = heights.get(name);
            List<NodeBox> boxes = new ArrayList<>();
            boxes.add(new NodeBox(nodeMap.get(name), 0f, 0f, w, h));
            return new ComponentLayout(boxes, w, h);
        }

        Set<String> inComponent = new HashSet<>(names);
        Map<String, Set<String>> down = new LinkedHashMap<>();
        Map<String, Set<String>> up = new LinkedHashMap<>();
        for (String name : names) {
            down.put(name, new LinkedHashSet<>());
            up.put(name, new LinkedHashSet<>());
        }
        for (SchemaRelation relation : relations) {
            if (!inComponent.contains(relation.from) || !inComponent.contains(relation.to)) {
                continue;
            }
            if (relation.from.equals(relation.to)) continue;
            // Layering direction: referenced parent sits left of referencing child.
            down.get(relation.to).add(relation.from);
            up.get(relation.from).add(relation.to);
        }
        Map<String, Integer> layers = assignLayers(names, down, up);
        int maxLayer = 0;
        for (int layer : layers.values()) maxLayer = Math.max(maxLayer, layer);

        List<List<String>> byLayer = new ArrayList<>();
        for (int i = 0; i <= maxLayer; i++) byLayer.add(new ArrayList<>());
        for (String name : names) byLayer.get(layers.get(name)).add(name);
        for (List<String> layer : byLayer) {
            layer.sort(Comparator.comparing(String::toLowerCase));
        }
        orderLayers(byLayer, relations, inComponent, layers);

        float hGap = GraphMetrics.dp(GraphMetrics.H_GAP_DP, d);
        float vGap = GraphMetrics.dp(GraphMetrics.V_GAP_DP, d);
        float[] layerWidth = new float[byLayer.size()];
        float[] layerHeight = new float[byLayer.size()];
        float maxHeight = 0f;
        for (int i = 0; i < byLayer.size(); i++) {
            List<String> layer = byLayer.get(i);
            float w = 0f;
            float h = 0f;
            for (int j = 0; j < layer.size(); j++) {
                String name = layer.get(j);
                w = Math.max(w, widths.get(name));
                if (j > 0) h += vGap;
                h += heights.get(name);
            }
            layerWidth[i] = w;
            layerHeight[i] = h;
            maxHeight = Math.max(maxHeight, h);
        }

        List<NodeBox> boxes = new ArrayList<>();
        float xCursor = 0f;
        for (int i = 0; i < byLayer.size(); i++) {
            float yCursor = (maxHeight - layerHeight[i]) / 2f;
            for (String name : byLayer.get(i)) {
                float w = widths.get(name);
                float h = heights.get(name);
                float x = xCursor + (layerWidth[i] - w) / 2f;
                boxes.add(new NodeBox(nodeMap.get(name), x, yCursor, w, h));
                yCursor += h + vGap;
            }
            xCursor += layerWidth[i] + hGap;
        }
        float totalWidth = xCursor - hGap;
        boxes.sort(Comparator.comparing(b -> b.node.name.toLowerCase()));
        return new ComponentLayout(boxes, totalWidth, maxHeight);
    }

    private static Map<String, Integer> assignLayers(List<String> names,
                                                     Map<String, Set<String>> down,
                                                     Map<String, Set<String>> up) {
        List<String> order = new ArrayList<>();
        Set<String> visited = new HashSet<>();
        for (String name : names) {
            if (!visited.contains(name)) dfsOrder(name, down, visited, order);
        }
        Map<String, Integer> scc = new HashMap<>();
        int count = 0;
        for (int i = order.size() - 1; i >= 0; i--) {
            String name = order.get(i);
            if (!scc.containsKey(name)) {
                dfsAssign(name, up, scc, count);
                count++;
            }
        }
        List<Set<Integer>> sccDown = new ArrayList<>();
        for (int i = 0; i < count; i++) sccDown.add(new LinkedHashSet<>());
        int[] indegree = new int[count];
        for (String name : names) {
            int from = scc.get(name);
            for (String child : down.get(name)) {
                int to = scc.get(child);
                if (from != to && sccDown.get(from).add(to)) indegree[to]++;
            }
        }
        int[] sccLayer = new int[count];
        ArrayDeque<Integer> ready = new ArrayDeque<>();
        for (int i = 0; i < count; i++) {
            if (indegree[i] == 0) ready.add(i);
        }
        while (!ready.isEmpty()) {
            int current = ready.removeFirst();
            List<Integer> targets = new ArrayList<>(sccDown.get(current));
            Collections.sort(targets);
            for (int next : targets) {
                sccLayer[next] = Math.max(sccLayer[next], sccLayer[current] + 1);
                if (--indegree[next] == 0) ready.addLast(next);
            }
        }
        Map<String, Integer> layers = new HashMap<>();
        for (String name : names) layers.put(name, sccLayer[scc.get(name)]);
        return layers;
    }

    private static void dfsOrder(String name, Map<String, Set<String>> down,
                                 Set<String> visited, List<String> order) {
        visited.add(name);
        List<String> children = new ArrayList<>(down.get(name));
        Collections.sort(children);
        for (String child : children) {
            if (!visited.contains(child)) dfsOrder(child, down, visited, order);
        }
        order.add(name);
    }

    private static void dfsAssign(String name, Map<String, Set<String>> up,
                                  Map<String, Integer> scc, int id) {
        scc.put(name, id);
        List<String> parents = new ArrayList<>(up.get(name));
        Collections.sort(parents);
        for (String parent : parents) {
            if (!scc.containsKey(parent)) dfsAssign(parent, up, scc, id);
        }
    }

    private static void orderLayers(List<List<String>> byLayer,
                                    List<SchemaRelation> relations,
                                    Set<String> inComponent,
                                    Map<String, Integer> layers) {
        Map<String, List<String>> neighbors = new HashMap<>();
        for (String name : inComponent) neighbors.put(name, new ArrayList<>());
        List<String[]> edges = new ArrayList<>();
        for (SchemaRelation relation : relations) {
            if (!inComponent.contains(relation.from) || !inComponent.contains(relation.to)) {
                continue;
            }
            if (relation.from.equals(relation.to)) continue;
            neighbors.get(relation.from).add(relation.to);
            neighbors.get(relation.to).add(relation.from);
            edges.add(new String[]{relation.from, relation.to});
        }
        Map<String, Integer> position = new HashMap<>();
        updatePositions(byLayer, position);
        int bestCrossings = countCrossings(edges, layers, position, byLayer.size());
        List<List<String>> best = copyLayers(byLayer);
        for (int iteration = 0; iteration < 6; iteration++) {
            for (int i = 1; i < byLayer.size(); i++) {
                sortLayerByBarycenter(byLayer.get(i), byLayer.get(i - 1),
                        neighbors, position);
                updatePositions(byLayer, position);
            }
            for (int i = byLayer.size() - 2; i >= 0; i--) {
                sortLayerByBarycenter(byLayer.get(i), byLayer.get(i + 1),
                        neighbors, position);
                updatePositions(byLayer, position);
            }
            int crossings = countCrossings(edges, layers, position, byLayer.size());
            if (crossings < bestCrossings) {
                bestCrossings = crossings;
                best = copyLayers(byLayer);
            }
        }
        for (int i = 0; i < byLayer.size(); i++) {
            byLayer.get(i).clear();
            byLayer.get(i).addAll(best.get(i));
        }
    }

    private static void sortLayerByBarycenter(List<String> layer, List<String> reference,
                                              Map<String, List<String>> neighbors,
                                              Map<String, Integer> position) {
        Map<String, Double> barycenter = new HashMap<>();
        for (String name : layer) {
            double sum = 0.0;
            int count = 0;
            for (String neighbor : neighbors.get(name)) {
                Integer pos = position.get(neighbor);
                if (pos != null && reference.contains(neighbor)) {
                    sum += pos;
                    count++;
                }
            }
            barycenter.put(name, count == 0 ? position.getOrDefault(name, 0) : sum / count);
        }
        Map<String, Integer> current = new HashMap<>();
        for (int i = 0; i < layer.size(); i++) current.put(layer.get(i), i);
        layer.sort(Comparator
                .comparingDouble((String n) -> barycenter.get(n))
                .thenComparingInt(n -> current.get(n))
                .thenComparing((String s) -> s.toLowerCase()));
    }

    private static void updatePositions(List<List<String>> byLayer,
                                        Map<String, Integer> position) {
        for (List<String> layer : byLayer) {
            for (int i = 0; i < layer.size(); i++) position.put(layer.get(i), i);
        }
    }

    private static List<List<String>> copyLayers(List<List<String>> byLayer) {
        List<List<String>> copy = new ArrayList<>();
        for (List<String> layer : byLayer) copy.add(new ArrayList<>(layer));
        return copy;
    }

    private static int countCrossings(List<String[]> edges,
                                      Map<String, Integer> layers,
                                      Map<String, Integer> position, int layerCount) {
        int crossings = 0;
        for (int layer = 0; layer + 1 < layerCount; layer++) {
            List<int[]> adjacent = new ArrayList<>();
            for (String[] edge : edges) {
                int a = layers.get(edge[0]);
                int b = layers.get(edge[1]);
                if (a == layer && b == layer + 1) {
                    adjacent.add(new int[]{position.get(edge[0]), position.get(edge[1]),
                            edge[0].hashCode(), edge[1].hashCode()});
                } else if (b == layer && a == layer + 1) {
                    adjacent.add(new int[]{position.get(edge[1]), position.get(edge[0]),
                            edge[1].hashCode(), edge[0].hashCode()});
                }
            }
            for (int i = 0; i < adjacent.size(); i++) {
                for (int j = i + 1; j < adjacent.size(); j++) {
                    int[] first = adjacent.get(i);
                    int[] second = adjacent.get(j);
                    if (first[2] == second[2] || first[3] == second[3]) continue;
                    boolean firstBefore = first[0] < second[0];
                    boolean targetBefore = first[1] < second[1];
                    if (firstBefore != targetBefore) crossings++;
                }
            }
        }
        return crossings;
    }

    private static final class ComponentLayout {
        final List<NodeBox> boxes;
        final float width;
        final float height;

        ComponentLayout(List<NodeBox> boxes, float width, float height) {
            this.boxes = boxes;
            this.width = width;
            this.height = height;
        }
    }
}
