package io.github.abdurazaaqmohammed.re.impl.apktools.misc;

import io.github.abdurazaaqmohammed.domain.apk.tools.ApkResGuardTools;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkResMappingSummary;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkResObfuscateResult;
import com.reandroid.apk.ApkModule;
import io.github.abdurazaaqmohammed.re.apk.ResGuardObfuscator;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** Bridge to resource name obfuscation with staged output and mapping commits. */
public final class ApkResGuardToolsBridge implements ApkResGuardTools {

    private static final Pattern META_SIG = Pattern.compile("(?i)^META-INF/(MANIFEST[.]MF|.*[.](SF|RSA|DSA|EC))$");

    public ApkResGuardToolsBridge() {
    }

    public ApkResGuardToolsBridge(android.content.Context context) {
    }

    @Override
    public String validateResRootPrefix(String prefix) {
        return ResGuardObfuscator.validateResRootPrefix(prefix);
    }

    @Override
    public String validateCustomEntryPrefix(String prefix) {
        return ResGuardObfuscator.validateCustomEntryPrefix(prefix);
    }

    @Override
    public String encodeShortName(int index) {
        return ResGuardObfuscator.encodeShortName(index);
    }

    @Override
    public ApkResMappingSummary parseMapping(String mappingText) {
        ResGuardObfuscator.ParsedMapping pm = ResGuardObfuscator.parseMapping(mappingText);
        Set<String> pkgs = pm.provenancePackageNames;
        return new ApkResMappingSummary(pm.entriesById.size(), pm.pathReverseMap.size(), pm.format,
                pkgs != null ? new ArrayList<>(pkgs) : List.<String>of());
    }

    @Override
    public ApkResObfuscateResult obfuscateResources(File input, File output, String resRootPrefix,
                                                    String customEntryPrefix, List<String> keepEntryNames,
                                                    boolean cleanMeta, boolean force) throws IOException {
        return obfuscateResources(input, output, resRootPrefix, customEntryPrefix, keepEntryNames,
                cleanMeta, force, null);
    }

    @Override
    public ApkResObfuscateResult obfuscateResources(File input, File output, String resRootPrefix,
                                                    String customEntryPrefix, List<String> keepEntryNames,
                                                    boolean cleanMeta, boolean force,
                                                    io.github.abdurazaaqmohammed.domain.apk.extract.OperationProgress progress) throws IOException {
        if (input == null || output == null) throw new IOException("Input and output APK are required");
        File mapping = mappingFileFor(output);
        Path inputPath = input.getCanonicalFile().toPath();
        Path outputPath = output.getCanonicalFile().toPath();
        Path mappingPath = mapping.getCanonicalFile().toPath();
        if (inputPath.equals(outputPath)) throw new IOException("Output must differ from the input APK");
        if (mappingPath.equals(inputPath) || mappingPath.equals(outputPath)) {
            throw new IOException("Mapping path must differ from the input and output APK");
        }
        checkTarget(outputPath, force, "Output");
        checkTarget(mappingPath, force, "Mapping");

        ResGuardObfuscator.Options opts = new ResGuardObfuscator.Options();
        if (resRootPrefix != null && !resRootPrefix.trim().isEmpty()) {
            opts.resRootPrefix = ResGuardObfuscator.validateResRootPrefix(resRootPrefix);
        }
        if (customEntryPrefix != null && !customEntryPrefix.isEmpty()) {
            opts.customEntryPrefix = ResGuardObfuscator.validateCustomEntryPrefix(customEntryPrefix);
        }
        if (keepEntryNames != null) {
            opts.keepEntryNames = new LinkedHashSet<>(keepEntryNames);
        }

        Path apkTemp = null;
        Path mapTemp = null;
        try (ApkModule module = ApkModule.loadApkFile(input)) {
            module.setLoadDefaultFramework(false);
            if (!module.hasTableBlock()) throw new IOException("APK has no resources.arsc: " + input.getName());
            logMsg(progress, "Obfuscating resource names ...");
            ResGuardObfuscator.ObfuscationReport report = ResGuardObfuscator.obfuscate(module, opts);
            mapTemp = Files.createTempFile(parentPath(mappingPath), "resguard-map-", ".tmp");
            writeMappingFsync(mapTemp, report.mappingText);
            apkTemp = Files.createTempFile(parentPath(outputPath), "resguard-apk-", ".tmp");
            writeModuleApk(module, apkTemp.toFile(), cleanMeta, progress);
            commitPairStaged(apkTemp, outputPath, mapTemp, mappingPath, force);
            mapTemp = null;
            apkTemp = null;
            logMsg(progress, "Saved to: " + output);
            logMsg(progress, "Mapping saved to: " + mapping);
            return new ApkResObfuscateResult(report.renamedEntries, report.renamedPaths,
                    outputPath.toFile(), mappingPath.toFile());
        } finally {
            deleteQuietly(apkTemp);
            deleteQuietly(mapTemp);
        }
    }

