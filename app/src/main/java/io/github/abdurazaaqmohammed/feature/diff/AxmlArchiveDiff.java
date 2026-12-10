package io.github.abdurazaaqmohammed.feature.diff;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Compares the Android XML resources of two APK/ZIP archives without decoding
 * them. Entries are matched by their archive path and classified with the ZIP
 * central-directory CRC and uncompressed size, so listing the changes needs no
 * decompression at all. Decoding is left to the caller and happens when the
 * user opens a file.
 *
 * <p>Candidate entries are {@code AndroidManifest.xml} and every {@code .xml}
 * file below {@code res/}, matching MT's AXML comparator scope.
 */
public final class AxmlArchiveDiff {

    public enum Kind {MODIFIED, ADDED, REMOVED}

    public static final class FileChange {
        public final String path;
        public final Kind kind;
        public final long oldSize;
        public final long newSize;

        FileChange(String path, Kind kind, long oldSize, long newSize) {
            this.path = path;
            this.kind = kind;
            this.oldSize = oldSize;
            this.newSize = newSize;
        }

        public long sizeDelta() {
            return newSize - oldSize;
        }
    }

    public static final class Result {
        public final List<FileChange> files;
        public final int added;
        public final int removed;
        public final int modified;
        /** Candidate XML entries that are byte-identical on both sides. */
        public final int unchanged;

        Result(List<FileChange> files, int added, int removed, int modified, int unchanged) {
            this.files = files;
            this.added = added;
            this.removed = removed;
            this.modified = modified;
            this.unchanged = unchanged;
        }

        public boolean hasChanges() {
            return added + removed + modified > 0;
        }
    }

    private static final Comparator<FileChange> BY_PATH =
            (a, b) -> a.path.compareToIgnoreCase(b.path);

    private AxmlArchiveDiff() {
    }

    public static Result compare(ZipFile left, ZipFile right) {
        Map<String, ZipEntry> leftEntries = candidates(left);
        Map<String, ZipEntry> rightEntries = candidates(right);

        List<FileChange> modified = new ArrayList<>();
        List<FileChange> added = new ArrayList<>();
        List<FileChange> removed = new ArrayList<>();
        int unchanged = 0;

        for (Map.Entry<String, ZipEntry> item : leftEntries.entrySet()) {
            String path = item.getKey();
            ZipEntry oldEntry = item.getValue();
            ZipEntry newEntry = rightEntries.get(path);
            if (newEntry == null) {
                removed.add(new FileChange(path, Kind.REMOVED, oldEntry.getSize(), 0));
                continue;
            }
            if (sameContent(oldEntry, newEntry)) {
                unchanged++;
            } else {
                modified.add(new FileChange(path, Kind.MODIFIED,
                        oldEntry.getSize(), newEntry.getSize()));
            }
        }
        for (Map.Entry<String, ZipEntry> item : rightEntries.entrySet()) {
            if (!leftEntries.containsKey(item.getKey())) {
                added.add(new FileChange(item.getKey(), Kind.ADDED,
                        0, item.getValue().getSize()));
            }
        }

        Collections.sort(modified, BY_PATH);
        Collections.sort(added, BY_PATH);
        Collections.sort(removed, BY_PATH);

        List<FileChange> all = new ArrayList<>(modified.size() + added.size() + removed.size());
        all.addAll(modified);
        all.addAll(added);
        all.addAll(removed);
        return new Result(all, added.size(), removed.size(), modified.size(), unchanged);
    }

    private static boolean sameContent(ZipEntry a, ZipEntry b) {
        long crcA = a.getCrc();
        long crcB = b.getCrc();
        if (crcA != -1 && crcB != -1) {
            return crcA == crcB && a.getSize() == b.getSize();
        }
        // Older zip writers may omit CRC from the central directory; the size
        // check still filters most files and the caller decodes on open.
        return a.getSize() == b.getSize();
    }

    private static Map<String, ZipEntry> candidates(ZipFile zip) {
        Map<String, ZipEntry> result = new LinkedHashMap<>();
        Enumeration<? extends ZipEntry> entries = zip.entries();
        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            if (entry.isDirectory()) continue;
            String name = entry.getName();
            if (isCandidate(name)) result.putIfAbsent(name, entry);
        }
        return result;
    }

    /** True for the manifest and the XML resources MT's AXML compare covers. */
    public static boolean isCandidate(String name) {
        if (name == null || name.isEmpty()) return false;
        if ("AndroidManifest.xml".equals(name)) return true;
        if (!name.startsWith("res/")) return false;
        return name.toLowerCase(Locale.ROOT).endsWith(".xml");
    }

    /**
     * Returns a new result where modified files whose decoded XML text is
     * identical on both sides are counted as unchanged instead. The set holds
     * the archive paths of those text-identical files.
     */
    public static Result refine(Result base, Set<String> textIdentical) {
        if (textIdentical == null || textIdentical.isEmpty()) return base;
        List<FileChange> files = new ArrayList<>(base.files.size());
        int modified = 0;
        for (FileChange change : base.files) {
            if (change.kind == Kind.MODIFIED && textIdentical.contains(change.path)) continue;
            files.add(change);
            if (change.kind == Kind.MODIFIED) modified++;
        }
        int moved = base.modified - modified;
        return new Result(files, base.added, base.removed, modified, base.unchanged + moved);
    }

    public static String report(Result result, String name1, String name2) {
        StringBuilder out = new StringBuilder();
        out.append("AXML Diff\n");
        out.append(name1 == null ? "" : name1).append(" -> ")
                .append(name2 == null ? "" : name2).append('\n');
        out.append("Modified: ").append(result.modified)
                .append("   Added: ").append(result.added)
                .append("   Removed: ").append(result.removed).append('\n');
        for (FileChange change : result.files) {
            out.append(change.kind == Kind.ADDED ? "+ " : change.kind == Kind.REMOVED ? "- " : "~ ")
                    .append(change.path);
            if (change.kind == Kind.MODIFIED) {
                out.append("  (").append(change.oldSize).append(" -> ")
                        .append(change.newSize).append(" bytes)");
            }
            out.append('\n');
        }
        return out.toString();
    }
}
