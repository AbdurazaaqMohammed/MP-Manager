package io.github.abdurazaaqmohammed.feature.reader;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.view.View;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.File;
import java.io.FileInputStream;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.ratul.topactivity.App;

/**
 * Shared HTML-to-bitmap rasterizer for the Office engine's image mode.
 * Renders one unit's chapter HTML in an offscreen WebView on the main thread
 * and captures it as a bitmap; the result is a frozen snapshot (never re-laid
 * out). Slicing logic per format (sheet/slide/document page) lives with the
 * engine; this class only knows "render this HTML file at this size".
 *
 * <p>Threading: the caller runs on a background IO thread. All WebView work
 * posts to the shared main handler from AppExecutors. The caller blocks on a
 * latch and gets the bitmap, an exception, or null after the hard timeout.
 * The main side always destroys its WebView, so no render leaks a view.</p>
 *
 * <p>Resources: unit HTML references session-dir images by relative name.
 * The rasterizer inlines every image as a data: URI before the load, then
 * loads with an about:blank base. This avoids file access grants entirely:
 * loadDataWithBaseURL with a file:// base makes the main frame a file URL,
 * which setAllowFileAccess(false) blocks on API 30+. JS stays off; network
 * loads stay blocked; all WebView hardening mirrors the reader activity.</p>
 *
 * <p>Sizing: the view measures at the page spec width times the screen
 * density (unit scale). The capture keeps the natural content height; the
 * spec height acts as a floor for slide canvases. A uniform bitmap scale
 * after capture then fills the target width. This scale is deterministic;
 * it avoids viewport zoom quirks. Captures clamp to 4096 px per side and to
 * a 16.7M pixel budget; a clamped capture clips surplus content.</p>
 */
final class OfficeHtmlRasterizer {

    /** Hard deadline for one render. After it the result is null. */
    private static final long TIMEOUT_MS = 10_000L;
    /** Wait after onPageFinished so local images decode and layout settles. */
    private static final long CAPTURE_DELAY_MS = 300L;
    /** Grace added to the caller's latch wait beyond the render deadline. */
    private static final long LATCH_GRACE_MS = 2_000L;
    /** Side clamp for one capture, in pixels. */
    private static final int MAX_DIMENSION_PX = 4096;
    /** Total pixel budget for one capture, in pixels. */
    private static final long MAX_PIXEL_BUDGET = 16_700_000L;
    /** Width used when the caller and the page spec give no width. */
    private static final int DEFAULT_TARGET_WIDTH_PX = 1080;
    /** Chapter file read limit. Same cap as the reader activity. */
    private static final long MAX_HTML_BYTES = 16L * 1024 * 1024;
    /** Single image inline limit, in bytes. */
    private static final long MAX_IMAGE_BYTES = 8L * 1024 * 1024;
    /** Total image inline budget per render, in bytes. */
    private static final long TOTAL_IMAGE_BUDGET = 32L * 1024 * 1024;
    /** Style placeholder written by ReaderEngine.chapterHtml. */
    private static final String STYLE_PLACEHOLDER = "<!--READER_STYLE-->";
    /** Image sources inside img elements. Group 2 is the reference. */
    private static final Pattern IMG_SRC = Pattern.compile(
            "<img\\b[^>]*\\bsrc=([\"'])([^\"']*)\\1", Pattern.CASE_INSENSITIVE);
    /** Image references inside inline CSS. Group 2 is the reference. */
    private static final Pattern CSS_URL = Pattern.compile(
            "url\\(\\s*([\"']?)([^\"')]+)\\1\\s*\\)", Pattern.CASE_INSENSITIVE);

    private OfficeHtmlRasterizer() {}

