package io.github.abdurazaaqmohammed.data.reader.storeextra;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import io.github.abdurazaaqmohammed.feature.reader.store.ReaderStoreRepositoryImpl;
import io.github.abdurazaaqmohammed.domain.reader.library.Bookmark;
import io.github.abdurazaaqmohammed.domain.reader.library.BookState;
import io.github.abdurazaaqmohammed.domain.reader.library.Quote;
import io.github.abdurazaaqmohammed.domain.reader.library.ReaderStoreRepository;
import io.github.abdurazaaqmohammed.feature.reader.ReaderStore;

/**
 * Bidirectional on-disk format compatibility between the domain repository adapter
 * and the legacy {@link ReaderStore}. Pure JVM only: temporary directories are cleaned
 * up by JUnit's {@link TemporaryFolder} and Android-only delete helpers are never called.
 */
public class ReaderStoreCrossCompatibilityTest {

    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    private File book(String name, String content) throws Exception {
        File file = folder.newFile(name);
        Files.write(file.toPath(), content.getBytes(StandardCharsets.UTF_8));
        return file;
    }

    private static void assertRectEquals(float[] expected, float[] actual) {
        if (expected == null) {
            assertNull(actual);
            return;
        }
        assertNotNull(actual);
        assertEquals(4, actual.length);
        for (int i = 0; i < 4; i++) {
            assertEquals(expected[i], actual[i], 0f);
        }
    }

    /** Domain expected vs native actual: checks every native field explicitly. */
    private static void assertDomainMatchesNative(BookState expected, ReaderStore.BookState actual) {
        assertNotNull(actual);
        assertEquals(expected.unit, actual.unit);
        assertEquals(expected.fraction, actual.fraction, 0f);
        assertEquals(expected.lastOpenedAt, actual.lastOpenedAt);
        assertEquals(expected.bookmarks.size(), actual.bookmarks.size());
        for (int i = 0; i < expected.bookmarks.size(); i++) {
            Bookmark e = expected.bookmarks.get(i);
            ReaderStore.Bookmark a = actual.bookmarks.get(i);
            assertEquals(e.unit, a.unit);
            assertEquals(e.fraction, a.fraction, 0f);
            assertEquals(e.label, a.label);
            assertEquals(e.createdAt, a.createdAt);
        }
        assertEquals(expected.quotes.size(), actual.quotes.size());
        for (int i = 0; i < expected.quotes.size(); i++) {
            Quote e = expected.quotes.get(i);
            ReaderStore.Quote a = actual.quotes.get(i);
            assertEquals(e.unit, a.unit);
            assertEquals(e.text, a.text);
            assertEquals(e.note, a.note);
            assertEquals(e.colorIndex, a.colorIndex);
            assertEquals(e.createdAt, a.createdAt);
            assertEquals(e.prefix, a.prefix);
            assertEquals(e.suffix, a.suffix);
            assertEquals(e.hasRect(), a.hasRect());
            assertEquals(e.rectX0, a.rectX0, 0f);
            assertEquals(e.rectY0, a.rectY0, 0f);
            assertEquals(e.rectX1, a.rectX1, 0f);
            assertEquals(e.rectY1, a.rectY1, 0f);
            assertRectEquals(e.rect(), a.rect());
        }
    }

