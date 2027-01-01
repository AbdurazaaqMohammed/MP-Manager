package io.github.abdurazaaqmohammed.re.apk.deepopt;

import io.github.abdurazaaqmohammed.re.apk.deepopt.ApkValidator;
import io.github.abdurazaaqmohammed.re.apk.deepopt.DeepOptOptions;
import io.github.abdurazaaqmohammed.re.apk.deepopt.DexIndex;
import io.github.abdurazaaqmohammed.re.apk.deepopt.DexRebuilder;
import io.github.abdurazaaqmohammed.re.apk.deepopt.EmptyMethodCascade;
import io.github.abdurazaaqmohammed.re.apk.deepopt.KeepRootScanner;
import io.github.abdurazaaqmohammed.re.apk.deepopt.OptimizerReport;
import io.github.abdurazaaqmohammed.re.apk.deepopt.ReachabilityAnalyzer;
import io.github.abdurazaaqmohammed.re.apk.deepopt.ResourceRootScanner;
import io.github.abdurazaaqmohammed.re.apk.deepopt.ResourceSweeper;
import io.github.abdurazaaqmohammed.re.apk.deepopt.ResourceTableIndex;

import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.reandroid.apk.ApkModule;
import com.reandroid.apk.APKLogger;
import com.reandroid.apk.ResFile;
import com.reandroid.app.AndroidManifest;
import com.reandroid.archive.InputSource;
import com.reandroid.arsc.chunk.xml.AndroidManifestBlock;
import com.reandroid.arsc.chunk.xml.ResXmlAttribute;
import com.reandroid.arsc.chunk.xml.ResXmlDocument;
import com.reandroid.arsc.chunk.xml.ResXmlElement;
import com.reandroid.arsc.model.ResourceEntry;
import com.reandroid.arsc.value.Entry;
import com.reandroid.arsc.value.ValueType;

import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;

/**
 * Orchestrator for the deep APK optimization pipeline:
 * <ol>
 *   <li>signature strip + junk-file deletion (guarded against res/assets/lib/services)</li>
 *   <li>manifest scan (components, resource roots, xml class/method roots, meta-data class roots)</li>
 *   <li>dex indexing (single-pass member maps, string pool, reflection + dynamic-resource detection)</li>
 *   <li>extended keep roots (META-INF/services, JNI strings in .so, packer/plugin detection)</li>
 *   <li>res-XML scan (custom-view tags, refs; unparseable compiled XML forces conservative keeps)</li>
 *   <li>reachability fixpoint + safe empty-method cascade + dangling-ref verification</li>
 *   <li>resource roots from kept code; name-match keep when resources are looked up by name</li>
 *   <li>Phase-A resource sweep (setNull + delete unused res files, IDs stay stable)</li>
 *   <li>optional Phase-B resource name shortening (only when provably safe)</li>
 *   <li>dex rebuild via DexPool + swap into the module</li>
 *   <li>post-build validation, falling back to a repack-only output instead of losing the run</li>
 * </ol>
 */
public class DeepOptimizer {

    private static final Set<String> COMPONENT_TAGS = new HashSet<>(Arrays.asList(
            "application", "activity", "activity-alias", "service", "receiver",
            "provider", "instrumentation"));
    private static final Pattern FQCN = Pattern.compile(
            "^[a-zA-Z_$][a-zA-Z0-9_$]*(?:\\.[a-zA-Z_$][a-zA-Z0-9_$]*)+$");
    /** Binary XML chunk header: bytes 03 00 08 00 = RES_XML_TYPE (0x0003), header size 8. */
    private static final int RES_XML_MAGIC = 0x00080003;
    private static final Set<String> XML_FRAGMENT_HOSTS = new HashSet<>(Arrays.asList(
            "fragment", "view", "androidx.fragment.app.FragmentContainerView",
            "android.support.v4.app.FragmentContainerView"));
    private static final String[] NON_XML_RES_EXTENSIONS = {
            ".png", ".9.png", ".webp", ".jpg", ".jpeg", ".gif", ".bmp",
            ".ogg", ".mp3", ".wav", ".mp4", ".webm", ".ttf", ".otf",
            ".ttc", ".woff", ".woff2", ".so", ".dex", ".arsc"
    };

    private final APKLogger logger;
    private final OptimizerReport report;
    private final DeepOptOptions options;

    private boolean hardConservative;
    private String manifestPackage;

