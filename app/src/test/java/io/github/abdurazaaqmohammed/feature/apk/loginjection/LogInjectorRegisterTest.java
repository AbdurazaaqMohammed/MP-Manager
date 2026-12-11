package io.github.abdurazaaqmohammed.feature.apk.loginjection;

import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.builder.BuilderOffsetInstruction;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.OffsetInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.dexlib2.immutable.ImmutableAnnotation;
import com.android.tools.smali.dexlib2.immutable.ImmutableAnnotationElement;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference;
import com.android.tools.smali.dexlib2.immutable.value.ImmutableArrayEncodedValue;
import com.android.tools.smali.dexlib2.immutable.value.ImmutableStringEncodedValue;
import com.android.tools.smali.dexlib2.writer.builder.DexBuilder;
import com.android.tools.smali.dexlib2.writer.io.MemoryDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.android.tools.smali.smali.smaliFlexLexer;
import com.android.tools.smali.smali.smaliParser;
import com.android.tools.smali.smali.smaliTreeWalker;
import com.android.tools.smali.util.ExceptionWithContext;

import org.antlr.runtime.CommonTokenStream;
import org.antlr.runtime.tree.CommonTreeNodeStream;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import io.github.abdurazaaqmohammed.feature.apk.FastDexPatch;

/** Assembles the real patchClass output, including methods rejected by its safety checks. */
public class LogInjectorRegisterTest {
    private static final int API = 28;

    @Rule
    public TemporaryFolder temporary = new TemporaryFolder();

    @Test
    public void entryAndAllReturnKindsStopAtByteDestinationLimit() throws Exception {
        Fixture fixture = patch("EntryExitBoundaries", new LogInjector.Options());
        assertEquals(3, fixture.patch.methods());
        assertEquals(3, fixture.patch.returns());
        assertEquals(3, fixture.patch.skipped().size());
        for (String name : List.of("fits", "wide", "object")) {
            Method method = method(fixture.after, name);
            assertEquals(256, method.getImplementation().getRegisterCount());
            assertEquals(255, maxStringDestination(method));
            List<Instruction> instructions = instructions(method);
            assertEquals(0, ((OneRegisterInstruction) instructions.get(instructions.size() - 1))
                    .getRegisterA());
            assertEquals(2, helperCalls(method));
        }
        assertSkipped(fixture, "tooHigh", "exceed v255");
        assertSkipped(fixture, "entryOnlyFits", "exceed v255");
        assertSkipped(fixture, "entryOnlyTooHigh", "exceed v255");
    }

    @Test
    public void entryOnlyKeepsLastLegalConstantDestination() throws Exception {
        LogInjector.Options options = new LogInjector.Options();
        options.logExit = false;
        Fixture fixture = patch("EntryExitBoundaries", options);
        assertEquals(5, fixture.patch.methods());
        assertEquals(0, fixture.patch.returns());
        assertEquals(1, fixture.patch.skipped().size());
        Method fits = method(fixture.after, "entryOnlyFits");
        assertEquals(256, fits.getImplementation().getRegisterCount());
        assertEquals(255, maxStringDestination(fits));
        assertEquals(1, helperCalls(fits));
        assertSkipped(fixture, "entryOnlyTooHigh", "exceed v255");
    }

    @Test
    public void exitOnlyKeepsLastLegalConstantDestination() throws Exception {
        LogInjector.Options options = new LogInjector.Options();
        options.logEntry = false;
        Fixture fixture = patch("EntryExitBoundaries", options);
        assertEquals(0, fixture.patch.methods());
        assertEquals(5, fixture.patch.returns());
        assertEquals(1, fixture.patch.skipped().size());
        assertEquals(255, maxStringDestination(method(fixture.after, "entryOnlyFits")));
        assertSkipped(fixture, "entryOnlyTooHigh", "exceed v255");
    }

