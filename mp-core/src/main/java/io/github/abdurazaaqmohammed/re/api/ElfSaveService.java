package io.github.abdurazaaqmohammed.re.api;

import java.io.File;
import java.io.IOException;
import java.util.List;

import io.github.abdurazaaqmohammed.re.api.ElfPatch;

/**
 * Patch-apply and safe-save API for ELF files. Implementations validate the
 * patches, back up the target, and replace the target atomically. The
 * original file stays unchanged until the new copy is complete and verified.
 */
public interface ElfSaveService {

    /** Builds a patched copy of {@code source} in {@code workDir} and returns it. */
    File buildPatchedCopy(File source, List<ElfPatch> patches, File workDir) throws IOException;

    /** Saves {@code patches} to {@code target} with a backup and an atomic swap. */
    Result saveWithBackup(File target, List<ElfPatch> patches, File backupDir) throws IOException;

    /** Returns the backup path for {@code target} inside {@code backupDir}. */
    File backupFileFor(File target, File backupDir);

    /** Outcome of one {@link #saveWithBackup} call. */
    final class Result {
        public File target;
        public File backup;
        public int appliedCount;
        public String sha256Before = "";
        public String sha256After = "";
    }
}