    /** Native expected vs domain actual: checks every domain DTO field and rect(). */
    private static void assertNativeMatchesDomain(ReaderStore.BookState expected, BookState actual) {
        assertNotNull(actual);
        assertEquals(expected.unit, actual.unit);
        assertEquals(expected.fraction, actual.fraction, 0f);
        assertEquals(expected.lastOpenedAt, actual.lastOpenedAt);
        assertEquals(expected.bookmarks.size(), actual.bookmarks.size());
        for (int i = 0; i < expected.bookmarks.size(); i++) {
            ReaderStore.Bookmark e = expected.bookmarks.get(i);
            Bookmark a = actual.bookmarks.get(i);
            assertEquals(e.unit, a.unit);
            assertEquals(e.fraction, a.fraction, 0f);
            assertEquals(e.label, a.label);
            assertEquals(e.createdAt, a.createdAt);
        }
        assertEquals(expected.quotes.size(), actual.quotes.size());
        for (int i = 0; i < expected.quotes.size(); i++) {
            ReaderStore.Quote e = expected.quotes.get(i);
            Quote a = actual.quotes.get(i);
            assertEquals(e.unit, a.unit);
            assertEquals(e.text, a.text);
            assertEquals(e.note, a.note);
            assertEquals(e.colorIndex, a.colorIndex);
            assertEquals(e.createdAt, a.createdAt);
            assertEquals(e.prefix, a.prefix);
            assertEquals(e.suffix, a.suffix);
            assertEquals(e.hasRect(), a.hasRect());
            assertEquals(e.rectX0, a.rectX0, 0f);
            assertEquals(e.rectY0, a.rectY0, 0f);
            assertEquals(e.rectX1, a.rectX1, 0f);
            assertEquals(e.rectY1, a.rectY1, 0f);
            assertRectEquals(e.rect(), a.rect());
        }
    }

    private static void assertSameDomainState(BookState expected, BookState actual) {
        assertNotNull(actual);
        assertEquals(expected.unit, actual.unit);
        assertEquals(expected.fraction, actual.fraction, 0f);
        assertEquals(expected.lastOpenedAt, actual.lastOpenedAt);
        assertEquals(expected.bookmarks.size(), actual.bookmarks.size());
        for (int i = 0; i < expected.bookmarks.size(); i++) {
            Bookmark e = expected.bookmarks.get(i);
            Bookmark a = actual.bookmarks.get(i);
            assertEquals(e.unit, a.unit);
            assertEquals(e.fraction, a.fraction, 0f);
            assertEquals(e.label, a.label);
            assertEquals(e.createdAt, a.createdAt);
        }
        assertEquals(expected.quotes.size(), actual.quotes.size());
        for (int i = 0; i < expected.quotes.size(); i++) {
            Quote e = expected.quotes.get(i);
            Quote a = actual.quotes.get(i);
            assertEquals(e.unit, a.unit);
            assertEquals(e.text, a.text);
            assertEquals(e.note, a.note);
            assertEquals(e.colorIndex, a.colorIndex);
            assertEquals(e.createdAt, a.createdAt);
            assertEquals(e.prefix, a.prefix);
            assertEquals(e.suffix, a.suffix);
            assertEquals(e.hasRect(), a.hasRect());
            assertRectEquals(e.rect(), a.rect());
        }
    }

    private static ReaderStore.Bookmark nativeBookmark(Bookmark b) {
        return new ReaderStore.Bookmark(b.unit, b.fraction, b.label, b.createdAt);
    }

    private static ReaderStore.Quote nativeQuote(Quote q) {
        return new ReaderStore.Quote(q.unit, q.text, q.note, q.colorIndex, q.createdAt,
                q.prefix, q.suffix, q.rect());
    }

    private static void addNativeFixture(ReaderStore.BookState state, int seed) {
        state.bookmarks.add(new ReaderStore.Bookmark(10 + seed, 0.125f,
                "原生书签 " + seed + " & 100% = ok", 1_700_000_000_100L + seed));
        state.bookmarks.add(new ReaderStore.Bookmark(20 + seed, 0.75f,
                "native-bm-" + seed + "+space", 1_700_000_000_200L + seed));
        state.quotes.add(new ReaderStore.Quote(10 + seed, "native text " + seed, "native note " + seed,
                seed, 1_700_000_000_300L + seed, "native pre " + seed, "native suf " + seed,
                new float[]{1.25f + seed, 2.5f, 300.75f, 400.125f}));
        state.quotes.add(new ReaderStore.Quote(20 + seed, "plain native quote", "",
                seed + 3, 1_700_000_000_400L + seed));
    }