    @Override
    public int restoreResources(File input, File output, File mappingFile,
                                boolean cleanMeta, boolean force) throws IOException {
        return restoreResources(input, output, mappingFile, cleanMeta, force, null);
    }

    @Override
    public int restoreResources(File input, File output, File mappingFile,
                                boolean cleanMeta, boolean force,
                                io.github.abdurazaaqmohammed.domain.apk.extract.OperationProgress progress) throws IOException {
        if (input == null || output == null || mappingFile == null) {
            throw new IOException("Input, output, and mapping files are required");
        }
        if (!mappingFile.isFile()) throw new IOException("Mapping file not found: " + mappingFile);
        Path inputPath = input.getCanonicalFile().toPath();
        Path outputPath = output.getCanonicalFile().toPath();
        if (inputPath.equals(outputPath)) throw new IOException("Output must differ from the input APK");
        checkTarget(outputPath, force, "Output");
        String mappingText = new String(Files.readAllBytes(mappingFile.toPath()), StandardCharsets.UTF_8);

        Path apkTemp = null;
        try (ApkModule module = ApkModule.loadApkFile(input)) {
            module.setLoadDefaultFramework(false);
            if (!module.hasTableBlock()) throw new IOException("APK has no resources.arsc: " + input.getName());
            logMsg(progress, "Restoring resource names from " + mappingFile.getName() + " ...");
            int restored = ResGuardObfuscator.deobfuscate(module, mappingText);
            apkTemp = Files.createTempFile(parentPath(outputPath), "resguard-restore-", ".tmp");
            writeModuleApk(module, apkTemp.toFile(), cleanMeta, progress);
            commitSingleStaged(apkTemp, outputPath, force);
            apkTemp = null;
            logMsg(progress, "Saved to: " + output);
            return restored;
        } finally {
            deleteQuietly(apkTemp);
        }
    }

    private static void writeModuleApk(ApkModule module, File target, boolean cleanMeta,
                                       io.github.abdurazaaqmohammed.domain.apk.extract.OperationProgress progress) throws IOException {
        if (cleanMeta) {
            module.getZipEntryMap().removeIf(META_SIG);
            module.getZipEntryMap().remove("stamp-cert-sha256");
            module.setApkSignatureBlock(null);
        }
        String refreshMessage = module.refreshTable();
        if (refreshMessage != null) logMsg(progress, refreshMessage);
        logMsg(progress, "Writing APK ...");
        module.writeApk(target);
    }

    private static void logMsg(io.github.abdurazaaqmohammed.domain.apk.extract.OperationProgress progress,
                               String message) {
        if (progress != null && message != null) progress.onMessage(message);
    }

    private static void checkTarget(Path target, boolean force, String label) throws IOException {
        if (Files.exists(target)) {
            if (!Files.isRegularFile(target)) throw new IOException(label + " path is not a file");
            if (!force) throw new IOException(label + " already exists");
        }
        Path parent = target.getParent();
        if (parent != null && !Files.isDirectory(parent) && !parent.toFile().mkdirs()) {
            throw new IOException("Failed to create output directory: " + parent);
        }
    }

    private static void moveStaged(Path source, Path target, boolean force) throws IOException {
        try {
            if (force) {
                Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } else {
                Files.move(source, target, StandardCopyOption.ATOMIC_MOVE);
            }
        } catch (AtomicMoveNotSupportedException e) {
            if (force) {
                Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
            } else {
                Files.move(source, target);
            }
        }
    }

