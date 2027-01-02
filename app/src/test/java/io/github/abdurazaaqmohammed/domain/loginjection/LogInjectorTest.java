package io.github.abdurazaaqmohammed.domain.loginjection;

import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.smali.Smali;
import com.android.tools.smali.smali.SmaliOptions;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import io.github.abdu.re.api.ReGatewayHolder;
import io.github.abdu.re.impl.ReBinder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import io.github.abdu.domain.loginjection.LogInjector;

public class LogInjectorTest {

    private File dir;

    private static final String SAMPLE_SMALI =
            ".class public Lcom/example/Sample;\n"
            + ".super Ljava/lang/Object;\n"
            + "\n"
            + ".method public constructor <init>()V\n"
            + "    .locals 0\n"
            + "\n"
            + "    invoke-direct {p0}, Ljava/lang/Object;-><init>()V\n"
            + "\n"
            + "    return-void\n"
            + ".end method\n"
            + "\n"
            + ".method public add(II)I\n"
            + "    .locals 1\n"
            + "\n"
            + "    add-int v0, p1, p2\n"
            + "\n"
            + "    return v0\n"
            + ".end method\n"
            + "\n"
            + ".method public static wide(J)V\n"
            + "    .locals 0\n"
            + "\n"
            + "    return-void\n"
            + ".end method\n"
            + "\n"
            + ".method public exceptionPath()V\n"
            + "    .locals 1\n"
            + "\n"
            + "    :try_start\n"
            + "    const/4 v0, 0x0\n"
            + "    :try_end\n"
            + "    .catch Ljava/lang/RuntimeException; {:try_start .. :try_end} :handler\n"
            + "\n"
            + "    return-void\n"
            + "\n"
            + "    :handler\n"
            + "    return-void\n"
            + ".end method\n";

    @Before
    public void setUp() throws Exception {
        dir = Files.createTempDirectory("loginject-test").toFile();
        ReGatewayHolder.bind(ReBinder.newGateway());
    }

    @After
    public void tearDown() {
        deleteTree(dir);
    }

    @Test
    public void scanCountsInjectableMethods() throws Exception {
        File apk = buildFixtureApk();
        LogInjector.ScanResult scan = LogInjector.scan(apk, new LogInjector.Options());
        assertEquals(1, scan.dexFiles);
        assertEquals(2, scan.classes);
        assertEquals(5, scan.methods);
    }

    @Test
    public void injectWithReusedScanMatchesFreshInject() throws Exception {
        File apk = buildFixtureApk();
        LogInjector.ScanResult scan = LogInjector.scan(apk, new LogInjector.Options());
        assertTrue(scan.descriptorsByEntry.get("classes.dex").contains("Lcom/example/Sample;"));

        LogInjector.Result reused = LogInjector.inject(apk, new File(dir, "work-reused"),
                new LogInjector.Options(), null, scan);
        assertEquals(2, reused.classesPatched);
        assertEquals(5, reused.methodsPatched);

        // Changed selection options must not reuse the stale scan selection.
        LogInjector.Options noConstructors = new LogInjector.Options();
        noConstructors.includeConstructors = false;
        LogInjector.Result fresh = LogInjector.inject(apk, new File(dir, "work-fresh"),
                noConstructors, null, scan);
        assertTrue(fresh.methodsPatched < reused.methodsPatched);
    }