    /**
     * Renders the chapter file of {@code page} at {@code targetWidthPx}
     * width. A target of 0 or less falls back to the page spec width.
     * Returns an ARGB_8888 bitmap with a white background. Returns null
     * after the hard timeout, and for an out-of-range page. Throws when the
     * caller runs on the main thread, or when the render fails.
     */
    static Bitmap render(OfficeDocEngine engine, int page, int targetWidthPx) throws Exception {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            throw new IllegalStateException("Office image render must run off the main thread");
        }
        if (page < 0 || page >= engine.unitCount()) return null;
        OfficeDocEngine.PageSpec spec = engine.pageSpec(page);
        Context app = App.getInstance();
        if (app == null) throw new IllegalStateException("Application context unavailable");
        // Image mode keeps document-natural colors: drop the reader stylesheet
        // and pin an explicit light scheme so WebView dark rendering modes
        // (force dark / algorithmic darkening) can never darken the snapshot;
        // night appearance is applied solely by the view's color filter.
        String html = ReaderStore.readTextFile(engine.chapterFile(page), MAX_HTML_BYTES);
        html = html.replace(STYLE_PLACEHOLDER,
                "<meta name=\"color-scheme\" content=\"light\">"
                + "<style>html{color-scheme:light!important;}"
                + "body{background:#ffffff!important;color:#111111!important;}"
                + "td,th{background:transparent;}</style>");
        html = inlineSessionImages(html, engine.sessionDir());
        float density = app.getResources().getDisplayMetrics().density;
        int specWidth = spec == null ? 0 : Math.max(0, spec.widthPx);
        int specHeight = spec == null ? 0 : Math.max(0, spec.heightPx);
        int target = targetWidthPx > 0 ? Math.min(targetWidthPx, MAX_DIMENSION_PX)
                : (specWidth > 0 ? Math.min(specWidth, MAX_DIMENSION_PX) : DEFAULT_TARGET_WIDTH_PX);
        // Layout at unit scale: spec size is in CSS px; WebView maps 1 CSS px
        // to density device px. The output scale cancels the density again.
        int layoutWidth = specWidth > 0 ? Math.max(1, Math.round(specWidth * density)) : target;
        int floorHeight = specHeight > 0 ? Math.max(1, Math.round(specHeight * density)) : 0;
        RenderJob job = new RenderJob(app, html, layoutWidth, floorHeight, target);
        AppExecutors.mainHandler().post(job);
        try {
            job.latch.await(TIMEOUT_MS + LATCH_GRACE_MS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            AppExecutors.mainHandler().post(job::timeout);
            throw new java.io.IOException("Office image render interrupted", e);
        }
        Outcome result = job.outcome.get();
        if (result == null) return null;
        if (result.error != null) {
            throw result.error instanceof Exception ? (Exception) result.error
                    : new IllegalStateException(result.error);
        }
        return result.bitmap;
    }

    /** Replaces relative session-dir image references with data: URIs. */
    private static String inlineSessionImages(String html, File sessionDir) {
        AtomicLong budget = new AtomicLong(TOTAL_IMAGE_BUDGET);
        html = replaceReferences(html, IMG_SRC, sessionDir, budget);
        return replaceReferences(html, CSS_URL, sessionDir, budget);
    }

    /** Rebuilds {@code html} with each pattern group 2 swapped for a data URI. */
    private static String replaceReferences(String html, Pattern pattern,
            File sessionDir, AtomicLong budget) {
        Matcher matcher = pattern.matcher(html);
        if (!matcher.find()) return html;
        StringBuilder out = new StringBuilder(html.length());
        int from = 0;
        do {
            String reference = matcher.group(2);
            String dataUri = resolveDataUri(reference, sessionDir, budget);
            out.append(html, from, matcher.start(2));
            if (dataUri == null) {
                out.append(reference);
            } else {
                out.append(Matcher.quoteReplacement(dataUri));
            }
            from = matcher.end(2);
        } while (matcher.find());
        out.append(html, from, html.length());
        return out.toString();
    }

