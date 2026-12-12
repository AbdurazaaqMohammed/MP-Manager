package io.github.abdurazaaqmohammed.feature.hardening;

import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.builder.BuilderInstruction;
import com.android.tools.smali.dexlib2.builder.BuilderOffsetInstruction;
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference;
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
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;

/**
 * Injects a debugger check into the APK's application class static initializer.
 *
 * <p>The helper class {@code Lmpmanager/inject/DebugGuard;} calls
 * {@code android.os.Debug.isDebuggerConnected()} and throws when a debugger is
 * attached. The application class gets a call to that helper at the top of its
 * {@code <clinit>}; the method is created when the class has none. The
 * reachable path of an un-debugged process is a single static call.</p>
 *
 * <p>Everything is skipped when the manifest names no application class or the
 * class is absent from every DEX, so APKs that rely on the platform default
 * application still harden without this rule.</p>
 */
public final class DexDebugGuard {

    public static final String HELPER_TYPE = "Lmpmanager/inject/DebugGuard;";
    public static final String HELPER_METHOD = "check";

    /** {@code output} is null when the guard could not be placed. */
    public record Result(File output, String applicationClass) {}

    private DexDebugGuard() {}

    public static Result apply(File apk, File output, String applicationType) throws IOException {
        if (apk == null || !apk.isFile()) {
            throw new IOException("Not a file: " + apk);
        }
        if (applicationType == null || applicationType.isEmpty()) {
            return new Result(null, null);
        }
        List<String> dexEntries = dexEntries(apk);
        if (dexEntries.isEmpty()) {
            throw new IOException("APK has no classes.dex");
        }
        File work = Files.createTempDirectory("debug-guard").toFile();
        try {
            for (String entry : dexEntries) {
                File inDex = new File(work, entry);
                write(inDex, readEntry(apk, entry));
                DexBackedDexFile dex = DexFileFactory.loadDexFile(inDex, null);
                if (!containsType(dex, applicationType)) continue;
                File outDex = new File(work, entry + ".out");
                if (!transformDexFile(inDex, outDex, applicationType)) continue;
                Map<String, File> replacements = new LinkedHashMap<>();
                replacements.put(entry, outDex);
                Map<String, Integer> methods = new HashMap<>();
                methods.put(entry, 8);
                ApkZipAlignUtil.rebuildApk(apk, output, replacements, methods, null, null);
                return new Result(output, applicationType);
            }
            return new Result(null, applicationType);
        } finally {
            deleteTree(work);
        }
    }

    /** Rewrites one DEX; returns false when the application class is absent. */
    public static boolean transformDexFile(File in, File out, String applicationType)
            throws IOException {
        DexBackedDexFile dex = DexFileFactory.loadDexFile(in, null);
        ClassDef appClass = null;
        for (ClassDef classDef : dex.getClasses()) {
            if (applicationType.equals(classDef.getType())) {
                appClass = classDef;
                break;
            }
        }
        if (appClass == null) return false;

        File work = Files.createTempDirectory("debug-guard-dex").toFile();
        try {
            ClassDef helper = loadHelperClass(work);
            DexPool pool = new DexPool(dex.getOpcodes());
            for (ClassDef classDef : dex.getClasses()) {
                if (applicationType.equals(classDef.getType())) {
                    pool.internClass(rewriteApplicationClass(classDef));
                } else if (!HELPER_TYPE.equals(classDef.getType())) {
                    pool.internClass(classDef);
                }
            }
            pool.internClass(helper);
            MemoryDataStore store = new MemoryDataStore();
            try {
                pool.writeTo(store);
            } catch (RuntimeException e) {
                if (!isBranchOffsetOverflow(e)) throw e;
                // Pool-wide jumbo promotion can invalidate a retained
                // original method when the guard call shifts offsets.
                // Omit the guard instead of failing the whole run.
                return false;
            }
            write(out, Arrays.copyOf(store.getData(), store.getSize()));
            return true;
        } finally {
            deleteTree(work);
        }
    }

    // Mirror of StringEncryptor.isBranchOffsetOverflow: a pool-wide jumbo
    // promotion can push a retained method's branch out of 16-bit range.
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