    @Test
    public void injectsEntryLoggingWithParametersAndConstructorAfterSuper() throws Exception {
        File apk = buildFixtureApk();
        File work = new File(dir, "work");
        LogInjector.Result result = LogInjector.inject(apk, work, new LogInjector.Options(), null);

        assertNotNull(result.apk);
        assertTrue(result.apk.isFile());
        assertEquals(1, result.dexFilesPatched);
        assertEquals(2, result.classesPatched);
        assertEquals(5, result.methodsPatched);

        DexBackedDexFile dex = readClassesDex(result.apk);
        ClassDef sample = findClass(dex, "Lcom/example/Sample;");
        assertNotNull(sample);
        assertNotNull(findClass(dex, LogInjector.HELPER_TYPE));

        Method add = findMethod(sample, "add");
        assertNotNull(add);
        MethodImplementation addImpl = add.getImplementation();
        assertNotNull(addImpl);
        List<Instruction> addInsns = new ArrayList<>();
        for (Instruction instruction : addImpl.getInstructions()) addInsns.add(instruction);
        assertEquals("injection goes before original body", Opcode.CONST_STRING_JUMBO,
                addInsns.get(0).getOpcode());
        assertEquals(Opcode.CONST_STRING_JUMBO, addInsns.get(1).getOpcode());
        assertEquals(Opcode.INVOKE_STATIC, addInsns.get(2).getOpcode());
        assertEquals(LogInjector.HELPER_TYPE + "->d(Ljava/lang/String;Ljava/lang/String;)V",
                ((MethodReference) ((ReferenceInstruction) addInsns.get(2)).getReference())
                        .getDefiningClass() + "->d(Ljava/lang/String;Ljava/lang/String;)V");
        assertEquals(Opcode.ADD_INT, addInsns.get(3).getOpcode());

        Method constructor = findMethod(sample, "<init>");
        assertNotNull(constructor);
        List<Instruction> ctorInsns = new ArrayList<>();
        for (Instruction instruction : constructor.getImplementation().getInstructions()) {
            ctorInsns.add(instruction);
        }
        assertEquals(Opcode.INVOKE_DIRECT, ctorInsns.get(0).getOpcode());
        assertEquals(Opcode.CONST_STRING_JUMBO, ctorInsns.get(1).getOpcode());
        assertEquals(Opcode.INVOKE_STATIC, ctorInsns.get(3).getOpcode());

        Method exceptionPath = findMethod(sample, "exceptionPath");
        assertNotNull(exceptionPath);
        assertTrue(exceptionPath.getImplementation().getTryBlocks().size() > 0);
        assertEquals(Opcode.CONST_STRING_JUMBO,
                firstInstruction(exceptionPath.getImplementation()).getOpcode());
    }

    @Test
    public void scanHonorsConstructorFilter() throws Exception {
        File apk = buildFixtureApk();
        LogInjector.Options options = new LogInjector.Options();
        options.includeConstructors = false;
        LogInjector.ScanResult scan = LogInjector.scan(apk, options);
        assertEquals(4, scan.methods);
    }

    @Test(expected = IOException.class)
    public void secondRunRefusesAlreadyInjectedApk() throws Exception {
        File apk = buildFixtureApk();
        File work = new File(dir, "work");
        LogInjector.Result first = LogInjector.inject(apk, work, new LogInjector.Options(), null);
        LogInjector.inject(first.apk, new File(dir, "work2"), new LogInjector.Options(), null);
    }

    /**
     * Regression: baksmali emits annotated parameters as
     * {@code .param pN} + nested {@code .annotation} block + {@code .end param};
     * the injection anchor must land after the whole block, not after the
     * {@code .param} line (injection inside the block fails assembly and the
     * whole run aborts). Mirrors the shape in DexParamAnnotationRegressionTest.
     */
    @Test
    public void injectsIntoMethodsWithAnnotatedAndPlainParameters() throws Exception {
        File apk = buildAnnotatedFixtureApk();
        LogInjector.ScanResult scan = LogInjector.scan(apk, new LogInjector.Options());
        assertEquals(1, scan.classes);
        assertEquals(2, scan.methods);

        LogInjector.Result result = LogInjector.inject(apk, new File(dir, "work"),
                new LogInjector.Options(), null);
        assertNotNull(result.apk);
        assertEquals(2, result.methodsPatched);

        DexBackedDexFile dex = readClassesDex(result.apk);
        ClassDef annotated = findClass(dex, "Lcom/example/Annotated;");
        assertNotNull(annotated);

        Method greet = findMethod(annotated, "greet");
        assertNotNull(greet);
        assertEquals(Opcode.CONST_STRING_JUMBO,
                firstInstruction(greet.getImplementation()).getOpcode());

        Method plain = findMethod(annotated, "plain");
        assertNotNull(plain);
        assertEquals(Opcode.CONST_STRING_JUMBO,
                firstInstruction(plain.getImplementation()).getOpcode());
    }

    @Test
    public void injectsExitLoggingBeforeEveryReturn() throws Exception {
        File apk = buildFixtureApk();
        LogInjector.Result result = LogInjector.inject(apk, new File(dir, "work"),
                new LogInjector.Options(), null);
        assertEquals(5, result.methodsPatched);
        assertEquals(5, result.returnSites);

        DexBackedDexFile dex = readClassesDex(result.apk);
        ClassDef sample = findClass(dex, "Lcom/example/Sample;");
        assertNotNull(sample);

        Method add = findMethod(sample, "add");
        List<Instruction> insns = instructions(add);
        assertEquals(8, insns.size());
        assertEquals(Opcode.CONST_STRING_JUMBO, insns.get(0).getOpcode());
        assertEquals(Opcode.ADD_INT, insns.get(3).getOpcode());
        assertEquals(Opcode.CONST_STRING_JUMBO, insns.get(4).getOpcode());
        assertEquals(Opcode.CONST_STRING_JUMBO, insns.get(5).getOpcode());
        assertEquals(Opcode.INVOKE_STATIC, insns.get(6).getOpcode());
        assertEquals(Opcode.RETURN, insns.get(7).getOpcode());
        assertTrue(message(insns.get(5)).contains("->add(int, int) exit"));
    }

