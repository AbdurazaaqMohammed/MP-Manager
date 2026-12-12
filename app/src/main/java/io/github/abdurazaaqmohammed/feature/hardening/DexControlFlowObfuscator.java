package io.github.abdurazaaqmohammed.feature.hardening;

import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.builder.BuilderInstruction;
import com.android.tools.smali.dexlib2.builder.BuilderOffsetInstruction;
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21s;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21t;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod;
import com.android.tools.smali.dexlib2.writer.io.MemoryDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.android.tools.smali.util.ExceptionWithContext;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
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
 * Adds opaque-predicate branches to every eligible DEX method.
 *
 * <p>Each transformed method gets a never-taken conditional at its entry and
 * before every return, with one unreachable instruction behind the branch.
 * The reachable path is unchanged; a disassembler shows extra jumps and
 * unreachable filler, which makes hand-reading the code slower. This is a
 * layout transform, not an encryption pass — it composes with
 * {@link StringEncryptor} and mutates nothing else.</p>
 *
 * <p>The predicate uses a spare local register that no return instruction
 * carries. Writing any return register on a path into its return would change
 * the verifier's merged type there and reject the class at load time.</p>
 *
 * <p>Only methods with such a spare local register are touched. The transform
 * is skipped for a method when it would overflow the DEX code-unit limit or
 * push a narrow conditional branch past its 16-bit range, mirroring the string
 * pass's guards so a rebuilt DEX always verifies.</p>
 */
public final class DexControlFlowObfuscator {

    private static final int DEX_METHOD_CODE_UNITS_LIMIT = 60_000;
    private static final Pattern DEX_ENTRY = Pattern.compile("classes(\\d*)\\.dex");

    /** {@code output} is null when no method could be transformed. */
    public record Result(File output, int methods, int dexFiles) {}

    /** Per-DEX counts, exposed for tests. */
    public record Stats(int methods, int dexFiles) {}

    private DexControlFlowObfuscator() {}

    public static Result apply(File apk, File output) throws IOException {
        if (apk == null || !apk.isFile()) {
            throw new IOException("Not a file: " + apk);
        }
        List<String> dexEntries = dexEntries(apk);
        if (dexEntries.isEmpty()) {
            throw new IOException("APK has no classes.dex");
        }
        File work = Files.createTempDirectory("control-flow").toFile();
        Map<String, File> replacements = new LinkedHashMap<>();
        Map<String, Integer> methods = new HashMap<>();
        int totalMethods = 0;
        try {
            for (String entry : dexEntries) {
                File inDex = new File(work, entry);
                write(inDex, readEntry(apk, entry));
                File outDex = new File(work, entry + ".out");
                int changed = transformDexFile(inDex, outDex);
                if (changed == 0) continue;
                replacements.put(entry, outDex);
                methods.put(entry, 8);
                totalMethods += changed;
            }
            if (replacements.isEmpty()) {
                return new Result(null, 0, 0);
            }
            ApkZipAlignUtil.rebuildApk(apk, output, replacements, methods, null, null);
            return new Result(output, totalMethods, replacements.size());
        } finally {
            deleteTree(work);
        }
    }

    /** Rewrites one standalone DEX; returns the number of transformed methods. */
    public static int transformDexFile(File in, File out) throws IOException {
        DexBackedDexFile dex = DexFileFactory.loadDexFile(in, null);
        DexPool pool = new DexPool(dex.getOpcodes());
        int changed = 0;
        for (ClassDef classDef : dex.getClasses()) {
            ClassRewrite rewrite = rewriteClass(classDef);
            pool.internClass(rewrite.classDef());
            changed += rewrite.methods();
        }
        if (changed == 0) return 0;
        MemoryDataStore store = new MemoryDataStore();
        try {
            pool.writeTo(store);
        } catch (RuntimeException e) {
            if (!isBranchOffsetOverflow(e)) throw e;
            return 0;
        }
        write(out, Arrays.copyOf(store.getData(), store.getSize()));
        return changed;
    }

    private record ClassRewrite(ClassDef classDef, int methods) {}

    private static ClassRewrite rewriteClass(ClassDef classDef) {
        int changed = 0;
        List<Method> direct = new ArrayList<>();
        for (Method method : classDef.getDirectMethods()) {
            MethodRewrite rewrite = rewriteMethod(method);
            direct.add(rewrite.method());
            if (rewrite.changed()) changed++;
        }
        List<Method> virtual = new ArrayList<>();
        for (Method method : classDef.getVirtualMethods()) {
            MethodRewrite rewrite = rewriteMethod(method);
            virtual.add(rewrite.method());
            if (rewrite.changed()) changed++;
        }
        if (changed == 0) return new ClassRewrite(classDef, 0);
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
        return new ClassRewrite(rewritten, changed);
    }

    private record MethodRewrite(Method method, boolean changed) {}

