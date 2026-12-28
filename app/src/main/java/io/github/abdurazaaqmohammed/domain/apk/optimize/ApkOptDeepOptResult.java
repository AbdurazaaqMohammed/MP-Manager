package io.github.abdurazaaqmohammed.domain.apk.optimize;

import java.io.File;

/** Typed result summary of a deep optimization run. */
public final class ApkOptDeepOptResult {
    private final File file;
    private final boolean fellBackToRepack;
    private final String fallbackReason;
    private final int classesRemoved;
    private final int methodsRemoved;
    private final int fieldsRemoved;
    private final int entriesRemoved;
    private final int filesRemoved;
    private final int passesUsed;
    private final boolean fixedPoint;

    public ApkOptDeepOptResult(File file, boolean fellBackToRepack, String fallbackReason,
                               int classesRemoved, int methodsRemoved, int fieldsRemoved,
                               int entriesRemoved, int filesRemoved, int passesUsed,
                               boolean fixedPoint) {
        this.file = file;
        this.fellBackToRepack = fellBackToRepack;
        this.fallbackReason = fallbackReason;
        this.classesRemoved = classesRemoved;
        this.methodsRemoved = methodsRemoved;
        this.fieldsRemoved = fieldsRemoved;
        this.entriesRemoved = entriesRemoved;
        this.filesRemoved = filesRemoved;
        this.passesUsed = passesUsed;
        this.fixedPoint = fixedPoint;
    }

    public File getFile() {
        return file;
    }

    public boolean isFellBackToRepack() {
        return fellBackToRepack;
    }

    public String getFallbackReason() {
        return fallbackReason;
    }

    public int getClassesRemoved() {
        return classesRemoved;
    }

    public int getMethodsRemoved() {
        return methodsRemoved;
    }

    public int getFieldsRemoved() {
        return fieldsRemoved;
    }

    public int getEntriesRemoved() {
        return entriesRemoved;
    }

    public int getFilesRemoved() {
        return filesRemoved;
    }

    public int getPassesUsed() {
        return passesUsed;
    }

    public boolean isFixedPoint() {
        return fixedPoint;
    }
}
