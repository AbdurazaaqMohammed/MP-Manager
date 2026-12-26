package io.github.abdurazaaqmohammed.feature.files.network;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Reads an SSH private key straight from a SAF document into memory. No temporary or plaintext
 * copy is written: the contents only ever reach the encrypted NetworkProfileStore via the form.
 * Callers run this off the UI thread.
 */
public final class PrivateKeyImporter {
    /** Large enough for any OpenSSH/PEM key, small enough to reject an arbitrary document. */
    static final int MAX_BYTES = 1024 * 1024;

    private final Context context;

    PrivateKeyImporter(Context context) { this.context = context.getApplicationContext(); }

    Result read(Uri uri) throws IOException {
        ContentResolver resolver = context.getContentResolver();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int total = 0;
        try (InputStream in = resolver.openInputStream(uri)) {
            if (in == null) throw new IOException("Could not open private key");
            int count;
            while ((count = in.read(buffer)) != -1) {
                total += count;
                if (total > MAX_BYTES) throw new TooLargeException();
                out.write(buffer, 0, count);
            }
        }
        return new Result(displayName(uri), new String(out.toByteArray(), StandardCharsets.UTF_8));
    }

    /** SAF display name when available; a bare file name is fine for keys with no extension. */
    private String displayName(Uri uri) {
        String name = null;
        if ("content".equals(uri.getScheme())) {
            try (Cursor cursor = context.getContentResolver().query(uri, null, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (index >= 0) name = cursor.getString(index);
                }
            } catch (Exception ignored) { /* Fall back to the Uri's last segment. */ }
        }
        if (name == null || name.trim().isEmpty()) {
            String segment = uri.getLastPathSegment();
            name = segment == null || segment.isEmpty() ? "private_key" : segment;
        }
        return name;
    }

    public static final class Result {
        public final String name;
        public final String contents;
        Result(String name, String contents) { this.name = name; this.contents = contents; }
    }

    static final class TooLargeException extends IOException {
        TooLargeException() { super("Private key exceeds 1 MiB"); }
    }
}
