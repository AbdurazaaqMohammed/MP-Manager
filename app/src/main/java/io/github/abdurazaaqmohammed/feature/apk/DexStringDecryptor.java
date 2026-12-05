package io.github.abdurazaaqmohammed.feature.apk;

import io.github.abdurazaaqmohammed.feature.apk.DexDebugStripper;
import io.github.abdurazaaqmohammed.feature.apk.DexRepairEngine;


import android.util.Base64;

import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.VersionMap;
import com.android.tools.smali.dexlib2.builder.BuilderInstruction;
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction31c;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.dexbacked.raw.HeaderItem;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction35c;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.dexlib2.iface.reference.StringReference;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference;
import com.android.tools.smali.dexlib2.writer.io.MemoryDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class DexStringDecryptor {

    private DexStringDecryptor() {}

    public static int decryptDexStrings(File dexIn, File dexOut, String customMethodSignature) throws Exception {
        DexRepairEngine.repairHeader(dexIn);
        byte[] dexBytes = Files.readAllBytes(dexIn.toPath());
        int api = VersionMap.mapDexVersionToApi(HeaderItem.getVersion(dexBytes, 0));
        DexBackedDexFile dex = DexFileFactory.loadDexFile(dexIn, null);

        int totalDecrypted = 0;
        DexPool pool = new DexPool(dex.getOpcodes());

        for (ClassDef classDef : dex.getClasses()) {
            List<Method> directMethods = new ArrayList<>();
            List<Method> virtualMethods = new ArrayList<>();
            boolean classModified = false;

            for (Method m : classDef.getDirectMethods()) {
                MethodTransformationResult result = transformMethod(m, customMethodSignature);
                if (result.modified) {
                    classModified = true;
                    totalDecrypted += result.count;
                    directMethods.add(result.method);
                } else {
                    directMethods.add(m);
                }
            }

            for (Method m : classDef.getVirtualMethods()) {
                MethodTransformationResult result = transformMethod(m, customMethodSignature);
                if (result.modified) {
                    classModified = true;
                    totalDecrypted += result.count;
                    virtualMethods.add(result.method);
                } else {
                    virtualMethods.add(m);
                }
            }

            if (classModified) {
                ClassDef updated = new ImmutableClassDef(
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
                pool.internClass(DexDebugStripper.strip(updated));
            } else {
                pool.internClass(DexDebugStripper.strip(classDef));
            }
        }

        if (totalDecrypted > 0) {
            MemoryDataStore store = new MemoryDataStore();
            pool.writeTo(store);
            byte[] data = Arrays.copyOf(store.getData(), store.getSize());
            File parent = dexOut.getParentFile();
            if (parent != null) parent.mkdirs();
            try (OutputStream os = new FileOutputStream(dexOut)) {
                os.write(data);
            }
        }

        return totalDecrypted;
    }

    private static class MethodTransformationResult {
        final boolean modified;
        final int count;
        final Method method;

        MethodTransformationResult(boolean modified, int count, Method method) {
            this.modified = modified;
            this.count = count;
            this.method = method;
        }
    }

    private static MethodTransformationResult transformMethod(Method method, String customMethodSignature) {
        MethodImplementation impl = method.getImplementation();
        if (impl == null) {
            return new MethodTransformationResult(false, 0, method);
        }

        MutableMethodImplementation mutable = new MutableMethodImplementation(impl);
        List<BuilderInstruction> instructions = mutable.getInstructions();
        int count = 0;

        // Track constants held in registers (register index -> string value or integer key)
        Map<Integer, String> stringRegisters = new HashMap<>();
        Map<Integer, Integer> intRegisters = new HashMap<>();

        for (int i = 0; i < instructions.size(); i++) {
            Instruction inst = instructions.get(i);
            Opcode op = inst.getOpcode();

            if (isControlFlowBoundary(op)) {
                stringRegisters.clear();
                intRegisters.clear();
                continue;
            }

            // Track const-string
            if (op == Opcode.CONST_STRING || op == Opcode.CONST_STRING_JUMBO) {
                if (inst instanceof OneRegisterInstruction && inst instanceof ReferenceInstruction) {
                    int reg = ((OneRegisterInstruction) inst).getRegisterA();
                    intRegisters.remove(reg);
                    Object ref = ((ReferenceInstruction) inst).getReference();
                    if (ref instanceof StringReference) {
                        stringRegisters.put(reg, ((StringReference) ref).getString());
                    } else {
                        stringRegisters.remove(reg);
                    }
                }
            } else if (op == Opcode.CONST_4 || op == Opcode.CONST_16 || op == Opcode.CONST) {
                if (inst instanceof NarrowLiteralInstruction && inst instanceof OneRegisterInstruction) {
                    int reg = ((OneRegisterInstruction) inst).getRegisterA();
                    stringRegisters.remove(reg);
                    int val = ((NarrowLiteralInstruction) inst).getNarrowLiteral();
                    intRegisters.put(reg, val);
                }
            } else if (op == Opcode.MOVE_OBJECT || op == Opcode.MOVE_OBJECT_16 || op == Opcode.MOVE_OBJECT_FROM16) {
                if (inst instanceof TwoRegisterInstruction) {
                    int dest = ((TwoRegisterInstruction) inst).getRegisterA();
                    int src = ((TwoRegisterInstruction) inst).getRegisterB();
                    String s = stringRegisters.get(src);
                    intRegisters.remove(dest);
                    if (s != null) {
                        stringRegisters.put(dest, s);
                    } else {
                        stringRegisters.remove(dest);
                    }
                }
            } else if (op == Opcode.INVOKE_STATIC) {
                if (inst instanceof Instruction35c && inst instanceof ReferenceInstruction) {
                    Instruction35c inv = (Instruction35c) inst;
                    Object ref = ((ReferenceInstruction) inst).getReference();
                    if (ref instanceof MethodReference) {
                        MethodReference mRef = (MethodReference) ref;
                        String returnType = mRef.getReturnType();
                        List<? extends CharSequence> paramTypes = mRef.getParameterTypes();

                        boolean matchesCustom = customMethodSignature != null
                                && !customMethodSignature.isEmpty()
                                && (mRef.getName().equals(customMethodSignature)
                                || (mRef.getDefiningClass() + "->" + mRef.getName()).contains(customMethodSignature));

                        if (isIgnoredOwner(mRef.getDefiningClass()) && !matchesCustom) {
                            continue;
                        }

                        // Scenario 1: decrypt(String ciphertext) -> String
                        if ("Ljava/lang/String;".equals(returnType) && paramTypes.size() == 1
                                && "Ljava/lang/String;".equals(paramTypes.get(0).toString())) {
                            int argReg = inv.getRegisterC();
                            String ciphertext = stringRegisters.get(argReg);
                            if (ciphertext != null) {
                                String decrypted = attemptDecrypt(ciphertext, matchesCustom);
                                if (decrypted != null) {
                                    count += replaceMoveResultWithString(mutable, instructions, i, decrypted, stringRegisters, intRegisters);
                                }
                            }
                        } else if ("Ljava/lang/String;".equals(returnType) && paramTypes.size() == 2
                                && (("Ljava/lang/String;".equals(paramTypes.get(0).toString()) && "I".equals(paramTypes.get(1).toString()))
                                || ("I".equals(paramTypes.get(0).toString()) && "Ljava/lang/String;".equals(paramTypes.get(1).toString())))) {
                            // Scenario 2: decrypt(String ciphertext, int key) OR decrypt(int key, String ciphertext) -> String
                            boolean firstIsString = "Ljava/lang/String;".equals(paramTypes.get(0).toString());
                            int strReg = firstIsString ? inv.getRegisterC() : inv.getRegisterD();
                            int keyReg = firstIsString ? inv.getRegisterD() : inv.getRegisterC();
                            String ciphertext = stringRegisters.get(strReg);
                            Integer key = intRegisters.get(keyReg);
                            if (ciphertext != null && key != null) {
                                String decrypted = resolveKeyedDecryption(ciphertext, key, matchesCustom);
                                if (decrypted != null) {
                                    count += replaceMoveResultWithString(mutable, instructions, i, decrypted, stringRegisters, intRegisters);
                                }
                            }
                        } else if (matchesCustom && "Ljava/lang/String;".equals(returnType) && paramTypes.size() == 2
                                && "Ljava/lang/String;".equals(paramTypes.get(0).toString())
                                && "Ljava/lang/String;".equals(paramTypes.get(1).toString())) {
                            // Scenario 3: decrypt(String ciphertext, String key) -> String (explicit signature match only)
                            int strReg = inv.getRegisterC();
                            int keyReg = inv.getRegisterD();
                            String ciphertext = stringRegisters.get(strReg);
                            String keyStr = stringRegisters.get(keyReg);
                            if (ciphertext != null && keyStr != null) {
                                String decrypted = stringKeyXorDecrypt(ciphertext, keyStr);
                                if (decrypted != null && isPrintableAsciiOrUtf8(decrypted)) {
                                    count += replaceMoveResultWithString(mutable, instructions, i, decrypted, stringRegisters, intRegisters);
                                }
                            }
                        }
                    }
                }
            } else if (writesRegisterA(op, inst)) {
                int reg = ((OneRegisterInstruction) inst).getRegisterA();
                stringRegisters.remove(reg);
                intRegisters.remove(reg);
            }
        }

        if (count > 0) {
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
            return new MethodTransformationResult(true, count, transformed);
        }

        return new MethodTransformationResult(false, 0, method);
    }

    private static boolean isIgnoredOwner(String definingClass) {
        if (definingClass == null) return true;
        return definingClass.startsWith("Ljava/")
                || definingClass.startsWith("Ljavax/")
                || definingClass.startsWith("Landroid/")
                || definingClass.startsWith("Landroidx/")
                || definingClass.startsWith("Lkotlin/")
                || definingClass.startsWith("Lkotlinx/")
                || definingClass.startsWith("Lcom/google/android/")
                || definingClass.startsWith("Ldalvik/");
    }

    private static boolean isControlFlowBoundary(Opcode op) {
        String name = op.name();
        return name.startsWith("IF_")
                || name.startsWith("GOTO")
                || name.startsWith("RETURN")
                || op == Opcode.PACKED_SWITCH
                || op == Opcode.SPARSE_SWITCH
                || op == Opcode.THROW;
    }

    private static boolean writesRegisterA(Opcode op, Instruction inst) {
        if (!(inst instanceof OneRegisterInstruction)) return false;
        String name = op.name();
        return !name.contains("PUT")
                && !name.startsWith("MONITOR_")
                && op != Opcode.CHECK_CAST;
    }

    private static int replaceMoveResultWithString(MutableMethodImplementation mutable,
                                                   List<BuilderInstruction> instructions,
                                                   int invokeIndex,
                                                   String decrypted,
                                                   Map<Integer, String> stringRegisters,
                                                   Map<Integer, Integer> intRegisters) {
        if (invokeIndex + 1 >= instructions.size()) return 0;
        Instruction next = instructions.get(invokeIndex + 1);
        if (next.getOpcode() == Opcode.MOVE_RESULT_OBJECT && next instanceof OneRegisterInstruction) {
            int resultReg = ((OneRegisterInstruction) next).getRegisterA();
            mutable.replaceInstruction(invokeIndex + 1, new BuilderInstruction31c(
                    Opcode.CONST_STRING_JUMBO,
                    resultReg,
                    new ImmutableStringReference(decrypted)
            ));
            stringRegisters.put(resultReg, decrypted);
            intRegisters.remove(resultReg);
            return 1;
        }
        return 0;
    }

    private static String resolveKeyedDecryption(String ciphertext, int key, boolean force) {
        if (ciphertext == null || ciphertext.isEmpty()) return null;
        // 1. Standard single-byte / int XOR
        String s = xorDecrypt(ciphertext, key);
        if (s != null && isPrintableAsciiOrUtf8(s)) return s;

        // 2. Positional XOR: c[i] ^ (key + i)
        s = positionalXorDecrypt(ciphertext, key);
        if (s != null && isPrintableAsciiOrUtf8(s)) return s;

        // 3. Rolling key XOR (MT-style obfuscator pattern)
        s = rollingXorDecrypt(ciphertext, key);
        if (s != null && isPrintableAsciiOrUtf8(s)) return s;

        // 4. Base64 + Keyed XOR
        s = base64XorDecrypt(ciphertext, key);
        if (s != null && isPrintableAsciiOrUtf8(s)) return s;

        // 5. Char shift / Unicode displacement (explicit match only)
        if (force) {
            s = charShiftDecrypt(ciphertext, key);
            if (s != null && isPrintableAsciiOrUtf8(s)) return s;
        }

        return null;
    }

    public static String rollingXorDecrypt(String ciphertext, int initialKey) {
        if (ciphertext == null || ciphertext.isEmpty()) return null;
        char[] chars = ciphertext.toCharArray();
        int key = initialKey;
        for (int i = 0; i < chars.length; i++) {
            char cipherChar = chars[i];
            chars[i] = (char) (cipherChar ^ (key & 0xffff));
            key = (key * 31 + cipherChar) & 0xffff;
        }
        return new String(chars);
    }

    public static String positionalXorDecrypt(String ciphertext, int initialKey) {
        if (ciphertext == null || ciphertext.isEmpty()) return null;
        char[] chars = ciphertext.toCharArray();
        for (int i = 0; i < chars.length; i++) {
            chars[i] = (char) (chars[i] ^ ((initialKey + i) & 0xffff));
        }
        return new String(chars);
    }

    public static String stringKeyXorDecrypt(String ciphertext, String key) {
        if (ciphertext == null || key == null || key.isEmpty()) return null;
        char[] chars = ciphertext.toCharArray();
        int keyLen = key.length();
        for (int i = 0; i < chars.length; i++) {
            chars[i] = (char) (chars[i] ^ key.charAt(i % keyLen));
        }
        return new String(chars);
    }

    public static String charShiftDecrypt(String ciphertext, int shift) {
        if (ciphertext == null || ciphertext.isEmpty()) return null;
        char[] chars = ciphertext.toCharArray();
        for (int i = 0; i < chars.length; i++) {
            chars[i] = (char) ((chars[i] - shift) & 0xffff);
        }
        return new String(chars);
    }

    public static String base64XorDecrypt(String ciphertext, int key) {
        if (ciphertext == null || ciphertext.isEmpty()) return null;
        try {
            byte[] decoded = Base64.decode(ciphertext, Base64.NO_WRAP);
            if (decoded == null || decoded.length == 0) return null;
            for (int i = 0; i < decoded.length; i++) {
                decoded[i] = (byte) (decoded[i] ^ (key & 0xff));
            }
            String s = new String(decoded, StandardCharsets.UTF_8);
            if (isPrintableAsciiOrUtf8(s)) return s;
        } catch (Exception ignored) {}
        return null;
    }

    private static String attemptDecrypt(String ciphertext, boolean force) {
        if (ciphertext == null || ciphertext.isEmpty()) return null;

        // Try Base64 decoding (require valid padded/multiple-of-4 form to avoid mangling short words)
        if (ciphertext.length() >= 4 && ciphertext.length() % 4 == 0
                && ciphertext.matches("^[A-Za-z0-9+/]+={0,2}$")
                && (force || ciphertext.endsWith("=") || ciphertext.length() >= 8)) {
            try {
                byte[] b64 = Base64.decode(ciphertext, Base64.NO_WRAP);
                if (b64 != null && b64.length > 0) {
                    String s = new String(b64, StandardCharsets.UTF_8);
                    if (!s.equals(ciphertext) && isPrintableAsciiOrUtf8(s)) return s;
                }
            } catch (Exception ignored) {}
        }

        if (!force) return null;

        // Brute-force XOR / positional XOR / char shift only when signature matched explicitly
        char[] chars = ciphertext.toCharArray();
        for (int k = 1; k < 256; k++) {
            char[] candidate = new char[chars.length];
            for (int c = 0; c < chars.length; c++) candidate[c] = (char) (chars[c] ^ k);
            String s = new String(candidate);
            if (isPrintableAscii(s)) return s;
        }

        for (int k = 1; k < 256; k++) {
            String s = positionalXorDecrypt(ciphertext, k);
            if (s != null && isPrintableAscii(s)) return s;
        }

        for (int shift = -128; shift <= 128; shift++) {
            if (shift == 0) continue;
            String s = charShiftDecrypt(ciphertext, shift);
            if (s != null && isPrintableAscii(s)) return s;
        }
        return null;
    }

    public static String xorDecrypt(String ciphertext, int key) {
        if (ciphertext == null) return null;
        char[] chars = ciphertext.toCharArray();
        for (int i = 0; i < chars.length; i++) {
            chars[i] = (char) (chars[i] ^ key);
        }
        return new String(chars);
    }

    private static boolean isPrintableAscii(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < 32 || c > 126) return false;
        }
        return true;
    }

    private static boolean isPrintableAsciiOrUtf8(String s) {
        if (s == null || s.isEmpty()) return false;
        int valid = 0;
        boolean hasAlphaNum = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= 0x7F && c <= 0x9F) || (c >= 0xD800 && c <= 0xDFFF)
                    || (c >= 0xE000 && c <= 0xF8FF) || c == 0xFFFD) {
                return false;
            }
            if (c >= 32 || c == '\n' || c == '\r' || c == '\t') {
                valid++;
                if (Character.isLetterOrDigit(c)) hasAlphaNum = true;
            }
        }
        return hasAlphaNum && valid * 10 >= s.length() * 9;
    }
}
