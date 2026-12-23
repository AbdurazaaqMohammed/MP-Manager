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

import com.reandroid.app.AndroidManifest;
import com.reandroid.archive.ArchiveInfo;
import com.reandroid.archive.ZipEntryMap;
import com.reandroid.archive.FileInputSource;
import com.reandroid.archive.InputSource;
import com.reandroid.archive.block.ApkSignatureBlock;
import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.arsc.chunk.PackageBlock;
import com.reandroid.arsc.chunk.TypeBlock;
import com.reandroid.arsc.chunk.xml.AndroidManifestBlock;
import com.reandroid.arsc.chunk.xml.ResXmlElement;
import com.reandroid.arsc.container.SpecTypePair;
import com.reandroid.arsc.value.Entry;
import com.reandroid.arsc.value.ResValue;
import com.reandroid.arsc.value.ValueType;
import com.reandroid.json.JSONArray;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public abstract class ApkModuleEncoder extends ApkModuleCoder{
    private DexEncoder mDexEncoder;
    private DexProfileEncoder mDexProfileEncoder;
    public ApkModuleEncoder(){
        super();
    }

    public void scanDirectory(File mainDirectory) throws IOException{
        logMessage("Scanning: " + mainDirectory.getName());
        encodeBinaryManifest(mainDirectory);
        loadArchiveInfo(mainDirectory);
        loadUncompressedFiles(mainDirectory);
        buildResources(mainDirectory);
        encodeDexFiles(mainDirectory);
        encodeDexProfile(mainDirectory);
        scanRootDir(mainDirectory);
        restorePathMap(mainDirectory);
        restoreSignatures(mainDirectory);
        sortFiles();
        refreshTable();
        repairResourceFileReferences(getApkModule(), getApkLogger());
        dropEmptyManifest();
        dropNullTableBlock();
        onScanDirectoryComplete();
    }
    public void encodeBinaryManifest(File mainDirectory){
        File file = new File(mainDirectory, AndroidManifestBlock.FILE_NAME_BIN);
        if(!file.isFile()){
            return;
        }
        logMessage("Using binary xml: " + file.getName());
        FileInputSource inputSource = new FileInputSource(file, AndroidManifestBlock.FILE_NAME);
        getApkModule().add(inputSource);
    }
    public abstract void buildResources(File mainDirectory) throws IOException;
    @Override
    public abstract ApkModule getApkModule();


    void onScanDirectoryComplete(){
    }
    void refreshTable(){
        logMessage("Refreshing resource table ...");
        getApkModule().refreshTable();
        logMessage(getApkModule().getTableBlock().toString());
    }
    private void dropEmptyManifest(){
        ApkModule apkModule = getApkModule();
        if(!apkModule.hasAndroidManifest()){
            return;
        }
        AndroidManifestBlock manifestBlock = apkModule.getAndroidManifest();
        ResXmlElement element = manifestBlock.getDocumentElement();
        if(element.equalsName(AndroidManifest.EMPTY_MANIFEST_TAG) &&
                element.getElementsCount() == 0){
            apkModule.setManifest(null);
            logMessage("Removed empty: " + AndroidManifest.FILE_NAME);
        }
    }
    private void dropNullTableBlock(){
        ApkModule apkModule = getApkModule();
        if(!apkModule.hasTableBlock()){
            return;
        }
        TableBlock loadedTableBlock = apkModule.getLoadedTableBlock();
        TableBlock tableBlock = loadedTableBlock;
        if(tableBlock == null){
            tableBlock = apkModule.getTableBlock(false);
        }
        if(tableBlock.isEmpty() && tableBlock.isNull()){
            apkModule.setTableBlock(null);
            logMessage("Removed empty: " + TableBlock.FILE_NAME);
        }else if(loadedTableBlock == null){
            apkModule.discardTableBlockChanges();
        }
    }
    private void sortFiles(){
        logMessage("Sorting files ...");
        ZipEntryMap archive = getApkModule().getZipEntryMap();
        archive.autoSortApkFiles();
    }
    private void restoreSignatures(File mainDirectory) throws IOException {
        File sigDir = new File(mainDirectory, SIGNATURE_DIRECTORY_NAME);
        if(!sigDir.isDirectory()){
            return;
        }
        logMessage("Loading signatures ...");
        ApkModule apkModule = getApkModule();
        ApkSignatureBlock signatureBlock = new ApkSignatureBlock();
        signatureBlock.scanSplitFiles(sigDir);
        apkModule.setApkSignatureBlock(signatureBlock);
    }
    private void restorePathMap(File mainDirectory) throws IOException{
        File file = new File(mainDirectory, PathMap.JSON_FILE);
        if(!file.isFile()){
            return;
        }
        logMessage("Restoring original file paths ...");
        PathMap pathMap = new PathMap();
        JSONArray jsonArray = new JSONArray(file);
        pathMap.fromJson(jsonArray);
        pathMap.restore(getApkModule());
    }
    private void scanRootDir(File mainDirectory){
        logMessage("Scanning root directory ...");
        File root = new File(mainDirectory, ROOT_DIRECTORY_NAME);
        ZipEntryMap archive = getApkModule().getZipEntryMap();
        List<File> rootFileList = ApkUtil.recursiveFiles(root);
        for(File file:rootFileList){
            String path = ApkUtil.toArchivePath(root, file);
            FileInputSource inputSource = new FileInputSource(file, path);
            archive.add(inputSource);
        }
    }
    public void encodeDexFiles(File mainDirectory) throws IOException {
        logMessage("Building dex ...");
        List<InputSource> dexList = getRawDexEncoder()
                .buildDexFiles(this, mainDirectory);
        ApkModule apkModule = getApkModule();
        apkModule.addAll(dexList);
        DexEncoder dexEncoder = getDexEncoder();
        if(dexEncoder != null){
            dexList = dexEncoder.buildDexFiles(this, mainDirectory);
            apkModule.addAll(dexList);
        }
    }
    public void encodeDexProfile(File mainDirectory) throws IOException {
        DexProfileEncoder encoder = getDexProfileEncoder();
        if (encoder != null) {
            encoder.encodeDexProfile(mainDirectory);
        }
    }

    public DexEncoder getRawDexEncoder() {
        DexFileRawEncoder dexFileRawEncoder = new DexFileRawEncoder();
        dexFileRawEncoder.setApkLogger(getApkLogger());
        return dexFileRawEncoder;
    }
    public DexEncoder getDexEncoder() {
        return mDexEncoder;
    }
    public void setDexEncoder(DexEncoder dexEncoder) {
        this.mDexEncoder = dexEncoder;
    }

    public DexProfileEncoder getDexProfileEncoder() {
        return mDexProfileEncoder;
    }
    public void setDexProfileEncoder(DexProfileEncoder dexProfileEncoder) {
        this.mDexProfileEncoder = dexProfileEncoder;
    }

    /**
     * Resource table entries can reference resource files by path. A path
     * that has no matching file produces an APK that crashes with
     * Resources$NotFoundException when that resource is loaded. Re-point an
     * entry to the file that the decoder names after the entry, and fail the
     * build for anything that cannot be recovered.
     */
    static int repairResourceFileReferences(ApkModule apkModule, APKLogger logger) throws IOException {
        if (apkModule == null || !apkModule.hasTableBlock()) {
            return 0;
        }
        TableBlock tableBlock = apkModule.getTableBlock();
        ZipEntryMap archive = apkModule.getZipEntryMap();
        Set<String> roots = new HashSet<>();
        for (InputSource source : archive.listInputSources()) {
            String alias = source.getAlias();
            int slash = alias.indexOf('/');
            if (slash > 0) {
                roots.add(alias.substring(0, slash));
            }
        }
        if (roots.isEmpty()) {
            return 0;
        }
        List<String> missing = new ArrayList<>();
        int repaired = 0;
        for (PackageBlock packageBlock : tableBlock.listPackages()) {
            if (packageBlock.getId() == 0x01 || "android".equals(packageBlock.getName())) {
                continue;
            }
            for (SpecTypePair pair : packageBlock.listSpecTypePairs()) {
                for (TypeBlock typeBlock : pair) {
                    for (Entry entry : typeBlock) {
                        String path = getReferencedFilePath(entry);
                        if (path == null) {
                            continue;
                        }
                        int slash = path.indexOf('/');
                        if (slash <= 0 || !roots.contains(path.substring(0, slash))) {
                            continue;
                        }
                        if (archive.getInputSource(path) != null) {
                            continue;
                        }
                        String candidate = buildResourceFilePath(entry, path);
                        if (candidate != null && archive.getInputSource(candidate) != null) {
                            entry.getResValue().setValueAsString(candidate);
                            repaired++;
                        } else {
                            missing.add(entry.getTypeName() + '/' + entry.getName() + " -> " + path);
                        }
                    }
                }
            }
        }
        if (repaired > 0 && logger != null) {
            logger.logMessage("Repaired " + repaired + " resource file references");
        }
        if (!missing.isEmpty()) {
            throw new IOException("Resource table references files that are not in the APK: "
                    + missing
                    + ". Decompile the APK again with this version of MP Manager, then build it again.");
        }
        return repaired;
    }

    private static String getReferencedFilePath(Entry entry) {
        if (entry.isComplex() || "string".equals(entry.getTypeName())) {
            return null;
        }
        ResValue value = entry.getResValue();
        if (value == null || value.getValueType() != ValueType.STRING) {
            return null;
        }
        String path = value.getValueAsString();
        return path == null || path.isEmpty() ? null : path;
    }

    private static String buildResourceFilePath(Entry entry, String missingPath) {
        int slash = missingPath.indexOf('/');
        String name = entry.getName();
        if (slash <= 0 || name == null) {
            return null;
        }
        String extension;
        if (missingPath.endsWith(".9.png")) {
            extension = ".9.png";
        } else {
            int dot = missingPath.lastIndexOf('.');
            extension = dot > slash ? missingPath.substring(dot) : "";
        }
        String root = missingPath.substring(0, slash);
        return root + "/" + entry.getTypeName() + entry.getResConfig().getQualifiers()
                + "/" + name + extension;
    }

    void loadArchiveInfo(File mainDirectory) throws IOException {
        ZipEntryMap zipEntryMap = getApkModule().getZipEntryMap();
        zipEntryMap.setArchiveInfo(ArchiveInfo.readJson(mainDirectory));
    }
    void loadUncompressedFiles(File mainDirectory) throws IOException {
        File file = new File(mainDirectory, UncompressedFiles.JSON_FILE);
        UncompressedFiles uncompressedFiles = getApkModule().getUncompressedFiles();
        uncompressedFiles.fromJson(file);
    }

}
