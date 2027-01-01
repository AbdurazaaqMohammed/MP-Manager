package io.github.abdurazaaqmohammed.domain.compare.axml;

import java.io.Closeable;
import java.io.IOException;

/** Open handle for decoding XML entries of one APK archive. */
public interface AxmlSourceSession extends Closeable {

    /** Decodes the given archive entry to XML text. The entry must exist. */
    String read(String entryName) throws Exception;

    boolean isArscLib();

    @Override
    void close() throws IOException;
}
