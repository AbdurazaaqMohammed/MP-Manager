package com.luoye.dpt.util;

import com.android.dex.ClassData;
import com.android.dex.ClassDef;
import com.android.dex.Code;
import com.android.dex.Dex;
import com.android.dex.DexException;
import com.android.dx.command.dexer.DxContext;
import com.android.dx.merge.CollisionPolicy;
import com.android.dx.merge.DexMerger;
import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.DexFile;
import com.android.tools.smali.dexlib2.immutable.*;
import com.android.tools.smali.dexlib2.rewriter.DexRewriter;
import com.android.tools.smali.dexlib2.rewriter.Rewriter;
import com.android.tools.smali.dexlib2.rewriter.RewriterModule;
import com.android.tools.smali.dexlib2.rewriter.Rewriters;
import com.android.tools.smali.dexlib2.rewriter.TypeRewriter;
import com.luoye.dpt.config.ProtectRules;
import com.luoye.dpt.config.ShellConfig;
import com.luoye.dpt.dex.ReflectionClinitInjector;
import com.luoye.dpt.model.Instruction;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntConsumer;
import java.util.zip.Adler32;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @author luoyesiqiu
 */
public class DexUtils {
    private static final OutputStream NOOP_OUTPUT_STREAM = new OutputStream() {
        @Override
        public void write(int b) {
        }

        @Override
        public void write(byte[] b, int off, int len) {
        }
    };

    /**
     * Classes with these prefixes must be kept in place: with -K(keep-classes) they are
     * never moved to the separate keep dex. Moving them would change their dex membership
     * and break ART's cross-dex linking of interface default methods (e.g. in Compose),
     * causing IncompatibleClassChangeError at launch. They stay in the dex they came from,
     * so that dex can still be split for the remaining classes.
     */
    private static final String[] KEEP_IN_PLACE_PREFIXES = {
            "Landroidx/compose/",
    };

