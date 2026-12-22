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
import com.reandroid.archive.InputSource;
import com.reandroid.arsc.chunk.Overlayable;
import com.reandroid.arsc.chunk.PackageBlock;
import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.arsc.chunk.xml.AndroidManifestBlock;
import com.reandroid.arsc.chunk.xml.ResXmlDocument;
import com.reandroid.arsc.coder.xml.XmlCoder;
import com.reandroid.arsc.list.OverlayableList;
import com.reandroid.utils.io.IOUtil;
import com.reandroid.arsc.value.*;
import com.reandroid.json.JSONObject;
import com.reandroid.xml.XMLFactory;
import com.reandroid.xml.XmlIndentingSerializer;
import org.xmlpull.v1.XmlSerializer;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.apache.commons.collections4.Predicate;

public class ApkModuleXmlDecoder extends ApkModuleDecoder implements Predicate<Entry> {
    private final Map<Integer, Set<ResConfig>> decodedEntries;
    private boolean keepResPath;

    public ApkModuleXmlDecoder(ApkModule apkModule){
        super(apkModule);
        this.decodedEntries = new HashMap<>();
    }
    public void setKeepResPath(boolean keepResPath){
        this.keepResPath = keepResPath;
    }
    public boolean keepResPath() {
        return keepResPath;
    }

