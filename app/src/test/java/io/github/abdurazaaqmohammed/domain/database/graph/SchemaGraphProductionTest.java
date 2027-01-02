package io.github.abdurazaaqmohammed.domain.database.graph;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Assume;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import javax.xml.parsers.DocumentBuilderFactory;

/** Verifies schema extraction, layout safety, and DB immutability on production data. */
public class SchemaGraphProductionTest {

    static final String DB_PATH =
            "/storage/emulated/0/Download/somadhan_practice_questions_prod.sqlite";
    static final String SHA256 =
            "4bb81a7ca94398f0dc0d32bcb81cfb8bc988edd3183fa3fb89e5a2abcb2a9f82";
    static final long DB_SIZE = 295_890_944L;
    static final String SVG_PATH = "/tmp/mp_manager_graph_preview.svg";
    private static final Pattern ALLOWED_SQL = Pattern.compile(
            "^(SELECT type, name, sql FROM sqlite_master"
                    + " WHERE type IN \\('table','view'\\) ORDER BY name COLLATE NOCASE, name"
                    + "|PRAGMA table_info\\(\"[^\"]+\"\\)"
                    + "|PRAGMA foreign_key_list\\(\"[^\"]+\"\\)"
                    + "|PRAGMA index_list\\(\"[^\"]+\"\\)"
                    + "|PRAGMA index_info\\(\"[^\"]+\"\\))$");

    @Test
    public void productionSchemaAndLayoutAreSafe() throws Exception {
        Path db = Paths.get(DB_PATH);
        Assume.assumeTrue("Production fixture is absent", Files.isRegularFile(db));
        long sizeBefore = Files.size(db);
        String hashBefore = sha256(db);
        assertEquals("Unexpected fixture size", DB_SIZE, sizeBefore);
        assertEquals("Unexpected fixture hash", SHA256, hashBefore);
        assertNoSidecars(db);

        String url = "jdbc:sqlite:file:" + DB_PATH + "?mode=ro&immutable=1";
        try (JdbcSchemaSource source = new JdbcSchemaSource(url)) {
            RecordingSource recorder = new RecordingSource(source);
            SchemaGraph graph = SchemaExtractor.extract(recorder);
            recorder.assertOnlyLightweightQueries();
            assertProductionSchema(graph);

            LayoutResult defaultLayout = assertLayout(graph, true, false);
            assertLayout(graph, true, true);
            assertLayout(graph, false, false);
            assertLayout(graph, false, true);
            assertDeterministic(graph);
            assertPerformanceAndHeap(graph);
            writeSvg(defaultLayout);
        }

        assertEquals("Fixture size changed", DB_SIZE, Files.size(db));
        assertEquals("Fixture bytes changed", SHA256, sha256(db));
        assertNoSidecars(db);
    }

