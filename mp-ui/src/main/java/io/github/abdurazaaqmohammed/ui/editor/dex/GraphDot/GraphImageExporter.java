package io.github.abdurazaaqmohammed.ui.editor.dex.GraphDot;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Picture;
import android.graphics.RectF;

import com.caverock.androidsvg.SVG;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Locale;

/**
 * Turns the Graphviz SVG rendered inside the flowchart WebView into a PNG.
 *
 * <p>Viz renders its graph into the page; the fragment pulls the serialized
 * {@code <svg>} element out with JavaScript and hands it here. AndroidSVG draws
 * the document into a {@link Picture}, which is rasterized onto a bounded bitmap
 * with an opaque background so the shared image is readable in any gallery.</p>
 */
public final class GraphImageExporter {

    /** Long-edge cap. Keeps a 1,000-block graph under a few tens of MB of heap. */
    public static final int MAX_LONG_EDGE = 2400;

    private static final int WHITE = 0xFFFFFFFF;

    private GraphImageExporter() {
    }

    /**
     * Rasters a standalone SVG document.
     *
     * @throws IllegalArgumentException when the text is not an SVG document
     */
    public static Bitmap renderToBitmap(String svgText, int maxLongEdge) throws Exception {
        if (svgText == null || !svgText.contains("<svg")) {
            throw new IllegalArgumentException("missing <svg> element");
        }
        SVG svg = SVG.getFromString(svgText);
        float width = svg.getDocumentWidth();
        float height = svg.getDocumentHeight();
        RectF viewBox = svg.getDocumentViewBox();
        if ((width <= 0f || height <= 0f) && viewBox != null
                && viewBox.width() > 0f && viewBox.height() > 0f) {
            width = viewBox.width();
            height = viewBox.height();
        }
        int[] size = computeTargetSize(width, height, maxLongEdge);

        Picture picture = svg.renderToPicture(size[0], size[1]);
        Bitmap bitmap = Bitmap.createBitmap(size[0], size[1], Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(WHITE);
        canvas.drawPicture(picture);
        return bitmap;
    }

    /** Aspect-preserving target size; long edge is scaled to {@code maxLongEdge}. */
    public static int[] computeTargetSize(float width, float height, int maxLongEdge) {
        if (width <= 0f || height <= 0f) {
            width = 1024f;
            height = 1024f;
        }
        int cap = maxLongEdge > 0 ? maxLongEdge : MAX_LONG_EDGE;
        float longEdge = Math.max(width, height);
        float scale = cap / longEdge;
        int outW = Math.max(1, Math.round(width * scale));
        int outH = Math.max(1, Math.round(height * scale));
        return new int[]{outW, outH};
    }

    public static File savePng(Bitmap bitmap, File target) throws IOException {
        File parent = target.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs() && !parent.isDirectory()) {
            throw new IOException("Cannot create " + parent);
        }
        try (FileOutputStream out = new FileOutputStream(target)) {
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                throw new IOException("PNG encoder failed");
            }
        }
        return target;
    }

    /**
     * {@code evaluateJavascript} returns a JSON string literal; this reverses the
     * JSON string escaping so the SVG text can be fed to AndroidSVG.
     */
    public static String unescapeJsonString(String jsonLiteral) {
        if (jsonLiteral == null) return "";
        String value = jsonLiteral.trim();
        if (value.startsWith("\"") && value.endsWith("\"") && value.length() >= 2) {
            value = value.substring(1, value.length() - 1);
        }
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c != '\\' || i + 1 >= value.length()) {
                out.append(c);
                continue;
            }
            char next = value.charAt(++i);
            switch (next) {
                case 'n': out.append('\n'); break;
                case 'r': out.append('\r'); break;
                case 't': out.append('\t'); break;
                case 'b': out.append('\b'); break;
                case 'f': out.append('\f'); break;
                case '"': out.append('"'); break;
                case '\\': out.append('\\'); break;
                case '/': out.append('/'); break;
                case 'u':
                    if (i + 4 < value.length()) {
                        try {
                            out.append((char) Integer.parseInt(
                                    value.substring(i + 1, i + 5), 16));
                            i += 4;
                        } catch (NumberFormatException e) {
                            out.append('u');
                        }
                    } else {
                        out.append('u');
                    }
                    break;
                default:
                    out.append(next);
            }
        }
        return out.toString();
    }

    /** Filesystem-safe base name for a shared flowchart image. */
    public static String safeFileName(String className, String title) {
        String raw = (className == null ? "graph" : className)
                + "_" + (title == null ? "" : title);
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '.' || c == '_' || c == '-') {
                sb.append(c);
            } else {
                sb.append('_');
            }
        }
        String name = sb.toString();
        while (name.contains("__")) name = name.replace("__", "_");
        if (name.length() > 120) name = name.substring(0, 120);
        return name.toLowerCase(Locale.ROOT) + ".png";
    }
}
