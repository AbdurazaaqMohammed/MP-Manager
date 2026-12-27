package io.github.abdurazaaqmohammed.domain.viewer.image;

import android.graphics.Bitmap;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;

/**
 * Domain port for image loading, sampled decoding, EXIF metadata and Android
 * drawable XML preview. Adapters delegate to the existing viewer
 * renderers and image helpers; callers never see framework Drawables.
 */
public interface ImageViewerPort {

    // ------------------------------------------------------------- format checks

    /** Returns true when {@code pathOrName} ends with .svg or .svgz. */
    boolean isSvgName(String pathOrName);

    /** Path-only check for drawable/mipmap/color XML resource paths. */
    boolean isDrawableXmlPath(String path);

    /** Path plus root-tag check for a drawable XML entry (archive may be null). */
    boolean isDrawableXmlEntry(File archive, String entryPath);

    /** Content root-tag check for a drawable XML file inside an archive or on disk. */
    boolean isDrawableXmlFile(File archive, String entryPath);

    /** JPEG extension or SOI magic-byte check, matching the viewer edit menu. */
    boolean isJpegFile(File file);

    /** PNG filename-extension check, matching the viewer edit menu. */
    boolean isPngFile(File file);

    /** Returns true when the byte array carries a compiled nine-patch chunk. */
    boolean isNinePatchPng(byte[] data);

    /** Reads the PNG and checks for a compiled nine-patch chunk. */
    boolean isNinePatchPng(File file) throws IOException;

    // ------------------------------------------------------- size and metadata

    /** Logical SVG width and height as {width, height}, or null when unparseable. */
    int[] measureSvg(String filePath);

    /**
     * Display dimensions {width, height} with EXIF orientation applied for
     * raster images, or SVG logical size for SVG/SVGZ. Returns null on failure.
     */
    int[] readImageDimensions(String path);

    /**
     * Basic format, raw/oriented size, MIME and EXIF snapshot for a local file.
     * Never throws; unreadable bounds yield zero width/height. Returns null only
     * when {@code file} is null.
     */
    ImageSourceInfo readImageInfo(File file);

    // ------------------------------------------------------------ raster decode

    /** Full-size decode of a local or SAF-backed image file; null on failure. */
    Bitmap decodeFile(File file);

    /** Decodes a raster stream at its intrinsic sample size; null on failure. */
    Bitmap decodeStream(InputStream input);

    /**
     * Bounded decode from bytes using the shared sampled-bitmap helper.
     * A {@code maxSizePx} of zero or less performs an unsampled decode.
     */
    Bitmap decodeBytes(byte[] data, int maxSizePx);

    /**
     * Viewer page decode: SVG/SVGZ rendered bounded, raster images sampled in
     * RGB_565 with out-of-memory retry and EXIF orientation applied.
     */
    Bitmap decodeSampled(String path, int maxSize);

    /** File overload of {@link #decodeSampled(String, int)}. */
    Bitmap decodeSampled(File file, int maxSize);

    /** Decodes a non-XML image entry from an APK/ZIP archive with sampling. */
    Bitmap decodeArchiveImage(File archive, String entryPath, int maxPx);

    /**
     * Async wrapper around {@link #decodeSampled(String, int)} running on the
     * shared IO executor. {@code listener.onResult} is posted to the main thread.
     */
    void decodeSampledAsync(String path, int maxSize, ImageLoadListener listener);

    // -------------------------------------------------------------- SVG render

    /** Renders an SVG/SVGZ stream via AndroidSVG through the existing renderer. */
    Bitmap decodeSvgStream(InputStream input, int minLongEdge, int maxLongEdge,
                           boolean checkerboard);

    /** Opens {@code svgFile} through the shared stream helper and renders it. */
    Bitmap decodeSvg(File svgFile, int minLongEdge, int maxLongEdge,
                     boolean checkerboard);

    /** Full-resolution bounded viewer bitmap for an SVG/SVGZ path. */
    Bitmap decodeSvgViewer(String filePath, int maxSizePx);

    /** Bounded SVG/SVGZ thumbnail for a local or SAF path. */
    Bitmap decodeSvgThumbnail(String path, int maxSizePx);

    /** Bounded SVG/SVGZ bitmap from encoded bytes. */
    Bitmap decodeSvgBytes(byte[] data, int maxSizePx);

    /** Non-overwriting sibling target path ({@code <base><suffix>}). */
    File svgUniqueSibling(File source, String suffix);

    /** Converts an SVG/SVGZ file to Android vector XML through the shared converter. */
    SvgVectorInfo convertSvgVector(File svgFile) throws IOException;

    /** Writes converted vector XML beside {@code source} without overwriting. */
    File writeSvgVector(File source, SvgVectorInfo vector) throws IOException;

    // ------------------------------------------------------ APK drawable render

    /**
     * Renders drawable XML from {@code archive} (or a loose path when archive is
     * null). Close the returned session when the preview is done. Failures carry
     * any decoded XML fallback in {@link ImageViewerException#xml}.
     */
    DrawableRenderSession renderDrawable(File archive, String entryPath, int targetPx)
            throws ImageViewerException;

    /** Renders a loose drawable XML file. */
    DrawableRenderSession renderDrawableFile(File xmlFile, int targetPx)
            throws ImageViewerException;

    /**
     * Async render plus initial rasterization on the shared IO executor;
     * {@code listener.onResult} is posted to the main thread.
     */
    void renderDrawableAsync(File archive, String entryPath, int targetPx,
                             int[] initialState, int initialLevel,
                             DrawableLoadListener listener);

    /** Decodes binary AXML or text XML bytes into XML text. */
    String decodeXmlBytes(byte[] data) throws IOException;

    /** Reads an archive entry up to {@code maxBytes}; null when absent or larger. */
    byte[] readArchiveEntry(File archive, String entryPath, int maxBytes);

    /** Reads a local file up to {@code maxBytes}; null when absent or larger. */
    byte[] readFileBytes(File file, int maxBytes);

    /** The 24x24 repeating checkerboard tile bitmap used by drawable previews. */
    Bitmap checkerboardTileBitmap();

    /** Composites a transparent bitmap over a light/dark checkerboard. */
    Bitmap onCheckerboard(Bitmap source, int squarePx);

    /** Drops cached APK resource handles after an APK is modified. */
    void clearDrawableCache();

    /** Parses #RGB/#ARGB/#RRGGBB/#AARRGGBB and named null literals; null otherwise. */
    Integer parseColorLiteral(String raw);

    /** Parses px/dp/sp/pt/in/mm dimension literals or plain floats. */
    Float parseNumber(String raw);

    // ------------------------------------------------------------- live photos

    /** Detects embedded or sidecar motion video for an image; null for still images. */
    LivePhotoInfo detectLivePhoto(File imageFile);

    /** Extracts the embedded Live Photo video stream into {@code outFile}. */
    void extractLivePhotoVideo(File imageFile, LivePhotoInfo info, File outFile)
            throws IOException;

    // ------------------------------------------------------------ Lottie stickers

    /** Checks whether a file is a ZIP-based Lottie sticker package. */
    boolean isLottieSticker(File file);

    /** Extracts animation.json text from a Lottie sticker package; null on failure. */
    String extractStickerJson(File file);

    /** Renders a representative Lottie sticker frame to a bitmap thumbnail. */
    Bitmap decodeStickerThumbnail(File file, int targetSizePx);
}