    private static void assertProductionSchema(SchemaGraph graph) {
        assertEquals(15, graph.nodes.size());
        assertEquals(9, graph.relations.size());
        assertEquals(0, graph.inferredRelationCount());

        Map<String, String> expectedTypes = new HashMap<>();
        for (String table : Arrays.asList("subjects", "exam_sets", "topic_groups",
                "topic_labels", "questions", "question_media",
                "questions_fts_config", "questions_fts_data", "questions_fts_docsize",
                "questions_fts_idx", "sqlite_stat1")) {
            expectedTypes.put(table, "Table");
        }
        expectedTypes.put("question_exam_sets", "Junction");
        expectedTypes.put("questions_fts", "FTS");
        expectedTypes.put("v_questions", "View");
        expectedTypes.put("v_question_exams", "View");
        assertEquals(15, expectedTypes.size());

        for (Map.Entry<String, String> entry : expectedTypes.entrySet()) {
            SchemaNode node = graph.node(entry.getKey());
            assertNotNull("Missing node " + entry.getKey(), node);
            assertEquals("Badge for " + entry.getKey(), entry.getValue(), node.badge());
        }
        assertEquals("Junction", graph.node("question_exam_sets").badge());
        assertTrue(graph.node("question_exam_sets").junction);
        assertFalse(graph.node("question_media").junction);
        assertTrue(graph.node("question_media").withoutRowId);
        assertTrue(graph.node("question_exam_sets").withoutRowId);
        assertTrue(graph.node("questions_fts").fts);
        assertTrue(graph.node("questions_fts").virtual);
        assertFalse(graph.node("questions_fts").internal);
        assertTrue(graph.node("v_questions").view);
        assertTrue(graph.node("v_question_exams").view);

        Set<String> internal = new LinkedHashSet<>(Arrays.asList(
                "questions_fts_config", "questions_fts_data", "questions_fts_docsize",
                "questions_fts_idx", "sqlite_stat1"));
        for (SchemaNode node : graph.nodes) {
            assertEquals("Internal flag for " + node.name,
                    internal.contains(node.name), node.internal);
        }

        SchemaGraph viewsOnly = graph.visible(true, false);
        assertEquals(10, viewsOnly.nodes.size());
        assertEquals(9, viewsOnly.relations.size());
        assertEquals(8, graph.visible(false, false).nodes.size());
        assertEquals(15, graph.visible(true, true).nodes.size());
        assertEquals(13, graph.visible(false, true).nodes.size());
        assertNull(graph.visible(true, false).node("questions_fts_data"));
        assertNotNull(graph.visible(true, true).node("questions_fts_data"));
        assertNull(graph.visible(false, true).node("v_questions"));

        assertColumns(graph);
        assertRelations(graph);
        assertViews(graph);
    }

    private static void assertColumns(SchemaGraph graph) {
        SchemaNode subjects = graph.node("subjects");
        assertEquals(Arrays.asList("id"), subjects.primaryKeyColumns);
        assertTrue(subjects.column("id").primaryKey());
        assertTrue(subjects.column("name").notNull);
        assertTrue(subjects.column("name").unique);
        assertFalse(subjects.column("name").primaryKey());
        assertEquals(1, subjects.indexes.size());
        assertEquals(Arrays.asList("name"), subjects.indexes.get(0).columns);
        assertTrue(subjects.indexes.get(0).unique);

        SchemaNode labels = graph.node("topic_labels");
        assertEquals(2, labels.indexes.size());
        assertTrue(labels.column("topic_group_id").indicators().contains("FK"));
        assertTrue(labels.column("topic_group_id").indicators().contains("NOT NULL"));
        assertTrue(labels.column("topic_group_id").foreignKey);
        assertNull(labels.column("topic_label_id"));
        assertFalse(labels.column("name").unique);

        SchemaNode questions = graph.node("questions");
        assertEquals(21, questions.columns.size());
        assertEquals(7, questions.indexes.size());
        assertEquals(4, questions.foreignKeys.size());
        assertEquals("INTEGER", questions.column("id").typeLabel());
        assertTrue(questions.column("id").primaryKey());
        for (String fk : Arrays.asList("exam_set_id", "topic_label_id", "topic_id",
                "subject_id")) {
            assertTrue(fk + " should be FK", questions.column(fk).foreignKey);
        }
        assertFalse(questions.column("sub_topic_id").foreignKey);
        assertFalse(questions.column("admin_id").foreignKey);
        assertTrue(questions.column("question_text").notNull);
        assertTrue(questions.column("answer").notNull);
        assertTrue(questions.column("question_text").indicators().contains("NOT NULL"));
        assertFalse(questions.column("id2").primaryKey());
        Map<String, List<String>> indexColumns = new HashMap<>();
        for (SchemaIndex index : questions.indexes) {
            indexColumns.put(index.name, index.columns);
        }
        assertEquals(Arrays.asList("id2"), indexColumns.get("idx_questions_id2"));
        assertEquals(Arrays.asList("is_active", "subject_id", "topic_id"),
                indexColumns.get("idx_questions_active_subject_topic"));

        SchemaNode media = graph.node("question_media");
        assertEquals(Arrays.asList("question_id", "kind"), media.primaryKeyColumns);
        assertTrue(media.compositePrimaryKey());
        assertEquals(3, media.columns.size());
        assertTrue(media.column("question_id").primaryKey());
        assertTrue(media.column("kind").primaryKey());
        assertTrue(media.column("question_id").notNull);
        assertTrue(media.column("question_id").foreignKey);
        assertTrue(media.column("url").notNull);
        assertEquals(1, media.indexes.size());
        assertEquals("pk", media.indexes.get(0).origin);
        assertEquals(Arrays.asList("question_id", "kind"), media.indexes.get(0).columns);

        SchemaNode junction = graph.node("question_exam_sets");
        assertEquals(Arrays.asList("question_id", "exam_set_id"),
                junction.primaryKeyColumns);
        assertTrue(junction.compositePrimaryKey());
        assertEquals(2, junction.foreignKeys.size());
        assertEquals("0", junction.column("is_primary").defaultValue);
        SchemaNode stat = graph.node("sqlite_stat1");
        assertEquals(3, stat.columns.size());
        assertEquals("ANY", stat.columns.get(0).typeLabel());
    }

