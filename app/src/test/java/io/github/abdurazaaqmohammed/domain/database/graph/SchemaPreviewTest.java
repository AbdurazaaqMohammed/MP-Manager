package io.github.abdurazaaqmohammed.domain.database.graph;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Assume;
import org.junit.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Verifies the capped preview query and production database safety. */
public class SchemaPreviewTest {

    private static final String DB_PATH =
            "/storage/emulated/0/Download/somadhan_practice_questions_prod.sqlite";
    private static final String SHA256 =
            "4bb81a7ca94398f0dc0d32bcb81cfb8bc988edd3183fa3fb89e5a2abcb2a9f82";
    private static final long DB_SIZE = 295_890_944L;

    @Test
    public void previewUsesQuotedSelectAndLimit() {
        final List<String> queries = new ArrayList<>();
        SchemaSource source = sql -> {
            queries.add(sql);
            return new FakeCursor();
        };
        SchemaPreview.Result result = SchemaPreview.load(source, "odd\"table");
        assertEquals(Collections.singletonList("SELECT * FROM \"odd\"\"table\" LIMIT 20"),
                queries);
        assertEquals(0, result.rowCount());
    }

    @Test
    public void productionPreviewIsReadOnlyAndCapped() throws Exception {
        Path db = Paths.get(DB_PATH);
        Assume.assumeTrue("Production fixture is absent", Files.isRegularFile(db));
        assertEquals(DB_SIZE, Files.size(db));
        assertEquals(SHA256, sha256(db));
        assertNoSidecars(db);

        String url = "jdbc:sqlite:file:" + DB_PATH + "?mode=ro&immutable=1";
        try (JdbcSchemaSource source = new JdbcSchemaSource(url)) {
            final List<String> queries = new ArrayList<>();
            SchemaSource recording = sql -> {
                queries.add(sql);
                return source.query(sql);
            };
            SchemaPreview.Result result = SchemaPreview.load(recording, "questions");
            assertEquals(Collections.singletonList("SELECT * FROM \"questions\" LIMIT 20"),
                    queries);
            assertEquals(SchemaPreview.MAX_ROWS, result.rowCount());
            assertTrue(result.columns.size() > 5);
            assertEquals(result.columns.size(), result.rows.get(0).size());

            SchemaGraph graph;
            try (JdbcSchemaSource schemaSource = new JdbcSchemaSource(url)) {
                graph = SchemaExtractor.extract(schemaSource);
            }
            SchemaGraph filtered = graph.filter("question_media");
            assertTrue(filtered.node("question_media") != null);
            assertNull(filtered.node("v_questions"));
            assertEquals(graph.filter("no-such-object").nodes.size(), 0);
            SchemaGraph byColumn = graph.filter("question_text");
            assertTrue(byColumn.node("questions") != null);
            assertTrue(byColumn.node("v_questions") != null);
            assertTrue(byColumn.node("question_media") == null);
        }

        assertEquals(DB_SIZE, Files.size(db));
        assertEquals(SHA256, sha256(db));
        assertNoSidecars(db);
    }

    private static void assertNoSidecars(Path db) {
        for (String suffix : Arrays.asList("-wal", "-shm", "-journal")) {
            assertTrue("Unexpected sidecar " + suffix,
                    !Files.exists(Paths.get(db + suffix)));
        }
    }

    private static String sha256(Path file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (java.io.InputStream in = Files.newInputStream(file)) {
            byte[] buffer = new byte[1 << 16];
            int read;
            while ((read = in.read(buffer)) >= 0) digest.update(buffer, 0, read);
        }
        StringBuilder out = new StringBuilder();
        for (byte b : digest.digest()) out.append(String.format("%02x", b & 0xff));
        return out.toString();
    }

    private static final class FakeCursor implements SchemaSource.Cursor {
        @Override
        public boolean moveToNext() {
            return false;
        }

        @Override
        public int columnIndex(String name) {
            return -1;
        }

        @Override
        public int columnCount() {
            return 0;
        }

        @Override
        public String columnName(int column) {
            return "";
        }

        @Override
        public String getString(int column) {
            return null;
        }

        @Override
        public int getInt(int column) {
            return 0;
        }

        @Override
        public boolean isNull(int column) {
            return true;
        }

        @Override
        public void close() {
        }
    }
}
