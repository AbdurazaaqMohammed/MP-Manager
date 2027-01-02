package io.github.abdurazaaqmohammed.ui.viewer;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import io.github.abdu.ui.viewer.SubtitleUtil;

public class SubtitleUtilFindSidecarsTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void findSidecarsFromElevatedListingPrefersExactThenTagged() throws Exception {
        File dir = tempFolder.newFolder("video");
        File exact = new File(dir, "movie.srt");
        File tagged = new File(dir, "movie.en.vtt");
        File other = new File(dir, "other.srt");
        File video = new File(dir, "movie.mp4");
        for (File f : new File[]{exact, tagged, other, video}) {
            assertTrue(f.createNewFile());
        }
        File[] listing = new File[]{video, other, tagged, exact};
        List<File> sidecars = SubtitleUtil.findSidecars("movie.mp4", listing);
        assertEquals(2, sidecars.size());
        assertEquals(exact, sidecars.get(0));
        assertEquals(tagged, sidecars.get(1));
    }

    @Test
    public void findSidecarsFromListingIgnoresMissingAndUnsupported() throws Exception {
        File dir = tempFolder.newFolder("video2");
        File unsupported = new File(dir, "movie.txt");
        assertTrue(unsupported.createNewFile());
        List<File> sidecars = SubtitleUtil.findSidecars("movie.mp4",
                new File[]{null, unsupported, dir});
        assertTrue(sidecars.isEmpty());
    }
}
