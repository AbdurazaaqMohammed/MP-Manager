package io.github.abdu.mcp;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;

import io.github.abdu.util.io.FileUtils;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** Write-path helpers extracted from McpZipTools. They cover legacy archive
 *  creation, archive rewrite, entry staging and stream extract. */
public final class McpZipWriteOps {

    private McpZipWriteOps() {
    }

    public static void writeNewZip(File zipPath, List<File> files, char[] password,
                             int level, boolean deflate) throws IOException {
        File parent = zipPath.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs() && !parent.isDirectory()) {
            throw new IOException("Cannot create parent directory " + parent);
        }
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zipPath))) {
            out.setLevel(level);
            for (File root : files) {
                String baseName = root.getName();
                addTreeToZip(root, baseName, out, new HashSet<>());
            }
        }
    }

    public static void addTreeToZip(File file, String entryName, ZipOutputStream out,
                              Set<String> seen) throws IOException {
        if (!seen.add(entryName)) return;
        if (file.isDirectory()) {
            if (!entryName.endsWith("/")) entryName += "/";
            out.putNextEntry(new ZipEntry(entryName));
            out.closeEntry();
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    addTreeToZip(child, entryName + child.getName(), out, seen);
                }
            }
            return;
        }
        ZipEntry entry = new ZipEntry(entryName);
        entry.setTime(file.lastModified());
        out.putNextEntry(entry);
        try (InputStream in = new FileInputStream(file)) {
            FileUtils.copyFile(in, out);
        }
        out.closeEntry();
    }

    /** Rewrites the whole archive, copying existing entries and adding (or
     *  replacing) the given files. Used where zip4j cannot run (API<26). */
    public static void rewriteZipAdding(File zipPath, List<File> filesToAdd, String baseDir) throws IOException {
        File temp = new File(zipPath.getParentFile(), zipPath.getName() + ".mcp.tmp");
        Map<String, String> additions = new LinkedHashMap<>();
        for (File f : filesToAdd) {
            String name = (baseDir == null || baseDir.isEmpty() ? ""
                    : baseDir.endsWith("/") ? baseDir : baseDir + "/") + f.getName();
            additions.put(name, f.getPath());
        }
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(temp));
             ZipFile existing = McpZipTools.zip(zipPath, null)) {
            out.setLevel(Deflater.BEST_SPEED);
            Set<String> replaced = new HashSet<>();
            if (zipPath.exists()) {
                for (FileHeader header : existing.getFileHeaders()) {
                    String name = header.getFileName();
                    if (header.isDirectory()) continue;
                    if (additions.containsKey(name)) {
                        replaced.add(name);
                        putFileEntry(out, name, new File(additions.get(name)));
                        continue;
                    }
                    putStreamEntry(out, name, existing.getInputStream(header));
                }
            }
            for (Map.Entry<String, String> add : additions.entrySet()) {
                if (!replaced.contains(add.getKey())) {
                    putFileEntry(out, add.getKey(), new File(add.getValue()));
                }
            }
        }
        if (zipPath.exists() && !zipPath.delete()) {
            throw new IOException("Could not replace archive " + zipPath);
        }
        if (!temp.renameTo(zipPath)) {
            throw new IOException("Could not move new archive into place");
        }
    }

    public static void putFileEntry(ZipOutputStream out, String name, File file)
            throws IOException {
        ZipEntry entry = new ZipEntry(name);
        entry.setTime(file.lastModified());
        out.putNextEntry(entry);
        try (InputStream in = new FileInputStream(file)) {
            FileUtils.copyFile(in, out);
        }
        out.closeEntry();
    }

    public static void putStreamEntry(ZipOutputStream out, String name, InputStream in)
            throws IOException {
        try {
            out.putNextEntry(new ZipEntry(name));
            FileUtils.copyFile(in, out);
            out.closeEntry();
        } finally {
            in.close();
        }
    }

    /** Rewrites the archive copying every existing entry and adding/replacing
     *  the entries in {@code additions} (entry name -> file). */
    public static void rewriteZipAddFiles(File zipPath, Map<String, File> additions)
            throws IOException {
        File temp = new File(zipPath.getParentFile(), zipPath.getName() + ".mcp.tmp");
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(temp));
             ZipFile existing = McpZipTools.zip(zipPath, null)) {
            out.setLevel(Deflater.BEST_SPEED);
            Set<String> replaced = new HashSet<>();
            if (zipPath.exists()) {
                for (FileHeader header : existing.getFileHeaders()) {
                    String name = header.getFileName();
                    if (header.isDirectory()) continue;
                    if (additions.containsKey(name)) {
                        replaced.add(name);
                        putFileEntry(out, name, additions.get(name));
                        continue;
                    }
                    putStreamEntry(out, name, existing.getInputStream(header));
                }
            }
            for (Map.Entry<String, File> add : additions.entrySet()) {
                if (!replaced.contains(add.getKey())) {
                    putFileEntry(out, add.getKey(), add.getValue());
                }
            }
        }
        if (zipPath.exists() && !zipPath.delete()) {
            throw new IOException("Could not replace archive " + zipPath);
        }
        if (!temp.renameTo(zipPath)) {
            throw new IOException("Could not move new archive into place");
        }
    }

    /** Streaming extract for devices where zip4j cannot extract (API<26).
     *  Supports unencrypted archives only. */
    public static int streamExtract(File zipPath, File dest, JsonArray entries) throws McpJson.McpToolException {
        Set<String> wanted = new HashSet<>();
        for (JsonElement el : entries) {
            String name = el.getAsString();
            wanted.add(name);
            wanted.add(name.startsWith("/") ? name.substring(1) : "/" + name);
        }
        if (!dest.isDirectory() && !dest.mkdirs() && !dest.isDirectory()) {
            throw new McpJson.McpToolException("Cannot create destination directory " + dest);
        }
        int count = 0;
        try (ZipInputStream in = new ZipInputStream(new FileInputStream(zipPath))) {
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                String name = entry.getName();
                if (wanted.size() > 0 && !wanted.contains(name)) continue;
                File out = new File(dest, name);
                if (entry.isDirectory()) {
                    out.mkdirs();
                    continue;
                }
                File parent = out.getParentFile();
                if (parent != null && !parent.isDirectory() && !parent.mkdirs() && !parent.isDirectory()) {
                    throw new McpJson.McpToolException("Cannot create directory " + parent);
                }
                try (FileOutputStream fos = new FileOutputStream(out)) {
                    FileUtils.copyFile(in, fos);
                }
                out.setLastModified(entry.getTime());
                count++;
            }
        } catch (IOException e) {
            throw new McpJson.McpToolException("Extract failed: " + e.getMessage());
        }
        if (wanted.size() > 0 && count < wanted.size()) {
            throw new McpJson.McpToolException("Some entries were not found in the archive (extracted " + count + ")");
        }
        return count;
    }
}