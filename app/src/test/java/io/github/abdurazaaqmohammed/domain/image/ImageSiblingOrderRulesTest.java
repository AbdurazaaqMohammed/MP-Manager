package io.github.abdurazaaqmohammed.domain.image;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import io.github.abdu.domain.image.ImageSiblingOrderRules;

public class ImageSiblingOrderRulesTest {

    private final ImageSiblingOrderRules rules = ImageSiblingOrderRules.defaultInstance;

    @Test
    public void baseNameOfHandlesNestedRootAndEdgePaths() {
        assertEquals("a.png", rules.baseNameOf("dir/sub/a.png"));
        assertEquals("a.png", rules.baseNameOf("/root/a.png"));
        assertEquals("a.png", rules.baseNameOf("a.png"));
        assertEquals("", rules.baseNameOf("dir/"));
        assertEquals("", rules.baseNameOf(""));
        assertEquals("", rules.baseNameOf(null));
    }

    @Test
    public void parentPathOfHandlesNestedRootAndEdgePaths() {
        assertEquals("dir/sub", rules.parentPathOf("dir/sub/a.png"));
        assertEquals("", rules.parentPathOf("a.png"));
        assertEquals("", rules.parentPathOf("/a.png"));
        assertEquals("/dir", rules.parentPathOf("/dir/a.png"));
        assertEquals("dir", rules.parentPathOf("dir/"));
        assertEquals("", rules.parentPathOf(""));
        assertEquals("", rules.parentPathOf(null));
    }

    @Test
    public void isDirectChildOfRejectsDeeperAndOtherFolders() {
        assertTrue(rules.isDirectChildOf("dir/a.png", "dir"));
        assertTrue(rules.isDirectChildOf("a.png", ""));
        assertTrue(rules.isDirectChildOf("a.png", null));
        assertFalse(rules.isDirectChildOf("dir/sub/a.png", "dir"));
        assertFalse(rules.isDirectChildOf("other/a.png", "dir"));
        assertFalse(rules.isDirectChildOf("dir2/a.png", "dir"));
        assertFalse(rules.isDirectChildOf(null, "dir"));
    }

    @Test
    public void archiveSortKeyUsesBaseWhenExactOrderSaved() {
        assertEquals("zip.apk!dir", rules.resolveArchiveSortFolderKey("zip.apk", "dir", true, false));
        assertEquals("zip.apk!dir", rules.resolveArchiveSortFolderKey("zip.apk", "dir", true, true));
    }

    @Test
    public void archiveSortKeyFallsBackToSlashWhenExactMissing() {
        assertEquals("zip.apk!dir/", rules.resolveArchiveSortFolderKey("zip.apk", "dir", false, true));
        assertEquals("zip.apk!dir", rules.resolveArchiveSortFolderKey("zip.apk", "dir", false, false));
    }

    @Test
    public void archiveSortKeyNeverAppendsSlashForEmptyParentOrNullZip() {
        assertEquals("zip.apk!", rules.resolveArchiveSortFolderKey("zip.apk", "", false, true));
        assertEquals("zip.apk!", rules.resolveArchiveSortFolderKey("zip.apk", null, false, true));
        assertEquals("!dir/", rules.resolveArchiveSortFolderKey(null, "dir", false, true));
        assertEquals("!", rules.resolveArchiveSortFolderKey(null, "", false, true));
    }

    @Test
    public void ensureStartPathInOrderPreservesOrderAndAvoidsDuplicates() {
        List<String> sorted = new ArrayList<>(Arrays.asList("b.png", "a.png", "c.png"));
        List<String> queue = rules.ensureStartPathInOrder(sorted, "a.png");
        assertEquals(Arrays.asList("b.png", "a.png", "c.png"), queue);
        assertNotSame(sorted, queue);
        assertEquals(3, sorted.size());

        List<String> missing = rules.ensureStartPathInOrder(sorted, "z.png");
        assertEquals(Arrays.asList("b.png", "a.png", "c.png", "z.png"), missing);
        assertEquals(3, sorted.size());
    }

    @Test
    public void ensureStartPathInOrderHandlesNullAndEmptyInputs() {
        assertEquals(Collections.singletonList("s.png"),
                rules.ensureStartPathInOrder(null, "s.png"));
        assertEquals(Collections.singletonList("s.png"),
                rules.ensureStartPathInOrder(Collections.emptyList(), "s.png"));
        assertEquals(Arrays.asList("a.png", null),
                rules.ensureStartPathInOrder(Collections.singletonList("a.png"), null));
        assertEquals(Arrays.asList("a.png", null),
                rules.ensureStartPathInOrder(Arrays.asList("a.png", null), null));
    }

    @Test
    public void resolveStartIndexUsesStartPathPositionInSortedOrder() {
        List<String> ordered = Arrays.asList("a.png", "b.png", "c.png");
        assertEquals(2, rules.resolveStartIndex(ordered, "c.png", -1));
        assertEquals(0, rules.resolveStartIndex(ordered, "a.png", -1));
    }

    @Test
    public void resolveStartIndexFallsBackToZeroWhenStartMissing() {
        List<String> ordered = Arrays.asList("a.png", "b.png", "c.png");
        assertEquals(0, rules.resolveStartIndex(ordered, "missing.png", -1));
        assertEquals(0, rules.resolveStartIndex(ordered, null, -1));
    }

    @Test
    public void resolveStartIndexBreaksTieInFavorOfValidRestoredIndex() {
        List<String> ordered = Arrays.asList("a.png", "b.png", "c.png");
        assertEquals(2, rules.resolveStartIndex(ordered, "a.png", 2));
        assertEquals(1, rules.resolveStartIndex(ordered, "c.png", 1));
        assertEquals(2, rules.resolveStartIndex(ordered, "missing.png", 2));
    }

    @Test
    public void resolveStartIndexClampsOversizedRestoredIndexAndHandlesNullList() {
        List<String> ordered = Arrays.asList("a.png", "b.png", "c.png");
        assertEquals(2, rules.resolveStartIndex(ordered, "a.png", 99));
        assertEquals(-1, rules.resolveStartIndex(null, "a.png", 0));
        assertEquals(-1, rules.resolveStartIndex(Collections.emptyList(), "a.png", 0));
    }
}
