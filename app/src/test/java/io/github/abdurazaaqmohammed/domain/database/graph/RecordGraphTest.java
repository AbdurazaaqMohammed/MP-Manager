package io.github.abdurazaaqmohammed.domain.database.graph;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Assume;
import org.junit.Test;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Checks bounded record sampling, FK links, read-only SQL, and production immutability. */
public class RecordGraphTest {

    private static final String[] WRITE_KEYWORDS = {
            "INSERT", "UPDATE", "DELETE", "DROP", "ALTER", "CREATE", "REPLACE",
            "PRAGMA", "ATTACH", "DETACH", "VACUUM", "BEGIN", "COMMIT", "ROLLBACK"
    };

    @Test
    public void defaultFocusAndSelectableTables() throws Exception {
        Path dir = Files.createTempDirectory("mp_records_schema_");
        Path file = dir.resolve("records.sqlite");
        createDatabase(file);
        String url = "jdbc:sqlite:file:" + file.toAbsolutePath() + "?mode=ro&immutable=1";
        try (JdbcSchemaSource source = new JdbcSchemaSource(url)) {
            SchemaGraph schema = SchemaExtractor.extract(source);
            List<String> tables = RecordGraphBuilder.selectableTables(schema);
            assertTrue(tables.contains("questions"));
            assertTrue(tables.contains("notes"));
            assertTrue(tables.contains("question_tags"));
            assertFalse("Views are not sampled", tables.contains("v_questions"));
            assertEquals(tables.size(), RecordGraphBuilder.selectableTables(schema).size());
            String focus = RecordGraphBuilder.defaultFocusTable(schema);
            assertNotNull(focus);
            assertTrue(tables.contains(focus));
            assertEquals(focus, RecordGraphBuilder.defaultFocusTable(schema));
            assertNull(RecordGraphBuilder.defaultFocusTable(null));
            assertTrue(RecordGraphBuilder.selectableTables(null).isEmpty());
        }
    }