    private static boolean keepInPlace(String type) {
        if (type == null) {
            return false;
        }
        for (String prefix : KEEP_IN_PLACE_PREFIXES) {
            if (type.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether the class must stay in the dex it was loaded from. Exposed so the
     * clinit injector can skip these types as well.
     */
    public static boolean isKeepInPlace(String type) {
        return keepInPlace(type);
    }

    /**
     * Inject reflection-based JniBridge.clinit calls into eligible static initializers.
     * Helper methods are generated via dexlib2 and spread across different classes.
     */
    public static void injectInvokeMethod(String inputDex, String outputDex, String jniClass) throws IOException {
        ReflectionClinitInjector.inject(inputDex, outputDex, jniClass, null);
    }

    /**
     * Same as {@link #injectInvokeMethod(String, String, String)}, but types matched by
     * {@code skipType} are left untouched. Keep-in-place (Compose) classes and, with
     * keep-classes, classes matched by the protect rules use this: their method bodies
     * are not extracted, and they may load before the shell is ready, when the injected
     * call that resolves JniBridge would fail.
     */
    public static void injectInvokeMethod(String inputDex, String outputDex, String jniClass,
                                          java.util.function.Predicate<String> skipType) throws IOException {
        ReflectionClinitInjector.inject(inputDex, outputDex, jniClass, skipType);
    }

    /**
     * split dex file
     * @param originDex The dex file will be split
     * @param keepDex The dex file will keep in apk
     * @param splitDex The dex file will be extract
     */
    public static int[] splitDex(File originDex, File keepDex, File splitDex) throws IOException {

        AtomicInteger totalClassesCount = new AtomicInteger();
        AtomicInteger keepClassesCount = new AtomicInteger();
        ProtectRules protectRules = ProtectRules.getInstance();

        DexBackedDexFile dexBackedDexFile = DexFileFactory.loadDexFile(originDex, Opcodes.getDefault());

        DexRewriter keepRewriter = new DexRewriter(new RewriterModule() {
            @Override
            public Rewriter<DexFile> getDexFileRewriter(Rewriters rewriters) {
                return value -> {
                    Set<? extends com.android.tools.smali.dexlib2.iface.ClassDef> classes = value.getClasses();
                    totalClassesCount.set(classes.size());
                    Set<com.android.tools.smali.dexlib2.iface.ClassDef> newClasses = new HashSet<>();
                    for (com.android.tools.smali.dexlib2.iface.ClassDef aClass : classes) {
                        // Match rules, but keep-in-place classes (e.g. Compose) are never moved:
                        // relocating them would change their dex membership and break ART's
                        // cross-dex linking of interface default methods.
                        if (protectRules.matchRules(aClass.getType()) && !keepInPlace(aClass.getType())) {
                            newClasses.add(aClass);
                            keepClassesCount.getAndIncrement();
                        }
                    }
                    return new ImmutableDexFile(value.getOpcodes(), newClasses);
                };
            }
        });

        DexFile keepDexFile = keepRewriter.getDexFileRewriter().rewrite(dexBackedDexFile);
        if (keepClassesCount.get() > 0) {
            DexFileFactory.writeDexFile(keepDex.getAbsolutePath(), keepDexFile);
        }
        else {
            // Nothing matched the keep rules: do not emit an empty keep dex. An empty dex
            // would still be added back into the package by addKeepDexes().
            LogUtils.debug("no class kept for %s, skip keep dex", originDex.getName());
        }

        DexRewriter splitRewriter = new DexRewriter(new RewriterModule() {
            @Override
            public Rewriter<DexFile> getDexFileRewriter(Rewriters rewriters) {
                return value -> {
                    Set<? extends com.android.tools.smali.dexlib2.iface.ClassDef> classes = value.getClasses();
                    Set<com.android.tools.smali.dexlib2.iface.ClassDef> newClasses = new HashSet<>();
                    for (com.android.tools.smali.dexlib2.iface.ClassDef aClass : classes) {
                        // Everything that is not moved to the keep dex stays here, including
                        // keep-in-place (Compose) classes.
                        if (!(protectRules.matchRules(aClass.getType()) && !keepInPlace(aClass.getType()))) {
                            newClasses.add(aClass);
                        }
                    }
                    return new ImmutableDexFile(value.getOpcodes(), newClasses);
                };
            }
        });
        DexFile splitDexFile = splitRewriter.getDexFileRewriter().rewrite(dexBackedDexFile);
        DexFileFactory.writeDexFile(splitDex.getAbsolutePath(), splitDexFile);

        return new int[]{keepClassesCount.get(), totalClassesCount.get()};
    }

    private static Map<Integer, Integer> saveCodeOffAppear(byte[] dexData, List<ClassDef> classDefs) {
        Map<Integer, Integer> codeOffAppearMap = new HashMap<>();
        for (ClassDef classDef : classDefs) {
            int classDataOffset = classDef.getClassDataOffset();
            if (classDataOffset == 0) {
                continue;
            }
            Map<Integer, ClassDataUtils.MethodSlot> slots =
                    ClassDataUtils.findMethods(dexData, classDataOffset);
            for (ClassDataUtils.MethodSlot slot : slots.values()) {
                if (slot.getCodeOff() != 0) {
                    codeOffAppearMap.merge(slot.getCodeOff(), 1, Integer::sum);
                }
            }
        }
        return codeOffAppearMap;
    }

    public static void renamePackageName(File dexFilePath, File newDexFilePath, String slashShellPackageName) throws IOException {

        DexBackedDexFile dexBackedDexFile = DexFileFactory.loadDexFile(dexFilePath, Opcodes.getDefault());

        LogUtils.debug("Rename shell package name to: " + slashShellPackageName);
        DexRewriter dexMethodRewriter = new DexRewriter(new RewriterModule() {
            @Override
            public Rewriter<String> getTypeRewriter(Rewriters rewriters) {
                return new TypeRewriter() {
                    @Override
                    public String rewrite(String value) {
                        int index = value.lastIndexOf("/");
                        String className = value.substring(index + 1, value.length() - 1);
                        if(value.startsWith("Lcom/luoyesiqiu") || value.startsWith("Lcom/luoye")) {
                            return String.format(Locale.US, "L%s/%s;", slashShellPackageName, className);
                        }
                        return value;
                    }
                };
            }

        });

        DexFile dexFile = dexMethodRewriter.getDexFileRewriter().rewrite(dexBackedDexFile);
        DexFileFactory.writeDexFile(newDexFilePath.getAbsolutePath(), dexFile);
    }

    private static int getCodeOffAppearCount(Map<Integer, Integer> codeOffAppearMap, int codeOff) {
        Integer appearCount = codeOffAppearMap.get(codeOff);
        return appearCount != null ? appearCount : 0;
    }

    /**
     * Get dex file number
     * ex：classes2.dex return 1
     */
    public static int getDexNumber(String dexName) {
        Pattern pattern = Pattern.compile("classes(\\d*)\\.dex$");
        Matcher matcher = pattern.matcher(dexName);
        if(matcher.find()) {
            String dexNo = matcher.group(1);
            return (dexNo == null || dexNo.isEmpty()) ? 0 : Integer.parseInt(dexNo) - 1;
        }
        else{
            return  -1;
        }
    }

    /**
     * Extract all methods code
     * @param dexFile dex input path
     * @param outDexFile dex output path
     * @return insns list
     */
    public static List<Instruction> extractAllMethods(File dexFile,
                                                      File outDexFile,
                                                      String packageName,
                                                      boolean dumpCode) {
        return extractAllMethods(dexFile, outDexFile, packageName, dumpCode, null);
    }

    public static List<Instruction> extractAllMethods(File dexFile,
                                                      File outDexFile,
                                                      String packageName,
                                                      boolean dumpCode,
                                                      IntConsumer progress) {
        List<Instruction> instructionList = new ArrayList<>();
        byte[] dexData = IoUtils.readFile(dexFile.getAbsolutePath());
        int dexVersion = DexVersionUtils.readDexVersion(dexFile);
        try {
            Dex dex = new Dex(dexData);
            List<ClassDef> classDefs = new ArrayList<>();
            for (ClassDef classDef : dex.classDefs()) {
                classDefs.add(classDef);
            }
            List<String> typeNames = dex.typeNames();
            Map<Integer, Integer> codeOffAppearMap = saveCodeOffAppear(dexData, classDefs);
            String junkClassName = ShellConfig.getInstance().getJunkClassName();
            int total = classDefs.size();
            int lastPercent = -1;

            for (int ci = 0; ci < total; ci++) {
                ClassDef classDef = classDefs.get(ci);
                if (progress != null && total > 0) {
                    int percent = (ci * 100) / total;
                    if (percent != lastPercent) {
                        lastPercent = percent;
                        progress.accept(percent);
                    }
                }

                String descriptor = typeNames.get(classDef.getTypeIndex());
                // Skip exclude classes name
                if (ProtectRules.getInstance().matchRules(descriptor)) {
                    continue;
                }

                // Skip junk code classes so their method bodies stay intact.
                if (junkClassName != null && !junkClassName.isEmpty()
                        && descriptor.contains(junkClassName)) {
                    continue;
                }

                int classDataOffset = classDef.getClassDataOffset();
                if (classDataOffset == 0) {
                    LogUtils.noisy("class '%s' data offset is zero", descriptor);
                    continue;
                }

                Map<Integer, ClassDataUtils.MethodSlot> methodSlots =
                        ClassDataUtils.findMethods(dexData, classDataOffset);

                for (ClassDataUtils.MethodSlot slot : methodSlots.values()) {
                    int codeOff = slot.getCodeOff();
                    if (codeOff == 0) {
                        continue;
                    }
                    if (getCodeOffAppearCount(codeOffAppearMap, codeOff) > 1) {
                        LogUtils.noisy("codeoff 0x%x appear many times", codeOff);
                        continue;
                    }
                    int nativeFlags = slot.getAccessFlags() | ClassDataUtils.ACC_NATIVE;
                    if (!ClassDataUtils.canEncodeMethodEntry(slot.getMethodIdxDiff(), nativeFlags, 0,
                            slot.getEntryLength())) {
                        LogUtils.noisy("method entry is too short to mark native, methodIndex = %d",
                                slot.getMethodIndex());
                        continue;
                    }

                    Instruction instruction = extractMethod(dexData, slot.getMethodIndex(), codeOff);
                    if (instruction != null) {
                        instructionList.add(instruction);

                        byte[] nativeEntry = ClassDataUtils.encodeMethodEntry(
                                slot.getMethodIdxDiff(), nativeFlags, 0, slot.getEntryLength());
                        System.arraycopy(nativeEntry, 0, dexData, slot.getEntryOffset(), nativeEntry.length);
                    }
                }
            }
            if (progress != null) {
                progress.accept(100);
            }
        } catch (Exception e) {
            LogUtils.error("extract methods failed for %s: %s", dexFile.getName(), e.getMessage());
        }

        if (dexVersion != DexVersionUtils.INVALID_DEX_VERSION) {
            byte[] ver = String.format(Locale.US, "%03d", dexVersion).getBytes(StandardCharsets.US_ASCII);
            System.arraycopy(ver, 0, dexData, DexVersionUtils.DEX_VERSION_OFFSET, ver.length);
        }
        fixDexHashes(dexData);
        IoUtils.writeFile(outDexFile.getAbsolutePath(), dexData);
        return instructionList;
    }

    /**
     * Extract a method code
     * @param dexData in-memory dex bytes that receive the encrypted insns
     * @param methodIndex method index in the method_ids table
     * @param codeOff code_item offset
     * @return metadata with the method id and original code_off
     */
    private static Instruction extractMethod(byte[] dexData, int methodIndex, int codeOff) {
        if (codeOff <= 0 || codeOff + 16 > dexData.length) {
            return null;
        }
        int insnsSize = readIntLE(dexData, codeOff + 12);
        if (insnsSize <= 0) {
            return null;
        }
        int insnsOffset = codeOff + 16;
        long byteLenLong = (long) insnsSize * 2L;
        if (insnsOffset + byteLenLong > dexData.length) {
            return null;
        }
        int insnsSizeBytes = (int) byteLenLong;
        byte[] byteCode = new byte[insnsSizeBytes];
        System.arraycopy(dexData, insnsOffset, byteCode, 0, insnsSizeBytes);

        byte[] aesKey = ShellConfig.getInstance().getInsnsCryptKey();
        byte[] rc4Key = CryptoUtils.buildInsnsRc4Key(aesKey, methodIndex);
        byte[] encrypted = CryptoUtils.rc4Crypt(rc4Key, byteCode);
        if (encrypted == null || encrypted.length != byteCode.length) {
            throw new IllegalStateException("rc4 encrypt insns failed");
        }
        // The encrypted insns stay at their original location in the dex.
        System.arraycopy(encrypted, 0, dexData, insnsOffset, insnsSizeBytes);

        Instruction instruction = new Instruction();
        //Here, MethodIndex corresponds to the index of the method_ids area
        instruction.setMethodIndex(methodIndex);
        instruction.setCodeOff(codeOff);
        return instruction;
    }

    private static int readIntLE(byte[] data, int offset) {
        return (data[offset] & 0xff)
                | ((data[offset + 1] & 0xff) << 8)
                | ((data[offset + 2] & 0xff) << 16)
                | ((data[offset + 3] & 0xff) << 24);
    }

    /** Recomputes the SHA-1 signature and Adler32 checksum in the dex header. */
    public static void fixDexHashes(byte[] dexData) {
        try {
            if (dexData.length >= 36) {
                MessageDigest md = MessageDigest.getInstance("SHA-1");
                md.update(dexData, 32, dexData.length - 32);
                byte[] signature = md.digest();
                System.arraycopy(signature, 0, dexData, 12, 20);
                Adler32 adler = new Adler32();
                adler.update(dexData, 12, dexData.length - 12);
                int checksum = (int) adler.getValue();
                dexData[8] = (byte) (checksum & 0xff);
                dexData[9] = (byte) ((checksum >>> 8) & 0xff);
                dexData[10] = (byte) ((checksum >>> 16) & 0xff);
                dexData[11] = (byte) ((checksum >>> 24) & 0xff);
            }
        } catch (Exception e) {
            throw new DexException("Cannot write dex hashes");
        }
    }

    /**
     * Write dex hashes
     */
    public static void writeHashes(File oldDexFile, File newDexFile){
        byte[] dexData = IoUtils.readFile(oldDexFile.getAbsolutePath());
        fixDexHashes(dexData);
        IoUtils.writeFile(newDexFile.getAbsolutePath(), dexData);
    }

    public static String getDexSignature(File dexFile) {
        byte[] dexData = IoUtils.readFile(dexFile.getAbsolutePath());
        if(dexData.length <= 29) {
            return null;
        }
        byte[] signature = new byte[20];
        ByteBuffer buffer = ByteBuffer.wrap(dexData);
        buffer.position(9);
        buffer.get(signature);
        return HexUtils.toHexString(signature);
    }

    /**
     * Merge {@code srcDexFile} into {@code dstDexFile} in place. Returns false if the
     * merge overflows the dex index limits (or fails for any other reason), so callers
     * can fall back to keeping the dexes separate.
     */
    public static boolean mergeDex(File dstDexFile, File srcDexFile) {
        try {
            Dex dstDex = new Dex(dstDexFile);
            Dex srcDex = new Dex(srcDexFile);
            DexMerger dexMerger = new DexMerger(
                    new Dex[]{dstDex, srcDex},
                    CollisionPolicy.KEEP_FIRST,
                    new DxContext(NOOP_OUTPUT_STREAM, NOOP_OUTPUT_STREAM));
            Dex mergedDex = dexMerger.merge();
            mergedDex.writeTo(dstDexFile);
            return true;
        }
        catch (Exception ignored) {
        }
        return false;
    }

}
