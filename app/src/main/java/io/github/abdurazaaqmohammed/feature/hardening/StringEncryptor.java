package io.github.abdurazaaqmohammed.feature.hardening;

import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.builder.BuilderInstruction;
import com.android.tools.smali.dexlib2.builder.BuilderOffsetInstruction;
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction31c;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.reference.StringReference;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference;
import com.android.tools.smali.dexlib2.writer.io.MemoryDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.android.tools.smali.smali.Smali;
import com.android.tools.smali.smali.SmaliOptions;
import com.android.tools.smali.util.ExceptionWithContext;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;

/**
 * Replaces every {@code const-string} literal in an APK's DEX files with a
 * call to an injected decoder:
 *
 * <pre>
 * const-string/jumbo vX, "3a1b2c..."   # hex key + XOR payload
 * invoke-static/range {vX .. vX}, Lmpmanager/inject/AutoCrypt;-&gt;d(Ljava/lang/String;)Ljava/lang/String;
 * move-result-object vX
 * </pre>
 *
 * <p>The format uses one register, so no method needs a register bump and the
 * destination register is simply reused. The rewritten instruction holds the
 * payload; the decoder rebuilds the literal's exact UTF-16 code units and
 * interns the result, preserving {@code const-string} reference identity.
 * Methods whose code units would overflow the DEX 64K limit, or whose
 * conditional branches would exceed signed 16-bit offsets, keep their literals.
 * A DEX that already carries the helper class is refused, so a
 * second pass cannot double-encode payloads.</p>
 */
public final class StringEncryptor {

    public static final String HELPER_TYPE = "Lmpmanager/inject/AutoCrypt;";
    public static final String HELPER_NAME = "d";
    private static final int DEX_METHOD_CODE_UNITS_LIMIT = 65_000;
    private static final Pattern DEX_ENTRY = Pattern.compile("classes(\\d*)\\.dex");

    /** Bounds for the strings worth replacing. */
    public record Options(int minLength) {
        public static Options defaults() {
            return new Options(1);
        }
    }

    /** {@code output} is null when no literal was replaced; skipped DEX files remain original. */
    public record Result(File output, int encrypted, int methods, int dexFiles,
                         int serializationSkippedDex) {}

    private StringEncryptor() {}

    /** Rewrites one APK into {@code output}; the source APK is never modified. */
    public static Result apply(File apk, File output, Options options) throws IOException {
        if (apk == null || !apk.isFile()) {
            throw new IOException("Not a file: " + apk);
        }
        Options opt = options == null ? Options.defaults() : options;
        List<String> dexEntries = dexEntries(apk);
        if (dexEntries.isEmpty()) {
            throw new IOException("APK has no classes.dex");
        }

        File work = Files.createTempDirectory("string-encryptor").toFile();
        Map<String, File> replacements = new LinkedHashMap<>();
        Map<String, Integer> methods = new HashMap<>();
        int totalEncrypted = 0;
        int totalMethods = 0;
        int serializationSkippedDex = 0;
        boolean helperWritten = false;
        try {
            for (String entry : dexEntries) {
                File inDex = new File(work, entry);
                write(inDex, readEntry(apk, entry));
                DexBackedDexFile dex = DexFileFactory.loadDexFile(inDex, null);
                if (containsHelper(dex)) {
                    throw new IOException("APK already contains " + HELPER_TYPE
                            + "; refusing a second encryption pass");
                }
                DexPool pool = new DexPool(dex.getOpcodes());
                int encrypted = 0;
                int changedMethods = 0;
                for (ClassDef classDef : dex.getClasses()) {
                    if (HELPER_TYPE.equals(classDef.getType())) continue;
                    ClassRewrite rewrite = rewriteClass(classDef, opt);
                    pool.internClass(rewrite.classDef());
                    encrypted += rewrite.encrypted();
                    changedMethods += rewrite.methods();
                }
                if (encrypted == 0) continue;
                if (!helperWritten) {
                    pool.internClass(loadHelperClass(work));
                }
                MemoryDataStore store = new MemoryDataStore();
                try {
                    pool.writeTo(store);
                } catch (RuntimeException e) {
                    if (!isBranchOffsetOverflow(e)) throw e;
                    // Pool-wide jumbo promotion can invalidate a retained original
                    // method. Omit this replacement, its helper and all its counts.
                    serializationSkippedDex++;
                    continue;
                }
                byte[] bytes = Arrays.copyOf(store.getData(), store.getSize());
                File outDex = new File(work, entry + ".out");
                write(outDex, bytes);
                replacements.put(entry, outDex);
                helperWritten = true;
                methods.put(entry, 8);
                totalEncrypted += encrypted;
                totalMethods += changedMethods;
            }
            if (replacements.isEmpty()) {
                return new Result(null, 0, 0, 0, serializationSkippedDex);
            }
            ApkZipAlignUtil.rebuildApk(apk, output, replacements, methods, null, null);
            int dexFiles = replacements.size();
            return new Result(output, totalEncrypted, totalMethods, dexFiles, serializationSkippedDex);
        } finally {
            deleteTree(work);
        }
    }