    @Test
    public void repoSaveProducesNativeReadableStateWithExactFields() throws Exception {
        File dir = folder.newFolder("fwd-store");
        File book = book("forward-书籍.epub", "forward-book-payload");
        ReaderStore nativeStore = new ReaderStore(dir);
        ReaderStoreRepository repo = new ReaderStoreRepositoryImpl(dir);

        BookState state = repo.load(book);
        state.unit = 14;
        state.fraction = 0.71875f;
        state.lastOpenedAt = 123_456_789_012L; // non-default input; save() stamps it like native save

        Bookmark bm1 = new Bookmark(14, 0.71875f, "第十四章 = 100% & +", 1_700_100_000_001L);
        Bookmark bm2 = new Bookmark(3, 0.0f, "开头标签 \"引号\" '单引号' 📖", 1_700_100_000_002L);
        Bookmark bm3 = new Bookmark(99, 1.0f, "末尾%2B标签", 1_700_100_000_003L);
        state.bookmarks.add(bm1);
        state.bookmarks.add(bm2);
        state.bookmarks.add(bm3);

        Quote q1 = new Quote(14, "带颜色与坐标的原文 = & %", "批注 note with spaces",
                4, 1_700_100_000_101L, "前文前缀 ", " 后缀", new float[]{0f, 12.5f, 595.25f, 841.75f});
        Quote q2 = new Quote(5, "有前后文但无矩形", "note-2",
                0, 1_700_100_000_102L, "pre-2", "suf-2", null);
        Quote q3 = new Quote(1, "五参数构造 quote", "", 7, 1_700_100_000_103L);
        state.quotes.add(q1);
        state.quotes.add(q2);
        state.quotes.add(q3);

        assertEquals(nativeStore.bookId(book), repo.bookId(book));
        assertEquals(nativeStore.contentId(book), repo.contentId(book));
        assertEquals(nativeStore.stateFile(book), repo.stateFile(book));

        long beforeSave = System.currentTimeMillis();
        repo.save(book, state);
        long afterSave = System.currentTimeMillis();

        // Fresh native instance reads the exact bytes written by the repository.
        ReaderStore freshNative = new ReaderStore(dir);
        ReaderStore.BookState nativeLoaded = freshNative.load(book);
        assertEquals(14, nativeLoaded.unit);
        assertEquals(0.71875f, nativeLoaded.fraction, 0f);
        assertTrue(nativeLoaded.lastOpenedAt >= beforeSave && nativeLoaded.lastOpenedAt <= afterSave);
        assertEquals(3, nativeLoaded.bookmarks.size());
        assertEquals(bm1.label, nativeLoaded.bookmarks.get(0).label);
        assertEquals(3, nativeLoaded.quotes.size());
        assertEquals("批注 note with spaces", nativeLoaded.quotes.get(0).note);
        assertEquals(4, nativeLoaded.quotes.get(0).colorIndex);
        assertEquals(595.25f, nativeLoaded.quotes.get(0).rectX1, 0f);

        BookState expectedPersisted = repo.load(book);
        assertEquals(nativeLoaded.lastOpenedAt, expectedPersisted.lastOpenedAt);
        assertDomainMatchesNative(expectedPersisted, nativeLoaded);
        assertDomainMatchesNative(expectedPersisted, freshNative.read(repo.stateFile(book)));

        // Bookmarks and quotes match the caller's domain values field-for-field.
        BookState expectedItems = new BookState();
        expectedItems.unit = 14;
        expectedItems.fraction = 0.71875f;
        expectedItems.lastOpenedAt = expectedPersisted.lastOpenedAt;
        expectedItems.bookmarks.add(bm1);
        expectedItems.bookmarks.add(bm2);
        expectedItems.bookmarks.add(bm3);
        expectedItems.quotes.add(q1);
        expectedItems.quotes.add(q2);
        expectedItems.quotes.add(q3);
        assertSameDomainState(expectedItems, expectedPersisted);
        assertSameDomainState(expectedItems, repo.load(book));

        // Domain save does not mutate caller's lastOpenedAt field.
        assertEquals(123_456_789_012L, state.lastOpenedAt);
    }

