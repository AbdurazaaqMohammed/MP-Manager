package io.github.abdurazaaqmohammed.feature.apk.loginjection;

import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.dexlib2.iface.reference.Reference;
import com.reandroid.apk.APKLogger;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;

import org.apache.commons.io.FilenameUtils;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.feature.apk.FastDexPatch;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;

/**
 * Injects entry, exit and field-access logging calls into an APK's DEX files.
 *
 * <p>The pipeline matches the existing overlay injector: disassemble only affected
 * classes, edit Smali text, reassemble a mini DEX and merge it back. Text-level injection
 * lets the assembler recompute try/catch offsets, debug addresses and instruction widths,
 * which a hand-built binary rewrite would have to patch manually.</p>
 *
 * <p>Each selected method receives three instructions at entry:</p>
 * <pre>
 *   const-string/jumbo vX, "MP/ClassName"
 *   const-string/jumbo vY, "-&gt;method(int, java.lang.String)"
 *   invoke-static/range {vX .. vY}, Lmpmanager/inject/AutoLog;-&gt;d(...)V
 * </pre>
 *
 * <p>Field reads are logged after the {@code iget*}/{@code sget*} instruction, field
 * writes before the {@code iput*}/{@code sput*}. The value is copied into fresh high
 * locals first, so the original register is never clobbered.</p>
 *
 * <p>The helper class is assembled from Smali into the first patched DEX, so the output
 * APK has no runtime dependency on MP Manager; the helpers wrap
 * {@code android.util.Log.d}.</p>
 */
public final class LogInjector {

    public static final String HELPER_TYPE = "Lmpmanager/inject/AutoLog;";
    private static final String HELPER_MARKER = "mpmanager/inject/AutoLog;";
    private static final String HELPER_PATH = "mpmanager/inject/AutoLog.smali";

    private static final String HELPER_SMALI =
            ".class public final Lmpmanager/inject/AutoLog;\n"
            + ".super Ljava/lang/Object;\n"
            + "\n"
            + ".method private constructor <init>()V\n"
            + "    .locals 0\n"
            + "\n"
            + "    invoke-direct {p0}, Ljava/lang/Object;-><init>()V\n"
            + "\n"
            + "    return-void\n"
            + ".end method\n"
            + "\n"
            + ".method public static d(Ljava/lang/String;Ljava/lang/String;)V\n"
            + "    .locals 0\n"
            + "\n"
            + "    invoke-static {p0, p1}, Landroid/util/Log;->d(Ljava/lang/String;Ljava/lang/String;)I\n"
            + "\n"
            + "    return-void\n"
            + ".end method\n"
            + "\n"
            + ".method public static i(Ljava/lang/String;Ljava/lang/String;I)V\n"
            + "    .locals 2\n"
            + "\n"
            + "    new-instance v0, Ljava/lang/StringBuilder;\n"
            + "    invoke-direct {v0}, Ljava/lang/StringBuilder;-><init>()V\n"
            + "    invoke-virtual {v0, p1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n"
            + "    invoke-virtual {v0, p2}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;\n"
            + "    invoke-virtual {v0}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;\n"
            + "    move-result-object v1\n"
            + "    invoke-static {p0, v1}, Landroid/util/Log;->d(Ljava/lang/String;Ljava/lang/String;)I\n"
            + "\n"
            + "    return-void\n"
            + ".end method\n"
            + "\n"
            + ".method public static j(Ljava/lang/String;Ljava/lang/String;J)V\n"
            + "    .locals 2\n"
            + "\n"
            + "    new-instance v0, Ljava/lang/StringBuilder;\n"
            + "    invoke-direct {v0}, Ljava/lang/StringBuilder;-><init>()V\n"
            + "    invoke-virtual {v0, p1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n"
            + "    invoke-virtual {v0, p2, p3}, Ljava/lang/StringBuilder;->append(J)Ljava/lang/StringBuilder;\n"
            + "    invoke-virtual {v0}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;\n"
            + "    move-result-object v1\n"
            + "    invoke-static {p0, v1}, Landroid/util/Log;->d(Ljava/lang/String;Ljava/lang/String;)I\n"
            + "\n"
            + "    return-void\n"
            + ".end method\n"
            + "\n"
            + ".method public static f(Ljava/lang/String;Ljava/lang/String;F)V\n"
            + "    .locals 2\n"
            + "\n"
            + "    new-instance v0, Ljava/lang/StringBuilder;\n"
            + "    invoke-direct {v0}, Ljava/lang/StringBuilder;-><init>()V\n"
            + "    invoke-virtual {v0, p1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n"
            + "    invoke-virtual {v0, p2}, Ljava/lang/StringBuilder;->append(F)Ljava/lang/StringBuilder;\n"
            + "    invoke-virtual {v0}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;\n"
            + "    move-result-object v1\n"
            + "    invoke-static {p0, v1}, Landroid/util/Log;->d(Ljava/lang/String;Ljava/lang/String;)I\n"
            + "\n"
            + "    return-void\n"
            + ".end method\n"
            + "\n"
            + ".method public static x(Ljava/lang/String;Ljava/lang/String;D)V\n"
            + "    .locals 2\n"
            + "\n"
            + "    new-instance v0, Ljava/lang/StringBuilder;\n"
            + "    invoke-direct {v0}, Ljava/lang/StringBuilder;-><init>()V\n"
            + "    invoke-virtual {v0, p1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n"
            + "    invoke-virtual {v0, p2, p3}, Ljava/lang/StringBuilder;->append(D)Ljava/lang/StringBuilder;\n"
            + "    invoke-virtual {v0}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;\n"
            + "    move-result-object v1\n"
            + "    invoke-static {p0, v1}, Landroid/util/Log;->d(Ljava/lang/String;Ljava/lang/String;)I\n"
            + "\n"
            + "    return-void\n"
            + ".end method\n"
            + "\n"
            + ".method public static l(Ljava/lang/String;Ljava/lang/String;Ljava/lang/Object;)V\n"
            + "    .locals 2\n"
            + "\n"
            + "    new-instance v0, Ljava/lang/StringBuilder;\n"
            + "    invoke-direct {v0}, Ljava/lang/StringBuilder;-><init>()V\n"
            + "    invoke-virtual {v0, p1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n"
            + "    invoke-virtual {v0, p2}, Ljava/lang/StringBuilder;->append(Ljava/lang/Object;)Ljava/lang/StringBuilder;\n"
            + "    invoke-virtual {v0}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;\n"
            + "    move-result-object v1\n"
            + "    invoke-static {p0, v1}, Landroid/util/Log;->d(Ljava/lang/String;Ljava/lang/String;)I\n"
            + "\n"
            + "    return-void\n"
            + ".end method\n";

