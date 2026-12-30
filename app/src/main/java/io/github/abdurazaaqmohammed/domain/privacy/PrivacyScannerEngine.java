package io.github.abdurazaaqmohammed.domain.privacy;

import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction;
import com.android.tools.smali.dexlib2.iface.reference.FieldReference;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.dexlib2.iface.reference.StringReference;
import com.reandroid.apk.ApkModule;
import com.reandroid.archive.InputSource;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;

/**
 * Static semantic scanner for privacy-invasive capabilities, device fingerprinting,
 * surveillance checks, and third-party tracking telemetry across Dalvik bytecode.
 */
public final class PrivacyScannerEngine {

    private PrivacyScannerEngine() {}

    private static final String TELEPHONY_MANAGER = "Landroid/telephony/TelephonyManager;";
    private static final Set<String> TELEPHONY_GETTERS = new HashSet<>(Arrays.asList(
            "getDeviceId", "getImei", "getMeid", "getSubscriberId",
            "getLine1Number", "getSimSerialNumber", "getDeviceSoftwareVersion"
    ));

    private static final String SETTINGS_SECURE = "Landroid/provider/Settings$Secure;";
    private static final String SETTINGS_GLOBAL = "Landroid/provider/Settings$Global;";
    private static final String SETTINGS_SYSTEM = "Landroid/provider/Settings$System;";
    private static final String SYSTEM_PROPERTIES = "Landroid/os/SystemProperties;";
    private static final String ADVERTISING_INFO = "Lcom/google/android/gms/ads/identifier/AdvertisingIdClient$Info;";
    private static final String LOG_CLASS = "Landroid/util/Log;";
    private static final String BUILD_CLASS = "Landroid/os/Build;";
    private static final String WIFI_INFO_CLASS = "Landroid/net/wifi/WifiInfo;";

    private static final Set<String> ADB_SETTINGS_KEYS = new HashSet<>(Arrays.asList(
            "adb_enabled", "development_settings_enabled", "adb_wifi_enabled", "wireless_debugging_enabled"
    ));

    private static final Set<String> ADB_PROPERTY_KEYS = new HashSet<>(Arrays.asList(
            "ro.debuggable", "service.adb.root"
    ));

    private static final Set<String> TRACKER_PREFIXES = new HashSet<>(Arrays.asList(
            "com/appsflyer",
            "com/adjust/sdk",
            "com/google/firebase/analytics",
            "com/facebook/appevents",
            "com/segment",
            "com/amplitude",
            "com/mixpanel",
            "io/branch",
            "com/kochava",
            "com/flurry",
            "com/clevertap",
            "com/webengage",
            "com/unity3d/services/analytics"
    ));

    /** Progress callback during APK privacy scanning. */
    public interface ScanProgress {
        void onProgress(int done, int total, @androidx.annotation.Nullable String stage);
    }

    /**
     * Scans an entire APK and returns a detailed PrivacyAuditReport.
     */
    public static PrivacyAuditReport scanApk(File apkFile) throws Exception {
        return scanApk(apkFile, null, null);
    }

    /**
     * Scans an entire APK with cooperative cancellation support and returns a PrivacyAuditReport.
     */
    public static PrivacyAuditReport scanApk(File apkFile, Runnable checkpoint) throws Exception {
        return scanApk(apkFile, checkpoint, null);
    }