    @Test
    public void samplesFocusRowsWithParentsAndChildren() throws Exception {
        Path dir = Files.createTempDirectory("mp_records_links_");
        Path file = dir.resolve("records.sqlite");
        createDatabase(file);
        String hashBefore = SchemaGraphProductionTest.sha256(file);
        String url = "jdbc:sqlite:file:" + file.toAbsolutePath() + "?mode=ro&immutable=1";
        try (JdbcSchemaSource jdbc = new JdbcSchemaSource(url)) {
            SchemaGraph schema = SchemaExtractor.extract(jdbc);
            RecordingSource recorder = new RecordingSource(jdbc);
            SchemaGraph records = RecordGraphBuilder.build(schema, recorder, "questions");

            assertTrue(records.isRecordGraph());
            assertEquals(10, records.nodes.size());
            assertEquals(8, records.relations.size());
            assertTrue(records.relations.size() <= RecordGraphBuilder.DEFAULT_MAX_EDGES);
            assertTrue(records.nodes.size() <= RecordGraphBuilder.DEFAULT_MAX_NODES);

            SchemaNode q1 = findByTitle(records, "questions #1");
            SchemaNode q2 = findByTitle(records, "questions #2");
            SchemaNode q3 = findByTitle(records, "questions #3");
            SchemaNode t1 = findByTitle(records, "topics #1");
            assertNotNull("question 1 record", q1);
            assertNotNull("question 2 record", q2);
            assertNotNull("question 3 record", q3);
            assertNotNull("topic 1 parent record", t1);
            assertEquals("Row", q1.badge());
            assertEquals("questions", q1.tableName);
            assertEquals("questions", q1.queryName());
            assertTrue(q1.record);
            assertEquals(4, countRows(records, "questions"));
            assertEquals(2, countRows(records, "topics"));
            assertEquals(4, countRows(records, "question_tags"));

            assertEquals(Arrays.asList("prompt", "explanation", "created_at", "score",
                    "id", "topic_id"), columnNames(q1));
            assertEquals("First question?", q1.column("prompt").displayValue());
            assertEquals("Because <math> & \"logic\"",
                    q1.column("explanation").displayValue());
            assertEquals("10", q1.column("score").displayValue());
            assertEquals(" Line with control", q2.column("explanation").displayValue());
            assertEquals("NULL", q3.column("explanation").displayValue());
            assertEquals(4, GraphMetrics.displayColumns(q1).size());
            assertEquals("+2 more fields", GraphMetrics.overflowLabel(q1));
            assertTrue(GraphMetrics.cardValue(q1.column("prompt")).equals("First question?"));

            SchemaRelation questionToTopic = findRelation(records, q1.name, t1.name);
            assertNotNull("parent relation from question 1", questionToTopic);
            assertEquals("topic_id = 1", questionToTopic.displayLabel);
            assertFalse(questionToTopic.inferred);
            int childLinks = 0;
            for (SchemaRelation relation : records.relations) {
                assertNotNull(records.node(relation.from));
                assertNotNull(records.node(relation.to));
                assertFalse(relation.inferred);
                assertTrue("Record edge label uses assignment",
                        relation.displayLabel != null && relation.displayLabel.contains(" = "));
                assertTrue(GraphMetrics.edgeLabel(relation).length()
                        <= GraphMetrics.MAX_EDGE_LABEL_CHARS);
                SchemaNode from = records.node(relation.from);
                if ("question_tags".equals(from.tableName)
                        && relation.to.equals(q1.name)) {
                    assertEquals("question_id = 1", relation.displayLabel);
                    childLinks++;
                }
            }
            assertEquals("Two child rows for question 1", 2, childLinks);
            SchemaNode t2 = findByTitle(records, "topics #2");
            assertNotNull("topic 2 parent record", t2);
            SchemaRelation q3ToTopic = findRelation(records, q3.name, t2.name);
            assertNotNull("parent relation from question 3", q3ToTopic);
            assertEquals("topic_id = 2", q3ToTopic.displayLabel);
            assertNull(findRelation(records, q1.name, t2.name));

            int questionTwoLinks = 0;
            for (SchemaRelation relation : records.relations) {
                if (relation.to.equals(q2.name)
                        && "question_tags".equals(records.node(relation.from).tableName)) {
                    questionTwoLinks++;
                }
            }
            assertEquals("One child row for question 2", 1, questionTwoLinks);

            assertTrue("Issued record queries", recorder.queries.size() >= 6);
            for (String sql : recorder.queries) {
                assertTrue("Read-only record query: " + sql,
                        sql.startsWith("SELECT * FROM \""));
                assertTrue("Bounded record query: " + sql, sql.contains(" LIMIT "));
                assertFalse("No schema probing: " + sql, sql.contains("sqlite_master"));
                String upper = sql.toUpperCase();
                for (String keyword : WRITE_KEYWORDS) {
                    assertFalse("No " + keyword + ": " + sql,
                            upper.matches(".*\\b" + keyword + "\\b.*"));
                }
                assertTrue("Limit is bounded: " + sql,
                        sql.endsWith(" LIMIT 1") || sql.endsWith(" LIMIT 2")
                                || sql.endsWith(" LIMIT 4"));
            }

            SchemaGraph filtered = records.filter("first question");
            assertNotNull(findByTitle(filtered, "questions #1"));
            assertNull(findByTitle(filtered, "questions #2"));
            assertTrue(filtered.relations.size() < records.relations.size());
            assertTrue(records.filter("no-such-value").nodes.isEmpty());
        }
        assertEquals(hashBefore, SchemaGraphProductionTest.sha256(file));
        assertNoSidecars(file);
    }

