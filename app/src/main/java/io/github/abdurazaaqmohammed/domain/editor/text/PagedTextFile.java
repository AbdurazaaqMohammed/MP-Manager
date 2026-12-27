package io.github.abdurazaaqmohammed.domain.editor.text;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import java.util.function.BiConsumer;

import io.github.abdurazaaqmohammed.util.io.TransferControl;

/**
 * Splits a large UTF-8 text file into page files so an editor can load one page
 * at a time and keep memory bounded.
 *
 * <p>The original file is never rewritten until {@link #saveTo(File)}. Pages are
 * line-aligned where possible (the split lands after a {@code '\n'}); a single
 * line longer than the page size is split at the page boundary without cutting
 * a surrogate pair. Each page is stored as UTF-8, so concatenating the page
 * bytes reproduces the source byte-for-byte for valid UTF-8 input apart from a
 * stripped BOM, which {@code saveTo} restores.</p>
 *
 * <p>The model is deliberately Android-free so it can be unit tested on the JVM.
 * It is not thread-safe; the owner serialises access (the activity uses its IO
 * executor for reads and writes).</p>
 */
public final class PagedTextFile implements PagedDocument {

    /** Default page size in characters; small enough that one page builds fast on UI devices. */
    public static final int DEFAULT_PAGE_CHARS = 256 * 1024;

    /** Smallest accepted page size; mainly a guard against pathological configs. */
    public static final int MIN_PAGE_CHARS = 4 * 1024;

    private static final String PAGES_DIR = "pages";
    private static final String INFO_FILE = "session.properties";
    private static final String KEY_SOURCE = "source";
    private static final String KEY_PAGE_CHARS = "pageChars";
    private static final String KEY_PAGES = "pages";
    private static final String KEY_LINES = "lines";
    private static final String KEY_BOM = "bom";
    private static final String KEY_SOURCE_SIZE = "sourceSize";
    private static final String KEY_SOURCE_MODIFIED = "sourceModified";
    private static final String PAGE_PREFIX = "p";

    private final File sessionDir;
    private final File pagesDir;
    private final String sourcePath;
    private final int pageChars;
    private final boolean bom;
    private long sourceSize;
    private long sourceModified;
    private final int[] linesPerPage;

    private PagedTextFile(File sessionDir, String sourcePath, int pageChars,
                          boolean bom, long sourceSize, long sourceModified, int[] linesPerPage) {
        this.sessionDir = sessionDir;
        this.pagesDir = new File(sessionDir, PAGES_DIR);
        this.sourcePath = sourcePath;
        this.pageChars = pageChars;
        this.bom = bom;
        this.sourceSize = sourceSize;
        this.sourceModified = sourceModified;
        this.linesPerPage = linesPerPage;
    }

    /**
     * Splits {@code source} into pages under {@code sessionDir}.
     *
     * @throws IOException when the source cannot be read or the session cannot be written
     */
    public static PagedTextFile create(File source, File sessionDir, int pageChars)
            throws IOException {
        if (source == null || !source.isFile()) {
            throw new IOException("Source is not a file: " + source);
        }
        // Free-space guard (§8.78 deferral, §8.122): the page copies duplicate
        // the source in the cache, so refuse up front — before touching any
        // existing session — when the volume cannot hold them.
        requireUsableSpace(sessionDir, source.length() + 1024 * 1024);
        int size = Math.max(MIN_PAGE_CHARS, pageChars);
        File pagesDir = new File(sessionDir, PAGES_DIR);
        deleteRecursively(pagesDir);
        if (!pagesDir.mkdirs() && !pagesDir.isDirectory()) {
            throw new IOException("Cannot create " + pagesDir);
        }

        List<Integer> lines = new ArrayList<>();
        boolean[] sawBom = new boolean[1];
        int pageCount = 0;
        try (InputStream raw = new BufferedInputStream(new FileInputStream(source), 64 * 1024);
             Reader reader = new InputStreamReader(raw, StandardCharsets.UTF_8.newDecoder()
                     .onMalformedInput(CodingErrorAction.REPORT)
                     .onUnmappableCharacter(CodingErrorAction.REPORT))) {
            StringBuilder buffer = new StringBuilder(size + 8192);
            char[] chunk = new char[8192];
            int read;
            while ((read = reader.read(chunk)) != -1) {
                buffer.append(chunk, 0, read);
                while (buffer.length() >= size) {
                    int cut = bestCut(buffer, size);
                    if (cut <= 0) cut = size;
                    String pageText = buffer.substring(0, cut);
                    if (pageCount == 0) {
                        pageText = stripBom(pageText, sawBom);
                        if (pageText.isEmpty() && cut > 0) {
                            // The first read only carried a BOM; continue splitting.
                            buffer.delete(0, cut);
                            continue;
                        }
                    }
                    lines.add(countLines(pageText));
                    writePageFile(pagesDir, pageCount, pageText);
                    pageCount++;
                    buffer.delete(0, cut);
                }
            }
            String tail = buffer.toString();
            if (pageCount == 0) {
                tail = stripBom(tail, sawBom);
            }
            if (!tail.isEmpty() || pageCount == 0) {
                lines.add(countLines(tail));
                writePageFile(pagesDir, pageCount, tail);
                pageCount++;
            }
        } catch (CharacterCodingException e) {
            // Pages written before the bad input must not linger as an
            // orphaned partial session (a copy of the user's text).
            deleteRecursively(sessionDir);
            throw new IOException("File is not valid UTF-8: " + source, e);
        } catch (IOException e) {
            deleteRecursively(sessionDir);
            throw e;
        }

        int[] lineArray = new int[lines.size()];
        for (int i = 0; i < lineArray.length; i++) lineArray[i] = lines.get(i);
        PagedTextFile paged = new PagedTextFile(sessionDir, source.getAbsolutePath(),
                size, sawBom[0], source.length(), source.lastModified(), lineArray);
        try {
            paged.writeInfo();
        } catch (IOException e) {
            deleteRecursively(sessionDir);
            throw e;
        }
        return paged;
    }