    private final Set<String> keptClasses = new HashSet<>();
    private final Set<String> keptMethodKeys = new HashSet<>();
    private final Set<String> keptFieldKeys = new HashSet<>();
    private final Set<String> modifiedClasses = new HashSet<>();

    public static File optimize(File inputApk, File outFile, Set<String> filesToDelete,
                                DeepOptOptions options, APKLogger logger) throws Exception {
        optimizeWithReport(inputApk, outFile, filesToDelete, options, logger);
        return outFile;
    }

    public static OptimizerReport optimizeWithReport(File inputApk, File outFile, Set<String> filesToDelete,
                                                     DeepOptOptions options, APKLogger logger) throws Exception {
        return optimizeWithReport(inputApk, outFile, filesToDelete, options, logger, null);
    }

    public static OptimizerReport optimizeWithReport(File inputApk, File outFile, Set<String> filesToDelete,
                                                     DeepOptOptions options, APKLogger logger,
                                                     TransferControl control) throws Exception {
        DeepOptimizer optimizer = new DeepOptimizer(logger, options == null ? DeepOptOptions.defaults() : options);
        optimizer.run(inputApk, outFile, filesToDelete, control);
        return optimizer.report;
    }

    private DeepOptimizer(APKLogger logger, DeepOptOptions options) {
        this.logger = logger;
        this.options = options;
        this.report = new OptimizerReport(logger);
    }

    private void log(String message) {
        report.log(message);
    }

