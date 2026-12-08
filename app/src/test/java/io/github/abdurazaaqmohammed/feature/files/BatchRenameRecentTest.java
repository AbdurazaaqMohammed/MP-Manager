package io.github.abdurazaaqmohammed.feature.files;

import org.junit.Test;

import java.io.File;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;

public class BatchRenameRecentTest {

    @Test
    public void sortsFilesNaturallyByEmbeddedNumbers() {
        List<File> input = Arrays.asList(
                new File("img_10.png"),
                new File("img_2.png"),
                new File("img_1.png"),
                new File("img_20.png")
        );
        List<File> sorted = BatchRenameNaturalSorter.sortNaturally(input);
        assertEquals("img_1.png", sorted.get(0).getName());
        assertEquals("img_2.png", sorted.get(1).getName());
        assertEquals("img_10.png", sorted.get(2).getName());
        assertEquals("img_20.png", sorted.get(3).getName());
    }

    @Test
    public void classifiesRecentModificationTimestamps() {
        long now = 1_700_000_000_000L;
        assertEquals(RecentFileHighlighter.RecencyTier.JUST_NOW,
                RecentFileHighlighter.classify(now - 10 * 60_000L, now));
        assertEquals("NEW", RecentFileHighlighter.badgeFor(now - 10 * 60_000L, now));

        assertEquals(RecentFileHighlighter.RecencyTier.RECENT_24H,
                RecentFileHighlighter.classify(now - 5 * 3_600_000L, now));
        assertEquals("24h", RecentFileHighlighter.badgeFor(now - 5 * 3_600_000L, now));

        assertEquals(RecentFileHighlighter.RecencyTier.OLDER,
                RecentFileHighlighter.classify(now - 48 * 3_600_000L, now));
        assertEquals("", RecentFileHighlighter.badgeFor(now - 48 * 3_600_000L, now));
    }
}
