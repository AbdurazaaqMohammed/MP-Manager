package io.github.abdurazaaqmohammed.data.editor.text;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import io.github.abdu.domain.editor.text.TextSessionRecord;
import io.github.abdu.data.editor.text.TextSessionStoreAdapter;

public class TextSessionStoreAdapterTest {

    private File tempDir;
    private TextSessionStoreAdapter store;

    @Before
    public void setUp() throws Exception {
        tempDir = Files.createTempDirectory("text-session-store-test").toFile();
    }

    @After
    public void tearDown() throws Exception {
        if (store != null) store.shutdown();
        if (tempDir != null && tempDir.exists()) {
            try (Stream<Path> walk = Files.walk(tempDir.toPath())) {
                for (Path p : (Iterable<Path>) walk.sorted(Comparator.reverseOrder())::iterator) {
                    Files.deleteIfExists(p);
                }
            }
        }
    }

    @Test
    public void persistRestoreRoundTripPreservesAllFieldsAndOrder() throws Exception {
        String sourceKey = "/storage/emulated/0/项目 根目录?a=1";
        store = new TextSessionStoreAdapter(tempDir, sourceKey);

        TextSessionRecord.Tab t0 = new TextSessionRecord.Tab(
                "标题 一 🚀", "/storage/目录/文件 1.txt", "content://provider/doc/1",
                "/root/原始 1", "/zip/包 1.zip", "entry/路径 1.txt",
                true, "UTF-8", false, "GBK", true,
                false, true, false, "UTF-16LE", true,
                "第一行\n\"引号\" \\ 反斜杠\t制表\u0001\n尾行 🚀");
        TextSessionRecord.Tab t1 = new TextSessionRecord.Tab(
                "Title \"two\"", null, "content://provider/doc/2",
                null, "", null,
                false, "ISO-8859-1", true, null, false,
                true, false, true, "", false,
                "");
        TextSessionRecord.Tab t2 = new TextSessionRecord.Tab(
                "", "/data/local/empty-charset.txt", null,
                "/root/third", "/zip/two.zip", "b/c.txt",
                true, "GB18030", true, "", true,
                false, false, true, "GBK", false,
                "unsaved");
        TextSessionRecord record = new TextSessionRecord(Arrays.asList(t0, t1, t2), 2);

        assertFalse(store.restore(sourceKey).isPresent());
        store.persist(record).get(10, TimeUnit.SECONDS);

        File jsonFile = onlyJsonFile();
        String raw = new String(Files.readAllBytes(jsonFile.toPath()), StandardCharsets.UTF_8);
        assertTrue(raw.contains("\"file\""));
        assertFalse(raw.contains("\"path\""));
        assertTrue(raw.contains("\"tabs\""));
        assertTrue(raw.contains("\"current\":2"));

        Optional<TextSessionRecord> restored = store.restore(sourceKey);
        assertTrue(restored.isPresent());
        assertEquals(record, restored.get());
        assertEquals(Arrays.asList(t0, t1, t2), restored.get().tabs);
        assertEquals(Integer.valueOf(2), Integer.valueOf(restored.get().currentIndex));
        assertEquals(t0.path, restored.get().tabs.get(0).path);
        assertNull(restored.get().tabs.get(1).readCharset);
        assertEquals("", restored.get().tabs.get(2).readCharset);

        String otherKey = "other\\source/key:with*chars";
        TextSessionRecord otherRecord = new TextSessionRecord(Arrays.asList(t2), 0);
        store.persist(otherKey, otherRecord).get(10, TimeUnit.SECONDS);
        assertEquals(otherRecord, store.restore(otherKey).get());
        assertEquals(record, store.restore(sourceKey).get());

        store.clear(otherKey);
        assertFalse(store.restore(otherKey).isPresent());
        assertEquals(record, store.restore(sourceKey).get());
        store.clear(sourceKey);
        assertFalse(store.restore(sourceKey).isPresent());
        assertFalse(jsonFile.exists());
    }