    private void run(File inputApk, File outFile, Set<String> filesToDelete, TransferControl control) throws Exception {
        ApkModule module = null;
        DexIndex index = null;
        Map<String, DexBackedDexFile> dexFiles = null;
        KeepRootScanner.Result keepRoots = null;
        ReachabilityAnalyzer reachability = null;
        Set<Integer> resourceRoots = new HashSet<>();
        Set<String> nameRefKeys = new LinkedHashSet<>();
        Set<String> xmlMethodRoots = new HashSet<>();
        Set<String> xmlClassRoots = new HashSet<>();
        Set<String> componentClasses = new HashSet<>();
        Set<Integer> originalResourceIds = null;
        Set<String> originalResFilePaths = null;
        ResourceTableIndex tableIndex = null;
        Set<String> keepNames = null;
        try {
            if (control != null) control.checkpoint();
            module = ApkModule.loadApkFile(inputApk);
            // The optimize pipeline never resolves attribute names against an android framework
            // table; skipping it removes the /sdcard framework dependency (and its crash path).
            module.setLoadDefaultFramework(false);
            try {
                manifestPackage = module.getPackageName();
            } catch (Exception ignored) {
            }
            stripSignatures(module);
            deleteFiles(module, filesToDelete);

            boolean dexPruneEnabled = options.removeClasses || options.removeMethods || options.removeFields;
            boolean dexItemsRemoved = false;

            if (!dexPruneEnabled) {
                if (options.removeResources) {
                    scanManifest(module, componentClasses, resourceRoots, nameRefKeys, xmlMethodRoots, xmlClassRoots);
                    hardConservative |= KeepRootScanner.scanForConservativeResources(module, report);
                    scanResXml(module, componentClasses, resourceRoots, nameRefKeys, xmlMethodRoots, xmlClassRoots, control);
                    if (control != null) control.checkpoint();

                    tableIndex = module.hasTableBlock()
                            ? ResourceTableIndex.build(module.getTableBlock(), manifestPackage) : null;
                    if (tableIndex != null) {
                        originalResourceIds = collectOriginalResourceIds(tableIndex);
                        originalResFilePaths = collectResFilePaths(module);

                        Set<String> allowedResNames = options.safeMode
                                ? tableIndex.allEntryNames() : Collections.emptySet();
                        Set<String> matchedResNames = new HashSet<>();
                        boolean dynamicLookup = false;
                        for (InputSource source : module.getInputSources()) {
                            if (control != null) control.checkpoint();
                            String name = source.getName();
                            if (name == null || !name.matches("classes\\d*\\.dex")) continue;
                            byte[] bytes = readAll(source.openStream());
                            DexBackedDexFile dex = new DexBackedDexFile(DexIndex.opcodesForDex(bytes), bytes);
                            dynamicLookup |= ResourceRootScanner.scanDexForResources(
                                    dex, resourceRoots, nameRefKeys, tableIndex, control);
                            if (options.safeMode) {
                                DexIndex.harvestMatchingStrings(dex, allowedResNames, matchedResNames);
                            }
                        }
                        if (dynamicLookup) {
                            if (options.safeMode) {
                                keepNames = matchedResNames;
                                report.dynamicNameKeep = true;
                                log("Resources resolved by name - keeping matching dex strings ("
                                        + keepNames.size() + " matches)");
                            } else {
                                log("Aggressive mode - ignoring dynamic resource lookups");
                            }
                        }
                        ResourceSweeper.sweep(module, tableIndex, resourceRoots, nameRefKeys, keepNames,
                                hardConservative, report);
                    }
                } else {
                    if (options.verifyOutput && module.hasTableBlock()) {
                        originalResFilePaths = collectResFilePaths(module);
                    }
                    report.allResourcesKept = true;
                    log("Resource removal disabled - keeping all resources");
                }

                if (!options.preserveDebug) {
                    if (control != null) control.checkpoint();
                    DexRebuilder.stripDebugStreaming(module, report, control);
                }
                report.logSummary();

                compressAll(module, control);
                writeApk(module, outFile, control);
                ApkZipAlignUtil.ensureInstallable(outFile);
                log("Deep optimization complete: " + outFile.getName());

                closeQuietly(module);
                module = null;
                keepNames = null;
                tableIndex = null;
                clearWorkingSets(resourceRoots, nameRefKeys, xmlMethodRoots, xmlClassRoots, componentClasses);
            } else {
                scanManifest(module, componentClasses, resourceRoots, nameRefKeys, xmlMethodRoots, xmlClassRoots);
                log("Manifest components: " + componentClasses.size());
                if (control != null) control.checkpoint();

                checkMemoryHeadroom("before DEX indexing");
                index = new DexIndex();
                dexFiles = new LinkedHashMap<>();
                for (InputSource source : module.getInputSources()) {
                    if (control != null) control.checkpoint();
                    String name = source.getName();
                    if (name == null || !name.matches("classes\\d*\\.dex")) continue;
                    byte[] bytes = readAll(source.openStream());
                    dexFiles.put(name, new DexBackedDexFile(DexIndex.opcodesForDex(bytes), bytes));
                }
                index.build(dexFiles);
                log("Classes loaded: " + index.classesTotal);
                if (index.reflectionMode) log("Reflection usage detected - applying conservative keeps");
                if (!index.dynamicResourceClasses.isEmpty())
                    log("Dynamic resource lookups in " + index.dynamicResourceClasses.size() + " classes");
                if (control != null) control.checkpoint();

                checkMemoryHeadroom("before native keep scan");
                keepRoots = KeepRootScanner.scan(module, index, report, control);
                xmlClassRoots.addAll(dottedOf(keepRoots.classRoots));

                scanResXml(module, componentClasses, resourceRoots, nameRefKeys, xmlMethodRoots, xmlClassRoots, control);
                if (control != null) control.checkpoint();

                checkMemoryHeadroom("before reachability analysis");
                reachability = new ReachabilityAnalyzer(index, keptClasses,
                        keptMethodKeys, keptFieldKeys, report);
                reachability.setControl(control);
                reachability.setForceReflectionMode(keepRoots.reflectionConservative);
                reachability.setNativeKeepClasses(keepRoots.nativeClasses);
                reachability.setNativeStrings(keepRoots.nativeStrings);
                reachability.setRoots(componentClasses, xmlClassRoots, xmlMethodRoots);
                String debugType = System.getProperty("deepopt.debugType");
                if (debugType != null) log("debug: xmlClassRoots=" + xmlClassRoots.size()
                        + " contains-debug-type=" + xmlClassRoots.contains(debugType.replace('/', '.')));
                reachability.run();
                if (debugType != null) {
                    String dbg = "L" + debugType.replace('.', '/') + ";";
                    log("debug: after reachability kept=" + keptClasses.contains(dbg));
                }
                // JNI bridge safety net: native libraries (Rust bridges especially - libsignal
                // encodes its JNI strings) can reference ANY class of the native class's package
                // root by name at runtime. Keep the package root tree of every kept class that
                // declares native methods, bounded so huge roots are skipped.
                Set<String> nativeRoots = packageRootsOfNativeClasses(index, keptClasses);
                Set<String> nativeMemberKeep = new HashSet<>(keepRoots.nativeClasses);
                if (!nativeRoots.isEmpty()) {
                    int expanded = 0;
                    for (String type : index.classByType.keySet()) {
                        String dotted = type.substring(1, type.length() - 1).replace('/', '.');
                        if (nativeRoots.contains(packageRoot(dotted))) {
                            xmlClassRoots.add(dotted);
                            nativeMemberKeep.add(type);
                            expanded++;
                        }
                    }
                    log("JNI package-root keeps: " + expanded + " classes under " + nativeRoots);
                    reachability.setNativeKeepClasses(nativeMemberKeep);
                    reachability.run();
                }
                if (!options.removeClasses) expandKeptClasses(index);
                log("Reachable: " + keptMethodKeys.size() + " methods, " + keptFieldKeys.size()
                        + " fields, " + keptClasses.size() + "/" + index.classesTotal + " classes");

                if (options.removeMethods && options.maxPasses > 0) {
                    EmptyMethodCascade cascade = new EmptyMethodCascade(index, reachability, keptClasses,
                            keptMethodKeys, keptFieldKeys, modifiedClasses, report,
                            options.preserveDebug, options.maxPasses, nativeMemberKeep,
                            index.reflectionMode || keepRoots.reflectionConservative);
                    cascade.setControl(control);
                    cascade.run();
                    reachability.run();
                    if (!options.removeClasses) expandKeptClasses(index);
                    log("After cascade: " + keptMethodKeys.size() + " methods, " + keptFieldKeys.size()
                            + " fields, " + keptClasses.size() + " classes");
                } else if (!options.removeMethods) {
                    log("Method removal disabled - keeping all methods");
                } else {
                    log("Empty-method cascade disabled (max passes = 0)");
                }
                if (debugType != null) {
                    String dbg = "L" + debugType.replace('.', '/') + ";";
                    log("debug: after cascade kept=" + keptClasses.contains(dbg));
                }
                if (control != null) control.checkpoint();

                hardConservative |= keepRoots.keepAllResources;
                reachability.release();
                reachability = null;
                keepRoots.classRoots.clear();
                keepRoots.nativeClasses.clear();
                keepRoots.nativeStrings.clear();
                keepRoots = null;
                nativeRoots.clear();
                nativeMemberKeep.clear();
                xmlMethodRoots.clear();
                xmlClassRoots.clear();
                componentClasses.clear();

                tableIndex = module.hasTableBlock()
                        ? ResourceTableIndex.build(module.getTableBlock(), manifestPackage) : null;
                if (tableIndex != null) {
                    originalResourceIds = collectOriginalResourceIds(tableIndex);
                }
                originalResFilePaths = collectResFilePaths(module);
                boolean dynamicLookup = tableIndex != null && ResourceRootScanner.scan(index, keptClasses,
                        keptMethodKeys, keptFieldKeys, options.removeMethods, options.removeFields,
                        resourceRoots, nameRefKeys, tableIndex);
                if (dynamicLookup) {
                    if (options.safeMode) {
                        if (options.removeResources) {
                            keepNames = index.harvestMatchingStrings(dexFiles, tableIndex.allEntryNames());
                        } else {
                            keepNames = Collections.emptySet();
                        }
                        report.dynamicNameKeep = true;
                        log("Resources resolved by name - keeping matching dex strings ("
                                + keepNames.size() + " matches)");
                    } else {
                        log("Aggressive mode - ignoring dynamic resource lookups");
                    }
                }

                if (tableIndex != null) {
                    if (options.removeResources) {
                        ResourceSweeper.sweep(module, tableIndex, resourceRoots, nameRefKeys, keepNames,
                                hardConservative, report);
                    } else {
                        report.allResourcesKept = true;
                        log("Resource removal disabled - keeping all resources");
                    }
                }
                keepNames = null;
                if (control != null) control.checkpoint();

                phaseB(module, dynamicLookup);

                checkMemoryHeadroom("before DEX rebuild");
                DexRebuilder.rebuild(module, index, keptClasses, keptMethodKeys, keptFieldKeys,
                        modifiedClasses, options.removeClasses, options.removeMethods,
                        options.removeFields, options.preserveDebug, report, control);
                report.classesTotal = index.classesTotal;
                report.logSummary();
                dexItemsRemoved = report.classesRemoved > 0
                        || report.methodsRemoved > 0
                        || report.fieldsRemoved > 0
                        || !modifiedClasses.isEmpty();

                compressAll(module, control);
                writeApk(module, outFile, control);
                ApkZipAlignUtil.ensureInstallable(outFile);
                log("Deep optimization complete: " + outFile.getName());

                closeQuietly(module);
                module = null;
                if (dexFiles != null) dexFiles.clear();
                dexFiles = null;
                clearWorkingSets(resourceRoots, nameRefKeys, xmlMethodRoots, xmlClassRoots, componentClasses);
                modifiedClasses.clear();
                keptClasses.clear();
                keptMethodKeys.clear();
                keptFieldKeys.clear();
                tableIndex = null;
                index.releaseForValidation();
                if (!dexItemsRemoved) {
                    index = null;
                }
            }

            if (options.verifyOutput) {
                if (control != null) control.checkpoint();
                if (dexItemsRemoved) checkMemoryHeadroom("before post-build validation");
                try {
                    ApkValidator.validate(outFile, index, keptClasses, keptMethodKeys, keptFieldKeys,
                            originalResourceIds, originalResFilePaths, dexItemsRemoved, control);
                    log("Post-build validation passed");
                } catch (TransferCancelledException cancelled) {
                    throw cancelled;
                } catch (Exception e) {
                    report.log("Validation failed: " + e);
                    //noinspection ResultOfMethodCallIgnored
                    outFile.delete();
                    writeFallbackRepack(inputApk, outFile, filesToDelete, control);
                    report.fellBackToRepack = true;
                    report.fallbackReason = Exceptions.briefMessage(e);
                    log("Validation failed; wrote safe repack-only fallback output: " + outFile.getName());
                }
            }
        } catch (LowMemoryException lowMem) {
            closeQuietly(module);
            module = null;
            if (reachability != null) {
                reachability.release();
                reachability = null;
            }
            if (keepRoots != null) {
                keepRoots.classRoots.clear();
                keepRoots.nativeClasses.clear();
                keepRoots.nativeStrings.clear();
                keepRoots = null;
            }
            if (dexFiles != null) {
                dexFiles.clear();
                dexFiles = null;
            }
            if (index != null) {
                index.releaseForValidation();
                index = null;
            }
            tableIndex = null;
            keepNames = null;
            clearWorkingSets(resourceRoots, nameRefKeys, xmlMethodRoots, xmlClassRoots, componentClasses);
            modifiedClasses.clear();
            keptClasses.clear();
            keptMethodKeys.clear();
            keptFieldKeys.clear();
            System.gc();
            if (outFile != null && outFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                outFile.delete();
            }
            writeFallbackRepack(inputApk, outFile, filesToDelete, control);
            report.fellBackToRepack = true;
            report.fallbackReason = lowMem.getMessage();
            log("Low memory guard triggered (" + lowMem.getMessage() + "); wrote safe repack-only fallback: " + outFile.getName());
        } catch (TransferCancelledException cancelled) {
            if (outFile != null && outFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                outFile.delete();
            }
            throw cancelled;
        } finally {
            closeQuietly(module);
        }
    }

