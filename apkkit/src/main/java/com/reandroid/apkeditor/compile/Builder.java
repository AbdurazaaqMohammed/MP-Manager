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
package com.reandroid.apkeditor.compile;

import com.reandroid.apk.APKLogger;
import com.reandroid.apk.ApkModule;
import com.reandroid.apk.ApkModuleJsonEncoder;
import com.reandroid.apk.ApkModuleRawEncoder;
import com.reandroid.apk.ApkModuleXmlEncoder;
import com.reandroid.apk.DexProfileEncoder;
import com.reandroid.CommandExecutor;
import com.reandroid.apkeditor.Options;
import com.reandroid.apkeditor.smali.SmaliCompiler;
import com.reandroid.archive.ArchiveFile;
import com.reandroid.archive.block.ApkSignatureBlock;
import com.reandroid.archive.writer.ApkFileWriter;
import com.reandroid.arsc.coder.xml.XmlCoder;

import java.io.File;
import java.io.IOException;

public class Builder extends CommandExecutor<BuildOptions> {

    public Builder(BuildOptions options, APKLogger logger){
        super(options, "[BUILD] ", logger);
    }

    @Override
    public void runCommand() throws IOException {
        BuildOptions options = getOptions();
        delete(options.outputFile);
        String type = options.type;
        if (Options.TYPE_SIG.equals(type)) {
            restoreSignatures();
        } else if(Options.TYPE_RAW.equals(type)) {
            buildRaw();
        } else if(Options.TYPE_XML.equals(type)) {
            buildXml();
        } else if(Options.TYPE_JSON.equals(type)) {
            buildJson();
        }
    }
    private void restoreSignatures() throws IOException {
        logMessage("Restoring signatures ...");
        BuildOptions options = getOptions();
        ArchiveFile archive = new ArchiveFile(options.inputFile);
        ApkFileWriter apkWriter = new ApkFileWriter(options.outputFile, archive.getInputSources());
        apkWriter.setAPKLogger(logger);
        ApkSignatureBlock apkSignatureBlock = new ApkSignatureBlock();
        apkSignatureBlock.scanSplitFiles(options.signaturesDirectory);
        apkWriter.setApkSignatureBlock(apkSignatureBlock);
        logMessage("Writing apk...");
        apkWriter.write();
        logMessage("Saved to: " + options.outputFile);
        apkWriter.close();
    }
    private static APKLogger scaleLogger(APKLogger delegate, int startPct, int endPct) {
        if (delegate == null) return null;
        return new APKLogger() {
            @Override public void logMessage(String s) { delegate.logMessage(s); }
            @Override public void logError(String s, Throwable t) { delegate.logError(s, t); }
            @Override public void logVerbose(String s) { delegate.logVerbose(s); }
            @Override public void onProgress(int done, int total) {
                int safeTotal = Math.max(1, total);
                int clampedDone = Math.max(0, Math.min(done, safeTotal));
                int scaled = startPct + (int) (((long) clampedDone * (endPct - startPct)) / safeTotal);
                delegate.onProgress(scaled, 100);
            }
            @Override public void checkCancelled() { delegate.checkCancelled(); }
            @Override public boolean isCancelled() { return delegate.isCancelled(); }
            @Override public void close() { delegate.close(); }
        };
    }
    public void buildJson() throws IOException {
        logMessage("Scanning JSON directory ...");
        APKLogger encodeLogger = scaleLogger(logger, 0, 40);
        APKLogger writeLogger = scaleLogger(logger, 40, 100);
        ApkModuleJsonEncoder encoder=new ApkModuleJsonEncoder();
        encoder.setApkLogger(encodeLogger);


        BuildOptions options = getOptions();

        encoder.setDexEncoder(getSmaliCompiler(encodeLogger));
        encoder.setDexProfileEncoder(getDexProfileEncoder(encodeLogger));

        encoder.scanDirectory(options.inputFile);
        ApkModule loadedModule = encoder.getApkModule();
        if(options.resDirName!=null){
            logMessage("Renaming resources root dir: "+options.resDirName);
            loadedModule.setResourcesRootDir(options.resDirName);
        }
        if(options.validateResDir){
            logMessage("Validating resources dir ...");
            loadedModule.validateResourcesDir();
        }
        loadedModule.getZipEntryMap().autoSortApkFiles();
        loadedModule.setAPKLogger(writeLogger);
        writeApk(loadedModule);
    }
    public void buildXml() throws IOException {
        logMessage("Scanning XML directory ...");
        XmlCoder.getInstance().getSetting().setLogger(this);
        APKLogger encodeLogger = scaleLogger(logger, 0, 40);
        APKLogger writeLogger = scaleLogger(logger, 40, 100);
        ApkModuleXmlEncoder encoder=new ApkModuleXmlEncoder();
        encoder.setApkLogger(encodeLogger);

        BuildOptions options = getOptions();

        encoder.setDexEncoder(getSmaliCompiler(encodeLogger));
        encoder.setDexProfileEncoder(getDexProfileEncoder(encodeLogger));

        ApkModule loadedModule = encoder.getApkModule();
        loadedModule.setAPKLogger(encodeLogger);

        loadedModule.setPreferredFramework(options.frameworkVersion);
        for (File file : options.frameworks) {
            loadedModule.addExternalFramework(file);
        }
        encoder.scanDirectory(options.inputFile);
        loadedModule = encoder.getApkModule();
        loadedModule.setAPKLogger(writeLogger);
        writeApk(loadedModule);
    }
    public void buildRaw() throws IOException {
        logMessage("Scanning Raw directory ...");
        APKLogger encodeLogger = scaleLogger(logger, 0, 40);
        APKLogger writeLogger = scaleLogger(logger, 40, 100);
        ApkModuleRawEncoder encoder = new ApkModuleRawEncoder();
        encoder.setApkLogger(encodeLogger);

        BuildOptions options = getOptions();
        if(!options.validateResDir && options.resDirName == null) {
            encoder.setKeepOriginal(true);
            logMessage("Keep original binaries");
        }

        encoder.setDexEncoder(getSmaliCompiler(encodeLogger));
        encoder.setDexProfileEncoder(getDexProfileEncoder(encodeLogger));

        ApkModule loadedModule = encoder.getApkModule();
        loadedModule.setAPKLogger(encodeLogger);

        loadedModule.setPreferredFramework(options.frameworkVersion);
        for(File file : options.frameworks){
            loadedModule.addExternalFramework(file);
        }
        encoder.scanDirectory(options.inputFile);
        loadedModule = encoder.getApkModule();
        loadedModule.setAPKLogger(writeLogger);
        writeApk(loadedModule);
    }
    private void writeApk(ApkModule apkModule) throws IOException {
        BuildOptions options = getOptions();
        if (!Options.TYPE_RAW.equals(options.type) && !Options.TYPE_SIG.equals(options.type)) {
            applyExtractNativeLibs(apkModule, options.getExtractNativeLibs());
        }
        logMessage("Writing apk...");
        apkModule.writeApk(options.outputFile, null);
        apkModule.close();
        logMessage("Saved to: " + options.outputFile);
    }
    private SmaliCompiler getSmaliCompiler(APKLogger compilerLogger) {
        SmaliCompiler smaliCompiler = new SmaliCompiler(getOptions());
        smaliCompiler.setApkLogger(compilerLogger);
        return smaliCompiler;
    }
    private DexProfileEncoder getDexProfileEncoder(APKLogger encoderLogger) {
        DexProfileEncoderImpl encoder = new DexProfileEncoderImpl(getOptions());
        encoder.setApkLogger(encoderLogger);
        return encoder;
    }
}
