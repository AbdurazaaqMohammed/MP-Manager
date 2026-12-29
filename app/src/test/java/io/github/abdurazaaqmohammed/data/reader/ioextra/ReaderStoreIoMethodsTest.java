package io.github.abdurazaaqmohammed.data.reader.ioextra;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;

import io.github.abdurazaaqmohammed.feature.reader.store.ReaderStoreRepositoryImpl;
import io.github.abdurazaaqmohammed.domain.reader.library.ReaderStoreRepository;

public class ReaderStoreIoMethodsTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void readHeadReturnsExactPrefixAndClampsPastEof() throws Exception {
        File f = folder.newFile("sample.pdf");
        java.nio.file.Files.write(f.toPath(), new byte[]{'%','P','D','F','-','1'});
        ReaderStoreRepository repo = new ReaderStoreRepositoryImpl(folder.newFolder("store"));
        assertArrayEquals(new byte[]{'%','P','D'}, repo.readHead(f, 3));
        assertArrayEquals(new byte[]{'%','P','D','F'}, repo.readHead(f, 4));
        assertEquals(6, repo.readHead(f, 100).length);
        assertArrayEquals(new byte[0], repo.readHead(f, 0));
    }

    @Test
    public void readBytesReadsChapterContent() throws Exception {
        File f = folder.newFile("c.html");
        byte[] bytes = "章节<mark>ok</mark>".getBytes(StandardCharsets.UTF_8);
        java.nio.file.Files.write(f.toPath(), bytes);
        ReaderStoreRepository repo = new ReaderStoreRepositoryImpl(folder.newFolder("store"));
        assertArrayEquals(bytes, repo.readBytes(f));
    }

    @Test
    public void writeUtf8VariantIfAbsentWritesOnceAndKeepsExistingOnSecondCall() throws Exception {
        File dir = folder.newFolder("chapters");
        File target = new File(dir, "chapter-0-q123.html");
        ReaderStoreRepository repo = new ReaderStoreRepositoryImpl(folder.newFolder("store"));
        File r1 = repo.writeUtf8VariantIfAbsent(target, "中文内容 A");
        assertNotNull(r1);
        assertEquals(target, r1);
        assertEquals("中文内容 A", new String(repo.readBytes(target), StandardCharsets.UTF_8));
        File r2 = repo.writeUtf8VariantIfAbsent(target, "should not overwrite");
        assertEquals(target, r2);
        assertEquals("中文内容 A", new String(repo.readBytes(target), StandardCharsets.UTF_8));
        assertEquals(1, dir.listFiles().length);
    }
}
