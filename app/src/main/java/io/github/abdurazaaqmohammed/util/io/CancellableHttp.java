package io.github.abdurazaaqmohammed.util.io;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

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
    private static final OkHttpClient HTTP = new OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .readTimeout(READ_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .followRedirects(false).followSslRedirects(false)
            .retryOnConnectionFailure(false).build();

    private CancellableHttp() {
    }

    public static void download(String url, File destination,
                                TransferControl control, Progress progress) throws Exception {
        downloadOnce(url, destination, -1L, control, progress);
    }

    /** Require HTTPS for the initial URL and every redirect. */
    public static void downloadHttps(String url, File destination,
                                     TransferControl control, Progress progress) throws Exception {
        downloadOnce(url, destination, -1L, control, progress, true);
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
        downloadOnce(startUrl, destination, maxBytes, control, progress, false);
    }

    private static void downloadOnce(String startUrl, File destination, long maxBytes,
                                     TransferControl control, Progress progress,
                                     boolean httpsOnly) throws IOException {
        checkCancelled(control);
        final AtomicReference<Call> activeCall = new AtomicReference<>();
        TransferControl.Listener cancelListener = new TransferControl.Listener() {
            @Override
            public void onCancel() {
                Call call = activeCall.get();
                if (call != null) call.cancel();
            }
        };
        if (control != null) control.addListener(cancelListener);
        boolean success = false;
        try {
            URL currentUrl = new URL(startUrl);
            for (int redirect = 0; redirect <= MAX_REDIRECTS; redirect++) {
                checkCancelled(control);
                if (httpsOnly && !"https".equalsIgnoreCase(currentUrl.getProtocol())) {
                    throw new IOException("Pack downloads require HTTPS");
                }
                Call call = HTTP.newCall(new Request.Builder().url(currentUrl).build());
                activeCall.set(call);
                if (control != null && control.isCancelled()) call.cancel();
                checkCancelled(control);
                try (Response response = call.execute()) {
                    int code = response.code();
                    if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                        String location = response.header("Location");
                        if (location == null || redirect == MAX_REDIRECTS) {
                            throw new IOException("Too many redirects for " + startUrl);
                        }
                        currentUrl = new URL(currentUrl, location);
                        continue;
                    }
                    if (code < 200 || code >= 300) {
                        throw new IOException("HTTP " + code + " for " + currentUrl);
                    }
                    ResponseBody body = response.body();
                    if (body == null) throw new IOException("Empty response for " + currentUrl);
                    long total = body.contentLength();
                    if (maxBytes > 0 && total > maxBytes) {
                        throw new IOException("Downloaded file is too large");
                    }
                    File parent = destination.getParentFile();
                    if (parent != null && !parent.isDirectory()) {
                        //noinspection ResultOfMethodCallIgnored
                        parent.mkdirs();
                    }
                    try (InputStream in = new BufferedInputStream(body.byteStream());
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
                    return;
                } finally {
                    activeCall.compareAndSet(call, null);
                }
            }
        } catch (IOException | RuntimeException e) {
            if (isCancelled(control, e)) {
                throw new TransferCancelledException("Download cancelled");
            }
            throw e;
        } finally {
            if (control != null) control.removeListener(cancelListener);
            Call call = activeCall.getAndSet(null);
            if (call != null) call.cancel();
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