    @Test
    public void nativeSaveProducesRepositoryReadableStateWithAllDtoFields() throws Exception {
        File dir = folder.newFolder("rev-store");
        File book = book("reverse.pdf", "reverse-native-pdf-content");
        ReaderStore nativeStore = new ReaderStore(dir);
        ReaderStoreRepository repo = new ReaderStoreRepositoryImpl(dir);

        ReaderStore.BookState nativeState = nativeStore.load(book);
        nativeState.unit = 27;
        nativeState.fraction = 0.34375f;
        nativeState.lastOpenedAt = 555_444_333_222L;
        nativeState.bookmarks.add(new ReaderStore.Bookmark(0, 0f, "", 99L));
        nativeState.bookmarks.add(new ReaderStore.Bookmark(27, 0.34375f, "原生第27页 & = % +", 1_650_000_000_001L));
        nativeState.bookmarks.add(new ReaderStore.Bookmark(3, 1f, "native label 3", Long.MAX_VALUE - 1));

        nativeState.quotes.add(new ReaderStore.Quote(1, "plain ctor quote", "ctor note", 2, 111L));
        nativeState.quotes.add(new ReaderStore.Quote(7, "7-arg ctor quote", "note with 100%", 6, 222L,
                "before-anchor ", " after-anchor"));
        nativeState.quotes.add(new ReaderStore.Quote(27, "pdf 选区 rect 文本", "精确批注",
                12, 333L, "锚点前", "锚点后", new float[]{-3.5f, 0.125f, 720.75f, 1024.5f}));

        long beforeSave = System.currentTimeMillis();
        nativeStore.save(book, nativeState);
        long afterSave = System.currentTimeMillis();

        // Native ground truth as persisted on disk (save stamps lastOpenedAt).
        ReaderStore.BookState nativeFromDisk = new ReaderStore(dir).load(book);
        assertTrue(nativeFromDisk.lastOpenedAt >= beforeSave && nativeFromDisk.lastOpenedAt <= afterSave);

        BookState viaRepo = new ReaderStoreRepositoryImpl(dir).load(book);
        assertNativeMatchesDomain(nativeFromDisk, viaRepo);
        assertEquals(3, viaRepo.bookmarks.size());
        assertEquals(27, viaRepo.unit);
        assertEquals(0.34375f, viaRepo.fraction, 0f);
        assertEquals(3, viaRepo.quotes.size());
        assertEquals(12, viaRepo.quotes.get(2).colorIndex);
        assertEquals("精确批注", viaRepo.quotes.get(2).note);
        assertEquals("锚点前", viaRepo.quotes.get(2).prefix);
        assertEquals("锚点后", viaRepo.quotes.get(2).suffix);
        assertArrayEquals(new float[]{-3.5f, 0.125f, 720.75f, 1024.5f}, viaRepo.quotes.get(2).rect(), 0f);
        assertNull(viaRepo.quotes.get(1).rect());
        assertTrue(Float.isNaN(viaRepo.quotes.get(1).rectX0));
    }

