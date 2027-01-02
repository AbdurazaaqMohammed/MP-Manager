package io.github.abdurazaaqmohammed.domain.network.http;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Set;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import io.github.abdu.domain.network.http.HttpListingPage;

public class HttpListingPageTest {

    @Rule public final TemporaryFolder folder = new TemporaryFolder();

    private File root;

    @Before public void setUp() throws Exception {
        root = folder.newFolder("root");
    }

    @Test public void orderLinksEscaping() throws Exception {
        Files.write(new File(root, "B.txt").toPath(), "hello".getBytes(StandardCharsets.UTF_8));
        Files.write(new File(root, "a.txt").toPath(), "x".getBytes(StandardCharsets.UTF_8));
        new File(root, "Zdir").mkdir();

        String html = HttpListingPage.render(root, Set.of(), "/", "1234", true, 2000);

        int body = html.indexOf("<tbody>");
        int zdir = html.indexOf("Zdir/", body);
        int aTxt = html.indexOf("a.txt", body);
        int bTxt = html.indexOf("B.txt", body);
        assertTrue("directory row missing", zdir >= 0);
        assertTrue("dirs sort first", zdir < aTxt && aTxt < bTxt);
        assertTrue(html.contains("href=\"/b?p=%2FZdir&amp;pin=1234\""));
        assertTrue(html.contains("Writable access"));
        assertTrue(html.contains(">5 B<"));
        assertTrue(html.contains(">1 B<"));
    }

    @Test public void stagedEntryHidden() throws Exception {
        File hidden = Files.createFile(new File(root, "a.txt").toPath()).toFile();
        Files.write(new File(root, "b.txt").toPath(), "x".getBytes(StandardCharsets.UTF_8));

        String html = HttpListingPage.render(root,
                Set.of(hidden.getAbsoluteFile()), "/", "1234", false, 2000);

        assertFalse(html.contains("a.txt"));
        assertTrue(html.contains("b.txt"));
        assertTrue(html.contains("Read-only access"));
    }

    @Test public void truncationNote() throws Exception {
        for (int i = 0; i < 2001; i++) {
            Files.createFile(new File(root, String.format("f%04d.txt", i)).toPath());
        }

        String html = HttpListingPage.render(root, Set.of(), "/", "1234", false, 2000);

        assertTrue(html.contains("Showing the first 2000 entries."));
        assertTrue(html.contains("f1999.txt"));
        assertFalse(html.contains("f2000.txt"));
        int rows = html.split("<tr", -1).length - 1;
        assertEquals(2001, rows);
    }

    @Test public void htmlEntities() {
        assertEquals("a&amp;b&lt;c&gt;&quot;d&#39;", HttpListingPage.escape("a&b<c>\"d'"));
    }
}