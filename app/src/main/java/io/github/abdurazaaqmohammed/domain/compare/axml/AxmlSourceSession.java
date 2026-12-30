package io.github.abdurazaaqmohammed.domain.compare.axml;

import java.io.Closeable;
import java.io.IOException;

/** Open handle for decoding XML entries of one APK archive. */
public interface AxmlSourceSession extends Closeable {

    /** Decodes the given archive entry to XML text. The entry must exist. */
    String read(String entryName) throws Exception;

    boolean isArscLib();

    /** Returns the ZIP CRC32 of one entry, or -1 when unavailable. */
    default long entryCrc(String entryName) {
        return -1;
    }

    @Override
    void close() throws IOException;
}