    /** Rewrites one standalone DEX file; used by tests and tooling. */
    public static int encryptDexFile(File in, File out, Options options) throws IOException {
        DexBackedDexFile dex = DexFileFactory.loadDexFile(in, null);
        if (containsHelper(dex)) {
            throw new IOException("DEX already contains " + HELPER_TYPE);
        }
        DexPool pool = new DexPool(dex.getOpcodes());
        File work = Files.createTempDirectory("string-encryptor-dex").toFile();
        try {
            int encrypted = 0;
            for (ClassDef classDef : dex.getClasses()) {
                if (HELPER_TYPE.equals(classDef.getType())) continue;
                ClassRewrite rewrite = rewriteClass(classDef,
                        options == null ? Options.defaults() : options);
                pool.internClass(rewrite.classDef());
                encrypted += rewrite.encrypted();
            }
            if (encrypted == 0) return 0;
            pool.internClass(loadHelperClass(work));
            MemoryDataStore store = new MemoryDataStore();
            try {
                pool.writeTo(store);
            } catch (RuntimeException e) {
                if (!isBranchOffsetOverflow(e)) throw e;
                return 0;
            }
            write(out, Arrays.copyOf(store.getData(), store.getSize()));
            return encrypted;
        } finally {
            deleteTree(work);
        }
    }

