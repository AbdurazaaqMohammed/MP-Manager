package io.github.abdurazaaqmohammed.domain.reader.corecontract;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat;
import io.github.abdurazaaqmohammed.domain.reader.epub.EpubBookPort;

/** Pure-JVM contract tests for the default methods of {@link ReaderEngine}. */
public class ReaderEngineDefaultMethodsTest {

    private static class FakeEngine implements ReaderEngine {
        private final ReaderFormat format;
        private final String title;
        private final List<String> texts;
        private final List<TocEntry> toc = new ArrayList<>();
        private final File[] chapterFiles;
        private final File baseDir;
        private int lastChapterUnit = -1;
        private boolean closed;

        FakeEngine(ReaderFormat format, String title, List<String> texts) {
            this(format, title, texts, new File("fake-session"));
        }

        FakeEngine(ReaderFormat format, String title, List<String> texts, File baseDir) {
            this.format = format;
            this.title = title;
            this.texts = new ArrayList<>(texts);
            this.baseDir = baseDir;
            this.chapterFiles = new File[texts.size()];
            for (int i = 0; i < texts.size(); i++) {
                this.chapterFiles[i] = new File(baseDir, "chapter-" + i + ".html");
            }
        }

        @Override
        public ReaderFormat format() {
            return format;
        }

        @Override
        public String title() {
            return title;
        }

        @Override
        public int unitCount() {
            return texts.size();
        }

        @Override
        public List<TocEntry> toc() {
            return toc;
        }

        @Override
        public File chapterFile(int unit) {
            lastChapterUnit = unit;
            return chapterFiles[unit];
        }

        @Override
        public String unitText(int unit) {
            return texts.get(unit);
        }

        @Override
        public android.graphics.Bitmap renderPage(int unit, int targetWidthPx) {
            return null;
        }

        @Override
        public int[] pageAspect(int unit) {
            return new int[]{100, 200};
        }

        @Override
        public void close() {
            closed = true;
        }
    }

    private static final class OverridingEngine extends FakeEngine {
        private final File sessionDir = new File("custom-session-dir");
        private final EpubBookPort bookPort = new NoOpBookPort();
        private final List<float[]> quads = new ArrayList<>();
        private final File styledFile = new File("styled.html");
        Map<Integer, List<float[]>> quoteRectsArg;
        List<TocEntry> outlineArg;
        Map<Integer, List<float[]>> searchQuadsArg;
        String[] pageTextsArg;
        int lastPreparedUnit = -1;
        String lastPreparedStyle;

        OverridingEngine() {
            super(ReaderFormat.EPUB, "Overridden", Arrays.asList("one", "two"));
            quads.add(new float[]{1f, 2f, 3f, 4f});
        }

        @Override
        public boolean hasPageTexts() {
            return true;
        }

        @Override
        public File sessionDir() {
            return sessionDir;
        }

        @Override
        public EpubBookPort bookPort() {
            return bookPort;
        }

        @Override
        public List<float[]> searchQuads(int unit) {
            return quads;
        }

        @Override
        public void setQuoteRects(Map<Integer, List<float[]>> rects) {
            quoteRectsArg = rects;
        }

        @Override
        public void setOutline(List<TocEntry> entries) {
            outlineArg = entries;
        }

        @Override
        public void setSearchQuads(Map<Integer, List<float[]>> quads) {
            searchQuadsArg = quads;
        }

        @Override
        public void setPageTexts(String[] texts) {
            pageTextsArg = texts;
        }

        @Override
        public File prepareChapter(int unit, String style) {
            lastPreparedUnit = unit;
            lastPreparedStyle = style;
            return styledFile;
        }

        @Override
        public String resourceUrl(File file) {
            return "custom://" + file.getName();
        }
    }

    private static final class NoOpBookPort implements EpubBookPort {
        @Override public String title() { return "stub"; }
        @Override public List<String> chapters() { return Collections.emptyList(); }
        @Override public File rootDir() { return null; }
        @Override public InputStream openResource(String url) { return null; }
        @Override public File resolveResource(String url) { return null; }
        @Override public String resourceUrl(File file) { return null; }
        @Override public int chapterIndex(File file) { return 0; }
        @Override public File prepareChapter(int index, String style) { return null; }
        @Override public String describe() { return "stub"; }
        @Override public void close() { }
    }

    private static String repeat(char c, int count) {
        StringBuilder sb = new StringBuilder(count);
        for (int i = 0; i < count; i++) sb.append(c);
        return sb.toString();
    }

    private static String repeatPattern(String pattern, int count) {
        StringBuilder sb = new StringBuilder(pattern.length() * count);
        for (int i = 0; i < count; i++) sb.append(pattern);
        return sb.toString();
    }

