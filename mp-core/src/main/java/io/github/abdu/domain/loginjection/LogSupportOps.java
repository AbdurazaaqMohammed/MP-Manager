package io.github.abdu.domain.loginjection;

import com.reandroid.apk.APKLogger;
import com.reandroid.arsc.chunk.xml.AndroidManifestBlock;
import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import io.github.abdu.util.io.TransferCancelledException;
import io.github.abdu.util.io.TransferControl;

// LogInjector package name read, file write, logging and cancellation checks. Bodies move verbatim from LogInjector.
public final class LogSupportOps {
    static String readPackageName(ZipFile zip) {
        if (zip == null) return "";
        try {
            FileHeader header = zip.getFileHeader("AndroidManifest.xml");
            if (header == null) return "";
            byte[] manifestBytes = LogDexEntryOps.readDex(zip, header);
            AndroidManifestBlock manifest = AndroidManifestBlock.load(new ByteArrayInputStream(manifestBytes));
            String pkg = manifest != null ? manifest.getPackageName() : null;
            return pkg != null ? pkg.trim() : "";
        } catch (Exception ignored) {
            return "";
        }
    }

    static void writeBytes(File file, byte[] bytes) throws IOException {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(bytes);
        }
    }

    static void log(APKLogger logger, String message) {
        if (logger != null) logger.logMessage(message);
    }
    static boolean isCancelled(TransferControl control) {
        // A stale interrupt flag on a pooled thread must not cancel work
        // that has no control token. Only honour the flag with a control.
        return control != null && (control.isCancelled() || Thread.currentThread().isInterrupted());
    }
    static void checkCancelled(TransferControl control) throws TransferCancelledException {
        if (isCancelled(control)) throw new TransferCancelledException();
    }
}
