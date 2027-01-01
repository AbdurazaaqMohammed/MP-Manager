package io.github.abdurazaaqmohammed.domain.apk.extract;

import java.io.IOException;

/** Framework archive download or integrity verification failed. */
public class FrameworkUnavailableException extends IOException {
    public FrameworkUnavailableException(String message) {
        super(message);
    }

    public FrameworkUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
