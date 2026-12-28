package io.github.abdurazaaqmohammed.feature.viewer.rive;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import app.rive.runtime.kotlin.core.Artboard;
import app.rive.runtime.kotlin.core.Rive;
import io.github.abdurazaaqmohammed.domain.viewer.rive.RiveArtboardInfo;
import io.github.abdurazaaqmohammed.domain.viewer.rive.RiveLoadResult;
import io.github.abdurazaaqmohammed.domain.viewer.rive.RiveProgressListener;
import io.github.abdurazaaqmohammed.domain.viewer.rive.RiveViewerPort;
import io.github.abdurazaaqmohammed.feature.rive.RiveRuntime;
import io.github.abdurazaaqmohammed.feature.rive.RiveRuntimeFiles;
import io.github.abdurazaaqmohammed.feature.rive.RiveRuntimeLibs;
import io.github.abdurazaaqmohammed.feature.rive.RiveSupport;
import io.github.abdurazaaqmohammed.feature.rive.RiveThumbnailCache;
import io.github.abdurazaaqmohammed.util.Exceptions;

/**
 * Delegates Rive runtime provisioning, file validation and metadata parsing,
 * summary formatting, thumbnail caching and license asset reading to the
 * existing Rive feature helpers and runtime core classes.
 */
public final class RiveViewerPortImpl implements RiveViewerPort {

    private static final String LICENSE_ASSET = "rive-MIT.txt";

    private final Context context;

    public RiveViewerPortImpl(Context context) {
        Context app = context == null ? null : context.getApplicationContext();
        this.context = app != null ? app : context;
    }

    @Override
    public boolean isRuntimeLoaded() {
        return RiveRuntimeLibs.isLoaded();
    }

    @Override
    public boolean isRuntimeInstalled() {
        return RiveRuntimeLibs.isInstalled(context);
    }

    @Override
    public void ensureRuntimeDownloaded(RiveProgressListener listener) throws IOException {
        RiveRuntime.ensureInitialized(context, true,
                listener == null ? null : listener::onProgress);
    }

    @Override
    public RiveLoadResult load(File source) {
        try {
            if (source == null || !source.isFile()) {
                return RiveLoadResult.ofError(RiveLoadResult.Status.FAILED,
                        "File is not readable");
            }
            if (source.length() > RiveSupport.MAX_FILE_BYTES) {
                throw new IOException("File is larger than "
                        + RiveSupport.MAX_FILE_BYTES + " bytes");
            }
            if (!RiveSupport.isRiveFile(source)) {
                return RiveLoadResult.ofError(RiveLoadResult.Status.NOT_RIVE, "");
            }
            byte[] bytes = readAllBytes(source, RiveSupport.MAX_FILE_BYTES);
            // Sole init entry without download; delegates to ensureLoaded(false).
            RiveRuntime.ensureInitialized(context);
            List<RiveArtboardInfo> artboards = new ArrayList<>();
            app.rive.runtime.kotlin.core.File riveFile =
                    new app.rive.runtime.kotlin.core.File(bytes,
                            Rive.INSTANCE.getDefaultRendererType(), null);
            try {
                List<String> artboardNames = riveFile.getArtboardNames();
                if (artboardNames != null) {
                    for (String artboardName : artboardNames) {
                        Artboard artboard = riveFile.artboard(artboardName);
                        List<String> machines = artboard.getStateMachineNames();
                        List<String> animations = artboard.getAnimationNames();
                        artboards.add(new RiveArtboardInfo(artboardName,
                                machines, animations));
                    }
                }
            } finally {
                riveFile.release();
            }
            return RiveLoadResult.ok(bytes, artboards);
        } catch (RiveRuntimeLibs.UnavailableException e) {
            // Never surface raw native-load text; caller maps status to strings.
            return RiveLoadResult.ofError(
                    e.reason == RiveRuntimeLibs.UnavailableException.Reason.NOT_DOWNLOADED
                            ? RiveLoadResult.Status.RUNTIME_NOT_DOWNLOADED
                            : RiveLoadResult.Status.RUNTIME_DOWNLOAD_FAILED, "");
        } catch (Throwable e) {
            return RiveLoadResult.ofError(RiveLoadResult.Status.FAILED,
                    Exceptions.briefMessage(e));
        }
    }

    @Override
    public String summary(int artboards, int animations, int stateMachines) {
        return RiveSupport.summary(artboards, animations, stateMachines);
    }

    @Override
    public int thumbnailSizePx() {
        return RiveThumbnailCache.THUMB_PX;
    }

    @Override
    public void storeThumbnail(File source, byte[] pngBytes) {
        if (source == null || pngBytes == null || pngBytes.length == 0) return;
        Bitmap bitmap = BitmapFactory.decodeByteArray(pngBytes, 0, pngBytes.length);
        if (bitmap == null) return;
        RiveThumbnailCache.storeAsync(context, source, bitmap);
    }

    @Override
    public String readLicenseNotice() throws IOException {
        if (context == null) throw new IOException("Missing application context");
        try (InputStream input = context.getAssets().open(LICENSE_ASSET)) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }
            return "Rive runtime " + RiveRuntimeFiles.VERSION + " - Rive\n\n"
                    + output.toString(StandardCharsets.UTF_8.name());
        }
    }

    private static byte[] readAllBytes(File file, long cap) throws IOException {
        long length = file.length();
        if (length > cap) throw new IOException("File is larger than " + cap + " bytes");
        ByteArrayOutputStream out = new ByteArrayOutputStream((int) Math.min(length, 1 << 16));
        byte[] buffer = new byte[16 * 1024];
        try (FileInputStream in = new FileInputStream(file)) {
            int read;
            long total = 0;
            while ((read = in.read(buffer)) > 0) {
                total += read;
                if (total > cap) throw new IOException("File is larger than " + cap + " bytes");
                out.write(buffer, 0, read);
            }
        }
        return out.toByteArray();
    }
}