    @Test
    public void directWriteAndReadPreserveExactNonDefaultLastOpenedAtBothWays() throws Exception {
        File dir = folder.newFolder("exact-ts-store");
        File book = book("timestamps.epub", "timestamp-payload");
        ReaderStore nativeStore = new ReaderStore(dir);
        ReaderStoreRepository repo = new ReaderStoreRepositoryImpl(dir);

        // Repository write(file, state) -> native read(file): exact lastOpenedAt, no save stamping.
        BookState domainWritten = new BookState();
        domainWritten.unit = 33;
        domainWritten.fraction = 0.4375f;
        domainWritten.lastOpenedAt = 1_701_234_567_890L;
        domainWritten.bookmarks.add(new Bookmark(33, 0.4375f, "repo direct write", 101L));
        domainWritten.quotes.add(new Quote(33, "direct quote", "direct note", 5, 202L,
                "dp", "ds", new float[]{7.5f, 8.5f, 9.5f, 10.5f}));

        File fileA = new File(dir, "direct-from-repo.txt");
        repo.write(fileA, domainWritten);
        ReaderStore.BookState nativeReadA = nativeStore.read(fileA);
        assertNotNull(nativeReadA);
        assertEquals(1_701_234_567_890L, nativeReadA.lastOpenedAt);
        assertDomainMatchesNative(domainWritten, nativeReadA);

        // Native write(file, state) on the book's primary state path -> repo.load(book).
        ReaderStore.BookState nativeWritten = new ReaderStore.BookState();
        nativeWritten.unit = 41;
        nativeWritten.fraction = 0.90625f;
        nativeWritten.lastOpenedAt = 1_609_876_543_210L;
        nativeWritten.bookmarks.add(new ReaderStore.Bookmark(41, 0.90625f, "native direct write", 303L));
        nativeWritten.quotes.add(new ReaderStore.Quote(41, "native direct quote", "n-note", 3, 404L,
                "np", "ns", new float[]{-1.5f, -2.5f, -3.5f, -4.5f}));

        nativeStore.write(repo.stateFile(book), nativeWritten);
        assertNull(nativeStore.read(new File(dir, "missing-state-file.txt")));

        BookState domainRead = repo.load(book);
        assertEquals(1_609_876_543_210L, domainRead.lastOpenedAt);
        assertNativeMatchesDomain(nativeWritten, domainRead);

        // Native write -> repository read(file) on arbitrary path as well.
        File fileB = new File(dir, "direct-from-native.txt");
        nativeStore.write(fileB, nativeWritten);
        BookState domainReadB = repo.read(fileB);
        assertNativeMatchesDomain(nativeWritten, domainReadB);
        assertEquals(1_609_876_543_210L, domainReadB.lastOpenedAt);
    }

    @Test
    public void legacyShortQuoteLinesReadAndUpgradeIdentically() throws Exception {
        File dir = folder.newFolder("legacy-lines-store");
        File legacyFile = new File(dir, "legacy-build-state.txt");

        // Older builds wrote 5 quote fields, later builds 7 (anchor) and 11 (rect).
        String legacyRawBookmark = "4\t0.25\t旧版书签 = 1 & 2\t888888";
        String legacyQuote5 = "2\t旧版引文无锚点\t旧备注\t1\t777";
        String legacyQuote7 = "3\t七字段引文\t七字段备注\t4\t888\t前缀p\t后缀s";
        String legacyQuote11 = "9\t含矩形引文\t矩形备注\t2\t999\tpre9\tsuf9\t1.5\t2.5\t3.5\t4.5";

        StringBuilder text = new StringBuilder();
        text.append("unit=4\n");
        text.append("fraction=0.25\n");
        text.append("lastOpenedAt=1599999999999\n");
        text.append("bookmark.0=").append(URLEncoder.encode(legacyRawBookmark, "UTF-8")).append('\n');
        text.append("quote.0=").append(URLEncoder.encode(legacyQuote5, "UTF-8")).append('\n');
        text.append("quote.1=").append(URLEncoder.encode(legacyQuote7, "UTF-8")).append('\n');
        text.append("quote.2=").append(URLEncoder.encode(legacyQuote11, "UTF-8")).append('\n');
        Files.write(legacyFile.toPath(), text.toString().getBytes(StandardCharsets.UTF_8));

        ReaderStore nativeStore = new ReaderStore(dir);
        ReaderStoreRepository repo = new ReaderStoreRepositoryImpl(dir);

        ReaderStore.BookState nativeRead = nativeStore.read(legacyFile);
        BookState domainRead = repo.read(legacyFile);
        assertNotNull(nativeRead);
        assertNotNull(domainRead);
        assertNativeMatchesDomain(nativeRead, domainRead);
        assertEquals(1_599_999_999_999L, domainRead.lastOpenedAt);
        assertEquals(3, domainRead.quotes.size());
        assertEquals("", domainRead.quotes.get(0).prefix);
        assertEquals("", domainRead.quotes.get(0).suffix);
        assertNull(domainRead.quotes.get(0).rect());
        assertEquals("前缀p", domainRead.quotes.get(1).prefix);
        assertEquals("后缀s", domainRead.quotes.get(1).suffix);
        assertNull(domainRead.quotes.get(1).rect());
        assertArrayEquals(new float[]{1.5f, 2.5f, 3.5f, 4.5f}, domainRead.quotes.get(2).rect(), 0f);

        // Upgrading through repository write() stays readable by native store.
        File upgradedFile = new File(dir, "upgraded-by-repo.txt");
        repo.write(upgradedFile, domainRead);
        ReaderStore.BookState nativeUpgraded = nativeStore.read(upgradedFile);
        assertDomainMatchesNative(domainRead, nativeUpgraded);
        assertEquals(1_599_999_999_999L, nativeUpgraded.lastOpenedAt);

        // Upgrading through repository save() stamps lastOpenedAt identically for both readers.
        File book = book("legacy-import.epub", "legacy-import-book-bytes");
        repo.save(book, domainRead);
        assertNativeMatchesDomain(nativeStore.load(book), repo.load(book));
        assertEquals(3, nativeStore.load(book).quotes.size());
    }