    /**
     * Reopens a session directory left by {@link #create(File, File, int)}. Used
     * after a configuration change so unsaved page edits survive rotation.
     */
    public static PagedTextFile openExisting(File sessionDir) throws IOException {
        File info = new File(sessionDir, INFO_FILE);
        if (!info.isFile()) throw new IOException("No paged session in " + sessionDir);
        Properties props = new Properties();
        // writeInfo stores with a UTF-8 Writer; load(InputStream) would decode
        // as ISO-8859-1 and mojibake non-ASCII source paths, making
        // openIfFresh reject (and the caller discard) a live session.
        try (Reader reader = new InputStreamReader(
                new BufferedInputStream(new FileInputStream(info)), StandardCharsets.UTF_8)) {
            props.load(reader);
        }
        int pages = parseInt(props.getProperty(KEY_PAGES), 0);
        int pageChars = parseInt(props.getProperty(KEY_PAGE_CHARS), DEFAULT_PAGE_CHARS);
        boolean bom = "true".equals(props.getProperty(KEY_BOM));
        if (pages <= 0) throw new IOException("Session has no pages: " + sessionDir);
        int[] lines = new int[pages];
        File pagesDir = new File(sessionDir, PAGES_DIR);
        String storedLines = props.getProperty(KEY_LINES);
        boolean linesLoaded = false;
        if (storedLines != null) {
            String[] parts = storedLines.split(",");
            if (parts.length == pages) {
                try {
                    for (int i = 0; i < pages; i++) lines[i] = Integer.parseInt(parts[i]);
                    linesLoaded = true;
                } catch (NumberFormatException ignored) {
                    linesLoaded = false;
                }
            }
        }
        if (!linesLoaded) {
            for (int i = 0; i < pages; i++) {
                lines[i] = countLines(readPageFile(pagesDir, i));
            }
        }
        return new PagedTextFile(sessionDir, props.getProperty(KEY_SOURCE, ""),
                Math.max(MIN_PAGE_CHARS, pageChars), bom,
                parseLong(props.getProperty(KEY_SOURCE_SIZE), -1L),
                parseLong(props.getProperty(KEY_SOURCE_MODIFIED), -1L), lines);
    }