    @Override
    void initialize(){
        super.initialize();
        validateResourceNames();
    }
    @Override
    public void decodeResourceTable(File mainDirectory) throws IOException{
        TableBlock tableBlock = getApkModule().getTableBlock();
        decodeTableBlock(mainDirectory, tableBlock);
        decodeResFiles(mainDirectory);
        decodeValues(mainDirectory, tableBlock);
        decodeOverlayable(mainDirectory, tableBlock);
    }
    private void decodeTableBlock(File mainDirectory, TableBlock tableBlock) throws IOException {
        try{
            decodePackageInfo(mainDirectory, tableBlock);
            decodePublicXml(mainDirectory, tableBlock);
            addDecodedPath(TableBlock.FILE_NAME);
        }catch (IOException exception){
            logOrThrow("Error decoding resource table", exception);
        }
    }
    private void decodePackageInfo(File mainDirectory, TableBlock tableBlock) throws IOException {
        for(PackageBlock packageBlock:tableBlock.listPackages()){
            decodePackageInfo(mainDirectory, packageBlock);
        }
    }
    private void decodePackageInfo(File mainDirectory, PackageBlock packageBlock) throws IOException {
        File packageDirectory = toPackageDirectory(mainDirectory, packageBlock);
        File packageJsonFile = new File(packageDirectory, PackageBlock.JSON_FILE_NAME);
        JSONObject jsonObject = packageBlock.toJson(false);
        jsonObject.write(packageJsonFile);
    }
    private void decodeResFiles(File mainDirectory) throws IOException{
        if(keepResPath()){
            logMessage("Res files: " + TableBlock.RES_FILES_DIRECTORY_NAME);
        }else {
            logMessage("Res files: " + TableBlock.DIRECTORY_NAME);
        }
        List<ResFile> resFileList = getApkModule().listResFiles();
        int total = resFileList.size();
        if (total == 0) {
            return;
        }
        final boolean keepRes = keepResPath();
        final String[] newPaths = new String[total];
        final boolean[] decodedFlags = new boolean[total];
        // Android's emulated storage (/sdcard) is case-insensitive even though
        // the Java runtime reports a case-sensitive file system. Two resources
        // like EN.xml and En.xml then resolve to one file, and the parallel
        // decoders below corrupt it when they write at the same time.
        final boolean caseInsensitive = isCaseInsensitiveDirectory(mainDirectory);
        final Set<String> usedPaths = ConcurrentHashMap.newKeySet();

        DexTaskContext.runZipWorkerRange(total, 5, 45, getApkLogger(), idx -> {
            if (isCancelled()) {
                return;
            }
            ResFile resFile = resFileList.get(idx);
            boolean binXml = resFile.isBinaryXml();
            if (!binXml) {
                String rawPath = resFile.getFilePath();
                if (rawPath.endsWith(".xml")) {
                    logMessage("Ignore non bin xml: " + rawPath);
                    return;
                }
            }
            Entry entry = resFile.pickOne();
            PackageBlock pkg = entry.getPackageBlock();
            InputSource src = resFile.getInputSource();
            String outPath;
            String updatedPath = null;
            File baseDir;
            if (keepRes) {
                outPath = src.getAlias();
                baseDir = new File(mainDirectory, TableBlock.RES_FILES_DIRECTORY_NAME);
            } else {
                updatedPath = resFile.buildPath(PackageBlock.RES_DIRECTORY_NAME);
                outPath = updatedPath;
                baseDir = toPackageDirectory(mainDirectory, pkg);
            }
            String uniquePath = makeUniquePath(outPath, usedPaths, caseInsensitive);
            if (!uniquePath.equals(outPath)) {
                updatedPath = uniquePath;
                outPath = uniquePath;
            }
            File outFile = new File(baseDir, outPath.replace('/', File.separatorChar));
            logVerbose(src.getAlias());
            if (binXml) {
                try {
                    serializeXml(pkg, src, outFile);
                } catch (Exception ex) {
                    if (ex instanceof RuntimeException && isCancelled()) {
                        throw (RuntimeException) ex;
                    }
                    logOrThrow("Failed to decode: " + resFile.getFilePath(), ex);
                    return;
                }
            } else {
                src.write(outFile);
            }
            newPaths[idx] = updatedPath;
            decodedFlags[idx] = true;
        });

        for (int i = 0; i < total; i++) {
            if (!decodedFlags[i]) {
                continue;
            }
            ResFile item = resFileList.get(i);
            if (newPaths[i] != null) {
                item.setFilePath(newPaths[i]);
            }
            if (!keepRes) {
                // Every entry of this file shares the same decoded file. Mark
                // them all, or the remaining ones are serialized to values XML
                // with a file path that no longer exists after the rename.
                for (Entry entry : item) {
                    addDecodedEntry(entry);
                }
            }
            addDecodedPath(item.getInputSource().getAlias());
        }
    }
    static String makeUniquePath(String path, Set<String> usedPaths, boolean caseInsensitive) {
        String key = caseInsensitive ? path.toLowerCase(Locale.ROOT) : path;
        if (usedPaths.add(key)) {
            return path;
        }
        int slash = path.lastIndexOf('/');
        int dot;
        if (path.endsWith(ResFile.EXT_9_PNG)) {
            dot = path.length() - ResFile.EXT_9_PNG.length();
        } else {
            dot = path.lastIndexOf('.');
        }
        if (dot <= slash) {
            dot = path.length();
        }
        String base = path.substring(0, dot);
        String extension = path.substring(dot);
        int index = 1;
        while (true) {
            String candidate = base + '_' + index + extension;
            key = caseInsensitive ? candidate.toLowerCase(Locale.ROOT) : candidate;
            if (usedPaths.add(key)) {
                return candidate;
            }
            index++;
        }
    }
    private static boolean isCaseInsensitiveDirectory(File directory) {
        if (directory == null) {
            return false;
        }
        if (!directory.exists() && !directory.mkdirs()) {
            return false;
        }
        File probe = new File(directory, ".mp_case_probe_AbC");
        File lower = new File(directory, ".mp_case_probe_abc");
        try {
            if (!probe.createNewFile() && !probe.isFile()) {
                return false;
            }
            return lower.exists();
        } catch (IOException ignored) {
            return false;
        } finally {
            //noinspection ResultOfMethodCallIgnored
            probe.delete();
        }
    }
    private void decodeResFile(File mainDirectory, ResFile resFile)
            throws IOException{
        if(resFile.isBinaryXml()){
            try{
                decodeResXml(mainDirectory, resFile);
            }catch (Exception ex){
                if (ex instanceof RuntimeException && isCancelled()) {
                    throw (RuntimeException) ex;
                }
                logOrThrow("Failed to decode: "
                        + resFile.getFilePath(), ex);
            }
            return;
        }
        String path = resFile.getFilePath();
        if(path.endsWith(".xml")){
            logMessage("Ignore non bin xml: " + path);
            return;
        }
        decodeResRaw(mainDirectory, resFile);
    }
    private void decodeResRaw(File mainDirectory, ResFile resFile)
            throws IOException {
        Entry entry = resFile.pickOne();
        PackageBlock packageBlock = entry.getPackageBlock();

        File file = toDecodeResFile(mainDirectory, resFile, packageBlock);
        InputSource inputSource = resFile.getInputSource();
        logVerbose(inputSource.getAlias());
        inputSource.write(file);
        if(!keepResPath()){
            for (Entry item : resFile) {
                addDecodedEntry(item);
            }
        }
        addDecodedPath(inputSource.getAlias());
    }
    private void decodeResXml(File mainDirectory, ResFile resFile)
            throws IOException{
        Entry entry = resFile.pickOne();
        PackageBlock packageBlock = entry.getPackageBlock();

        File file = toDecodeResFile(mainDirectory, resFile, packageBlock);
        InputSource inputSource = resFile.getInputSource();

        logVerbose(inputSource.getAlias());
        serializeXml(packageBlock, resFile.getInputSource(), file);

        if(!keepResPath()){
            for (Entry item : resFile) {
                addDecodedEntry(item);
            }
        }
        addDecodedPath(inputSource.getAlias());
    }
    private File toDecodeResFile(File mainDirectory, ResFile resFile, PackageBlock packageBlock){
        String path;
        File dir;
        if(keepResPath()){
            path = resFile.getInputSource().getAlias();
            dir = new File(mainDirectory, TableBlock.RES_FILES_DIRECTORY_NAME);
        }else {
            path = resFile.buildPath(PackageBlock.RES_DIRECTORY_NAME);
            dir = toPackageDirectory(mainDirectory, packageBlock);
            resFile.setFilePath(path);
        }
        path = path.replace('/', File.separatorChar);
        return new File(dir, path);
    }
    private void decodePublicXml(File mainDirectory, TableBlock tableBlock)
            throws IOException{
        for(PackageBlock packageBlock:tableBlock.listPackages()){
            decodePublicXml(mainDirectory, packageBlock);
        }
        if(tableBlock.size() == 0){
            decodeEmptyTable(mainDirectory, tableBlock);
        }
    }
    private void decodePublicXml(File mainDirectory, PackageBlock packageBlock)
            throws IOException {
        File packageDirectory = toPackageDirectory(mainDirectory, packageBlock);
        logMessage("public.xml: "
                + packageBlock.getName() + " -> " + packageDirectory.getName());
        File file = new File(packageDirectory, PackageBlock.RES_DIRECTORY_NAME);
        file = new File(file, PackageBlock.VALUES_DIRECTORY_NAME);
        file = new File(file, PackageBlock.PUBLIC_XML);
        packageBlock.serializePublicXml(file);
    }
    private void decodeEmptyTable(File mainDirectory, TableBlock tableBlock) throws IOException {
        logMessage("Decoding empty table ...");
        File packageDirectory = new File(mainDirectory, TableBlock.DIRECTORY_NAME);
        packageDirectory = new File(packageDirectory, PackageBlock.DIRECTORY_NAME_PREFIX + "1");
        logMessage("Empty public.xml: "
                + packageDirectory.getName());
        File file = new File(packageDirectory, PackageBlock.RES_DIRECTORY_NAME);
        file = new File(file, PackageBlock.VALUES_DIRECTORY_NAME);
        file = new File(file, PackageBlock.PUBLIC_XML);
        PackageBlock packageBlock = tableBlock.pickOrEmptyPackage();
        packageBlock.serializePublicXml(file);
    }
    @Override
    public void decodeAndroidManifest(File mainDirectory)
            throws IOException {
        if(containsDecodedPath(AndroidManifest.FILE_NAME)){
            return;
        }
        if(!getApkModule().hasAndroidManifest()){
            decodeEmptyAndroidManifestXml(mainDirectory);
        }else if(isExcluded(AndroidManifest.FILE_NAME)){
            decodeAndroidManifestBin(mainDirectory);
        }else {
            decodeAndroidManifestXml(mainDirectory);
        }
    }
    private void decodeEmptyAndroidManifestXml(File mainDirectory) throws IOException {
        logMessage("WARN: Missing " + AndroidManifest.FILE_NAME
                + ", could be framework apk or you are decompiling wrong apk file");
        File file = new File(mainDirectory, AndroidManifest.FILE_NAME);
        XmlSerializer serializer = XMLFactory.newSerializer(file);
        serializer.startDocument("utf-8", null);
        serializer.text("\n");
        serializer.startTag(null, AndroidManifest.EMPTY_MANIFEST_TAG);
        serializer.endTag(null, AndroidManifest.EMPTY_MANIFEST_TAG);
        serializer.endDocument();
        serializer.flush();
        IOUtil.close(serializer);
        addDecodedPath(AndroidManifest.FILE_NAME);
    }
    private void decodeAndroidManifestXml(File mainDirectory)
            throws IOException {
        AndroidManifestBlock manifestBlock = getApkModule().getAndroidManifest();
        File file = new File(mainDirectory, AndroidManifest.FILE_NAME);
        logMessage("Decoding: " + file.getName());
        PackageBlock packageBlock = manifestBlock.getPackageBlock();
        if(packageBlock == null){
            int packageId = manifestBlock.guessCurrentPackageId();
            TableBlock tableBlock = getApkModule().getTableBlock();
            packageBlock = tableBlock.pickOne(packageId);
            if(packageBlock == null){
                packageBlock = tableBlock.pickOne();
            }
        }
        serializeXml(packageBlock, manifestBlock, file);
        addDecodedPath(AndroidManifest.FILE_NAME);
    }
    private void decodeAndroidManifestBin(File mainDirectory)
            throws IOException {
        File file = new File(mainDirectory, AndroidManifest.FILE_NAME_BIN);
        logMessage("Decode manifest binary: " + file.getName());
        ApkModule apkModule = getApkModule();
        InputSource inputSource = apkModule.getManifestOriginalSource();
        if(inputSource == null){
            inputSource = apkModule.getInputSource(AndroidManifest.FILE_NAME);
        }
        inputSource.write(file);
        addDecodedPath(AndroidManifest.FILE_NAME);
    }
    private void serializeXml(PackageBlock packageBlock, ResXmlDocument document, File outFile)
            throws IOException {
        if(packageBlock != null && document.getPackageBlock() == null){
            document.setPackageBlock(packageBlock);
        }
        XmlSerializer serializer = XMLFactory.newSerializer(outFile, document.getEncoding());
        document.serialize(serializer);
        IOUtil.close(serializer);
    }
    private void serializeXml(PackageBlock packageBlock, InputSource inputSource, File outFile)
            throws IOException {
        ResXmlDocument document = new ResXmlDocument();
        document.readBytes(inputSource.openStream());
        document.setPackageBlock(packageBlock);
        serializeXml(packageBlock, document, outFile);
    }
    private void addDecodedEntry(Entry entry){
        if(entry.isNull()){
            return;
        }
        int resourceId= entry.getResourceId();
        Set<ResConfig> resConfigSet = decodedEntries.get(resourceId);
        if(resConfigSet==null){
            resConfigSet=new HashSet<>();
            decodedEntries.put(resourceId, resConfigSet);
        }
        resConfigSet.add(entry.getResConfig());
    }
    private boolean containsDecodedEntry(Entry entry){
        Set<ResConfig> resConfigSet = decodedEntries.get(entry.getResourceId());
        if(resConfigSet == null){
            return false;
        }
        return resConfigSet.contains(entry.getResConfig());
    }
    private void decodeValues(File mainDirectory, TableBlock tableBlock) throws IOException {
        File resourcesDir = new File(mainDirectory, TableBlock.DIRECTORY_NAME);
        XmlCoder xmlCoder = XmlCoder.getInstance();
        xmlCoder.VALUES_XML.decodeTable(resourcesDir, tableBlock, this);
    }
    private void decodeOverlayable(File mainDirectory, TableBlock tableBlock) throws IOException {
        for (PackageBlock packageBlock : tableBlock) {
            decodeOverlayable(mainDirectory, packageBlock);
        }
    }
    private void decodeOverlayable(File mainDirectory, PackageBlock packageBlock) throws IOException {
        OverlayableList overlayableList = packageBlock.getOverlayableList();
        if(overlayableList.isEmpty()) {
            return;
        }
        logMessage("Decode: overlayable");
        File packageDirectory = toPackageDirectory(mainDirectory, packageBlock);
        File file = new File(packageDirectory, PackageBlock.RES_DIRECTORY_NAME);
        file = new File(file, PackageBlock.VALUES_DIRECTORY_NAME);
        file = new File(file, Overlayable.FILE_NAME_XML);
        XmlSerializer serializer = new XmlIndentingSerializer(XMLFactory.newSerializer(file));
        XMLFactory.setEnableIndentAttributes(serializer, false);
        overlayableList.serialize(serializer);
    }
    @Override
    public boolean evaluate(Entry entry) {
        return containsDecodedEntry(entry);
    }
}
