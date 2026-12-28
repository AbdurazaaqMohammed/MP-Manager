package io.github.abdurazaaqmohammed.domain.viewer.image;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Immutable source metadata snapshot. {@code width}/{@code height} are raw
 * bounds (or SVG logical size); {@code orientedWidth}/{@code orientedHeight}
 * include EXIF orientation. {@code orientation} uses ExifInterface orientation
 * values, and {@code exif} keys are ExifInterface TAG_* strings in tag order.
 */
public final class ImageSourceInfo {
    public final String path;
    public final String mimeType;
    public final String format;
    public final int width;
    public final int height;
    public final int orientedWidth;
    public final int orientedHeight;
    public final int orientation;
    public final boolean vector;
    public final boolean exifAvailable;
    public final Map<String, String> exif;
    public final float[] gpsLatLong;

    public ImageSourceInfo(String path, String mimeType, String format,
                           int width, int height, int orientedWidth, int orientedHeight,
                           int orientation, boolean vector, boolean exifAvailable,
                           Map<String, String> exif, float[] gpsLatLong) {
        this.path = path;
        this.mimeType = mimeType;
        this.format = format == null ? "" : format;
        this.width = width;
        this.height = height;
        this.orientedWidth = orientedWidth;
        this.orientedHeight = orientedHeight;
        this.orientation = orientation;
        this.vector = vector;
        this.exifAvailable = exifAvailable;
        this.exif = exif == null
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(exif));
        this.gpsLatLong = gpsLatLong != null && gpsLatLong.length >= 2
                ? new float[]{gpsLatLong[0], gpsLatLong[1]}
                : null;
    }
}