    /**
     * Reopens a session only when it still belongs to {@code source} and the
     * source has not changed since the pages were written. Returns null when the
     * session is absent, stale, or belongs to a different file.
     */
    public static PagedTextFile openIfFresh(File source, File sessionDir) {
        if (source == null || sessionDir == null) return null;
        try {
            PagedTextFile paged = openExisting(sessionDir);
            if (!source.getAbsolutePath().equals(paged.sourcePath)) return null;
            if (paged.sourceSize != source.length()) return null;
            if (paged.sourceModified != source.lastModified()) return null;
            return paged;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Deterministic session key for one source snapshot: SHA-1 hex of
     * {@code path|size|lastModified}. Stable for an unchanged file, different
     * when the snapshot changes.
     */
    public static String sessionKey(File file) {
        String key = file.getAbsolutePath() + "|" + file.length() + "|" + file.lastModified();
        try {
            byte[] digest = MessageDigest.getInstance("SHA-1")
                    .digest(key.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(key.hashCode());
        }
    }

    /**
     * Session directory for a fresh launch: the deterministic
     * {@link #sessionKey(File)} plus a random suffix, so two simultaneous
     * instances editing the same file never share page files (the second
     * {@code create} used to wipe the first instance's pages, and either
     * finishing deleted the other's session — §8.78 deferral, §8.119).
     * Restore paths are unaffected: they reopen the exact directory saved
     * in instance state via {@link #openExisting}/{@link #openIfFresh}.
     * The trade-off is one orphaned directory per killed process, reclaimed
     * with the app cache; finished instances delete their own directory.
     */
    public static File newSessionDir(File cacheRoot, File source) {
        return new File(cacheRoot, sessionKey(source) + "-" + UUID.randomUUID());
    }

    /**
     * Throws when the filesystem holding {@code dir} (or its nearest existing
     * ancestor, since session dirs are created lazily) reports fewer than
     * {@code neededBytes} usable bytes. A reported space of 0 means "unknown"
     * on some filesystems and is not treated as full.
     */
    public static void requireUsableSpace(File dir, long neededBytes) throws IOException {
        if (neededBytes <= 0) return;
        File probe = dir;
        while (probe != null && !probe.exists()) probe = probe.getParentFile();
        if (probe == null) return;
        long usable = probe.getUsableSpace();
        if (usable > 0 && usable < neededBytes) {
            throw new IOException("Not enough free storage for paged editing: need "
                    + neededBytes + " bytes, only " + usable + " available on "
                    + probe.getAbsolutePath());
        }
    }

    @Override
    public int pageCount() {
        return linesPerPage.length;
    }

    public int pageChars() {
        return pageChars;
    }

    public String sourcePath() {
        return sourcePath;
    }

    public boolean hadBom() {
        return bom;
    }

    /** 1-based line number of the first line on {@code pageIndex}. */
    public long firstLineOfPage(int pageIndex) {
        long line = 1;
        int limit = Math.min(pageIndex, linesPerPage.length);
        for (int i = 0; i < limit; i++) line += linesPerPage[i];
        return line;
    }

    /** Number of line breaks on a page; this is also the line-number advance. */
    public int lineCountOfPage(int pageIndex) {
        if (pageIndex < 0 || pageIndex >= linesPerPage.length) return 0;
        return linesPerPage[pageIndex];
    }

    @Override
    public String readPage(int pageIndex) throws IOException {
        checkPage(pageIndex);
        return readPageFile(pagesDir, pageIndex);
    }

    /**
     * Replaces a page with {@code text}. The write is atomic per page: the new
     * bytes go to a temporary file and are renamed into place.
     */
    @Override
    public void writePage(int pageIndex, CharSequence text) throws IOException {
        checkPage(pageIndex);
        String value = text == null ? "" : text.toString();
        File target = pageFile(pagesDir, pageIndex);
        File temp = new File(pagesDir, target.getName() + ".tmp");
        try {
            try (Writer writer = new OutputStreamWriter(
                    new BufferedOutputStream(new FileOutputStream(temp)), StandardCharsets.UTF_8)) {
                writer.write(value);
            }
            if (!temp.renameTo(target)) {
                if (!target.delete() || !temp.renameTo(target)) {
                    throw new IOException("Cannot replace " + target);
                }
            }
        } finally {
            if (temp.exists() && !temp.delete()) {
                //noinspection ResultOfMethodCallIgnored
                temp.deleteOnExit();
            }
        }
        linesPerPage[pageIndex] = countLines(value);
        try {
            writeInfo();
        } catch (IOException ignored) {
            // The info file is advisory; a failed refresh only affects rotation hints.
        }
    }

    /**
     * Concatenates every page into {@code target}, restoring the UTF-8 BOM when
     * the source had one. The target is replaced through a sibling temporary
     * file with a backup so a failed write leaves the original intact.
     */
    @Override
    public void saveTo(File target) throws IOException {
        // Write through a symlink to its destination (§8.120): replacing the
        // link itself would silently turn the user's symlink into a regular
        // file and orphan the real file. The temp file also lives beside the
        // *effective* target so the final rename stays on one filesystem.
        File effective = resolveEffectiveTarget(target);
        File parent = effective.getParentFile();
        if (parent == null) parent = new File(".");
        if (!parent.isDirectory() && !parent.mkdirs() && !parent.isDirectory()) {
            throw new IOException("Cannot create " + parent);
        }
        File temp = new File(parent, effective.getName() + ".paged-" + System.nanoTime() + ".tmp");
        try {
            try (OutputStream out = new BufferedOutputStream(new FileOutputStream(temp), 64 * 1024)) {
                if (bom) out.write(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});
                byte[] buffer = new byte[64 * 1024];
                for (int i = 0; i < pageCount(); i++) {
                    try (InputStream in = new BufferedInputStream(
                            new FileInputStream(pageFile(pagesDir, i)), 64 * 1024)) {
                        int read;
                        while ((read = in.read(buffer)) != -1) {
                            out.write(buffer, 0, read);
                        }
                    }
                }
                out.flush();
            }
            replaceWithBackup(temp, effective);
            if (effective.getAbsolutePath().equals(sourcePath)) {
                sourceSize = target.length();
                sourceModified = target.lastModified();
                try {
                    writeInfo();
                } catch (IOException ignored) {
                    // Stamp refresh is advisory; the saved bytes are already in place.
                }
            }
        } finally {
            if (temp.exists() && !temp.delete()) {
                //noinspection ResultOfMethodCallIgnored
                temp.deleteOnExit();
            }
        }
    }

    /** Deletes the page files and session metadata. */
    @Override
    public void deleteSession() {
        deleteRecursively(sessionDir);
    }

    @Override
    public List<PagedSearch.Match> search(String query, boolean matchCase, int maxResults,
                                          int overridePage, String overrideText,
                                          TransferControl control,
                                          BiConsumer<Integer, Integer> onPage) throws IOException {
        return PagedSearch.findAll(this, query, matchCase, maxResults, overridePage, overrideText,
                control, onPage);
    }

    public File sessionDir() {
        return sessionDir;
    }

    // ---------------------------------------------------------------------
    // internals

    private void writeInfo() throws IOException {
        Properties props = new Properties();
        props.setProperty(KEY_SOURCE, sourcePath == null ? "" : sourcePath);
        props.setProperty(KEY_PAGE_CHARS, Integer.toString(pageChars));
        props.setProperty(KEY_PAGES, Integer.toString(pageCount()));
        StringBuilder lineList = new StringBuilder();
        for (int i = 0; i < pageCount(); i++) {
            if (i > 0) lineList.append(',');
            lineList.append(linesPerPage[i]);
        }
        props.setProperty(KEY_LINES, lineList.toString());
        props.setProperty(KEY_BOM, Boolean.toString(bom));
        props.setProperty(KEY_SOURCE_SIZE, Long.toString(sourceSize));
        props.setProperty(KEY_SOURCE_MODIFIED, Long.toString(sourceModified));
        File info = new File(sessionDir, INFO_FILE);
        File temp = new File(sessionDir, INFO_FILE + ".tmp");
        try (Writer writer = new OutputStreamWriter(
                new BufferedOutputStream(new FileOutputStream(temp)), StandardCharsets.UTF_8)) {
            props.store(writer, "MP Manager paged text session");
        }
        if (!temp.renameTo(info)) {
            if (!info.delete() || !temp.renameTo(info)) {
                throw new IOException("Cannot write " + info);
            }
        }
    }

    private void checkPage(int pageIndex) {
        if (pageIndex < 0 || pageIndex >= pageCount()) {
            throw new IllegalArgumentException("page " + pageIndex + " of " + pageCount());
        }
    }

    private static int bestCut(StringBuilder buffer, int pageChars) {
        int upper = Math.min(buffer.length() - 1, pageChars);
        int lower = pageChars / 2;
        for (int i = upper; i >= lower; i--) {
            if (buffer.charAt(i) == '\n') return i + 1;
        }
        int cut = Math.min(pageChars, buffer.length());
        if (cut > 0 && cut < buffer.length()
                && Character.isHighSurrogate(buffer.charAt(cut - 1))
                && Character.isLowSurrogate(buffer.charAt(cut))) {
            cut--;
        }
        return cut;
    }

    private static String stripBom(String text, boolean[] sawBom) {
        if (text != null && !text.isEmpty() && text.charAt(0) == '\uFEFF') {
            sawBom[0] = true;
            return text.substring(1);
        }
        return text;
    }

    private static int countLines(CharSequence text) {
        int lines = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') lines++;
        }
        return lines;
    }

    private static File pageFile(File pagesDir, int index) {
        return new File(pagesDir, PAGE_PREFIX + index);
    }

    private static void writePageFile(File pagesDir, int index, String text) throws IOException {
        File target = pageFile(pagesDir, index);
        try (Writer writer = new OutputStreamWriter(
                new BufferedOutputStream(new FileOutputStream(target)), StandardCharsets.UTF_8)) {
            writer.write(text);
        }
    }

    private static String readPageFile(File pagesDir, int index) throws IOException {
        try (InputStream in = new BufferedInputStream(
                new FileInputStream(pageFile(pagesDir, index)), 64 * 1024)) {
            Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8);
            StringBuilder sb = new StringBuilder();
            char[] chunk = new char[8192];
            int read;
            while ((read = reader.read(chunk)) != -1) {
                sb.append(chunk, 0, read);
            }
            return sb.toString();
        }
    }

