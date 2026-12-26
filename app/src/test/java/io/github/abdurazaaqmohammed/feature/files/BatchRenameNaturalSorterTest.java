package io.github.abdurazaaqmohammed.feature.files;

import org.junit.Test;

import java.io.File;
import java.util.Arrays;
import java.util.List;

import io.github.abdurazaaqmohammed.util.io.BatchRenameNaturalSorter;

import static org.junit.Assert.assertEquals;

public class BatchRenameNaturalSorterTest {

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

}
