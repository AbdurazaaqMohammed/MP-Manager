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
package com.reandroid.apk;

import com.reandroid.archive.ZipEntryMap;
import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.arsc.chunk.xml.AndroidManifestBlock;
import com.reandroid.arsc.chunk.xml.ResXmlAttribute;
import com.reandroid.arsc.value.ValueType;
import com.reandroid.utils.collection.ArrayCollection;

import java.io.Closeable;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.*;
import java.util.zip.Deflater;

public class ApkBundle implements Closeable {
    private final Map<String, ApkModule> mModulesMap;
    private AndroidManifestBlockMerger mManifestMerger;
    private APKLogger apkLogger;
    private int compressionLevel = Deflater.DEFAULT_COMPRESSION;

    public ApkBundle(){
        this.mModulesMap=new HashMap<>();
        this.mManifestMerger = new AndroidManifestBlockMerger();
    }
    public ApkBundle(int compressionLevel){
        this();
        this.compressionLevel = compressionLevel;
    }
    public int getCompressionLevel() {
        return compressionLevel;
    }
    public void setCompressionLevel(int compressionLevel) {
        this.compressionLevel = compressionLevel;
        for(ApkModule module : mModulesMap.values()){
            module.setCompressionLevel(compressionLevel);
        }
    }

    public ApkModule mergeModules() throws IOException {
        return mergeModules(false);
    }
    public ApkModule mergeModules(boolean force) throws IOException {
        List<ApkModule> moduleList=getApkModuleList();
        if(moduleList.size()==0){
            throw new FileNotFoundException("Nothing to merge, empty modules");
        }
        ApkModule base = force ? getBaseModule() : validateModules(moduleList);
        if (base == null) {
            base = getLargestTableModule();
        }
        ApkModule result = new ApkModule(generateMergedModuleName(), new ZipEntryMap());
        result.setCompressionLevel(this.compressionLevel);
        result.setAPKLogger(apkLogger);
        result.setLoadDefaultFramework(false);

        if (base == null) throw new IOException("Missing base APK");
        result.merge(base, force, false);
        AndroidManifestBlockMerger manifestMerger = getManifestMerger();
        if (manifestMerger != null) {
            manifestMerger.reset();
            manifestMerger.initializeBase(result.getAndroidManifest());
        }
        for(ApkModule module:moduleList){
            checkInterrupted();
            if(module==base){
                continue;
            }
            result.merge(module, force, false);
            if (manifestMerger != null) {
                manifestMerger.merge(module.getAndroidManifest());
            }
        }
        if (manifestMerger != null) {
            manifestMerger.sanitize(result);
        }

        // Input signatures cannot authenticate the merged APK.
        result.removeSignatureFiles();

        if(result.hasTableBlock()){
            TableBlock tableBlock=result.getTableBlock();
            tableBlock.sortPackages();
            tableBlock.refresh();
        }
        result.getZipEntryMap().autoSortApkFiles();
        return result;
    }

    private static void checkInterrupted() throws InterruptedIOException {
        if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
    }

    private static ApkModule validateModules(List<ApkModule> modules) throws IOException {
        ApkModule base = null;
        String packageName = null;
        Integer version = null;
        Integer major = null;
        Set<String> splits = new HashSet<>();
        for (ApkModule module : modules) {
            checkInterrupted();
            AndroidManifestBlock manifest = module.getAndroidManifest();
            String name = manifest == null ? null : manifest.getPackageName();
            if (name == null || name.trim().isEmpty()) {
                throw new IOException("Missing manifest or package: " + module.getModuleName());
            }
            Integer low = versionPart(manifest, AndroidManifestBlock.ID_versionCode, null);
            Integer high = versionPart(manifest, 0x01010576, 0); // android:versionCodeMajor
            if (packageName == null) {
                packageName = name;
                version = low;
                major = high;
            } else if (!packageName.equals(name) || !Objects.equals(version, low) || !major.equals(high)) {
                throw new IOException("Incompatible package or version: " + module.getModuleName());
            }
            if (!manifest.isSplit()) {
                if (base != null) throw new IOException("Multiple base APKs");
                base = module;
            } else {
                String split = manifest.getSplit();
                if (split == null || split.trim().isEmpty() || !splits.add(split)) {
                    throw new IOException("Missing or duplicate split name: " + module.getModuleName());
                }
            }
        }
        if (base == null) throw new IOException("Missing base APK");
        return base;
    }

    private static Integer versionPart(AndroidManifestBlock manifest, int id, Integer fallback) throws IOException {
        ResXmlAttribute attribute = manifest.getManifestElement().searchAttributeByResourceId(id);
        if (attribute == null) return fallback;
        ValueType type = attribute.getValueType();
        if (type != ValueType.DEC && type != ValueType.HEX) {
            throw new IOException("Invalid manifest version: " + attribute.getName());
        }
        return attribute.getData();
    }