    /**
     * The file a save should actually replace: {@code target} itself, or —
     * when it is a symlink — the (normalized, absolute) destination it
     * points at, so the link and its identity survive the save (§8.120).
     * A broken symlink resolves to its would-be destination, which the
     * save then creates (the link becomes valid instead of being replaced).
     */
    static File resolveEffectiveTarget(File target) throws IOException {
        java.nio.file.Path path = target.toPath();
        if (!java.nio.file.Files.isSymbolicLink(path)) return target;
        java.nio.file.Path link = java.nio.file.Files.readSymbolicLink(path);
        java.nio.file.Path resolved = link.isAbsolute() ? link
                : path.getParent().resolve(link);
        java.nio.file.Path normalized = resolved.normalize();
        return normalized.isAbsolute() ? normalized.toFile()
                : normalized.toAbsolutePath().toFile();
    }

    private static void replaceWithBackup(File temp, File target) throws IOException {
        File backup = null;
        if (target.isFile()) {
            backup = new File(target.getParentFile(),
                    target.getName() + ".bak-" + System.nanoTime());
            if (!target.renameTo(backup)) {
                throw new IOException("Cannot move aside " + target);
            }
        }
        if (!temp.renameTo(target)) {
            if (backup != null) {
                //noinspection ResultOfMethodCallIgnored
                backup.renameTo(target);
            }
            throw new IOException("Cannot replace " + target);
        }
        // The replacement was created with default permissions; restore the
        // original file's mode (and owner/group where the filesystem
        // supports it) from the backup inode before discarding it (§8.120).
        if (backup != null) copyIdentity(backup, target);
        if (backup != null && !backup.delete()) {
            //noinspection ResultOfMethodCallIgnored
            backup.deleteOnExit();
        }
    }

