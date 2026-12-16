/*
 * This file is part of MP Manager.
 *
 * MP Manager is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Single-class stream extraction, Android-safe JADX configuration, and Dexlib2 fallback
 * adapted from OpenManager (GPL-3.0, uamo11/OpenManager).
 */
package io.github.abdurazaaqmohammed.re.dex;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Field;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodParameter;
import com.android.tools.smali.dexlib2.iface.MultiDexContainer;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;

import jadx.api.JadxArgs;
import jadx.api.JadxDecompiler;
import jadx.api.JavaClass;
import jadx.api.plugins.input.data.ILoadResult;
import jadx.plugins.input.dex.DexInputPlugin;
import modder.hub.dexeditor.smali.SharedSmaliUtils;

/**
 * On-demand single-class JADX decompiler tailored for {@link DexBrowserActivity}, extracting only
 * the relevant DEX entry from multi-DEX APKs and falling back cleanly to structured Baksmali
 * pseudo-Java when JADX cannot decompile a class.
 */
public final class DexBrowserDecompiler {

    private DexBrowserDecompiler() {
    }

    @NonNull
    public static String decompileDexEntryClass(@NonNull File containerOrDexFile,
                                                @Nullable String dexEntryName,
                                                @NonNull String classDescriptorOrDotName) throws IOException {
        return decompileDexEntryClass(containerOrDexFile, dexEntryName, classDescriptorOrDotName,
                MultiEngineDecompiler.Backend.JADX);
    }

    @NonNull
    public static String decompileDexEntryClass(@NonNull File containerOrDexFile,
                                                @Nullable String dexEntryName,
                                                @NonNull String classDescriptorOrDotName,
                                                @NonNull MultiEngineDecompiler.Backend backend) throws IOException {
        if (!containerOrDexFile.exists()) {
            throw new IOException("Input file not found: " + containerOrDexFile);
        }
        if (dexEntryName != null && !dexEntryName.isEmpty() && isArchiveName(containerOrDexFile.getName())) {
            byte[] dexBytes = readZipEntryBytes(containerOrDexFile, dexEntryName);
            if (dexBytes != null) {
                return MultiEngineDecompiler.decompile(dexBytes, dexEntryName, classDescriptorOrDotName, backend);
            }
        }
        if (backend != MultiEngineDecompiler.Backend.JADX) {
            byte[] fileBytes = Files.readAllBytes(containerOrDexFile.toPath());
            return MultiEngineDecompiler.decompile(
                    fileBytes, containerOrDexFile.getName(), classDescriptorOrDotName, backend);
        }
        return decompileSingleFileClass(containerOrDexFile, classDescriptorOrDotName);
    }

    private static String containerOrDexName(File f) {
        return f.getAbsolutePath();
    }

    @NonNull
    public static String decompileDexBytesClass(@NonNull byte[] dexBytes,
                                                @NonNull String entryLabel,
                                                @NonNull String classDescriptorOrDotName) throws IOException {
        checkNotInterrupted();
        Throwable jadxFailure = null;
        try {
            ILoadResult directLoad = new DexInputPlugin().loadDex(dexBytes, entryLabel);
            JadxArgs args = JadxLoader.createAndroidSafeArgs(Collections.emptyList());
            try (JadxDecompiler decompiler = new JadxDecompiler(args)) {
                decompiler.addCustomLoad(directLoad);
                checkNotInterrupted();
                decompiler.load();
                checkNotInterrupted();
                JavaClass match = findClass(decompiler, classDescriptorOrDotName);
                if (match != null) {
                    checkNotInterrupted();
                    return JadxLoader.decompileSource(match);
                }
            }
        } catch (TransferCancelledException cancelled) {
            throw cancelled;
        } catch (Throwable t) {
            if (Thread.currentThread().isInterrupted() || TransferCancelledException.isCancellation(t)) {
                throw new TransferCancelledException("Decompilation cancelled");
            }
            jadxFailure = t;
        }

        checkNotInterrupted();
        File tmp = File.createTempFile("mp_dex_entry_", ".dex");
        try {
            Files.write(tmp.toPath(), dexBytes);
            return decompileSingleFileClass(tmp, classDescriptorOrDotName, jadxFailure);
        } finally {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
        }
    }

    private static void checkNotInterrupted() {
        if (Thread.currentThread().isInterrupted()) {
            throw new TransferCancelledException("Decompilation interrupted");
        }
    }

    @NonNull
    private static String decompileSingleFileClass(@NonNull File inputFile,
                                                   @NonNull String classDescriptorOrDotName) throws IOException {
        return decompileSingleFileClass(inputFile, classDescriptorOrDotName, null);
    }

    @NonNull
    private static String decompileSingleFileClass(@NonNull File inputFile,
                                                   @NonNull String classDescriptorOrDotName,
                                                   @Nullable Throwable priorFailure) throws IOException {
        Throwable jadxFailure = priorFailure;
        try (JadxDecompiler decompiler = JadxLoader.openDecompiler(Collections.singletonList(inputFile))) {
            JavaClass match = findClass(decompiler, classDescriptorOrDotName);
            if (match != null) {
                return JadxLoader.decompileSource(match);
            }
        } catch (Throwable t) {
            if (jadxFailure == null) jadxFailure = t;
        }

        String fallback = tryPseudoJavaFromFile(inputFile, classDescriptorOrDotName, jadxFailure);
        if (fallback != null) {
            return fallback;
        }
        if (jadxFailure != null) {
            throw new IOException("JADX failed to decompile " + classDescriptorOrDotName
                    + ": " + jadxFailure.getMessage(), jadxFailure);
        }
        return "// Class not found: " + classDescriptorOrDotName + "\n";
    }

