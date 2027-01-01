package io.github.abdurazaaqmohammed.domain.compare.core;

import java.io.File;

/** A left/right pair of extracted or decoded files. */
public final class FilePair {
    public final File leftFile;
    public final File rightFile;

    public FilePair(File leftFile, File rightFile) {
        this.leftFile = leftFile;
        this.rightFile = rightFile;
    }

    public File getLeftFile() {
        return leftFile;
    }

    public File getRightFile() {
        return rightFile;
    }
}
