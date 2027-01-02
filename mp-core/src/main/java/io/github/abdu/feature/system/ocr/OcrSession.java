package io.github.abdu.feature.system.ocr;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Handler;

import java.io.File;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.abdu.plugins.api.PluginRegistry;
import io.github.abdurazaaqmohammed.plugins.api.ocr.OcrEngine;
import io.github.abdurazaaqmohammed.plugins.api.ocr.OcrResult;
import io.github.abdurazaaqmohammed.plugins.api.ocr.OcrToolPlugin;
import io.github.abdurazaaqmohammed.plugins.api.ToolPlugin;
import io.github.abdurazaaqmohammed.plugins.api.ocr.OcrEngine;
import io.github.abdurazaaqmohammed.plugins.api.ocr.OcrResult;
import io.github.abdurazaaqmohammed.plugins.api.ocr.OcrToolPlugin;
import io.github.abdurazaaqmohammed.plugins.api.ToolPlugin;
import io.github.abdurazaaqmohammed.plugins.api.ocr.OcrEngine;
import io.github.abdurazaaqmohammed.plugins.api.ocr.OcrResult;
import io.github.abdurazaaqmohammed.plugins.api.ocr.OcrToolPlugin;
import io.github.abdurazaaqmohammed.plugins.api.ToolPlugin;
import io.github.abdurazaaqmohammed.plugins.api.ocr.OcrEngine;
import io.github.abdurazaaqmohammed.plugins.api.ocr.OcrResult;
import io.github.abdurazaaqmohammed.plugins.api.ocr.OcrToolPlugin;
import io.github.abdurazaaqmohammed.plugins.api.ToolPlugin;
import io.github.abdu.plugins.packs.PackCatalog;
import io.github.abdu.plugins.packs.PackDescriptor;
import io.github.abdu.plugins.packs.PackManager;
import io.github.abdu.util.Exceptions;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.plugins.api.ToolPlugin;
import io.github.abdurazaaqmohammed.plugins.api.ocr.OcrEngine;
import io.github.abdurazaaqmohammed.plugins.api.ocr.OcrResult;
import io.github.abdurazaaqmohammed.plugins.api.ocr.OcrToolPlugin;

/**
 * Ephemeral, process-local capture/result handoff. Nothing is serialized to disk
 * or saved state. Engine initialization/inference/close share one worker.
 */
public final class OcrSession {
    public interface Listener { void changed(); }
    private static final Handler MAIN = AppExecutors.mainHandler();
    private static final Set<Listener> LISTENERS = new CopyOnWriteArraySet<>();
    // Serializes engine access: AppExecutors.io() can overlap recognize and closeEngine tasks.
    private static final Object ENGINE_LOCK = new Object();
    private static final AtomicInteger GENERATION = new AtomicInteger();
    private static Bitmap image;
    private static OcrResult result;
    private static boolean busy;
    private static String error;
    // Worker-thread-only fields.
    private static OcrEngine engine;
    private static String engineKey;
    private static final Runnable IDLE_RELEASE = OcrSession::releaseEngine;

    private OcrSession() {}
    public static Bitmap image() { return image; }
    public static OcrResult result() { return result; }
    public static boolean busy() { return busy; }
    public static String error() { return error; }
    public static void observe(Listener listener) { LISTENERS.add(listener); listener.changed(); }
    public static void removeObserver(Listener listener) { LISTENERS.remove(listener); }

    public static void setImage(Bitmap bitmap) {
        GENERATION.incrementAndGet();
        image = bitmap;
        result = null;
        error = null;
        busy = false;
        notifyListeners();
    }

    public static void cancelRecognition() {
        GENERATION.incrementAndGet();
        busy = false;
        notifyListeners();
    }

    public static void clear() {
        keepEngineWarm();
        clearImage();
        releaseEngine();
    }

    /** Drop sensitive capture data but keep the initialized engine for fast repeat captures. */
    public static void clearImage() {
        GENERATION.incrementAndGet();
        image = null;
        result = null;
        error = null;
        busy = false;
        notifyListeners();
    }

    public static void releaseEngine() { AppExecutors.io().execute(OcrSession::closeEngine); }

    public static void scheduleIdleRelease() {
        MAIN.removeCallbacks(IDLE_RELEASE);
        MAIN.postDelayed(IDLE_RELEASE, 60_000);
    }

    public static void keepEngineWarm() { MAIN.removeCallbacks(IDLE_RELEASE); }

    public static void recognize(Context context, Rect requestedRegion) {
        if (image == null || busy) return;
        keepEngineWarm();
        Context app = context.getApplicationContext();
        OcrModels.Language language = OcrModels.selected(app);
        Bitmap source = image;
        Rect region = new Rect(requestedRegion);
        if (!region.intersect(0, 0, source.getWidth(), source.getHeight()) || region.isEmpty()) return;
        int generation = GENERATION.incrementAndGet();
        busy = true;
        result = null;
        error = null;
        notifyListeners();
        AppExecutors.io().execute(() -> {
            Bitmap crop = null;
            try {
                if (GENERATION.get() != generation) return;
                File detection = OcrModels.file(app, OcrModels.DETECTOR);
                File recognition = OcrModels.file(app, language.model());
                String key = language.id() + ":" + recognition.lastModified() + ":" + detection.lastModified()
                        + ":" + PackManager.packFile(app, "ocr").lastModified();
                final OcrResult recognized;
                synchronized (ENGINE_LOCK) {
                    if (!key.equals(engineKey) || engine == null) {
                        closeEngine();
                        ToolPlugin plugin = ensurePlugin(app);
                        if (!(plugin instanceof OcrToolPlugin ocr)) throw new IllegalStateException("OCR Pack is not ready");
                        engine = ocr.createEngine(detection, recognition);
                        engineKey = key;
                    }
                    if (GENERATION.get() != generation) return;
                    crop = Bitmap.createBitmap(source, region.left, region.top, region.width(), region.height());
                    recognized = engine.recognize(crop, () -> GENERATION.get() != generation)
                            .offset(region.left, region.top);
                }
                MAIN.post(() -> {
                    if (GENERATION.get() != generation) return;
                    result = recognized;
                    busy = false;
                    notifyListeners();
                });
            } catch (CancellationException ignored) {
                // A newer capture, cancellation or activity close owns the UI now.
            } catch (Exception | LinkageError | OutOfMemoryError failure) {
                closeEngine();
                String reason = Exceptions.briefMessage(failure);
                MAIN.post(() -> {
                    if (GENERATION.get() != generation) return;
                    error = reason;
                    busy = false;
                    notifyListeners();
                });
            } finally {
                if (crop != null && crop != source) crop.recycle();
            }
        });
    }

    static ToolPlugin ensurePlugin(Context context) {
        ToolPlugin plugin = PluginRegistry.findCustom("screen_ocr");
        if (plugin != null) return plugin;
        PackDescriptor pack = PackCatalog.byId(PackCatalog.load(context), "ocr");
        if (pack != null && PackManager.isInstalled(context, pack.id)) {
            PackManager.loadPack(context, PackManager.packFile(context, pack.id), pack.entryClass, pack.id);
        }
        return PluginRegistry.findCustom("screen_ocr");
    }

    private static void closeEngine() {
        synchronized (ENGINE_LOCK) {
            try { if (engine != null) engine.close(); } catch (Exception ignored) {}
            engine = null;
            engineKey = null;
        }
    }

    private static void notifyListeners() {
        for (Listener listener : LISTENERS) listener.changed();
    }
}
