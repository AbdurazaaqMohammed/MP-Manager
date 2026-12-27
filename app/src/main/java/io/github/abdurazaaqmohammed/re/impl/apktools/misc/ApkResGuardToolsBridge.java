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
            ResGuardObfuscator.ObfuscationReport report = ResGuardObfuscator.obfuscate(module, opts);
            mapTemp = Files.createTempFile(parentPath(mappingPath), "resguard-map-", ".tmp");
            Files.write(mapTemp, report.mappingText.getBytes(StandardCharsets.UTF_8));
            apkTemp = Files.createTempFile(parentPath(outputPath), "resguard-apk-", ".tmp");
            writeModuleApk(module, apkTemp.toFile(), cleanMeta);
            moveStaged(mapTemp, mappingPath, force);
            mapTemp = null;
            moveStaged(apkTemp, outputPath, force);
            apkTemp = null;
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
            int restored = ResGuardObfuscator.deobfuscate(module, mappingText);
            apkTemp = Files.createTempFile(parentPath(outputPath), "resguard-restore-", ".tmp");
            writeModuleApk(module, apkTemp.toFile(), cleanMeta);
            moveStaged(apkTemp, outputPath, force);
            apkTemp = null;
            return restored;
        } finally {
            deleteQuietly(apkTemp);
        }
    }

    private static void writeModuleApk(ApkModule module, File target, boolean cleanMeta) throws IOException {
        if (cleanMeta) {
            module.getZipEntryMap().removeIf(META_SIG);
            module.getZipEntryMap().remove("stamp-cert-sha256");
            module.setApkSignatureBlock(null);
        }
        module.refreshTable();
        module.writeApk(target);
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

    private static void deleteQuietly(Path path) {
        if (path == null) return;
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
        }
    }
}