    @Test
    public void fakeEngineImplementsAbstractMethodsPurely() throws Exception {
        FakeEngine fake = new FakeEngine(ReaderFormat.PDF, "Doc Title",
                Arrays.asList("alpha", null, "gamma"));
        fake.toc().add(new ReaderEngine.TocEntry("Chapter 1", 0, 0f));
        ReaderEngine engine = fake;

        assertEquals(ReaderFormat.PDF, engine.format());
        assertEquals("Doc Title", engine.title());
        assertEquals(3, engine.unitCount());
        assertEquals(1, engine.toc().size());
        assertEquals("Chapter 1", engine.toc().get(0).title);
        assertSame(fake.chapterFiles[1], engine.chapterFile(1));
        assertEquals("alpha", engine.unitText(0));
        assertNull(engine.unitText(1));
        assertNull(engine.renderPage(0, 800));
        assertArrayEquals(new int[]{100, 200}, engine.pageAspect(0));

        engine.close();
        assertTrue(fake.closed);
    }

    @Test
    public void isFixedPageIsTrueForPdfCbzCbrDjvu() {
        for (ReaderFormat format : new ReaderFormat[]{
                ReaderFormat.PDF, ReaderFormat.CBZ, ReaderFormat.CBR, ReaderFormat.DJVU}) {
            ReaderEngine engine = new FakeEngine(format, "t", Collections.singletonList(""));
            assertTrue(format.name(), engine.isFixedPage());
        }
    }

    @Test
    public void isFixedPageIsFalseForReflowableFormats() {
        for (ReaderFormat format : new ReaderFormat[]{
                ReaderFormat.EPUB, ReaderFormat.TXT, ReaderFormat.FB2, ReaderFormat.DOCX,
                ReaderFormat.ODT, ReaderFormat.RTF, ReaderFormat.MOBI,
                ReaderFormat.XLSX, ReaderFormat.PPTX}) {
            ReaderEngine engine = new FakeEngine(format, "t", Collections.singletonList(""));
            assertFalse(format.name(), engine.isFixedPage());
        }
    }

    @Test
    public void searchReturnsEmptyListForNullOrEmptyQuery() {
        ReaderEngine engine = new FakeEngine(ReaderFormat.TXT, "t",
                Arrays.asList("hello world", "HELLO"));

        List<ReaderEngine.SearchHit> nullHits = engine.search(null);
        assertNotNull(nullHits);
        assertTrue(nullHits.isEmpty());

        List<ReaderEngine.SearchHit> emptyHits = engine.search("");
        assertNotNull(emptyHits);
        assertTrue(emptyHits.isEmpty());
    }

    @Test
    public void searchIsCaseInsensitivePreservesContextCaseAndSkipsBlankUnits() {
        String first = "Hello World, HELLO again!";
        String fourth = "a hello here";
        ReaderEngine engine = new FakeEngine(ReaderFormat.TXT, "t",
                Arrays.asList(first, null, "", fourth));

        List<ReaderEngine.SearchHit> hits = engine.search("hElLo");
        assertEquals(3, hits.size());

        assertEquals(0, hits.get(0).unit);
        assertEquals(0f, hits.get(0).fraction, 1e-6f);
        assertEquals(first, hits.get(0).context);

        assertEquals(0, hits.get(1).unit);
        assertEquals(13f / first.length(), hits.get(1).fraction, 1e-6f);
        assertEquals(first, hits.get(1).context);

        assertEquals(3, hits.get(2).unit);
        assertEquals(2f / fourth.length(), hits.get(2).fraction, 1e-6f);
        assertEquals(fourth, hits.get(2).context);
    }

    @Test
    public void searchUsesLocaleRootLowercasingUnderTurkishDefaultLocale() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(new Locale("tr", "TR"));
            ReaderEngine engine = new FakeEngine(ReaderFormat.TXT, "t",
                    Collections.singletonList("TITLE and I"));

            List<ReaderEngine.SearchHit> upperNeedle = engine.search("title");
            assertEquals(1, upperNeedle.size());
            assertEquals(0, upperNeedle.get(0).unit);
            assertEquals(0f, upperNeedle.get(0).fraction, 1e-6f);

