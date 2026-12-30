package io.github.abdurazaaqmohammed.re.apk.privacy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.reference.StringReference;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableExceptionHandler;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation;
import com.android.tools.smali.dexlib2.immutable.ImmutableTryBlock;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11n;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction11x;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction21c;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction21t;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction31c;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction35c;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference;
import com.android.tools.smali.dexlib2.writer.io.MemoryDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;

import org.junit.Test;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import io.github.abdurazaaqmohammed.domain.privacy.AiBytecodeRules;
import io.github.abdurazaaqmohammed.domain.privacy.DetectedThreat;
import io.github.abdurazaaqmohammed.domain.privacy.PrivacyAuditReport;
import io.github.abdurazaaqmohammed.domain.privacy.PrivacyBytecodeEngine;
import io.github.abdurazaaqmohammed.domain.privacy.PrivacyOptions;
import io.github.abdurazaaqmohammed.domain.privacy.PrivacyScannerEngine;
import io.github.abdurazaaqmohammed.domain.privacy.PrivacyStats;

/**
 * JVM tests for the privacy sanitizer engine/scanner using in-memory dexlib2 fixtures
 * (ImmutableClassDef/ImmutableMethod + DexPool round-trip), in the style of StringEncryptorTest.
 */
public class PrivacySanitizerTest {

    private static final int PUBLIC = AccessFlags.PUBLIC.getValue();
    private static final int STATIC = AccessFlags.STATIC.getValue();

    // --- 1. Log invoke + move-result inside try{} -> NOP + const, try range preserved ---

    @Test
    public void logInvokeInsideTryBecomesNopAndConstAfterDexPoolRoundTrip() throws Exception {
        ImmutableMethod logIt = new ImmutableMethod(
                "Lfixture/Logger;", "logIt",
                List.of(new ImmutableMethodParameter("Ljava/lang/String;", null, null), new ImmutableMethodParameter("Ljava/lang/String;", null, null)), "I",
                PUBLIC | STATIC, null, null,
                new ImmutableMethodImplementation(3, List.of(
                        new ImmutableInstruction35c(Opcode.INVOKE_STATIC, 2, 1, 2, 0, 0, 0,
                                new ImmutableMethodReference("Landroid/util/Log;", "d",
                                        List.of("Ljava/lang/String;", "Ljava/lang/String;"), "I")),
                        new ImmutableInstruction11x(Opcode.MOVE_RESULT, 0),
                        new ImmutableInstruction11x(Opcode.RETURN, 0),
                        new ImmutableInstruction11x(Opcode.MOVE_EXCEPTION, 1),
                        new ImmutableInstruction11n(Opcode.CONST_4, 0, 0),
                        new ImmutableInstruction11x(Opcode.RETURN, 0)),
                        // try covers invoke+move-result+return (3+1+1 units) from address 0;
                        // catch-all handler entry is the move-exception at address 5.
                        List.of(new ImmutableTryBlock(0, 5, List.of(new ImmutableExceptionHandler(null, 5)))),
                        null));
        ClassDef classDef = classDef("Lfixture/Logger;", List.of(logIt));

        PrivacyOptions options = PrivacyOptions.none();
        options.stripLogging = true;
        ClassDef sanitized = PrivacyBytecodeEngine.sanitizeClass(classDef, options, new PrivacyStats());

        DexBackedDexFile dex = new DexBackedDexFile(Opcodes.forApi(21), writeDex(sanitized));
        Method roundTripped = findMethod(findClass(dex, "Lfixture/Logger;"), "logIt");
        assertNotNull(roundTripped);
        List<Instruction> instructions = instructionsOf(roundTripped);
        assertEquals(Opcode.NOP, instructions.get(0).getOpcode());
        assertEquals(Opcode.CONST_4, instructions.get(1).getOpcode());
        assertFalse(roundTripped.getImplementation().getTryBlocks().isEmpty());
        int handlerAddress = roundTripped.getImplementation().getTryBlocks().iterator().next()
                .getExceptionHandlers().iterator().next().getHandlerCodeAddress();
        assertEquals(Opcode.MOVE_EXCEPTION, instructionAtAddress(instructions, handlerAddress).getOpcode());
    }

    // --- 2. Settings.Secure android_id: same-block key patches, branch-merged key does not ---