    @Test
    public void contentAliasLookupWorksAcrossNativeAndRepository() throws Exception {
        File dir = folder.newFolder("cross-alias-store");
        File original = book("original-name.epub", "identical-content-bytes-for-cross-alias");
        File movedCopy = book("renamed-location.epub", "identical-content-bytes-for-cross-alias");
        movedCopy.setLastModified(original.lastModified() + 120_000L);
        assertFalse(original.getAbsolutePath().equals(movedCopy.getAbsolutePath()));

        ReaderStore nativeStore = new ReaderStore(dir);
        ReaderStoreRepository repo = new ReaderStoreRepositoryImpl(dir);

        // Native saves on original path -> repository resolves moved copy via content alias.
        ReaderStore.BookState nativeState = nativeStore.load(original);
        nativeState.unit = 6;
        nativeState.fraction = 0.125f;
        addNativeFixture(nativeState, 50);
        nativeStore.save(original, nativeState);

        BookState viaRepoMoved = repo.load(movedCopy);
        assertNativeMatchesDomain(nativeStore.load(movedCopy), viaRepoMoved);
        assertEquals(6, viaRepoMoved.unit);
        assertEquals(2, viaRepoMoved.bookmarks.size());
        assertEquals(2, viaRepoMoved.quotes.size());

        // Repository updates on original path -> native reads moved copy and sees both alias and items.
        repo.updatePosition(original, 19, 0.625f);
        Bookmark extra = new Bookmark(19, 0.625f, "repo added via alias", 1_700_555_000L);
        repo.addBookmark(original, extra);

        ReaderStore.BookState nativeMovedAfterRepo = nativeStore.load(movedCopy);
        assertEquals(19, nativeMovedAfterRepo.unit);
        assertEquals(0.625f, nativeMovedAfterRepo.fraction, 0f);
        assertEquals(3, nativeMovedAfterRepo.bookmarks.size());
        assertEquals(extra.label, nativeMovedAfterRepo.bookmarks.get(2).label);
        assertEquals(2, nativeMovedAfterRepo.quotes.size());
        assertNativeMatchesDomain(nativeMovedAfterRepo, repo.load(movedCopy));
    }

