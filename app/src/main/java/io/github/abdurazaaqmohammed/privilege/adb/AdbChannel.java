package io.github.abdurazaaqmohammed.privilege.adb;

import java.io.Closeable;
import java.io.IOException;

/** One open ADB stream. The shell process code depends on this, not on the ADB library. */
public interface AdbChannel extends Closeable {
    /** Returns -1 at the end of the stream. */
    int read(byte[] buffer, int offset, int length) throws IOException;

    /** Writes and flushes all of {@code data}. */
    void write(byte[] data) throws IOException;
}
