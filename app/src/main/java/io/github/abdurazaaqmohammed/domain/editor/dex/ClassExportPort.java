package io.github.abdurazaaqmohammed.domain.editor.dex;

import java.io.File;
import java.io.IOException;

/** Writes a copy without changing the source document state. */
public interface ClassExportPort {
    void write(File target, String text) throws IOException;
}
