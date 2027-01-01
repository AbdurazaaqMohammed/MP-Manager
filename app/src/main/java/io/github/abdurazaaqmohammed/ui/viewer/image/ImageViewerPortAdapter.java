package io.github.abdurazaaqmohammed.ui.viewer.image;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;

import androidx.exifinterface.media.ExifInterface;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.domain.viewer.image.DrawableInfo;
import io.github.abdurazaaqmohammed.domain.viewer.image.DrawableLoadListener;
import io.github.abdurazaaqmohammed.domain.viewer.image.DrawableLoadResult;
import io.github.abdurazaaqmohammed.domain.viewer.image.DrawableRenderSession;
import io.github.abdurazaaqmohammed.domain.viewer.image.ImageLoadListener;
import io.github.abdurazaaqmohammed.domain.viewer.image.ImageLoadResult;
import io.github.abdurazaaqmohammed.domain.viewer.image.ImageSourceInfo;
import io.github.abdurazaaqmohammed.domain.viewer.image.ImageViewerException;
import io.github.abdurazaaqmohammed.domain.viewer.image.ImageViewerPort;
import io.github.abdurazaaqmohammed.domain.viewer.image.LivePhotoInfo;
import io.github.abdurazaaqmohammed.domain.viewer.image.SvgVectorInfo;
import io.github.abdurazaaqmohammed.ui.viewer.ApkDrawableRenderer;
import io.github.abdurazaaqmohammed.ui.viewer.ImageViewerHelperAdapter;
import io.github.abdurazaaqmohammed.ui.viewer.SvgRenderer;
import io.github.abdurazaaqmohammed.util.image.LivePhotoDetector;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.BitmapUtils;
import io.github.abdurazaaqmohammed.util.misc.StickerUtil;
import io.github.abdurazaaqmohammed.util.ninepatch.NinePatchPng;
import io.github.abdurazaaqmohammed.util.svg.SvgVectorConverter;

/**
 * Adapter over the existing viewer drawable/SVG renderers and platform/library
 * image helpers. Exposes only domain types and Bitmaps to callers.
 */
public final class ImageViewerPortAdapter implements ImageViewerPort {

    private final Context appContext;
    private final ImageViewerHelperAdapter helperAdapter = new ImageViewerHelperAdapter();
    private final ImageViewerRasterSupport rasterSupport;

    public ImageViewerPortAdapter(Context context) {
        Context app = context == null ? null : context.getApplicationContext();
        this.appContext = app != null ? app : context;
        this.rasterSupport = new ImageViewerRasterSupport(this.appContext);
    }

    // ------------------------------------------------------------- format checks

    @Override
    public boolean isSvgName(String pathOrName) {
        return SvgRenderer.isSvgName(pathOrName);
    }

    @Override
    public boolean isDrawableXmlPath(String path) {
        return ApkDrawableRenderer.isDrawableXmlPath(path);
    }

    @Override
    public boolean isDrawableXmlEntry(File archive, String entryPath) {
        return ApkDrawableRenderer.isDrawableXmlEntry(archive, entryPath);
    }

    @Override
    public boolean isDrawableXmlFile(File archive, String entryPath) {
        return ApkDrawableRenderer.isDrawableXmlFile(archive, entryPath);
    }