    @Test
    public void entryOnlyOptionLeavesReturnsAlone() throws Exception {
        File apk = buildFixtureApk();
        LogInjector.Options options = new LogInjector.Options();
        options.logExit = false;
        LogInjector.Result result = LogInjector.inject(apk, new File(dir, "work"),
                options, null);
        assertEquals(0, result.returnSites);

        Method add = findMethod(findClass(readClassesDex(result.apk), "Lcom/example/Sample;"),
                "add");
        List<Instruction> insns = instructions(add);
        assertEquals(5, insns.size());
        assertEquals(Opcode.ADD_INT, insns.get(3).getOpcode());
        assertEquals(Opcode.RETURN, insns.get(4).getOpcode());
    }

    @Test
    public void exitOnlyOptionKeepsBodyAfterLocalsBump() throws Exception {
        File apk = buildFixtureApk();
        LogInjector.Options options = new LogInjector.Options();
        options.logEntry = false;
        LogInjector.Result result = LogInjector.inject(apk, new File(dir, "work"),
                options, null);
        assertEquals(0, result.methodsPatched);
        assertEquals(5, result.returnSites);

        Method add = findMethod(findClass(readClassesDex(result.apk), "Lcom/example/Sample;"),
                "add");
        List<Instruction> insns = instructions(add);
        assertEquals(5, insns.size());
        assertEquals(Opcode.ADD_INT, insns.get(0).getOpcode());
        assertEquals(Opcode.CONST_STRING_JUMBO, insns.get(1).getOpcode());
        assertEquals(Opcode.INVOKE_STATIC, insns.get(3).getOpcode());
        assertEquals(Opcode.RETURN, insns.get(4).getOpcode());
    }

    @Test
    public void logsBothReturnPathsOfBranchingMethod() throws Exception {
        File apk = buildBranchingFixtureApk();
        LogInjector.Options options = new LogInjector.Options();
        options.logEntry = false;
        LogInjector.Result result = LogInjector.inject(apk, new File(dir, "work"),
                options, null);
        assertEquals(2, result.returnSites);

        DexBackedDexFile dex = readClassesDex(result.apk);
        ClassDef cls = findClass(dex, "Lcom/example/Branchy;");
        assertNotNull(cls);
        Method choose = findMethod(cls, "choose");
        int exitCalls = 0;
        for (Instruction instruction : choose.getImplementation().getInstructions()) {
            if (instruction.getOpcode() != Opcode.INVOKE_STATIC
                    && instruction.getOpcode() != Opcode.INVOKE_STATIC_RANGE) continue;
            exitCalls++;
        }
        assertEquals(2, exitCalls);
    }

    @Test(expected = IOException.class)
    public void bothDirectionsOffIsRejected() throws Exception {
        File apk = buildFixtureApk();
        LogInjector.Options options = new LogInjector.Options();
        options.logEntry = false;
        options.logExit = false;
        LogInjector.inject(apk, new File(dir, "work"), options, null);
    }

    @Test
    public void fieldReadsAreLoggedAfterEachAccess() throws Exception {
        File apk = buildFieldFixtureApk();
        LogInjector.Options options = new LogInjector.Options();
        options.logEntry = false;
        options.logExit = false;
        options.logFieldReads = true;
        LogInjector.Result result = LogInjector.inject(apk, new File(dir, "work"),
                options, null);
        assertEquals(0, result.methodsPatched);
        assertEquals(0, result.returnSites);
        assertEquals(3, result.fieldSites);

        Method read = findMethod(findClass(readClassesDex(result.apk),
                "Lcom/example/Fieldy;"), "read");
        List<Instruction> insns = instructions(read);
        assertEquals(Opcode.IGET, insns.get(0).getOpcode());
        assertEquals(Opcode.CONST_STRING_JUMBO, insns.get(1).getOpcode());
        assertEquals(Opcode.CONST_STRING_JUMBO, insns.get(2).getOpcode());
        assertEquals(Opcode.INVOKE_STATIC, insns.get(3).getOpcode());
        assertEquals("i", invokedName(insns.get(3)));
        assertTrue(message(insns.get(2)).startsWith("field com.example.Fieldy.count:int ="));

        assertEquals(Opcode.IGET_OBJECT, insns.get(4).getOpcode());
        assertEquals(Opcode.INVOKE_STATIC, insns.get(7).getOpcode());
        assertEquals("l", invokedName(insns.get(7)));
    }

