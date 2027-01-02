package io.github.abdurazaaqmohammed.domain.apk.endpoints;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Normalizes URL/path string literals and rejects schema namespaces, resource
 * paths, static asset URLs and format placeholders that are not endpoints.
 */
public final class EndpointClassifier {

    public record Result(String endpoint, EndpointCategory category) {}

    private static final int MAX_LITERAL_LENGTH = 2048;
    private static final Pattern FORMAT_PLACEHOLDER =
            Pattern.compile("%(?:\\d+\\$)?[-+ #0,(]*\\d*(?:\\.\\d+)?[sdif]");

    private static final Set<String> SPEC_HOSTS = Set.of(
            "schemas.android.com", "w3.org", "xml.org", "ns.adobe.com",
            "xmlpull.org", "schemas.xmlsoap.org", "schemas.microsoft.com",
            "json-schema.org", "json.schemastore.org", "java.sun.com");

    private static final Set<String> STATIC_EXTENSIONS = Set.of(
            "png", "jpg", "jpeg", "gif", "webp", "bmp", "ico", "svg",
            "ttf", "otf", "woff", "woff2", "eot",
            "css", "js", "mjs", "map",
            "mp3", "mp4", "m4a", "wav", "ogg", "webm", "avif",
            "zip", "apk", "jar", "so", "dex", "class");

    private static final Set<String> RESOURCE_FIRST_SEGMENTS = Set.of(
            "res", "assets", "asset", "meta-inf", "lib", "system", "proc",
            "dev", "sdcard", "storage", "data", "cache", "tmp",
            "android_asset", "android_res", "fonts", "images", "img",
            "drawable", "raw", "layout", "anim", "animator", "color",
            "menu", "mipmap", "xml", "values");

    private static final Set<String> API_EXTENSIONS = Set.of(
            "php", "json", "do", "action", "cgi", "aspx", "jsp", "ashx", "asmx");

    private static final Set<String> API_SINGLE_SEGMENTS = Set.of(
            "login", "logout", "register", "signup", "signin", "auth",
            "oauth", "token", "refresh", "user", "users", "profile", "api",
            "graphql", "health", "status", "config", "me", "session",
            "verify", "reset", "password", "upload", "download");

    private EndpointClassifier() {
    }

    public static Result classify(String raw) {
        if (raw == null) return null;
        String text = raw.trim();
        if (text.isEmpty() || text.length() > MAX_LITERAL_LENGTH) return null;
        if (hasUnsafeCharacters(text)) return null;

        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            return classifyUrl(text);
        }
        if (text.startsWith("/") && !text.startsWith("//")) {
            return classifyRelativePath(stripQueryAndFragment(text), true);
        }
        if (isVersionedRelativePath(text)) {
            return classifyRelativePath("/" + stripQueryAndFragment(text), false);
        }
        return null;
    }

    private static Result classifyUrl(String text) {
        URI uri;
        try {
            uri = new URI(text);
        } catch (URISyntaxException e) {
            return null;
        }
        String scheme = uri.getScheme();
        String host = uri.getHost();
        if (scheme == null || host == null || host.isEmpty()) return null;
        String schemeLower = scheme.toLowerCase(Locale.ROOT);
        if (!"http".equals(schemeLower) && !"https".equals(schemeLower)) return null;
        if (uri.getRawUserInfo() != null) return null;

        String hostLower = host.toLowerCase(Locale.ROOT);
        while (hostLower.endsWith(".")) hostLower = hostLower.substring(0, hostLower.length() - 1);
        if (hostLower.isEmpty() || isSpecHost(hostLower)) return null;

        String path = uri.getRawPath();
        if (path == null) path = "";
        if (path.contains("//") || hasDotSegment(path) || isStaticAssetPath(path)) return null;
        path = stripTrailingSlash(path);

        int port = uri.getPort();
        boolean defaultPort = (port == 80 && "http".equals(schemeLower))
                || (port == 443 && "https".equals(schemeLower));
        StringBuilder out = new StringBuilder();
        out.append(schemeLower).append("://").append(hostLower);
        if (port >= 0 && !defaultPort) out.append(':').append(port);
        out.append(path);
        return new Result(out.toString(), EndpointCategory.URL);
    }

    private static Result classifyRelativePath(String path, boolean keepLeadingSlash) {
        if (path.isEmpty() || path.equals("/")) return null;
        if (!path.startsWith("/") || path.startsWith("//") || path.contains("//")) return null;
        if (path.indexOf(':') >= 0 || hasDotSegment(path) || isStaticAssetPath(path)) return null;
        String normalized = stripTrailingSlash(path);
        if (normalized.length() < 2) return null;
        String[] segments = normalized.substring(1).split("/");
        if (segments.length == 0) return null;
        for (String segment : segments) {
            if (segment.isEmpty()) return null;
        }
        String first = segments[0].toLowerCase(Locale.ROOT);
        if (RESOURCE_FIRST_SEGMENTS.contains(first)) return null;

        if (segments.length == 1) {
            String only = segments[0];
            String ext = extensionOf(only);
            boolean apiExtension = !ext.isEmpty() && API_EXTENSIONS.contains(ext);
            boolean apiName = API_SINGLE_SEGMENTS.contains(only.toLowerCase(Locale.ROOT));
            if (!apiExtension && !apiName) return null;
        }
        return new Result(keepLeadingSlash ? normalized : normalized.substring(1),
                EndpointCategory.ENDPOINT);
    }

    private static boolean isVersionedRelativePath(String text) {
        if (text.length() < 4) return false;
        char prefix = text.charAt(0);
        if (prefix != 'v' && prefix != 'V') return false;
        int index = 1;
        while (index < text.length()) {
            char c = text.charAt(index);
            if (c < '0' || c > '9') break;
            index++;
        }
        return index > 1 && index < text.length() && text.charAt(index) == '/';
    }

    private static String stripQueryAndFragment(String value) {
        int cut = value.length();
        int query = value.indexOf('?');
        int fragment = value.indexOf('#');
        if (query >= 0 && query < cut) cut = query;
        if (fragment >= 0 && fragment < cut) cut = fragment;
        return value.substring(0, cut);
    }

    private static boolean hasUnsafeCharacters(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c <= 0x20 || c == 0x7f) return true;
            if (c == '"' || c == '\'' || c == '\\' || c == '<' || c == '>' || c == '`') {
                return true;
            }
        }
        return FORMAT_PLACEHOLDER.matcher(text).find();
    }

    private static boolean isSpecHost(String host) {
        for (String blocked : SPEC_HOSTS) {
            if (host.equals(blocked) || host.endsWith("." + blocked)) return true;
        }
        return false;
    }

    private static boolean hasDotSegment(String path) {
        if (path == null || path.isEmpty()) return false;
        for (String segment : path.split("/")) {
            if (".".equals(segment) || "..".equals(segment)) return true;
        }
        return false;
    }

    private static boolean isStaticAssetPath(String path) {
        if (path == null || path.isEmpty()) return false;
        int slash = path.lastIndexOf('/');
        String name = slash >= 0 ? path.substring(slash + 1) : path;
        String ext = extensionOf(name);
        return !ext.isEmpty() && STATIC_EXTENSIONS.contains(ext);
    }

    private static String extensionOf(String name) {
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) return "";
        return name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static String stripTrailingSlash(String path) {
        int end = path.length();
        while (end > 0 && path.charAt(end - 1) == '/') end--;
        return path.substring(0, end);
    }
}
