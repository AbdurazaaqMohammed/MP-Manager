package io.github.abdurazaaqmohammed.domain.privacy;

import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.builder.BuilderInstruction;
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21c;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21s;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction31c;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction31i;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction51l;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.dexbacked.raw.HeaderItem;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Field;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.OffsetInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction;
import com.android.tools.smali.dexlib2.iface.reference.FieldReference;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.dexlib2.iface.reference.StringReference;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference;
import com.android.tools.smali.dexlib2.writer.io.MemoryDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.reandroid.apk.APKLogger;
import com.reandroid.apk.ApkModule;
import com.reandroid.archive.ByteInputSource;
import com.reandroid.archive.InputSource;
import com.reandroid.archive.ZipEntryMap;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;

/**
 * High-performance in-memory Dalvik bytecode mutation engine for privacy hardening.
 * Applies surgical opcode transformations to strip telemetry, blank hardware identifiers,
 * neutralize ad tracking, and mask developer/root environment checks without requiring device root.
 */
public final class PrivacyBytecodeEngine {

    private PrivacyBytecodeEngine() {}

    private static final String LOG_CLASS = "Landroid/util/Log;";
    private static final Set<String> LOG_METHODS = new HashSet<>(Arrays.asList(
            "v", "d", "i", "w", "e", "wtf", "println"
    ));

    private static final String TELEPHONY_MANAGER = "Landroid/telephony/TelephonyManager;";
    private static final Set<String> TELEPHONY_GETTERS = new HashSet<>(Arrays.asList(
            "getDeviceId", "getImei", "getMeid", "getSubscriberId",
            "getLine1Number", "getSimSerialNumber", "getDeviceSoftwareVersion"
    ));

    private static final String ADVERTISING_INFO = "Lcom/google/android/gms/ads/identifier/AdvertisingIdClient$Info;";
    private static final String SETTINGS_SECURE = "Landroid/provider/Settings$Secure;";
    private static final String SETTINGS_GLOBAL = "Landroid/provider/Settings$Global;";
    private static final String SETTINGS_SYSTEM = "Landroid/provider/Settings$System;";
    private static final String SYSTEM_PROPERTIES = "Landroid/os/SystemProperties;";
    private static final String BUILD_CLASS = "Landroid/os/Build;";
    private static final String WIFI_INFO_CLASS = "Landroid/net/wifi/WifiInfo;";
    private static final String NETWORK_INTERFACE_CLASS = "Ljava/net/NetworkInterface;";
    private static final String WORK_MANAGER_CLASS = "Landroidx/work/WorkManager;";

    private static final String[] PURE_TRACKER_PACKAGES = {
            "Lcom/cujo/otm/telemetry/",
            "Lcom/appsflyer/",
            "Lcom/adjust/sdk/",
            "Lcom/google/firebase/analytics/",
            "Lcom/google/firebase/crashlytics/",
            "Lcom/branch/io/",
            "Lio/branch/",
            "Lcom/kochava/base/",
            "Lcom/kochava/",
            "Lcom/singular/sdk/",
            "Lcom/threatmetrix/",
            "Lcom/facebook/appevents/",
            "Lcom/segment/",
            "Lcom/amplitude/",
            "Lcom/mixpanel/",
            "Lcom/flurry/",
            "Lcom/clevertap/",
            "Lcom/webengage/",
            "Lcom/unity3d/services/analytics/"
    };

    private static final Set<String> ADB_SETTINGS_KEYS = new HashSet<>(Arrays.asList(
            "adb_enabled", "development_settings_enabled", "adb_wifi_enabled", "wireless_debugging_enabled"
    ));

    private static final Set<String> ADB_PROPERTY_KEYS = new HashSet<>(Arrays.asList(
            "ro.debuggable", "service.adb.root"
    ));

    private static final Pattern TELEMETRY_WORKER_PATTERN = Pattern.compile(
            ".*(analytics|telemetry|tracker|tracking|metric|cujo|otm).*",
            Pattern.CASE_INSENSITIVE
    );

    public static final String WORKER_RESULT_CLASS = "Landroidx/work/ListenableWorker$Result;";

    public static class MethodTransformationResult {
        public final boolean modified;
        public final PrivacyStats stats;
        public final Method method;

        public MethodTransformationResult(boolean modified, PrivacyStats stats, Method method) {
            this.modified = modified;
            this.stats = stats;
            this.method = method;
        }
    }

