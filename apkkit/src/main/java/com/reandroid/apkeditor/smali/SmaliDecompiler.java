/*
 *  Copyright (C) 2022 github.com/REAndroid
 *
 *  Licensed under the Apache License, Version 2.0 (the "License");
 *  you may not use this file except in compliance with the License.
 *  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.reandroid.apkeditor.smali;

import com.android.tools.smali.baksmali.Baksmali;
import com.android.tools.smali.baksmali.BaksmaliOptions;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.VersionMap;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.dexbacked.raw.HeaderItem;
import com.reandroid.apk.APKLogger;
import com.reandroid.apk.ApkModule;
import com.reandroid.apk.DexDecoder;
import com.reandroid.apk.DexFileInputSource;
import com.reandroid.apk.DexTaskContext;
import com.reandroid.apkeditor.decompile.DecompileOptions;
import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.dex.key.TypeKey;
import com.reandroid.dex.model.DexClass;
import com.reandroid.dex.model.DexClassRepository;
import com.reandroid.dex.model.DexDirectory;
import com.reandroid.dex.model.DexFile;
import com.reandroid.dex.model.DexMethod;
import com.reandroid.dex.sections.MapItem;
import com.reandroid.dex.sections.MapList;
import com.reandroid.dex.sections.SectionType;
import com.reandroid.dex.smali.SmaliWriterSetting;
import com.reandroid.dex.smali.formatters.ResourceIdComment;

import org.apache.commons.collections4.Predicate;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

public class SmaliDecompiler implements DexDecoder {

    private final TableBlock tableBlock;
    private final DecompileOptions decompileOptions;
    private ResourceComment mComment;
    private SmaliWriterSetting smaliWriterSetting;
    private Opcodes mCurrentOpcodes;
    private APKLogger apkLogger;
    private boolean mDexForCommentLoaded;

    public SmaliDecompiler(TableBlock tableBlock, DecompileOptions decompileOptions) {
        this.tableBlock = tableBlock;
        this.decompileOptions = decompileOptions;
    }

    @Override
    public void decodeDex(DexFileInputSource inputSource, File mainDir) throws IOException {
        DexTaskContext.Scope prevScope = DexTaskContext.pushScope(apkLogger, 45, 80);
        try {
            if (DecompileOptions.DEX_LIB_INTERNAL.equals(decompileOptions.dexLib)) {
                disassembleWithInternalDexLib(inputSource, mainDir);
            } else {
                disassembleWithJesusFrekeLib(inputSource, mainDir);
            }
        } finally {
            DexTaskContext.popScope(prevScope);
        }
    }
    @Override
    public void decodeDex(ApkModule apkModule, File mainDirectory) throws IOException {
        checkCancelled();
        if (!DecompileOptions.DEX_LIB_INTERNAL.equals(decompileOptions.dexLib)) {
            decodeDexListWithProgress(apkModule, mainDirectory, false);
            return;
        }
        boolean dexChanged = false;
        DexDirectory directory = (DexDirectory) apkModule.getTag(DexDirectory.class);
        try {
            if (directory == null) {
                int size = apkModule.listDexFiles().size();
                logMessage("Dex files: " + size);
                if (size > decompileOptions.loadDex) {
                    DexDirectory dexDirectory = null;
                    try {
                        if (size < decompileOptions.loadDex * 5) {
                            try {
                                dexDirectory = loadMinimalDexForComment(apkModule);
                            } catch (OutOfMemoryError oom) {
                                System.gc();
                                logMessage("Minimal DEX comment index ran out of memory; continuing without comment index");
                            }
                        }
                        decodeDexListWithProgress(apkModule, mainDirectory, false);
                    } finally {
                        if (dexDirectory != null) {
                            try {
                                dexDirectory.close();
                            } catch (Throwable ignored) {
                            }
                        }
                    }
                    return;
                }
                if (shouldSkipFullDexDirectory(apkModule.listDexFiles())) {
                    logMessage("DEX size exceeds safe internal loader memory budget; decoding per-DEX...");
                    decodeDexListWithProgress(apkModule, mainDirectory, false);
                    return;
                }
                logMessage("Loading full dex files ...");
                Predicate<SectionType<?>> filter;
                if (decompileOptions.noDexDebug) {
                    filter = sectionType -> sectionType != SectionType.DEBUG_INFO;
                } else {
                    filter = null;
                }
                directory = DexDirectory.fromZip(apkModule.getZipEntryMap(), filter);
                if (decompileOptions.noDexDebug && isDebugRemoved(directory)) {
                    dexChanged = true;
                }
            }

            checkCancelled();
            dexChanged = removeAnnotations(directory) || dexChanged;

            File smali = toSmaliRoot(mainDirectory);
            SmaliWriterSetting setting = getSmaliWriterSetting(directory);
            warmUpComments(directory);
            checkCancelled();
            DexTaskContext.Scope prevScope = DexTaskContext.pushScope(apkLogger, 45, 80);
            try {
                directory.writeSmali(setting, smali, dexFile -> {
                    checkCancelled();
                    return logBaksmaliDex(dexFile);
                });
            } finally {
                DexTaskContext.popScope(prevScope);
            }
            setting.clearClassComments();
            setting.clearMethodComments();
            directory.close();
            directory = null;
        } catch (OutOfMemoryError oom) {
            if (directory != null) {
                try {
                    directory.close();
                } catch (Throwable ignored) {
                }
                directory = null;
            }
            System.gc();
            checkCancelled();
            logMessage("Internal DEX loader ran out of memory; falling back to baksmali (jf)...");
            com.reandroid.apkeditor.Util.deleteDir(toSmaliRoot(mainDirectory));
            decodeDexListWithProgress(apkModule, mainDirectory, true);
            return;
        }

        if (!dexChanged && !decompileOptions.noCache) {
            List<DexFileInputSource> dexList = apkModule.listDexFiles();
            for (DexFileInputSource inputSource : dexList) {
                checkCancelled();
                writeDexCache(inputSource, mainDirectory);
            }
        }
    }
    private void decodeDexListWithProgress(ApkModule apkModule, File mainDirectory, boolean forceJf) throws IOException {
        List<DexFileInputSource> dexList = apkModule.listDexFiles();
        int total = dexList.size();
        for (int i = 0; i < total; i++) {
            checkCancelled();
            DexFileInputSource inputSource = dexList.get(i);
            DexTaskContext.Scope prevScope = DexTaskContext.pushSliceScope(apkLogger, i, total, 45, 80);
            try {
                if (forceJf || !DecompileOptions.DEX_LIB_INTERNAL.equals(decompileOptions.dexLib)) {
                    disassembleWithJesusFrekeLib(inputSource, mainDirectory);
                } else {
                    disassembleWithInternalDexLib(inputSource, mainDirectory);
                }
            } finally {
                DexTaskContext.popScope(prevScope);
            }
            reportProgress(45 + ((i + 1) * 35) / Math.max(1, total), 100);
        }
    }
    boolean logBaksmaliDex(DexFile dexFile) {
        checkCancelled();
        int count = dexFile.size();
        String layout = count > 1 ? "/" + count : "";
        logMessage("Baksmali: v0" + dexFile.getVersion() + layout
                + "<" + dexFile.getDexClassesCount() + "> " + dexFile.getSimpleName());
        return true;
    }

    private DexDirectory loadMinimalDexForComment(ApkModule apkModule) throws IOException {
        if (!decompileOptions.containsCommentLevel(DecompileOptions.COMMENT_LEVEL_DETAIL)) {
            return null;
        }
        logMessage("Loading basic structures of dex ...");
        DexDirectory dexDirectory = DexDirectory.fromZip(
                apkModule.getZipEntryMap(), SectionType.minimal());
        mDexForCommentLoaded = false;
        getSmaliWriterSetting(dexDirectory);
        mDexForCommentLoaded = true;
        return dexDirectory;
    }
    private void disassembleWithJesusFrekeLib(DexFileInputSource inputSource, File mainDir) throws IOException {
        logMessage("Baksmali: " + inputSource.getAlias());
        File dir = toOutDir(inputSource, mainDir);
        BaksmaliOptions options = new BaksmaliOptions();
        options.localsDirective = true;
        options.sequentialLabels = true;
        //options.skipDuplicateLineNumbers = true;
        options.debugInfo = !decompileOptions.noDexDebug;
        options.codeOffsets = decompileOptions.dexMarkers;
        //options.setCommentProvider(getComment());
        DexBackedDexFile dexFile = getInputDexFile(inputSource, options);
        boolean disassembled = Baksmali.disassembleDexFile(dexFile, dir,
                Runtime.getRuntime().availableProcessors(), options);
        checkCancelled();
        if (!disassembled) {
            // Do not stamp a dex cache for partial output.
            throw new IOException("Baksmali failed for " + inputSource.getAlias());
        }
        writeDexCache(inputSource, mainDir);
    }
    private void disassembleWithInternalDexLib(DexFileInputSource inputSource, File mainDir) throws IOException {
        checkCancelled();
        if (shouldUseJfForDex(inputSource)) {
            logMessage("DEX exceeds safe internal loader memory budget; using baksmali (jf)...");
            disassembleWithJesusFrekeLib(inputSource, mainDir);
            return;
        }
        Predicate<SectionType<?>> filter;
        if (decompileOptions.noDexDebug) {
            filter = sectionType -> sectionType != SectionType.DEBUG_INFO;
        } else {
            filter = null;
        }
        DexFile dexFile = null;
        File dir = null;
        boolean dexChanged = false;
        try {
            dexFile = DexFile.read(inputSource.openStream(), filter);
            dexFile.setSimpleName(inputSource.getAlias());
            logBaksmaliDex(dexFile);
            dexChanged = decompileOptions.noDexDebug && isDebugRemoved(dexFile);
            dexChanged = removeAnnotations(dexFile) || dexChanged;

            SmaliWriterSetting setting = getSmaliWriterSetting(dexFile);
            dir = new File(toSmaliRoot(mainDir), dexFile.buildSmaliDirectoryName());
            checkCancelled();
            dexFile.writeSmali(setting, dir, Runtime.getRuntime().availableProcessors());
            if (!mDexForCommentLoaded) {
                setting.clearClassComments();
                setting.clearMethodComments();
            }
            dexFile.close();
            dexFile = null;
        } catch (OutOfMemoryError oom) {
            if (dexFile != null) {
                try {
                    dexFile.close();
                } catch (Throwable ignored) {
                }
            }
            System.gc();
            checkCancelled();
            logMessage("Internal DEX loader ran out of memory on " + inputSource.getAlias()
                    + "; falling back to baksmali (jf)...");
            if (dir != null) {
                com.reandroid.apkeditor.Util.deleteDir(dir);
            }
            disassembleWithJesusFrekeLib(inputSource, mainDir);
            return;
        }
        if (!dexChanged) {
            writeDexCache(inputSource, mainDir);
        }
    }
    private boolean removeAnnotations(DexClassRepository classRepository) {
        boolean result = false;
        for (String typeName : decompileOptions.removeAnnotations) {
            result = classRepository.removeAnnotations(TypeKey.parse(typeName)) || result;
        }
        return result;
    }
    private void writeDexCache(DexFileInputSource inputSource, File mainDir) throws IOException {
        if (!decompileOptions.noCache) {
            File cache = new File(mainDir, SmaliUtil.CACHE_DIR);
            cache = new File(cache, inputSource.getAlias());
            inputSource.write(cache);
        }
    }
    private File toOutDir(DexFileInputSource inputSource, File mainDir) {
        String name = "classes";
        int num = inputSource.getDexNumber();
        if (num != 0) {
            name = name + num;
        }
        File dir = toSmaliRoot(mainDir);
        dir = new File(dir, name);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }
    private File toSmaliRoot(File mainDir) {
        return new File(mainDir, DexDecoder.SMALI_DIRECTORY_NAME);
    }

    private DexBackedDexFile getInputDexFile(DexFileInputSource inputSource, BaksmaliOptions options) throws IOException {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream(512 * 1024);
        inputSource.write(outputStream);
        outputStream.close();
        byte[] bytes = outputStream.toByteArray();
        int version = HeaderItem.getVersion(bytes, 0);
        int api = VersionMap.mapDexVersionToApi(version);
        options.apiLevel = api;
        Opcodes opcodes = this.mCurrentOpcodes;
        if (opcodes == null || api != opcodes.api) {
            opcodes = Opcodes.forApi(api);
            this.mCurrentOpcodes = opcodes;
        }
        return new DexBackedDexFile(opcodes, bytes);
    }
    public ResourceComment getComment() {
        ResourceComment comment = this.mComment;
        if (comment == null) {
            if (tableBlock != null) {
                comment = new ResourceComment(tableBlock);
                this.mComment = comment;
            }
        }
        return mComment;
    }

    private SmaliWriterSetting getSmaliWriterSetting(DexClassRepository classRepository) {
        SmaliWriterSetting setting = getSmaliWriterSetting();
        if (!mDexForCommentLoaded) {
            setting.clearClassComments();
            setting.clearMethodComments();
            if (decompileOptions.containsCommentLevel(DecompileOptions.COMMENT_LEVEL_DETAIL)) {
                setting.addClassComments(classRepository);
                setting.addMethodComments(classRepository);
            }
        }
        return setting;
    }
    private void warmUpComments(DexClassRepository classRepository) {
        if (!decompileOptions.containsCommentLevel(DecompileOptions.COMMENT_LEVEL_DETAIL)) {
            return;
        }
        Iterator<DexClass> iterator = classRepository.getDexClasses();
        while (iterator.hasNext()) {
            checkCancelled();
            DexClass dexClass = iterator.next();
            try {
                TypeKey typeKey = dexClass.getKey();
                classRepository.getDexClass(typeKey);
                for (Iterator<DexMethod> m = dexClass.declaredMethods(); m.hasNext(); ) {
                    m.next();
                }
            } catch (Throwable ignored) {
            }
        }
    }
    public SmaliWriterSetting getSmaliWriterSetting() {
        SmaliWriterSetting setting = this.smaliWriterSetting;
        if (setting == null) {
            setting = new SmaliWriterSetting();
            this.smaliWriterSetting = setting;
            initializeSmaliWriterSetting(setting);
        }
        return smaliWriterSetting;
    }
    private void initializeSmaliWriterSetting(SmaliWriterSetting setting) {
        initializeSmaliComment(setting);
        setting.setLocalRegistersCount(!decompileOptions.smaliRegisters);
    }
    private void initializeSmaliComment(SmaliWriterSetting setting) {
        if (decompileOptions.containsCommentLevel(DecompileOptions.COMMENT_LEVEL_OFF)) {
            setting.setResourceIdComment((ResourceIdComment) null);
            setting.clearClassComments();
            setting.clearMethodComments();
            setting.setEnableComments(false);
            return;
        }
        if (decompileOptions.containsCommentLevel(DecompileOptions.COMMENT_LEVEL_DETAIL)) {
            setting.setEnableComments(true);
            if (tableBlock != null) {
                setting.setResourceIdComment(ResourceIdComment.of(tableBlock.pickOne(), Locale.getDefault()));
            }
        }
        if (decompileOptions.containsCommentLevel(DecompileOptions.COMMENT_LEVEL_FULL)) {
            setting.setMaximumCommentLines(-1);
            setting.setCommentUnicodeStrings(true);
        }
        if (decompileOptions.containsCommentLevel(DecompileOptions.COMMENT_LEVEL_DETAIL2)) {
            setting.setCommentUnicodeStrings(true);
        }
    }
    private static boolean isDebugRemoved(DexClassRepository classRepository) {
        Iterator<MapList> iterator = classRepository.getItems(SectionType.MAP_LIST);
        while (iterator.hasNext()) {
            MapList mapList = iterator.next();
            MapItem mapItem = mapList.get(SectionType.DEBUG_INFO);
            if (mapItem != null) {
                return classRepository.getCount(SectionType.DEBUG_INFO) == 0;
            }
        }
        return false;
    }

    private static long dexLengthBytes(DexFileInputSource inputSource) {
        if (inputSource == null) {
            return -1L;
        }
        try {
            long len = inputSource.getLength();
            if (len > 0L) {
                return len;
            }
        } catch (IOException ignored) {
        }
        try (InputStream in = inputSource.openStream()) {
            if (in == null) {
                return -1L;
            }
            byte[] hdr = new byte[36];
            int off = 0;
            while (off < hdr.length) {
                int r = in.read(hdr, off, hdr.length - off);
                if (r < 0) {
                    return -1L;
                }
                off += r;
            }
            if (hdr[0] != 0x64 || hdr[1] != 0x65 || hdr[2] != 0x78 || hdr[3] != 0x0a) {
                return -1L;
            }
            return (hdr[32] & 0xffL)
                    | ((hdr[33] & 0xffL) << 8)
                    | ((hdr[34] & 0xffL) << 16)
                    | ((hdr[35] & 0xffL) << 24);
        } catch (IOException ignored) {
            return -1L;
        }
    }

    private static boolean shouldSkipFullDexDirectory(List<DexFileInputSource> dexList) {
        if (dexList == null || dexList.isEmpty()) {
            return false;
        }
        long totalBytes = 0L;
        for (DexFileInputSource src : dexList) {
            long len = dexLengthBytes(src);
            if (len > 0L) {
                totalBytes += len;
            }
        }
        return totalBytes > 0L && !DexTaskContext.fitsInternalDexBudget(totalBytes);
    }

    private static boolean shouldUseJfForDex(DexFileInputSource inputSource) {
        long len = dexLengthBytes(inputSource);
        return len > 0L && !DexTaskContext.fitsInternalDexBudget(len);
    }

    public void setApkLogger(APKLogger apkLogger) {
        this.apkLogger = apkLogger;
    }
    private void checkCancelled() {
        // The task scope knows aborted state even without a PM logger.
        DexTaskContext.checkCancelled();
        APKLogger apkLogger = this.apkLogger;
        if (apkLogger != null) {
            apkLogger.checkCancelled();
        }
    }
    private void reportProgress(int done, int total) {
        APKLogger apkLogger = this.apkLogger;
        if (apkLogger != null) {
            apkLogger.onProgress(done, total);
        }
    }
    private void logMessage(String msg) {
        APKLogger apkLogger = this.apkLogger;
        if (apkLogger != null) {
            apkLogger.logMessage(msg);
        }
    }
}
