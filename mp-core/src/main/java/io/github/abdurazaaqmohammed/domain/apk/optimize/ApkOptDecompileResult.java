package io.github.abdurazaaqmohammed.domain.apk.optimize;

import java.io.File;

/** Result of an AAPT2 resource decompile run. */
public final class ApkOptDecompileResult {
    private final File dir;
    private final int xmlFiles;
    private final int copiedFiles;
    private final int failedXml;

    public ApkOptDecompileResult(File dir, int xmlFiles, int copiedFiles, int failedXml) {
        this.dir = dir;
        this.xmlFiles = xmlFiles;
        this.copiedFiles = copiedFiles;
        this.failedXml = failedXml;
    }

    public File getDir() {
        return dir;
    }

    public int getXmlFiles() {
        return xmlFiles;
    }

    public int getCopiedFiles() {
        return copiedFiles;
    }

    public int getFailedXml() {
        return failedXml;
    }
}