    /** Best-effort POSIX identity copy; filesystems without POSIX views skip. */
    private static void copyIdentity(File from, File to) {
        try {
            java.nio.file.attribute.PosixFileAttributeView fromView =
                    java.nio.file.Files.getFileAttributeView(from.toPath(),
                            java.nio.file.attribute.PosixFileAttributeView.class);
            java.nio.file.attribute.PosixFileAttributeView toView =
                    java.nio.file.Files.getFileAttributeView(to.toPath(),
                            java.nio.file.attribute.PosixFileAttributeView.class);
            if (fromView == null || toView == null) return;
            java.nio.file.attribute.PosixFileAttributes attrs = fromView.readAttributes();
            try {
                toView.setPermissions(attrs.permissions());
            } catch (Exception ignored) {
            }
            try {
                toView.setOwner(attrs.owner());
            } catch (Exception ignored) {
            }
            try {
                toView.setGroup(attrs.group());
            } catch (Exception ignored) {
            }
        } catch (Exception ignored) {
            // Non-POSIX filesystem (e.g. Windows hosts): identity is best-effort.
        }
    }

    private static int parseInt(String value, int fallback) {
        try {
            return Integer.parseInt(value);
        } catch (Exception e) {
            return fallback;
        }
    }

    private static long parseLong(String value, long fallback) {
        try {
            return Long.parseLong(value);
        } catch (Exception e) {
            return fallback;
        }
    }

    /** Recursive delete that tolerates missing entries. */
    public static void deleteRecursively(File file) {
        if (file == null) return;
        java.nio.file.Path path = file.toPath();
        try {
            // Unlink symlinks themselves (including dangling ones, whose
            // java.io.File.delete() can fail) without following them.
            if (java.nio.file.Files.isSymbolicLink(path)) {
                java.nio.file.Files.deleteIfExists(path);
                return;
            }
            if (!java.nio.file.Files.exists(path)) return;
            if (java.nio.file.Files.isDirectory(path)) {
                File[] children = file.listFiles();
                if (children != null) {
                    for (File child : children) deleteRecursively(child);
                }
            }
            java.nio.file.Files.deleteIfExists(path);
        } catch (IOException ignored) {
            // Best-effort cleanup: leftovers are reclaimed with the cache.
        }
    }
}
