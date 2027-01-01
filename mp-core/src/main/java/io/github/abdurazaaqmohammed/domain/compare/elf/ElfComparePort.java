package io.github.abdurazaaqmohammed.domain.compare.elf;

import java.io.File;

/** ELF structural comparison port covering analysis snapshots, diffing, and reports. */
public interface ElfComparePort {

    /** Analyses one ELF file and captures its comparison snapshot (analysis resources released). */
    ElfSnapshot snapshotFromFile(String label, File file) throws Exception;

    ElfDiff compareSnapshots(ElfSnapshot a, ElfSnapshot b);

    ElfDiff compareFiles(String labelA, File fileA, String labelB, File fileB) throws Exception;

    String report(ElfDiff diff);
}
