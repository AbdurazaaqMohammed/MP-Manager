package io.github.abdurazaaqmohammed.domain.network.http;

import java.util.Locale;

/**
 * Content-type mapping extracted verbatim from
 * feature/httpserv/FileHttpServer.java:725-761 (constants from :78-79).
 */
public final class HttpContentTypes {
    private static final String CONTENT_TYPE_HTML = "text/html; charset=utf-8";
    private static final String CONTENT_TYPE_TEXT = "text/plain; charset=utf-8";

    private HttpContentTypes() {}

    /** Parsed from feature/httpserv/FileHttpServer.java:725-761. */
    public static String contentType(String name) {
        int dot = name.lastIndexOf('.');
        String extension = dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
        return switch (extension) {
            case "html", "htm" -> CONTENT_TYPE_HTML;
            case "css" -> "text/css; charset=utf-8";
            case "js", "mjs" -> "text/javascript; charset=utf-8";
            case "json" -> "application/json; charset=utf-8";
            case "xml" -> "application/xml; charset=utf-8";
            case "svg" -> "image/svg+xml";
            case "txt", "log", "md", "csv", "ini", "conf", "properties", "java", "kt",
                    "smali", "sh", "bat" -> CONTENT_TYPE_TEXT;
            case "png" -> "image/png";
            case "jpg", "jpeg" -> "image/jpeg";
            case "gif" -> "image/gif";
            case "webp" -> "image/webp";
            case "bmp" -> "image/bmp";
            case "ico" -> "image/x-icon";
            case "mp3" -> "audio/mpeg";
            case "wav" -> "audio/wav";
            case "ogg" -> "audio/ogg";
            case "m4a" -> "audio/mp4";
            case "flac" -> "audio/flac";
            case "mp4" -> "video/mp4";
            case "webm" -> "video/webm";
            case "mkv" -> "video/x-matroska";
            case "pdf" -> "application/pdf";
            case "zip" -> "application/zip";
            case "apk" -> "application/vnd.android.package-archive";
            case "jar" -> "application/java-archive";
            case "gz" -> "application/gzip";
            case "tar" -> "application/x-tar";
            case "7z" -> "application/x-7z-compressed";
            case "rar" -> "application/vnd.rar";
            default -> "application/octet-stream";
        };
    }
}