    private static boolean isBranchOffsetOverflow(RuntimeException failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (!(cause instanceof ExceptionWithContext) || cause.getMessage() == null
                    || !cause.getMessage().contains("Offset must be in [-32768, 32767]")) continue;
            for (StackTraceElement frame : cause.getStackTrace()) {
                if (frame.getClassName().equals(BuilderOffsetInstruction.class.getName())
                        && frame.getMethodName().equals("getCodeOffset")) return true;
            }
        }
        return false;
    }

    /** Decodes a payload exactly like the injected smali helper. */
    public static String decode(String payload) {
        int count = (payload.length() - 2) / 4;
        char[] units = new char[count];
        int key = Character.digit(payload.charAt(0), 16) * 16
                + Character.digit(payload.charAt(1), 16);
        key |= key << 8;
        for (int i = 0; i < count; i++) {
            int unit = 0;
            for (int j = 0; j < 4; j++) {
                unit = (unit << 4) | Character.digit(payload.charAt(2 + i * 4 + j), 16);
            }
            units[i] = (char) (unit ^ key);
        }
        return new String(units).intern();
    }

    /**
     * Two hex key digits, then four hex digits per UTF-16 code unit (high byte
     * first, both bytes XORed with the key). No charset conversion: even isolated
     * surrogates and NUL must survive just as they do in a DEX string constant.
     */
    public static String encode(String value, int keyByte) {
        int key = keyByte & 0xFF;
        char[] chars = new char[2 + value.length() * 4];
        writeHex(chars, 0, key);
        for (int i = 0; i < value.length(); i++) {
            int unit = value.charAt(i);
            writeHex(chars, 2 + i * 4, (unit >>> 8) ^ key);
            writeHex(chars, 4 + i * 4, unit ^ key);
        }
        return new String(chars);
    }

    private static void writeHex(char[] target, int at, int value) {
        final char[] digits = "0123456789abcdef".toCharArray();
        target[at] = digits[(value >> 4) & 0xF];
        target[at + 1] = digits[value & 0xF];
    }

    private record ClassRewrite(ClassDef classDef, int encrypted, int methods) {}

    private static ClassRewrite rewriteClass(ClassDef classDef, Options options) {
        int encrypted = 0;
        int changed = 0;

        List<Method> direct = new ArrayList<>();
        for (Method method : classDef.getDirectMethods()) {
            MethodRewrite rewrite = rewriteMethod(method, options, encrypted);
            direct.add(rewrite.method());
            encrypted += rewrite.encrypted();
            if (rewrite.encrypted() > 0) changed++;
        }
        List<Method> virtual = new ArrayList<>();
        for (Method method : classDef.getVirtualMethods()) {
            MethodRewrite rewrite = rewriteMethod(method, options, encrypted);
            virtual.add(rewrite.method());
            encrypted += rewrite.encrypted();
            if (rewrite.encrypted() > 0) changed++;
        }

        if (changed == 0) return new ClassRewrite(classDef, 0, 0);
        ClassDef rewritten = new ImmutableClassDef(
                classDef.getType(),
                classDef.getAccessFlags(),
                classDef.getSuperclass(),
                classDef.getInterfaces(),
                classDef.getSourceFile(),
                classDef.getAnnotations(),
                classDef.getStaticFields(),
                classDef.getInstanceFields(),
                direct,
                virtual);
        return new ClassRewrite(rewritten, encrypted, changed);
    }

    private record MethodRewrite(Method method, int encrypted) {}

    private static MethodRewrite rewriteMethod(Method method, Options options, int seed) {
        MethodImplementation impl = method.getImplementation();
        if (impl == null) return new MethodRewrite(method, 0);

        MutableMethodImplementation mutable = new MutableMethodImplementation(impl);
        List<BuilderInstruction> instructions = mutable.getInstructions();
        int codeUnits = 0;
        for (Instruction instruction : instructions) {
            codeUnits += ((BuilderInstruction) instruction).getCodeUnits();
        }

        int encrypted = 0;
        for (int i = 0; i < instructions.size(); i++) {
            BuilderInstruction instruction = instructions.get(i);
            Opcode opcode = instruction.getOpcode();
            if (opcode != Opcode.CONST_STRING && opcode != Opcode.CONST_STRING_JUMBO) continue;
            if (!(instruction instanceof OneRegisterInstruction)
                    || !(instruction instanceof ReferenceInstruction)) continue;
            Object reference = ((ReferenceInstruction) instruction).getReference();
            if (!(reference instanceof StringReference)) continue;
            String literal = ((StringReference) reference).getString();
            if (literal == null || literal.length() < options.minLength()) continue;

            int delta = 7 - instruction.getCodeUnits();
            if (codeUnits + delta > DEX_METHOD_CODE_UNITS_LIMIT) continue;

            int register = ((OneRegisterInstruction) instruction).getRegisterA();
            int key = keyFor(literal, seed + encrypted);
            String payload = encode(literal, key);
            mutable.replaceInstruction(i, new BuilderInstruction31c(
                    Opcode.CONST_STRING_JUMBO,
                    register,
                    new ImmutableStringReference(payload)));
            // A 35c invoke can only address v0-v15, while const-string accepts
            // any 8-bit register. Methods with 16 or more registers therefore
            // crashed on a literal held in v16-v255. The range form addresses
            // the whole register file with a single argument register.
            mutable.addInstruction(i + 1, new BuilderInstruction3rc(
                    Opcode.INVOKE_STATIC_RANGE,
                    register,
                    1,
                    new ImmutableMethodReference(HELPER_TYPE, HELPER_NAME,
                            List.of("Ljava/lang/String;"), "Ljava/lang/String;")));
            mutable.addInstruction(i + 2, new BuilderInstruction11x(
                    Opcode.MOVE_RESULT_OBJECT, register));
            encrypted++;
            codeUnits += delta;
            i += 2;
        }

        if (encrypted == 0) return new MethodRewrite(method, 0);
        // getInstructions settles goto widening and payload alignment first. The
        // builder has no equivalent widening for IF instructions; retaining the
        // original method also discards its tentative encryption counts.
        for (BuilderInstruction instruction : mutable.getInstructions()) {
            if (instruction instanceof BuilderOffsetInstruction branch
                    && instruction.getCodeUnits() == 2) {
                long offset = (long) branch.getTarget().getCodeAddress()
                        - branch.getLocation().getCodeAddress();
                if (offset < Short.MIN_VALUE || offset > Short.MAX_VALUE) {
                    return new MethodRewrite(method, 0);
                }
            }
        }
        Method rewritten = new ImmutableMethod(
                method.getDefiningClass(),
                method.getName(),
                method.getParameters(),
                method.getReturnType(),
                method.getAccessFlags(),
                method.getAnnotations(),
                method.getHiddenApiRestrictions(),
                mutable);
        return new MethodRewrite(rewritten, encrypted);
    }

    /** Deterministic per-string key in 1..255 so payloads differ between sites. */
    private static int keyFor(String value, int index) {
        int hash = value.hashCode() * 31 + index * 17 + 0x6B;
        int key = hash & 0xFF;
        return key == 0 ? 0x5A : key;
    }

    private static boolean containsHelper(DexBackedDexFile dex) {
        for (ClassDef classDef : dex.getClasses()) {
            if (HELPER_TYPE.equals(classDef.getType())) return true;
        }
        return false;
    }

    private static ClassDef loadHelperClass(File work) throws IOException {
        File smaliFile = new File(work, "AutoCrypt.smali");
        write(smaliFile, helperSmali().getBytes(StandardCharsets.UTF_8));
        File dexFile = new File(work, "AutoCrypt.dex");
        SmaliOptions options = new SmaliOptions();
        options.outputDexFile = dexFile.getPath();
        options.jobs = 1;
        options.apiLevel = 21;
        if (!Smali.assemble(options, smaliFile.getPath())) {
            throw new IOException("Could not assemble " + HELPER_TYPE);
        }
        DexBackedDexFile helper = DexFileFactory.loadDexFile(dexFile, Opcodes.forApi(21));
        for (ClassDef classDef : helper.getClasses()) {
            if (HELPER_TYPE.equals(classDef.getType())) return classDef;
        }
        throw new IOException("Helper class missing from assembled DEX");
    }

    /** The decoder source, exposed for fixtures and documentation. */
    static String helperSmali() {
        return HELPER_SMALI;
    }

    private static List<String> dexEntries(File apk) throws IOException {
        List<String> entries = new ArrayList<>();
        try (ZipFile zip = new ZipFile(apk)) {
            for (FileHeader header : zip.getFileHeaders()) {
                String name = header.getFileName();
                if (DEX_ENTRY.matcher(name).matches()) entries.add(name);
            }
        }
        entries.sort(Comparator.comparingInt(StringEncryptor::dexOrder));
        return entries;
    }

    private static int dexOrder(String name) {
        String tail = name.substring("classes".length(), name.length() - ".dex".length());
        return tail.isEmpty() ? 1 : Integer.parseInt(tail);
    }

    private static byte[] readEntry(File apk, String entry) throws IOException {
        try (ZipFile zip = new ZipFile(apk)) {
            FileHeader header = zip.getFileHeader(entry);
            if (header == null) throw new IOException("Missing " + entry);
            try (InputStream in = zip.getInputStream(header);
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[64 * 1024];
                int read;
                while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
                return out.toByteArray();
            }
        }
    }

    private static void write(File file, byte[] bytes) throws IOException {
        File parent = file.getParentFile();
        if (parent != null) parent.mkdirs();
        try (OutputStream out = new FileOutputStream(file)) {
            out.write(bytes);
        }
    }

    private static void deleteTree(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) deleteTree(child);
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }

    private static final String HELPER_SMALI = String.join("\n",
            ".class public final Lmpmanager/inject/AutoCrypt;",
            ".super Ljava/lang/Object;",
            "",
            ".method public static d(Ljava/lang/String;)Ljava/lang/String;",
            "    .registers 10",
            "    invoke-virtual {p0}, Ljava/lang/String;->length()I",
            "    move-result v0",
            "    add-int/lit8 v0, v0, -0x2",
            "    div-int/lit8 v0, v0, 0x4",
            "    new-array v1, v0, [C",
            "",
            "    const/4 v2, 0x0",
            "    invoke-virtual {p0, v2}, Ljava/lang/String;->charAt(I)C",
            "    move-result v3",
            "    const/16 v4, 0x10",
            "    invoke-static {v3, v4}, Ljava/lang/Character;->digit(CI)I",
            "    move-result v3",
            "    const/4 v5, 0x1",
            "    invoke-virtual {p0, v5}, Ljava/lang/String;->charAt(I)C",
            "    move-result v6",
            "    invoke-static {v6, v4}, Ljava/lang/Character;->digit(CI)I",
            "    move-result v6",
            "    mul-int/lit8 v3, v3, 0x10",
            "    add-int/2addr v3, v6",
            "    shl-int/lit8 v4, v3, 0x8",
            "    or-int/2addr v3, v4",
            "    const/16 v8, 0x10",
            "",
            "    :loop",
            "    if-ge v2, v0, :done",
            "    const/4 v4, 0x0",
            "    mul-int/lit8 v5, v2, 0x4",
            "    add-int/lit8 v5, v5, 0x2",
            "    add-int/lit8 v6, v5, 0x4",
            "    :unit_loop",
            "    invoke-virtual {p0, v5}, Ljava/lang/String;->charAt(I)C",
            "    move-result v7",
            "    invoke-static {v7, v8}, Ljava/lang/Character;->digit(CI)I",
            "    move-result v7",
            "    shl-int/lit8 v4, v4, 0x4",
            "    or-int/2addr v4, v7",
            "    add-int/lit8 v5, v5, 0x1",
            "    if-lt v5, v6, :unit_loop",
            "    xor-int/2addr v4, v3",
            "    int-to-char v4, v4",
            "    aput-char v4, v1, v2",
            "    add-int/lit8 v2, v2, 0x1",
            "    goto :loop",
            "",
            "    :done",
            "    new-instance v0, Ljava/lang/String;",
            "    invoke-direct {v0, v1}, Ljava/lang/String;-><init>([C)V",
            "    invoke-virtual {v0}, Ljava/lang/String;->intern()Ljava/lang/String;",
            "    move-result-object v0",
            "    return-object v0",
            ".end method",
            "");
}
