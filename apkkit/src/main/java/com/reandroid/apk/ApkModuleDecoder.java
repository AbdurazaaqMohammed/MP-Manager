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

import com.reandroid.archive.ArchiveInfo;
import com.reandroid.archive.InputSource;
import com.reandroid.archive.ZipEntryMap;
import com.reandroid.archive.block.ApkSignatureBlock;
import com.reandroid.archive.io.ZipReadWorker;
import com.reandroid.arsc.chunk.PackageBlock;
import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.dex.model.DexDirectory;
import com.reandroid.dex.sections.Marker;
import com.reandroid.identifiers.PackageIdentifier;
import com.reandroid.identifiers.TableIdentifier;
import com.reandroid.json.JSONArray;
import com.reandroid.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

public abstract class ApkModuleDecoder extends ApkModuleCoder{
    private final ApkModule apkModule;
    private final Set<String> mDecodedPaths;
    private DexDecoder mDexDecoder;
    private DexProfileDecoder mDexProfileDecoder;
    private boolean mLogErrors;
    private DecodeFilter mDecodeFilter;
    private boolean sanitizePaths;

    public ApkModuleDecoder(ApkModule apkModule){
        super();
        this.apkModule = apkModule;
        this.mDecodedPaths = Collections.synchronizedSet(new HashSet<>());
        setApkLogger(apkModule.getApkLogger());
    }
    public final void decode(File mainDirectory) throws IOException{
        onProgress(0, 100);
        checkCancelled();
        initialize();
        if (sanitizePaths) {
            PathSanitizer sanitizer = PathSanitizer.create(getApkModule());
            sanitizer.setCaseInsensitive(isCaseInsensitiveDirectory(mainDirectory));
            sanitizer.setApkLogger(getApkLogger());
            sanitizer.sanitize();
        }
        decodeArchiveInfo(mainDirectory);
        decodeUncompressedFiles(mainDirectory);

        checkCancelled();
        decodeAndroidManifest(mainDirectory);
        onProgress(5, 100);

        checkCancelled();
        decodeResourceTable(mainDirectory);
        onProgress(45, 100);

        checkCancelled();
        decodeDexFiles(mainDirectory);
        onProgress(80, 100);

        checkCancelled();
        extractRootFiles(mainDirectory);

        checkCancelled();
        decodeDexProfile(mainDirectory);
        decodePathMap(mainDirectory);
        dumpSignatures(mainDirectory);
        onProgress(100, 100);
    }
    public abstract void decodeResourceTable(File mainDirectory) throws IOException;
    abstract void decodeAndroidManifest(File mainDirectory) throws IOException;

