package io.github.abdurazaaqmohammed.data.editor.text;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

import io.github.abdurazaaqmohammed.domain.editor.text.TranslationEntriesStore;
import io.github.abdurazaaqmohammed.util.io.FileUtils;

/** Implements translation entry storage with files and document providers. */
public final class TranslationEntriesStoreAdapter implements TranslationEntriesStore {
    private static final int MAX_IMPORT_BYTES = 32 * 1024 * 1024;
    private final ContentResolver resolver;

    public TranslationEntriesStoreAdapter(ContentResolver resolver) {
        this.resolver = resolver;
    }

    @Override public String readUri(String uri) throws IOException {
        try (InputStream in = resolver.openInputStream(Uri.parse(uri));
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            if (in == null) throw new IOException("Input stream unavailable");
            FileUtils.copyFile(in, boundedOutput(out, MAX_IMPORT_BYTES));
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    static OutputStream boundedOutput(OutputStream out, int limit) {
        return new OutputStream() {
            private int total;
            private void reserve(int count) throws IOException {
                if (count > limit - total) throw new IOException("File exceeds maximum import size (32 MB)");
                total += count;
            }
            @Override public void write(int value) throws IOException {
                reserve(1);
                out.write(value);
            }
            @Override public void write(byte[] bytes, int offset, int count) throws IOException {
                reserve(count);
                out.write(bytes, offset, count);
            }
        };
    }

    @Override public void writeUri(String uri, String payload) throws IOException {
        try (OutputStream out = resolver.openOutputStream(Uri.parse(uri), "wt")) {
            if (out == null) throw new IOException("Output stream unavailable");
            out.write(payload.getBytes(StandardCharsets.UTF_8));
            out.flush();
        }
    }

    @Override public void writeFile(String path, String payload) throws IOException {
        File file = new File(path);
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs() && !parent.isDirectory()) {
            throw new IOException("Cannot create folder: " + parent.getAbsolutePath());
        }
        try (OutputStream out = new FileOutputStream(file)) {
            out.write(payload.getBytes(StandardCharsets.UTF_8));
            out.flush();
        }
    }

    @Override public String displayName(String value) {
        Uri uri = Uri.parse(value);
        try (Cursor cursor = resolver.query(
                uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) return cursor.getString(index);
            }
        } catch (Exception ignored) {
        }
        return uri.getLastPathSegment();
    }
}