    private static void assertRelations(SchemaGraph graph) {
        Set<String> expected = new HashSet<>(Arrays.asList(
                "question_exam_sets.exam_set_id->exam_sets.id",
                "question_exam_sets.question_id->questions.id",
                "question_media.question_id->questions.id",
                "questions.exam_set_id->exam_sets.id",
                "questions.topic_label_id->topic_labels.id",
                "questions.topic_id->topic_groups.id",
                "questions.subject_id->subjects.id",
                "topic_groups.subject_id->subjects.id",
                "topic_labels.topic_group_id->topic_groups.id"));
        Set<String> actual = new HashSet<>();
        for (SchemaRelation relation : graph.relations) {
            assertFalse(relation.inferred);
            assertEquals(1, relation.fromColumns.size());
            assertEquals(1, relation.toColumns.size());
            actual.add(relation.from + "." + relation.fromColumns.get(0)
                    + "->" + relation.to + "." + relation.toColumns.get(0));
        }
        assertEquals(expected, actual);
        SchemaForeignKey cascade = null;
        for (SchemaForeignKey fk : graph.node("question_media").foreignKeys) {
            cascade = fk;
        }
        assertNotNull(cascade);
        assertEquals("CASCADE", cascade.onDelete);
        assertEquals("questions", cascade.toTable);
    }

    private static void assertViews(SchemaGraph graph) {
        SchemaNode vq = graph.node("v_questions");
        assertEquals(27, vq.columns.size());
        assertTrue(vq.foreignKeys.isEmpty());
        assertTrue(vq.indexes.isEmpty());
        assertEquals("View", vq.badge());
        SchemaNode vqe = graph.node("v_question_exams");
        assertEquals(6, vqe.columns.size());
        assertTrue(vqe.foreignKeys.isEmpty());
        assertEquals("View", vqe.badge());
    }

    private static LayoutResult assertLayout(SchemaGraph full, boolean showViews,
                                             boolean showInternal) {
        SchemaGraph graph = full.visible(showViews, showInternal);
        LayoutResult result = GraphLayout.layout(graph, 2f);
        LayoutMetrics metrics = LayoutMetrics.analyze(result);
        assertEquals(graph.nodes.size(), metrics.nodeCount);
        assertEquals(graph.relations.size(), metrics.edgeCount);
        assertEquals("overlaps " + showViews + "/" + showInternal, 0, metrics.overlaps);
        assertEquals("edgeNode " + showViews + "/" + showInternal, 0,
                metrics.edgeNodeCrossings);
        assertEquals("edgeCross " + showViews + "/" + showInternal, 0,
                metrics.edgeCrossings);
        assertEquals("edgeOverlap " + showViews + "/" + showInternal, 0,
                metrics.edgeOverlaps);
        assertEquals("invalidEndpoints", 0, metrics.invalidEndpoints);
        assertEquals("nonFinite", 0, metrics.nonFinite);
        assertTrue("Layout width finite", Float.isFinite(result.width()));
        assertTrue("Layout height finite", Float.isFinite(result.height()));
        assertTrue("Layout has width", result.width() > 0f);
        assertTrue("Layout has height", result.height() > 0f);
        for (NodeBox box : result.boxes) {
            assertTrue("Card width", box.width > 0f && Float.isFinite(box.width));
            assertTrue("Card height", box.height > 0f && Float.isFinite(box.height));
            for (EdgeRoute edge : result.edges) {
                assertTrue(edge.points.size() >= 2);
                for (EdgeRoute.Point point : edge.points) {
                    assertTrue(Float.isFinite(point.x) && Float.isFinite(point.y));
                }
                assertTrue(Float.isFinite(edge.arrowX) && Float.isFinite(edge.arrowY));
                float dirLen = (float) Math.sqrt(edge.arrowDirX * edge.arrowDirX
                        + edge.arrowDirY * edge.arrowDirY);
                assertEquals(1f, dirLen, 0.001f);
            }
        }
        if (showViews && !showInternal) {
            assertTrue("Main component is wide", result.width() > 1200f);
            SchemaNode questions = graph.node("questions");
            NodeBox box = result.box("questions");
            assertEquals("Card width matches compact metrics",
                    GraphMetrics.cardWidth(questions, 2f), box.width, 0.01f);
            assertEquals("Card height matches compact metrics",
                    GraphMetrics.cardHeight(questions, 2f), box.height, 0.01f);
            assertTrue("Wide table card stays compact", box.height < 450f);
            assertEquals("Key columns and overflow line", 6,
                    GraphMetrics.displayColumns(questions).size()
                            + (GraphMetrics.overflowLabel(questions) == null ? 0 : 1));
            assertEquals("+16 more columns", GraphMetrics.overflowLabel(questions));
            assertNotNull("Views packed separately", result.box("v_questions"));
        }
        return result;
    }

