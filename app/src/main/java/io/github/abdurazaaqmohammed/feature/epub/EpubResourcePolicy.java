package io.github.abdurazaaqmohammed.feature.epub;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;

/** Canonical containment for both navigation and every intercepted WebView resource. */
final class EpubResourcePolicy {
    private static final String AUTHORITY = "epub.invalid";
    private final File root;
    private final String rootPrefix;
    private final String urlPrefix;

    EpubResourcePolicy(File root) throws IOException {
        this.root = root.getCanonicalFile();
        rootPrefix = root.getCanonicalPath() + File.separator;
        urlPrefix = "/" + root.getName() + "/";
    }

    String urlFor(File file) throws IOException {
        String path = file.getCanonicalPath();
        if (!path.startsWith(rootPrefix) || !file.isFile()) throw new IOException("Invalid EPUB resource");
        try {
            return new URI("https", AUTHORITY,
                    urlPrefix + path.substring(rootPrefix.length()).replace(File.separatorChar, '/'),
                    null, null).toASCIIString();
        } catch (URISyntaxException e) {
            throw new IOException("Invalid EPUB resource URI", e);
        }
    }

    File resolve(String url) {
        if (url == null) return null;
        try {
            URI uri = new URI(url);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.isOpaque()
                    || !AUTHORITY.equals(uri.getRawAuthority()) || uri.getRawQuery() != null
                    || uri.getPath() == null || uri.getPath().indexOf('\\') >= 0
                    || uri.getPath().indexOf('\0') >= 0 || !uri.getPath().startsWith(urlPrefix)) return null;
            String relative = uri.getPath().substring(urlPrefix.length());
            File file = new File(root, EpubPaths.normalize(relative)).getCanonicalFile();
            if (!file.getPath().startsWith(rootPrefix) || !file.isFile()) return null;
            return file;
        } catch (IOException | URISyntaxException | IllegalArgumentException e) {
            return null;
        }
    }
}
