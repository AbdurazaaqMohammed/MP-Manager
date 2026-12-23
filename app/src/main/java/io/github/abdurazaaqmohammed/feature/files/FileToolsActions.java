package io.github.abdurazaaqmohammed.feature.files;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;

/** Filesystem-only helpers behind Swap file names and Export file list. */
public final class FileToolsActions {

    public enum ExportFormat {
        TABLE,
        TREE
    }

    private static final String LIST_PREFIX = "filelist-";

    private FileToolsActions() {
    }

    /**
     * Exchanges two sibling file names through a temporary third name so a
     * failure halfway through never leaves one file unnamed.
     */
    public static void swapFileNames(File first, File second) throws IOException {
        if (first == null || second == null) throw new IOException("Missing file");
        if (!first.isFile() || !second.isFile()) throw new IOException("Both entries must be files");
        if (first.equals(second) || first.getName().equals(second.getName())) {
            throw new IOException("Choose two different files");
        }
        File firstParent = first.getAbsoluteFile().getParentFile();
        File secondParent = second.getAbsoluteFile().getParentFile();
        if (firstParent == null || secondParent == null
                || !firstParent.getCanonicalFile().equals(secondParent.getCanonicalFile())) {
            throw new IOException("Files are in different folders");
        }
        File temp = new File(firstParent, ".mp-swap-" + System.nanoTime());
        while (temp.exists()) temp = new File(firstParent, ".mp-swap-" + System.nanoTime());
        File secondTarget = new File(secondParent, first.getName());
        File firstTarget = new File(firstParent, second.getName());
        if (!first.renameTo(temp)) throw new IOException("Could not rename " + first.getName());
        if (!second.renameTo(secondTarget)) {
            temp.renameTo(first);
            throw new IOException("Could not rename " + second.getName());
        }
        if (!temp.renameTo(firstTarget)) {
            secondTarget.renameTo(second);
            temp.renameTo(first);
            throw new IOException("Could not rename " + first.getName());
        }
    }

    /**
     * Writes a tab separated listing next to the folder's files. The file is
     * flushed and closed before it returns, so callers can refresh the pane.
     */
    public static File exportFileList(File folder, List<File> entries) throws IOException {
        return exportFileList(folder, entries, ExportFormat.TABLE);
    }

    /**
     * Writes a folder listing in either TSV table or tree-view format next to
     * the folder's files. The file is flushed and closed before it returns, so
     * callers can refresh the pane.
     */
    public static File exportFileList(File folder, List<File> entries, ExportFormat format) throws IOException {
        if (folder == null || !folder.isDirectory()) throw new IOException("Folder is not readable");
        ExportFormat fmt = format == null ? ExportFormat.TABLE : format;
        Date now = new Date();
        File target = uniqueTarget(folder, LIST_PREFIX, now);
        List<File> rows = new ArrayList<>();
        if (entries != null) {
            for (File entry : entries) {
                if (entry != null) rows.add(entry);
            }
        }
        rows.sort(Comparator
                .comparing((File f) -> !f.isDirectory())
                .thenComparing(File::getName, String.CASE_INSENSITIVE_ORDER));
        SimpleDateFormat modified = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        try (BufferedWriter out = new BufferedWriter(new OutputStreamWriter(
                new FileOutputStream(target), StandardCharsets.UTF_8))) {
            out.write("MP Manager file list\r\n");
            out.write("Folder: " + clean(folder.getAbsolutePath()) + "\r\n");
            out.write("Exported: " + modified.format(now) + "\r\n");
            if (fmt == ExportFormat.TREE) {
                out.write(clean(folder.getName().isEmpty() ? folder.getAbsolutePath() : folder.getName()) + "/\r\n");
                writeFileTree(out, rows, "");
            } else {
                out.write("Name\tType\tSize\tModified\r\n");
                for (File entry : rows) {
                    String type = entry.isDirectory() ? "Folder" : "File";
                    String size = entry.isDirectory() ? "" : String.valueOf(entry.length());
                    String date = modified.format(new Date(entry.lastModified()));
                    out.write(clean(entry.getName()) + "\t" + type + "\t" + size + "\t" + date + "\r\n");
                }
            }
        }
        return target;
    }