    /** Package prefixes skipped unless the caller turns library skipping off. */
    private static final String[] LIBRARY_PREFIXES = {
            "Landroid/", "Landroidx/", "Ljava/", "Ljavax/", "Ldalvik/",
            "Lkotlin/", "Lkotlinx/", "Lorg/jetbrains/", "Lorg/intellij/",
            "Lcom/google/android/material/", "Lcom/google/android/gms/",
            "Lcom/google/android/play/", "Lcom/google/gson/", "Lcom/google/common/",
            "Lokhttp3/", "Lokio/", "Lorg/apache/", "Lorg/bouncycastle/",
            "Lorg/json/", "Lsun/", "Lcom/android/tools/smali/",
            "Lcom/reandroid/", "Lio/github/abdurazaaqmohammed/"
    };

    private static final Pattern DEX_ENTRY = Pattern.compile("^classes\\d*\\.dex$");

    private LogInjector() {
    }

    public static final class Options {
        /** Inject into constructors. Constructors are logged after the super call. */
        public boolean includeConstructors = true;
        /** Inject into static initializers ({@code <clinit>}). Off: runs very early. */
        public boolean includeStaticInitializers = false;
        /** Skip platform and third-party library packages. On by default. */
        public boolean skipLibraries = true;
        /** Include compiler-generated synthetic and bridge methods. Off by default. */
        public boolean includeSynthetic = false;
        /** Log method entry, after the locals/param directives. On by default. */
        public boolean logEntry = true;
        /** Log every normal return as well, using fresh high registers. On by default. */
        public boolean logExit = true;
        /** Log field reads ({@code iget*}, {@code sget*}) after the access. Off by default. */
        public boolean logFieldReads = false;
        /** Log field writes ({@code iput*}, {@code sput*}) before the access. Off by default. */
        public boolean logFieldWrites = false;

        public Options copy() {
            Options o = new Options();
            o.includeConstructors = includeConstructors;
            o.includeStaticInitializers = includeStaticInitializers;
            o.skipLibraries = skipLibraries;
            o.includeSynthetic = includeSynthetic;
            o.logEntry = logEntry;
            o.logExit = logExit;
            o.logFieldReads = logFieldReads;
            o.logFieldWrites = logFieldWrites;
            return o;
        }
    }

    public static final class ScanResult {
        public int dexFiles;
        public int classes;
        public int methods;

        public boolean isEmpty() {
            return methods == 0;
        }
    }