    @Test
    public void allTypedFieldCopiesCanStartAtV255IncludingWideHighWordV256() throws Exception {
        LogInjector.Options options = fields();
        options.logEntry = false;
        options.logExit = false;
        Fixture fixture = patch("FieldBoundaries", options);
        assertEquals(0, fixture.patch.methods());
        assertEquals(14, fixture.patch.fields());
        assertEquals(2, fixture.patch.skipped().size());
        String[] names = {"ints", "longs", "floats", "doubles", "objects"};
        String[] helpers = {"i", "j", "f", "x", "l"};
        Opcode[] copies = {Opcode.MOVE_FROM16, Opcode.MOVE_WIDE_FROM16, Opcode.MOVE_FROM16,
                Opcode.MOVE_WIDE_FROM16, Opcode.MOVE_OBJECT_FROM16};
        for (int i = 0; i < names.length; i++) {
            Method method = method(fixture.after, names[i]);
            assertEquals(257, method.getImplementation().getRegisterCount());
            List<Instruction> instructions = instructions(method);
            assertEquals(copies[i], instructions.get(3).getOpcode());
            assertEquals(255, ((TwoRegisterInstruction) instructions.get(3)).getRegisterA());
            assertEquals(0, ((TwoRegisterInstruction) instructions.get(3)).getRegisterB());
            assertEquals(helpers[i], invokedName(instructions.get(4)));
            RegisterRangeInstruction invoke = (RegisterRangeInstruction) instructions.get(4);
            assertEquals(253, invoke.getStartRegister());
            assertEquals(i == 1 || i == 3 ? 4 : 3, invoke.getRegisterCount());
            assertEquals(2, helperCalls(method));
        }
        assertSkipped(fixture, "tooHigh", "exceed v255");
        assertSkipped(fixture, "dexCountTooHigh", "exceed 65535");
    }

    @Test
    public void entryExitAndFieldScratchWindowsAreCheckedTogether() throws Exception {
        Fixture fixture = patch("FieldBoundaries", fields());
        assertEquals(1, fixture.patch.methods());
        assertEquals(1, fixture.patch.returns());
        assertEquals(2, fixture.patch.fields());
        assertEquals(8, fixture.patch.skipped().size());
        Method method = method(fixture.after, "combinedFits");
        assertEquals(257, method.getImplementation().getRegisterCount());
        assertEquals(254, maxStringDestination(method));
        assertEquals(4, helperCalls(method));
        assertTrue(instructions(method).stream().anyMatch(instruction ->
                instruction.getOpcode() == Opcode.MOVE_WIDE_FROM16
                        && ((TwoRegisterInstruction) instruction).getRegisterA() == 255));
        assertSkipped(fixture, "combinedTooHigh", "exceed v255");
    }

    @Test
    public void preservesParameterEncodingAndRejectsExplicitAliasesAndMixedRanges() throws Exception {
        Fixture fixture = patch("ParameterBoundaries", new LogInjector.Options());
        assertEquals(11, fixture.patch.methods());
        assertEquals(11, fixture.patch.returns());
        assertEquals(9, fixture.patch.skipped().size());
        Method invoke = method(fixture.after, "invokeFits");
        assertEquals(15, ((FiveRegisterInstruction) instruction(invoke, Opcode.INVOKE_VIRTUAL))
                .getRegisterC());
        assertEquals(15, ((OneRegisterInstruction) instruction(
                method(fixture.after, "const4Fits"), Opcode.CONST_4)).getRegisterA());
        for (String name : List.of("invokeTooHigh", "const4TooHigh", "byteReturnTooHigh",
                "wideParametersTooHigh")) {
            assertSkipped(fixture, name, "exceed v15");
        }
        for (String name : List.of("explicitAlias", "explicitWideAlias", "implicitWideAlias")) {
            assertSkipped(fixture, name, "aliases the original parameter window");
        }
        assertSkipped(fixture, "mixedRange", "crosses the locals/parameters boundary");
        assertSkipped(fixture, "registers", ".registers directive");
        assertEquals(5, ((RegisterRangeInstruction) invokeNamed(method(fixture.after,
                "parameterRange"), "pair")).getStartRegister());
        assertEquals(0, ((RegisterRangeInstruction) invokeNamed(method(fixture.after,
                "localRange"), "pair")).getStartRegister());
        assertEquals(16, method(fixture.after, "wideParameters").getImplementation().getRegisterCount());
        assertEquals(16, method(fixture.after, "arrayParameters").getImplementation().getRegisterCount());
        assertEquals(2, helperCalls(method(fixture.after, "stringsAreNotRegisters")));
        assertEquals(2, helperCalls(method(fixture.after, "nestedMetadata")));
        assertEquals(Opcode.CONST_STRING_JUMBO,
                instructions(method(fixture.after, "nestedMetadata")).get(0).getOpcode());
    }

