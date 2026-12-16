package io.github.abdurazaaqmohammed.domain.files;

import com.apk.axml.ResourceTableParser;
import com.apk.axml.serializableItems.ResEntry;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.domain.files.XmlSearchOptions.XmlSearchType;
import io.github.abdurazaaqmohammed.util.archive.ZipCompat;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;

/**
 * Pure file-search logic extracted from MainActivity.
 * Directory listing is injected so callers can fall back to
 * elevated (root/Shizuku) listings on unreadable folders.
 */
public final class FileSearch {

    /** Max hits/content size guards, kept from the original implementation. */
    public static final int MAX_HITS = 500;
    public static final long MAX_CONTENT_BYTES = 2097152;
    public static final int MAX_LINES_PER_FILE = 20000;
    public static final int SNIPPET_LEN = 140;

    private FileSearch() {
    }

    public interface SearchCallback {
        void onFolderEntered(File folder);
        void onFileChecking(File file);
        void onFileFound(File file, int totalFound);
        boolean isCancelled();
    }

    public static Pattern compilePattern(String query, boolean matchCase, boolean regex) {
        if (query == null || query.isEmpty()) return null;
        if (regex) {
            return Pattern.compile(query, matchCase ? 0 : Pattern.CASE_INSENSITIVE);
        }
        if (query.contains("*") || query.contains("?")) {
            // Wildcard smart pattern
            StringBuilder sb = new StringBuilder();
            String[] parts = query.split("(?<=[*?])|(?=[*?])");
            for (String part : parts) {
                if ("*".equals(part)) {
                    sb.append(".*");
                } else if ("?".equals(part)) {
                    sb.append(".");
                } else {
                    sb.append(Pattern.quote(part));
                }
            }
            return Pattern.compile(sb.toString(), matchCase ? 0 : Pattern.CASE_INSENSITIVE);
        }
        return null;
    }

    public static List<File> searchByName(File dir, String query, boolean subfolders,
            boolean matchCase, boolean regex, String textInside,
            long minSize, long maxSize, Function<File, File[]> lister) {
        return searchByName(dir, query, subfolders, matchCase, regex, textInside, minSize, maxSize, lister, null);
    }

    public static List<File> searchByName(File dir, String query, boolean subfolders,
            boolean matchCase, boolean regex, String textInside,
            long minSize, long maxSize, Function<File, File[]> lister, SearchCallback callback) {
        List<File> results = new ArrayList<>();
        Pattern pattern;
        try {
            pattern = compilePattern(query, matchCase, regex);
        } catch (Exception e) {
            return results;
        }
        searchRecursive(dir, results, matchCase ? query : query.toLowerCase(),
                subfolders, matchCase, regex, pattern, textInside, minSize, maxSize, lister, callback);
        return results;
    }

    private static void searchRecursive(File dir, List<File> results, String query,
            boolean subfolders, boolean mCase, boolean regex, Pattern pattern,
            String textInside, long minSize, long maxSize, Function<File, File[]> lister, SearchCallback callback) {
        if (callback != null && callback.isCancelled()) return;
        if (callback != null) callback.onFolderEntered(dir);
        File[] files = dir.listFiles();
        if (files == null) {
            try {
                files = lister.apply(dir);
            } catch (Exception ignored) {
            }
            if (files == null) return;
        }
        for (File f : files) {
            if (callback != null && callback.isCancelled()) return;
            if (callback != null) callback.onFileChecking(f);
            boolean matchName;
            String name = f.getName();
            if (pattern != null) {
                matchName = pattern.matcher(name).find();
            } else {
                matchName = mCase ? name.contains(query) : name.toLowerCase().contains(query);
            }

            boolean matchSize = true;
            if (f.isFile() && (minSize != -1 || maxSize != -1)) {
                long len = f.length();
                if (minSize != -1 && len < minSize) matchSize = false;
                if (maxSize != -1 && len > maxSize) matchSize = false;
            }

            boolean matchText = true;
            if (f.isFile() && textInside != null && !textInside.isEmpty()) {
                matchText = false;
                if (f.length() < 10485760) { // Limit to 10MB files to prevent OOM
                    try (BufferedReader br = new BufferedReader(new FileReader(f))) {
                        String line;
                        while ((line = br.readLine()) != null) {
                            if (mCase ? line.contains(textInside)
                                    : line.toLowerCase().contains(textInside.toLowerCase())) {
                                matchText = true;
                                break;
                            }
                        }
                    } catch (Exception ignored) {
                    }
                }
            }

            if (matchName && matchSize && matchText) {
                results.add(f);
                if (callback != null) callback.onFileFound(f, results.size());
            }

            if (subfolders && f.isDirectory()) {
                searchRecursive(f, results, query, subfolders, mCase, regex,
                        pattern, textInside, minSize, maxSize, lister, callback);
            }
        }
    }

