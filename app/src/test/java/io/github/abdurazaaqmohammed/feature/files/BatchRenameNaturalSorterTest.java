package io.github.abdurazaaqmohammed.feature.files;

import org.junit.Test;

import java.io.File;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;

public class BatchRenameNaturalSorterTest {

    @Test
    public void sortsFilesNaturallyByEmbeddedNumbers() {
        List<File> input = Arrays.asList(
                new File("img10.png"),
                new File("img2.png"),
                new File("img1.png"),
                new File("img20.png"));
        List<File> sorted = BatchRenameNaturalSorter.sortNaturally(input);
        assertEquals("img1.png", sorted.get(0).getName());
        assertEquals("img2.png", sorted.get(1).getName());
        assertEquals("img10.png", sorted.get(2).getName());
        assertEquals("img20.png", sorted.get(3).getName());
    }
}