    /** Returns a data URI for a relative session-dir image, or null. */
    private static String resolveDataUri(String reference, File sessionDir, AtomicLong budget) {
        if (reference == null) return null;
        String name = reference.trim().replace("&amp;", "&");
        if (name.isEmpty() || !isImageName(name)) return null;
        if (name.contains(":") || name.startsWith("/") || name.startsWith("//")) return null;
        File root;
        File file;
        try {
            root = sessionDir.getCanonicalFile();
            file = new File(root, name).getCanonicalFile();
        } catch (Exception e) {
            return null;
        }
        if (!file.getPath().startsWith(root.getPath() + File.separator) || !file.isFile()) {
            return null;
        }
        long length = file.length();
        if (length <= 0 || length > MAX_IMAGE_BYTES || length > budget.get()) return null;
        byte[] bytes = new byte[(int) length];
        try (FileInputStream in = new FileInputStream(file)) {
            int read = 0;
            while (read < length) {
                int chunk = in.read(bytes, read, (int) (length - read));
                if (chunk < 0) break;
                read += chunk;
            }
            if (read < length) return null;
        } catch (Exception e) {
            return null;
        }
        budget.addAndGet(-length);
        return "data:" + mimeFor(name) + ";base64,"
                + Base64.encodeToString(bytes, Base64.NO_WRAP);
    }

    /** True for image file extensions the loaders write into the session dir. */
    private static boolean isImageName(String name) {
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        return lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg")
                || lower.endsWith(".gif") || lower.endsWith(".webp") || lower.endsWith(".bmp")
                || lower.endsWith(".svg");
    }

