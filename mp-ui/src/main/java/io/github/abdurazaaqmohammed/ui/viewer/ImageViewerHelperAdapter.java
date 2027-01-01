package io.github.abdurazaaqmohammed.ui.viewer;

import java.io.File;
import java.io.IOException;

/**
 * Same-package bridge to package-private helpers in {@code ui.viewer}.
 * Delegates only; parsing and value conversion algorithms stay in their
 * original helper classes.
 */
public final class ImageViewerHelperAdapter {

    public ImageViewerHelperAdapter() {
    }

    public String decodeXml(byte[] data) throws IOException {
        try {
            return ApkDrawableRenderer.decodeXml(data);
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException(e.getMessage(), e);
        }
    }

    public byte[] readArchiveEntry(File archive, String entryPath, int maxBytes) {
        return ApkDrawableRenderOps.readEntryBytes(archive, entryPath, maxBytes);
    }

    public byte[] readFileBytes(File file, int maxBytes) {
        return ApkDrawableRenderOps.readFileBytes(file, maxBytes);
    }

    public Integer parseColorLiteral(String raw) {
        return DrawableResolver.parseColorLiteral(raw);
    }

    public Float parseNumber(String raw) {
        return DrawableResolver.parseNumber(raw);
    }
}
