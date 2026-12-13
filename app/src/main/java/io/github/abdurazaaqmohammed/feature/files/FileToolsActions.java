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
import java.util.List;
import java.util.Locale;

/** Filesystem-only helpers behind Swap file names and Export file list. */
public final class FileToolsActions {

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
        if (folder == null || !folder.isDirectory()) throw new IOException("Folder is not readable");
        SimpleDateFormat stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US);
        Date now = new Date();
        String base = LIST_PREFIX + stamp.format(now);
        File target = new File(folder, base + ".txt");
        for (int i = 2; target.exists() && i < 10_000; i++) {
            target = new File(folder, base + "-" + i + ".txt");
        }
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
            out.write("Name\tType\tSize\tModified\r\n");
            for (File entry : rows) {
                String type = entry.isDirectory() ? "Folder" : "File";
                String size = entry.isDirectory() ? "" : String.valueOf(entry.length());
                String date = modified.format(new Date(entry.lastModified()));
                out.write(clean(entry.getName()) + "\t" + type + "\t" + size + "\t" + date + "\r\n");
            }
        }
        return target;
    }

    private static String clean(String value) {
        if (value == null) return "";
        return value.replace('\t', ' ').replace('\r', ' ').replace('\n', ' ');
    }
}