    /**
     * Sanitizes a single MethodImplementation according to the supplied PrivacyOptions.
     */
    public static MethodTransformationResult sanitizeMethod(Method method, PrivacyOptions options) {
        if (options == null) options = PrivacyOptions.all();
        MethodImplementation impl = method.getImplementation();
        if (impl == null) {
            return new MethodTransformationResult(false, new PrivacyStats(), method);
        }

        MutableMethodImplementation mutable = new MutableMethodImplementation(impl);
        List<BuilderInstruction> instructions = mutable.getInstructions();
        PrivacyStats stats = new PrivacyStats();
        boolean modified = false;

        boolean blankHardwareSerial = options.blankHardwareSerial;
        boolean blankWifiMac = options.blankWifiMac;
        boolean suppressPeriodicWork = options.suppressPeriodicWorkEnqueue;

        Map<Integer, String> stringRegisters = new HashMap<>();
        // Instructions that are branch targets (labels) merge control flow: any const-string
        // tracked before the label may not hold on the path that jumps straight to it.
        Set<Integer> labelIndexes = computeLabelIndexes(instructions, impl);

        for (int i = 0; i < instructions.size(); i++) {
            Instruction inst = instructions.get(i);
            Opcode op = inst.getOpcode();
            if (labelIndexes.contains(i)) {
                stringRegisters.clear();
            }

            // Track string registers for key-matching and invalidate stale mappings across overwrites/branches
            if (op == Opcode.CONST_STRING || op == Opcode.CONST_STRING_JUMBO) {
                if (inst instanceof OneRegisterInstruction && inst instanceof ReferenceInstruction) {
                    int reg = ((OneRegisterInstruction) inst).getRegisterA();
                    Object ref = ((ReferenceInstruction) inst).getReference();
                    if (ref instanceof StringReference) {
                        String sVal = ((StringReference) ref).getString();
                        stringRegisters.put(reg, sVal);
                        if (options.sinkholeAiDomains && DomainSinkholer.isAiEndpoint(sVal)) {
                            String replacement = DomainSinkholer.replacementFor(sVal);
                            mutable.replaceInstruction(i, createConstString(op, reg, replacement));
                            stats.aiEndpointsSinkholed++;
                            modified = true;
                            stringRegisters.put(reg, replacement);
                        } else if (options.sinkholeTelemetryDomains && DomainSinkholer.isTelemetryEndpoint(sVal)) {
                            String replacement = DomainSinkholer.replacementFor(sVal);
                            mutable.replaceInstruction(i, createConstString(op, reg, replacement));
                            stats.telemetryDomainsSinkholed++;
                            modified = true;
                            stringRegisters.put(reg, replacement);
                        }
                    } else {
                        stringRegisters.remove(reg);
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
            } else if (inst instanceof OffsetInstruction || !op.canContinue() || op == Opcode.PACKED_SWITCH || op == Opcode.SPARSE_SWITCH
                    || op == Opcode.PACKED_SWITCH_PAYLOAD || op == Opcode.SPARSE_SWITCH_PAYLOAD) {
                stringRegisters.clear();
            } else if (op.setsRegister() && inst instanceof OneRegisterInstruction) {
                int dest = ((OneRegisterInstruction) inst).getRegisterA();
                stringRegisters.remove(dest);
                if (op.setsWideRegister()) {
                    stringRegisters.remove(dest + 1);
                }
            }

            // 1. Log Stripping (android.util.Log)
            if (options.stripLogging && isInvokeStatic(op)) {
                if (inst instanceof ReferenceInstruction) {
                    Object ref = ((ReferenceInstruction) inst).getReference();
                    if (ref instanceof MethodReference) {
                        MethodReference mr = (MethodReference) ref;
                        if (LOG_CLASS.equals(mr.getDefiningClass()) && LOG_METHODS.contains(mr.getName()) && "I".equals(mr.getReturnType())) {
                            mutable.replaceInstruction(i, new BuilderInstruction10x(Opcode.NOP));
                            stats.logCallsStripped++;
                            modified = true;

                            if (i + 1 < instructions.size()) {
                                Instruction next = instructions.get(i + 1);
                                if (next.getOpcode() == Opcode.MOVE_RESULT && next instanceof OneRegisterInstruction) {
                                    int resReg = ((OneRegisterInstruction) next).getRegisterA();
                                    mutable.replaceInstruction(i + 1, createConstInt(resReg, 0));
                                }
                            }
                        }
                    }
                }
            }

            // 2. Empty Telephony Identifiers (IMEI, SIM serial, Phone number)
            if (options.emptyTelephonyIds && isInvokeVirtualOrInterface(op)) {
                if (inst instanceof ReferenceInstruction) {
                    Object ref = ((ReferenceInstruction) inst).getReference();
                    if (ref instanceof MethodReference) {
                        MethodReference mr = (MethodReference) ref;
                        if (TELEPHONY_MANAGER.equals(mr.getDefiningClass())
                                && TELEPHONY_GETTERS.contains(mr.getName())
                                && "Ljava/lang/String;".equals(mr.getReturnType())) {
                            if (i + 1 < instructions.size()) {
                                Instruction next = instructions.get(i + 1);
                                if (next.getOpcode() == Opcode.MOVE_RESULT_OBJECT && next instanceof OneRegisterInstruction) {
                                    int resReg = ((OneRegisterInstruction) next).getRegisterA();
                                    mutable.replaceInstruction(i + 1, new BuilderInstruction21c(
                                            Opcode.CONST_STRING,
                                            resReg,
                                            new ImmutableStringReference("")
                                    ));
                                    stats.telephonyGettersBlanked++;
                                    modified = true;
                                    stringRegisters.put(resReg, "");
                                }
                            }
                        }
                    }
                }
            }

            // 3. Neutralize Advertising & Device Identifiers. Advertising-ID patches are
            // gated by neutralizeAdIds alone; the android_id patch additionally honours
            // blankAndroidId so a selected android_id threat enables it on its own.
            if (options.neutralizeAdIds || options.blankAndroidId) {
                if (inst instanceof ReferenceInstruction) {
                    Object ref = ((ReferenceInstruction) inst).getReference();
                    if (ref instanceof MethodReference) {
                        MethodReference mr = (MethodReference) ref;
                        // AdvertisingIdClient$Info.getId() -> ""
                        if (options.neutralizeAdIds && ADVERTISING_INFO.equals(mr.getDefiningClass()) && "getId".equals(mr.getName()) && "Ljava/lang/String;".equals(mr.getReturnType())) {
                            if (i + 1 < instructions.size()) {
                                Instruction next = instructions.get(i + 1);
                                if (next.getOpcode() == Opcode.MOVE_RESULT_OBJECT && next instanceof OneRegisterInstruction) {
                                    int resReg = ((OneRegisterInstruction) next).getRegisterA();
                                    mutable.replaceInstruction(i + 1, new BuilderInstruction21c(
                                            Opcode.CONST_STRING,
                                            resReg,
                                            new ImmutableStringReference("")
                                    ));
                                    stats.adIdsNeutralized++;
                                    modified = true;
                                    stringRegisters.put(resReg, "");
                                }
                            }
                        }
                        // AdvertisingIdClient$Info.isLimitAdTrackingEnabled() -> 1 (true)
                        else if (options.neutralizeAdIds && ADVERTISING_INFO.equals(mr.getDefiningClass()) && "isLimitAdTrackingEnabled".equals(mr.getName()) && "Z".equals(mr.getReturnType())) {
                            if (i + 1 < instructions.size()) {
                                Instruction next = instructions.get(i + 1);
                                if (next.getOpcode() == Opcode.MOVE_RESULT && next instanceof OneRegisterInstruction) {
                                    int resReg = ((OneRegisterInstruction) next).getRegisterA();
                                    mutable.replaceInstruction(i + 1, createConstInt(resReg, 1));
                                    stats.adIdsNeutralized++;
                                    modified = true;
                                }
                            }
                        }
                        // Settings.Secure.getString(..., "android_id") -> ""
                        else if (SETTINGS_SECURE.equals(mr.getDefiningClass())
                                && ("getString".equals(mr.getName()) || "getStringForUser".equals(mr.getName()))
                                && "Ljava/lang/String;".equals(mr.getReturnType())) {
                            int keyReg = getArgumentRegister(inst, 1);
                            if (keyReg >= 0) {
                                String key = resolveKeyString(keyReg, stringRegisters);
                                if ("android_id".equalsIgnoreCase(key)) {
                                    if (i + 1 < instructions.size()) {
                                        Instruction next = instructions.get(i + 1);
                                        if (next.getOpcode() == Opcode.MOVE_RESULT_OBJECT && next instanceof OneRegisterInstruction) {
                                            int resReg = ((OneRegisterInstruction) next).getRegisterA();
                                            mutable.replaceInstruction(i + 1, new BuilderInstruction21c(
                                                    Opcode.CONST_STRING,
                                                    resReg,
                                                    new ImmutableStringReference("")
                                            ));
                                            stats.adIdsNeutralized++;
                                            modified = true;
                                            stringRegisters.put(resReg, "");
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. Developer Mode & ADB Masker
            if (options.maskDeveloperMode) {
                if (inst instanceof ReferenceInstruction) {
                    Object ref = ((ReferenceInstruction) inst).getReference();
                    if (ref instanceof MethodReference) {
                        MethodReference mr = (MethodReference) ref;
                        String defClass = mr.getDefiningClass();

                        // Settings.Global/Secure/System.getInt/getLong
                        if (SETTINGS_GLOBAL.equals(defClass) || SETTINGS_SECURE.equals(defClass) || SETTINGS_SYSTEM.equals(defClass)) {
                            if ("getInt".equals(mr.getName()) || "getLong".equals(mr.getName())) {
                                int keyReg = getArgumentRegister(inst, 1);
                                if (keyReg >= 0) {
                                    String key = resolveKeyString(keyReg, stringRegisters);
                                    if (key != null && ADB_SETTINGS_KEYS.contains(key)) {
                                        if (i + 1 < instructions.size()) {
                                            Instruction next = instructions.get(i + 1);
                                            if (next.getOpcode() == Opcode.MOVE_RESULT && next instanceof OneRegisterInstruction) {
                                                int resReg = ((OneRegisterInstruction) next).getRegisterA();
                                                mutable.replaceInstruction(i + 1, createConstInt(resReg, 0));
                                                stats.devModeChecksMasked++;
                                                modified = true;
                                            } else if (next.getOpcode() == Opcode.MOVE_RESULT_WIDE && next instanceof OneRegisterInstruction) {
                                                int resReg = ((OneRegisterInstruction) next).getRegisterA();
                                                mutable.replaceInstruction(i + 1, createConstWide(resReg, 0L));
                                                stats.devModeChecksMasked++;
                                                modified = true;
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        // SystemProperties.get("ro.debuggable" | "service.adb.root") -> "0"
                        else if (SYSTEM_PROPERTIES.equals(defClass) && "get".equals(mr.getName()) && "Ljava/lang/String;".equals(mr.getReturnType())) {
                            int keyReg = getArgumentRegister(inst, 0);
                            if (keyReg >= 0) {
                                String key = resolveKeyString(keyReg, stringRegisters);
                                if (key != null && ADB_PROPERTY_KEYS.contains(key)) {
                                    if (i + 1 < instructions.size()) {
                                        Instruction next = instructions.get(i + 1);
                                        if (next.getOpcode() == Opcode.MOVE_RESULT_OBJECT && next instanceof OneRegisterInstruction) {
                                            int resReg = ((OneRegisterInstruction) next).getRegisterA();
                                            mutable.replaceInstruction(i + 1, new BuilderInstruction21c(
                                                    Opcode.CONST_STRING,
                                                    resReg,
                                                    new ImmutableStringReference("0")
                                            ));
                                            stats.devModeChecksMasked++;
                                            modified = true;
                                            stringRegisters.put(resReg, "0");
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 5. AI experiment forcing was removed: eligibility stubbing (sanitizeClass) is the AI mechanism.

            // 6. Aggressive Hardware Fingerprinting Nullification
            // Build.SERIAL static field -> const-string ""
            if (blankHardwareSerial && op == Opcode.SGET_OBJECT) {
                if (inst instanceof OneRegisterInstruction && inst instanceof ReferenceInstruction) {
                    Object ref = ((ReferenceInstruction) inst).getReference();
                    if (ref instanceof FieldReference) {
                        FieldReference fr = (FieldReference) ref;
                        if (BUILD_CLASS.equals(fr.getDefiningClass())
                                && "SERIAL".equals(fr.getName())
                                && "Ljava/lang/String;".equals(fr.getType())) {
                            int reg = ((OneRegisterInstruction) inst).getRegisterA();
                            mutable.replaceInstruction(i, new BuilderInstruction21c(
                                    Opcode.CONST_STRING,
                                    reg,
                                    new ImmutableStringReference("")
                            ));
                            stats.hardwareIdentifiersBlanked++;
                            modified = true;
                            stringRegisters.put(reg, "");
                        }
                    }
                }
            }

            // Build.getSerial() static method -> NOP invoke + const-string ""
            if (blankHardwareSerial && isInvokeStatic(op)) {
                if (inst instanceof ReferenceInstruction) {
                    Object ref = ((ReferenceInstruction) inst).getReference();
                    if (ref instanceof MethodReference) {
                        MethodReference mr = (MethodReference) ref;
                        if (BUILD_CLASS.equals(mr.getDefiningClass())
                                && "getSerial".equals(mr.getName())
                                && "Ljava/lang/String;".equals(mr.getReturnType())) {
                            mutable.replaceInstruction(i, new BuilderInstruction10x(Opcode.NOP));
                            stats.hardwareIdentifiersBlanked++;
                            modified = true;

                            if (i + 1 < instructions.size()) {
                                Instruction next = instructions.get(i + 1);
                                if (next.getOpcode() == Opcode.MOVE_RESULT_OBJECT && next instanceof OneRegisterInstruction) {
                                    int resReg = ((OneRegisterInstruction) next).getRegisterA();
                                    mutable.replaceInstruction(i + 1, new BuilderInstruction21c(
                                            Opcode.CONST_STRING,
                                            resReg,
                                            new ImmutableStringReference("")
                                    ));
                                    stringRegisters.put(resReg, "");
                                }
                            }
                        }
                    }
                }
            }

            // WifiInfo (getMacAddress, getSSID, getBSSID) & NetworkInterface (getHardwareAddress)
            if (blankWifiMac && isInvokeVirtualOrInterface(op)) {
                if (inst instanceof ReferenceInstruction) {
                    Object ref = ((ReferenceInstruction) inst).getReference();
                    if (ref instanceof MethodReference) {
                        MethodReference mr = (MethodReference) ref;
                        if (WIFI_INFO_CLASS.equals(mr.getDefiningClass()) && "Ljava/lang/String;".equals(mr.getReturnType())) {
                            String replacement = null;
                            if ("getMacAddress".equals(mr.getName())) {
                                replacement = "02:00:00:00:00:00";
                            } else if ("getSSID".equals(mr.getName())) {
                                replacement = "<unknown ssid>";
                            } else if ("getBSSID".equals(mr.getName())) {
                                replacement = "02:00:00:00:00:00";
                            }

                            if (replacement != null && i + 1 < instructions.size()) {
                                Instruction next = instructions.get(i + 1);
                                if (next.getOpcode() == Opcode.MOVE_RESULT_OBJECT && next instanceof OneRegisterInstruction) {
                                    int resReg = ((OneRegisterInstruction) next).getRegisterA();
                                    mutable.replaceInstruction(i + 1, new BuilderInstruction21c(
                                            Opcode.CONST_STRING,
                                            resReg,
                                            new ImmutableStringReference(replacement)
                                    ));
                                    stats.hardwareIdentifiersBlanked++;
                                    modified = true;
                                    stringRegisters.put(resReg, replacement);
                                }
                            }
                        } else if (NETWORK_INTERFACE_CLASS.equals(mr.getDefiningClass())
                                && "getHardwareAddress".equals(mr.getName())
                                && "[B".equals(mr.getReturnType())) {
                            if (i + 1 < instructions.size()) {
                                Instruction next = instructions.get(i + 1);
                                if (next.getOpcode() == Opcode.MOVE_RESULT_OBJECT && next instanceof OneRegisterInstruction) {
                                    int resReg = ((OneRegisterInstruction) next).getRegisterA();
                                    mutable.replaceInstruction(i + 1, createConstInt(resReg, 0));
                                    stats.hardwareIdentifiersBlanked++;
                                    modified = true;
                                    stringRegisters.remove(resReg);
                                }
                            }
                        }
                    }
                }
            }

            // 7. Aggressive WorkManager Periodic Enqueue Suppression (skip calls whose non-null Operation return is captured)
            if (suppressPeriodicWork && isInvoke(op)) {
                if (inst instanceof ReferenceInstruction) {
                    Object ref = ((ReferenceInstruction) inst).getReference();
                    if (ref instanceof MethodReference) {
                        MethodReference mr = (MethodReference) ref;
                        if (WORK_MANAGER_CLASS.equals(mr.getDefiningClass())
                                && ("enqueueUniquePeriodicWork".equals(mr.getName()) || "enqueuePeriodicWork".equals(mr.getName()))) {
                            boolean resultCaptured = (i + 1 < instructions.size())
                                    && instructions.get(i + 1).getOpcode() == Opcode.MOVE_RESULT_OBJECT;
                            if (!resultCaptured) {
                                mutable.replaceInstruction(i, new BuilderInstruction10x(Opcode.NOP));
                                stats.periodicWorkEnqueueSuppressed++;
                                modified = true;
                            }
                        }
                    }
                }
            }
        }

        if (modified) {
            Method transformed = new ImmutableMethod(
                    method.getDefiningClass(),
                    method.getName(),
                    method.getParameters(),
                    method.getReturnType(),
                    method.getAccessFlags(),
                    method.getAnnotations(),
                    method.getHiddenApiRestrictions(),
                    mutable
            );
            return new MethodTransformationResult(true, stats, transformed);
        }

        return new MethodTransformationResult(false, stats, method);
    }

    /**
     * Detects if a ClassDef extends androidx.work.Worker or ListenableWorker (or superclass contains Worker).
     */
    public static boolean isWorkManagerWorker(ClassDef classDef) {
        if (classDef == null) return false;
        String superclass = classDef.getSuperclass();
        if (superclass == null) return false;
        String normSuper = normalizeClassType(superclass);
        return "Landroidx/work/Worker;".equals(normSuper)
                || "Landroidx/work/ListenableWorker;".equals(normSuper)
                || normSuper.contains("Worker");
    }

    /**
     * Checks if a class is a WorkManager worker matching telemetry naming patterns.
     */
    public static boolean isTelemetryWorker(ClassDef classDef) {
        if (classDef == null) return false;
        if (!isWorkManagerWorker(classDef)) return false;
        String type = classDef.getType();
        return type != null && TELEMETRY_WORKER_PATTERN.matcher(type).matches();
    }

    /**
     * Checks if a class descriptor belongs to a known pure tracker package.
     */
    public static boolean isPureTrackerClass(String type) {
        if (type == null) return false;
        String norm = normalizeClassType(type);
        for (String prefix : PURE_TRACKER_PACKAGES) {
            if (norm.startsWith(prefix)) return true;
        }
        return false;
    }

    /**
     * Checks if a method is doWork() returning ListenableWorker$Result.
     */
    public static boolean isDoWorkMethod(Method method) {
        if (method == null) return false;
        return "doWork".equals(method.getName())
                && WORKER_RESULT_CLASS.equals(normalizeClassType(method.getReturnType()))
                && (method.getParameters() == null || method.getParameters().isEmpty());
    }

    /**
     * Checks if a ClassDef defines a doWork() method.
     */
    public static boolean hasDoWorkMethod(ClassDef classDef) {
        if (classDef == null) return false;
        for (Method m : classDef.getVirtualMethods()) {
            if (isDoWorkMethod(m)) return true;
        }
        for (Method m : classDef.getDirectMethods()) {
            if (isDoWorkMethod(m)) return true;
        }
        return false;
    }

    /**
     * Neutralizes doWork() implementation by replacing instructions with:
     * invoke-static {} Landroidx/work/ListenableWorker$Result;->success()Landroidx/work/ListenableWorker$Result;
     * move-result-object v0
     * return-object v0
     * Ensures registerCount >= 1.
     */
    public static MutableMethodImplementation neutralizeWorkerClass(ClassDef classDef, MutableMethodImplementation mutable, PrivacyStats stats) {
        int regCount = mutable != null ? Math.max(1, mutable.getRegisterCount()) : 1;
        MutableMethodImplementation newImpl = new MutableMethodImplementation(regCount);

        BuilderInstruction invoke = new BuilderInstruction35c(
                Opcode.INVOKE_STATIC,
                0, 0, 0, 0, 0, 0,
                new ImmutableMethodReference(
                        WORKER_RESULT_CLASS,
                        "success",
                        Collections.emptyList(),
                        WORKER_RESULT_CLASS
                )
        );
        BuilderInstruction moveResult = new BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, 0);
        BuilderInstruction returnObj = new BuilderInstruction11x(Opcode.RETURN_OBJECT, 0);

        newImpl.addInstruction(invoke);
        newImpl.addInstruction(moveResult);
        newImpl.addInstruction(returnObj);

        if (stats != null) {
            stats.backgroundWorkersNeutralized++;
        }
        return newImpl;
    }

    public static ClassDef neutralizeWorkerClass(ClassDef classDef, PrivacyOptions options, PrivacyStats stats) {
        return sanitizeClass(classDef, options, stats);
    }

    /**
     * Sanitizes all direct and virtual methods in a ClassDef. SavX eligibility stubs assume
     * the NOT_ELIGIBLE field is absent (no sget emitted) unless the caller supplies the
     * pre-pass flag via the boolean overload.
     */
    public static ClassDef sanitizeClass(ClassDef classDef, PrivacyOptions options, PrivacyStats outStats) {
        return sanitizeClass(classDef, options, outStats, false);
    }

    /**
     * Sanitizes all direct and virtual methods in a ClassDef.
     *
     * @param savxNotEligibleFieldPresent whether any dex ClassDef declares the static
     *        SavXEligibilityState.NOT_ELIGIBLE field (engine pre-pass); gates the SavX sget stub.
     *        Reachability never gates a patch: an enabled option always patches.
     */
    public static ClassDef sanitizeClass(ClassDef classDef, PrivacyOptions options, PrivacyStats outStats, boolean savxNotEligibleFieldPresent) {
        if (options == null) options = PrivacyOptions.all();
        List<Method> directMethods = new ArrayList<>();
        List<Method> virtualMethods = new ArrayList<>();
        boolean classModified = false;

        boolean isTelemetryWorker = options.neutralizeBackgroundWorkers && isTelemetryWorker(classDef);
        boolean hasWorker = isTelemetryWorker && hasDoWorkMethod(classDef);

        boolean nullifyAi = options.nullifyAiAssistants;
        boolean isAiClass = nullifyAi && AiBytecodeRules.isAiControllerClass(classDef);
        boolean stubAiEligibility = nullifyAi && options.stubAiEligibilityManagers;
        boolean neutralizeTabIngress = nullifyAi && (options.neutralizeAiTabIngress || options.neutraliseAiTabIngress);

        boolean nullifyTrackerClinit = options.mode == SanitizationMode.AGGRESSIVE
                && (options.deepStructuralAnalysis || options.nullifyTrackerClinit)
                && isPureTrackerClass(classDef.getType())
                && isSafeClinitToNullify(classDef);

        for (Method m : classDef.getDirectMethods()) {
            try {
                Method transformed = sanitizeOneMethod(classDef, m, options, outStats, isAiClass,
                        stubAiEligibility, neutralizeTabIngress, hasWorker, nullifyTrackerClinit,
                        savxNotEligibleFieldPresent, true);
                if (transformed != m) classModified = true;
                directMethods.add(transformed);
            } catch (Exception e) {
                // Per-method isolation: one bad method (incl. dexlib2 overflow) skips only itself.
                if (outStats != null) outStats.methodsSkipped++;
                directMethods.add(m);
            }
        }

        for (Method m : classDef.getVirtualMethods()) {
            try {
                Method transformed = sanitizeOneMethod(classDef, m, options, outStats, isAiClass,
                        stubAiEligibility, neutralizeTabIngress, hasWorker, nullifyTrackerClinit,
                        savxNotEligibleFieldPresent, false);
                if (transformed != m) classModified = true;
                virtualMethods.add(transformed);
            } catch (Exception e) {
                if (outStats != null) outStats.methodsSkipped++;
                virtualMethods.add(m);
            }
        }

        if (classModified) {
            if (outStats != null) outStats.classesModified++;
            return new ImmutableClassDef(
                    classDef.getType(),
                    classDef.getAccessFlags(),
                    classDef.getSuperclass(),
                    classDef.getInterfaces(),
                    classDef.getSourceFile(),
                    classDef.getAnnotations(),
                    classDef.getStaticFields(),
                    classDef.getInstanceFields(),
                    directMethods,
                    virtualMethods
            );
        }

        return classDef;
    }

    private static Method sanitizeOneMethod(ClassDef classDef, Method m, PrivacyOptions options, PrivacyStats outStats,
                                            boolean isAiClass, boolean stubAiEligibility, boolean neutralizeTabIngress,
                                            boolean hasWorker, boolean nullifyTrackerClinit,
                                            boolean savxNotEligibleFieldPresent, boolean direct) {
        if (direct && nullifyTrackerClinit && "<clinit>".equals(m.getName())) {
            MutableMethodImplementation newImpl = new MutableMethodImplementation(0);
            newImpl.addInstruction(new BuilderInstruction10x(Opcode.RETURN_VOID));
            Method rewritten = new ImmutableMethod(
                    m.getDefiningClass(),
                    m.getName(),
                    m.getParameters(),
                    m.getReturnType(),
                    m.getAccessFlags(),
                    m.getAnnotations(),
                    m.getHiddenApiRestrictions(),
                    newImpl
            );
            if (outStats != null) {
                outStats.trackerClinitSanitized++;
            }
            return rewritten;
        } else if (hasWorker && isDoWorkMethod(m)) {
            MutableMethodImplementation mutable = m.getImplementation() != null
                    ? new MutableMethodImplementation(m.getImplementation())
                    : null;
            MutableMethodImplementation newImpl = neutralizeWorkerClass(classDef, mutable, outStats);
            int flags = m.getAccessFlags() & ~(AccessFlags.ABSTRACT.getValue() | AccessFlags.NATIVE.getValue());
            return new ImmutableMethod(
                    m.getDefiningClass(),
                    m.getName(),
                    m.getParameters(),
                    m.getReturnType(),
                    flags,
                    m.getAnnotations(),
                    m.getHiddenApiRestrictions(),
                    newImpl
            );
        } else if (stubAiEligibility && AiBytecodeRules.isEligibilityMethod(m, isAiClass)) {
            Method stubbed = AiBytecodeRules.nullifyEligibilityMethod(m, outStats, isAiClass, savxNotEligibleFieldPresent);
            return stubbed != null ? stubbed : m;
        } else if (neutralizeTabIngress && AiBytecodeRules.isTabIngressMethod(m, classDef.getType())) {
            Method stubbed = AiBytecodeRules.nullifyTabIngressMethod(m, outStats);
            return stubbed != null ? stubbed : m;
        } else {
            MethodTransformationResult result = sanitizeMethod(m, options);
            if (result.modified) {
                if (outStats != null) outStats.merge(result.stats);
                return result.method;
            }
            return m;
        }
    }

    /**
     * Sanitizes an entire DEX file in-place or to a new destination.
     */
    public static PrivacyStats sanitizeDex(File dexIn, File dexOut, PrivacyOptions options) throws Exception {
        ReGatewayHolder.gateway().dexSanitizeService().repairHeader(dexIn);
        DexBackedDexFile dex = DexFileFactory.loadDexFile(dexIn, null);
        boolean savxPresent = anyDeclaresSavxNotEligibleField(dex.getClasses());
        DexPool pool = new DexPool(dex.getOpcodes());
        PrivacyStats stats = new PrivacyStats();

        for (ClassDef classDef : dex.getClasses()) {
            ClassDef sanitized = sanitizeClass(classDef, options, stats, savxPresent);
            pool.internClass(ReGatewayHolder.gateway().dexSanitizeService().strip(sanitized));
        }

        if (stats.totalMutations() > 0) {
            MemoryDataStore store = new MemoryDataStore();
            pool.writeTo(store);
            byte[] data = Arrays.copyOf(store.getData(), store.getSize());
            verifyDex(data);
            File parent = dexOut.getParentFile();
            if (parent != null) parent.mkdirs();
            try (OutputStream os = new FileOutputStream(dexOut)) {
                os.write(data);
            }
        }

        return stats;
    }

    /**
     * Orchestrates multi-DEX streaming sanitization with granular audit reporting.
     * Pass 1: cross-DEX pre-pass collecting only whether some ClassDef declares the static
     * SavX NOT_ELIGIBLE field (gates the SavX sget stub). No reachability gating: an enabled
     * option always patches, because manifest/reflective/virtual references defeat any index.
     * Pass 2: bytecode mutation, DEX assembly, and post-write verification of each rewritten dex.
     */
    public static PrivacyAuditReport sanitizeApkWithAudit(File apkIn, File apkOut, PrivacyOptions options, APKLogger logger) throws Exception {
        return sanitizeApkWithAudit(apkIn, apkOut, options, logger, null);
    }

    /**
     * Orchestrates multi-DEX streaming sanitization with granular audit reporting and
     * cooperative cancellation checkpoints between DEX scans, mutations, and APK repacking.
     */
    public static PrivacyAuditReport sanitizeApkWithAudit(File apkIn, File apkOut, PrivacyOptions options, APKLogger logger, Runnable checkpoint) throws Exception {
        if (options == null) options = PrivacyOptions.all();

        try (ApkModule module = ApkModule.loadApkFile(apkIn)) {
            module.setLoadDefaultFramework(false);

            // Pass 1 (SavX field pre-pass): stream classes*.dex looking for the declaring class.
            boolean savxNotEligiblePresent = false;
            for (InputSource source : module.getInputSources()) {
                if (savxNotEligiblePresent) break;
                if (checkpoint != null) checkpoint.run();
                String name = source.getName();
                if (!name.matches("classes\\d*\\.dex")) continue;

                byte[] dexBytes = readAll(source.openStream());
                DexBackedDexFile dex = new DexBackedDexFile(opcodesForDex(dexBytes), dexBytes);
                dexBytes = null;
                savxNotEligiblePresent = anyDeclaresSavxNotEligibleField(dex.getClasses());
                dex = null;
            }

            // Pass 2 (Mutation): stream classes*.dex, patching whenever an option is enabled.
            PrivacyStats totalStats = new PrivacyStats();

            for (InputSource source : module.getInputSources()) {
                if (checkpoint != null) checkpoint.run();
                String name = source.getName();
                if (!name.matches("classes\\d*\\.dex")) continue;

                byte[] dexBytes = readAll(source.openStream());
                DexBackedDexFile dex = new DexBackedDexFile(opcodesForDex(dexBytes), dexBytes);
                dexBytes = null;
                List<ClassDef> transformedClasses = new ArrayList<>();
                PrivacyStats dexStats = new PrivacyStats();
                boolean anyClassChanged = false;

                for (ClassDef classDef : dex.getClasses()) {
                    ClassDef sanitized = sanitizeClass(classDef, options, dexStats, savxNotEligiblePresent);
                    if (sanitized != classDef) {
                        anyClassChanged = true;
                    }
                    transformedClasses.add(sanitized);
                }

                totalStats.merge(dexStats);

                if (anyClassChanged) {
                    DexPool pool = new DexPool(dex.getOpcodes());
                    dex = null;
                    for (ClassDef c : transformedClasses) {
                        pool.internClass(ReGatewayHolder.gateway().dexSanitizeService().strip(c));
                    }
                    transformedClasses.clear();
                    MemoryDataStore store = new MemoryDataStore();
                    pool.writeTo(store);
                    byte[] rewrittenDex = Arrays.copyOf(store.getData(), store.getSize());
                    store = null;
                    // Fail this dex before it enters the module if the rewrite does not re-parse.
                    verifyDex(rewrittenDex);
                    module.add(new ByteInputSource(rewrittenDex, name));
                    if (logger != null) {
                        logger.logMessage("Sanitized " + name + ": " + dexStats.totalMutations() + " privacy mutations");
                    }
                } else {
                    transformedClasses.clear();
                }
            }

            // Module A (Telemetry & Hardware Fingerprinting)
            int telemetryMutations = totalStats.telemetryTotalMutations();
            ModuleAuditResult.Status telemetryStatus;
            String telemetryMsg;
            if (telemetryMutations > 0) {
                telemetryStatus = ModuleAuditResult.Status.SUCCESS;
                telemetryMsg = "Applied " + telemetryMutations + " telemetry mutations";
            } else {
                telemetryStatus = ModuleAuditResult.Status.NOT_DETECTED;
                telemetryMsg = "No telemetry targets detected";
            }
            ModuleAuditResult telemetryResult = new ModuleAuditResult(
                    "Module A: Telemetry",
                    telemetryStatus,
                    telemetryMutations,
                    0,
                    telemetryMsg
            );

            // Module B (AI & Assistant Nullification)
            int aiMutations = totalStats.aiTotalMutations();
            ModuleAuditResult.Status aiStatus;
            String aiMsg;
            if (aiMutations > 0) {
                aiStatus = ModuleAuditResult.Status.SUCCESS;
                aiMsg = "Applied " + aiMutations + " AI assistant mutations";
            } else {
                aiStatus = ModuleAuditResult.Status.NOT_DETECTED;
                aiMsg = "No AI assistant targets detected";
            }
            ModuleAuditResult aiResult = new ModuleAuditResult(
                    "Module B: AI & Assistants",
                    aiStatus,
                    aiMutations,
                    0,
                    aiMsg
            );

            // Compute overall status: If total mutations > 0, SUCCESS. If total mutations == 0, WARNING_ZERO_MUTATIONS.
            ModuleAuditResult.Status overallStatus;
            if (totalStats.totalMutations() > 0) {
                overallStatus = ModuleAuditResult.Status.SUCCESS;
            } else {
                overallStatus = ModuleAuditResult.Status.WARNING_ZERO_MUTATIONS;
            }

            // Only strip stale signatures, rewrite, and zipalign when actual DEX mutations occurred
            if (apkOut != null && totalStats.totalMutations() > 0) {
                if (checkpoint != null) checkpoint.run();
                ZipEntryMap zipMap = module.getZipEntryMap();
                zipMap.removeIf(Pattern.compile("(?i)^META-INF/(MANIFEST\\.MF|.*\\.(SF|RSA|DSA|EC))$"));
                zipMap.remove("stamp-cert-sha256");
                module.setApkSignatureBlock(null);
                File parent = apkOut.getParentFile();
                if (parent != null) parent.mkdirs();
                try {
                    module.writeApk(apkOut);
                    ApkZipAlignUtil.ensureInstallable(apkOut);
                } catch (Throwable writeErr) {
                    //noinspection ResultOfMethodCallIgnored
                    if (apkOut.exists()) apkOut.delete();
                    throw writeErr;
                }
            }

            PrivacyAuditReport report = new PrivacyAuditReport();
            report.sanitizationStats = totalStats;
            report.telemetryModuleResult = telemetryResult;
            report.aiModuleResult = aiResult;
            report.overallSanitizationStatus = overallStatus;

            return report;
        }
    }

    /**
     * Sanitizes all classes*.dex entries inside an APK, writing to a new output APK.
     */
    public static PrivacyStats sanitizeApk(File apkIn, File apkOut, PrivacyOptions options, APKLogger logger) throws Exception {
        return sanitizeApkWithAudit(apkIn, apkOut, options, logger).getSanitizationStats();
    }

    // --- Helper Utilities ---

    public static BuilderInstruction createConstString(Opcode originalOp, int reg, String value) {
        if (originalOp == Opcode.CONST_STRING_JUMBO) {
            return new BuilderInstruction31c(Opcode.CONST_STRING_JUMBO, reg, new ImmutableStringReference(value));
        }
        return new BuilderInstruction21c(Opcode.CONST_STRING, reg, new ImmutableStringReference(value));
    }

    private static boolean isSafeClinitToNullify(ClassDef classDef) {
        if (classDef == null) return false;
        if ((classDef.getAccessFlags() & AccessFlags.ENUM.getValue()) != 0) return false;
        if ("Ljava/lang/Enum;".equals(classDef.getSuperclass())) return false;
        for (Field f : classDef.getStaticFields()) {
            if ((f.getAccessFlags() & AccessFlags.ENUM.getValue()) != 0) return false;
            String fname = f.getName();
            if ("INSTANCE".equals(fname) || "$VALUES".equals(fname)) return false;
            String ftype = f.getType();
            if (ftype != null && (ftype.equals(classDef.getType()) || ftype.startsWith("["))) {
                return false;
            }
        }
        return true;
    }

    public static BuilderInstruction createConstInt(int reg, int value) {
        if (reg <= 15 && value >= -8 && value <= 7) {
            return new BuilderInstruction11n(Opcode.CONST_4, reg, value);
        } else if (reg <= 255 && value >= -32768 && value <= 32767) {
            return new BuilderInstruction21s(Opcode.CONST_16, reg, value);
        } else {
            return new BuilderInstruction31i(Opcode.CONST, reg, value);
        }
    }

    public static BuilderInstruction createConstWide(int reg, long value) {
        if (reg <= 255 && value >= -32768 && value <= 32767) {
            return new BuilderInstruction21s(Opcode.CONST_WIDE_16, reg, (int) value);
        } else {
            return new BuilderInstruction51l(Opcode.CONST_WIDE, reg, value);
        }
    }

    public static boolean isInvoke(Opcode op) {
        return isInvokeStatic(op) || isInvokeVirtualOrInterface(op)
                || op == Opcode.INVOKE_DIRECT || op == Opcode.INVOKE_DIRECT_RANGE
                || op == Opcode.INVOKE_SUPER || op == Opcode.INVOKE_SUPER_RANGE;
    }

    private static boolean isInvokeStatic(Opcode op) {
        return op == Opcode.INVOKE_STATIC || op == Opcode.INVOKE_STATIC_RANGE;
    }

    private static boolean isInvokeVirtualOrInterface(Opcode op) {
        return op == Opcode.INVOKE_VIRTUAL || op == Opcode.INVOKE_VIRTUAL_RANGE
                || op == Opcode.INVOKE_INTERFACE || op == Opcode.INVOKE_INTERFACE_RANGE;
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
     * Same-block tracked assignment only: a key register resolves solely from the forward
     * string-register map (cleared at branches, labels, payloads and overwrites). There is
     * deliberately no backward scan for a nearby const-string, which would unsoundly patch
     * invokes whose key register holds a different value on the taken path. Unresolved
     * (null) means: no patch and no threat.
     */
    private static String resolveKeyString(int keyReg, Map<Integer, String> stringRegisters) {
        return stringRegisters != null ? stringRegisters.get(keyReg) : null;
    }

    /**
     * Indexes of instructions that are branch targets (labels), including exception-handler
     * entry points from {@code impl} when given. Callers clear their string-register maps at
     * these indexes so a const-string assigned before a merge is never trusted after it.
     */
    static Set<Integer> computeLabelIndexes(List<? extends Instruction> instructions, MethodImplementation impl) {
        Set<Integer> labels = new HashSet<>();
        if (instructions == null || instructions.isEmpty()) return labels;
        Map<Integer, Integer> addressToIndex = new HashMap<>();
        int address = 0;
        for (int idx = 0; idx < instructions.size(); idx++) {
            addressToIndex.put(address, idx);
            address += instructions.get(idx).getCodeUnits();
        }
        int addr = 0;
        for (Instruction inst : instructions) {
            if (inst instanceof OffsetInstruction) {
                Integer targetIndex = addressToIndex.get(addr + ((OffsetInstruction) inst).getCodeOffset());
                if (targetIndex != null) labels.add(targetIndex);
            }
            addr += inst.getCodeUnits();
        }
        if (impl != null) {
            for (com.android.tools.smali.dexlib2.iface.TryBlock<? extends com.android.tools.smali.dexlib2.iface.ExceptionHandler> tb : impl.getTryBlocks()) {
                for (com.android.tools.smali.dexlib2.iface.ExceptionHandler handler : tb.getExceptionHandlers()) {
                    Integer targetIndex = addressToIndex.get(handler.getHandlerCodeAddress());
                    if (targetIndex != null) labels.add(targetIndex);
                }
            }
        }
        return labels;
    }

    /**
     * Normalizes a class descriptor from Java FQCN, slash path, or standard Dalvik format.
     * (Kept here as the single normalization helper after reachability indexing was removed.)
     */
    public static String normalizeClassType(String type) {
        if (type == null) return "";
        type = type.trim();
        if (type.isEmpty()) return "";
        if (type.length() == 1) return type;
        if (type.startsWith("[")) {
            int bracketCount = 0;
            while (bracketCount < type.length() && type.charAt(bracketCount) == '[') {
                bracketCount++;
            }
            String component = type.substring(bracketCount);
            return type.substring(0, bracketCount) + normalizeClassType(component);
        }
        if (type.startsWith("L") && type.endsWith(";")) {
            type = type.substring(1, type.length() - 1);
        }
        return "L" + type.replace('.', '/') + ";";
    }

    /**
     * Whether the given ClassDef itself declares the static SavX NOT_ELIGIBLE field the
     * eligibility stub sgets: owning class is SavXEligibilityState, field name NOT_ELIGIBLE,
     * field type equal to the owning class. Other classes declaring look-alike fields do not count.
     */
    public static boolean declaresSavxNotEligibleField(ClassDef classDef) {
        if (classDef == null || !AiBytecodeRules.SAVX_ELIGIBILITY_STATE_CLASS.equals(normalizeClassType(classDef.getType()))) {
            return false;
        }
        for (Field field : classDef.getStaticFields()) {
            if ("NOT_ELIGIBLE".equals(field.getName())
                    && AiBytecodeRules.SAVX_ELIGIBILITY_STATE_CLASS.equals(normalizeClassType(field.getType()))) {
                return true;
            }
        }
        return false;
    }

    static boolean anyDeclaresSavxNotEligibleField(Iterable<? extends ClassDef> classes) {
        if (classes == null) return false;
        for (ClassDef classDef : classes) {
            if (declaresSavxNotEligibleField(classDef)) return true;
        }
        return false;
    }

    /**
     * Post-write verification: re-parses {@code dexBytes} with DexBackedDexFile and walks every
     * class, method, try block and instruction (resolving references) so a corrupt rewritten DEX
     * fails here instead of being packed. Any parse failure propagates to the caller.
     */
    public static void verifyDex(byte[] dexBytes) throws Exception {
        if (dexBytes == null || dexBytes.length == 0) {
            throw new IllegalArgumentException("Invalid DEX: empty");
        }
        DexBackedDexFile dex = new DexBackedDexFile(opcodesForDex(dexBytes), dexBytes);
        for (ClassDef classDef : dex.getClasses()) {
            for (Method method : classDef.getMethods()) {
                MethodImplementation impl = method.getImplementation();
                if (impl == null) continue;
                for (com.android.tools.smali.dexlib2.iface.TryBlock<? extends com.android.tools.smali.dexlib2.iface.ExceptionHandler> tb : impl.getTryBlocks()) {
                    tb.getStartCodeAddress();
                    tb.getCodeUnitCount();
                    for (com.android.tools.smali.dexlib2.iface.ExceptionHandler handler : tb.getExceptionHandlers()) {
                        handler.getHandlerCodeAddress();
                        handler.getExceptionType();
                    }
                }
                for (Instruction inst : impl.getInstructions()) {
                    inst.getOpcode();
                    inst.getCodeUnits();
                    if (inst instanceof ReferenceInstruction) {
                        ((ReferenceInstruction) inst).getReference();
                    }
                }
            }
        }
    }

    private static byte[] readAll(InputStream is) throws Exception {
        try (is; ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = is.read(buf)) != -1) bos.write(buf, 0, n);
            return bos.toByteArray();
        }
    }

    /**
     * Determines the appropriate Opcodes instance for a DEX file by inspecting its header version.
     * Preserves modern DEX versions (037, 038, 039, 040, 041) to ensure default/private interface
     * methods and modern opcodes do not trigger IncompatibleClassChangeError or ART verification errors.
     */
    public static Opcodes opcodesForDex(byte[] dexBytes) {
        try {
            if (dexBytes != null && dexBytes.length >= 8) {
                int version = HeaderItem.getVersion(dexBytes, 0);
                if (version >= 35) {
                    return Opcodes.forDexVersion(version);
                }
            }
        } catch (Exception ignored) {
        }
        return Opcodes.getDefault();
    }
}
