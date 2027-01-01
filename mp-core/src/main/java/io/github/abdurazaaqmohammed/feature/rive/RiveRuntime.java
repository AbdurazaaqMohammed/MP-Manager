package io.github.abdurazaaqmohammed.feature.rive;

import android.content.Context;

import java.io.IOException;

import app.rive.runtime.kotlin.core.Rive;

/**
 * Single synchronized initialization path for the Rive runtime.
 *
 * <p>The viewer initializes from an IO thread while the thumbnail renderer
 * used to initialize from the UI thread behind its own unsynchronized flag,
 * so the two could race a double {@code Rive.init}. Both callers now go
 * through {@link #ensureInitialized(Context)} (volatile + double-checked
 * locking), which delegates all native-library loading to
 * {@link RiveRuntimeLibs}:</p>
 *
 * <ul>
 *   <li>{@code LOADED_BUNDLED} (dev builds): the usual {@code Rive.init}
 *       runs here, exactly as before.</li>
 *   <li>{@code LOADED_DOWNLOADED}: {@code RiveRuntimeLibs} has already
 *       preloaded {@code libc++_shared}, loaded the verified
 *       {@code librive-android.so} by absolute path and run
 *       {@code Rive.initializeCppEnvironment}; nothing more is needed.</li>
 * </ul>
 *
 * <p>Callers must not touch Rive native APIs before this returns.</p>
 */
public final class RiveRuntime {

    private static volatile boolean initialized;

    private RiveRuntime() {
    }

    /**
     * Initializes Rive using an already-downloaded (or bundled) library;
     * never downloads. Throws {@link RiveRuntimeLibs.UnavailableException}
     * when the runtime is not available.
     */
    public static void ensureInitialized(Context context) throws IOException {
        ensureInitialized(context, false, null);
    }

    /**
     * Initializes Rive, optionally downloading the pinned runtime first
     * (viewer consent flow). Download/verification work happens on the
     * calling thread, under the same single-init lock as before.
     */
    public static void ensureInitialized(Context context, boolean allowDownload,
                                         RiveRuntimeLibs.Progress progress) throws IOException {
        if (initialized || context == null) return;
        synchronized (RiveRuntime.class) {
            if (initialized || context == null) return;
            Context app = context.getApplicationContext();
            RiveRuntimeLibs.LoadResult result =
                    RiveRuntimeLibs.ensureLoaded(app, allowDownload, progress);
            if (result == RiveRuntimeLibs.LoadResult.LOADED_BUNDLED) {
                try {
                    Rive.INSTANCE.init(app, Rive.INSTANCE.getDefaultRendererType());
                } catch (UnsatisfiedLinkError | RuntimeException e) {
                    throw new RiveRuntimeLibs.UnavailableException(
                            RiveRuntimeLibs.UnavailableException.Reason.LOAD,
                            "Rive runtime could not be loaded on this device.", e);
                }
            }
            // LOADED_DOWNLOADED: C++ environment already initialised by RiveRuntimeLibs.
            initialized = true;
        }
    }
}