    @Test
    public void instanceFieldParameterFitsV15OrWholeMethodIsSkipped() throws Exception {
        Fixture fixture = patch("ParameterBoundaries", fields());
        assertEquals(10, fixture.patch.methods());
        assertEquals(2, fixture.patch.fields());
        assertEquals(10, fixture.patch.skipped().size());
        Method fits = method(fixture.after, "fieldFits");
        assertEquals(15, ((TwoRegisterInstruction) instruction(fits, Opcode.IGET)).getRegisterB());
        assertEquals(15, ((TwoRegisterInstruction) instruction(fits, Opcode.IPUT)).getRegisterB());
        assertSkipped(fixture, "fieldTooHigh", "exceed v15");
    }

    @Test
    public void constructorsUseP0InitializationAndRespectParameterBoundary() throws Exception {
        Fixture fixture = patch("ConstructorBoundaries", new LogInjector.Options());
        assertEquals(3, fixture.patch.methods());
        assertEquals(3, fixture.patch.returns());
        assertEquals(5, fixture.patch.skipped().size());
        Method fits = constructor(fixture.after, "");
        assertEquals(15, ((FiveRegisterInstruction) instructions(fits).get(0)).getRegisterC());
        assertEquals(Opcode.CONST_STRING_JUMBO, instructions(fits).get(1).getOpcode());
        assertEquals(Opcode.CONST_STRING_JUMBO,
                instructions(constructor(fixture.after, "B")).get(1).getOpcode());
        assertSkipped(fixture, constructor(fixture.after, "I"), "exceed v15");
        assertSkipped(fixture, constructor(fixture.after, "F"), "one direct p0");
        assertSkipped(fixture, constructor(fixture.after, "Z"), "one direct p0");
        assertSkipped(fixture, constructor(fixture.after, "J"), "this use/alias before direct initialization");
        assertSkipped(fixture, constructor(fixture.after, "S"), "this use/alias before direct initialization");
        List<Instruction> instructions = instructions(constructor(fixture.after, "Ljava/lang/String;"));
        assertEquals(Opcode.INVOKE_DIRECT, instructions.get(1).getOpcode());
        assertEquals(Opcode.INVOKE_DIRECT_RANGE, instructions.get(2).getOpcode());
        assertEquals(Opcode.CONST_STRING_JUMBO, instructions.get(3).getOpcode());
        assertEquals(Opcode.NEW_INSTANCE, instructions.get(6).getOpcode());
    }

    @Test
    public void constructorFieldLoggingRunsAfterInitializationOrSkipsWholeMethod() throws Exception {
        Fixture fixture = patch("ConstructorBoundaries", fields());
        assertEquals(3, fixture.patch.methods());
        assertEquals(3, fixture.patch.returns());
        assertEquals(2, fixture.patch.fields());
        assertEquals(5, fixture.patch.skipped().size());
        Method constructor = constructor(fixture.after, "Ljava/lang/String;");
        List<Instruction> instructions = instructions(constructor);
        assertEquals(Opcode.INVOKE_DIRECT_RANGE, instructions.get(2).getOpcode());
        assertEquals(Opcode.CONST_STRING_JUMBO, instructions.get(3).getOpcode());
        assertEquals(4, helperCalls(constructor));
        assertSkipped(fixture, constructor(fixture.after, "J"), "before this is initialized");
        assertSkipped(fixture, constructor(fixture.after, "S"), "this use/alias before direct initialization");
    }