            List<ReaderEngine.SearchHit> dottedINeedle = engine.search("i");
            assertEquals(2, dottedINeedle.size());
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    public void searchClipsContextWindowAndCollapsesWhitespace() {
        String prefix = repeat('a', 80);
        String before = " \n\t ";
        String word = "TARGET";
        String after = " \r\n  ";
        String suffix = repeat('b', 80);
        String text = prefix + before + word + after + suffix;
        int index = prefix.length() + before.length();

        ReaderEngine engine = new FakeEngine(ReaderFormat.TXT, "t",
                Collections.singletonList(text));
        List<ReaderEngine.SearchHit> hits = engine.search("target");

        assertEquals(1, hits.size());
        ReaderEngine.SearchHit hit = hits.get(0);
        int expectedStart = Math.max(0, index - 60);
        int expectedEnd = Math.min(text.length(), index + "target".length() + 60);
        String expectedContext = text.substring(expectedStart, expectedEnd)
                .replaceAll("\\s+", " ").trim();

        assertEquals(index, 84);
        assertEquals(text.length(), 175);
        assertEquals(expectedContext, hit.context);
        assertEquals(text.substring(24, 150).replaceAll("\\s+", " ").trim(), hit.context);
        assertTrue(hit.context.contains("TARGET"));
        assertFalse(hit.context.contains("\n"));
        assertFalse(hit.context.contains("\r"));
        assertFalse(hit.context.contains("\t"));
        assertFalse(hit.context.contains("  "));
        assertEquals(84f / 175f, hit.fraction, 1e-6f);
    }

    @Test
    public void searchContextClampsToTextBoundsNearStartAndEnd() {
        String text = "xx target yy";
        ReaderEngine engine = new FakeEngine(ReaderFormat.TXT, "t",
                Collections.singletonList(text));

        List<ReaderEngine.SearchHit> hits = engine.search("target");
        assertEquals(1, hits.size());
        assertEquals(text, hits.get(0).context);
        assertEquals(3f / text.length(), hits.get(0).fraction, 1e-6f);
    }

    @Test
    public void searchAdvancesByQueryLengthWithoutOverlappingMatches() {
        ReaderEngine engine = new FakeEngine(ReaderFormat.TXT, "t",
                Collections.singletonList("aaaaa"));

        List<ReaderEngine.SearchHit> doubleA = engine.search("aa");
        assertEquals(2, doubleA.size());
        assertEquals(0f, doubleA.get(0).fraction, 1e-6f);
        assertEquals(2f / 5f, doubleA.get(1).fraction, 1e-6f);

        ReaderEngine single = new FakeEngine(ReaderFormat.TXT, "t",
                Collections.singletonList("aaa"));
        assertEquals(3, single.search("a").size());
    }

    @Test
    public void searchCapsEachUnitAtTwentyHitsAndResetsCapPerUnit() {
        String unit0 = repeatPattern("ab ", 50);
        String unit1 = repeatPattern("AB ", 40);
        ReaderEngine engine = new FakeEngine(ReaderFormat.TXT, "t",
                Arrays.asList(unit0, unit1));

        List<ReaderEngine.SearchHit> hits = engine.search("ab");
        assertEquals(40, hits.size());

        for (int i = 0; i < 20; i++) {
            assertEquals(0, hits.get(i).unit);
            assertEquals(i * 3f / unit0.length(), hits.get(i).fraction, 1e-6f);
        }
        for (int i = 0; i < 20; i++) {
            assertEquals(1, hits.get(20 + i).unit);
            assertEquals(i * 3f / unit1.length(), hits.get(20 + i).fraction, 1e-6f);
        }
    }

    @Test
    public void searchStopsAtTwoHundredTotalHitsMidUnit() {
        List<String> texts = new ArrayList<>();
        texts.add(repeatPattern("ab ", 15));
        String fullUnit = repeatPattern("ab ", 25);
        for (int i = 1; i < 12; i++) {
            texts.add(fullUnit);
        }
        ReaderEngine engine = new FakeEngine(ReaderFormat.TXT, "t", texts);

        List<ReaderEngine.SearchHit> hits = engine.search("ab");
        assertEquals(200, hits.size());

        for (int i = 0; i < 15; i++) {
            assertEquals(0, hits.get(i).unit);
        }
        for (int unit = 1; unit <= 9; unit++) {
            int base = 15 + (unit - 1) * 20;
            for (int j = 0; j < 20; j++) {
                ReaderEngine.SearchHit hit = hits.get(base + j);
                assertEquals(unit, hit.unit);
                assertEquals(j * 3f / fullUnit.length(), hit.fraction, 1e-6f);
            }
        }
        for (int j = 0; j < 5; j++) {
            ReaderEngine.SearchHit hit = hits.get(195 + j);
            assertEquals(10, hit.unit);
            assertEquals(j * 3f / fullUnit.length(), hit.fraction, 1e-6f);
        }
    }

    @Test
    public void searchQuadsDefaultReturnsEmptyList() {
        ReaderEngine engine = new FakeEngine(ReaderFormat.PDF, "t",
                Collections.singletonList("text"));
        for (int unit : new int[]{-1, 0, 1, 42}) {
            List<float[]> quads = engine.searchQuads(unit);
            assertNotNull(quads);
            assertTrue(quads.isEmpty());
        }
    }

