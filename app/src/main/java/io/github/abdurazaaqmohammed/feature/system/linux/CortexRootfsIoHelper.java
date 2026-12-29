package io.github.abdurazaaqmohammed.feature.system.linux;

import io.github.abdurazaaqmohammed.domain.system.linux.CortexRootfsPaths;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * Non-UI download and digest I/O for {@link CortexRootfsManager}.
 *
 * <p>The caller owns threading and progress delivery. This helper performs blocking stream work
 * and reports byte counts through {@link DownloadCallback}.
 */
final class CortexRootfsIoHelper {

    /** Receives download progress and cancellation checks on the worker thread. */
    interface DownloadCallback {
        boolean isCancelled();

        void onProgress(long written, long total);
    }

    private CortexRootfsIoHelper() {
    }

    /** Downloads to a sibling {@code .part} file and renames it into place only on completion. */
    static void download(String url, File destination, DownloadCallback callback)
            throws IOException {
        File parent = destination.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs() && !parent.isDirectory()) {
            throw new IOException("cannot create " + parent);
        }
        File part = new File(parent, CortexRootfsPaths.partFileName(destination.getName()));
        long[] total = {-1};
        long written = 0;
        boolean complete = false;
        try (InputStream in = openStream(url, total);
             OutputStream out = new FileOutputStream(part, false)) {
            byte[] buffer = new byte[65536];
            int read;
            while ((read = in.read(buffer)) != -1) {
                if (callback.isCancelled()) {
                    throw new IOException("cancelled");
                }
                out.write(buffer, 0, read);
                written += read;
                callback.onProgress(written, total[0]);
            }
            complete = true;
        } finally {
            if (!complete) {
                // ~29 MB would otherwise sit in files/ forever after a cancel or a dropped link.
                part.delete();
            }
        }
        if (destination.exists() && !destination.delete()) {
            throw new IOException("cannot replace " + destination);
        }
        if (!part.renameTo(destination)) {
            throw new IOException("cannot move " + part + " to " + destination);
        }
    }

    /** Opens the URL, following the redirects the mirror chain uses, and reports the length. */
    private static InputStream openStream(String url, long[] totalOut) throws IOException {
        String current = url;
        for (int hop = 0; hop < 6; hop++) {
            HttpURLConnection connection = (HttpURLConnection) new URL(current).openConnection();
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(30000);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("User-Agent", "MP-Manager-cortex-rootfs");
            int code = connection.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String location = connection.getHeaderField("Location");
                connection.disconnect();
                current = CortexRootfsPaths.resolveRedirect(current, location);
                continue;
            }
            if (code != 200) {
                connection.disconnect();
                throw new IOException("HTTP " + code + " for " + current);
            }
            totalOut[0] = CortexRootfsPaths.parseContentLength(
                    connection.getHeaderField("Content-Length"));
            return new DisconnectingStream(connection.getInputStream(), connection);
        }
        throw new IOException("too many redirects for " + url);
    }

    static String sha256(File file) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IOException("SHA-256 is not available", e);
        }
        byte[] buffer = new byte[65536];
        try (InputStream in = new FileInputStream(file)) {
            int read;
            while ((read = in.read(buffer)) != -1) {
                digest.update(buffer, 0, read);
            }
        }
        byte[] hash = digest.digest();
        StringBuilder text = new StringBuilder(hash.length * 2);
        for (byte value : hash) {
            text.append(Character.forDigit((value >> 4) & 0xF, 16));
            text.append(Character.forDigit(value & 0xF, 16));
        }
        return text.toString();
    }

    /** Closes the connection together with the stream, so the socket is released at once. */
    private static final class DisconnectingStream extends FilterInputStream {

        private final HttpURLConnection connection;

        DisconnectingStream(InputStream in, HttpURLConnection connection) {
            super(in);
            this.connection = connection;
        }

        @Override
        public void close() throws IOException {
            try {
                super.close();
            } finally {
                connection.disconnect();
            }
        }
    }
}