    public static final int MAX_PREVIEW_CHARS = 64 * 1024;

    @NonNull
    public static String truncateForPreview(@Nullable String javaCode, int maxChars) {
        if (javaCode == null) return "";
        if (maxChars <= 0 || javaCode.length() <= maxChars) {
            return javaCode;
        }
        return javaCode.substring(0, maxChars)
                + "\n\n// ... Output truncated for UI preview ("
                + javaCode.length()
                + " chars total). Use Save or Copy for full source.\n";
    }

    @NonNull
    public static File resolveWritableOutputDir(@Nullable File preferredDir, @NonNull File fallbackDir) {
        if (preferredDir != null && preferredDir.isDirectory() && preferredDir.canWrite()) {
            return preferredDir;
        }
        if (!fallbackDir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            fallbackDir.mkdirs();
        }
        return fallbackDir;
    }

    @Nullable
    private static JavaClass findClass(@NonNull JadxDecompiler decompiler, @NonNull String descriptorOrDotName) {
        return JadxLoader.findClass(decompiler, descriptorOrDotName);
    }

    @NonNull
    public static File buildSafeOutputFile(@NonNull File parentDir, @NonNull String classDescriptorOrDotName) {
        String dotName = descriptorToDotName(classDescriptorOrDotName);
        int lastDot = dotName.lastIndexOf('.');
        String simple = lastDot >= 0 ? dotName.substring(lastDot + 1) : dotName;
        StringBuilder clean = new StringBuilder();
        for (int i = 0; i < simple.length(); i++) {
            char c = simple.charAt(i);
            if (Character.isLetterOrDigit(c) || c == '_' || c == '$') {
                clean.append(c);
            } else {
                clean.append('_');
            }
        }
        String fileName = (clean.length() == 0 ? "DecompiledClass" : clean.toString()) + ".java";
        return new File(parentDir, fileName);
    }

    @NonNull
    public static String descriptorToDotName(@Nullable String name) {
        if (name == null) return "";
        String s = name.trim();
        if (s.startsWith("L") && s.endsWith(";") && s.length() > 2) {
            s = s.substring(1, s.length() - 1);
        }
        return s.replace('/', '.');
    }

    @NonNull
    public static String buildPseudoJavaFallback(@NonNull ClassDef classDef, @Nullable Throwable cause) {
        StringBuilder sb = new StringBuilder();
        String dotName = descriptorToDotName(classDef.getType());
        int lastDot = dotName.lastIndexOf('.');
        String pkg = lastDot > 0 ? dotName.substring(0, lastDot) : "";
        String simpleName = lastDot >= 0 ? dotName.substring(lastDot + 1) : dotName;

        sb.append("// Fallback structured view (JADX could not cleanly decompile this class)\n");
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
        sb.append(isEnum ? "enum " : isInterface ? "interface " : "class ").append(simpleName).append(" {\n\n");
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
            sb.append("Smali disassembly unavailable: ").append(e.getMessage());
        }
        sb.append("\n*/\n");
        return sb.toString();
    }

    @Nullable
    private static String tryPseudoJavaFromFile(@NonNull File inputFile,
                                                @NonNull String descriptorOrDotName,
                                                @Nullable Throwable cause) {
        String dotName = descriptorToDotName(descriptorOrDotName);
        String targetDesc = dotName.startsWith("L") && dotName.endsWith(";")
                ? dotName
                : "L" + dotName.replace('.', '/') + ";";
        try {
            if (isArchiveName(inputFile.getName())) {
                MultiDexContainer<? extends DexBackedDexFile> container = DexFileFactory.loadDexContainer(inputFile, null);
                for (String entryName : container.getDexEntryNames()) {
                    MultiDexContainer.DexEntry<? extends DexBackedDexFile> entry = container.getEntry(entryName);
                    if (entry == null) continue;
                    for (ClassDef def : entry.getDexFile().getClasses()) {
                        if (targetDesc.equals(def.getType())) return buildPseudoJavaFallback(def, cause);
                    }
                }
            } else {
                DexBackedDexFile dex = DexFileFactory.loadDexFile(inputFile, null);
                for (ClassDef def : dex.getClasses()) {
                    if (targetDesc.equals(def.getType())) return buildPseudoJavaFallback(def, cause);
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    @NonNull
    private static String formatTypeName(@Nullable String descriptor) {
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
                case 'L' -> descriptorToDotName(descriptor.substring(idx));
                default -> descriptor.substring(idx);
            };
        }
        if (arrayDim == 0) return base;
        StringBuilder sb = new StringBuilder(base);
        for (int i = 0; i < arrayDim; i++) sb.append("[]");
        return sb.toString();
    }

    @Nullable
    private static byte[] readZipEntryBytes(@NonNull File zipFile, @NonNull String entryName) {
        try (ZipFile zf = new ZipFile(zipFile)) {
            ZipEntry entry = zf.getEntry(entryName);
            if (entry == null) return null;
            try (InputStream is = zf.getInputStream(entry);
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = is.read(buf)) >= 0) {
                    out.write(buf, 0, n);
                }
                return out.toByteArray();
            }
        } catch (IOException ignored) {
            return null;
        }
    }

    private static boolean isArchiveName(@NonNull String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".apk") || lower.endsWith(".zip") || lower.endsWith(".xapk")
                || lower.endsWith(".apkm") || lower.endsWith(".jar");
    }
}