    @Test
    public void settingsAndroidIdSameBlockKeyPatches() {
        MethodTransformationTarget fixture = settingsReadId(false);
        PrivacyOptions options = PrivacyOptions.none();
        options.blankAndroidId = true;
        PrivacyBytecodeEngine.MethodTransformationResult result =
                PrivacyBytecodeEngine.sanitizeMethod(fixture.method, options);
        assertTrue(result.modified);
        List<Instruction> instructions = instructionsOf(result.method);
        assertEquals(Opcode.CONST_STRING, instructions.get(2).getOpcode());
        assertEquals("", stringOf(instructions.get(2)));
    }

    @Test
    public void settingsAndroidIdBranchMergedKeyDoesNotPatch() {
        MethodTransformationTarget fixture = settingsReadId(true);
        PrivacyOptions options = PrivacyOptions.none();
        options.blankAndroidId = true;
        PrivacyBytecodeEngine.MethodTransformationResult result =
                PrivacyBytecodeEngine.sanitizeMethod(fixture.method, options);
        assertFalse(result.modified);
        assertEquals(Opcode.MOVE_RESULT_OBJECT, instructionsOf(result.method).get(3).getOpcode());

        // The scanner agrees: a branch-merged key is unresolved, so no Android ID threat.
        PrivacyAuditReport report = PrivacyScannerEngine.scanClasses(List.of(fixture.classDef));
        for (DetectedThreat threat : report.threats) {
            assertFalse(threat.title, threat.title.contains("Android ID"));
        }
    }

    // --- 3. SavX eligibility stub is gated on the NOT_ELIGIBLE field existing ---

    @Test
    public void savxEligibilityNotStubbedWhenSavxFieldAbsent() {
        ClassDef classDef = savxManagerClass();
        PrivacyOptions options = PrivacyOptions.none();
        options.nullifyAiAssistants = true;
        options.stubAiEligibilityManagers = true;

        PrivacyStats stats = new PrivacyStats();
        ClassDef sanitized = PrivacyBytecodeEngine.sanitizeClass(classDef, options, stats, false);
        Method method = findMethod(sanitized, "evaluateEligibility");
        assertEquals(Opcode.CONST_4, instructionsOf(method).get(0).getOpcode());
        assertEquals(0, stats.aiEligibilityManagersStubbed);
    }

    @Test
    public void savxEligibilityStubbedWhenSavxFieldPresent() {
        ClassDef classDef = savxManagerClass();
        PrivacyOptions options = PrivacyOptions.none();
        options.nullifyAiAssistants = true;
        options.stubAiEligibilityManagers = true;

        PrivacyStats stats = new PrivacyStats();
        ClassDef sanitized = PrivacyBytecodeEngine.sanitizeClass(classDef, options, stats, true);
        Method method = findMethod(sanitized, "evaluateEligibility");
        assertEquals(Opcode.SGET_OBJECT, instructionsOf(method).get(0).getOpcode());
        assertEquals(1, stats.aiEligibilityManagersStubbed);
    }

    // --- 4. AI domain const-string sinkholed via the sanitizeClass path ---

    @Test
    public void aiDomainConstStringSinkholedViaSanitizeClass() {
        ImmutableMethod endpoint = new ImmutableMethod(
                "Lfixture/Net;", "endpoint", List.of(), "Ljava/lang/String;",
                PUBLIC | STATIC, null, null,
                new ImmutableMethodImplementation(1, List.of(
                        new ImmutableInstruction31c(Opcode.CONST_STRING_JUMBO, 0,
                                new ImmutableStringReference("https://api.openai.com/v1/chat/completions")),
                        new ImmutableInstruction11x(Opcode.RETURN_OBJECT, 0)),
                        null, null));
        ClassDef classDef = classDef("Lfixture/Net;", List.of(endpoint));

        PrivacyOptions options = PrivacyOptions.none();
        options.sinkholeAiDomains = true;
        PrivacyStats stats = new PrivacyStats();
        ClassDef sanitized = PrivacyBytecodeEngine.sanitizeClass(classDef, options, stats);

        String value = stringOf(instructionsOf(findMethod(sanitized, "endpoint")).get(0));
        assertEquals("http://127.0.0.1/", value);
        assertTrue(value.contains("127.0.0.1"));
        assertEquals(1, stats.aiEndpointsSinkholed);
    }

    // --- 5. Scanner: eligibility fixture -> AI threat; tracker class -> audit-only ---