    /** MIME type for a session-dir image name. */
    private static String mimeFor(String name) {
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".gif")) return "image/gif";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".bmp")) return "image/bmp";
        return "image/svg+xml";
    }

    /** Result holder for the blocked caller. */
    private static final class Outcome {
        final Bitmap bitmap;
        final Throwable error;

        Outcome(Bitmap bitmap, Throwable error) {
            this.bitmap = bitmap;
            this.error = error;
        }
    }

    /** One render pass. Created on the caller thread; runs on the main thread. */
    private static final class RenderJob implements Runnable {

        private final Context app;
        private final String html;
        private final int layoutWidth;
        private final int floorHeight;
        private final int targetWidth;
        private final CountDownLatch latch = new CountDownLatch(1);
        private final AtomicReference<Outcome> outcome = new AtomicReference<>();
        private final AtomicBoolean finished = new AtomicBoolean(false);
        private final AtomicBoolean captureQueued = new AtomicBoolean(false);
        private WebView view;
        private Runnable captureTask;
        private Runnable timeoutTask;

        RenderJob(Context app, String html, int layoutWidth, int floorHeight, int targetWidth) {
            this.app = app;
            this.html = html;
            this.layoutWidth = layoutWidth;
            this.floorHeight = floorHeight;
            this.targetWidth = targetWidth;
        }

        /** Main thread: create the WebView and start the load. */
        @Override public void run() {
            // A caller-side cancel (interrupt or latch timeout) may have
            // finished this job before the queued run started; do nothing.
            if (finished.get()) return;
            timeoutTask = this::timeout;
            AppExecutors.mainHandler().postDelayed(timeoutTask, TIMEOUT_MS);
            try {
                WebView created = new WebView(app);
                view = created;
                configure(created);
                created.setWebViewClient(new WebViewClient() {
                    @Override public boolean shouldOverrideUrlLoading(WebView v, String url) {
                        return true;
                    }

                    @Override public boolean shouldOverrideUrlLoading(WebView v,
                            WebResourceRequest request) {
                        return true;
                    }

                    @Override public void onPageFinished(WebView v, String url) {
                        if (captureQueued.compareAndSet(false, true)) {
                            captureTask = () -> capture(created);
                            AppExecutors.mainHandler().postDelayed(captureTask, CAPTURE_DELAY_MS);
                        }
                    }
                });
                created.loadDataWithBaseURL("about:blank", html, "text/html", "utf-8", null);
            } catch (Throwable t) {
                finish(null, t);
            }
        }

        /** Main thread: deadline hit. Drop the page, report null, free the view. */
        void timeout() {
            finish(null, null);
        }

        /** Main thread: measure the page, capture one bitmap, scale to target. */
        private void capture(WebView target) {
            try {
                int captureWidth = Math.max(1, Math.min(layoutWidth, MAX_DIMENSION_PX));
                target.measure(
                        View.MeasureSpec.makeMeasureSpec(captureWidth, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                int natural = Math.max(1, target.getMeasuredHeight());
                int captureHeight = Math.max(natural, floorHeight);
                if ((long) captureWidth * captureHeight > MAX_PIXEL_BUDGET) {
                    captureHeight = Math.max(1, (int) (MAX_PIXEL_BUDGET / captureWidth));
                }
                target.layout(0, 0, captureWidth, captureHeight);
                Bitmap raw = Bitmap.createBitmap(captureWidth, captureHeight,
                        Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(raw);
                canvas.drawColor(Color.WHITE);
                target.draw(canvas);
                finish(scaleToTarget(raw, captureWidth, captureHeight), null);
            } catch (Throwable t) {
                finish(null, t);
            }
        }

        /** Uniform bitmap scale after capture. Deterministic; no viewport zoom. */
        private Bitmap scaleToTarget(Bitmap raw, int capturedWidth, int capturedHeight) {
            int outWidth = Math.max(1, Math.min(targetWidth, MAX_DIMENSION_PX));
            int outHeight = Math.max(1,
                    Math.round(capturedHeight * (outWidth / (float) capturedWidth)));
            if (outHeight > MAX_DIMENSION_PX) {
                float f = MAX_DIMENSION_PX / (float) outHeight;
                outHeight = MAX_DIMENSION_PX;
                outWidth = Math.max(1, Math.round(outWidth * f));
            }
            if ((long) outWidth * outHeight > MAX_PIXEL_BUDGET) {
                double f = Math.sqrt(MAX_PIXEL_BUDGET / ((double) outWidth * outHeight));
                outWidth = Math.max(1, (int) Math.round(outWidth * f));
                outHeight = Math.max(1, (int) Math.round(outHeight * f));
            }
            if (outWidth == capturedWidth && outHeight == capturedHeight) return raw;
            Bitmap scaled = Bitmap.createScaledBitmap(raw, outWidth, outHeight, true);
            raw.recycle();
            return scaled;
        }

        /** Main thread only. Records the result once and frees the WebView. */
        private void finish(Bitmap bitmap, Throwable error) {
            if (!finished.compareAndSet(false, true)) return;
            Handler main = AppExecutors.mainHandler();
            if (captureTask != null) main.removeCallbacks(captureTask);
            if (timeoutTask != null) main.removeCallbacks(timeoutTask);
            WebView created = view;
            view = null;
            if (created != null) {
                try {
                    created.stopLoading();
                    created.destroy();
                } catch (Throwable ignored) {
                }
            }
            outcome.set(new Outcome(bitmap, error));
            latch.countDown();
        }

        /** Mirrors the reader's hardened WebView config. No file access: all
         * unit images arrive inline as data: URIs, so the minimal file grant
         * is unnecessary. */
        private static void configure(WebView view) {
            WebSettings config = view.getSettings();
            config.setJavaScriptEnabled(false);
            // Snapshots must stay document-natural: disable algorithmic
            // darkening so a dark system theme never darkens the render.
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                config.setAlgorithmicDarkeningAllowed(false);
            }
            config.setAllowContentAccess(false);
            config.setAllowFileAccess(false);
            config.setAllowFileAccessFromFileURLs(false);
            config.setAllowUniversalAccessFromFileURLs(false);
            config.setBlockNetworkLoads(true);
            config.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
            config.setDomStorageEnabled(false);
            config.setDatabaseEnabled(false);
            config.setMediaPlaybackRequiresUserGesture(true);
            config.setSaveFormData(false);
            config.setGeolocationEnabled(false);
            config.setBuiltInZoomControls(false);
            config.setDisplayZoomControls(false);
            config.setSupportZoom(false);
            config.setCacheMode(WebSettings.LOAD_NO_CACHE);
            // Pure snapshot: no user text zoom, no reflow after capture.
            config.setTextZoom(100);
            view.setVerticalScrollBarEnabled(false);
            view.setHorizontalScrollBarEnabled(false);
            view.setBackgroundColor(Color.WHITE);
        }
    }
}
