package io.github.abdurazaaqmohammed.feature.webpreview.detector;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.feature.webpreview.model.DetectionStatus;
import io.github.abdurazaaqmohammed.feature.webpreview.model.HtmlEntryPoint;
import io.github.abdurazaaqmohammed.feature.webpreview.model.ProjectStructureReport;

/**
 * Discovers, ranks, and validates HTML entry points and referenced local dependencies.
 */
public final class HtmlEntryPointResolver {

    private static final int MAX_PARSE_BYTES = 512 * 1024;

    private static final Pattern HTML_ATTR_PATTERN = Pattern.compile(
            "(?is)\\b(?:href|src|poster|data-src)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'=<>`]+))");
    private static final Pattern CSS_URL_PATTERN = Pattern.compile(
            "(?is)url\\(\\s*(?:\"([^\"]*)\"|'([^']*)'|([^)\"']+))\\s*\\)|@import\\s+(?:\"([^\"]*)\"|'([^']*)')");

    private static final Set<String> IMAGE_EXTS = Set.of("png", "jpg", "jpeg", "gif", "webp", "svg", "ico", "bmp", "avif");
    private static final Set<String> FONT_EXTS = Set.of("woff", "woff2", "ttf", "otf", "eot");

    private HtmlEntryPointResolver() {}

