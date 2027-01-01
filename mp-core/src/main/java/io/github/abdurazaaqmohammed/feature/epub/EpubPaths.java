package io.github.abdurazaaqmohammed.feature.epub;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;

final class EpubPaths {
    private EpubPaths() {}

    /** Resolve as a URI against the package file, then decode the resulting path once. */
    static String resolve(String baseFile, String href) throws IOException {
        try {
            URI reference = new URI(href);
            if (reference.isAbsolute() || reference.getRawAuthority() != null
                    || (reference.getRawPath() != null && reference.getRawPath().startsWith("/"))) {
                throw new IOException("EPUB chapter is not an archive-relative URI");
            }
            URI base = new URI(null, null, "/" + baseFile, null);
            String path = base.resolve(reference).getPath();
            if (path == null || !path.startsWith("/")) throw new IOException("Invalid EPUB path");
            return normalize(path.substring(1));
        } catch (URISyntaxException e) {
            throw new IOException("Invalid EPUB URI", e);
        }
    }

    /** ZIP names are already decoded filenames; applying URL/form decoding here corrupts them. */
    static String normalize(String path) throws IOException {
        if (path.length() > 1024 || path.startsWith("/") || path.indexOf('\\') >= 0
                || path.indexOf('\0') >= 0 || path.indexOf(':') >= 0) {
            throw new IOException("Invalid EPUB archive path");
        }
        List<String> parts = new ArrayList<>();
        for (String part : path.split("/")) {
            if (part.isEmpty() || ".".equals(part)) continue;
            if ("..".equals(part)) {
                if (parts.isEmpty()) throw new IOException("EPUB path escapes the archive");
                parts.remove(parts.size() - 1);
            } else {
                parts.add(part);
                if (parts.size() > 128) throw new IOException("EPUB path is too deep");
            }
        }
        return String.join("/", parts);
    }
}