    public static final class Result {
        public File apk;
        public int dexFilesPatched;
        public int classesPatched;
        public int methodsPatched;
        /** Number of {@code return} instructions that received an exit log. */
        public int returnSites;
        /** Number of field accesses that received a read/write log. */
        public int fieldSites;
    }

    /** Counts injectable classes/methods without writing anything. */
    public static ScanResult scan(File apk, Options options) throws IOException {
        ScanResult result = new ScanResult();
        List<String> entries = dexEntries(apk);
        result.dexFiles = entries.size();
        for (String entry : entries) {
            byte[] bytes = FastDexPatch.readDexBytes(apk, entry);
            DexBackedDexFile dex = new DexBackedDexFile(Opcodes.getDefault(), bytes);
            for (ClassDef classDef : dex.getClasses()) {
                if (!shouldConsiderClass(classDef, options)) continue;
                int count = countEligibleMethods(classDef, options);
                if (count > 0) {
                    result.classes++;
                    result.methods += count;
                }
            }
        }
        return result;
    }

    /**
     * Injects logging and writes a sibling {@code *_logged.apk}.
     *
     * @param workDir scratch directory; removed before returning.
     */
    public static Result inject(File inputApk, File workDir, Options options,
                                APKLogger logger) throws Exception {
        if (workDir.exists() && !deleteTree(workDir)) {
            throw new IOException("Cannot clean work directory: " + workDir);
        }
        if (!workDir.mkdirs() && !workDir.isDirectory()) {
            throw new IOException("Cannot create work directory: " + workDir);
        }
        Options opts = options == null ? new Options() : options.copy();
        Result result = new Result();
        try {
            List<String> entries = dexEntries(inputApk);
            if (entries.isEmpty()) throw new IOException("APK contains no classes*.dex entries");
            Map<String, File> replacements = new LinkedHashMap<>();
            boolean helperEmitted = false;
            int dexIndex = 0;
            for (String entry : entries) {
                dexIndex++;
                byte[] origBytes = FastDexPatch.readDexBytes(inputApk, entry);
                DexBackedDexFile dex = new DexBackedDexFile(Opcodes.getDefault(), origBytes);
                int api = FastDexPatch.detectDexApi(inputApk, entry);

                Set<String> descriptors = new LinkedHashSet<>();
                for (ClassDef classDef : dex.getClasses()) {
                    if (!shouldConsiderClass(classDef, opts)) continue;
                    if (countEligibleMethods(classDef, opts) > 0) {
                        descriptors.add(classDef.getType());
                    }
                }
                if (descriptors.isEmpty()) continue;
                log(logger, "dex " + dexIndex + "/" + entries.size()
                        + ": scanning " + descriptors.size() + " classes");

                File patchDir = new File(workDir, "patch_" + dexIndex);
                Map<String, File> smaliFiles = FastDexPatch.disassembleClasses(
                        null, dex, descriptors, patchDir,
                        FastDexPatch.defaultBaksmaliOptions(), logger);

                int dexMethods = 0;
                int dexClasses = 0;
                int dexReturns = 0;
                int dexFields = 0;
                for (Map.Entry<String, File> file : smaliFiles.entrySet()) {
                    try {
                        Patch patch = patchClass(file.getValue(), opts);
                        dexMethods += patch.methods;
                        dexReturns += patch.returns;
                        dexFields += patch.fields;
                        if (patch.changed()) dexClasses++;
                        else file.getValue().delete();
                    } catch (IOException e) {
                        throw new IOException("While patching " + file.getKey()
                                + ": " + e.getMessage(), e);
                    } catch (RuntimeException e) {
                        throw new IOException("While patching " + file.getKey()
                                + ": " + e, e);
                    }
                }
                if (dexMethods == 0 && dexReturns == 0 && dexFields == 0) continue;

                if (!helperEmitted) {
                    File helper = new File(patchDir, HELPER_PATH);
                    File parent = helper.getParentFile();
                    if (parent != null && !parent.mkdirs() && !parent.isDirectory()) {
                        throw new IOException("Cannot create helper directory: " + parent);
                    }
                    writeBytes(helper, HELPER_SMALI.getBytes(StandardCharsets.UTF_8));
                    helperEmitted = true;
                }

                File miniDex = FastDexPatch.assembleMiniDex(null, patchDir, api, logger);
                byte[] merged = FastDexPatch.mergeDex(dex, miniDex, api);
                File mergedFile = new File(workDir, "dex_" + dexIndex + ".merged");
                writeBytes(mergedFile, merged);
                replacements.put(entry, mergedFile);
                result.dexFilesPatched++;
                result.classesPatched += dexClasses;
                result.methodsPatched += dexMethods;
                result.returnSites += dexReturns;
                result.fieldSites += dexFields;
                log(logger, "dex " + dexIndex + ": injected " + dexMethods
                        + " methods in " + dexClasses + " classes"
                        + (dexReturns > 0 ? ", " + dexReturns + " return sites" : "")
                        + (dexFields > 0 ? ", " + dexFields + " field sites" : ""));
            }

            if (replacements.isEmpty()) {
                throw new IOException("No methods were eligible for log injection");
            }

            File base = new File(inputApk.getParentFile(),
                    FilenameUtils.getBaseName(inputApk.getName()) + "_logged.apk");
            File output = FileUtils.getUnusedFile(base);
            ApkZipAlignUtil.rebuildApk(inputApk, output, replacements, null, null, null);
            result.apk = output;
            log(logger, "wrote " + output.getName() + ": " + result.methodsPatched
                    + " methods in " + result.classesPatched + " classes");
            return result;
        } finally {
            deleteTree(workDir);
        }
    }

