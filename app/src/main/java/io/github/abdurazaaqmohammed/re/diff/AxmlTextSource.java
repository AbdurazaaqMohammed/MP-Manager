package io.github.abdurazaaqmohammed.re.diff;

import java.io.Closeable;
import java.io.IOException;

/** Reads and decodes one archive entry of an APK for the AXML comparator. */
public interface AxmlTextSource extends Closeable {

    /**
     * Decodes the given archive entry to XML text. The entry must exist.
     */
    String read(String entryName) throws Exception;

    boolean isArscLib();

    /** Returns the ZIP CRC32 of one entry, or -1 when unavailable. */
    default long entryCrc(String entryName) {
        return -1;
    }

    @Override
    void close() throws IOException;
}
