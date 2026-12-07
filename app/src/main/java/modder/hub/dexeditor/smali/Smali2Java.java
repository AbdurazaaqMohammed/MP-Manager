/*
 * Dex-Editor-Android an Advanced Dex Editor for Android
 * Copyright 2024-25, developer-krushna
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are
 * met:
 *
 *     * Redistributions of source code must retain the above copyright
 * notice, this list of conditions and the following disclaimer.
 *     * Redistributions in binary form must reproduce the above
 * copyright notice, this list of conditions and the following disclaimer
 * in the documentation and/or other materials provided with the
 * distribution.
 *     * Neither the name of developer-krushna nor the names of its
 * contributors may be used to endorse or promote products derived from
 * this software without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS
 * "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT
 * LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR
 * A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT
 * OWNER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL,
 * SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT
 * LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE,
 * DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY
 * THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
 * OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.


 *     Please contact Krushna by email mt.modder.hub@gmail.com if you need
 *     additional information or have any questions
 */


package modder.hub.dexeditor.smali;


import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Field;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodParameter;
import com.android.tools.smali.dexlib2.writer.io.FileDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.android.tools.smali.smali2.Smali;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.List;

import io.github.abdurazaaqmohammed.feature.dex.JadxLoader;
import jadx.api.JadxDecompiler;
import jadx.api.JavaClass;

/*
 * Author @developer-krushna
 * Android-safe JADX configuration, ART plugin-load recovery, and Dexlib2 fallback
 * adapted from OpenManager (GPL-3.0, uamo11/OpenManager).
 */
public class Smali2Java {

    public static String translate(String smali, int version) throws Exception {
        ClassDef classDef = Smali.assemble(smali, SharedSmaliUtils.ASSEMBLE_OPTIONS, version);
        if (classDef == null) {
            throw new IllegalArgumentException("Assembling smali produced no class definition");
        }
        return translate(classDef, version);
    }

    public static String translate(ClassDef classDef, int version) throws Exception {
        File tmp = File.createTempFile("cls", ".dex");
        try {
            Opcodes opcodes = version > 0 ? Opcodes.forDexVersion(version) : Opcodes.getDefault();
            DexPool pool = new DexPool(opcodes);
            pool.internClass(classDef);
            pool.writeTo(new FileDataStore(tmp));

            Throwable jadxFailure = null;
            try (JadxDecompiler decompiler = openDecompiler(Collections.singletonList(tmp))) {
                JavaClass match = findClass(decompiler, classDef.getType());
                if (match == null && !decompiler.getClasses().isEmpty()) {
                    match = decompiler.getClasses().iterator().next();
                }
                if (match != null) {
                    match.decompile();
                    String code = match.getCode();
                    if (code != null && !code.trim().isEmpty()) {
                        return code;
                    }
                }
            } catch (Throwable t) {
                jadxFailure = t;
            }
            return buildPseudoJavaFallback(classDef, jadxFailure);
        } finally {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
        }
    }

    public static String decompileClassFromFile(File dexFile, String className) throws IOException {
        if (dexFile == null || !dexFile.isFile()) {
            throw new IOException("DEX file not found: " + dexFile);
        }
        Throwable jadxFailure = null;
        try (JadxDecompiler decompiler = openDecompiler(Collections.singletonList(dexFile))) {
            JavaClass match = findClass(decompiler, className);
            if (match != null) {
                match.decompile();
                String code = match.getCode();
                if (code != null && !code.trim().isEmpty()) {
                    return code;
                }
            }
        } catch (Throwable t) {
            jadxFailure = t;
        }
        String descriptor = toDescriptor(className);
        try {
            DexBackedDexFile dex = DexFileFactory.loadDexFile(dexFile, null);
            for (ClassDef def : dex.getClasses()) {
                if (descriptor.equals(def.getType())) {
                    return buildPseudoJavaFallback(def, jadxFailure);
                }
            }
        } catch (Throwable ignored) {
        }
        if (jadxFailure != null) {
            throw new IOException("JADX failed to decompile " + className + ": " + jadxFailure.getMessage(), jadxFailure);
        }
        return "// Class not found: " + className;
    }

    public static JadxDecompiler openDecompiler(List<File> inputFiles) {
        return JadxLoader.openDecompiler(inputFiles);
    }

    private static JavaClass findClass(JadxDecompiler decompiler, String classNameOrDesc) {
        return JadxLoader.findClass(decompiler, classNameOrDesc);
    }

