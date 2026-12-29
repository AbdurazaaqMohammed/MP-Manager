package io.github.abdurazaaqmohammed.re.apk;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;

import io.github.abdurazaaqmohammed.util.io.FileUtils;

import mt.signature.generate.Pk8KeyLoader;

/** Line-count cap helper extracted verbatim from {@link SignWrapper}. */
final class SignWrapperCapHelper {

    private SignWrapperCapHelper() {
    }

    public static byte[] readKeyBytesCapped(File file) throws IOException {
        try (InputStream in = FileUtils.getInputStream(file)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int total = 0;
            int read;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > Pk8KeyLoader.MAX_KEY_FILE_BYTES) {
                    throw new IOException("Key file exceeds maximum supported size: " + file.getName());
                }
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        }
    }
}