    @Test
    public void respectsNodeEdgeAndFocusBudgets() throws Exception {
        Path dir = Files.createTempDirectory("mp_records_limits_");
        Path file = dir.resolve("records.sqlite");
        createDatabase(file);
        String url = "jdbc:sqlite:file:" + file.toAbsolutePath() + "?mode=ro&immutable=1";
        try (JdbcSchemaSource jdbc = new JdbcSchemaSource(url)) {
            SchemaGraph schema = SchemaExtractor.extract(jdbc);

            SchemaGraph twoRows = RecordGraphBuilder.build(schema, jdbc, "questions",
                    new RecordGraphBuilder.Limits(100, 100, 2));
            assertEquals(2, countRows(twoRows, "questions"));
            assertTrue(twoRows.nodes.size() > 2);

            SchemaGraph cappedNodes = RecordGraphBuilder.build(schema, jdbc, "questions",
                    new RecordGraphBuilder.Limits(2, 32, 4));
            assertEquals(2, cappedNodes.nodes.size());
            assertEquals("No parent when node budget is full",
                    0, cappedNodes.relations.size());

            SchemaGraph cappedEdges = RecordGraphBuilder.build(schema, jdbc, "questions",
                    new RecordGraphBuilder.Limits(20, 3, 4));
            assertTrue(cappedEdges.relations.size() <= 3);
            assertTrue(cappedEdges.nodes.size() <= 20);
            assertTrue(cappedEdges.relations.size() > 0);

            RecordingSource recorder = new RecordingSource(jdbc);
            SchemaGraph missing = RecordGraphBuilder.build(schema, recorder, "missing_table");
            assertTrue(missing.nodes.isEmpty());
            SchemaGraph view = RecordGraphBuilder.build(schema, recorder, "v_questions");
            assertTrue(view.nodes.isEmpty());
            assertTrue("No query for invalid focus", recorder.queries.isEmpty());
        }
    }

    @Test
    public void samplesTableWithoutPrimaryKeyAndSanitizesValues() throws Exception {
        Path dir = Files.createTempDirectory("mp_records_notes_");
        Path file = dir.resolve("records.sqlite");
        createDatabase(file);
        String url = "jdbc:sqlite:file:" + file.toAbsolutePath() + "?mode=ro&immutable=1";
        try (JdbcSchemaSource jdbc = new JdbcSchemaSource(url)) {
            SchemaGraph schema = SchemaExtractor.extract(jdbc);
            SchemaGraph records = RecordGraphBuilder.build(schema, jdbc, "notes");
            assertEquals(1, records.nodes.size());
            SchemaNode note = records.nodes.get(0);
            assertEquals("Row", note.badge());
            assertEquals("notes", note.queryName());
            assertTrue(note.displayTitle().startsWith("notes #row "));
            assertTrue(note.primaryKeyColumns.isEmpty());
            assertEquals(7, note.columns.size());
            assertEquals(4, GraphMetrics.displayColumns(note).size());
            assertEquals("+3 more fields", GraphMetrics.overflowLabel(note));
            assertEquals("Line1 Line2 Tab", note.column("body").displayValue());
            String longValue = note.column("extra").displayValue();
            assertEquals(RecordGraphBuilder.MAX_FIELD_CHARS, longValue.length());
            assertTrue(longValue.endsWith("\u2026"));
            assertTrue("No control characters",
                    longValue.chars().allMatch(c -> c >= 0x20));
            assertEquals("extra", note.columns.get(2).name);
        }
    }