    private static List<String> dexEntries(File apk) throws IOException {
        List<String> entries = new ArrayList<>();
        try (ZipFile zip = new ZipFile(apk)) {
            for (FileHeader header : zip.getFileHeaders()) {
                if (header == null || header.isDirectory()) continue;
                String name = header.getFileName();
                if (name != null && DEX_ENTRY.matcher(name).matches()) {
                    entries.add(name);
                }
            }
        }
        Collections.sort(entries, Comparator.comparingInt(LogInjector::dexNumber));
        return entries;
    }

    private static int dexNumber(String name) {
        String digits = name.substring("classes".length(), name.length() - ".dex".length());
        if (digits.isEmpty()) return 1;
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException e) {
            return Integer.MAX_VALUE;
        }
    }

    private static boolean shouldConsiderClass(ClassDef classDef, Options options) {
        String type = classDef.getType();
        if (HELPER_TYPE.equals(type)) return false;
        if (!options.skipLibraries) return true;
        for (String prefix : LIBRARY_PREFIXES) {
            if (type.startsWith(prefix)) return false;
        }
        return true;
    }

    private static int countEligibleMethods(ClassDef classDef, Options options) {
        // Classes already referencing the helper were injected by an earlier
        // run; patchClass skips them wholesale (HELPER_MARKER), so scan and
        // patch selection must agree or the dialog summary overstates.
        if (classReferencesHelper(classDef)) return 0;
        int count = 0;
        for (Method method : classDef.getMethods()) {
            if (method.getImplementation() == null) continue;
            if (isEligible(method.getName(), method.getAccessFlags(), options)) count++;
        }
        return count;
    }

    private static boolean classReferencesHelper(ClassDef classDef) {
        for (Method method : classDef.getMethods()) {
            MethodImplementation implementation = method.getImplementation();
            if (implementation == null) continue;
            for (Instruction instruction : implementation.getInstructions()) {
                if (!(instruction instanceof ReferenceInstruction)) continue;
                Reference reference = ((ReferenceInstruction) instruction).getReference();
                if (reference instanceof MethodReference
                        && HELPER_TYPE.equals(((MethodReference) reference).getDefiningClass())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isEligible(String name, int flags, Options options) {
        boolean constructor = "<init>".equals(name);
        boolean clinit = "<clinit>".equals(name);
        if (constructor && !options.includeConstructors) return false;
        if (clinit && !options.includeStaticInitializers) return false;
        if (!constructor && !clinit && (name.startsWith("access$") || name.isEmpty())) return false;
        if ((flags & 0x1000) != 0 && !options.includeSynthetic) return false; // synthetic
        if ((flags & 0x0040) != 0 && !options.includeSynthetic) return false; // bridge
        return true;
    }

    /**
     * Rewrites one Smali file. Returns the number of methods, return sites and
     * field sites that received logging.
     */
    private static Patch patchClass(File file, Options options) throws IOException {
        String content = new String(readBytes(file), StandardCharsets.UTF_8);
        if (content.contains(HELPER_MARKER)) return new Patch(0, 0, 0);
        String[] lines = content.split("\n", -1);
        String className = classNameOf(file, content);
        String tag = logTag(className);

        List<String> out = new ArrayList<>(lines.length + 32);
        boolean inMethod = false;
        int injected = 0;
        int returnSites = 0;
        int fieldSites = 0;

        String methodHeader = null;
        String methodName = null;
        String methodDesc = null;
        int localsLine = -1;
        int localsCount = 0;
        boolean registersDirective = false;
        int insertAt = -1;
        boolean anchorSettled = false;
        int annotationDepth = 0;
        boolean inParamBlock = false;
        boolean superCallSeen = false;
        List<String> block = new ArrayList<>();
        List<Integer> returns = new ArrayList<>();
        List<FieldAccess> fieldAccesses = new ArrayList<>();
        Set<String> handlerLabels = new HashSet<>();
        String lastLabel = null;
        boolean instructionSinceLabel = false;
        boolean trackFields = options.logFieldReads || options.logFieldWrites;

        for (String line : lines) {
            String trimmed = line.trim();
            if (!inMethod) {
                if (trimmed.startsWith(".method ")) {
                    inMethod = true;
                    block.clear();
                    methodHeader = trimmed.substring(".method ".length()).trim();
                    localsLine = -1;
                    insertAt = -1;
                    methodName = null;
                    methodDesc = null;
                    registersDirective = false;
                    anchorSettled = false;
                    annotationDepth = 0;
                    inParamBlock = false;
                    superCallSeen = false;
                    returns.clear();
                    fieldAccesses.clear();
                    handlerLabels.clear();
                    lastLabel = null;
                    instructionSinceLabel = false;
                    MethodHeader parsed = parseMethodHeader(methodHeader);
                    if (parsed != null) {
                        methodName = parsed.name;
                        methodDesc = parsed.descriptor;
                    }
                }
                out.add(line);
                continue;
            }

            block.add(line);
            if (trimmed.startsWith(".end method")) {
                inMethod = false;
                boolean eligible = methodName != null
                        && localsLine >= 0 && insertAt >= 0 && !registersDirective
                        && !hasMarker(block)
                        && (!"<init>".equals(methodName) || superCallSeen)
                        && isEligible(methodName, flagsOf(methodHeader), options);
                if (eligible) {
                    boolean entry = options.logEntry;
                    boolean exit = options.logExit && !returns.isEmpty();
                    int effectiveFields = 0;
                    for (FieldAccess access : fieldAccesses) {
                        if (access.read ? options.logFieldReads : options.logFieldWrites) {
                            effectiveFields++;
                        }
                    }
                    int first = Math.max(0, localsCount);
                    if (first + 8 > 0xFFFF) {
                        // Refuse rather than emit a .locals count the format
                        // cannot address; the method is left untouched.
                        out.addAll(block);
                        block.clear();
                        methodHeader = null;
                        continue;
                    }
                    int entryExtra = entry ? 2 : 0;
                    int exitExtra = exit ? 2 : 0;
                    int fieldExtra = effectiveFields > 0 ? 4 : 0;
                    if (entry || exit || effectiveFields > 0) {
                        block.set(localsLine, "    .locals "
                                + (first + entryExtra + exitExtra + fieldExtra));
                    }
                    // Fresh high registers are unallocated at every program
                    // point, so writing them at a site never clobbers a live
                    // local. Field sites use four (tag, prefix, value pair).
                    int fieldBase = first + entryExtra + exitExtra;
                    List<Insertion> inserts = new ArrayList<>();
                    for (FieldAccess access : fieldAccesses) {
                        if (access.read ? !options.logFieldReads : !options.logFieldWrites) {
                            continue;
                        }
                        inserts.add(new Insertion(access.at, 2,
                                fieldInjectionLines(fieldBase, tag, access)));
                        fieldSites++;
                    }
                    if (exit) {
                        int exitRegister = first + entryExtra;
                        for (int i = returns.size() - 1; i >= 0; i--) {
                            int at = returns.get(i);
                            inserts.add(new Insertion(at, 1, injectionLines(exitRegister, tag,
                                    "->" + methodName + "(" + prettyParams(methodDesc) + ") exit")));
                            returnSites++;
                        }
                    }
                    if (entry) {
                        inserts.add(new Insertion(Math.min(insertAt + 1, block.size()), 3,
                                injectionLines(first, tag, methodName, methodDesc)));
                        injected++;
                    }
                    // Apply bottom-up so every recorded index stays valid.
                    // Equal indices apply exit, then field, then entry, which
                    // leaves entry first and exit closest to the return.
                    inserts.sort(Comparator.comparingInt((Insertion i) -> i.at).reversed()
                            .thenComparingInt(i -> i.order));
                    for (Insertion insert : inserts) {
                        block.addAll(Math.min(insert.at, block.size()), insert.lines);
                    }
                }
                out.addAll(block);
                block.clear();
                methodHeader = null;
                continue;
            }

            if (trimmed.startsWith(".locals ")) {
                localsLine = block.size() - 1;
                localsCount = parseInt(trimmed.substring(".locals ".length()).trim(), 0);
                insertAt = localsLine;
                anchorSettled = false;
            } else if (trimmed.startsWith(".registers ")) {
                localsLine = block.size() - 1;
                localsCount = parseInt(trimmed.substring(".registers ".length()).trim(), 0);
                registersDirective = true;
            } else if (!anchorSettled && trimmed.startsWith(".annotation")) {
                // Annotation blocks (method-level, or nested inside .param)
                // must be skipped whole: injecting inside one breaks assembly.
                // Baksmali emits e.g. `.param p1` + nested `.annotation …`
                // + `.end param` for annotated parameters.
                annotationDepth++;
            } else if (!anchorSettled && annotationDepth > 0) {
                if (trimmed.startsWith(".end annotation")) {
                    annotationDepth--;
                    if (annotationDepth == 0 && !inParamBlock) insertAt = block.size() - 1;
                }
                // Lines inside an annotation (values, nested blocks) never
                // move or settle the anchor.
            } else if (!anchorSettled && trimmed.startsWith(".param")) {
                // Provisional anchor after the .param line (single-line form);
                // advanced again at .end param when annotations nest inside.
                inParamBlock = true;
                insertAt = block.size() - 1;
            } else if (!anchorSettled && inParamBlock) {
                if (trimmed.startsWith(".end param")) {
                    inParamBlock = false;
                    insertAt = block.size() - 1;
                }
                // Other lines here are inside the .param block; the anchor
                // stays where the .param/.end param lines put it.
            } else if ("<init>".equals(methodName) && trimmed.startsWith("invoke-direct")
                    && trimmed.contains("-><init>(")) {
                // Constructors must log after the super/this call, wherever it
                // sits. Any invoke-direct <init> here is that call (nothing may
                // invoke on `this` before it), in range or register form.
                insertAt = block.size() - 1;
                anchorSettled = true;
                superCallSeen = true;
            } else if (!anchorSettled && trimmed.isEmpty()) {
                // Keep the entry anchor after locals/param directives, before labels.
                insertAt = block.size() - 1;
            } else if (!anchorSettled && (trimmed.startsWith(":") || isInstructionLine(trimmed))) {
                anchorSettled = true;
            }

            // Exit tracking runs for every code line, not just the anchor
            // window: labels name catch handlers, and a handler whose very
            // first instruction is a return must not receive a log line ahead
            // of it (that would displace move-exception from the handler).
            if (trimmed.startsWith(".catch")) {
                int colon = trimmed.lastIndexOf(':');
                if (colon >= 0) handlerLabels.add(trimmed.substring(colon + 1).trim());
            } else if (trimmed.startsWith(":")) {
                lastLabel = trimmed.substring(1).trim();
                instructionSinceLabel = false;
            } else if (isInstructionLine(trimmed)) {
                if (isReturn(trimmed) && !(lastLabel != null && !instructionSinceLabel
                        && handlerLabels.contains(lastLabel))) {
                    returns.add(block.size() - 1);
                }
                if (trackFields) {
                    FieldAccess access = parseFieldAccess(trimmed, block.size() - 1);
                    if (access != null) fieldAccesses.add(access);
                }
                instructionSinceLabel = true;
            }
        }

        if (injected == 0 && returnSites == 0 && fieldSites == 0) return new Patch(0, 0, 0);
        writeBytes(file, String.join("\n", out).getBytes(StandardCharsets.UTF_8));
        return new Patch(injected, returnSites, fieldSites);
    }

    /**
     * Parses a field access instruction and records where its log block goes.
     * Reads insert after the access (destination is live), writes insert before
     * it (value is live). Instructions inside array payloads never match.
     */
    private static FieldAccess parseFieldAccess(String trimmed, int index) {
        int comment = trimmed.indexOf('#');
        String code = comment >= 0 ? trimmed.substring(0, comment).trim() : trimmed;
        String[] parts = code.split("\\s+");
        if (parts.length < 2) return null;
        String op = parts[0];
        boolean read;
        if (op.startsWith("iget") || op.startsWith("sget")) {
            read = true;
        } else if (op.startsWith("iput") || op.startsWith("sput")) {
            read = false;
        } else {
            return null;
        }

        String register = null;
        String reference = null;
        for (int i = 1; i < parts.length; i++) {
            String token = parts[i];
            if (token.endsWith(",")) token = token.substring(0, token.length() - 1);
            if (token.isEmpty()) continue;
            if (token.startsWith("L") && token.contains("->")) {
                reference = token;
                break;
            }
            if (register == null && (token.startsWith("v") || token.startsWith("p"))) {
                register = token;
            }
        }
        if (register == null || reference == null) return null;

        int arrow = reference.indexOf("->");
        int colon = reference.lastIndexOf(':');
        int semi = reference.indexOf(';');
        if (arrow <= 1 || colon <= arrow + 2 || semi <= 0 || semi > colon) return null;
        String owner = reference.substring(1, semi).replace('/', '.');
        String name = reference.substring(arrow + 2, colon);
        String type = reference.substring(colon + 1).trim();
        if (name.isEmpty() || type.isEmpty()) return null;

        String message = "field " + owner + "." + name + ":" + prettyType(type) + " = ";
        return new FieldAccess(read, read ? index + 1 : index, register, message, type);
    }

    private static List<String> fieldInjectionLines(int base, String tag, FieldAccess access) {
        String type = access.type;
        boolean wide = "J".equals(type) || "D".equals(type);
        boolean object = type.startsWith("L") || type.startsWith("[");
        List<String> lines = new ArrayList<>(4);
        lines.add("    const-string/jumbo v" + base + ", \"" + escape(tag) + "\"");
        lines.add("    const-string/jumbo v" + (base + 1) + ", \""
                + escape(access.message) + "\"");
        if (wide) {
            lines.add("    move-wide/from16 v" + (base + 2) + ", " + access.register);
            lines.add("    invoke-static/range {v" + base + " .. v" + (base + 3) + "}, "
                    + HELPER_TYPE + "->" + ("D".equals(type) ? "x" : "j")
                    + "(Ljava/lang/String;Ljava/lang/String;" + type + ")V");
        } else if (object) {
            lines.add("    move-object/from16 v" + (base + 2) + ", " + access.register);
            lines.add("    invoke-static/range {v" + base + " .. v" + (base + 2) + "}, "
                    + HELPER_TYPE + "->l(Ljava/lang/String;Ljava/lang/String;"
                    + "Ljava/lang/Object;)V");
        } else {
            lines.add("    move/from16 v" + (base + 2) + ", " + access.register);
            lines.add("    invoke-static/range {v" + base + " .. v" + (base + 2) + "}, "
                    + HELPER_TYPE + "->" + ("F".equals(type) ? "f" : "i")
                    + "(Ljava/lang/String;Ljava/lang/String;"
                    + ("F".equals(type) ? "F" : "I") + ")V");
        }
        return lines;
    }

    private static String prettyType(String desc) {
        int arrays = 0;
        int i = 0;
        while (i < desc.length() && desc.charAt(i) == '[') {
            arrays++;
            i++;
        }
        String base;
        if (i < desc.length() && desc.charAt(i) == 'L' && desc.endsWith(";")) {
            base = desc.substring(i + 1, desc.length() - 1)
                    .replace('/', '.').replace('$', '.');
        } else if (i < desc.length()) {
            base = primitiveName(desc.charAt(i));
        } else {
            base = desc;
        }
        StringBuilder out = new StringBuilder(base);
        for (int a = 0; a < arrays; a++) out.append("[]");
        return out.toString();
    }

    private static boolean isReturn(String trimmed) {
        return "return".equals(trimmed) || trimmed.startsWith("return ")
                || trimmed.startsWith("return-");
    }

    private record Patch(int methods, int returns, int fields) {
        boolean changed() {
            return methods > 0 || returns > 0 || fields > 0;
        }
    }

    private record Insertion(int at, int order, List<String> lines) {
    }

    private record FieldAccess(boolean read, int at, String register,
                               String message, String type) {
    }

    private static int flagsOf(String methodHeader) {
        if (methodHeader == null) return 0;
        int flags = 0;
        // Access flags are whole tokens before the name(descriptor) token;
        // substring matching would false-positive on names like bridgeWork.
        for (String token : methodHeader.trim().split("\\s+")) {
            if (token.contains("(")) break;
            if (token.equals("synthetic")) flags |= 0x1000;
            else if (token.equals("bridge")) flags |= 0x0040;
        }
        return flags;
    }

    private static boolean isInstructionLine(String trimmed) {
        if (trimmed.isEmpty()) return false;
        char c = trimmed.charAt(0);
        if (c == '.' || c == ':' || c == '#') return false;
        return true;
    }

    private record MethodHeader(String name, String descriptor) {
    }

    private static MethodHeader parseMethodHeader(String header) {
        if (header == null) return null;
        String[] parts = header.split("\\s+");
        String descriptor = null;
        for (int i = parts.length - 1; i >= 0; i--) {
            if (parts[i].contains("(")) {
                descriptor = parts[i];
                break;
            }
        }
        if (descriptor == null) return null;
        int paren = descriptor.indexOf('(');
        if (paren <= 0) return null;
        return new MethodHeader(descriptor.substring(0, paren), descriptor);
    }

    private static String paramDescriptors(String descriptor) {
        int open = descriptor.indexOf('(');
        int close = descriptor.indexOf(')', open < 0 ? 0 : open + 1);
        if (open < 0 || close < open) return "";
        return descriptor.substring(open + 1, close);
    }

    private static boolean hasMarker(List<String> block) {
        for (String line : block) {
            if (line.contains(HELPER_MARKER)) return true;
        }
        return false;
    }

    private static List<String> injectionLines(int firstRegister, String tag,
                                               String methodName, String methodDesc) {
        return injectionLines(firstRegister, tag,
                "->" + methodName + "(" + prettyParams(methodDesc) + ")");
    }

    private static List<String> injectionLines(int firstRegister, String tag, String message) {
        List<String> lines = new ArrayList<>(3);
        lines.add("    const-string/jumbo v" + firstRegister + ", \""
                + escape(tag) + "\"");
        lines.add("    const-string/jumbo v" + (firstRegister + 1) + ", \""
                + escape(message) + "\"");
        lines.add("    invoke-static/range {v" + firstRegister + " .. v"
                + (firstRegister + 1) + "}, " + HELPER_TYPE
                + "->d(Ljava/lang/String;Ljava/lang/String;)V");
        return lines;
    }

    private static String classNameOf(File file, String content) {
        int idx = content.indexOf(".class ");
        if (idx >= 0) {
            int end = content.indexOf('\n', idx);
            String line = end < 0 ? content.substring(idx) : content.substring(idx, end);
            String[] parts = line.trim().split("\\s+");
            for (int i = parts.length - 1; i >= 0; i--) {
                String last = parts[i];
                if (last.startsWith("L") && last.endsWith(";")) {
                    return last.substring(1, last.length() - 1).replace('/', '.');
                }
            }
        }
        String path = file.getPath().replace('\\', '/');
        int slash = path.lastIndexOf('/');
        String name = slash >= 0 ? path.substring(slash + 1) : path;
        return name.endsWith(".smali")
                ? name.substring(0, name.length() - ".smali".length()) : name;
    }

    private static String logTag(String className) {
        String simple = className;
        int dot = simple.lastIndexOf('.');
        if (dot >= 0) simple = simple.substring(dot + 1);
        String tag = "MP/" + simple;
        return tag.length() > 23 ? tag.substring(0, 23) : tag;
    }

    private static String prettyParams(String methodDesc) {
        String params = paramDescriptors(methodDesc == null ? "" : methodDesc);
        List<String> out = new ArrayList<>();
        int i = 0;
        while (i < params.length()) {
            int arrays = 0;
            while (i < params.length() && params.charAt(i) == '[') {
                arrays++;
                i++;
            }
            if (i >= params.length()) break;
            char c = params.charAt(i);
            String type;
            if (c == 'L') {
                int semi = params.indexOf(';', i);
                if (semi < 0) break;
                type = params.substring(i + 1, semi).replace('/', '.').replace('$', '.');
                i = semi + 1;
            } else {
                type = primitiveName(c);
                i++;
            }
            StringBuilder sb = new StringBuilder(type);
            for (int a = 0; a < arrays; a++) sb.append("[]");
            out.add(sb.toString());
        }
        return String.join(", ", out);
    }

    private static String primitiveName(char c) {
        switch (c) {
            case 'I': return "int";
            case 'J': return "long";
            case 'Z': return "boolean";
            case 'B': return "byte";
            case 'C': return "char";
            case 'S': return "short";
            case 'F': return "float";
            case 'D': return "double";
            case 'V': return "void";
            default: return String.valueOf(c);
        }
    }

    private static int parseInt(String value, int fallback) {
        try {
            return Integer.parseInt(value);
        } catch (Exception e) {
            return fallback;
        }
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static byte[] readBytes(File file) throws IOException {
        try (InputStream in = new FileInputStream(file);
             ByteArrayOutputStream out = new ByteArrayOutputStream(
                     (int) Math.max(64, Math.min(file.length(), 1 << 20)))) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            return out.toByteArray();
        }
    }

    private static void writeBytes(File file, byte[] bytes) throws IOException {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(bytes);
        }
    }

    private static void log(APKLogger logger, String message) {
        if (logger != null) logger.logMessage(message);
    }

    private static boolean deleteTree(File dir) {
        if (dir == null || !dir.exists()) return true;
        File[] children = dir.listFiles();
        if (children != null) {
            for (File child : children) {
                if (child.isDirectory()) {
                    if (!deleteTree(child)) return false;
                } else if (!child.delete()) {
                    return false;
                }
            }
        }
        return dir.delete();
    }
}
