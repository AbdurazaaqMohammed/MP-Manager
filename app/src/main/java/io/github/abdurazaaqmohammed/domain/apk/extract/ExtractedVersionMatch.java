package io.github.abdurazaaqmohammed.domain.apk.extract;

import java.io.File;

/** Newest extracted version found for an app and its comparison status. */
public final class ExtractedVersionMatch {
    public static final int STATUS_SAME = 0;
    public static final int STATUS_NEWER = 1;
    public static final int STATUS_OLDER = -1;

    public final File file;
    public final String version;
    public final int status;

    public ExtractedVersionMatch(File file, String version, int status) {
        this.file = file;
        this.version = version;
        this.status = status;
    }

    public File file() {
        return file;
    }

    public String version() {
        return version;
    }

    public int status() {
        return status;
    }
}