    /**
     * Scans an entire APK with cooperative cancellation and progress reporting.
     */
    public static PrivacyAuditReport scanApk(
            File apkFile,
            @androidx.annotation.Nullable Runnable checkpoint,
            @androidx.annotation.Nullable ScanProgress progress) throws Exception {
        try (ApkModule module = ApkModule.loadApkFile(apkFile)) {
            module.setLoadDefaultFramework(false);
            PrivacyAuditReport report = new PrivacyAuditReport();

            List<InputSource> dexSources = new ArrayList<>();
            for (InputSource source : module.getInputSources()) {
                String name = source.getName();
                if (name != null && name.matches("classes\\d*\\.dex")) {
                    dexSources.add(source);
                }
            }
            int totalSteps = dexSources.size() + 1;
            if (progress != null) {
                progress.onProgress(0, totalSteps, dexSources.isEmpty() ? "lib" : dexSources.get(0).getName());
            }

            for (int i = 0; i < dexSources.size(); i++) {
                if (checkpoint != null) checkpoint.run();
                InputSource source = dexSources.get(i);
                String name = source.getName();
                if (progress != null) progress.onProgress(i, totalSteps, name);

                byte[] dexBytes = readAll(source.openStream());
                DexBackedDexFile dex = new DexBackedDexFile(PrivacyBytecodeEngine.opcodesForDex(dexBytes), dexBytes);
                dexBytes = null;
                scanDexInternal(dex, report, checkpoint);
                if (progress != null) progress.onProgress(i + 1, totalSteps, name);
            }

            if (progress != null) progress.onProgress(dexSources.size(), totalSteps, "lib");
            NativeLibAuditor.auditNativeLibs(module, report, checkpoint);
            if (progress != null) progress.onProgress(totalSteps, totalSteps, null);
            report.computeScores();
            return report;
        }
    }

    /**
     * Scans a single DEX file and returns a detailed PrivacyAuditReport.
     */
    public static PrivacyAuditReport scanDex(File dexFile) throws Exception {
        ReGatewayHolder.gateway().dexSanitizeService().repairHeader(dexFile);
        DexBackedDexFile dex = DexFileFactory.loadDexFile(dexFile, null);
        PrivacyAuditReport report = new PrivacyAuditReport();
        scanDexInternal(dex, report);
        report.computeScores();
        return report;
    }

    /**
     * Scans a collection of ClassDef objects.
     */
    public static PrivacyAuditReport scanClasses(Iterable<? extends ClassDef> classes) {
        PrivacyAuditReport report = new PrivacyAuditReport();
        for (ClassDef cd : classes) {
            scanClass(cd, report);
        }
        report.computeScores();
        return report;
    }

    private static void scanDexInternal(DexBackedDexFile dex, PrivacyAuditReport report) {
        scanDexInternal(dex, report, null);
    }

    private static void scanDexInternal(DexBackedDexFile dex, PrivacyAuditReport report,
                                        @androidx.annotation.Nullable Runnable checkpoint) {
        int count = 0;
        for (ClassDef cd : dex.getClasses()) {
            if (checkpoint != null && (count & 63) == 0) checkpoint.run();
            scanClass(cd, report);
            count++;
        }
    }