    @Test
    public void fieldWritesAreLoggedBeforeEachAccess() throws Exception {
        File apk = buildFieldFixtureApk();
        LogInjector.Options options = new LogInjector.Options();
        options.logEntry = false;
        options.logExit = false;
        options.logFieldWrites = true;
        LogInjector.Result result = LogInjector.inject(apk, new File(dir, "work"),
                options, null);
        assertEquals(0, result.methodsPatched);
        assertEquals(0, result.returnSites);
        assertEquals(5, result.fieldSites);

        Method write = findMethod(findClass(readClassesDex(result.apk),
                "Lcom/example/Fieldy;"), "write");
        List<Instruction> insns = instructions(write);
        assertEquals(Opcode.CONST_STRING_JUMBO, insns.get(0).getOpcode());
        assertEquals(Opcode.CONST_STRING_JUMBO, insns.get(1).getOpcode());
        assertEquals(Opcode.INVOKE_STATIC, insns.get(2).getOpcode());
        assertEquals(Opcode.IPUT, insns.get(3).getOpcode());

        assertEquals(Opcode.CONST_WIDE_16, insns.get(4).getOpcode());
        assertEquals(Opcode.CONST_STRING_JUMBO, insns.get(5).getOpcode());
        assertEquals(Opcode.CONST_STRING_JUMBO, insns.get(6).getOpcode());
        assertEquals(Opcode.INVOKE_STATIC, insns.get(7).getOpcode());
        assertEquals("j", invokedName(insns.get(7)));
        assertEquals(Opcode.SPUT_WIDE, insns.get(8).getOpcode());
        assertTrue(message(insns.get(6)).startsWith("field com.example.Fieldy.total:long ="));
    }

    @Test
    public void helperCarriesTypedFieldOverloads() throws Exception {
        File apk = buildFieldFixtureApk();
        LogInjector.Options options = new LogInjector.Options();
        options.logFieldReads = true;
        LogInjector.Result result = LogInjector.inject(apk, new File(dir, "work"),
                options, null);

        ClassDef helper = findClass(readClassesDex(result.apk), LogInjector.HELPER_TYPE);
        assertNotNull(helper);
        assertNotNull(findMethod(helper, "d"));
        assertNotNull(findMethod(helper, "i"));
        assertNotNull(findMethod(helper, "j"));
        assertNotNull(findMethod(helper, "f"));
        assertNotNull(findMethod(helper, "x"));
        assertNotNull(findMethod(helper, "l"));
    }

    @Test
    public void fileLoggingModeBuildsAsyncWriterHelper() throws Exception {
        File apk = buildFixtureApk();
        LogInjector.Options options = new LogInjector.Options();
        options.outputMode = LogInjector.OUTPUT_FILE_AND_LOGCAT;
        options.logFilePath = "[SDCARD]/Download/MP_Logs/[PACKAGE]_[TIME].log";
        options.packageName = "com.example.demo";
        LogInjector.Result result = LogInjector.inject(apk, new File(dir, "work-file-both"),
                options, null);

        assertEquals("/sdcard/Download/MP_Logs/com.example.demo_<timestamp>.log",
                result.resolvedLogPath);
        assertEquals("/sdcard/Android/data/com.example.demo/files/mp_logs/<timestamp>.log",
                result.fallbackLogPath);
        assertEquals("/sdcard/Download/MP_Logs",
                LogInjector.copyableLogPath(result.resolvedLogPath));
        assertEquals("/sdcard/Download/custom.log",
                LogInjector.copyableLogPath("/sdcard/Download/custom.log"));

        ClassDef helper = findClass(readClassesDex(result.apk), LogInjector.HELPER_TYPE);
        assertNotNull(helper);
        assertEquals("Ljava/lang/Thread;", helper.getSuperclass());
        assertNotNull(findMethod(helper, "run"));
        assertNotNull(findMethod(helper, "enqueue"));
        assertNotNull(findMethod(helper, "currentApp"));
        assertNotNull(findMethod(helper, "d"));
    }