    private static ClassDef rewriteApplicationClass(ClassDef classDef) {
        List<Method> direct = new ArrayList<>();
        boolean hasClinit = false;
        for (Method method : classDef.getDirectMethods()) {
            if (isClinit(method)) {
                direct.add(withGuard(method));
                hasClinit = true;
            } else {
                direct.add(method);
            }
        }
        if (!hasClinit) direct.add(newClinit(classDef.getType()));
        return new ImmutableClassDef(
                classDef.getType(),
                classDef.getAccessFlags(),
                classDef.getSuperclass(),
                classDef.getInterfaces(),
                classDef.getSourceFile(),
                classDef.getAnnotations(),
                classDef.getStaticFields(),
                classDef.getInstanceFields(),
                direct,
                classDef.getVirtualMethods());
    }

    private static boolean isClinit(Method method) {
        return "<clinit>".equals(method.getName())
                && method.getParameters().isEmpty()
                && "V".equals(method.getReturnType());
    }

    private static Method withGuard(Method method) {
        MethodImplementation impl = method.getImplementation();
        if (impl == null) return method;
        MutableMethodImplementation mutable = new MutableMethodImplementation(impl);
        List<BuilderInstruction> instructions = mutable.getInstructions();
        if (!instructions.isEmpty() && isGuardCall(instructions.get(0))) return method;
        mutable.addInstruction(0, guardCall());
        return new ImmutableMethod(
                method.getDefiningClass(),
                method.getName(),
                method.getParameters(),
                method.getReturnType(),
                method.getAccessFlags(),
                method.getAnnotations(),
                method.getHiddenApiRestrictions(),
                mutable);
    }

    private static boolean isGuardCall(Instruction instruction) {
        if (instruction.getOpcode() != Opcode.INVOKE_STATIC) return false;
        if (!(instruction instanceof ReferenceInstruction reference)) return false;
        if (!(reference.getReference() instanceof MethodReference method)) return false;
        return HELPER_TYPE.equals(method.getDefiningClass())
                && HELPER_METHOD.equals(method.getName());
    }

    private static BuilderInstruction35c guardCall() {
        return new BuilderInstruction35c(Opcode.INVOKE_STATIC, 0, 0, 0, 0, 0, 0,
                new ImmutableMethodReference(HELPER_TYPE, HELPER_METHOD,
                        Collections.emptyList(), "V"));
    }

    private static Method newClinit(String appType) {
        MutableMethodImplementation impl = new MutableMethodImplementation(0);
        impl.addInstruction(0, guardCall());
        impl.addInstruction(1, new BuilderInstruction10x(Opcode.RETURN_VOID));
        return new ImmutableMethod(
                appType,
                "<clinit>",
                Collections.emptyList(),
                "V",
                AccessFlags.STATIC.getValue() | AccessFlags.CONSTRUCTOR.getValue(),
                Collections.emptySet(),
                null,
                impl);
    }

    private static boolean containsType(DexBackedDexFile dex, String type) {
        for (ClassDef classDef : dex.getClasses()) {
            if (type.equals(classDef.getType())) return true;
        }
        return false;
    }

    private static ClassDef loadHelperClass(File work) throws IOException {
        File smaliFile = new File(work, "DebugGuard.smali");
        write(smaliFile, helperSmali().getBytes(StandardCharsets.UTF_8));
        File dexFile = new File(work, "DebugGuard.dex");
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

    /** The guard source, exposed for fixtures and documentation. */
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
        entries.sort(Comparator.comparingInt(DexDebugGuard::dexOrder));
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

    private static final Pattern DEX_ENTRY = Pattern.compile("classes(\\d*)\\.dex");

    private static final String HELPER_SMALI = String.join("\n",
            ".class public final Lmpmanager/inject/DebugGuard;",
            ".super Ljava/lang/Object;",
            "",
            ".method public static check()V",
            "    .registers 2",
            "    invoke-static {}, Landroid/os/Debug;->isDebuggerConnected()Z",
            "    move-result v0",
            "    if-eqz v0, :ok",
            "    new-instance v0, Ljava/lang/IllegalStateException;",
            "    const-string v1, \"debugger attached\"",
            "    invoke-direct {v0, v1}, Ljava/lang/IllegalStateException;-><init>(Ljava/lang/String;)V",
            "    throw v0",
            "    :ok",
            "    return-void",
            ".end method",
            "");
}