    private static final class LowMemoryException extends Exception {
        LowMemoryException(String message) {
            super(message);
        }
    }

    private static void checkMemoryHeadroom(String phase) throws LowMemoryException {
        Runtime rt = Runtime.getRuntime();
        long max = rt.maxMemory();
        if (max <= 0 || max == Long.MAX_VALUE) return;
        long floor = Math.min(28L * 1024L * 1024L, max / 12L);
        long used = rt.totalMemory() - rt.freeMemory();
        if (max - used >= floor) return;
        System.gc();
        used = rt.totalMemory() - rt.freeMemory();
        long avail = max - used;
        if (avail < floor) {
            throw new LowMemoryException("Heap headroom low " + phase + " (" + (avail / (1024L * 1024L)) + " MB free)");
        }
    }

    private static Set<Integer> collectOriginalResourceIds(ResourceTableIndex tableIndex) {
        Set<Integer> ids = new HashSet<>();
        if (tableIndex == null) return ids;
        for (Map.Entry<Integer, ResourceEntry> entry : tableIndex.byId.entrySet()) {
            for (Entry config : entry.getValue()) {
                if (config != null && !config.isNull()) {
                    ids.add(entry.getKey());
                    break;
                }
            }
        }
        return ids;
    }

    private static void clearWorkingSets(Set<Integer> resourceRoots, Set<String> nameRefKeys,
                                         Set<String> xmlMethodRoots, Set<String> xmlClassRoots,
                                         Set<String> componentClasses) {
        resourceRoots.clear();
        nameRefKeys.clear();
        xmlMethodRoots.clear();
        xmlClassRoots.clear();
        componentClasses.clear();
    }