    private static void assertDeterministic(SchemaGraph full) {
        SchemaGraph graph = full.visible(true, false);
        LayoutResult first = GraphLayout.layout(graph, 2f);
        LayoutResult second = GraphLayout.layout(graph, 2f);
        assertEquals(first.boxes.size(), second.boxes.size());
        for (int i = 0; i < first.boxes.size(); i++) {
            NodeBox a = first.boxes.get(i);
            NodeBox b = second.boxes.get(i);
            assertEquals(a.node.name, b.node.name);
            assertEquals(Float.floatToIntBits(a.x), Float.floatToIntBits(b.x));
            assertEquals(Float.floatToIntBits(a.y), Float.floatToIntBits(b.y));
            assertEquals(Float.floatToIntBits(a.width), Float.floatToIntBits(b.width));
            assertEquals(Float.floatToIntBits(a.height), Float.floatToIntBits(b.height));
        }
        assertEquals(first.edges.size(), second.edges.size());
        for (int i = 0; i < first.edges.size(); i++) {
            EdgeRoute a = first.edges.get(i);
            EdgeRoute b = second.edges.get(i);
            assertEquals(a.relation.id, b.relation.id);
            assertEquals(a.points.size(), b.points.size());
            for (int p = 0; p < a.points.size(); p++) {
                assertEquals(Float.floatToIntBits(a.points.get(p).x),
                        Float.floatToIntBits(b.points.get(p).x));
                assertEquals(Float.floatToIntBits(a.points.get(p).y),
                        Float.floatToIntBits(b.points.get(p).y));
            }
            assertEquals(Float.floatToIntBits(a.arrowX), Float.floatToIntBits(b.arrowX));
            assertEquals(Float.floatToIntBits(a.arrowY), Float.floatToIntBits(b.arrowY));
        }
    }

    private static void assertPerformanceAndHeap(SchemaGraph full) {
        SchemaGraph graph = full.visible(true, false);
        forceGc();
        long heapBefore = usedHeap();
        long start = System.nanoTime();
        LayoutResult layout = GraphLayout.layout(graph, 2f);
        long elapsedMs = (System.nanoTime() - start) / 1_000_000L;
        long heapAfter = usedHeap();
        long delta = heapAfter - heapBefore;
        System.out.println("production layout ms=" + elapsedMs
                + " heapDeltaBytes=" + delta + " boxes=" + layout.boxes.size()
                + " edges=" + layout.edges.size());
        assertTrue("Layout too slow: " + elapsedMs + "ms", elapsedMs < 5000L);
        assertTrue("Layout heap delta too high: " + delta, delta < 64L * 1024L * 1024L);
    }

    private static void forceGc() {
        for (int i = 0; i < 3; i++) {
            System.gc();
        }
    }

