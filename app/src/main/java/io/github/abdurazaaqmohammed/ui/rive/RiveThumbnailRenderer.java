package io.github.abdurazaaqmohammed.ui.rive;
import io.github.abdurazaaqmohammed.feature.rive.RiveRuntimeLibs;
import io.github.abdurazaaqmohammed.feature.rive.RiveRuntime;
import io.github.abdurazaaqmohammed.feature.rive.RiveThumbnailCache;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.os.Build;
import android.os.Handler;
import android.view.View;
import android.view.ViewGroup;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import app.rive.runtime.kotlin.RiveAnimationView;
import app.rive.runtime.kotlin.core.Alignment;
import app.rive.runtime.kotlin.core.Artboard;
import app.rive.runtime.kotlin.core.Fit;
import app.rive.runtime.kotlin.core.Loop;
import app.rive.runtime.kotlin.core.Rive;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Renders a single frame of a {@code .riv} file for the file list.
 *
 * <p>The legacy Rive view only draws into a real window, so a tiny off-screen
 * {@link RiveAnimationView} is attached to the listing activity for a fraction
 * of a second, painted far enough out of bounds that only a single pixel
 * column can ever be visible, then removed again. Work is serialized: one
 * render at a time, small queue, hard watchdog, so a slow decoder can never
 * hold up scrolling or pile views onto the window.</p>
 */
public final class RiveThumbnailRenderer {

    public interface Callback {
        /** Called on the UI thread with the rendered frame, or null on failure. */
        void onThumbnail(Bitmap bitmap);
    }

    private static final int MAX_SOURCE_BYTES = 16 * 1024 * 1024;
    private static final int MAX_QUEUE = 6;
    private static final int MIN_PX = 48;
    private static final int MAX_PX = 320;
    private static final long FIRST_CAPTURE_DELAY_MS = 240L;
    private static final long CAPTURE_RETRY_MS = 200L;
    private static final int CAPTURE_ATTEMPTS = 5;

    private static final Handler handler = AppExecutors.mainHandler();
    private static final ArrayDeque<Task> queue = new ArrayDeque<>();
    private static final Set<String> pendingKeys = new HashSet<>();
    private static Task active;

    private RiveThumbnailRenderer() {
    }

    /**
     * Queues a preview render. {@code activity} must be a resumed listing
     * activity; the callback is always invoked once on the UI thread unless a
     * render for the same file is already queued, in which case the request is
     * ignored.
     */
    public static void request(Activity activity, File source, int sizePx, Callback callback) {
        if (activity == null || source == null) return;
        int px = Math.max(MIN_PX, Math.min(MAX_PX, sizePx));
        handler.post(() -> {
            String key = RiveThumbnailCache.cacheKey(source);
            if (pendingKeys.contains(key) || pendingKeys.size() >= MAX_QUEUE) return;
            pendingKeys.add(key);
            queue.add(new Task(activity, source, key, px, callback));
            drain();
        });
    }

    private static void drain() {
        while (active == null && !queue.isEmpty()) {
            Task next = queue.poll();
            if (!isUsable(next.activity)) {
                pendingKeys.remove(next.key);
                continue;
            }
            active = next;
            readBytes(next);
        }
    }

    private static void readBytes(Task task) {
        AppExecutors.io().execute(() -> {
            byte[] bytes = null;
            try {
                if (task.source.isFile()
                        && task.source.length() > 0
                        && task.source.length() <= MAX_SOURCE_BYTES) {
                    bytes = readAllBytes(task.source);
                }
            } catch (Throwable ignored) {
            }
            final byte[] data = bytes;
            handler.post(() -> {
                if (data == null) {
                    finish(task, null);
                } else {
                    attach(task, data);
                }
            });
        });
    }

    private static void attach(Task task, byte[] bytes) {
        if (!isUsable(task.activity)) {
            finish(task, null);
            return;
        }
        ViewGroup root = task.activity.findViewById(android.R.id.content);
        if (root == null) {
            finish(task, null);
            return;
        }
        RiveAnimationView view = null;
        try {
            // Sole init entry: delegates to RiveRuntimeLibs.ensureLoaded(false)
            // (never downloads). UnavailableException is handled below.
            RiveRuntime.ensureInitialized(task.activity);
            app.rive.runtime.kotlin.core.File file = new app.rive.runtime.kotlin.core.File(
                    bytes, Rive.INSTANCE.getDefaultRendererType(), null);
            try {
                String artboardName = firstArtboard(file);
                if (artboardName == null) {
                    finish(task, null);
                    return;
                }
                Artboard artboard = file.artboard(artboardName);
                List<String> machines = artboard.getStateMachineNames();
                List<String> animations = artboard.getAnimationNames();
                String animation = animations.isEmpty() ? null : animations.get(0);
                String machine = animation == null && !machines.isEmpty() ? machines.get(0) : null;

                view = new RiveAnimationView(task.activity, null);
                task.view = view;
                root.addView(view, new ViewGroup.LayoutParams(task.sizePx, task.sizePx));
                positionOffscreen(view, root);
                view.setRiveFile(file, artboardName, animation, machine,
                        true, false, Fit.CONTAIN, Alignment.CENTER, Loop.AUTO);
            } finally {
                file.release();
            }
            handler.postDelayed(() -> attemptCapture(task, 0), FIRST_CAPTURE_DELAY_MS);
            handler.postDelayed(() -> {
                if (task == active && !task.finished) finish(task, null);
            }, 4000L);
        } catch (RiveRuntimeLibs.UnavailableException e) {
            // Runtime library not downloaded (the normal state until the
            // viewer download consent) or otherwise unavailable: thumbnails
            // never prompt or download, the branded icon stays, and no .fail
            // marker is recorded - a missing library must not poison the
            // negative cache before the viewer has had a chance to download.
            if (view != null) removeView(view);
            finish(task, null, false);
        } catch (Throwable e) {
            if (view != null) removeView(view);
            finish(task, null);
        }
    }