    private static void closeQuietly(ApkModule module) {
        if (module != null) {
            try {
                module.close();
            } catch (Exception ignored) {
            }
        }
    }

    private void phaseB(ApkModule module, boolean dynamicLookup) {
        // Intentional no-op: true resource-name shortening is not yet implemented safely.
    }

    /** Safety net: a valid, installable repack of the ORIGINAL apk instead of nothing. */
    private void writeFallbackRepack(File inputApk, File outFile, Set<String> filesToDelete,
                                     TransferControl control) throws Exception {
        report.log("Writing repack-only fallback output");
        try (ApkModule fresh = ApkModule.loadApkFile(inputApk)) {
            fresh.setLoadDefaultFramework(false);
            stripSignatures(fresh);
            deleteFiles(fresh, filesToDelete);
            compressAll(fresh, control);
            fresh.writeApk(outFile, (path, method, length) -> {
                if (control != null) control.checkpoint();
            });
        }
        ApkZipAlignUtil.ensureInstallable(outFile);
    }

    private void writeApk(ApkModule module, File outFile, TransferControl control) throws Exception {
        int[] counter = {0};
        module.writeApk(outFile, (path, method, length) -> {
            if (control != null && (counter[0] & 0xFF) == 0) control.checkpoint();
            if (++counter[0] % 2048 == 0) log("Writing: " + counter[0] + " entries");
        });
    }