    private static long usedHeap() {
        Runtime runtime = Runtime.getRuntime();
        return runtime.totalMemory() - runtime.freeMemory();
    }

    private static void writeSvg(LayoutResult layout) throws Exception {
        String svg = GraphSvgExporter.toSvg(layout);
        Path target = Paths.get(SVG_PATH);
        Files.write(target, svg.getBytes(StandardCharsets.UTF_8));
        assertTrue(Files.size(target) > 10_000L);
        assertTrue(svg.startsWith("<?xml"));
        assertTrue(svg.contains("<svg "));
        assertTrue(svg.contains("Database schema"));
        assertTrue(svg.contains("questions"));
        assertTrue(svg.contains("v_questions"));
        assertTrue(svg.contains("+16 more columns"));
        assertTrue(svg.contains("Primary key"));
        assertTrue(svg.contains("Foreign key"));
        assertTrue(svg.contains("Many"));
        assertTrue(svg.contains("One"));
        assertTrue(svg.contains("Inferred"));
        assertTrue(svg.contains("subject_id \u2192 id"));
        assertTrue("Legend shows dashed inferred style",
                svg.contains("stroke-dasharray=\"4 3\""));
        assertFalse("Explicit edges are solid", svg.contains("stroke-dasharray=\"6 5\""));
        assertFalse(svg.contains("questions_fts_data"));
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.newDocumentBuilder().parse(new ByteArrayInputStream(svg.getBytes(
                StandardCharsets.UTF_8)));
        System.out.println("wrote " + SVG_PATH + " bytes=" + Files.size(target));
    }

    private static void assertNoSidecars(Path db) {
        for (String suffix : new String[]{"-wal", "-shm", "-journal"}) {
            File sidecar = new File(db.toString() + suffix);
            assertFalse("Unexpected sidecar " + sidecar, sidecar.exists());
        }
    }

    static String sha256(Path file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] buffer = new byte[1 << 16];
        try (java.io.InputStream in = Files.newInputStream(file)) {
            int read;
            while ((read = in.read(buffer)) > 0) digest.update(buffer, 0, read);
        }
        byte[] hash = digest.digest();
        StringBuilder out = new StringBuilder(hash.length * 2);
        for (byte value : hash) out.append(String.format("%02x", value));
        return out.toString();
    }

    private static final class RecordingSource implements SchemaSource {
        private final SchemaSource delegate;
        private final List<String> queries = new ArrayList<>();

        RecordingSource(SchemaSource delegate) {
            this.delegate = delegate;
        }

        @Override
        public Cursor query(String sql) {
            queries.add(sql);
            return delegate.query(sql);
        }

        void assertOnlyLightweightQueries() {
            assertFalse("No queries recorded", queries.isEmpty());
            for (String sql : queries) {
                assertTrue("Unexpected query: " + sql, ALLOWED_SQL.matcher(sql).matches());
                String upper = sql.toUpperCase();
                assertFalse(upper.contains("SELECT *"));
                assertFalse(upper.contains("LIMIT"));
                assertFalse(upper.contains("UPDATE"));
                assertFalse(upper.contains("DELETE"));
                assertFalse(upper.contains("INSERT"));
                assertFalse(upper.contains("PRAGMA JOURNAL_MODE"));
                assertFalse(upper.contains("PRAGMA WAL_CHECKPOINT"));
            }
            boolean sawMaster = false;
            boolean sawTableInfo = false;
            boolean sawForeignKeys = false;
            boolean sawIndexList = false;
            boolean sawIndexInfo = false;
            for (String sql : queries) {
                sawMaster |= sql.startsWith("SELECT type, name, sql FROM sqlite_master");
                sawTableInfo |= sql.startsWith("PRAGMA table_info(");
                sawForeignKeys |= sql.startsWith("PRAGMA foreign_key_list(");
                sawIndexList |= sql.startsWith("PRAGMA index_list(");
                sawIndexInfo |= sql.startsWith("PRAGMA index_info(");
            }
            assertTrue(sawMaster && sawTableInfo && sawForeignKeys && sawIndexList
                    && sawIndexInfo);
        }
    }
}