    @Test
    public void optionalGettersHaveDocumentedDefaultValues() {
        ReaderEngine engine = new FakeEngine(ReaderFormat.PDF, "t",
                Collections.singletonList("text"));
        assertFalse(engine.hasPageTexts());
        assertNull(engine.sessionDir());
        assertNull(engine.bookPort());
    }

    @Test
    public void resourceUrlDefaultReturnsFileUriString() throws Exception {
        ReaderEngine engine = new FakeEngine(ReaderFormat.EPUB, "t",
                Collections.singletonList("text"));
        File withSpaces = new File("/tmp/reader session/chapter 1.html");
        String url = engine.resourceUrl(withSpaces);
        assertEquals(withSpaces.toURI().toString(), url);
        assertTrue(url.startsWith("file:"));
        assertFalse(url.contains(" "));
        assertTrue(url.contains("%20"));

        File relative = new File("books/sample.epub");
        assertEquals(relative.toURI().toString(), engine.resourceUrl(relative));
    }

    @Test
    public void prepareChapterDefaultDelegatesToChapterFileIgnoringStyle() throws Exception {
        FakeEngine fake = new FakeEngine(ReaderFormat.EPUB, "t",
                Arrays.asList("u0", "u1", "u2"));
        ReaderEngine engine = fake;

        File expected = fake.chapterFile(2);
        File preparedDark = engine.prepareChapter(2, "dark");
        assertSame(expected, preparedDark);
        assertEquals(2, fake.lastChapterUnit);

        File preparedNullStyle = engine.prepareChapter(1, null);
        assertSame(fake.chapterFiles[1], preparedNullStyle);
        assertEquals(1, fake.lastChapterUnit);
    }

    @Test
    public void defaultSetterMethodsAreSafeNoOps() {
        FakeEngine fake = new FakeEngine(ReaderFormat.EPUB, "t",
                Arrays.asList("alpha", "beta"));
        fake.toc().add(new ReaderEngine.TocEntry("Original", 0, 0f));
        ReaderEngine engine = fake;

        Map<Integer, List<float[]>> rectMap = new HashMap<>();
        rectMap.put(0, Collections.singletonList(new float[]{1f, 2f, 3f, 4f}));
        List<ReaderEngine.TocEntry> outline = Collections.singletonList(
                new ReaderEngine.TocEntry("Injected", 1, 0.5f));
        String[] pageTexts = {"page zero", "page one"};

        engine.setQuoteRects(rectMap);
        engine.setQuoteRects(Collections.emptyMap());
        engine.setQuoteRects(null);

        engine.setOutline(outline);
        engine.setOutline(Collections.emptyList());
        engine.setOutline(null);

        engine.setSearchQuads(rectMap);
        engine.setSearchQuads(Collections.emptyMap());
        engine.setSearchQuads(null);

        engine.setPageTexts(pageTexts);
        engine.setPageTexts(new String[0]);
        engine.setPageTexts(null);

        assertEquals("alpha", engine.unitText(0));
        assertEquals(1, engine.toc().size());
        assertEquals("Original", engine.toc().get(0).title);
        assertFalse(engine.hasPageTexts());
        assertTrue(engine.searchQuads(0).isEmpty());
        assertNull(engine.sessionDir());
    }

    @Test
    public void overridingImplementationReceivesInterfaceCalls() throws Exception {
        OverridingEngine fake = new OverridingEngine();
        ReaderEngine engine = fake;

        assertTrue(engine.hasPageTexts());
        assertSame(fake.sessionDir, engine.sessionDir());
        assertSame(fake.bookPort, engine.bookPort());
        assertSame(fake.quads, engine.searchQuads(0));

        Map<Integer, List<float[]>> rects = new HashMap<>();
        rects.put(3, Collections.singletonList(new float[]{5f, 6f, 7f, 8f}));
        List<ReaderEngine.TocEntry> outline = new ArrayList<>();
        Map<Integer, List<float[]>> quads = new HashMap<>();
        String[] texts = {"p0"};

        engine.setQuoteRects(rects);
        engine.setOutline(outline);
        engine.setSearchQuads(quads);
        engine.setPageTexts(texts);

        assertSame(rects, fake.quoteRectsArg);
        assertSame(outline, fake.outlineArg);
        assertSame(quads, fake.searchQuadsArg);
        assertSame(texts, fake.pageTextsArg);

        File styled = engine.prepareChapter(1, "sepia");
        assertSame(fake.styledFile, styled);
        assertEquals(1, fake.lastPreparedUnit);
        assertEquals("sepia", fake.lastPreparedStyle);
        assertEquals(-1, ((FakeEngine) fake).lastChapterUnit);

        File resource = new File("images/pic.png");
        assertEquals("custom://pic.png", engine.resourceUrl(resource));
    }
}