    public static String buildPseudoJavaFallback(ClassDef classDef, Throwable cause) {
        StringBuilder sb = new StringBuilder();
        String dotName = toDotName(classDef.getType());
        int lastDot = dotName.lastIndexOf('.');
        String pkg = lastDot > 0 ? dotName.substring(0, lastDot) : "";
        String simpleName = lastDot >= 0 ? dotName.substring(lastDot + 1) : dotName;

        sb.append("// Fallback structured view (JADX could not decompile cleanly)\n");
        if (cause != null && cause.getMessage() != null) {
            sb.append("// Reason: ").append(cause.getMessage().replace('\n', ' ')).append('\n');
        }
        if (!pkg.isEmpty()) {
            sb.append("package ").append(pkg).append(";\n\n");
        }
        String classMods = AccessFlags.formatAccessFlagsForClass(classDef.getAccessFlags());
        if (!classMods.isEmpty()) sb.append(classMods).append(' ');
        boolean isInterface = AccessFlags.INTERFACE.isSet(classDef.getAccessFlags());
        boolean isEnum = AccessFlags.ENUM.isSet(classDef.getAccessFlags());
        sb.append(isEnum ? "enum " : isInterface ? "interface " : "class ").append(simpleName);
        String superType = classDef.getSuperclass();
        if (superType != null && !"Ljava/lang/Object;".equals(superType) && !isInterface) {
            sb.append(" extends ").append(formatTypeName(superType));
        }
        List<String> ifaces = classDef.getInterfaces();
        if (ifaces != null && !ifaces.isEmpty()) {
            sb.append(isInterface ? " extends " : " implements ");
            for (int i = 0; i < ifaces.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(formatTypeName(ifaces.get(i)));
            }
        }
        sb.append(" {\n\n");
        for (Field field : classDef.getFields()) {
            sb.append("    ");
            String mods = AccessFlags.formatAccessFlagsForField(field.getAccessFlags());
            if (!mods.isEmpty()) sb.append(mods).append(' ');
            sb.append(formatTypeName(field.getType())).append(' ').append(field.getName()).append(";\n");
        }
        for (Method method : classDef.getMethods()) {
            sb.append("\n    ");
            String mods = AccessFlags.formatAccessFlagsForMethod(method.getAccessFlags());
            if (!mods.isEmpty()) sb.append(mods).append(' ');
            sb.append(formatTypeName(method.getReturnType())).append(' ').append(method.getName()).append('(');
            List<? extends MethodParameter> params = method.getParameters();
            for (int i = 0; i < params.size(); i++) {
                if (i > 0) sb.append(", ");
                MethodParameter p = params.get(i);
                String pName = p.getName();
                sb.append(formatTypeName(p.getType())).append(' ')
                        .append(pName != null && !pName.isEmpty() ? pName : "arg" + i);
            }
            sb.append(") { /* see smali below */ }\n");
        }
        sb.append("}\n\n/*\n");
        try {
            sb.append(SharedSmaliUtils.disassembleClass(classDef));
        } catch (Exception e) {
            sb.append("Smali unavailable: ").append(e.getMessage());
        }
        sb.append("\n*/\n");
        return sb.toString();
    }

    private static String toDotName(String name) {
        return JadxLoader.toDotName(name);
    }

    private static String toDescriptor(String name) {
        return JadxLoader.toDescriptor(name);
    }

    private static String formatTypeName(String descriptor) {
        if (descriptor == null || descriptor.isEmpty()) return "void";
        int arrayDim = 0;
        int idx = 0;
        while (idx < descriptor.length() && descriptor.charAt(idx) == '[') {
            arrayDim++;
            idx++;
        }
        String base;
        if (idx >= descriptor.length()) {
            base = descriptor;
        } else {
            base = switch (descriptor.charAt(idx)) {
                case 'V' -> "void";
                case 'Z' -> "boolean";
                case 'B' -> "byte";
                case 'S' -> "short";
                case 'C' -> "char";
                case 'I' -> "int";
                case 'J' -> "long";
                case 'F' -> "float";
                case 'D' -> "double";
                case 'L' -> toDotName(descriptor.substring(idx));
                default -> descriptor.substring(idx);
            };
        }
        if (arrayDim == 0) return base;
        StringBuilder sb = new StringBuilder(base);
        for (int i = 0; i < arrayDim; i++) sb.append("[]");
        return sb.toString();
    }
}