    /**
     * Writes the contents of a compressed archive as a TSV table or tree view.
     */
    public static File exportArchiveFileList(File archive, File outFolder, ExportFormat format) throws IOException {
        if (archive == null || !archive.isFile()) throw new IOException("Archive is not readable");
        File dir = outFolder != null ? outFolder : archive.getParentFile();
        if (dir == null || !dir.isDirectory()) throw new IOException("Folder is not readable");
        ExportFormat fmt = format == null ? ExportFormat.TABLE : format;
        List<ArchiveBrowseUtil.RawEntry> rawEntries = ArchiveBrowseUtil.listEntries(archive);
        Date now = new Date();
        String baseName = archive.getName();
        int dot = baseName.lastIndexOf('.');
        if (dot > 0) baseName = baseName.substring(0, dot);
        String prefix = LIST_PREFIX + sanitizePrefix(baseName) + "-";
        File target = uniqueTarget(dir, prefix, now);

        List<ArchiveBrowseUtil.RawEntry> sorted = new ArrayList<>();
        if (rawEntries != null) {
            for (ArchiveBrowseUtil.RawEntry entry : rawEntries) {
                if (entry != null && entry.path() != null && !entry.path().isEmpty()) {
                    sorted.add(entry);
                }
            }
        }
        sorted.sort(Comparator.comparing(ArchiveBrowseUtil.RawEntry::path, String.CASE_INSENSITIVE_ORDER));
        SimpleDateFormat modified = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        try (BufferedWriter out = new BufferedWriter(new OutputStreamWriter(
                new FileOutputStream(target), StandardCharsets.UTF_8))) {
            out.write("MP Manager archive file list\r\n");
            out.write("Archive: " + clean(archive.getAbsolutePath()) + "\r\n");
            out.write("Exported: " + modified.format(now) + "\r\n");
            if (fmt == ExportFormat.TREE) {
                TreeNode root = new TreeNode(archive.getName(), true);
                for (ArchiveBrowseUtil.RawEntry entry : sorted) {
                    insertPath(root, entry.path(), entry.isDirectory());
                }
                out.write(clean(root.name) + "\r\n");
                writeTreeNode(out, root, "");
            } else {
                out.write("Path\tType\tSize\tModified\r\n");
                for (ArchiveBrowseUtil.RawEntry entry : sorted) {
                    String type = entry.isDirectory() ? "Folder" : "File";
                    String size = entry.isDirectory() ? "" : String.valueOf(entry.size());
                    String date = entry.lastModified() > 0 ? modified.format(new Date(entry.lastModified())) : "";
                    out.write(clean(entry.path()) + "\t" + type + "\t" + size + "\t" + date + "\r\n");
                }
            }
        }
        return target;
    }

    private static File uniqueTarget(File folder, String prefix, Date now) {
        SimpleDateFormat stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US);
        String base = prefix + stamp.format(now);
        File target = new File(folder, base + ".txt");
        for (int i = 2; target.exists() && i < 10_000; i++) {
            target = new File(folder, base + "-" + i + ".txt");
        }
        return target;
    }

    private static String sanitizePrefix(String value) {
        if (value == null || value.isEmpty()) return "archive";
        String cleaned = value.replaceAll("[^a-zA-Z0-9_-]", "_");
        return cleaned.isEmpty() ? "archive" : cleaned;
    }

    private static void writeFileTree(BufferedWriter out, List<File> entries, String indent) throws IOException {
        writeFileTree(out, entries, indent, new HashSet<>());
    }

    private static void writeFileTree(BufferedWriter out, List<File> entries, String indent,
                                      Set<String> visitedDirs) throws IOException {
        for (int i = 0; i < entries.size(); i++) {
            File entry = entries.get(i);
            boolean last = i == entries.size() - 1;
            String connector = last ? "└── " : "├── ";
            boolean isDir = entry.isDirectory();
            out.write(indent + connector + clean(entry.getName()) + (isDir ? "/" : "") + "\r\n");
            if (isDir && visitedDirs.add(canonicalPath(entry))) {
                File[] children = entry.listFiles();
                if (children != null && children.length > 0) {
                    List<File> sortedChildren = new ArrayList<>();
                    for (File child : children) {
                        if (child != null) sortedChildren.add(child);
                    }
                    sortedChildren.sort(Comparator
                            .comparing((File f) -> !f.isDirectory())
                            .thenComparing(File::getName, String.CASE_INSENSITIVE_ORDER)
                            .thenComparing(File::getName));
                    writeFileTree(out, sortedChildren, indent + (last ? "    " : "│   "), visitedDirs);
                }
            }
        }
    }

    /** Resolves symlinks so a cyclic link cannot make the tree walk run forever. */
    private static String canonicalPath(File file) {
        try {
            return file.getCanonicalPath();
        } catch (IOException ignored) {
            return file.getAbsolutePath();
        }
    }

    private static final class TreeNode {
        final String name;
        boolean isDirectory;
        final Map<String, TreeNode> children = new TreeMap<>();

        TreeNode(String name, boolean isDirectory) {
            this.name = name;
            this.isDirectory = isDirectory;
        }
    }

    private static void insertPath(TreeNode root, String rawPath, boolean isDirectory) {
        String normalized = rawPath.replace('\\', '/');
        while (normalized.startsWith("/")) normalized = normalized.substring(1);
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
            isDirectory = true;
        }
        if (normalized.isEmpty()) return;
        String[] parts = normalized.split("/");
        TreeNode cur = root;
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i];
            if (part.isEmpty() || ".".equals(part)) continue;
            boolean last = i == parts.length - 1;
            boolean dirNode = !last || isDirectory;
            TreeNode next = cur.children.get(part);
            if (next == null) {
                next = new TreeNode(part, dirNode);
                cur.children.put(part, next);
            } else if (dirNode) {
                next.isDirectory = true;
            }
            cur = next;
        }
    }

    private static void writeTreeNode(BufferedWriter out, TreeNode node, String indent) throws IOException {
        List<TreeNode> ordered = new ArrayList<>(node.children.values());
        ordered.sort(Comparator
                .comparing((TreeNode n) -> !n.isDirectory)
                .thenComparing(n -> n.name, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(n -> n.name));
        for (int i = 0; i < ordered.size(); i++) {
            TreeNode child = ordered.get(i);
            boolean last = i == ordered.size() - 1;
            String connector = last ? "└── " : "├── ";
            out.write(indent + connector + clean(child.name) + (child.isDirectory ? "/" : "") + "\r\n");
            if (!child.children.isEmpty()) {
                writeTreeNode(out, child, indent + (last ? "    " : "│   "));
            }
        }
    }

    private static String clean(String value) {
        if (value == null) return "";
        return value.replace('\t', ' ').replace('\r', ' ').replace('\n', ' ');
    }
}