    @Test
    public void consecutiveRepositoryUpdatesAccumulateOnTopOfNativeSeed() throws Exception {
        File dir = folder.newFolder("accumulate-store");
        File book = book("accumulate.epub", "accumulate-book-content");
        ReaderStore nativeStore = new ReaderStore(dir);
        ReaderStoreRepository repo = new ReaderStoreRepositoryImpl(dir);

        ReaderStore.BookState seed = nativeStore.load(book);
        seed.unit = 2;
        seed.fraction = 0.1f;
        addNativeFixture(seed, 1);
        nativeStore.save(book, seed);

        Bookmark b3 = new Bookmark(8, 0.5f, "repo bookmark A", 10_001L);
        Bookmark b4 = new Bookmark(9, 1.0f, "repo bookmark B", 10_002L);
        Quote q3 = new Quote(8, "repo quote A", "repo note A", 4, 20_001L,
                "ra-pre", "ra-suf", new float[]{11f, 22f, 33f, 44f});
        Quote q4 = new Quote(9, "repo quote B", "", 1, 20_002L);

        BookState returned = repo.updatePosition(book, 8, 0.5f);
        returned = repo.addBookmark(book, b3);
        returned = repo.addQuote(book, q3);
        returned = repo.updatePosition(book, 9, 1f);
        returned = repo.addBookmark(book, b4);
        returned = repo.addQuote(book, q4);

        // Returned state accumulated every item in insertion order without losing native seeds.
        assertEquals(9, returned.unit);
        assertEquals(1f, returned.fraction, 0f);
        assertEquals(4, returned.bookmarks.size());
        assertEquals(4, returned.quotes.size());

        // Native load directly from disk agrees field-for-field with repository reload.
        BookState repoReloaded = repo.load(book);
        assertSameDomainState(returned, repoReloaded);
        assertEquals(returned.lastOpenedAt, repoReloaded.lastOpenedAt);
        ReaderStore.BookState nativeLoaded = new ReaderStore(dir).load(book);
        assertDomainMatchesNative(repoReloaded, nativeLoaded);

        assertEquals("原生书签 1 & 100% = ok", nativeLoaded.bookmarks.get(0).label);
        assertEquals("native-bm-1+space", nativeLoaded.bookmarks.get(1).label);
        assertEquals(b3.label, nativeLoaded.bookmarks.get(2).label);
        assertEquals(b4.label, nativeLoaded.bookmarks.get(3).label);
        assertEquals("native text 1", nativeLoaded.quotes.get(0).text);
        assertEquals("plain native quote", nativeLoaded.quotes.get(1).text);
        assertEquals(q3.text, nativeLoaded.quotes.get(2).text);
        assertArrayEquals(q3.rect(), nativeLoaded.quotes.get(2).rect(), 0f);
        assertEquals(q4.text, nativeLoaded.quotes.get(3).text);
    }

    @Test
    public void interleavedNativeAndRepositoryEditsKeepSingleConsistentHistory() throws Exception {
        File dir = folder.newFolder("interleaved-store");
        File book = book("interleaved.epub", "interleaved-content");
        ReaderStore nativeStore = new ReaderStore(dir);
        ReaderStoreRepository repo = new ReaderStoreRepositoryImpl(dir);

        repo.updatePosition(book, 1, 0.25f);
        Bookmark repoB1 = new Bookmark(1, 0.25f, "repo-b1", 1L);
        repo.addBookmark(book, repoB1);

        // Native session loads, mutates position and appends its own bookmark/quote.
        ReaderStore.BookState ns = nativeStore.load(book);
        ns.unit = 2;
        ns.fraction = 0.5f;
        ReaderStore.Bookmark nativeB2 = nativeBookmark(new Bookmark(2, 0.5f, "native-b2", 2L));
        ns.bookmarks.add(nativeB2);
        ReaderStore.Quote nativeQ1 = nativeQuote(new Quote(2, "native-q1", "nq1-note", 3, 3L,
                "npre", "nsuf", new float[]{5f, 6f, 7f, 8f}));
        ns.quotes.add(nativeQ1);
        nativeStore.save(book, ns);

        // Repository appends more and updates position again; old native items must survive.
        Bookmark repoB3 = new Bookmark(5, 0.75f, "repo-b3", 4L);
        Quote repoQ2 = new Quote(5, "repo-q2", "rq2-note", 2, 5L);
        repo.addBookmark(book, repoB3);
        repo.addQuote(book, repoQ2);
        repo.updatePosition(book, 5, 0.75f);

        // Native session removes its first bookmark and appends one more quote.
        ReaderStore.BookState ns2 = nativeStore.load(book);
        ns2.bookmarks.remove(0);
        ReaderStore.Quote nativeQ3 = new ReaderStore.Quote(5, "native-q3-after-remove", "", 1, 6L);
        ns2.quotes.add(nativeQ3);
        nativeStore.save(book, ns2);

        ReaderStore.BookState finalNative = new ReaderStore(dir).load(book);
        BookState finalRepo = new ReaderStoreRepositoryImpl(dir).load(book);
        assertNativeMatchesDomain(finalNative, finalRepo);
        assertEquals(5, finalRepo.unit);
        assertEquals(0.75f, finalRepo.fraction, 0f);
        assertEquals(2, finalRepo.bookmarks.size());
        assertEquals("native-b2", finalRepo.bookmarks.get(0).label);
        assertEquals(repoB3.label, finalRepo.bookmarks.get(1).label);
        assertEquals(3, finalRepo.quotes.size());
        assertEquals("native-q1", finalRepo.quotes.get(0).text);
        assertEquals(repoQ2.text, finalRepo.quotes.get(1).text);
        assertEquals("native-q3-after-remove", finalRepo.quotes.get(2).text);
    }