    @Test
    public void scannerEmitsAiThreatForEligibilityMethod() {
        ImmutableMethod isAiEnabled = new ImmutableMethod(
                "Lfixture/AiManager;", "isAiEnabled", List.of(), "Z",
                PUBLIC, null, null,
                new ImmutableMethodImplementation(2, List.of(
                        new ImmutableInstruction11n(Opcode.CONST_4, 0, 1),
                        new ImmutableInstruction11x(Opcode.RETURN, 0)),
                        null, null));
        ClassDef classDef = classDef("Lfixture/AiManager;", List.of(isAiEnabled));

        PrivacyAuditReport report = PrivacyScannerEngine.scanClasses(List.of(classDef));
        boolean found = false;
        for (DetectedThreat threat : report.threats) {
            if (threat.category == DetectedThreat.Category.AI
                    && "isAiEnabled".equals(threat.targetMethod)) {
                found = true;
            }
        }
        assertTrue("expected an AI eligibility threat, got: " + report.threats, found);
    }

    @Test
    public void scannerTrackerClassThreatIsAuditOnly() {
        ClassDef tracker = classDef("Lcom/appsflyer/FakeTracker;", List.of());
        PrivacyAuditReport report = PrivacyScannerEngine.scanClasses(List.of(tracker));
        DetectedThreat found = null;
        for (DetectedThreat threat : report.threats) {
            if (threat.category == DetectedThreat.Category.TRACKER_SDK) found = threat;
        }
        assertNotNull("expected a tracker SDK threat", found);
        assertEquals(DetectedThreat.ExcisionType.AUDIT_ONLY, found.excisionType);
    }

    // --- 6. Truncated dex: clean exception, no partial output ---

    @Test
    public void verifyDexRejectsTruncatedBytes() throws Exception {
        ImmutableMethod greet = new ImmutableMethod(
                "Lfixture/Greeter;", "greet", List.of(), "Ljava/lang/String;",
                PUBLIC | STATIC, null, null,
                new ImmutableMethodImplementation(1, List.of(
                        new ImmutableInstruction31c(Opcode.CONST_STRING_JUMBO, 0,
                                new ImmutableStringReference("hello-truncated-fixture")),
                        new ImmutableInstruction11x(Opcode.RETURN_OBJECT, 0)),
                        null, null));
        byte[] valid = writeDex(classDef("Lfixture/Greeter;", List.of(greet)));
        PrivacyBytecodeEngine.verifyDex(valid); // sanity: the intact fixture verifies
        assertTrue(valid.length > 240);

        // Keep only the header: declared id/class sections now point past the buffer.
        byte[] truncated = Arrays.copyOf(valid, 120);
        assertThrows(Exception.class, () -> PrivacyBytecodeEngine.verifyDex(truncated));
    }

    @Test
    public void truncatedDexFileThrowsAndLeavesNoOutput() throws Exception {
        File dir = Files.createTempDirectory("privacy-truncated").toFile();
        File in = new File(dir, "truncated.dex");
        Files.write(in.toPath(), new byte[]{0x64, 0x65, 0x78, 0x0a, 0x30, 0x33, 0x35, 0x00, 1, 2, 3});
        File out = new File(dir, "out.dex");
        assertThrows(Exception.class,
                () -> PrivacyBytecodeEngine.sanitizeDex(in, out, PrivacyOptions.none()));
        assertFalse(out.exists());
    }

    // --- fixtures & helpers ---

    private static final class MethodTransformationTarget {
        final ClassDef classDef;
        final Method method;

        MethodTransformationTarget(ClassDef classDef, Method method) {
            this.classDef = classDef;
            this.method = method;
        }
    }