    private void stripSignatures(ApkModule module) {
        List<String> toRemove = new ArrayList<>();
        for (InputSource source : module.getInputSources()) {
            String name = source.getName();
            if (name == null || !name.startsWith("META-INF/")) continue;
            String entry = name.substring("META-INF/".length());
            if (entry.endsWith(".SF") || entry.endsWith(".RSA") || entry.endsWith(".DSA")
                    || entry.endsWith(".EC") || entry.equalsIgnoreCase("MANIFEST.MF"))
                toRemove.add(name);
        }
        for (String name : toRemove) module.getZipEntryMap().remove(name);
    }

    private void deleteFiles(ApkModule module, Set<String> filesToDelete) {
        if (filesToDelete == null || filesToDelete.isEmpty()) return;
        List<Pattern> rules = RepackUtil.compileRules(filesToDelete);
        List<String> toRemove = new ArrayList<>();
        for (InputSource source : module.getInputSources()) {
            String name = source.getName();
            if (name == null) continue;
            if (RepackUtil.isExplicitAssetRule(name, filesToDelete)
                    || (!RepackUtil.isProtectedPath(name) && RepackUtil.matchesAnyRule(name, rules))) {
                toRemove.add(name);
            }
        }
        for (String name : toRemove) module.getZipEntryMap().remove(name);
    }

    private void expandKeptClasses(DexIndex index) {
        keptClasses.addAll(index.classByType.keySet());
    }

    /** Package roots (first three dot segments) of kept classes that declare native methods. */
    private static Set<String> packageRootsOfNativeClasses(DexIndex index, Set<String> keptClasses) {
        Set<String> roots = new HashSet<>();
        for (String type : keptClasses) {
            if (!index.nativeDeclaringClasses.contains(type)) continue;
            String dotted = type.substring(1, type.length() - 1).replace('/', '.');
            roots.add(packageRoot(dotted));
        }
        roots.remove(null);
        roots.remove("");
        // Guard: a root owning a huge slice of the app would defeat pruning entirely.
        Set<String> bounded = new HashSet<>();
        for (String root : roots) {
            int count = 0;
            for (String type : index.classByType.keySet()) {
                String dotted = type.substring(1, type.length() - 1).replace('/', '.');
                if (packageRoot(dotted).equals(root) && ++count > 2000) break;
            }
            if (count <= 2000) bounded.add(root);
        }
        return bounded;
    }