    public static List<ContentHit> findInFiles(File dir, String needle,
            boolean subfolders, boolean matchCase, boolean regex, Progress progress) {
        List<ContentHit> hits = new ArrayList<>();
        Pattern pattern;
        try {
            pattern = compilePattern(needle, matchCase, regex);
        } catch (Exception e) {
            return hits;
        }
        String normNeedle = matchCase ? needle : needle.toLowerCase();
        int[] scanned = {0};
        if (dir.isFile() && (dir.getName().toLowerCase().endsWith(".zip") || dir.getName().toLowerCase().endsWith(".apk") || dir.getName().toLowerCase().endsWith(".jar"))) {
            findInArchiveFiles(dir, normNeedle, subfolders, matchCase, regex, pattern, hits, scanned, progress);
        } else {
            findRecursive(dir, normNeedle, subfolders, matchCase, regex, pattern, hits, scanned, progress);
        }
        return hits;
    }

    public static List<ContentHit> findInFiles(File dir, String needle,
            boolean matchCase, boolean regex, Progress progress) {
        return findInFiles(dir, needle, true, matchCase, regex, progress);
    }

    private static void findRecursive(File dir, String needle, boolean subfolders, boolean matchCase,
            boolean regex, Pattern pattern, List<ContentHit> hits, int[] scanned,
            Progress progress) {
        if (Thread.currentThread().isInterrupted() || (progress != null && progress.isCancelled())) return;
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (hits.size() >= MAX_HITS || Thread.currentThread().isInterrupted()
                    || (progress != null && progress.isCancelled())) return;
            if (f.isDirectory()) {
                if (subfolders) {
                    findRecursive(f, needle, subfolders, matchCase, regex, pattern, hits, scanned, progress);
                }
            } else if (f.isFile() && f.length() < MAX_CONTENT_BYTES) {
                scanned[0]++;
                if (scanned[0] % 50 == 0 && progress != null) progress.onProgress(scanned[0]);
                try (BufferedReader br = new BufferedReader(new FileReader(f))) {
                    String line;
                    int lineNo = 0;
                    while ((line = br.readLine()) != null) {
                        if (Thread.currentThread().isInterrupted() || (progress != null && progress.isCancelled())) return;
                        lineNo++;
                        if (lineNo == 1 && line.indexOf('\0') >= 0) break;
                        boolean hit;
                        if (pattern != null) hit = pattern.matcher(line).find();
                        else hit = matchCase ? line.contains(needle) : line.toLowerCase().contains(needle);
                        if (hit) {
                            String snippet = line.trim();
                            if (snippet.length() > SNIPPET_LEN)
                                snippet = snippet.substring(0, SNIPPET_LEN) + "\u2026";
                            hits.add(new ContentHit(f, lineNo, snippet));
                            if (hits.size() >= MAX_HITS) return;
                        }
                        if (lineNo > MAX_LINES_PER_FILE) break;
                    }
                } catch (Exception ignored) {
                }
            } else if (f.isFile() && (f.getName().toLowerCase().endsWith(".zip") || f.getName().toLowerCase().endsWith(".apk") || f.getName().toLowerCase().endsWith(".jar"))) {
                if (subfolders) {
                    findInArchiveFiles(f, needle, subfolders, matchCase, regex, pattern, hits, scanned, progress);
                }
            }
        }
    }

    /**
     * Content search inside zip-family archives. Iterates the per-entry
     * charset-aware headers and streams each entry through
     * {@link ZipCompat#openEntry}: java.util.zip decodes names on Android at
     * open time and fails outright on legacy GBK entries, so it must not be
     * touched here.
     */
    static void findInArchiveFiles(File archive, String needle, boolean searchSubfolders, boolean matchCase,
                                   boolean regex, Pattern pattern, List<ContentHit> hits, int[] scanned, Progress progress) {
        List<net.lingala.zip4j.model.FileHeader> headers;
        try {
            headers = ZipCompat.listHeaders(archive);
        } catch (Exception ignored) {
            return;
        }
        try (ZipCompat.ArchiveReader reader = ZipCompat.openReader(archive)) {
            for (net.lingala.zip4j.model.FileHeader fh : headers) {
                if (hits.size() >= MAX_HITS || Thread.currentThread().isInterrupted()
                        || (progress != null && progress.isCancelled())) return;
                String name = fh.getFileName().replace('\\', '/');
                if (fh.isDirectory() || fh.getUncompressedSize() > MAX_CONTENT_BYTES) continue;
                if (!searchSubfolders && name.contains("/")) continue;

                // Check text file extensions
                String lowerName = name.toLowerCase(Locale.ROOT);
                if (lowerName.endsWith(".png") || lowerName.endsWith(".jpg") || lowerName.endsWith(".webp")
                        || lowerName.endsWith(".so") || lowerName.endsWith(".dex") || lowerName.endsWith(".arsc")
                        || lowerName.endsWith(".pdf") || lowerName.endsWith(".gif") || lowerName.endsWith(".mp3")
                        || lowerName.endsWith(".mp4") || lowerName.endsWith(".ogg") || lowerName.endsWith(".wav")) {
                    continue;
                }

                scanned[0]++;
                if (scanned[0] % 50 == 0 && progress != null) progress.onProgress(scanned[0]);

                try (BufferedReader br = new BufferedReader(
                        new InputStreamReader(reader.openEntry(name), StandardCharsets.UTF_8))) {
                    String line;
                    int lineNo = 0;
                    while ((line = br.readLine()) != null) {
                        if (Thread.currentThread().isInterrupted() || (progress != null && progress.isCancelled())) return;
                        lineNo++;
                        if (lineNo == 1 && line.indexOf('\0') >= 0) break; // binary check
                        boolean hit;
                        if (pattern != null) hit = pattern.matcher(line).find();
                        else hit = matchCase ? line.contains(needle) : line.toLowerCase().contains(needle);
                        if (hit) {
                            String snippet = line.trim();
                            if (snippet.length() > SNIPPET_LEN)
                                snippet = snippet.substring(0, SNIPPET_LEN) + "\u2026";
                            hits.add(new ContentHit(archive, lineNo, snippet, name));
                            if (hits.size() >= MAX_HITS) return;
                        }
                        if (lineNo > MAX_LINES_PER_FILE) break;
                    }
                } catch (Exception ignored) {
                }
            }
        } catch (IOException ignored) {
        }
    }

    /** Called from worker threads; the caller marshals to the UI thread. */
    public interface Progress {
        void onProgress(int scannedFiles);
        default void onTotalKnown(int totalFiles) {}
        default boolean isCancelled() { return false; }
        default void checkpoint() {}
    }

    /**
     * True when a result's name or parent path matches the query. Uses the same
     * wildcard/regex rules as the main search so the secondary search behaves
     * exactly like the first one.
     */
    public static boolean nameOrPathMatches(File file, String query, boolean matchCase, boolean regex) {
        if (file == null) return false;
        if (query == null || query.trim().isEmpty()) return true;
        Pattern pattern;
        try {
            pattern = compilePattern(query, matchCase, regex);
        } catch (Exception e) {
            return false;
        }
        String parent = file.getParent();
        if (pattern != null) {
            return pattern.matcher(file.getName()).find()
                    || (parent != null && pattern.matcher(parent).find());
        }
        String needle = matchCase ? query : query.toLowerCase(Locale.ROOT);
        String name = matchCase ? file.getName() : file.getName().toLowerCase(Locale.ROOT);
        if (name.contains(needle)) return true;
        return parent != null && (matchCase
                ? parent.contains(query)
                : parent.toLowerCase(Locale.ROOT).contains(needle));
    }

    /**
     * Scans each result and returns file -> first matching line snippet for the
     * ones whose content matches. Bounded by the same size and line caps as the
     * main find-in-files so one huge log cannot lock the UI.
     */
    public static Map<File, String> refineByContent(List<File> base, String query,
            boolean matchCase, boolean regex, Progress progress) {
        Map<File, String> matches = new LinkedHashMap<>();
        if (query == null || query.isEmpty()) return matches;
        Pattern pattern;
        try {
            pattern = compilePattern(query, matchCase, regex);
        } catch (Exception e) {
            return matches;
        }
        String normNeedle = matchCase ? query : query.toLowerCase(Locale.ROOT);
        int scanned = 0;
        for (File f : base) {
            if (progress != null) {
                try {
                    progress.checkpoint();
                } catch (RuntimeException cancelled) {
                    // TransferControl.checkpoint() throws on cancel; the
                    // partial matches collected so far are the result, like
                    // the isCancelled() return below.
                    return matches;
                }
                if (progress.isCancelled()) return matches;
            }
            if (f == null || f.isDirectory()) continue;
            scanned++;
            if (progress != null) progress.onProgress(scanned);
            String snippet = firstContentMatch(f, query, normNeedle, matchCase, pattern);
            if (snippet != null) matches.put(f, snippet);
        }
        return matches;
    }

    /**
     * First matching line of a text file, trimmed and capped to
     * {@link #SNIPPET_LEN}, or null when the file is binary, too large or does
     * not match.
     */
    public static String firstContentMatch(File file, String needle, boolean matchCase, boolean regex) {
        if (needle == null || needle.isEmpty()) return null;
        if (file == null || !file.isFile() || file.length() >= MAX_CONTENT_BYTES) return null;
        Pattern pattern;
        try {
            pattern = compilePattern(needle, matchCase, regex);
        } catch (Exception e) {
            return null;
        }
        String normNeedle = matchCase ? needle : needle.toLowerCase(Locale.ROOT);
        return firstContentMatch(file, needle, normNeedle, matchCase, pattern);
    }

    private static String firstContentMatch(File file, String needle, String normNeedle,
            boolean matchCase, Pattern pattern) {
        if (file.length() >= MAX_CONTENT_BYTES) return null;
        try (BufferedReader br = new BufferedReader(new FileReader(file))) {
            String line;
            int lineNo = 0;
            while ((line = br.readLine()) != null) {
                lineNo++;
                if (lineNo == 1 && line.indexOf('\0') >= 0) return null;
                boolean hit = pattern != null
                        ? pattern.matcher(line).find()
                        : matchCase ? line.contains(needle)
                        : line.toLowerCase(Locale.ROOT).contains(normNeedle);
                if (hit) {
                    String snippet = line.trim();
                    return snippet.length() > SNIPPET_LEN
                            ? snippet.substring(0, SNIPPET_LEN) + "\u2026"
                            : snippet;
                }
                if (lineNo > MAX_LINES_PER_FILE) break;
            }
        } catch (Exception ignored) {
        }
        return null;
    }


    public static List<ContentHit> searchInXmlFiles(File root, String query,
            boolean searchSubfolders, boolean matchCase, boolean regex, Progress progress) {
        return searchInXmlFiles(root, query,
                XmlSearchOptions.defaults(searchSubfolders, matchCase, regex), progress);
    }

    public static List<ContentHit> searchInXmlFiles(File root, String query,
            XmlSearchOptions options, Progress progress) {
        List<ContentHit> hits = new ArrayList<>();
        XmlSearchOptions opts = options != null ? options : XmlSearchOptions.defaults(true, false, false);
        Pattern pattern;
        try {
            pattern = compilePattern(query, opts.matchCase, opts.regex);
        } catch (Exception e) {
            return hits;
        }
        String normQuery = opts.matchCase ? query : query.toLowerCase(Locale.ROOT);
        int[] scanned = {0};

        try {
            if (root.isFile() && (root.getName().toLowerCase(Locale.ROOT).endsWith(".apk")
                    || root.getName().toLowerCase(Locale.ROOT).endsWith(".zip"))) {
                searchInArchiveXml(root, normQuery, opts, pattern, hits, scanned, progress);
            } else {
                searchInDirectoryXml(root, normQuery, opts, pattern, hits, scanned, progress);
            }
        } catch (TransferCancelledException ignored) {
        }
        return hits;
    }

    public static List<ContentHit> searchInXmlFiles(File root, String query, boolean matchCase, boolean regex, Progress progress) {
        return searchInXmlFiles(root, query, true, matchCase, regex, progress);
    }

    private static void searchInDirectoryXml(File dir, String query, XmlSearchOptions options,
            Pattern pattern, List<ContentHit> hits, int[] scanned, Progress progress) {
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (progress != null) {
                progress.checkpoint();
                if (progress.isCancelled()) return;
            }
            if (hits.size() >= MAX_HITS) return;
            if (f.isDirectory()) {
                if (options.searchSubfolders) {
                    searchInDirectoryXml(f, query, options, pattern, hits, scanned, progress);
                }
            } else if (f.isFile() && f.getName().toLowerCase(Locale.ROOT).endsWith(".xml")
                    && f.length() < MAX_CONTENT_BYTES) {
                scanned[0]++;
                if (progress != null) progress.onProgress(scanned[0]);
                searchSingleXmlFile(f, f.getName(), query, options, pattern, hits);
            }
        }
    }

    private static void searchSingleXmlFile(File file, String displayName, String query,
            XmlSearchOptions options, Pattern pattern, List<ContentHit> hits) {
        try (InputStream is = new FileInputStream(file)) {
            byte[] bytes = readBoundedBytes(is, (int) MAX_CONTENT_BYTES);
            if (PlainXmlSearchScanner.isBinaryXml(bytes)) {
                if (BinaryXmlSearchScanner.searchBinaryXml(bytes, file, displayName, query, options,
                        pattern, null, hits, MAX_HITS)) {
                    return;
                }
            }
            PlainXmlSearchScanner.searchPlainXml(new String(bytes, StandardCharsets.UTF_8),
                    file, displayName, query, options, pattern, hits, MAX_HITS);
        } catch (Exception ignored) {
        }
    }

    /** XML content search inside zip-family archives, per-entry charset aware. */
    static void searchInArchiveXml(File archive, String query, boolean searchSubfolders, boolean matchCase, boolean regex,
            Pattern pattern, List<ContentHit> hits, int[] scanned, Progress progress) {
        searchInArchiveXml(archive, query, XmlSearchOptions.defaults(searchSubfolders, matchCase, regex),
                pattern, hits, scanned, progress);
    }

    private static void searchInArchiveXml(File archive, String query, XmlSearchOptions options,
            Pattern pattern, List<ContentHit> hits, int[] scanned, Progress progress) {
        List<net.lingala.zip4j.model.FileHeader> headers;
        try {
            headers = ZipCompat.listHeaders(archive);
        } catch (Exception ignored) {
            return;
        }
        List<net.lingala.zip4j.model.FileHeader> xmlHeaders = new ArrayList<>();
        boolean hasResourcesArsc = false;
        for (net.lingala.zip4j.model.FileHeader fh : headers) {
            String name = fh.getFileName().replace('\\', '/');
            if ("resources.arsc".equals(name)) {
                hasResourcesArsc = true;
            }
            if (!fh.isDirectory() && name.toLowerCase(Locale.ROOT).endsWith(".xml")
                    && fh.getUncompressedSize() < MAX_CONTENT_BYTES) {
                if (!options.searchSubfolders && name.contains("/")) {
                    // Skip subfolder entries if not searching subfolders
                    continue;
                }
                xmlHeaders.add(fh);
            }
        }
        if (progress != null) progress.onTotalKnown(xmlHeaders.size());
        try (ZipCompat.ArchiveReader reader = ZipCompat.openReader(archive)) {
            Map<Integer, ResEntry> resById = null;
            if (hasResourcesArsc && options.id2Name
                    && (options.type == XmlSearchType.XML || options.type == XmlSearchType.RESOURCE_ID)) {
                try (InputStream ris = reader.openEntry("resources.arsc")) {
                    resById = BinaryXmlSearchScanner.indexResources(new ResourceTableParser(ris).parse());
                } catch (Exception ignored) {
                }
            }
            for (net.lingala.zip4j.model.FileHeader fh : xmlHeaders) {
                if (progress != null) {
                    progress.checkpoint();
                    if (progress.isCancelled()) return;
                }
                if (hits.size() >= MAX_HITS) return;
                String name = fh.getFileName().replace('\\', '/');
                scanned[0]++;
                if (progress != null) progress.onProgress(scanned[0]);
                try (InputStream is = reader.openEntry(name)) {
                    byte[] bytes = readBoundedBytes(is, (int) MAX_CONTENT_BYTES);
                    boolean handled = false;
                    if (PlainXmlSearchScanner.isBinaryXml(bytes)) {
                        handled = BinaryXmlSearchScanner.searchBinaryXml(bytes, archive, name, query, options,
                                pattern, resById, hits, MAX_HITS);
                    }
                    if (!handled) {
                        PlainXmlSearchScanner.searchPlainXml(new String(bytes, StandardCharsets.UTF_8),
                                archive, name, query, options, pattern, hits, MAX_HITS);
                    }
                } catch (Exception ignored) {
                }
            }
        } catch (IOException ignored) {
        }
    }

    static byte[] readBoundedBytes(InputStream is, int maxBytes) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int remaining = maxBytes;
        while (remaining > 0) {
            int n = is.read(buf, 0, Math.min(buf.length, remaining));
            if (n < 0) break;
            out.write(buf, 0, n);
            remaining -= n;
        }
        return out.toByteArray();
    }

    /**
     * Name/size/content search inside zip-family archives. Iterates the
     * per-entry charset-aware headers directly and streams matched entries
     * through {@link ZipCompat#openEntry}: java.util.zip decodes names on
     * Android at open time and fails outright on legacy GBK entries, so it
     * must not be touched here. Results carry the decoded full paths, so they
     * feed straight back into the browser and per-entry extraction.
     */
    public static List<ZipEntryInfo> searchZipEntries(File zipFile, String currentSubPath, String query,
            boolean subfolders, boolean matchCase, boolean regex, String textInside,
            long minSize, long maxSize, SearchCallback callback) {
        List<ZipEntryInfo> results = new ArrayList<>();
        Pattern pattern = null;
        try {
            pattern = compilePattern(query, matchCase, regex);
        } catch (Exception ignored) {
            // Return no results for an invalid regex pattern.
            // Use literal matching only for non-regex mode.
            if (regex) return results;
        }
        String prefix = currentSubPath == null ? "" : currentSubPath.replace('\\', '/');
        if (prefix.startsWith("/")) prefix = prefix.substring(1);
        if (!prefix.isEmpty() && !prefix.endsWith("/")) prefix += "/";

        String normQuery = matchCase ? query : query.toLowerCase(Locale.ROOT);

        List<net.lingala.zip4j.model.FileHeader> headers;
        try {
            headers = ZipCompat.listHeaders(zipFile);
        } catch (Exception ignored) {
            return results;
        }
        // One handle for the text scan; archives this cannot stream cleanly
        // still go through ArchiveReader's per-entry raw fallback.
        ZipCompat.ArchiveReader textReader = null;
        if (textInside != null && !textInside.isEmpty()) {
            try {
                textReader = ZipCompat.openReader(zipFile);
            } catch (IOException ignored) {
                // per-entry opens below stay correct
            }
        }
        try {
        for (net.lingala.zip4j.model.FileHeader fh : headers) {
            if (callback != null && callback.isCancelled()) break;
            String rawName = fh.getFileName().replace('\\', '/');
            if (!prefix.isEmpty() && !rawName.startsWith(prefix)) continue;

            String relPath = rawName.substring(prefix.length());
            if (!subfolders && relPath.contains("/") && !relPath.endsWith("/")) {
                continue;
            }

            boolean isDir = fh.isDirectory() || rawName.endsWith("/");
            String cleaned = isDir ? rawName.replaceAll("/+$", "") : rawName;
            String fileName = cleaned.isEmpty() ? "/" : cleaned.substring(cleaned.lastIndexOf('/') + 1);

            if (callback != null) {
                if (isDir) callback.onFolderEntered(new File(rawName));
                else callback.onFileChecking(new File(rawName));
            }

            boolean matchName;
            if (pattern != null) {
                matchName = pattern.matcher(fileName).find();
            } else {
                matchName = matchCase ? fileName.contains(query) : fileName.toLowerCase(Locale.ROOT).contains(normQuery);
            }

            boolean matchSize = true;
            long len = fh.getUncompressedSize();
            if (!isDir && (minSize != -1 || maxSize != -1)) {
                if (minSize != -1 && len < minSize) matchSize = false;
                if (maxSize != -1 && len > maxSize) matchSize = false;
            }

            boolean matchText = true;
            if (!isDir && textInside != null && !textInside.isEmpty()) {
                matchText = false;
                if (len >= 0 && len < 10485760) {
                    try (BufferedReader br = new BufferedReader(
                            new InputStreamReader(textReader != null
                                    ? textReader.openEntry(rawName)
                                    : ZipCompat.openEntry(zipFile, rawName),
                                    StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = br.readLine()) != null) {
                            if (matchCase ? line.contains(textInside)
                                    : line.toLowerCase(Locale.ROOT).contains(textInside.toLowerCase(Locale.ROOT))) {
                                matchText = true;
                                break;
                            }
                        }
                    } catch (Exception ignored) {
                    }
                }
            }

            if (matchName && matchSize && matchText) {
                long size = len < 0 ? 0 : len;
                // ZipCompat's headers always carry epoch millis in the
                // lastModifiedTime field (converted from DOS for zip4j-native
                // headers), matching the epoch value java.util.zip's
                // ZipEntry.getTime() used to provide here.
                long time = fh.getLastModifiedTime();
                results.add(new ZipEntryInfo(fileName, rawName, isDir, size, time >= 0 ? time : 0L, zipFile));
                if (callback != null) callback.onFileFound(new File(rawName), results.size());
            }
        }
        } finally {
            if (textReader != null) textReader.close();
        }
        return results;
    }
}

