package io.github.abdurazaaqmohammed.re.api;

import java.io.File;
import java.io.IOException;
import java.util.List;

import io.github.abdurazaaqmohammed.re.api.ElfStructureData;

/**
 * ELF structure inspection API for the SO editor screens. Each call reads the
 * given file. Implementations cache parsed results per file internally, so
 * callers do not manage the cache.
 */
public interface ElfStructureService {

    /** Reads the ELF header summary of {@code file}. */
    ElfStructureData.HeaderInfo readHeader(File file) throws IOException;

    /** Reads the entry list of one structure category of {@code file}. */
    List<ElfStructureData.Entry> loadCategory(File file, int category) throws IOException;

    /** Reads the note section entries of {@code file}. */
    List<ElfStructureData.NoteEntry> notes(File file) throws IOException;

    /** Reads the unwind information of {@code file}. */
    ElfStructureData.UnwindInfo unwind(File file) throws IOException;

    /** Reads the security audit summary of {@code file}. */
    ElfStructureData.SecurityAudit securityAudit(File file) throws IOException;

    /** Reads the Flutter snapshot summary of {@code file}. */
    ElfStructureData.SnapshotInfo flutterSnapshot(File file) throws IOException;

    /** Reads the dynamic table tags of {@code file}. */
    List<ElfStructureData.DynamicTag> dynamicTags(File file) throws IOException;
}