    @Test
    public void fileOnlyModeOmitsLogcatCalls() throws Exception {
        File apk = buildFixtureApk();
        LogInjector.Options options = new LogInjector.Options();
        options.outputMode = LogInjector.OUTPUT_FILE_ONLY;
        LogInjector.Result result = LogInjector.inject(apk, new File(dir, "work-file-only"),
                options, null);

        ClassDef helper = findClass(readClassesDex(result.apk), LogInjector.HELPER_TYPE);
        assertNotNull(helper);
        assertEquals("Ljava/lang/Thread;", helper.getSuperclass());
        for (String name : new String[]{"d", "i", "j", "f", "x", "l"}) {
            Method method = findMethod(helper, name);
            assertNotNull(name, method);
            for (Instruction instruction : instructions(method)) {
                if (instruction instanceof ReferenceInstruction ri
                        && ri.getReference() instanceof MethodReference mr) {
                    assertFalse("Landroid/util/Log;".equals(mr.getDefiningClass()));
                }
            }
        }
    }

    @Test
    public void logcatOnlyModeBuildsMinimalHelper() throws Exception {
        File apk = buildFixtureApk();
        LogInjector.Options options = new LogInjector.Options();
        options.outputMode = LogInjector.OUTPUT_LOGCAT_ONLY;
        LogInjector.Result result = LogInjector.inject(apk, new File(dir, "work-logcat-only"),
                options, null);

        assertNull(result.resolvedLogPath);
        ClassDef helper = findClass(readClassesDex(result.apk), LogInjector.HELPER_TYPE);
        assertNotNull(helper);
        assertEquals("Ljava/lang/Object;", helper.getSuperclass());
    }

    @Test
    public void argumentsAreLoggedWithTypedHelpers() throws Exception {
        File apk = buildFixtureApk();
        LogInjector.Options options = new LogInjector.Options();
        options.logArguments = true;
        LogInjector.Result result = LogInjector.inject(apk, new File(dir, "work"),
                options, null);
        assertEquals(5, result.methodsPatched);

        DexBackedDexFile dex = readClassesDex(result.apk);
        Method add = findMethod(findClass(dex, "Lcom/example/Sample;"), "add");
        List<Instruction> insns = instructions(add);
        // entry tag/message/call, then arg0 and arg1 blocks on the shifted
        // parameter registers directly, then the body.
        assertEquals(Opcode.CONST_STRING_JUMBO, insns.get(0).getOpcode());
        assertEquals(Opcode.INVOKE_STATIC, insns.get(2).getOpcode());
        assertEquals(Opcode.CONST_STRING_JUMBO, insns.get(3).getOpcode());
        assertEquals(Opcode.INVOKE_STATIC, insns.get(5).getOpcode());
        assertEquals(4, ((FiveRegisterInstruction) insns.get(5)).getRegisterE());
        assertEquals("i", invokedName(insns.get(5)));
        assertTrue(message(insns.get(4)).contains("arg0="));
        assertEquals(Opcode.INVOKE_STATIC, insns.get(8).getOpcode());
        assertEquals(5, ((FiveRegisterInstruction) insns.get(8)).getRegisterE());
        assertEquals("i", invokedName(insns.get(8)));
        assertTrue(message(insns.get(7)).contains("arg1="));
        assertEquals(Opcode.ADD_INT, insns.get(9).getOpcode());

        Method wide = findMethod(findClass(dex, "Lcom/example/Sample;"), "wide");
        List<Instruction> wideInsns = instructions(wide);
        assertEquals(Opcode.INVOKE_STATIC, wideInsns.get(5).getOpcode());
        assertEquals("j", invokedName(wideInsns.get(5)));
        assertTrue(message(wideInsns.get(4)).contains("arg0="));
    }

    @Test
    public void returnValuesUseTypedHelpersAndVoidKeepsExitLabel() throws Exception {
        File apk = buildFixtureApk();
        LogInjector.Options options = new LogInjector.Options();
        options.logReturnValues = true;
        LogInjector.Result result = LogInjector.inject(apk, new File(dir, "work"),
                options, null);

        DexBackedDexFile dex = readClassesDex(result.apk);
        Method add = findMethod(findClass(dex, "Lcom/example/Sample;"), "add");
        List<Instruction> insns = instructions(add);
        int last = insns.size() - 1;
        assertEquals(Opcode.RETURN, insns.get(last).getOpcode());
        assertEquals(Opcode.INVOKE_STATIC, insns.get(last - 1).getOpcode());
        assertEquals("i", invokedName(insns.get(last - 1)));
        assertTrue(message(insns.get(last - 2)).contains("return="));

        Method wide = findMethod(findClass(dex, "Lcom/example/Sample;"), "wide");
        List<Instruction> wideInsns = instructions(wide);
        int wideLast = wideInsns.size() - 1;
        assertEquals(Opcode.RETURN_VOID, wideInsns.get(wideLast).getOpcode());
        assertEquals(Opcode.INVOKE_STATIC, wideInsns.get(wideLast - 1).getOpcode());
        assertTrue(message(wideInsns.get(wideLast - 2)).contains("exit"));
    }