    /** First three segments of the class's package ("org.signal.libsignal.internal.Native" -> "org.signal.libsignal"). */
    private static String packageRoot(String dottedClass) {
        String pkg = dottedClass.contains(".") ? dottedClass.substring(0, dottedClass.lastIndexOf('.')) : dottedClass;
        String[] seg = pkg.split("\\.");
        int take = Math.min(3, seg.length);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < take; i++) {
            if (i > 0) sb.append('.');
            sb.append(seg[i]);
        }
        return sb.toString();
    }

    /**
     * Last step of the pipeline: force every compressible zip entry to DEFLATE at the maximum
     * level so the max-compression setting applies to as much as possible. Entries that the
     * installer requires to be STORED (manifest, resource table, raw resources) and native
     * libraries, which must stay STORED and page aligned when not extracted at install time,
     * keep their original method.
     */
    private void compressAll(ApkModule module, TransferControl control) {
        for (InputSource source : module.getInputSources()) {
            if (control != null) control.checkpoint();
            String name = source.getName();
            if (name != null && (ApkZipAlignUtil.mustStore(name)
                    || ApkZipAlignUtil.requiresMmapAlignment(name))) continue;
            try {
                source.setMethod(ZipEntry.DEFLATED);
            } catch (Exception e) {
                log("Compression skipped for " + name + ": " + e);
            }
        }
        module.setCompressionLevel(9);
    }

    private void scanManifest(ApkModule module, Set<String> componentClasses, Set<Integer> resourceRoots,
                              Set<String> nameRefKeys, Set<String> xmlMethodRoots, Set<String> xmlClassRoots) {
        if (!module.hasAndroidManifest()) return;
        AndroidManifestBlock manifest = module.getAndroidManifest();
        if (manifest.getManifestElement() != null) {
            walkXml(manifest.getManifestElement(), componentClasses, resourceRoots,
                    nameRefKeys, xmlMethodRoots, xmlClassRoots, true);
        }
        int icon = manifest.getIconResourceId();
        if (icon != 0) resourceRoots.add(icon);
        int roundIcon = manifest.getRoundIconResourceId();
        if (roundIcon != 0) resourceRoots.add(roundIcon);
        Integer label = manifest.getApplicationLabelReference();
        if (label != null) resourceRoots.add(label);
        ResXmlElement application = manifest.getApplicationElement();
        if (application != null) {
            ResXmlAttribute theme = application.searchAttributeByResourceId(AndroidManifest.ID_theme);
            if (theme != null && theme.getValueType() != null && theme.getValueType().isReference())
                resourceRoots.add(theme.getData());
        }
    }

    private void scanResXml(ApkModule module, Set<String> componentClasses, Set<Integer> resourceRoots,
                            Set<String> nameRefKeys, Set<String> xmlMethodRoots, Set<String> xmlClassRoots,
                            TransferControl control) {
        Set<String> resFilePaths = collectResFilePaths(module);
        for (InputSource source : module.getInputSources()) {
            if (control != null) control.checkpoint();
            String name = source.getName();
            if (name == null) continue;
            if (!name.startsWith("res/") && !name.startsWith("r/") && !resFilePaths.contains(name)) continue;
            if (isKnownBinaryResAsset(name)) continue;
            try {
                if (!hasBinaryXmlMagic(source)) continue;
                byte[] bytes = readAll(source.openStream());
                if (!isBinaryXml(bytes)) continue;
                ResXmlDocument doc = AndroidManifestBlock.load(new ByteArrayInputStream(bytes));
                for (Iterator<ResXmlElement> it = doc.getElements(); it.hasNext(); ) {
                    ResXmlElement element = it.next();
                    walkXml(element, componentClasses, resourceRoots, nameRefKeys,
                            xmlMethodRoots, xmlClassRoots, false);
                }
            } catch (TransferCancelledException cancelled) {
                throw cancelled;
            } catch (Exception e) {
                log("Unparseable compiled XML " + name + " - keeping all resources");
                hardConservative = true;
            }
        }
    }

    static Set<String> collectResFilePaths(ApkModule module) {
        Set<String> out = new HashSet<>();
        if (module == null || !module.hasTableBlock()) return out;
        try {
            for (ResFile rf : module.listResFiles()) {
                if (rf != null && rf.getFilePath() != null) out.add(rf.getFilePath());
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    static boolean isKnownBinaryResAsset(String name) {
        String lower = name.toLowerCase(Locale.US);
        for (String ext : NON_XML_RES_EXTENSIONS) {
            if (lower.endsWith(ext)) return true;
        }
        return false;
    }

    static boolean hasBinaryXmlMagic(InputSource source) {
        if (source == null) return false;
        try (InputStream is = source.openStream()) {
            byte[] header = new byte[4];
            int total = 0;
            while (total < 4) {
                int r = is.read(header, total, 4 - total);
                if (r < 0) break;
                total += r;
            }
            return total == 4 && isBinaryXml(header);
        } catch (Exception ignored) {
            return false;
        }
    }

    static boolean isBinaryXml(byte[] bytes) {
        if (bytes.length < 4) return false;
        int magic = (bytes[0] & 0xFF) | ((bytes[1] & 0xFF) << 8) | ((bytes[2] & 0xFF) << 16) | ((bytes[3] & 0xFF) << 24);
        return magic == RES_XML_MAGIC;
    }

    private void walkXml(ResXmlElement element, Set<String> componentClasses, Set<Integer> resourceRoots,
                         Set<String> nameRefKeys, Set<String> methodRoots, Set<String> classRoots,
                         boolean isManifest) {
        String elementName = element.getName();
        if (elementName != null && elementName.contains(".")) classRoots.add(resolveRelativeClass(elementName));
        for (int i = 0; i < element.getAttributeCount(); i++) {
            ResXmlAttribute attr = element.getAttributeAt(i);
            int nameId = attr.getNameId();
            if (nameId != 0 && (nameId >>> 24) != 0x01) {
                resourceRoots.add(nameId);
            }
            ValueType vt = attr.getValueType();
            String value = attr.getValueString();
            if (vt != null && vt.isReference()) {
                int data = attr.getData();
                if (data != 0 && (data >>> 24) != 0x01) {
                    resourceRoots.add(data);
                }
            } else if (value != null && value.startsWith("@")) {
                String key = ResourceSweeper.resourceRefKey(value);
                if (key != null) nameRefKeys.add(key);
            }

            String attrName = attr.getName();
            if (attrName == null) continue;
            String lower = attrName.toLowerCase(Locale.US);

            if (isManifest) {
                if (COMPONENT_TAGS.contains(elementName) && lower.equals("name")
                        && value != null && !value.isEmpty() && !value.startsWith("@")) {
                    componentClasses.add(toType(value));
                } else if ((lower.equals("targetactivity") && "activity-alias".equals(elementName))
                        || (lower.equals("appcomponentfactory") && "application".equals(elementName))
                        || (lower.equals("backupagent") && "application".equals(elementName))
                        || (lower.equals("classloader") && "application".equals(elementName))) {
                    if (value != null && !value.isEmpty() && !value.startsWith("@"))
                        componentClasses.add(toType(value));
                }
                // Reflection frameworks read class names from manifest metadata
                // (WorkManager startup, Firebase init, appComponentFactory-like setups).
                if (value != null && FQCN.matcher(value).matches() && !value.startsWith("@"))
                    classRoots.add(toType(value));
            } else {
                if (lower.endsWith("onclick") && value != null && !value.isEmpty())
                    methodRoots.add(value);
                if (value != null && !value.isEmpty() && !value.startsWith("@")
                        && (value.contains(".") || value.startsWith("."))
                        && (lower.equals("class")
                        || lower.equals("layout_behavior")
                        || lower.equals("layoutmanager")
                        || lower.equals("fragment")
                        || lower.equals("actionviewclass")
                        || lower.equals("actionproviderclass")
                        || (lower.endsWith("name") && XML_FRAGMENT_HOSTS.contains(elementName)))) {
                    classRoots.add(resolveRelativeClass(value));
                }
            }
        }
        for (Iterator<ResXmlElement> it = element.getElements(); it.hasNext(); ) {
            ResXmlElement child = it.next();
            walkXml(child, componentClasses, resourceRoots, nameRefKeys,
                    methodRoots, classRoots, isManifest);
        }
    }

    private String resolveRelativeClass(String name) {
        if (name != null && name.startsWith(".") && manifestPackage != null && !manifestPackage.isEmpty()) {
            return manifestPackage + name;
        }
        return name;
    }

    private Set<String> dottedOf(Set<String> types) {
        Set<String> out = new HashSet<>();
        for (String type : types) {
            if (type.startsWith("L") && type.endsWith(";"))
                out.add(type.substring(1, type.length() - 1).replace('/', '.'));
        }
        return out;
    }

    private String toType(String dotted) {
        if (dotted.startsWith("L") && dotted.endsWith(";")) return dotted;
        if (dotted.startsWith(".") && manifestPackage != null && !manifestPackage.isEmpty()) {
            dotted = manifestPackage + dotted;
        } else if (!dotted.contains(".") && manifestPackage != null && !manifestPackage.isEmpty()) {
            dotted = manifestPackage + "." + dotted;
        }
        return "L" + dotted.replace('.', '/') + ";";
    }

    private static byte[] readAll(InputStream is) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[65536];
        int len;
        while ((len = is.read(buf)) != -1) bos.write(buf, 0, len);
        is.close();
        return bos.toByteArray();
    }
}
