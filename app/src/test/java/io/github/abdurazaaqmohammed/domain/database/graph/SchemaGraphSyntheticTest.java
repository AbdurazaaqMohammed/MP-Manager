package io.github.abdurazaaqmohammed.domain.database.graph;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Stress checks extraction, cycles, disconnected parts, inference, and layout at 40+ tables. */
public class SchemaGraphSyntheticTest {

    @Test
    public void fortyPlusTablesStayOverlapFreeAndDeterministic() throws Exception {
        Path dir = Files.createTempDirectory("mp_graph_stress_");
        Path file = dir.resolve("stress.sqlite");
        try {
            createDatabase(file);
            String url = "jdbc:sqlite:file:" + file.toAbsolutePath() + "?mode=ro&immutable=1";
            SchemaGraph full;
            try (JdbcSchemaSource source = new JdbcSchemaSource(url)) {
                full = SchemaExtractor.extract(source);
            }
            int tableCount = 0;
            for (SchemaNode node : full.nodes) {
                if (!node.view) tableCount++;
            }
            assertTrue("Expected 40+ tables, got " + tableCount, tableCount >= 40);
            assertNotNull("Cycle table", full.node("ring_a"));
            assertNotNull("Cycle table", full.node("ring_b"));
            assertNotNull("Cycle table", full.node("ring_c"));
            assertNotNull("Self reference table", full.node("self_ref"));
            assertNotNull("Chain end table", full.node("chain_5_5"));
            assertNotNull("Star leaf table", full.node("star_1_leaf_2"));
            assertNotNull("Disconnected table", full.node("island_4"));
            SchemaGraph visible = full.visible(false, false);
            assertEquals(full.nodes.size() - 1, visible.nodes.size());

            SchemaGraph inferredGraph = full.visible(false, false);
            assertTrue("Expected inferred relation", inferredGraph.inferredRelationCount() >= 1);
            SchemaRelation inferred = null;
            for (SchemaRelation relation : inferredGraph.relations) {
                if (relation.inferred) {
                    inferred = relation;
                    break;
                }
            }
            assertNotNull(inferred);
            assertEquals("orders", inferred.from);
            assertEquals("customers", inferred.to);
            assertEquals(Arrays.asList("customer_id"), inferred.fromColumns);
            assertEquals(Arrays.asList("id"), inferred.toColumns);

            SchemaNode bridge = full.node("order_tags");
            assertEquals("Junction", bridge.badge());
            assertTrue(bridge.compositePrimaryKey());
            assertTrue(bridge.withoutRowId);
            assertEquals(Arrays.asList("order_id", "tag_id"), bridge.primaryKeyColumns);
            assertEquals(2, bridge.foreignKeys.size());

            long start = System.nanoTime();
            LayoutResult layout = GraphLayout.layout(inferredGraph, 2f);
            long elapsedMs = (System.nanoTime() - start) / 1_000_000L;
            LayoutMetrics metrics = LayoutMetrics.analyze(layout);
            System.out.println("stress nodes=" + metrics.nodeCount + " edges=" + metrics.edgeCount
                    + " overlaps=" + metrics.overlaps + " edgeNode=" + metrics.edgeNodeCrossings
                    + " edgeCross=" + metrics.edgeCrossings + " edgeOvl=" + metrics.edgeOverlaps
                    + " invalid=" + metrics.invalidEndpoints + " nonFinite=" + metrics.nonFinite
                    + " ms=" + elapsedMs + " bounds=" + layout.width() + "x" + layout.height());
            assertEquals(0, metrics.overlaps);
            assertEquals(0, metrics.edgeNodeCrossings);
            assertEquals(0, metrics.edgeCrossings);
            assertEquals(0, metrics.edgeOverlaps);
            assertEquals(0, metrics.invalidEndpoints);
            assertEquals(0, metrics.nonFinite);
            assertTrue("Stress layout too slow: " + elapsedMs + "ms", elapsedMs < 20_000L);
            assertTrue(Float.isFinite(layout.width()) && Float.isFinite(layout.height()));

            LayoutResult again = GraphLayout.layout(inferredGraph, 2f);
            assertEquals(signature(layout), signature(again));

            String svg = GraphSvgExporter.toSvg(layout);
            assertTrue(svg.contains("stroke-dasharray"));
            assertTrue(svg.contains("Junction"));
            assertTrue(svg.contains("customers"));
            assertTrue(svg.contains("ring_c"));
            assertTrue(svg.contains("island_4"));
            assertFalse(svg.contains("view_orders"));
        } finally {
            deleteTree(dir);
        }
    }

