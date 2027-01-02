package io.github.abdurazaaqmohammed.domain.editor.text;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import io.github.abdu.domain.editor.text.PagedSearch;
import io.github.abdu.domain.editor.text.PagedTextFile;

/** File-wide literal search over {@link PagedTextFile} pages. */
public class PagedSearchTest {

    private static final int PAGE = PagedTextFile.MIN_PAGE_CHARS;

    private File root;
    private PagedTextFile paged;

    @Before
    public void setUp() throws IOException {
        root = File.createTempFile("paged-search", ".dir");
        //noinspection ResultOfMethodCallIgnored
        root.delete();
        assertTrue(root.mkdirs());
    }

    @After
    public void tearDown() {
        if (paged != null) paged.deleteSession();
        PagedTextFile.deleteRecursively(root);
    }

    @Test
    public void reportsMatchesInPageOrderWithUsableCoordinates() throws IOException {
        paged = pagedFile("search.txt", numberedLines(240, 10));

        List<PagedSearch.Match> matches =
                PagedSearch.findAll(paged, "target", false, 500);

        assertTrue("fixture must span several pages", paged.pageCount() > 1);
        assertEquals("one target every tenth line", 24, matches.size());
        int previousPage = -1;
        for (PagedSearch.Match match : matches) {
            assertTrue("pages are ascending", match.page >= previousPage);
            previousPage = match.page;
            String page = paged.readPage(match.page);
            String[] lines = page.split("\n", -1);
            String hit = lines[match.startLine].substring(
                    match.startColumn, match.endColumn);
            assertEquals("coordinates select the query", "target", hit);
            assertTrue("snippet shows the hit", match.snippet.contains("target"));
        }
    }

    @Test
    public void caseSensitivityIsOptionalAndOffsetsStayInOriginalText() throws IOException {
        String content = "Alpha one\nALPHA two\nalpha three\n";
        paged = pagedFile("case.txt", content);

        List<PagedSearch.Match> insensitive =
                PagedSearch.findAll(paged, "alpha", false, 10);
        List<PagedSearch.Match> sensitive =
                PagedSearch.findAll(paged, "alpha", true, 10);

        assertEquals(3, insensitive.size());
        assertEquals(1, sensitive.size());
        assertEquals("only the lowercase hit is selected", 2, sensitive.get(0).startLine);
        for (PagedSearch.Match match : insensitive) {
            String page = paged.readPage(match.page);
            String line = page.split("\n", -1)[match.startLine];
            assertEquals("Alpha".equalsIgnoreCase(
                    line.substring(match.startColumn, match.endColumn)), true);
        }
    }

    @Test
    public void resultsAreCappedAndScanStopsEarly() throws IOException {
        paged = pagedFile("cap.txt", numberedLines(120, 1));

        List<PagedSearch.Match> matches = PagedSearch.findAll(paged, "target", false, 5);

        assertEquals(5, matches.size());
    }

    @Test
    public void snippetIsBoundedAndMarksTruncation() throws IOException {
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < 200; i++) line.append('x');
        line.append("needle");
        for (int i = 0; i < 200; i++) line.append('y');
        line.append('\n');
        paged = pagedFile("snippet.txt", line.toString());

        PagedSearch.Match match = PagedSearch.findAll(paged, "needle", false, 1).get(0);

        assertTrue(match.snippet.contains("needle"));
        assertTrue("long line is clipped", match.snippet.length() < 200);
        assertTrue("leading clip is marked", match.snippet.startsWith("…"));
        assertTrue("trailing clip is marked", match.snippet.endsWith("…"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void emptyQueryIsRejected() throws IOException {
        paged = pagedFile("empty.txt", "text\n");
        PagedSearch.findAll(paged, "", false, 10);
    }

    @Test(expected = IllegalArgumentException.class)
    public void nonPositiveCapIsRejected() throws IOException {
        paged = pagedFile("cap0.txt", "text\n");
        PagedSearch.findAll(paged, "text", false, 0);
    }

    @Test
    public void matchAtPageBoundaryLineIsFound() throws IOException {
        String content = numberedLines(240, 1) + "final target line\n";
        paged = pagedFile("boundary.txt", content);

        List<PagedSearch.Match> matches =
                PagedSearch.findAll(paged, "final target", false, 10);
        assertEquals(1, matches.size());
        assertEquals("last page holds the boundary hit",
                paged.pageCount() - 1, matches.get(0).page);
    }

    @Test
    public void editorSnapshotReplacesOnlyCurrentPageWithoutChangingSessionBytes()
            throws IOException {
        String content = "\uFEFF" + numberedLines(240, 10).replace("\n", "\r\n");
        paged = pagedFile("snapshot.txt", content);
        byte[] info = Files.readAllBytes(new File(paged.sessionDir(),
                "session.properties").toPath());
        List<byte[]> pages = new ArrayList<>();
        for (int page = 0; page < paged.pageCount(); page++) {
            pages.add(Files.readAllBytes(new File(paged.sessionDir(),
                    "pages/p" + page).toPath()));
        }
        String snapshot = "edited first line\n  snapshot target\n";

        List<PagedSearch.Match> matches = PagedSearch.findAll(
                paged, "target", true, 500, 0, snapshot);

        assertEquals(0, matches.get(0).page);
        assertEquals(1, matches.get(0).startLine);
        assertEquals(11, matches.get(0).startColumn);
        assertEquals(17, matches.get(0).endColumn);
        assertTrue("later pages still use stored text",
                matches.stream().anyMatch(match -> match.page > 0));
        List<PagedSearch.Match> oldMatches = PagedSearch.findAll(
                paged, "line 0", true, 10, 0, snapshot);
        assertTrue("snapshot hides replaced page text", oldMatches.isEmpty());
        assertArrayEquals("search leaves metadata untouched", info,
                Files.readAllBytes(new File(paged.sessionDir(), "session.properties").toPath()));
        for (int page = 0; page < paged.pageCount(); page++) {
            assertArrayEquals("search leaves page " + page + " untouched", pages.get(page),
                    Files.readAllBytes(new File(paged.sessionDir(), "pages/p" + page).toPath()));
        }
        File saved = new File(root, "snapshot-roundtrip.txt");
        paged.saveTo(saved);
        assertArrayEquals("save still reproduces original BOM and CRLF bytes",
                content.getBytes(StandardCharsets.UTF_8), Files.readAllBytes(saved.toPath()));
    }

    @Test
    public void emptyEditorSnapshotHidesStoredMatchesWithoutWritingPage() throws IOException {
        paged = pagedFile("empty-snapshot.txt", "stored target\r\n");
        assertTrue(PagedSearch.findAll(paged, "target", true, 10, 0, "").isEmpty());
        assertEquals(1, PagedSearch.findAll(paged, "target", true, 10).size());
        assertEquals("stored target\r\n", paged.readPage(0));
    }

    private PagedTextFile pagedFile(String name, String content) throws IOException {
        File source = new File(root, name);
        Files.write(source.toPath(), content.getBytes(StandardCharsets.UTF_8));
        File session = new File(root, "session-" + name);
        assertTrue(session.mkdirs());
        return PagedTextFile.create(source, session, PAGE);
    }

    /** {@code lines} lines, each with a "target" on every {@code every}-th one. */
    private static String numberedLines(int lines, int every) {
        StringBuilder content = new StringBuilder();
        for (int line = 0; line < lines; line++) {
            content.append("line ").append(line).append(' ');
            for (int pad = 0; pad < 12; pad++) content.append("abcdefghij");
            if (every > 0 && line % every == 0) content.append(" target");
            content.append('\n');
        }
        return content.toString();
    }
}