    public void extractRootFiles(File mainDirectory) throws IOException {
        logMessage("Extracting root files ...");
        File rootDir = new File(mainDirectory, ApkUtil.ROOT_NAME);
        List<InputSource> remaining = new ArrayList<>();
        for(InputSource inputSource:apkModule.getInputSources()){
            if(containsDecodedPath(inputSource.getAlias())){
                continue;
            }
            remaining.add(inputSource);
        }
        int total = remaining.size();
        AtomicInteger extracted = new AtomicInteger(0);
        // Weight the last progress range by bytes when the sources know their
        // length. A count alone reached 80 percent early and then looked
        // frozen while the bulk of the archive was written.
        long knownBytes = 0L;
        boolean bytesKnown = total > 0;
        for (InputSource inputSource : remaining) {
            try {
                long length = inputSource.getLength();
                if (length <= 0) {
                    bytesKnown = false;
                    break;
                }
                knownBytes += length;
            } catch (IOException e) {
                bytesKnown = false;
                break;
            }
        }
        final boolean useBytes = bytesKnown && knownBytes > 0;
        final long totalBytes = knownBytes;
        AtomicLong doneBytes = new AtomicLong(0);
        int cores = Math.max(1, Runtime.getRuntime().availableProcessors());
        ExecutorService executor = cores <= 1 ? null
                : Executors.newFixedThreadPool(cores, r -> new ZipReadWorker(r));
        List<Future<?>> futures = new ArrayList<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        for(InputSource inputSource:remaining){
            Runnable task = () -> {
                try{
                    if(failure.get() != null || isCancelled()){
                        return;
                    }
                    checkCancelled();
                    extractRootFile(rootDir, inputSource);
                    addDecodedPath(inputSource.getAlias());
                    int n = extracted.incrementAndGet();
                    long bytes = 0L;
                    if (useBytes) {
                        try {
                            bytes = doneBytes.addAndGet(Math.max(0L, inputSource.getLength()));
                        } catch (IOException ignored) {
                        }
                    }
                    if (n == total || (n & 7) == 0) {
                        int pct = useBytes
                                ? (int) Math.min(18L, bytes * 18L / totalBytes)
                                : (n * 18) / Math.max(1, total);
                        onProgress(80 + pct, 100);
                    }
                }catch (Throwable t){
                    failure.compareAndSet(null, t);
                }
            };
            if(executor != null){
                futures.add(executor.submit(task));
            }else {
                task.run();
            }
        }
        if(executor != null){
            executor.shutdown();
            try {
                for(Future<?> future:futures){
                    if (isCancelled()) {
                        executor.shutdownNow();
                        break;
                    }
                    try{
                        future.get();
                    }catch (InterruptedException ie){
                        Thread.currentThread().interrupt();
                        if (isCancelled()) {
                            for (Future<?> f : futures) {
                                f.cancel(true);
                            }
                            executor.shutdownNow();
                            break;
                        }
                    }catch (ExecutionException ee){
                        if (ee.getCause() != null) {
                            failure.compareAndSet(null, ee.getCause());
                        }
                        if (isCancelled()) {
                            for (Future<?> f : futures) {
                                f.cancel(true);
                            }
                            executor.shutdownNow();
                            break;
                        }
                    }
                }
            } finally {
                if (isCancelled()) {
                    executor.shutdownNow();
                }
            }
        }
        Throwable error = failure.get();
        if (error == null) {
            checkCancelled();
        }
        if(error != null){
            if (error instanceof Error) {
                throw (Error) error;
            }
            if (error instanceof RuntimeException) {
                throw (RuntimeException) error;
            }
            if (error instanceof IOException) {
                throw (IOException) error;
            }
            throw new IOException(error);
        }
    }
    public void decodeDexProfile(File mainDirectory) throws IOException {
        DexProfileDecoder decoder = getDexProfileDecoder();
        if (decoder != null) {
            decoder.decodeDexProfile(apkModule, mainDirectory);
        }
    }
    public void decodeDexInfo(File mainDirectory)
            throws IOException {
        File file = new File(mainDirectory, "dex-info.json");
        logMessage("Decode: " + file.getName());
        ZipEntryMap zipEntryMap = apkModule.getZipEntryMap();
        DexDirectory dexDirectory = DexDirectory.readStrings(zipEntryMap);
        JSONObject jsonObject = new JSONObject();
        JSONArray jsonArray = new JSONArray();
        Iterator<Marker> markers = dexDirectory.getMarkers();
        while (markers.hasNext()){
            jsonArray.put(markers.next().getJsonObject());
        }
        jsonObject.put("markers", jsonArray);
        jsonObject.write(file);
    }
    public void decodeArchiveInfo(File mainDirectory)
            throws IOException {
        File file = new File(mainDirectory, ArchiveInfo.JSON_FILE);
        logMessage("Decode: " + file.getName());
        ZipEntryMap zipEntryMap = apkModule.getZipEntryMap();
        ArchiveInfo archiveInfo = zipEntryMap.getOrCreateArchiveInfo();
        archiveInfo.writeToDirectory(mainDirectory);
    }
    public void decodeUncompressedFiles(File mainDirectory)
            throws IOException {
        File file = new File(mainDirectory, UncompressedFiles.JSON_FILE);
        logMessage("Decode: " + file.getName());
        UncompressedFiles uncompressedFiles = new UncompressedFiles();
        uncompressedFiles.addCommonExtensions();
        uncompressedFiles.addPath(getApkModule().getZipEntryMap());
        uncompressedFiles.toJson().write(file);
    }
    public void decodeDexFiles(File mainDir) throws IOException {
        ApkModule apkModule = getApkModule();
        List<DexFileInputSource> dexList = apkModule.listDexFiles();
        DexDecoder dexDecoder = getDexDecoder();
        dexDecoder.decodeDex(apkModule, mainDir);
        for(DexFileInputSource inputSource : dexList) {
            addDecodedPath(inputSource.getAlias());
        }
    }
    @Override
    public ApkModule getApkModule() {
        return apkModule;
    }
    public DexDecoder getDexDecoder() {
        if(mDexDecoder == null){
            DexFileRawDecoder rawDecoder = new DexFileRawDecoder();
            rawDecoder.setApkLogger(getApkLogger());
            mDexDecoder = rawDecoder;
        }
        return mDexDecoder;
    }
    public void setDexDecoder(DexDecoder dexDecoder) {
        this.mDexDecoder = dexDecoder;
    }

    public DexProfileDecoder getDexProfileDecoder() {
        return mDexProfileDecoder;
    }
    public void setDexProfileDecoder(DexProfileDecoder dexProfileDecoder) {
        this.mDexProfileDecoder = dexProfileDecoder;
    }