    @Test
    public void productionRecordGraphIsReadOnlyAndBounded() throws Exception {
        Path db = Paths.get(SchemaGraphProductionTest.DB_PATH);
        Assume.assumeTrue("Production fixture is absent", Files.isRegularFile(db));
        long sizeBefore = Files.size(db);
        String hashBefore = SchemaGraphProductionTest.sha256(db);
        assertEquals(SchemaGraphProductionTest.DB_SIZE, sizeBefore);
        assertEquals(SchemaGraphProductionTest.SHA256, hashBefore);
        assertNoSidecars(db);

        String url = "jdbc:sqlite:file:" + SchemaGraphProductionTest.DB_PATH
                + "?mode=ro&immutable=1";
        SchemaGraph records;
        try (JdbcSchemaSource jdbc = new JdbcSchemaSource(url)) {
            SchemaGraph schema = SchemaExtractor.extract(jdbc);
            RecordingSource recorder = new RecordingSource(jdbc);
            records = RecordGraphBuilder.build(schema, recorder, "questions");

            assertTrue(records.isRecordGraph());
            assertTrue("At least focus rows and parents",
                    records.nodes.size() >= 8);
            assertTrue(records.nodes.size() <= RecordGraphBuilder.DEFAULT_MAX_NODES);
            assertTrue("At least four FK links per focus row",
                    records.relations.size() >= 16);
            assertTrue(records.relations.size() <= RecordGraphBuilder.DEFAULT_MAX_EDGES);
            assertEquals(4, countRows(records, "questions"));
            assertNotNull(findByTitle(records, "questions #1"));
            assertNotNull(findByTitle(records, "subjects #4"));
            assertNotNull(findByTitle(records, "topic_groups #2"));
            for (SchemaNode node : records.nodes) {
                assertTrue("All nodes are records", node.record);
                assertEquals("Row", node.badge());
                assertFalse("All fields present in detail", node.columns.isEmpty());
                assertNotNull(node.tableName);
            }
            boolean sawExamSet = false;
            boolean sawTopic = false;
            for (SchemaRelation relation : records.relations) {
                assertNotNull(records.node(relation.from));
                assertNotNull(records.node(relation.to));
                assertFalse(relation.inferred);
                assertNotNull(relation.displayLabel);
                assertTrue(relation.displayLabel.contains(" = "));
                assertTrue(GraphMetrics.edgeLabel(relation).length()
                        <= GraphMetrics.MAX_EDGE_LABEL_CHARS);
                if ("exam_set_id = 1".equals(relation.displayLabel)) sawExamSet = true;
                if ("topic_id = 2".equals(relation.displayLabel)) sawTopic = true;
            }
            assertTrue("Parent link label", sawExamSet);
            assertTrue("Parent link label", sawTopic);

            assertTrue(recorder.queries.size() >= 5);
            for (String sql : recorder.queries) {
                assertTrue("Read-only record query: " + sql,
                        sql.startsWith("SELECT * FROM \""));
                assertTrue("Bounded record query: " + sql, sql.contains(" LIMIT "));
                assertFalse(sql.contains("sqlite_master"));
                String upper = sql.toUpperCase();
                for (String keyword : WRITE_KEYWORDS) {
                    assertFalse("No " + keyword + ": " + sql,
                            upper.matches(".*\\b" + keyword + "\\b.*"));
                }
                assertTrue("Limit is bounded: " + sql,
                        sql.endsWith(" LIMIT 1") || sql.endsWith(" LIMIT 2")
                                || sql.endsWith(" LIMIT 4"));
            }

            SchemaGraph filtered = records.filter("Kindness");
            assertNotNull(findByTitle(filtered, "questions #1"));

            LayoutResult layout = GraphLayout.layout(records, 2f);
            LayoutMetrics metrics = LayoutMetrics.analyze(layout);
            assertEquals(records.nodes.size(), metrics.nodeCount);
            assertEquals(records.relations.size(), metrics.edgeCount);
            assertEquals("overlaps", 0, metrics.overlaps);
            assertEquals("edgeNode", 0, metrics.edgeNodeCrossings);
            assertEquals("edgeOverlap", 0, metrics.edgeOverlaps);
            assertEquals("invalidEndpoints", 0, metrics.invalidEndpoints);
            assertEquals("nonFinite", 0, metrics.nonFinite);
            List<EdgeAnnotations.LabelPlacement> placements =
                    EdgeAnnotations.placeLabels(layout);
            assertEquals(records.relations.size(), placements.size());
            for (int i = 0; i < placements.size(); i++) {
                EdgeAnnotations.LabelPlacement first = placements.get(i);
                for (NodeBox box : layout.boxes) {
                    assertFalse("Edge label overlaps a card",
                            first.left() < box.right() && first.right() > box.left()
                                    && first.top() < box.bottom()
                                    && first.bottom() > box.top());
                }
                for (int j = 0; j < i; j++) {
                    EdgeAnnotations.LabelPlacement second = placements.get(j);
                    assertFalse("Edge labels overlap each other",
                            first.left() < second.right() && first.right() > second.left()
                                    && first.top() < second.bottom()
                                    && first.bottom() > second.top());
                }
            }
            String svg = GraphSvgExporter.toSvg(layout);
            assertTrue(svg.contains("Database records"));
            assertTrue(svg.contains("Row"));
            assertTrue(svg.contains("exam_set_id = 1"));
        }

        assertEquals("Fixture size changed", sizeBefore, Files.size(db));
        assertEquals("Fixture bytes changed", hashBefore,
                SchemaGraphProductionTest.sha256(db));
        assertNoSidecars(db);
    }

    private static SchemaNode findByTitle(SchemaGraph graph, String title) {
        for (SchemaNode node : graph.nodes) {
            if (title.equals(node.displayTitle())) return node;
        }
        return null;
    }

    private static int countRows(SchemaGraph graph, String tableName) {
        int count = 0;
        for (SchemaNode node : graph.nodes) {
            if (node.record && tableName.equals(node.tableName)) count++;
        }
        return count;
    }