    private static String signature(LayoutResult layout) {
        StringBuilder out = new StringBuilder();
        for (NodeBox box : layout.boxes) {
            out.append(box.node.name).append(':').append(Float.floatToIntBits(box.x))
                    .append(',').append(Float.floatToIntBits(box.y)).append(',')
                    .append(Float.floatToIntBits(box.width)).append(',')
                    .append(Float.floatToIntBits(box.height)).append(';');
        }
        for (EdgeRoute edge : layout.edges) {
            out.append(edge.relation.id).append('@');
            for (EdgeRoute.Point point : edge.points) {
                out.append(Float.floatToIntBits(point.x)).append(',')
                        .append(Float.floatToIntBits(point.y)).append(' ');
            }
            out.append(';');
        }
        return out.toString();
    }

    private static void createDatabase(Path file) throws Exception {
        Class.forName("org.sqlite.JDBC");
        List<String> ddl = new ArrayList<>();
        for (int chain = 0; chain < 6; chain++) {
            ddl.add("CREATE TABLE chain_" + chain + "_0 (id INTEGER PRIMARY KEY, "
                    + "name TEXT NOT NULL)");
            for (int level = 1; level < 6; level++) {
                ddl.add("CREATE TABLE chain_" + chain + "_" + level
                        + " (id INTEGER PRIMARY KEY, prev_id INTEGER REFERENCES chain_"
                        + chain + "_" + (level - 1) + "(id), label TEXT)");
            }
        }
        for (int star = 0; star < 2; star++) {
            ddl.add("CREATE TABLE star_" + star + "_root (id INTEGER PRIMARY KEY, "
                    + "name TEXT NOT NULL)");
            for (int leaf = 0; leaf < 3; leaf++) {
                ddl.add("CREATE TABLE star_" + star + "_leaf_" + leaf
                        + " (id INTEGER PRIMARY KEY, root_id INTEGER REFERENCES star_"
                        + star + "_root(id), note TEXT)");
            }
        }
        ddl.add("CREATE TABLE customers (id INTEGER PRIMARY KEY, name TEXT NOT NULL)");
        ddl.add("CREATE TABLE orders (id INTEGER PRIMARY KEY, customer_id INTEGER NOT NULL)");
        ddl.add("CREATE TABLE tags (id INTEGER PRIMARY KEY, name TEXT)");
        ddl.add("CREATE TABLE order_tags (order_id INTEGER NOT NULL REFERENCES orders(id), "
                + "tag_id INTEGER NOT NULL REFERENCES tags(id), "
                + "PRIMARY KEY (order_id, tag_id)) WITHOUT ROWID");
        ddl.add("CREATE VIEW view_orders AS SELECT o.id, c.name FROM orders o "
                + "JOIN customers c ON c.id = o.customer_id");
        for (int i = 0; i < 5; i++) {
            String self = i == 0 ? "" : "parent_id INTEGER REFERENCES island_" + (i - 1) + "(id), ";
            ddl.add("CREATE TABLE island_" + i + " (id INTEGER PRIMARY KEY, " + self
                    + "label TEXT)");
        }
        ddl.add("CREATE TABLE ring_a (id INTEGER PRIMARY KEY, "
                + "b_id INTEGER REFERENCES ring_b(id))");
        ddl.add("CREATE TABLE ring_b (id INTEGER PRIMARY KEY, "
                + "c_id INTEGER REFERENCES ring_c(id))");
        ddl.add("CREATE TABLE ring_c (id INTEGER PRIMARY KEY, "
                + "a_id INTEGER REFERENCES ring_a(id))");
        ddl.add("CREATE TABLE self_ref (id INTEGER PRIMARY KEY, "
                + "parent_id INTEGER REFERENCES self_ref(id), title TEXT)");
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file);
             Statement statement = connection.createStatement()) {
            for (String sql : ddl) statement.executeUpdate(sql);
        }
    }

    private static void deleteTree(Path dir) throws Exception {
        if (!Files.exists(dir)) return;
        Files.walk(dir).sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
            try {
                Files.deleteIfExists(path);
            } catch (Exception ignored) {
            }
        });
    }
}
