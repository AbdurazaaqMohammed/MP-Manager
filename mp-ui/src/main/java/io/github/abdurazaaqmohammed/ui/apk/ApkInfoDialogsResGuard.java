package io.github.abdurazaaqmohammed.ui.apk;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

/**
 * Owns the staged write, commit, backup, and rollback steps for ResGuard output
 * files. Every member is static and works only on its parameters and temp siblings.
 */
final class ApkInfoDialogsResGuard {

    private ApkInfoDialogsResGuard() { }

    static File mappingFileFor(@NonNull File output) {
        File parent = output.getParentFile();
        return parent != null
                ? new File(parent, output.getName() + ".mapping.txt")
                : new File(output.getAbsolutePath() + ".mapping.txt");
    }

    private static Path newResGuardTempFile(@NonNull File target, @NonNull String kind) throws IOException {
        File parent = target.getCanonicalFile().getParentFile();
        if (parent == null) parent = new File(".");
        if (!parent.exists() && !parent.mkdirs()) {
            throw new IOException("Failed to create output directory: " + parent);
        }
        String prefix = target.getName() + "." + kind + ".";
        if (prefix.length() < 3) prefix = (prefix + "___").substring(0, 3);
        return Files.createTempFile(parent.toPath(), prefix, ".tmp");
    }

    /** Writes the mapping to a staged temp file (fsynced); the final mapping is untouched. */
    static Path writeResGuardMappingTemp(@NonNull File mappingFile,
                                         @NonNull String mappingText) throws IOException {
        Path temp = newResGuardTempFile(mappingFile, "mapping");
        try (FileOutputStream out = new FileOutputStream(temp.toFile())) {
            out.write(mappingText.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            out.getFD().sync();
        } catch (IOException | RuntimeException e) {
            deleteResGuardQuietly(temp);
            throw e;
        }
        return temp;
    }

    /**
     * Commits a staged APK temp and mapping temp pair to their final paths. Existing
     * finals are moved aside first and restored if either move fails; the mapping is
     * committed before the APK so the recovery artefact appears first. On failure the
     * staged temps are removed and the previous finals (if any) are preserved.
     */
    static void commitResGuardPair(@NonNull Path apkTemp, @NonNull File output,
                                   @NonNull Path mappingTemp, @NonNull File mappingFile,
                                   boolean force) throws IOException {
        Path outputPath = output.getCanonicalFile().toPath();
        Path mappingPath = mappingFile.getCanonicalFile().toPath();
        Path apkBackup = null;
        Path mappingBackup = null;
        boolean apkCommitted = false;
        boolean mappingCommitted = false;
        try {
            if (Files.exists(outputPath)) {
                if (!Files.isRegularFile(outputPath)) {
                    throw new IOException("Output path exists and is not a file: " + output.getName());
                }
                if (!force) throw new IOException("Output already exists: " + output.getName());
                apkBackup = backupResGuardSibling(outputPath);
                moveResGuardAtomically(outputPath, apkBackup);
            }
            if (Files.exists(mappingPath)) {
                if (!Files.isRegularFile(mappingPath)) {
                    throw new IOException("Mapping path exists and is not a file: " + mappingFile.getName());
                }
                if (!force) throw new IOException("Mapping already exists: " + mappingFile.getName());
                mappingBackup = backupResGuardSibling(mappingPath);
                moveResGuardAtomically(mappingPath, mappingBackup);
            }
            moveResGuardAtomically(mappingTemp, mappingPath);
            mappingCommitted = true;
            moveResGuardAtomically(apkTemp, outputPath);
            apkCommitted = true;
            deleteResGuardQuietly(apkBackup);
            deleteResGuardQuietly(mappingBackup);
        } catch (IOException | RuntimeException e) {
            rollbackResGuard(e, outputPath, apkCommitted, apkBackup);
            rollbackResGuard(e, mappingPath, mappingCommitted, mappingBackup);
            throw e;
        } finally {
            if (!apkCommitted) deleteResGuardQuietly(apkTemp);
            if (!mappingCommitted) deleteResGuardQuietly(mappingTemp);
        }
    }

    /** Single-file counterpart of {@link #commitResGuardPair} for the restore flow. */
    static void commitResGuardFile(@NonNull Path temp, @NonNull File output,
                                   boolean force) throws IOException {
        Path outputPath = output.getCanonicalFile().toPath();
        Path backup = null;
        boolean committed = false;
        try {
            if (Files.exists(outputPath)) {
                if (!Files.isRegularFile(outputPath)) {
                    throw new IOException("Output path exists and is not a file: " + output.getName());
                }
                if (!force) throw new IOException("Output already exists: " + output.getName());
                backup = backupResGuardSibling(outputPath);
                moveResGuardAtomically(outputPath, backup);
            }
            moveResGuardAtomically(temp, outputPath);
            committed = true;
            deleteResGuardQuietly(backup);
        } catch (IOException | RuntimeException e) {
            rollbackResGuard(e, outputPath, committed, backup);
            throw e;
        } finally {
            if (!committed) deleteResGuardQuietly(temp);
        }
    }

    private static void rollbackResGuard(@NonNull Exception failure, @NonNull Path finalPath,
                                         boolean committed, @Nullable Path backup) {
        if (committed) {
            try {
                Files.deleteIfExists(finalPath);
            } catch (IOException rollbackError) {
                failure.addSuppressed(rollbackError);
            }
        }
        if (backup != null && Files.exists(backup)) {
            try {
                moveResGuardAtomically(backup, finalPath);
            } catch (IOException | RuntimeException rollbackError) {
                // The backup sibling is deliberately left in place as a recovery
                // copy if it cannot be moved back.
                failure.addSuppressed(rollbackError);
            }
        }
    }

    @NonNull
    private static Path backupResGuardSibling(@NonNull Path target) {
        Path parent = target.getParent();
        if (parent == null) parent = Paths.get(".");
        Path fileName = target.getFileName();
        String base = fileName != null ? fileName.toString() : "resguard";
        Path candidate;
        do {
            candidate = parent.resolve(base + ".bak-" + UUID.randomUUID());
        } while (Files.exists(candidate));
        return candidate;
    }

    private static void moveResGuardAtomically(@NonNull Path source, @NonNull Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(source, target);
        }
    }

    private static void deleteResGuardQuietly(@Nullable Path path) {
        if (path == null) return;
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
        }
    }
}