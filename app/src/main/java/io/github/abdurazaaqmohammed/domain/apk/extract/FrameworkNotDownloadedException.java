package io.github.abdurazaaqmohammed.domain.apk.extract;

import java.io.IOException;

/** Requested framework APK is not downloaded or its cached copy failed verification. */
public class FrameworkNotDownloadedException extends IOException {
    public FrameworkNotDownloadedException(String message) {
        super(message);
    }

    public FrameworkNotDownloadedException(String message, Throwable cause) {
        super(message, cause);
    }
}