    @Test
    public void objectReturnValuesUseTheObjectHelperOnEveryReturn() throws Exception {
        File apk = buildBranchingFixtureApk();
        LogInjector.Options options = new LogInjector.Options();
        options.logEntry = false;
        options.logReturnValues = true;
        LogInjector.Result result = LogInjector.inject(apk, new File(dir, "work"),
                options, null);
        assertEquals(2, result.returnSites);

        Method choose = findMethod(findClass(readClassesDex(result.apk),
                "Lcom/example/Branchy;"), "choose");
        List<Instruction> insns = instructions(choose);
        assertEquals(2, insns.stream().filter(instruction ->
                instruction.getOpcode() == Opcode.INVOKE_STATIC
                        || instruction.getOpcode() == Opcode.INVOKE_STATIC_RANGE).count());
        for (int i = 0; i < insns.size(); i++) {
            if (insns.get(i).getOpcode() != Opcode.INVOKE_STATIC
                    && insns.get(i).getOpcode() != Opcode.INVOKE_STATIC_RANGE) continue;
            assertEquals("l", invokedName(insns.get(i)));
            assertEquals(Opcode.CONST_STRING_JUMBO, insns.get(i - 1).getOpcode());
            assertTrue(message(insns.get(i - 1)).contains("return="));
        }
    }

    @Test
    public void logLevelIsBakedIntoTheHelper() throws Exception {
        File apk = buildFixtureApk();
        LogInjector.Options options = new LogInjector.Options();
        options.logLevel = "w";
        LogInjector.Result result = LogInjector.inject(apk, new File(dir, "work"),
                options, null);

        DexBackedDexFile dex = readClassesDex(result.apk);
        ClassDef helper = findClass(dex, LogInjector.HELPER_TYPE);
        assertNotNull(helper);
        for (String name : new String[]{"d", "i", "j", "f", "x", "l"}) {
            Method method = findMethod(helper, name);
            assertNotNull(name, method);
            Instruction logCall = instructions(method).get(instructions(method).size() - 2);
            MethodReference reference = (MethodReference)
                    ((ReferenceInstruction) logCall).getReference();
            assertEquals("Landroid/util/Log;", reference.getDefiningClass());
            assertEquals("w", reference.getName());
        }
    }

    @Test
    public void fieldAndEntryLoggingShareFreshHighRegisters() throws Exception {
        File apk = buildFieldFixtureApk();
        LogInjector.Options options = new LogInjector.Options();
        options.logFieldReads = true;
        options.logFieldWrites = true;
        LogInjector.Result result = LogInjector.inject(apk, new File(dir, "work"),
                options, null);
        assertEquals(4, result.methodsPatched);
        assertEquals(4, result.returnSites);
        assertEquals(8, result.fieldSites);

        Method write = findMethod(findClass(readClassesDex(result.apk),
                "Lcom/example/Fieldy;"), "write");
        List<Instruction> insns = instructions(write);
        assertEquals(Opcode.CONST_STRING_JUMBO, insns.get(0).getOpcode());
        assertEquals(Opcode.CONST_STRING_JUMBO, insns.get(1).getOpcode());
        assertEquals(Opcode.INVOKE_STATIC, insns.get(2).getOpcode());
        assertEquals(Opcode.CONST_STRING_JUMBO, insns.get(3).getOpcode());
        assertEquals(Opcode.IPUT, insns.get(6).getOpcode());
    }

    private static String invokedName(Instruction instruction) {
        return ((MethodReference) ((ReferenceInstruction) instruction).getReference())
                .getName();
    }

