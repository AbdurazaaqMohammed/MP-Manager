package io.github.abdurazaaqmohammed.re.elf;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import io.github.abdu.re.elf.FileFacts;

/** File hashes and entropy reported in the inspector overview. */
public class FileFactsTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void computesKnownDigests() throws Exception {
        File file = folder.newFile("abc.bin");
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write('a');
            out.write('b');
            out.write('c');
        }
        FileFacts facts = FileFacts.compute(file);
        assertEquals(3, facts.size);
        assertEquals("900150983cd24fb0d6963f7d28e17f72", facts.md5);
        assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d", facts.sha1);
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                facts.sha256);
        assertTrue(facts.entropy > 1.0 && facts.entropy < 2.0);
        assertTrue(facts.entropyText().contains("bits/byte"));
    }

    @Test
    public void emptyFileHasZeroEntropy() throws Exception {
        File file = folder.newFile("empty.bin");
        FileFacts facts = FileFacts.compute(file);
        assertEquals(0, facts.size);
        assertEquals(0.0, facts.entropy, 0.0);
    }
}
