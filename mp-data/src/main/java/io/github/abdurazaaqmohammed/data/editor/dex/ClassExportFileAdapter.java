package io.github.abdurazaaqmohammed.data.editor.dex;

import android.util.AtomicFile;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import io.github.abdurazaaqmohammed.domain.editor.dex.ClassExportPort;

/** Writes UTF-8 exports and restores the previous file after failure. */
public final class ClassExportFileAdapter implements ClassExportPort {
    @Override public synchronized void write(File target, String text) throws IOException {
        if (target.isDirectory()) throw new IOException("Export target is a directory");
        File parent = target.getAbsoluteFile().getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("Could not create directory: " + parent);
        }
        AtomicFile file = new AtomicFile(target);
        FileOutputStream stream = null;
        try {
            stream = file.startWrite();
            stream.write(text.getBytes(StandardCharsets.UTF_8));
            stream.getFD().sync();
            file.finishWrite(stream);
        } catch (IOException | RuntimeException failure) {
            if (stream != null) file.failWrite(stream);
            throw failure;
        }
    }
}