    private static void scanClass(ClassDef classDef, PrivacyAuditReport report) {
        report.totalClassesScanned++;
        String classType = classDef.getType();
        boolean classHasThreat = false;

        // Check if class itself is a tracking SDK
        for (String prefix : TRACKER_PREFIXES) {
            if (classType.contains(prefix)) {
                report.addThreat(new DetectedThreat(
                        DetectedThreat.Category.TRACKER_SDK,
                        "Third-Party Telemetry SDK: " + extractSdkName(prefix),
                        "App embeds third-party user behavior and analytics tracking SDK.",
                        classType,
                        "<class>",
                        // Audit-only: the class is listed as a finding but its checkbox is
                        // disabled; bytecode excision of a whole SDK class is not offered.
                        DetectedThreat.ExcisionType.AUDIT_ONLY,
                        false
                ));
                classHasThreat = true;
                break;
            }
        }

        // WorkManager telemetry worker subclass (scanner/engine congruent: telemetry-named
        // Worker/ListenableWorker subclasses with a doWork() the engine can neutralize).
        if (PrivacyBytecodeEngine.isTelemetryWorker(classDef)) {
            report.addThreat(new DetectedThreat(
                    DetectedThreat.Category.WORKER,
                    "WorkManager Telemetry Worker",
                    "Background telemetry worker subclass whose doWork() can be neutralized to success.",
                    classType,
                    "doWork",
                    DetectedThreat.ExcisionType.NOP_INVOKE,
                    false
            ));
            classHasThreat = true;
        }

        List<Method> methods = new ArrayList<>();
        for (Method m : classDef.getDirectMethods()) methods.add(m);
        for (Method m : classDef.getVirtualMethods()) methods.add(m);

        // AI assistant surface defined by this class (reusing the engine's own predicates,
        // so a scanner AI threat always corresponds to a patch the engine would apply).
        boolean aiClass = AiBytecodeRules.isAiControllerClass(classDef);
        for (Method defined : methods) {
            if (AiBytecodeRules.isEligibilityMethod(defined, aiClass)) {
                boolean savx = AiBytecodeRules.isSavXEligibilityReturn(defined.getReturnType());
                report.addThreat(new DetectedThreat(
                        DetectedThreat.Category.AI,
                        savx ? "AI Eligibility (SavX)" : "AI Eligibility (boolean)",
                        savx
                                ? "AI eligibility evaluation returning a SavX state (stubbed to NOT_ELIGIBLE when that field exists)."
                                : "AI eligibility gate returning a boolean (stubbed to false).",
                        classType,
                        defined.getName(),
                        savx ? DetectedThreat.ExcisionType.BLANK_RETURN_STRING : DetectedThreat.ExcisionType.FORCE_INT_ZERO,
                        false
                ));
                classHasThreat = true;
            }
            if (AiBytecodeRules.isTabIngressMethod(defined, classType)) {
                report.addThreat(new DetectedThreat(
                        DetectedThreat.Category.AI,
                        "AI Tab Ingress (" + defined.getName() + ")",
                        "AI assistant tab/activity ingress point (neutralized to a no-op).",
                        classType,
                        defined.getName(),
                        DetectedThreat.ExcisionType.NOP_INVOKE,
                        false
                ));
                classHasThreat = true;
            }
        }

        for (Method method : methods) {
            MethodImplementation impl = method.getImplementation();
            if (impl == null) continue;

            List<Instruction> instructions = new ArrayList<>();
            for (Instruction inst : impl.getInstructions()) {
                instructions.add(inst);
            }

            Map<Integer, String> stringRegisters = new HashMap<>();
            // Branch targets (labels) and handler entries merge control flow; tracked
            // const-strings from before a merge must not be trusted after it.
            java.util.Set<Integer> labelIndexes = PrivacyBytecodeEngine.computeLabelIndexes(instructions, impl);

            for (int i = 0; i < instructions.size(); i++) {
                Instruction inst = instructions.get(i);
                Opcode op = inst.getOpcode();
                if (labelIndexes.contains(i)
                        || op == Opcode.PACKED_SWITCH_PAYLOAD || op == Opcode.SPARSE_SWITCH_PAYLOAD) {
                    stringRegisters.clear();
                }

                // String register tracking (same-block assignments only; see resolveKeyString)
                if (op == Opcode.CONST_STRING || op == Opcode.CONST_STRING_JUMBO) {
                    if (inst instanceof OneRegisterInstruction && inst instanceof ReferenceInstruction) {
                        int reg = ((OneRegisterInstruction) inst).getRegisterA();
                        Object ref = ((ReferenceInstruction) inst).getReference();
                        if (ref instanceof StringReference) {
                            String constValue = ((StringReference) ref).getString();
                            stringRegisters.put(reg, constValue);
                            if (DomainSinkholer.isAiEndpoint(constValue)) {
                                report.addThreat(new DetectedThreat(
                                        DetectedThreat.Category.DOMAIN,
                                        "AI Endpoint Domain",
                                        "AI/LLM endpoint string sinkholed to loopback: " + constValue,
                                        classType,
                                        method.getName(),
                                        DetectedThreat.ExcisionType.BLANK_RETURN_STRING,
                                        false
                                ));
                                classHasThreat = true;
                            } else if (DomainSinkholer.isTelemetryEndpoint(constValue)) {
                                report.addThreat(new DetectedThreat(
                                        DetectedThreat.Category.DOMAIN,
                                        "Telemetry Endpoint Domain",
                                        "Telemetry/analytics endpoint string sinkholed to loopback: " + constValue,
                                        classType,
                                        method.getName(),
                                        DetectedThreat.ExcisionType.BLANK_RETURN_STRING,
                                        false
                                ));
                                classHasThreat = true;
                            }
                        }
                    }
                } else if (op == Opcode.MOVE_OBJECT || op == Opcode.MOVE_OBJECT_16 || op == Opcode.MOVE_OBJECT_FROM16) {
                    if (inst instanceof TwoRegisterInstruction) {
                        int dest = ((TwoRegisterInstruction) inst).getRegisterA();
                        int src = ((TwoRegisterInstruction) inst).getRegisterB();
                        if (stringRegisters.containsKey(src)) {
                            stringRegisters.put(dest, stringRegisters.get(src));
                        } else {
                            stringRegisters.remove(dest);
                        }
                    }
                } else if (inst instanceof com.android.tools.smali.dexlib2.iface.instruction.OffsetInstruction
                        || op == Opcode.PACKED_SWITCH || op == Opcode.SPARSE_SWITCH) {
                    stringRegisters.clear();
                } else if (op.setsRegister() && inst instanceof OneRegisterInstruction) {
                    int dest = ((OneRegisterInstruction) inst).getRegisterA();
                    stringRegisters.remove(dest);
                    if (op.setsWideRegister()) {
                        stringRegisters.remove(dest + 1);
                    }
                }

                // Build.SERIAL field read (a field reference, not an invoke)
                if (inst instanceof ReferenceInstruction) {
                    Object fieldRefObj = ((ReferenceInstruction) inst).getReference();
                    if (fieldRefObj instanceof FieldReference) {
                        FieldReference fr = (FieldReference) fieldRefObj;
                        if (BUILD_CLASS.equals(fr.getDefiningClass())
                                && "SERIAL".equals(fr.getName())
                                && "Ljava/lang/String;".equals(fr.getType())) {
                            report.addThreat(new DetectedThreat(
                                    DetectedThreat.Category.HARDWARE_FINGERPRINT,
                                    "Hardware Serial (Build.SERIAL)",
                                    "Reads the hardware serial number field.",
                                    classType,
                                    method.getName(),
                                    DetectedThreat.ExcisionType.BLANK_RETURN_STRING,
                                    false
                            ));
                            classHasThreat = true;
                        }
                    }
                }

                if (inst instanceof ReferenceInstruction) {
                    Object ref = ((ReferenceInstruction) inst).getReference();
                    if (ref instanceof MethodReference) {
                        MethodReference mr = (MethodReference) ref;
                        String defClass = mr.getDefiningClass();
                        String mName = mr.getName();

                        // 1. Hardware Fingerprinting: TelephonyManager
                        if (TELEPHONY_MANAGER.equals(defClass) && TELEPHONY_GETTERS.contains(mName)) {
                            report.addThreat(new DetectedThreat(
                                    DetectedThreat.Category.HARDWARE_FINGERPRINT,
                                    "Telephony Identifier Read (" + mName + ")",
                                    "Queries hardware identifier (IMEI, SIM serial, or phone number).",
                                    classType,
                                    method.getName(),
                                    DetectedThreat.ExcisionType.BLANK_RETURN_STRING,
                                    false
                            ));
                            classHasThreat = true;
                        }

                        // 2. Hardware Fingerprinting: Advertising ID
                        else if (ADVERTISING_INFO.equals(defClass) && "getId".equals(mName)) {
                            report.addThreat(new DetectedThreat(
                                    DetectedThreat.Category.HARDWARE_FINGERPRINT,
                                    "Google Advertising ID Query",
                                    "Fetches persistent advertising identifier used for ad targeting.",
                                    classType,
                                    method.getName(),
                                    DetectedThreat.ExcisionType.BLANK_RETURN_STRING,
                                    false
                            ));
                            classHasThreat = true;
                        }

                        // 3. Hardware Fingerprinting: Settings.Secure.getString(android_id)
                        else if (SETTINGS_SECURE.equals(defClass) && ("getString".equals(mName) || "getStringForUser".equals(mName))) {
                            int keyReg = getArgumentRegister(inst, 1);
                            if (keyReg >= 0) {
                                String key = resolveKeyString(keyReg, stringRegisters);
                                if ("android_id".equalsIgnoreCase(key)) {
                                    report.addThreat(new DetectedThreat(
                                            DetectedThreat.Category.HARDWARE_FINGERPRINT,
                                            "Android ID Query (Settings.Secure)",
                                            "Reads permanent Android hardware device ID.",
                                            classType,
                                            method.getName(),
                                            DetectedThreat.ExcisionType.BLANK_RETURN_STRING,
                                            false
                                    ));
                                    classHasThreat = true;
                                }
                            }
                        }

                        // 4. Hardware Fingerprinting: MediaDrm / Widevine ID
                        else if ("Landroid/media/MediaDrm;".equals(defClass)
                                && ("getPropertyByteArray".equals(mName) || "getPropertyString".equals(mName))) {
                            report.addThreat(new DetectedThreat(
                                    DetectedThreat.Category.HARDWARE_FINGERPRINT,
                                    "DRM / Widevine Device Fingerprinting",
                                    "Queries DRM security level or hardware-backed device unique ID.",
                                    classType,
                                    method.getName(),
                                    DetectedThreat.ExcisionType.BLANK_RETURN_STRING,
                                    false
                            ));
                            classHasThreat = true;
                        }

                        // 5. Surveillance: Installed Packages Enumeration
                        else if ("Landroid/content/pm/PackageManager;".equals(defClass)
                                && ("getInstalledPackages".equals(mName) || "getInstalledApplications".equals(mName))) {
                            report.addThreat(new DetectedThreat(
                                    DetectedThreat.Category.SURVEILLANCE,
                                    "Installed Packages Enumeration",
                                    "Snoops on other installed applications on the user's device.",
                                    classType,
                                    method.getName(),
                                    DetectedThreat.ExcisionType.NOP_INVOKE,
                                    false
                            ));
                            classHasThreat = true;
                        }

                        // 6. Surveillance: ADB / Developer Options Detection
                        else if ((SETTINGS_GLOBAL.equals(defClass) || SETTINGS_SECURE.equals(defClass) || SETTINGS_SYSTEM.equals(defClass))
                                && ("getInt".equals(mName) || "getLong".equals(mName))) {
                            int keyReg = getArgumentRegister(inst, 1);
                            if (keyReg >= 0) {
                                String key = resolveKeyString(keyReg, stringRegisters);
                                if (key != null && ADB_SETTINGS_KEYS.contains(key)) {
                                    report.addThreat(new DetectedThreat(
                                            DetectedThreat.Category.SURVEILLANCE,
                                            "Developer Mode / ADB Detection (" + key + ")",
                                            "Checks if ADB debugging or developer settings are active.",
                                            classType,
                                            method.getName(),
                                            DetectedThreat.ExcisionType.FORCE_INT_ZERO,
                                            false
                                    ));
                                    classHasThreat = true;
                                }
                            }
                        }

                        // 7. Surveillance: SystemProperties.get(ro.debuggable / service.adb.root)
                        else if (SYSTEM_PROPERTIES.equals(defClass) && "get".equals(mName)) {
                            int keyReg = getArgumentRegister(inst, 0);
                            if (keyReg >= 0) {
                                String key = resolveKeyString(keyReg, stringRegisters);
                                if (key != null && ADB_PROPERTY_KEYS.contains(key)) {
                                    report.addThreat(new DetectedThreat(
                                            DetectedThreat.Category.SURVEILLANCE,
                                            "System Property Root/Debug Probe (" + key + ")",
                                            "Inspects system build properties to detect rooted or debuggable ROM.",
                                            classType,
                                            method.getName(),
                                            DetectedThreat.ExcisionType.BLANK_RETURN_STRING,
                                            false
                                    ));
                                    classHasThreat = true;
                                }
                            }
                        }

                        // 8. Surveillance: Root command execution (Runtime.exec / ProcessBuilder)
                        else if (("Ljava/lang/Runtime;".equals(defClass) && "exec".equals(mName))
                                || ("Ljava/lang/ProcessBuilder;".equals(defClass) && "start".equals(mName))) {
                            report.addThreat(new DetectedThreat(
                                    DetectedThreat.Category.SURVEILLANCE,
                                    "Command Execution / Shell Probe",
                                    "Spawns Linux shell process, commonly used to probe su/mount/getprop.",
                                    classType,
                                    method.getName(),
                                    DetectedThreat.ExcisionType.NOP_INVOKE,
                                    false
                            ));
                            classHasThreat = true;
                        }

                        // 9. Information Leakage: android.util.Log
                        else if (LOG_CLASS.equals(defClass)) {
                            report.addThreat(new DetectedThreat(
                                    DetectedThreat.Category.LOG_LEAK,
                                    "Debug Log Leak (android.util.Log." + mName + ")",
                                    "Logs debug/PII information to system logcat in production.",
                                    classType,
                                    method.getName(),
                                    DetectedThreat.ExcisionType.NOP_INVOKE,
                                    false
                            ));
                            classHasThreat = true;
                        }

                        // 10. Hardware Fingerprinting: Build.getSerial()
                        else if (BUILD_CLASS.equals(defClass) && "getSerial".equals(mName)) {
                            report.addThreat(new DetectedThreat(
                                    DetectedThreat.Category.HARDWARE_FINGERPRINT,
                                    "Hardware Serial (Build.getSerial)",
                                    "Queries the hardware serial number.",
                                    classType,
                                    method.getName(),
                                    DetectedThreat.ExcisionType.BLANK_RETURN_STRING,
                                    false
                            ));
                            classHasThreat = true;
                        }

                        // 11. Hardware Fingerprinting: WifiInfo.getMacAddress()
                        else if (WIFI_INFO_CLASS.equals(defClass) && "getMacAddress".equals(mName)) {
                            report.addThreat(new DetectedThreat(
                                    DetectedThreat.Category.HARDWARE_FINGERPRINT,
                                    "WiFi MAC Address (WifiInfo.getMacAddress)",
                                    "Queries the Wi-Fi MAC address used for fingerprinting.",
                                    classType,
                                    method.getName(),
                                    DetectedThreat.ExcisionType.BLANK_RETURN_STRING,
                                    false
                            ));
                            classHasThreat = true;
                        }
                    }
                }
            }
        }

        if (classHasThreat) {
            report.invasiveClassesCount++;
        }
    }