    private static MethodRewrite rewriteMethod(Method method) {
        MethodImplementation impl = method.getImplementation();
        if (impl == null) return new MethodRewrite(method, false);

        int paramRegisters = parameterRegisters(method);
        int locals = impl.getRegisterCount() - paramRegisters;
        if (locals <= 0) return new MethodRewrite(method, false);

        MutableMethodImplementation mutable = new MutableMethodImplementation(impl);
        List<BuilderInstruction> instructions = mutable.getInstructions();
        int codeUnits = 0;
        List<Integer> returnIndexes = new ArrayList<>();
        // Registers that carry a return value must keep their type on every
        // path into the return, so the opaque predicate needs a register of
        // its own. The verifier merges the entry and return wrapper paths.
        boolean[] returned = new boolean[impl.getRegisterCount()];
        for (int i = 0; i < instructions.size(); i++) {
            BuilderInstruction instruction = instructions.get(i);
            codeUnits += instruction.getCodeUnits();
            Opcode opcode = instruction.getOpcode();
            if (!isReturn(opcode)) continue;
            returnIndexes.add(i);
            if (opcode == Opcode.RETURN_VOID) continue;
            int reg = ((com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction)
                    instruction).getRegisterA();
            returned[reg] = true;
            if (opcode == Opcode.RETURN_WIDE && reg + 1 < returned.length) {
                returned[reg + 1] = true;
            }
        }
        int scratch = -1;
        for (int i = locals - 1; i >= 0; i--) {
            if (!returned[i]) {
                scratch = i;
                break;
            }
        }
        // const/16 and if-eqz take an 8-bit register operand.
        if (scratch < 0 || scratch > 255) return new MethodRewrite(method, false);

        int added = 5 * (returnIndexes.size() + 1);
        if (codeUnits + added > DEX_METHOD_CODE_UNITS_LIMIT) {
            return new MethodRewrite(method, false);
        }

        // Insert returns from the end so earlier indexes stay valid. The
        // taken branch lands directly on the return; the fall-through runs one
        // unreachable nop. No live register is clobbered on the taken path.
        for (int r = returnIndexes.size() - 1; r >= 0; r--) {
            int at = returnIndexes.get(r);
            com.android.tools.smali.dexlib2.builder.Label target =
                    mutable.newLabelForIndex(at);
            mutable.addInstruction(at, new BuilderInstruction21s(Opcode.CONST_16, scratch, 0));
            mutable.addInstruction(at + 1,
                    new BuilderInstruction21t(Opcode.IF_EQZ, scratch, target));
            mutable.addInstruction(at + 2, new BuilderInstruction10x(Opcode.NOP));
        }

        com.android.tools.smali.dexlib2.builder.Label entry =
                mutable.newLabelForIndex(0);
        mutable.addInstruction(0, new BuilderInstruction21s(Opcode.CONST_16, scratch, 0));
        mutable.addInstruction(1, new BuilderInstruction21t(Opcode.IF_EQZ, scratch, entry));
        mutable.addInstruction(2, new BuilderInstruction10x(Opcode.NOP));

        // getInstructions settles goto widening; retain the original method if
        // a 16-bit conditional branch cannot reach its target any more.
        for (BuilderInstruction instruction : mutable.getInstructions()) {
            if (instruction instanceof BuilderOffsetInstruction branch
                    && instruction.getCodeUnits() == 2) {
                long offset = (long) branch.getTarget().getCodeAddress()
                        - branch.getLocation().getCodeAddress();
                if (offset < Short.MIN_VALUE || offset > Short.MAX_VALUE) {
                    return new MethodRewrite(method, false);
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
        return new MethodRewrite(rewritten, true);
    }

    /** Registers occupied by parameters, including {@code this} for instance methods. */
    private static int parameterRegisters(Method method) {
        int count = 0;
        for (com.android.tools.smali.dexlib2.iface.MethodParameter parameter
                : method.getParameters()) {
            String type = parameter.getType();
            char first = type.charAt(0);
            count += (first == 'J' || first == 'D') ? 2 : 1;
        }
        boolean isStatic = (method.getAccessFlags()
                & com.android.tools.smali.dexlib2.AccessFlags.STATIC.getValue()) != 0;
        if (!isStatic) count++;
        return count;
    }

    private static boolean isReturn(Opcode opcode) {
        return opcode == Opcode.RETURN_VOID
                || opcode == Opcode.RETURN
                || opcode == Opcode.RETURN_WIDE
                || opcode == Opcode.RETURN_OBJECT;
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

    private static List<String> dexEntries(File apk) throws IOException {
        List<String> entries = new ArrayList<>();
        try (ZipFile zip = new ZipFile(apk)) {
            for (FileHeader header : zip.getFileHeaders()) {
                String name = header.getFileName();
                if (DEX_ENTRY.matcher(name).matches()) entries.add(name);
            }
        }
        entries.sort(Comparator.comparingInt(DexControlFlowObfuscator::dexOrder));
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
}
