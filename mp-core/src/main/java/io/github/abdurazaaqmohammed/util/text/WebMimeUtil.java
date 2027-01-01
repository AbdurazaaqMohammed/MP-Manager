package io.github.abdurazaaqmohammed.util.text;

import io.github.abdurazaaqmohammed.domain.viewer.web.HtmlEntryPointResolver;

/**
 * MIME mapping for web preview assets. Serves WebView streams.
 * Verbatim body of both former duplicates.
 */
public final class WebMimeUtil {

    private WebMimeUtil() {
    }

    /** Map a web asset path to a MIME type. Serve unknown types as application/octet-stream. */
    public static String guessMimeType(String path) {
        String ext = HtmlEntryPointResolver.extensionOf(path);
        return switch (ext) {
            case "html", "htm" -> "text/html";
            case "css" -> "text/css";
            case "js", "mjs" -> "application/javascript";
            case "json", "map" -> "application/json";
            case "svg" -> "image/svg+xml";
            case "png" -> "image/png";
            case "jpg", "jpeg" -> "image/jpeg";
            case "gif" -> "image/gif";
            case "webp" -> "image/webp";
            case "ico" -> "image/x-icon";
            case "avif" -> "image/avif";
            case "woff" -> "font/woff";
            case "woff2" -> "font/woff2";
            case "ttf" -> "font/ttf";
            case "otf" -> "font/otf";
            case "eot" -> "application/vnd.ms-fontobject";
            case "wasm" -> "application/wasm";
            case "mp4" -> "video/mp4";
            case "webm" -> "video/webm";
            case "mp3" -> "audio/mpeg";
            case "wav" -> "audio/wav";
            case "ogg" -> "audio/ogg";
            case "xml" -> "application/xml";
            case "txt", "md" -> "text/plain";
            default -> "application/octet-stream";
        };
    }
}
