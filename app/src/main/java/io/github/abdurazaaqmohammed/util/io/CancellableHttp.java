package io.github.abdurazaaqmohammed.util.io;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Shared HTTP file downloader with instant {@link TransferControl} cancellation,
 * determinate byte progress reporting, and partial-file cleanup.
 */
public final class CancellableHttp {

    public interface Progress {
        void onProgress(long done, long total);
    }

    private static final int CONNECT_TIMEOUT_MS = 20_000;
    private static final int READ_TIMEOUT_MS = 60_000;
    private static final int BUFFER_SIZE = 65_536;
    private static final int MAX_REDIRECTS = 5;

    private CancellableHttp() {
    }

    public static void download(String url, File destination,
                                TransferControl control, Progress progress) throws Exception {
        downloadOnce(url, destination, -1L, control, progress);
    }

    public static void download(String url, File destination, long maxBytes,
                                TransferControl control, Progress progress) throws Exception {
        downloadOnce(url, destination, maxBytes, control, progress);
    }

    public static void downloadWithRetries(String url, File destination, int maxAttempts,
                                           TransferControl control, Progress progress) throws Exception {
        int attempts = Math.max(1, maxAttempts);
        IOException last = null;
        for (int attempt = 1; attempt <= attempts; attempt++) {
            checkCancelled(control);
            try {
                downloadOnce(url, destination, -1L, control, progress);
                return;
            } catch (TransferCancelledException cancelled) {
                throw cancelled;
            } catch (IOException e) {
                if (isCancelled(control, e)) {
                    throw new TransferCancelledException("Download cancelled");
                }
                last = e;
                if (attempt == attempts) break;
                final CountDownLatch latch = new CountDownLatch(1);
                TransferControl.Listener wakeListener = new TransferControl.Listener() {
                    @Override
                    public void onCancel() {
                        latch.countDown();
                    }
                };
                if (control != null) control.addListener(wakeListener);
                try {
                    if (control != null && control.isCancelled()) {
                        throw new TransferCancelledException("Download cancelled");
                    }
                    latch.await(1500L * attempt, TimeUnit.MILLISECONDS);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new TransferCancelledException("Download cancelled");
                } finally {
                    if (control != null) control.removeListener(wakeListener);
                }
                checkCancelled(control);
            }
        }
        if (last != null) throw last;
    }

    private static void downloadOnce(String startUrl, File destination, long maxBytes,
                                     TransferControl control, Progress progress) throws IOException {
        checkCancelled(control);
        final AtomicReference<HttpURLConnection> activeConn = new AtomicReference<>();
        TransferControl.Listener cancelListener = new TransferControl.Listener() {
            @Override
            public void onCancel() {
                HttpURLConnection conn = activeConn.get();
                if (conn != null) {
                    try {
                        conn.disconnect();
                    } catch (Exception ignored) {
                    }
                }
            }
        };
        if (control != null) control.addListener(cancelListener);
        boolean success = false;
        try {
            URL currentUrl = new URL(startUrl);
            HttpURLConnection conn = null;
            for (int redirect = 0; redirect <= MAX_REDIRECTS; redirect++) {
                checkCancelled(control);
                conn = (HttpURLConnection) currentUrl.openConnection();
                activeConn.set(conn);
                conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
                conn.setReadTimeout(READ_TIMEOUT_MS);
                conn.setInstanceFollowRedirects(false);
                int code = conn.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String location = conn.getHeaderField("Location");
                    conn.disconnect();
                    activeConn.set(null);
                    if (location == null || redirect == MAX_REDIRECTS) {
                        throw new IOException("Too many redirects for " + startUrl);
                    }
                    currentUrl = new URL(currentUrl, location);
                    continue;
                }
                if (code < 200 || code >= 300) {
                    throw new IOException("HTTP " + code + " for " + currentUrl);
                }
                break;
            }
            if (conn == null) throw new IOException("No connection opened for " + startUrl);
            long total = conn.getContentLengthLong();
            if (maxBytes > 0 && total > maxBytes) {
                throw new IOException("Downloaded file is too large");
            }
            File parent = destination.getParentFile();
            if (parent != null && !parent.isDirectory()) {
                //noinspection ResultOfMethodCallIgnored
                parent.mkdirs();
            }
            try (InputStream in = new BufferedInputStream(conn.getInputStream());
                 OutputStream os = new FileOutputStream(destination)) {
                byte[] buf = new byte[BUFFER_SIZE];
                long done = 0L;
                long lastReport = 0L;
                int n;
                while ((n = in.read(buf)) != -1) {
                    checkCancelled(control);
                    done += n;
                    if (maxBytes > 0 && done > maxBytes) {
                        throw new IOException("Downloaded file is too large");
                    }
                    os.write(buf, 0, n);
                    if (progress != null && done - lastReport >= BUFFER_SIZE) {
                        lastReport = done;
                        progress.onProgress(done, total);
                    }
                }
                checkCancelled(control);
                if (progress != null) progress.onProgress(done, total);
            }
            success = true;
        } catch (IOException e) {
            if (isCancelled(control, e)) {
                throw new TransferCancelledException("Download cancelled");
            }
            throw e;
        } finally {
            if (control != null) control.removeListener(cancelListener);
            HttpURLConnection conn = activeConn.getAndSet(null);
            if (conn != null) {
                try {
                    conn.disconnect();
                } catch (Exception ignored) {
                }
            }
            if (!success && destination.exists()) {
                //noinspection ResultOfMethodCallIgnored
                destination.delete();
            }
        }
    }

    private static void checkCancelled(TransferControl control) {
        if (Thread.currentThread().isInterrupted()) {
            throw new TransferCancelledException("Download interrupted");
        }
        if (control != null) {
            control.checkpoint();
        }
    }

    private static boolean isCancelled(TransferControl control, Throwable e) {
        return (control != null && control.isCancelled())
                || Thread.currentThread().isInterrupted()
                || (e instanceof InterruptedIOException && !(e instanceof SocketTimeoutException))
                || TransferCancelledException.isCancellation(e);
    }
}