    public void setSanitizePaths(boolean enabled) {
        sanitizePaths = enabled;
    }
    static boolean isCaseInsensitiveDirectory(File directory) {
        if (directory == null || (!directory.isDirectory() && !directory.mkdirs())) return false;
        File probe = null;
        try {
            probe = File.createTempFile(".mp_case_", ".AbC", directory);
            return new File(directory, probe.getName().toLowerCase(java.util.Locale.ROOT)).exists();
        } catch (IOException ignored) {
            return false;
        } finally {
            if (probe != null) probe.delete();
        }
    }
    public void sanitizeFilePaths(){
        PathSanitizer sanitizer = PathSanitizer.create(getApkModule());
        sanitizer.sanitize();
    }
    public void dumpSignatures(File mainDirectory) throws IOException {
        ApkModule apkModule = getApkModule();
        ApkSignatureBlock signatureBlock = apkModule.getApkSignatureBlock();
        if(signatureBlock == null){
            return;
        }
        File sigDir = new File(mainDirectory, ApkUtil.SIGNATURE_DIR_NAME);
        logMessage("Dumping signatures ...");
        signatureBlock.writeSplitRawToDirectory(sigDir);
    }
    public void decodePathMap(File mainDirectory) throws IOException {
        File file = new File(mainDirectory, PathMap.JSON_FILE);
        PathMap pathMap = new PathMap();
        pathMap.add(getApkModule().getZipEntryMap());
        pathMap.toJson().write(file);
    }
    public boolean containsDecodedPath(String path){
        return mDecodedPaths.contains(path);
    }
    public void addDecodedPath(String path){
        mDecodedPaths.add(path);
    }

    public DecodeFilter getDecodeFilter(){
        if(mDecodeFilter == null){
            mDecodeFilter = new DecodeFilter();
        }
        return mDecodeFilter;
    }
    public void setDecodeFilter(DecodeFilter decodeFilter) {
        this.mDecodeFilter = decodeFilter;
    }
    boolean isExcluded(String path){
        return getDecodeFilter().isExcluded(path);
    }

    private void extractRootFile(File rootDir, InputSource inputSource) throws IOException {
        File file = inputSource.toFile(rootDir);
        inputSource.write(file);
    }

    void logOrThrow(String message, Throwable exception) throws IOException{
        if (isCancelled()) {
            if (exception instanceof RuntimeException) {
                throw (RuntimeException) exception;
            }
            checkCancelled();
        }
        if(isLogErrors()){
            logError(message, exception);
            return;
        }
        if(message == null && exception == null){
            return;
        }
        if(exception == null){
            exception = new IOException(message);
        }
        if(exception instanceof IOException){
            throw (IOException) exception;
        }
        throw new IOException(exception);
    }


    public void validateResourceNames(){
        logMessage("Validating resource names ...");
        TableBlock tableBlock = apkModule.getTableBlock();
        TableIdentifier tableIdentifier = new TableIdentifier();
        tableIdentifier.load(tableBlock);
        String msg = tableIdentifier.validateSpecNames();
        if(msg == null){
            logMessage("All resource names are valid");
            return;
        }
        if(tableBlock.removeUnusedSpecs()) {
            msg = msg + ", removed specs";
        }
        logMessage(msg);
    }
    public void validateResourceNames(PackageBlock packageBlock){
        logMessage("Validating: " + packageBlock.getName());
        PackageIdentifier packageIdentifier = new PackageIdentifier();
        packageIdentifier.load(packageBlock);
        String msg = packageIdentifier.validateSpecNames();
        if(msg == null){
            logMessage("[" + packageBlock.getName() + "] All resource names are valid");
            return;
        }
        if(packageBlock.removeUnusedSpecs()) {
            msg = "[" + packageBlock.getName() + "]" + msg + ", removed specs";
            logMessage(msg);
        }
    }
    void initialize(){
        mDecodedPaths.clear();
        ensureTableBlock();
    }
    private void ensureTableBlock(){
        ApkModule apkModule = getApkModule();
        if(apkModule.ensureTableBlock()){
            logMessage("Missing " + TableBlock.FILE_NAME + ", created empty");
        }
    }

    public boolean isLogErrors() {
        return mLogErrors;
    }
    public void setLogErrors(boolean logErrors) {
        this.mLogErrors = logErrors;
    }


    static File toPackageDirectory(File mainDir, PackageBlock packageBlock){
        File dir = new File(mainDir, TableBlock.DIRECTORY_NAME);
        return new File(dir, packageBlock.buildDecodeDirectoryName());
    }
}