    @Test
    public void updatePositionFractionBoundariesMatchNativeStoreWithoutClamping() throws Exception {
        File dir = folder.newFolder("bounds-store");
        File repoBook = book("bounds-repo.epub", "bounds-repo-distinct-content");
        File nativeTwin = book("bounds-native.epub", "bounds-native-distinct-content");
        ReaderStore nativeStore = new ReaderStore(dir);
        ReaderStoreRepository repo = new ReaderStoreRepositoryImpl(dir);

        Bookmark keptBm = new Bookmark(1, 0.25f, "kept across position updates", 42L);
        Quote keptQ = new Quote(1, "kept quote", "kept note", 2, 43L, "kp", "ks",
                new float[]{0.5f, 1.5f, 2.5f, 3.5f});
        repo.addBookmark(repoBook, keptBm);
        repo.addQuote(repoBook, keptQ);

        // ReaderStore and ReaderStoreRepositoryImpl do NOT clamp fraction: updatePosition
        // assigns state.fraction = fraction directly and save() writes Float.toString as-is.
        // 0f, 0.5f, 1f are required boundaries; -0.125f and 1.25f prove no hidden clamp exists.
        float[] fractions = {0f, 0.5f, 1f, -0.125f, 1.25f};
        for (int i = 0; i < fractions.length; i++) {
            float fraction = fractions[i];
            int unit = 100 + i;

            BookState fromRepo = repo.updatePosition(repoBook, unit, fraction);
            assertEquals(unit, fromRepo.unit);
            assertEquals(fraction, fromRepo.fraction, 0f);
            assertEquals(1, fromRepo.bookmarks.size());
            assertEquals(1, fromRepo.quotes.size());

            // Equivalent native update pattern: load -> assign unit/fraction -> save.
            ReaderStore.BookState twinState = nativeStore.load(nativeTwin);
            twinState.bookmarks.clear();
            twinState.quotes.clear();
            twinState.bookmarks.add(nativeBookmark(keptBm));
            twinState.quotes.add(nativeQuote(keptQ));
            twinState.unit = unit;
            twinState.fraction = fraction;
            nativeStore.save(nativeTwin, twinState);

            ReaderStore.BookState nativeTwinLoaded = new ReaderStore(dir).load(nativeTwin);
            ReaderStore.BookState nativeReadOfRepoBook = new ReaderStore(dir).load(repoBook);
            assertEquals(nativeTwinLoaded.unit, nativeReadOfRepoBook.unit);
            assertEquals(nativeTwinLoaded.fraction, nativeReadOfRepoBook.fraction, 0f);
            assertEquals(fraction, nativeReadOfRepoBook.fraction, 0f);
            assertDomainMatchesNative(fromRepo, nativeReadOfRepoBook);
            assertEquals(nativeTwinLoaded.bookmarks.get(0).fraction, nativeReadOfRepoBook.bookmarks.get(0).fraction, 0f);
            assertEquals(nativeTwinLoaded.quotes.get(0).rectX1, nativeReadOfRepoBook.quotes.get(0).rectX1, 0f);
        }
    }
}