    public static boolean isHtmlFileName(String name) {
        if (name == null) return false;
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".html") || lower.endsWith(".htm");
    }

    public static boolean isWebSupportingAssetName(String name) {
        if (name == null) return false;
        String ext = extensionOf(name);
        return "css".equals(ext) || "js".equals(ext) || "mjs".equals(ext)
                || IMAGE_EXTS.contains(ext) || FONT_EXTS.contains(ext)
                || "json".equals(ext) || "wasm".equals(ext) || "map".equals(ext);
    }

    public static String extensionOf(String path) {
        if (path == null) return "";
        int slash = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        int dot = path.lastIndexOf('.');
        if (dot <= slash || dot == path.length() - 1) return "";
        return path.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    public static String normalizeRelativePath(String raw) {
        if (raw == null) return "";
        String p = raw.replace('\\', '/').trim();
        while (p.startsWith("./")) p = p.substring(2);
        while (p.startsWith("/")) p = p.substring(1);
        while (p.endsWith("/")) p = p.substring(0, p.length() - 1);
        return p;
    }

    public static List<HtmlEntryPoint> findAndRankEntries(List<String> relativeFiles) {
        List<HtmlEntryPoint> entries = new ArrayList<>();
        if (relativeFiles == null) return entries;
        for (String rel : relativeFiles) {
            if (!isHtmlFileName(rel)) continue;
            String norm = normalizeRelativePath(rel);
            if (norm.isEmpty()) continue;
            int depth = countSlashes(norm);
            String fileName = fileNameOf(norm);
            String lowerName = fileName.toLowerCase(Locale.ROOT);
            boolean isIndex = "index.html".equals(lowerName) || "index.htm".equals(lowerName);
            int score;
            if (depth == 0 && "index.html".equals(lowerName)) score = 1000;
            else if (depth == 0 && "index.htm".equals(lowerName)) score = 950;
            else if (depth == 0) score = 800;
            else if (isIndex) score = Math.max(100, 650 - depth * 100);
            else score = Math.max(10, 400 - depth * 80);
            entries.add(new HtmlEntryPoint(norm, norm, score, isIndex));
        }
        entries.sort(Comparator
                .<HtmlEntryPoint>comparingInt(e -> e.priorityScore).reversed()
                .thenComparing(e -> e.relativePath, String.CASE_INSENSITIVE_ORDER));
        return entries;
    }

    public static void populateAssetCounts(ProjectStructureReport report, List<String> relativeFiles) {
        if (report == null || relativeFiles == null) return;
        report.htmlCount = 0;
        report.cssCount = 0;
        report.jsCount = 0;
        report.imageCount = 0;
        report.fontCount = 0;
        report.otherAssetCount = 0;
        for (String rel : relativeFiles) {
            String ext = extensionOf(rel);
            if ("html".equals(ext) || "htm".equals(ext)) report.htmlCount++;
            else if ("css".equals(ext)) report.cssCount++;
            else if ("js".equals(ext) || "mjs".equals(ext)) report.jsCount++;
            else if (IMAGE_EXTS.contains(ext)) report.imageCount++;
            else if (FONT_EXTS.contains(ext)) report.fontCount++;
            else report.otherAssetCount++;
        }
    }

    /**
     * Extracts local references the page loads or embeds, such as stylesheets,
     * scripts, images, media and fonts. Anchor navigation targets ({@code <a>}
     * and {@code <area>} href values) are deliberately excluded: they are
     * routes to other pages, not files the current page needs in order to
     * render, and counting them reports saved web pages as broken projects.
     */
    public static List<String> extractLocalHtmlReferences(String htmlContent) {
        if (htmlContent == null || htmlContent.isEmpty()) return Collections.emptyList();
        Set<String> refs = new LinkedHashSet<>();
        Matcher m = HTML_ATTR_PATTERN.matcher(htmlContent);
        while (m.find()) {
            if (isAnchorNavigation(htmlContent, m)) continue;
            String val = m.group(1);
            if (val == null) val = m.group(2);
            if (val == null) val = m.group(3);
            String cleaned = cleanReference(val);
            if (cleaned != null) refs.add(cleaned);
        }
        return new ArrayList<>(refs);
    }

    private static boolean isAnchorNavigation(String html, Matcher attribute) {
        String matched = attribute.group(0).toLowerCase(Locale.ROOT);
        if (!matched.startsWith("href")) return false;
        int tagStart = html.lastIndexOf('<', attribute.start());
        if (tagStart < 0) return false;
        int i = tagStart + 1;
        int length = html.length();
        while (i < length && Character.isWhitespace(html.charAt(i))) i++;
        if (i < length && (html.charAt(i) == '/' || html.charAt(i) == '!')) i++;
        int nameStart = i;
        while (i < length) {
            char c = html.charAt(i);
            if (Character.isLetterOrDigit(c) || c == '-' || c == ':') i++;
            else break;
        }
        if (nameStart == i) return false;
        String tag = html.substring(nameStart, i).toLowerCase(Locale.ROOT);
        return "a".equals(tag) || "area".equals(tag);
    }

    public static List<String> extractLocalCssReferences(String cssContent) {
        if (cssContent == null || cssContent.isEmpty()) return Collections.emptyList();
        Set<String> refs = new LinkedHashSet<>();
        Matcher m = CSS_URL_PATTERN.matcher(cssContent);
        while (m.find()) {
            String val = null;
            for (int i = 1; i <= 5; i++) {
                if (m.group(i) != null) {
                    val = m.group(i);
                    break;
                }
            }
            String cleaned = cleanReference(val);
            if (cleaned != null) refs.add(cleaned);
        }
        return new ArrayList<>(refs);
    }

    public static String cleanReference(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        if (s.isEmpty()) return null;
        String lower = s.toLowerCase(Locale.ROOT);
        if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("//")
                || lower.startsWith("data:") || lower.startsWith("blob:")
                || lower.startsWith("mailto:") || lower.startsWith("tel:")
                || lower.startsWith("javascript:") || lower.startsWith("about:")
                || s.startsWith("#") || s.contains("{{") || s.contains("${")) {
            return null;
        }
        int hash = s.indexOf('#');
        if (hash >= 0) s = s.substring(0, hash);
        int query = s.indexOf('?');
        if (query >= 0) s = s.substring(0, query);
        s = s.trim();
        return s.isEmpty() ? null : s;
    }

    /**
     * Resolves a reference like "../css/app.css" relative to "pages/about.html" into "css/app.css".
     * Returns null if it escapes above project root.
     */
    public static String resolveRelativeReference(String baseFileRelPath, String refPath) {
        if (refPath == null || refPath.isEmpty()) return null;
        String cleanRef = refPath.replace('\\', '/').trim();
        if (cleanRef.startsWith("/")) {
            // Root-relative web path: map against project root
            while (cleanRef.startsWith("/")) cleanRef = cleanRef.substring(1);
            return canonicalizeRelativeSegments(cleanRef);
        }
        String baseNorm = normalizeRelativePath(baseFileRelPath);
        int slash = baseNorm.lastIndexOf('/');
        String parentDir = slash > 0 ? baseNorm.substring(0, slash) : "";
        String combined = parentDir.isEmpty() ? cleanRef : parentDir + "/" + cleanRef;
        return canonicalizeRelativeSegments(combined);
    }

    private static String canonicalizeRelativeSegments(String path) {
        String[] parts = path.split("/");
        List<String> stack = new ArrayList<>();
        for (String seg : parts) {
            if (seg.isEmpty() || ".".equals(seg)) continue;
            if ("..".equals(seg)) {
                if (stack.isEmpty()) return null;
                stack.remove(stack.size() - 1);
            } else {
                stack.add(seg);
            }
        }
        return String.join("/", stack);
    }

    public static List<String> findMissingDependencies(
            String entryRelPath,
            String entryHtmlContent,
            Set<String> availableRelativeFiles,
            File optionalDiskRoot) {
        if (entryHtmlContent == null || entryHtmlContent.isEmpty()) return Collections.emptyList();
        Set<String> lowerSet = new HashSet<>();
        if (availableRelativeFiles != null) {
            for (String f : availableRelativeFiles) lowerSet.add(f.toLowerCase(Locale.ROOT));
        }
        List<String> missing = new ArrayList<>();
        Set<String> checked = new HashSet<>();
        for (String ref : extractLocalHtmlReferences(entryHtmlContent)) {
            String resolved = resolveRelativeReference(entryRelPath, ref);
            if (resolved == null) {
                if (isNavigationRouteOrSnapshotAsset(ref)) continue;
                missing.add(ref);
                continue;
            }
            if (resolved.isEmpty() || !checked.add(resolved)) continue;
            // Routes and saved-page asset folders are not project files. Reporting
            // them turns complete archives of saved web pages into "incomplete
            // projects" even though nothing the page loads is damaged.
            if (isNavigationRouteOrSnapshotAsset(resolved)) continue;
            boolean exists = (availableRelativeFiles != null && availableRelativeFiles.contains(resolved))
                    || lowerSet.contains(resolved.toLowerCase(Locale.ROOT));
            if (!exists && optionalDiskRoot != null) {
                File candidate = new File(optionalDiskRoot, resolved);
                exists = candidate.exists();
            }
            if (!exists) {
                missing.add(resolved);
            }
        }
        return missing;
    }

    /**
     * True for links that address routes rather than files (no file extension,
     * e.g. {@code groups/1798157957799769/user/100009108654928}) and for
     * references inside browser "save page" asset folders ({@code *_files/}),
     * which only exist when the page was saved with its assets.
     */
    private static boolean isNavigationRouteOrSnapshotAsset(String path) {
        if (path == null || path.isEmpty()) return true;
        if (extensionOf(path).isEmpty()) return true;
        for (String segment : path.split("/")) {
            if (segment.toLowerCase(Locale.ROOT).endsWith("_files")) return true;
        }
        return false;
    }

    public static DetectionStatus computeStatus(List<HtmlEntryPoint> entries, List<String> missingDeps) {
        if (entries == null || entries.isEmpty()) return DetectionStatus.UNSUPPORTED;
        if (missingDeps != null && !missingDeps.isEmpty()) return DetectionStatus.PARTIALLY_SUPPORTED;
        return DetectionStatus.SUPPORTED;
    }

    public static String readTextCapped(File file) {
        if (file == null || !file.isFile()) return "";
        try (InputStream in = new FileInputStream(file)) {
            return readTextCapped(in);
        } catch (Exception e) {
            return "";
        }
    }

    public static String readTextCapped(InputStream in) {
        if (in == null) return "";
        try {
            byte[] buf = new byte[Math.min(8192, MAX_PARSE_BYTES)];
            int total = 0;
            StringBuilder sb = new StringBuilder();
            byte[] acc = new byte[MAX_PARSE_BYTES];
            int n;
            while (total < MAX_PARSE_BYTES && (n = in.read(buf, 0, Math.min(buf.length, MAX_PARSE_BYTES - total))) > 0) {
                System.arraycopy(buf, 0, acc, total, n);
                total += n;
            }
            return new String(acc, 0, total, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    private static int countSlashes(String s) {
        int c = 0;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == '/') c++;
        }
        return c;
    }

    private static String fileNameOf(String s) {
        int i = s.lastIndexOf('/');
        return i >= 0 ? s.substring(i + 1) : s;
    }
}