    @Test
    public void corruptJsonIsDeletedNotBlocking() throws Exception {
        String sourceKey = "root/path.txt";
        store = new TextSessionStoreAdapter(tempDir, sourceKey);
        TextSessionRecord good = new TextSessionRecord(Arrays.asList(
                new TextSessionRecord.Tab(
                        "ok", "/f/a.txt", null, null, null, null,
                        true, "UTF-8", false, "UTF-8", false,
                        false, false, false, "UTF-8", false, "body")), 0);
        store.persist(good).get(10, TimeUnit.SECONDS);
        File target = onlyJsonFile();

        String[] corruptSamples = {
                "{\"tabs\":[{\"title\":\"broken\"],",
                "{\"tabs\":[42],\"current\":0}",
                "{\"tabs\":[{\"title\":7}],\"current\":0}",
                "{\"tabs\":[],\"current\":0} trailing",
                "not json at all"
        };
        for (String bad : corruptSamples) {
            Files.write(target.toPath(), bad.getBytes(StandardCharsets.UTF_8));
            assertTrue(target.exists());
            assertFalse(store.restore(sourceKey).isPresent());
            assertFalse(target.exists());
        }

        store.persist(good).get(10, TimeUnit.SECONDS);
        assertEquals(good, store.restore(sourceKey).get());

        String legacy = "{\"tabs\":[{\"title\":\"Legacy\",\"file\":\"/disk/legacy.txt\","
                + "\"modified\":true,\"textCharset\":\"UTF-8\",\"content\":\"saved\"}],\"current\":0}";
        Files.write(target.toPath(), legacy.getBytes(StandardCharsets.UTF_8));
        Optional<TextSessionRecord> legacyRestored = store.restore(sourceKey);
        assertTrue(legacyRestored.isPresent());
        TextSessionRecord.Tab tab = legacyRestored.get().tabs.get(0);
        assertEquals("/disk/legacy.txt", tab.path);
        assertEquals("Legacy", tab.title);
        assertTrue(tab.modified);
        assertEquals("UTF-8", tab.textCharset);
        assertEquals("saved", tab.content);
        assertNull(tab.readCharset);
        assertTrue(target.exists());
    }

    @Test
    public void emptyContentRecordDropped() throws Exception {
        String sourceKey = "empty-filter";
        store = new TextSessionStoreAdapter(tempDir, sourceKey);

        TextSessionRecord.Tab fileEmpty = tabWithSource("/disk/a.txt", null, null, "");
        TextSessionRecord.Tab untitledEmpty = tabWithSource(null, null, null, "");
        TextSessionRecord.Tab untitledNull = tabWithSource(null, null, null, null);
        TextSessionRecord.Tab uriEmpty = tabWithSource(null, "content://doc/3", null, "");
        TextSessionRecord.Tab rootEmpty = tabWithSource(null, null, "/root/r.txt", null);
        TextSessionRecord.Tab untitledText = tabWithSource(null, null, null, "unsaved text");

        TextSessionRecord input = new TextSessionRecord(Arrays.asList(
                fileEmpty, untitledEmpty, untitledNull, uriEmpty, rootEmpty, untitledText), 1);
        store.persist(input).get(10, TimeUnit.SECONDS);

        Optional<TextSessionRecord> restored = store.restore(sourceKey);
        assertTrue(restored.isPresent());
        List<TextSessionRecord.Tab> expected = Arrays.asList(
                fileEmpty, uriEmpty, rootEmpty, untitledText);
        assertEquals(expected, restored.get().tabs);
        assertEquals(4, restored.get().tabs.size());
        assertEquals(1, restored.get().currentIndex);

        TextSessionRecord allDropped = new TextSessionRecord(
                Arrays.asList(untitledEmpty, untitledNull), 0);
        store.persist(allDropped).get(10, TimeUnit.SECONDS);
        assertFalse(store.restore(sourceKey).isPresent());
        assertTrue(onlyJsonFile().exists());
    }

    private File onlyJsonFile() {
        File[] files = tempDir.listFiles((dir, name) -> name.endsWith(".json"));
        assertNotNull(files);
        assertEquals(1, files.length);
        File[] tmp = tempDir.listFiles((dir, name) -> name.endsWith(".tmp"));
        assertNotNull(tmp);
        assertEquals(0, tmp.length);
        return files[0];
    }

    private static TextSessionRecord.Tab tabWithSource(
            String path, String uri, String rootOriginal, String content) {
        return new TextSessionRecord.Tab(
                "t", path, uri, rootOriginal, null, null,
                false, "UTF-8", false, null, false,
                false, false, false, "UTF-8", false, content);
    }
}