    @Override
    public boolean isJpegFile(File file) {
        if (file == null) return false;
        String lower = file.getPath().toLowerCase(Locale.US);
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return true;
        try (InputStream in = FileUtils.getInputStream(file)) {
            return in.read() == 0xFF && in.read() == 0xD8;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public boolean isPngFile(File file) {
        return file != null && file.getPath().toLowerCase(Locale.US).endsWith(".png");
    }

    @Override
    public boolean isNinePatchPng(byte[] data) {
        return data != null && NinePatchPng.isNinePatch(data);
    }

    @Override
    public boolean isNinePatchPng(File file) throws IOException {
        if (file == null) return false;
        try (InputStream in = new BufferedInputStream(new FileInputStream(file))) {
            return NinePatchPng.isNinePatch(in);
        }
    }

    // ------------------------------------------------------- size and metadata

    @Override
    public int[] measureSvg(String filePath) {
        return SvgRenderer.measureFile(filePath);
    }

    @Override
    public int[] readImageDimensions(String path) {
        if (path == null) return null;
        try {
            if (SvgRenderer.isSvgName(path)) return SvgRenderer.measureFile(path);
            return rasterSupport.readDimensions(path);
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public ImageSourceInfo readImageInfo(File file) {
        if (file == null) return null;
        String path = file.getAbsolutePath();
        if (SvgRenderer.isSvgName(path)) {
            int[] size = SvgRenderer.measureFile(path);
            int w = size != null && size.length >= 2 ? Math.max(0, size[0]) : 0;
            int h = size != null && size.length >= 2 ? Math.max(0, size[1]) : 0;
            return new ImageSourceInfo(path, "image/svg+xml", extensionOf(file.getName()),
                    w, h, w, h, ExifInterface.ORIENTATION_NORMAL, true, false,
                    Collections.emptyMap(), null);
        }
        return rasterSupport.readInfo(file);
    }

    // ------------------------------------------------------------ raster decode

    @Override
    public Bitmap decodeFile(File file) {
        return file == null ? null : rasterSupport.decodeFile(file);
    }

    @Override
    public Bitmap decodeStream(InputStream input) {
        return input == null ? null : rasterSupport.decodeStream(input);
    }

    @Override
    public Bitmap decodeBytes(byte[] data, int maxSizePx) {
        return data == null || data.length == 0 ? null
                : rasterSupport.decodeBytes(data, maxSizePx);
    }

    @Override
    public Bitmap decodeSampled(String path, int maxSize) {
        if (path == null) return null;
        if (SvgRenderer.isSvgName(path)) {
            return SvgRenderer.decodeViewerBitmap(path, maxSize);
        }
        return rasterSupport.decodeSampled(path, maxSize);
    }

    @Override
    public Bitmap decodeSampled(File file, int maxSize) {
        return file == null ? null : decodeSampled(file.getAbsolutePath(), maxSize);
    }

    @Override
    public Bitmap decodeArchiveImage(File archive, String entryPath, int maxPx) {
        return ApkDrawableRenderer.decodeImageEntry(archive, entryPath, maxPx);
    }

    @Override
    public void decodeSampledAsync(String path, int maxSize, ImageLoadListener listener) {
        if (listener == null) return;
        AppExecutors.io().execute(() -> {
            ImageLoadResult result = decodeImageResult(path, maxSize);
            AppExecutors.mainHandler().post(() -> listener.onResult(result));
        });
    }

    // -------------------------------------------------------------- SVG render

    @Override
    public Bitmap decodeSvgStream(InputStream input, int minLongEdge, int maxLongEdge,
                                  boolean checkerboard) {
        return SvgRenderer.decodeStream(input, minLongEdge, maxLongEdge, checkerboard);
    }

    @Override
    public Bitmap decodeSvg(File svgFile, int minLongEdge, int maxLongEdge,
                            boolean checkerboard) {
        if (svgFile == null) return null;
        try (InputStream in = FileUtils.getInputStream(svgFile)) {
            return SvgRenderer.decodeStream(in, minLongEdge, maxLongEdge, checkerboard);
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public Bitmap decodeSvgViewer(String filePath, int maxSizePx) {
        return SvgRenderer.decodeViewerBitmap(filePath, maxSizePx);
    }

    @Override
    public Bitmap decodeSvgThumbnail(String path, int maxSizePx) {
        return SvgRenderer.decodeThumbnail(path, maxSizePx);
    }

    @Override
    public Bitmap decodeSvgBytes(byte[] data, int maxSizePx) {
        return SvgRenderer.decodeBytes(data, maxSizePx);
    }

    @Override
    public File svgUniqueSibling(File source, String suffix) {
        return SvgVectorConverter.uniqueSibling(source, suffix);
    }

    @Override
    public SvgVectorInfo convertSvgVector(File svgFile) throws IOException {
        SvgVectorConverter.Result result = SvgVectorConverter.convertFile(svgFile);
        return new SvgVectorInfo(result.vectorXml(), result.widthDp(), result.heightDp(),
                result.pathCount(), result.warnings());
    }

    @Override
    public File writeSvgVector(File source, SvgVectorInfo vector) throws IOException {
        if (source == null || vector == null || vector.vectorXml() == null) {
            throw new IOException("Missing SVG vector document");
        }
        File target = SvgVectorConverter.uniqueSibling(source, ".vector.xml");
        Files.write(target.toPath(), vector.vectorXml().getBytes(StandardCharsets.UTF_8));
        return target;
    }

    // ------------------------------------------------------ APK drawable render

    @Override
    public DrawableRenderSession renderDrawable(File archive, String entryPath, int targetPx)
            throws ImageViewerException {
        try {
            ApkDrawableRenderer.Result result =
                    ApkDrawableRenderer.render(appContext, archive, entryPath, targetPx);
            return new SessionHolder(result);
        } catch (ApkDrawableRenderer.RenderException e) {
            throw new ImageViewerException(e.getMessage(), e.xml, e);
        } catch (Exception e) {
            throw new ImageViewerException(e.getMessage(), null, e);
        }
    }

    @Override
    public DrawableRenderSession renderDrawableFile(File xmlFile, int targetPx)
            throws ImageViewerException {
        if (xmlFile == null) {
            throw new ImageViewerException("Missing drawable XML file", null, null);
        }
        try {
            ApkDrawableRenderer.Result result =
                    ApkDrawableRenderer.renderFile(appContext, xmlFile, targetPx);
            return new SessionHolder(result);
        } catch (ApkDrawableRenderer.RenderException e) {
            throw new ImageViewerException(e.getMessage(), e.xml, e);
        } catch (Exception e) {
            throw new ImageViewerException(e.getMessage(), null, e);
        }
    }

    @Override
    public void renderDrawableAsync(File archive, String entryPath, int targetPx,
                                    int[] initialState, int initialLevel,
                                    DrawableLoadListener listener) {
        if (listener == null) return;
        AppExecutors.io().execute(() -> {
            DrawableLoadResult result = renderDrawableResult(
                    archive, entryPath, targetPx, initialState, initialLevel);
            AppExecutors.mainHandler().post(() -> listener.onResult(result));
        });
    }

    @Override
    public String decodeXmlBytes(byte[] data) throws IOException {
        return helperAdapter.decodeXml(data);
    }

    @Override
    public byte[] readArchiveEntry(File archive, String entryPath, int maxBytes) {
        return helperAdapter.readArchiveEntry(archive, entryPath, maxBytes);
    }

    @Override
    public byte[] readFileBytes(File file, int maxBytes) {
        return helperAdapter.readFileBytes(file, maxBytes);
    }

    @Override
    public Bitmap checkerboardTileBitmap() {
        BitmapDrawable tile = ApkDrawableRenderer.checkerboardTile(appContext);
        return tile == null ? null : tile.getBitmap();
    }

    @Override
    public Bitmap onCheckerboard(Bitmap source, int squarePx) {
        return ApkDrawableRenderer.onCheckerboard(source, squarePx);
    }

    @Override
    public void clearDrawableCache() {
        ApkDrawableRenderer.clearCache();
    }

    @Override
    public Integer parseColorLiteral(String raw) {
        return helperAdapter.parseColorLiteral(raw);
    }

    @Override
    public Float parseNumber(String raw) {
        return helperAdapter.parseNumber(raw);
    }

    // ------------------------------------------------------------- live photos

    @Override
    public LivePhotoInfo detectLivePhoto(File imageFile) {
        LivePhotoDetector.Info info = LivePhotoDetector.detect(imageFile);
        if (info == null) return null;
        return new LivePhotoInfo(info.videoOffset, info.sidecarFile, info.mime,
                info.videoLength, info.containerEntry);
    }

    @Override
    public void extractLivePhotoVideo(File imageFile, LivePhotoInfo info, File outFile)
            throws IOException {
        LivePhotoDetector.Info delegateInfo = info == null ? null
                : new LivePhotoDetector.Info(info.videoOffset, info.sidecarFile, info.mime,
                        info.videoLength, info.containerEntry);
        LivePhotoDetector.extractEmbeddedVideo(imageFile, delegateInfo, outFile);
    }

    // ------------------------------------------------------------ Lottie stickers

    @Override
    public boolean isLottieSticker(File file) {
        return StickerUtil.isLottieSticker(file);
    }

    @Override
    public String extractStickerJson(File file) {
        return StickerUtil.extractLottieJson(file);
    }

    @Override
    public Bitmap decodeStickerThumbnail(File file, int targetSizePx) {
        return StickerUtil.renderThumbnailBitmap(file, targetSizePx);
    }

    // ------------------------------------------------------------------ internals

    private ImageLoadResult decodeImageResult(String path, int maxSize) {
        try {
            Bitmap bitmap = decodeSampled(path, maxSize);
            return new ImageLoadResult(bitmap, null);
        } catch (Throwable t) {
            return new ImageLoadResult(null, String.valueOf(t.getMessage()));
        }
    }

    private DrawableLoadResult renderDrawableResult(File archive, String entryPath,
                                                    int targetPx, int[] initialState,
                                                    int initialLevel) {
        try {
            DrawableRenderSession session = renderDrawable(archive, entryPath, targetPx);
            int[] state = initialState == null ? null : initialState.clone();
            Bitmap bitmap = session.rasterize(state, initialLevel, targetPx);
            return new DrawableLoadResult(session, session.info(), bitmap, null, null);
        } catch (ImageViewerException e) {
            return new DrawableLoadResult(null, null, null, e.getMessage(), e.xml);
        } catch (Throwable t) {
            return new DrawableLoadResult(null, null, null, String.valueOf(t.getMessage()), null);
        }
    }

    private static String extensionOf(String name) {
        if (name == null) return "";
        int dot = name.lastIndexOf('.');
        return dot >= 0 && dot + 1 < name.length()
                ? name.substring(dot + 1).toLowerCase(Locale.ROOT)
                : "";
    }

    private static final class SessionHolder implements DrawableRenderSession {
        private volatile ApkDrawableRenderer.Result result;
        private final DrawableInfo info;

        SessionHolder(ApkDrawableRenderer.Result result) {
            this.result = result;
            this.info = new DrawableInfo(result.xml, result.rootTag, result.source,
                    result.resourceRef, result.note,
                    result.intrinsicWidth, result.intrinsicHeight);
        }

        @Override
        public DrawableInfo info() {
            return info;
        }

        @Override
        public Bitmap rasterize(int[] state, int level, int targetPx) {
            ApkDrawableRenderer.Result current = result;
            if (current == null) return null;
            return ApkDrawableRenderer.rasterize(current, state, level, targetPx);
        }

        @Override
        public void close() {
            result = null;
        }
    }
}