    private static String extractSdkName(String prefix) {
        String[] parts = prefix.split("/");
        return parts[parts.length - 1];
    }

    private static int getArgumentRegister(Instruction inst, int argIndex) {
        if (inst instanceof FiveRegisterInstruction) {
            FiveRegisterInstruction fri = (FiveRegisterInstruction) inst;
            return switch (argIndex) {
                case 0 -> fri.getRegisterC();
                case 1 -> fri.getRegisterD();
                case 2 -> fri.getRegisterE();
                case 3 -> fri.getRegisterF();
                case 4 -> fri.getRegisterG();
                default -> -1;
            };
        } else if (inst instanceof RegisterRangeInstruction) {
            RegisterRangeInstruction rri = (RegisterRangeInstruction) inst;
            if (argIndex < rri.getRegisterCount()) {
                return rri.getStartRegister() + argIndex;
            }
        }
        return -1;
    }

    /**
     * Same-block tracked assignment only: the forward string-register map is cleared at
     * branches, labels (branch/handler targets), switch payloads and register overwrites,
     * so an unresolved key yields no threat. No backward scan of nearby instructions.
     */
    private static String resolveKeyString(int keyReg, Map<Integer, String> stringRegisters) {
        return stringRegisters != null ? stringRegisters.get(keyReg) : null;
    }

    private static byte[] readAll(InputStream is) throws Exception {
        try (is; ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = is.read(buf)) != -1) bos.write(buf, 0, n);
            return bos.toByteArray();
        }
    }
}