    public AndroidManifestBlockMerger getManifestMerger() {
        return mManifestMerger;
    }
    public void setManifestMerger(AndroidManifestBlockMerger mManifestMerger) {
        this.mManifestMerger = mManifestMerger;
    }

    private String generateMergedModuleName(){
        Set<String> moduleNames=mModulesMap.keySet();
        String merged="merged";
        int i=1;
        String name=merged;
        while (moduleNames.contains(name)){
            name=merged+"_"+i;
            i++;
        }
        return name;
    }
    private ApkModule getLargestTableModule(){
        ApkModule apkModule=null;
        int chunkSize=0;
        for(ApkModule module:getApkModuleList()){
            if(!module.hasTableBlock()){
                continue;
            }
            TableBlock tableBlock=module.getTableBlock();
            int size=tableBlock.getHeaderBlock().getChunkSize();
            if(apkModule==null || size>chunkSize){
                chunkSize=size;
                apkModule=module;
            }
        }
        return apkModule;
    }
    public ApkModule getBaseModule(){
        for(ApkModule module:getApkModuleList()){
            if(module.isBaseModule()){
                return module;
            }
        }
        return null;
    }
    public List<ApkModule> getApkModuleList(){
        return new ArrayCollection<>(mModulesMap.values());
    }
    public void loadApkDirectory(File dir) throws IOException{
        loadApkDirectory(dir, false);
    }
    public void loadApkDirectory(File dir, boolean recursive) throws IOException {
        if(!dir.isDirectory()){
            throw new FileNotFoundException("No such directory: "+dir);
        }
        List<File> apkList;
        if(recursive){
            apkList = ApkUtil.recursiveFiles(dir, ".apk");
        }else {
            apkList = ApkUtil.listFiles(dir, ".apk");
        }
        if(apkList.size()==0){
            throw new FileNotFoundException("No '*.apk' files in directory: "+dir);
        }
        logMessage("Found apk files: "+apkList.size());
        for(File file:apkList){
            checkInterrupted();
            logVerbose("Loading: "+file.getName());
            String name = ApkUtil.toModuleName(file);
            if (containsApkModule(name)) throw new IOException("Duplicate module name: " + name);
            ApkModule module = ApkModule.loadApkFile(file, name);
            module.setAPKLogger(apkLogger);
            addModule(module);
        }
    }
    public void addModule(ApkModule apkModule){
        apkModule.setLoadDefaultFramework(false);
        apkModule.setCompressionLevel(this.compressionLevel);
        String name = apkModule.getModuleName();
        ApkModule previous = mModulesMap.putIfAbsent(name, apkModule);
        if (previous != null && previous != apkModule) {
            throw new IllegalArgumentException("Duplicate module name: " + name);
        }
    }
    public boolean containsApkModule(String moduleName){
        return mModulesMap.containsKey(moduleName);
    }
    public ApkModule removeApkModule(String moduleName){
        return mModulesMap.remove(moduleName);
    }
    public ApkModule getApkModule(String moduleName){
        return mModulesMap.get(moduleName);
    }
    public List<String> listModuleNames(){
        return new ArrayList<>(mModulesMap.keySet());
    }
    public int countModules(){
        return mModulesMap.size();
    }
    public Collection<ApkModule> getModules(){
        return mModulesMap.values();
    }
    private boolean hasOneTableBlock(){
        for(ApkModule apkModule:getModules()){
            if(apkModule.hasTableBlock()){
                return true;
            }
        }
        return false;
    }
    @Override
    public void close() throws IOException {
        Throwable failure = null;
        try {
            for (ApkModule module : mModulesMap.values()) {
                try {
                    module.close();
                } catch (IOException | RuntimeException | Error error) {
                    if (failure == null) failure = error;
                    else if (failure != error) failure.addSuppressed(error);
                }
            }
        } finally {
            mModulesMap.clear();
        }
        if (failure instanceof IOException error) throw error;
        if (failure instanceof RuntimeException error) throw error;
        if (failure instanceof Error error) throw error;
    }
    public void setAPKLogger(APKLogger logger) {
        this.apkLogger = logger;
    }
    private void logMessage(String msg) {
        if(apkLogger!=null){
            apkLogger.logMessage(msg);
        }
    }
    private void logError(String msg, Throwable tr) {
        if(apkLogger!=null){
            apkLogger.logError(msg, tr);
        }
    }
    private void logVerbose(String msg) {
        if(apkLogger!=null){
            apkLogger.logVerbose(msg);
        }
    }
}
