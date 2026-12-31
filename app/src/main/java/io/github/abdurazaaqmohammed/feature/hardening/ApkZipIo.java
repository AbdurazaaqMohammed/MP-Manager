package io.github.abdurazaaqmohammed.feature.hardening;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;

import io.github.abdurazaaqmohammed.util.io.FileUtils;

/** Shared APK zip entry IO for the hardening pipelines. */
final class ApkZipIo {

    private ApkZipIo() {
    }

    static byte[] readEntry(File apk, String entry) throws IOException {
        try (ZipFile zip = new ZipFile(apk)) {
            FileHeader header = zip.getFileHeader(entry);
            if (header == null) throw new IOException("Missing " + entry);
            try (InputStream in = zip.getInputStream(header);
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[64 * 1024];
                int read;
                while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
                return out.toByteArray();
            }
        }
    }

    static void write(File file, byte[] bytes) throws IOException {
        File parent = file.getParentFile();
        if (parent != null) parent.mkdirs();
        try (OutputStream out = new FileOutputStream(file)) {
            out.write(bytes);
        }
    }

    static void deleteTree(File file) {
        FileUtils.deleteTreeParallel(file, null);
    }
}