    /**
     * Settings.Secure.getString(resolver, "android_id") reader. When {@code branchMerged}
     * is true the const-string sits between the branch and a label on the invoke, so the
     * key register is not provably "android_id" on the jumping path.
     */
    private static MethodTransformationTarget settingsReadId(boolean branchMerged) {
        ImmutableMethodReference getString = new ImmutableMethodReference(
                "Landroid/provider/Settings$Secure;", "getString",
                List.of("Landroid/content/ContentResolver;", "Ljava/lang/String;"),
                "Ljava/lang/String;");
        ImmutableMethod method;
        if (!branchMerged) {
            // registers=4: v0 result, v1 key, v2 local, v3 = p0 (resolver)
            method = new ImmutableMethod(
                    "Lfixture/SettingsReader;", "readId",
                    List.of(new ImmutableMethodParameter("Landroid/content/ContentResolver;", null, null)), "Ljava/lang/String;",
                    PUBLIC | STATIC, null, null,
                    new ImmutableMethodImplementation(4, List.of(
                            new ImmutableInstruction21c(Opcode.CONST_STRING, 1, new ImmutableStringReference("android_id")),
                            new ImmutableInstruction35c(Opcode.INVOKE_STATIC, 2, 3, 1, 0, 0, 0, getString),
                            new ImmutableInstruction11x(Opcode.MOVE_RESULT_OBJECT, 0),
                            new ImmutableInstruction11x(Opcode.RETURN_OBJECT, 0)),
                            null, null));
        } else {
            // registers=5: v0 result, v1 key, v2 local, v3 = p0 (int), v4 = p1 (resolver)
            // if-eqz v3 -> invoke (address 4: IF_EQZ 1 unit + CONST_STRING 3 units); the label merges before the invoke.
            method = new ImmutableMethod(
                    "Lfixture/SettingsReader;", "readIdBranch",
                    List.of(new ImmutableMethodParameter("I", null, null), new ImmutableMethodParameter("Landroid/content/ContentResolver;", null, null)), "Ljava/lang/String;",
                    PUBLIC | STATIC, null, null,
                    new ImmutableMethodImplementation(5, List.of(
                            new ImmutableInstruction21t(Opcode.IF_EQZ, 3, 4),
                            new ImmutableInstruction21c(Opcode.CONST_STRING, 1, new ImmutableStringReference("android_id")),
                            new ImmutableInstruction35c(Opcode.INVOKE_STATIC, 2, 4, 1, 0, 0, 0, getString),
                            new ImmutableInstruction11x(Opcode.MOVE_RESULT_OBJECT, 0),
                            new ImmutableInstruction11x(Opcode.RETURN_OBJECT, 0)),
                            null, null));
        }
        return new MethodTransformationTarget(
                classDef("Lfixture/SettingsReader;", List.of(method)), method);
    }

    private static ClassDef savxManagerClass() {
        // registers=2 (v0 local, v1 = this); body is a placeholder the stub would replace.
        ImmutableMethod evaluate = new ImmutableMethod(
                "Lfixture/AiManager;", "evaluateEligibility", List.of(),
                AiBytecodeRules.SAVX_ELIGIBILITY_STATE_CLASS,
                PUBLIC, null, null,
                new ImmutableMethodImplementation(2, List.of(
                        new ImmutableInstruction11n(Opcode.CONST_4, 0, 0),
                        new ImmutableInstruction11x(Opcode.RETURN_OBJECT, 0)),
                        null, null));
        return classDef("Lfixture/AiManager;", List.of(evaluate));
    }

    private static ClassDef classDef(String type, List<ImmutableMethod> methods) {
        // 8-arg ImmutableClassDef sorts methods into direct/virtual by access flags.
        return new ImmutableClassDef(type, PUBLIC, "Ljava/lang/Object;",
                null, null, null, null, methods);
    }

    private static byte[] writeDex(ClassDef classDef) throws java.io.IOException {
        DexPool pool = new DexPool(Opcodes.forApi(21));
        pool.internClass(classDef);
        MemoryDataStore store = new MemoryDataStore();
        pool.writeTo(store);
        return Arrays.copyOf(store.getData(), store.getSize());
    }

    private static ClassDef findClass(DexBackedDexFile dex, String type) {
        for (ClassDef classDef : dex.getClasses()) {
            if (type.equals(classDef.getType())) return classDef;
        }
        return null;
    }

    private static Method findMethod(ClassDef classDef, String name) {
        assertNotNull(classDef);
        for (Method method : classDef.getMethods()) {
            if (method.getName().equals(name)) return method;
        }
        throw new AssertionError("Missing method " + name + " in " + classDef.getType());
    }

    private static List<Instruction> instructionsOf(Method method) {
        List<Instruction> out = new ArrayList<>();
        for (Instruction instruction : method.getImplementation().getInstructions()) {
            out.add(instruction);
        }
        return out;
    }

    private static Instruction instructionAtAddress(List<Instruction> instructions, int address) {
        int current = 0;
        for (Instruction instruction : instructions) {
            if (current == address) return instruction;
            current += instruction.getCodeUnits();
        }
        throw new AssertionError("No instruction at code address " + address);
    }

    private static String stringOf(Instruction instruction) {
        if (instruction instanceof ReferenceInstruction
                && ((ReferenceInstruction) instruction).getReference() instanceof StringReference) {
            return ((StringReference) ((ReferenceInstruction) instruction).getReference()).getString();
        }
        throw new AssertionError("Instruction has no string reference: " + instruction.getOpcode());
    }
}
