package io.github.abdurazaaqmohammed.feature.diff;

import java.io.Closeable;
import java.io.IOException;

/** Reads and decodes one archive entry of an APK for the AXML comparator. */
public interface AxmlTextSource extends Closeable {

    /**
     * Decodes the given archive entry to XML text. The entry must exist.
     */
    String read(String entryName) throws Exception;

    boolean isArscLib();

    @Override
    void close() throws IOException;
}