    @Test
    public void apkPipelineReportsSafetySkipsWhileKeepingSupportedMethods() throws Exception {
        String source = resource("EntryExitBoundaries");
        File apk = temporary.newFile("boundaries.apk");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(apk.toPath()))) {
            zip.putNextEntry(new ZipEntry("classes.dex"));
            zip.write(assemble(source));
            zip.closeEntry();
        }
        LogInjector.Result result = LogInjector.inject(apk, new File(temporary.getRoot(), "work"),
                new LogInjector.Options(), null);
        assertTrue(result.apk.isFile());
        assertEquals(3, result.methodsPatched);
        assertEquals(3, result.returnSites);
        assertEquals(3, result.methodsSkipped);
    }

    @Test
    public void allUnsupportedMethodsReportCountWithoutWritingAnApk() throws Exception {
        String source = ".class public Lcom/example/Unsupported;\n.super Ljava/lang/Object;\n"
                + ".method public static run()V\n    .locals 253\n    return-void\n.end method\n";
        File apk = temporary.newFile("unsupported.apk");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(apk.toPath()))) {
            zip.putNextEntry(new ZipEntry("classes.dex"));
            zip.write(assemble(source));
            zip.closeEntry();
        }
        IOException failure = null;
        try {
            LogInjector.inject(apk, new File(temporary.getRoot(), "work"),
                    new LogInjector.Options(), null);
        } catch (IOException expected) {
            failure = expected;
        }
        assertNotNull("all unsupported methods must be rejected", failure);
        assertTrue(failure.getMessage(), failure.getMessage().contains("1 methods skipped"));
        assertTrue("no output APK may be written",
                !new File(temporary.getRoot(), "unsupported_logged.apk").exists());
    }

    @Test
    public void conditionalGrowthSkipsWholeMethodsAndSerializesSupportedNeighbors() throws Exception {
        Fixture fixture = patchSource("BranchBoundaries", branchFixture(), new LogInjector.Options());
        assertEquals(2, fixture.patch.methods());
        assertEquals(3, fixture.patch.returns());
        assertEquals(2, fixture.patch.skipped().size());
        assertEquals(2, fixture.patch.touchedMethods());
        assertSkipped(fixture, "forward", "signed 16-bit offset");
        assertSkipped(fixture, "backward", "signed 16-bit offset");
        assertEquals(32767, branchOffset(method(fixture.after, "forward")));
        assertEquals(-32768, branchOffset(method(fixture.after, "backward")));
        assertEquals(32767, branchOffset(method(fixture.after, "fits")));
        assertEquals(3, helperCalls(method(fixture.after, "fits")));
        assertEquals(2, helperCalls(method(fixture.after, "neighbor")));
    }

    @Test
    public void entryOnlyDoesNotRejectAnUnchangedMaximumConditionalSpan() throws Exception {
        LogInjector.Options options = new LogInjector.Options();
        options.logExit = false;
        Fixture fixture = patchSource("BranchEntry", branchFixture(), options);
        assertEquals(4, fixture.patch.methods());
        assertEquals(0, fixture.patch.skipped().size());
        assertEquals(32767, branchOffset(method(fixture.after, "forward")));
        assertEquals(-32768, branchOffset(method(fixture.after, "backward")));
    }

    @Test
    public void apkPipelineCountsBranchSkipsAndKeepsTheirOriginalInstructions() throws Exception {
        byte[] original = assemble(branchFixture());
        File apk = temporary.newFile("branches.apk");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(apk.toPath()))) {
            zip.putNextEntry(new ZipEntry("classes.dex"));
            zip.write(original);
            zip.closeEntry();
        }
        LogInjector.Result result = LogInjector.inject(apk, new File(temporary.getRoot(), "work"),
                new LogInjector.Options(), null);
        assertEquals(2, result.methodsPatched);
        assertEquals(3, result.returnSites);
        assertEquals(2, result.methodsSkipped);
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(result.apk);
             InputStream input = zip.getInputStream(zip.getEntry("classes.dex"))) {
            DexBackedDexFile dex = new DexBackedDexFile(Opcodes.forApi(API), input.readAllBytes());
            ClassDef after = null;
            for (ClassDef candidate : dex.getClasses()) {
                if (candidate.getType().equals("Lcom/example/BranchBoundaries;")) after = candidate;
            }
            assertNotNull(after);
            for (String name : List.of("forward", "backward")) {
                Method before = method(classDef(original), name);
                Method kept = method(after, name);
                assertEquals(before.getImplementation().getRegisterCount(), kept.getImplementation().getRegisterCount());
                assertEquals(instructions(before).size(), instructions(kept).size());
                assertEquals(branchOffset(before), branchOffset(kept));
                assertEquals(0, helperCalls(kept));
            }
            assertEquals(32767, branchOffset(method(after, "fits")));
            assertEquals(2, helperCalls(method(after, "neighbor")));
        }
    }

    @Test
    public void finalMergeOverflowPreservesFirstDexAndDefersHelperAndCounters() throws Exception {
        assertSerializationFallback(true, false);
    }

    @Test
    public void finalMergeOverflowCountsExitOnlyTouchedMethods() throws Exception {
        assertSerializationFallback(false, false);
    }

    @Test
    public void miniAssemblyOverflowPreservesFirstDexAndDefersHelperAndCounters() throws Exception {
        assertSerializationFallback(true, true);
    }

    @Test
    public void miniAssemblyOverflowCountsExitOnlyTouchedMethods() throws Exception {
        assertSerializationFallback(false, true);
    }

    private void assertSerializationFallback(boolean logEntry, boolean paddingInside) throws Exception {
        byte[] first = serializationPoolFixture(logEntry, paddingInside);
        byte[] second = assemble(".class public Lcom/example/Safe;\n.super Ljava/lang/Object;\n"
                + ".method public static neighbor()V\n    .locals 0\n    return-void\n.end method\n");
        File apk = writeApk("final-pool.apk", first, second);
        byte[] inputBytes = Files.readAllBytes(apk.toPath());
        LogInjector.Options options = new LogInjector.Options();
        options.logEntry = logEntry;
        LogInjector.Result result = LogInjector.inject(apk, new File(temporary.getRoot(), "work"), options, null);
        assertEquals(1, result.dexFilesPatched);
        assertEquals(1, result.classesPatched);
        assertEquals(logEntry ? 1 : 0, result.methodsPatched);
        assertEquals(1, result.returnSites);
        assertEquals(0, result.fieldSites);
        assertEquals(2, result.methodsSkipped); // boundary preflight + touched neighbor rollback.
        assertArrayEquals(inputBytes, Files.readAllBytes(apk.toPath()));
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(result.apk)) {
            assertArrayEquals(first, zip.getInputStream(zip.getEntry("classes.dex")).readAllBytes());
            DexBackedDexFile patched = new DexBackedDexFile(Opcodes.forApi(API),
                    zip.getInputStream(zip.getEntry("classes2.dex")).readAllBytes());
            assertNotNull(findClass(patched, LogInjector.HELPER_TYPE));
            assertEquals(logEntry ? 2 : 1,
                    helperCalls(method(findClass(patched, "Lcom/example/Safe;"), "neighbor")));
        }
    }

    @Test
    public void allFinalMergeOverflowsReportSkipsWithoutCreatingAnApk() throws Exception {
        assertAllSerializationOverflows(false);
    }

    @Test
    public void allMiniAssemblyOverflowsReportSkipsWithoutCreatingAnApk() throws Exception {
        assertAllSerializationOverflows(true);
    }

    private void assertAllSerializationOverflows(boolean paddingInside) throws Exception {
        File apk = writeApk("final-pool-only.apk", serializationPoolFixture(true, paddingInside));
        byte[] inputBytes = Files.readAllBytes(apk.toPath());
        File existingOutput = temporary.newFile("final-pool-only_logged.apk");
        byte[] sentinel = {7, 8, 9};
        Files.write(existingOutput.toPath(), sentinel);
        IOException failure = assertThrows(IOException.class, () -> LogInjector.inject(apk,
                new File(temporary.getRoot(), "work"), new LogInjector.Options(), null));
        assertTrue(failure.getMessage(), failure.getMessage().contains("No methods were eligible"));
        assertTrue(failure.getMessage(), failure.getMessage().contains("2 methods skipped"));
        assertArrayEquals(sentinel, Files.readAllBytes(existingOutput.toPath()));
        assertArrayEquals(inputBytes, Files.readAllBytes(apk.toPath()));
        assertEquals(2, temporary.getRoot().listFiles((dir, name) -> name.endsWith(".apk")).length);
    }

    /** Padding in the selected class overflows mini assembly; library padding overflows only merge. */
    private byte[] serializationPoolFixture(boolean logEntry, boolean paddingInside) throws Exception {
        String literal = logEntry ? "->neighbor() " : "->neighbor() exit!";
        String source = ".class public Lcom/example/FinalPool;\n.super Ljava/lang/Object;\n"
                + ".method public static boundary()V\n    .locals 256\n    const/4 v0, 0x0\n"
                + "    if-eqz v0, :far\n    const-string v0, \"" + literal + "\"\n"
                + "    nop\n".repeat(32763) + "    :far\n    return-void\n.end method\n"
                + ".method public static neighbor()V\n    .locals 0\n    return-void\n.end method\n";
        ClassDef selected = classDef(assemble(source));
        if (paddingInside) selected = withPaddingAnnotation(selected, List.of());
        DexPool pool = new DexPool(Opcodes.forApi(API));
        pool.internClass(selected);
        if (!paddingInside) pool.internClass(paddingClass(List.of()));
        int below = (int) pool.stringSection.getItems().stream()
                .filter(item -> item.getKey().compareTo(literal) < 0).count();
        List<ImmutableStringEncodedValue> padding = new ArrayList<>();
        for (int i = below; i < 65535; i++) padding.add(new ImmutableStringEncodedValue("!pad" + i));
        ClassDef library = paddingClass(padding);
        if (paddingInside) selected = withPaddingAnnotation(selected, padding);
        pool = new DexPool(Opcodes.forApi(API));
        pool.internClass(selected);
        if (!paddingInside) pool.internClass(library);
        MemoryDataStore store = new MemoryDataStore();
        pool.writeTo(store);
        byte[] original = Arrays.copyOf(store.getData(), store.getSize());
        assertEquals(65535, pool.stringSection.getItemIndex(new ImmutableStringReference(literal)));
        DexBackedDexFile dex = new DexBackedDexFile(Opcodes.forApi(API), original);
        Method boundary = method(findClass(dex, "Lcom/example/FinalPool;"), "boundary");
        assertEquals(32767, branchOffset(boundary));
        assertNotNull(instruction(boundary, Opcode.CONST_STRING));

        File patchDir = temporary.newFolder("pool-" + logEntry);
        File smali = FastDexPatch.disassembleClasses(dex, Set.of(selected.getType()), patchDir,
                FastDexPatch.defaultBaksmaliOptions(), null).get(selected.getType());
        LogInjector.Options options = new LogInjector.Options();
        options.logEntry = logEntry;
        LogInjector.Patch patch = LogInjector.patchClass(smali, options);
        assertEquals(logEntry ? 1 : 0, patch.methods());
        assertEquals(1, patch.touchedMethods());
        assertEquals(1, patch.skipped().size());
        if (paddingInside) {
            // Exercise the actual Smali/FastDexPatch wrapper, including its cause and stack frames.
            ExceptionWithContext failure = assertThrows(ExceptionWithContext.class,
                    () -> FastDexPatch.assembleMiniDex(patchDir, API, null));
            assertSigned16SerializationFailure(failure);
            assertTrue(Arrays.stream(failure.getStackTrace()).anyMatch(frame ->
                    frame.getClassName().equals(FastDexPatch.class.getName())
                            && frame.getMethodName().equals("assembleMiniDex")));
            return original;
        }
        // Real patched mini DEX assembly succeeds; only its merge with library padding fails.
        File mini = FastDexPatch.assembleMiniDex(patchDir, API, null);
        byte[] miniBytes = Files.readAllBytes(mini.toPath());
        RuntimeException failure = assertThrows(RuntimeException.class,
                () -> FastDexPatch.mergeDex(dex, mini, API));
        assertSigned16SerializationFailure(failure);
        DexPool candidate = new DexPool(Opcodes.forApi(API));
        candidate.internClass(classDef(miniBytes));
        candidate.internClass(library);
        assertThrows(RuntimeException.class, () -> candidate.writeTo(new MemoryDataStore()));
        assertEquals(65536, candidate.stringSection.getItemIndex(new ImmutableStringReference(literal)));
        return original;
    }

    private static ClassDef withPaddingAnnotation(ClassDef selected,
                                                 List<ImmutableStringEncodedValue> padding) {
        return new ImmutableClassDef(selected.getType(), selected.getAccessFlags(), selected.getSuperclass(),
                selected.getInterfaces(), selected.getSourceFile(), paddingClass(padding).getAnnotations(),
                selected.getFields(), selected.getMethods());
    }

    private static ClassDef paddingClass(List<ImmutableStringEncodedValue> padding) {
        ImmutableAnnotation annotation = new ImmutableAnnotation(1, "Landroid/PoolPadding;",
                List.of(new ImmutableAnnotationElement("value", new ImmutableArrayEncodedValue(padding))));
        return new ImmutableClassDef("Landroid/PoolPadding;", 1, "Ljava/lang/Object;",
                null, null, List.of(annotation), null, null);
    }

    private static void assertSigned16SerializationFailure(RuntimeException failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof ExceptionWithContext && cause.getMessage() != null
                    && cause.getMessage().contains("Invalid instruction offset: 32768.")
                    && cause.getMessage().contains("Offset must be in [-32768, 32767]")
                    && Arrays.stream(cause.getStackTrace()).anyMatch(frame ->
                            frame.getClassName().equals(BuilderOffsetInstruction.class.getName())
                                    && frame.getMethodName().equals("getCodeOffset"))) return;
        }
        throw new AssertionError("Expected jumbo promotion to overflow IF by one unit", failure);
    }

    private File writeApk(String name, byte[]... dexFiles) throws IOException {
        File apk = temporary.newFile(name);
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(apk.toPath()))) {
            for (int i = 0; i < dexFiles.length; i++) {
                zip.putNextEntry(new ZipEntry(i == 0 ? "classes.dex" : "classes" + (i + 1) + ".dex"));
                zip.write(dexFiles[i]);
                zip.closeEntry();
            }
        }
        return apk;
    }

    private static ClassDef findClass(DexBackedDexFile dex, String type) {
        for (ClassDef classDef : dex.getClasses()) if (classDef.getType().equals(type)) return classDef;
        throw new AssertionError("Missing " + type);
    }

    private static String branchFixture() {
        return ".class public Lcom/example/BranchBoundaries;\n.super Ljava/lang/Object;\n"
                + ".method public static forward(I)V\n    .locals 1\n"
                + "    if-eqz p0, :far\n    return-void\n" + "    nop\n".repeat(32764)
                + "    :far\n    return-void\n.end method\n"
                + ".method public static backward(I)V\n    .locals 1\n"
                + "    :near\n    if-eqz p0, :done\n    return-void\n    :done\n"
                + "    nop\n".repeat(32765)
                + "    if-nez p0, :near\n    return-void\n.end method\n"
                + ".method public static fits(I)V\n    .locals 1\n"
                + "    if-eqz p0, :far\n    return-void\n" + "    nop\n".repeat(32755)
                + "    :far\n    return-void\n.end method\n"
                + ".method public static neighbor()V\n    .locals 0\n    return-void\n.end method\n";
    }

    private static int branchOffset(Method method) {
        int offset = 0;
        for (Instruction instruction : method.getImplementation().getInstructions()) {
            if (instruction.getOpcode().name.startsWith("if-")) {
                offset = ((OffsetInstruction) instruction).getCodeOffset();
            }
        }
        return offset;
    }

    private Fixture patch(String name, LogInjector.Options options) throws Exception {
        return patchSource(name, resource(name), options);
    }

    private Fixture patchSource(String name, String source, LogInjector.Options options) throws Exception {
        ClassDef before = classDef(assemble(source));
        File file = temporary.newFile(name + ".smali");
        Files.write(file.toPath(), source.getBytes(StandardCharsets.UTF_8));
        LogInjector.Patch patch = LogInjector.patchClass(file, options);
        String output = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        return new Fixture(before, classDef(assemble(output)), patch, source, output);
    }

    /** Mirrors the vendored Smali.assemble lexer/parser/tree-walker, then serializes real DEX. */
    private static byte[] assemble(String source) throws Exception {
        smaliFlexLexer lexer = new smaliFlexLexer(new StringReader(source), API);
        CommonTokenStream tokens = new CommonTokenStream(lexer);
        smaliParser parser = new smaliParser(tokens);
        parser.setApiLevel(API);
        smaliParser.smali_file_return parsed = parser.smali_file();
        assertEquals("fixture lexer errors", 0, lexer.getNumberOfSyntaxErrors());
        assertEquals("fixture parser errors", 0, parser.getNumberOfSyntaxErrors());
        CommonTreeNodeStream tree = new CommonTreeNodeStream(parsed.getTree());
        tree.setTokenStream(tokens);
        DexBuilder builder = new DexBuilder(Opcodes.forApi(API));
        smaliTreeWalker walker = new smaliTreeWalker(tree);
        walker.setApiLevel(API);
        walker.setDexBuilder(builder);
        walker.smali_file();
        assertEquals("fixture register/instruction encoding errors", 0, walker.getNumberOfSyntaxErrors());
        MemoryDataStore store = new MemoryDataStore();
        builder.writeTo(store);
        return store.getData();
    }

    private static String resource(String name) throws Exception {
        try (InputStream input = LogInjectorRegisterTest.class.getResourceAsStream(
                "/loginjection/" + name + ".smali")) {
            assertNotNull(name, input);
            java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            return new String(output.toByteArray(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        }
    }

    private static LogInjector.Options fields() {
        LogInjector.Options options = new LogInjector.Options();
        options.logFieldReads = true;
        options.logFieldWrites = true;
        return options;
    }

    private static ClassDef classDef(byte[] bytes) {
        return new DexBackedDexFile(Opcodes.forApi(API), bytes).getClasses().iterator().next();
    }

    private static Method method(ClassDef classDef, String name) {
        for (Method method : classDef.getMethods()) if (name.equals(method.getName())) return method;
        throw new AssertionError("Missing method " + name);
    }

    private static Method constructor(ClassDef classDef, String parameters) {
        for (Method method : classDef.getMethods()) {
            if (signature(method).equals("<init>(" + parameters + ")V")) return method;
        }
        throw new AssertionError("Missing constructor " + parameters);
    }

    private static String signature(Method method) {
        StringBuilder signature = new StringBuilder(method.getName()).append('(');
        for (CharSequence type : method.getParameterTypes()) signature.append(type);
        return signature.append(')').append(method.getReturnType()).toString();
    }

    private static void assertSkipped(Fixture fixture, String name, String reason) {
        assertSkipped(fixture, method(fixture.after, name), reason);
    }

    private static void assertSkipped(Fixture fixture, Method method, String reason) {
        String signature = signature(method);
        assertTrue(signature + ": " + fixture.patch.skipped(), fixture.patch.skipped().stream()
                .anyMatch(skipped -> skipped.startsWith(signature + ": ") && skipped.contains(reason)));
        assertEquals(methodText(fixture.source, signature), methodText(fixture.output, signature));
        Method original = null;
        for (Method candidate : fixture.before.getMethods()) {
            if (signature(candidate).equals(signature)) original = candidate;
        }
        assertNotNull(original);
        assertEquals(original.getImplementation().getRegisterCount(), method.getImplementation().getRegisterCount());
        assertEquals(instructions(original).size(), instructions(method).size());
        assertEquals(0, helperCalls(method));
    }

    private static String methodText(String source, String signature) {
        int signatureAt = source.indexOf(" " + signature + "\n");
        assertTrue(signature, signatureAt >= 0);
        int start = source.lastIndexOf(".method ", signatureAt);
        int end = source.indexOf(".end method", signatureAt) + ".end method".length();
        return source.substring(start, end);
    }

    private static List<Instruction> instructions(Method method) {
        List<Instruction> result = new ArrayList<>();
        for (Instruction instruction : method.getImplementation().getInstructions()) result.add(instruction);
        return result;
    }

    private static Instruction instruction(Method method, Opcode opcode) {
        for (Instruction instruction : instructions(method)) if (instruction.getOpcode() == opcode) return instruction;
        throw new AssertionError("Missing " + opcode + " in " + signature(method));
    }

    private static String invokedName(Instruction instruction) {
        return ((MethodReference) ((ReferenceInstruction) instruction).getReference()).getName();
    }

    private static Instruction invokeNamed(Method method, String name) {
        for (Instruction instruction : instructions(method)) {
            if (!(instruction instanceof ReferenceInstruction)) continue;
            Object reference = ((ReferenceInstruction) instruction).getReference();
            if (reference instanceof MethodReference
                    && name.equals(((MethodReference) reference).getName())) return instruction;
        }
        throw new AssertionError("Missing invocation " + name + " in " + signature(method));
    }

    private static int helperCalls(Method method) {
        int calls = 0;
        for (Instruction instruction : instructions(method)) {
            if (!(instruction instanceof ReferenceInstruction)) continue;
            Object reference = ((ReferenceInstruction) instruction).getReference();
            if (reference instanceof MethodReference
                    && LogInjector.HELPER_TYPE.equals(((MethodReference) reference).getDefiningClass())) calls++;
        }
        return calls;
    }

    private static int maxStringDestination(Method method) {
        int max = -1;
        for (Instruction instruction : instructions(method)) {
            if (instruction.getOpcode() == Opcode.CONST_STRING_JUMBO) {
                max = Math.max(max, ((OneRegisterInstruction) instruction).getRegisterA());
            }
        }
        return max;
    }

    private record Fixture(ClassDef before, ClassDef after, LogInjector.Patch patch,
                           String source, String output) {
    }
}