    private static Path parentPath(Path path) {
        Path parent = path.getParent();
        return parent != null ? parent : new File(".").toPath().toAbsolutePath();
    }

    private static File mappingFileFor(File output) {
        File parent = output.getParentFile();
        return parent != null ? new File(parent, output.getName() + ".mapping.txt")
                : new File(output.getAbsolutePath() + ".mapping.txt");
    }

    /** Staged mapping write flushed to disk before commit, matching baseline writeResGuardMappingTemp. */
    private static void writeMappingFsync(Path temp, String mappingText) throws IOException {
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(temp.toFile())) {
            out.write(mappingText.getBytes(StandardCharsets.UTF_8));
            out.getFD().sync();
        } catch (IOException | RuntimeException e) {
            deleteQuietly(temp);
            throw e;
        }
    }

    /** Two-artifact commit with sibling backups and rollback on failure (baseline commitResGuardPair semantics). */
    private static void commitPairStaged(Path apkTemp, Path outputPath, Path mappingTemp,
                                         Path mappingPath, boolean force) throws IOException {
        Path apkBackup = null;
        Path mappingBackup = null;
        boolean apkCommitted = false;
        boolean mappingCommitted = false;
        try {
            if (Files.exists(outputPath)) {
                if (!force) throw new IOException("Output already exists: " + outputPath.getFileName());
                apkBackup = backupSiblingStaged(outputPath);
                moveStagedNoReplace(outputPath, apkBackup);
            }
            if (Files.exists(mappingPath)) {
                if (!force) throw new IOException("Mapping already exists: " + mappingPath.getFileName());
                mappingBackup = backupSiblingStaged(mappingPath);
                moveStagedNoReplace(mappingPath, mappingBackup);
            }
            moveStagedNoReplace(mappingTemp, mappingPath);
            mappingCommitted = true;
            moveStagedNoReplace(apkTemp, outputPath);
            apkCommitted = true;
            deleteQuietly(apkBackup);
            deleteQuietly(mappingBackup);
        } catch (IOException | RuntimeException e) {
            rollbackStaged(e, outputPath, apkCommitted, apkBackup);
            rollbackStaged(e, mappingPath, mappingCommitted, mappingBackup);
            throw e;
        } finally {
            if (!apkCommitted) deleteQuietly(apkTemp);
            if (!mappingCommitted) deleteQuietly(mappingTemp);
        }
    }

    /** Single-artifact commit counterpart with sibling backup and rollback on failure. */
    private static void commitSingleStaged(Path temp, Path outputPath, boolean force) throws IOException {
        Path backup = null;
        boolean committed = false;
        try {
            if (Files.exists(outputPath)) {
                if (!force) throw new IOException("Output already exists: " + outputPath.getFileName());
                backup = backupSiblingStaged(outputPath);
                moveStagedNoReplace(outputPath, backup);
            }
            moveStagedNoReplace(temp, outputPath);
            committed = true;
            deleteQuietly(backup);
        } catch (IOException | RuntimeException e) {
            rollbackStaged(e, outputPath, committed, backup);
            throw e;
        } finally {
            if (!committed) deleteQuietly(temp);
        }
    }

    private static void rollbackStaged(Exception failure, Path finalPath, boolean committed, Path backup) {
        if (committed) {
            try {
                Files.deleteIfExists(finalPath);
            } catch (IOException rollbackError) {
                failure.addSuppressed(rollbackError);
            }
        }
        if (backup != null && Files.exists(backup)) {
            try {
                moveStagedNoReplace(backup, finalPath);
            } catch (IOException | RuntimeException rollbackError) {
                failure.addSuppressed(rollbackError);
            }
        }
    }

    private static Path backupSiblingStaged(Path target) {
        Path parent = target.getParent();
        if (parent == null) parent = java.nio.file.Paths.get(".");
        Path fileName = target.getFileName();
        String base = fileName != null ? fileName.toString() : "resguard";
        Path candidate;
        do {
            candidate = parent.resolve(base + ".bak-" + java.util.UUID.randomUUID());
        } while (Files.exists(candidate));
        return candidate;
    }

    private static void moveStagedNoReplace(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(source, target);
        }
    }

    private static void deleteQuietly(Path path) {
        if (path == null) return;
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
        }
    }
}