    private static String firstArtboard(app.rive.runtime.kotlin.core.File file) throws Exception {
        List<String> names = file.getArtboardNames();
        if (names == null || names.isEmpty()) return null;
        for (String name : names) {
            if (name != null && !name.isEmpty()) {
                List<String> animations = file.artboard(name).getAnimationNames();
                List<String> machines = file.artboard(name).getStateMachineNames();
                if ((animations != null && !animations.isEmpty())
                        || (machines != null && !machines.isEmpty())) {
                    return name;
                }
            }
        }
        return names.get(0);
    }

    /** Only a one-pixel column stays inside the window; the rest is clipped. */
    private static void positionOffscreen(View view, ViewGroup root) {
        view.setTranslationX(root.getWidth() - 1f);
        view.setTranslationY(root.getHeight() - 1f);
    }

    private static void attemptCapture(Task task, int attempt) {
        if (task.finished || task != active) return;
        Bitmap bitmap = null;
        try {
            if (task.view != null && task.view.getWidth() > 0 && task.view.getHeight() > 0) {
                bitmap = task.view.getBitmap(task.sizePx, task.sizePx);
            }
        } catch (Throwable ignored) {
        }
        if (bitmap != null && bitmap.getWidth() > 0 && bitmap.getHeight() > 0) {
            finish(task, bitmap);
            return;
        }
        if (bitmap != null) bitmap.recycle();
        if (attempt + 1 >= CAPTURE_ATTEMPTS) {
            finish(task, null);
            return;
        }
        handler.postDelayed(() -> attemptCapture(task, attempt + 1), CAPTURE_RETRY_MS);
    }

    private static void finish(Task task, Bitmap bitmap) {
        finish(task, bitmap, true);
    }

    private static void finish(Task task, Bitmap bitmap, boolean recordFailure) {
        if (task.finished) {
            if (bitmap != null) bitmap.recycle();
            return;
        }
        task.finished = true;
        if (task.view != null) {
            try {
                task.view.pause();
            } catch (Throwable ignored) {
            }
            removeView(task.view);
            task.view = null;
        }
        pendingKeys.remove(task.key);
        if (active == task) active = null;
        if (bitmap == null && recordFailure) {
            // A render that actually ran and produced no frame: negative-cache
            // it so later binds skip straight to the type icon. Transient
            // paths that never reach finish() (queue-full drops in request(),
            // unusable-activity skips in drain()) deliberately do not mark.
            Context app = task.activity == null ? null : task.activity.getApplicationContext();
            File failedSource = task.source;
            if (app != null && failedSource != null) {
                AppExecutors.io().execute(() -> RiveThumbnailCache.recordFailure(app, failedSource));
            }
        }
        Callback callback = task.callback;
        if (callback != null) {
            try {
                callback.onThumbnail(bitmap);
            } catch (Throwable ignored) {
            }
        }
        drain();
    }

    private static void removeView(View view) {
        try {
            if (view.getParent() instanceof ViewGroup) {
                ((ViewGroup) view.getParent()).removeView(view);
            }
        } catch (Throwable ignored) {
        }
    }

    private static byte[] readAllBytes(File file) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(64 * 1024);
        byte[] buffer = new byte[16 * 1024];
        try (FileInputStream in = new FileInputStream(file)) {
            int read;
            long total = 0;
            while ((read = in.read(buffer)) > 0) {
                total += read;
                if (total > MAX_SOURCE_BYTES) throw new IOException("Rive file too large");
                out.write(buffer, 0, read);
            }
        }
        return out.toByteArray();
    }

    private static boolean isUsable(Activity activity) {
        if (activity == null || activity.isFinishing()) return false;
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.JELLY_BEAN_MR1 || !activity.isDestroyed();
    }

    private static final class Task {
        final Activity activity;
        final File source;
        final String key;
        final int sizePx;
        final Callback callback;
        RiveAnimationView view;
        boolean finished;

        Task(Activity activity, File source, String key, int sizePx, Callback callback) {
            this.activity = activity;
            this.source = source;
            this.key = key;
            this.sizePx = sizePx;
            this.callback = callback;
        }
    }
}