    private File buildFieldFixtureApk() throws Exception {
        File smaliDir = new File(dir, "field-smali");
        File cls = new File(smaliDir, "com/example/Fieldy.smali");
        assertTrue(cls.getParentFile().mkdirs());
        String smali =
                ".class public Lcom/example/Fieldy;\n"
                + ".super Ljava/lang/Object;\n"
                + "\n"
                + ".field private count:I\n"
                + ".field private name:Ljava/lang/String;\n"
                + ".field private static total:J\n"
                + "\n"
                + ".method public constructor <init>()V\n"
                + "    .locals 1\n"
                + "\n"
                + "    invoke-direct {p0}, Ljava/lang/Object;-><init>()V\n"
                + "    const/4 v0, 0x1\n"
                + "    iput v0, p0, Lcom/example/Fieldy;->count:I\n"
                + "    const-string v0, \"x\"\n"
                + "    iput-object v0, p0, Lcom/example/Fieldy;->name:Ljava/lang/String;\n"
                + "    return-void\n"
                + ".end method\n"
                + "\n"
                + ".method public read()V\n"
                + "    .locals 2\n"
                + "\n"
                + "    iget v0, p0, Lcom/example/Fieldy;->count:I\n"
                + "    iget-object v1, p0, Lcom/example/Fieldy;->name:Ljava/lang/String;\n"
                + "    return-void\n"
                + ".end method\n"
                + "\n"
                + ".method public write(I)V\n"
                + "    .locals 2\n"
                + "\n"
                + "    iput p1, p0, Lcom/example/Fieldy;->count:I\n"
                + "    const-wide/16 v0, 0x2\n"
                + "    sput-wide v0, Lcom/example/Fieldy;->total:J\n"
                + "    return-void\n"
                + ".end method\n"
                + "\n"
                + ".method public static bump()V\n"
                + "    .locals 2\n"
                + "\n"
                + "    sget-wide v0, Lcom/example/Fieldy;->total:J\n"
                + "    sput-wide v0, Lcom/example/Fieldy;->total:J\n"
                + "    return-void\n"
                + ".end method\n";
        Files.write(cls.toPath(), smali.getBytes(StandardCharsets.UTF_8));

        File dex = new File(dir, "field-classes.dex");
        SmaliOptions options = new SmaliOptions();
        options.apiLevel = 28;
        options.jobs = 1;
        options.outputDexFile = dex.getPath();
        assertTrue("field fixture assembly failed",
                Smali.assemble(options, smaliDir.getPath()));

        File apk = new File(dir, "field-fixture.apk");
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(apk))) {
            out.putNextEntry(new ZipEntry("classes.dex"));
            try (InputStream in = new FileInputStream(dex)) {
                byte[] buffer = new byte[8192];
                int n;
                while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
            }
            out.closeEntry();
        }
        return apk;
    }

    private File buildBranchingFixtureApk() throws Exception {
        File smaliDir = new File(dir, "branchy-smali");
        File cls = new File(smaliDir, "com/example/Branchy.smali");
        assertTrue(cls.getParentFile().mkdirs());
        String smali =
                ".class public Lcom/example/Branchy;\n"
                + ".super Ljava/lang/Object;\n"
                + "\n"
                + ".method public choose(I)Ljava/lang/String;\n"
                + "    .locals 1\n"
                + "\n"
                + "    if-eqz p1, :zero\n"
                + "\n"
                + "    const-string v0, \"one\"\n"
                + "\n"
                + "    return-object v0\n"
                + "\n"
                + "    :zero\n"
                + "    const-string v0, \"zero\"\n"
                + "\n"
                + "    return-object v0\n"
                + ".end method\n";
        Files.write(cls.toPath(), smali.getBytes(StandardCharsets.UTF_8));

        File dex = new File(dir, "branchy-classes.dex");
        SmaliOptions options = new SmaliOptions();
        options.apiLevel = 28;
        options.jobs = 1;
        options.outputDexFile = dex.getPath();
        assertTrue("branchy fixture assembly failed",
                Smali.assemble(options, smaliDir.getPath()));

        File apk = new File(dir, "branchy-fixture.apk");
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(apk))) {
            out.putNextEntry(new ZipEntry("classes.dex"));
            try (InputStream in = new FileInputStream(dex)) {
                byte[] buffer = new byte[8192];
                int n;
                while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
            }
            out.closeEntry();
        }
        return apk;
    }

    private static List<Instruction> instructions(Method method) {
        List<Instruction> insns = new ArrayList<>();
        for (Instruction instruction : method.getImplementation().getInstructions()) {
            insns.add(instruction);
        }
        return insns;
    }

    private static String message(Instruction instruction) {
        Object reference = ((ReferenceInstruction) instruction).getReference();
        return ((com.android.tools.smali.dexlib2.iface.reference.StringReference) reference)
                .getString();
    }

    private File buildAnnotatedFixtureApk() throws Exception {
        File smaliDir = new File(dir, "annotated-smali");
        File annotated = new File(smaliDir, "com/example/Annotated.smali");
        assertTrue(annotated.getParentFile().mkdirs());
        String smali =
                ".class public Lcom/example/Annotated;\n"
                + ".super Ljava/lang/Object;\n"
                + "\n"
                + ".method public greet(Ljava/lang/String;)Ljava/lang/String;\n"
                + "    .locals 1\n"
                + "\n"
                + "    .param p1, \"name\"    # Ljava/lang/String;\n"
                + "        .annotation runtime Lretrofit2/http/Query;\n"
                + "            value = \"name\"\n"
                + "        .end annotation\n"
                + "    .end param\n"
                + "\n"
                + "    return-object p1\n"
                + ".end method\n"
                + "\n"
                + ".method public plain(Ljava/lang/String;)Ljava/lang/String;\n"
                + "    .locals 1\n"
                + "\n"
                + "    .param p1, \"s\"    # Ljava/lang/String;\n"
                + "\n"
                + "    return-object p1\n"
                + ".end method\n";
        Files.write(annotated.toPath(), smali.getBytes(StandardCharsets.UTF_8));

        File dex = new File(dir, "annotated-classes.dex");
        SmaliOptions options = new SmaliOptions();
        options.apiLevel = 28;
        options.jobs = 1;
        options.outputDexFile = dex.getPath();
        assertTrue("annotated fixture assembly failed",
                Smali.assemble(options, smaliDir.getPath()));

        File apk = new File(dir, "annotated-fixture.apk");
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(apk))) {
            out.putNextEntry(new ZipEntry("classes.dex"));
            try (InputStream in = new FileInputStream(dex)) {
                byte[] buffer = new byte[8192];
                int n;
                while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
            }
            out.closeEntry();
        }
        return apk;
    }

    private static Instruction firstInstruction(MethodImplementation implementation) {
        for (Instruction instruction : implementation.getInstructions()) return instruction;
        throw new AssertionError("no instructions");
    }

    private File buildFixtureApk() throws Exception {
        File smaliDir = new File(dir, "smali");
        File sample = new File(smaliDir, "com/example/Sample.smali");
        File extra = new File(smaliDir, "com/example/Other.smali");
        assertTrue(sample.getParentFile().mkdirs());
        Files.write(sample.toPath(), SAMPLE_SMALI.getBytes(StandardCharsets.UTF_8));
        Files.write(extra.toPath(), (
                ".class public Lcom/example/Other;\n"
                + ".super Ljava/lang/Object;\n"
                + "\n"
                + ".method public static run()V\n"
                + "    .locals 0\n"
                + "\n"
                + "    return-void\n"
                + ".end method\n").getBytes(StandardCharsets.UTF_8));

        File dex = new File(dir, "classes.dex");
        SmaliOptions options = new SmaliOptions();
        options.apiLevel = 28;
        options.jobs = 1;
        options.outputDexFile = dex.getPath();
        assertTrue("fixture assembly failed", Smali.assemble(options, smaliDir.getPath()));

        File apk = new File(dir, "fixture.apk");
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(apk))) {
            out.putNextEntry(new ZipEntry("classes.dex"));
            try (InputStream in = new FileInputStream(dex)) {
                byte[] buffer = new byte[8192];
                int n;
                while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
            }
            out.closeEntry();
        }
        return apk;
    }

    private static DexBackedDexFile readClassesDex(File apk) throws IOException {
        try (ZipInputStream in = new ZipInputStream(new FileInputStream(apk))) {
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                if (!"classes.dex".equals(entry.getName())) continue;
                byte[] bytes = readAll(in);
                File tmp = File.createTempFile("terminal-fixture", ".dex");
                try {
                    try (FileOutputStream out = new FileOutputStream(tmp)) {
                        out.write(bytes);
                    }
                    return DexFileFactory.loadDexFile(tmp, Opcodes.getDefault());
                } finally {
                    tmp.delete();
                }
            }
        }
        throw new IOException("no classes.dex");
    }

    private static byte[] readAll(InputStream in) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
        return out.toByteArray();
    }

    private static ClassDef findClass(DexBackedDexFile dex, String type) {
        for (ClassDef classDef : dex.getClasses()) {
            if (type.equals(classDef.getType())) return classDef;
        }
        return null;
    }

    private static Method findMethod(ClassDef classDef, String name) {
        for (Method method : classDef.getMethods()) {
            if (name.equals(method.getName())) return method;
        }
        return null;
    }

    private static void deleteTree(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) deleteTree(child);
        }
        file.delete();
    }
}