    private static SchemaRelation findRelation(SchemaGraph graph, String from, String to) {
        for (SchemaRelation relation : graph.relations) {
            if (relation.from.equals(from) && relation.to.equals(to)) return relation;
        }
        return null;
    }

    private static List<String> columnNames(SchemaNode node) {
        List<String> out = new ArrayList<>();
        for (SchemaColumn column : node.columns) out.add(column.name);
        return out;
    }

    private static void createDatabase(Path file) throws Exception {
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file);
             Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys=ON");
            statement.execute("CREATE TABLE subjects ("
                    + "id INTEGER PRIMARY KEY, name TEXT NOT NULL, code TEXT UNIQUE)");
            statement.execute("CREATE TABLE topics ("
                    + "id INTEGER PRIMARY KEY, "
                    + "subject_id INTEGER NOT NULL REFERENCES subjects(id), "
                    + "title TEXT NOT NULL)");
            statement.execute("CREATE TABLE questions ("
                    + "id INTEGER PRIMARY KEY, "
                    + "topic_id INTEGER REFERENCES topics(id), "
                    + "prompt TEXT NOT NULL, explanation TEXT, created_at TEXT, "
                    + "score INTEGER)");
            statement.execute("CREATE TABLE tags ("
                    + "id INTEGER PRIMARY KEY, label TEXT NOT NULL)");
            statement.execute("CREATE TABLE question_tags ("
                    + "question_id INTEGER NOT NULL REFERENCES questions(id), "
                    + "tag_id INTEGER NOT NULL REFERENCES tags(id), "
                    + "PRIMARY KEY (question_id, tag_id))");
            statement.execute("CREATE TABLE notes ("
                    + "title TEXT, body TEXT, extra TEXT, e2 TEXT, e3 TEXT, e4 TEXT, e5 TEXT)");
            statement.execute("CREATE VIEW v_questions AS SELECT id, prompt FROM questions");

            statement.execute("INSERT INTO subjects(id, name, code) VALUES "
                    + "(1, 'Alpha', 'A1'), (2, 'Beta', 'B2')");
            statement.execute("INSERT INTO topics(id, subject_id, title) VALUES "
                    + "(1, 1, 'Algebra'), (2, 2, 'Biology')");
            statement.execute("INSERT INTO questions(id, topic_id, prompt, explanation, "
                    + "created_at, score) VALUES "
                    + "(1, 1, 'First question?', 'Because <math> & \"logic\"', "
                    + "'2024-01-01', 10),"
                    + "(2, 1, 'Second question?', '\nLine\twith control', "
                    + "'2024-01-02', 20),"
                    + "(3, 2, 'Third question?', NULL, '2024-01-03', 30),"
                    + "(4, 2, 'Fourth question?', 'x', '2024-01-04', 40),"
                    + "(5, 2, 'Fifth question?', 'y', '2024-01-05', 50)");
            statement.execute("INSERT INTO tags(id, label) VALUES (1, 'easy'), (2, 'hard')");
            statement.execute("INSERT INTO question_tags(question_id, tag_id) VALUES "
                    + "(1, 1), (1, 2), (2, 1), (3, 2)");
            StringBuilder longText = new StringBuilder();
            for (int i = 0; i < 300; i++) longText.append((char) ('a' + (i % 26)));
            statement.execute("INSERT INTO notes(title, body, extra, e2, e3, e4, e5) VALUES "
                    + "('Note title', 'Line1" + (char) 10 + "Line2" + (char) 9 + "Tab', '"
                    + longText + "', 'e', 'f', 'g', 'h')");
        }
    }

    private static void assertNoSidecars(Path db) {
        for (String suffix : new String[]{"-wal", "-shm", "-journal"}) {
            File sidecar = new File(db.toString() + suffix);
            assertFalse("Unexpected sidecar " + sidecar, sidecar.exists());
        }
    }

    private static final class RecordingSource implements SchemaSource {
        private final SchemaSource delegate;
        final List<String> queries = new ArrayList<>();

        RecordingSource(SchemaSource delegate) {
            this.delegate = delegate;
        }

        @Override
        public Cursor query(String sql) {
            queries.add(sql);
            return delegate.query(sql);
        }
    }
}
