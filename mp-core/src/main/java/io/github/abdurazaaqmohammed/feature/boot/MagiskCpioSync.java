package io.github.abdurazaaqmohammed.feature.boot;

import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructStat;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.util.hash.HashUtil;

/**
 * Tracks extracted ramdisk trees and applies minimal diffs back into a CPIO
 * archive using {@code magiskboot cpio} so unmodified entries keep their exact
 * ownership, permissions, symlinks, device nodes, and SELinux contexts.
 */
final class MagiskCpioSync {

    private static final int KIND_FILE = 1;
    private static final int KIND_DIR = 2;
    private static final int KIND_SYMLINK = 3;
    private static final int CPIO_BATCH_SIZE = 32;

    private MagiskCpioSync() {
    }

    static final class NodeSnapshot {
        final int kind;
        final long size;
        final long mtime;
        final String linkTarget;
        final String digest;

        NodeSnapshot(int kind, long size, long mtime, String linkTarget, String digest) {
            this.kind = kind;
            this.size = size;
            this.mtime = mtime;
            this.linkTarget = linkTarget;
            this.digest = digest;
        }

        boolean sameAs(NodeSnapshot other) {
            if (other == null || kind != other.kind) return false;
            if (kind == KIND_DIR) return true;
            if (kind == KIND_SYMLINK) {
                return (linkTarget == null ? "" : linkTarget)
                        .equals(other.linkTarget == null ? "" : other.linkTarget);
            }
            return size == other.size && digest != null && digest.equals(other.digest);
        }
    }

    static void retainHiddenLinks(Map<String, NodeSnapshot> baseline,
                                  Map<String, NodeSnapshot> current) throws IOException {
        for (Map.Entry<String, NodeSnapshot> entry : current.entrySet()) {
            if (entry.getValue().kind == KIND_SYMLINK) {
                throw new IOException("Unexpected link in ramdisk: " + entry.getKey());
            }
        }
        for (Map.Entry<String, NodeSnapshot> entry : baseline.entrySet()) {
            if (entry.getValue().kind != KIND_SYMLINK) continue;
            String path = entry.getKey();
            int slash = path.lastIndexOf('/');
            if (slash >= 0) {
                NodeSnapshot parent = current.get(path.substring(0, slash));
                if (parent == null || parent.kind != KIND_DIR) continue;
            }
            if (current.putIfAbsent(path, entry.getValue()) != null) {
                throw new IOException("Ramdisk entry conflicts with hidden link: " + path);
            }
        }
    }

    static void syncDiff(File magiskboot, File cwd, File cpioFile, File extractDir,
                         Map<String, NodeSnapshot> baseline,
                         Map<String, NodeSnapshot> current,
                         Map<String, Integer> modes,
                         boolean preserveSymlinks,
                         BootImageEngine.EngineCallback cb) throws IOException {
        List<String> commands = new ArrayList<>();

        List<String> removed = new ArrayList<>();
        for (String path : baseline.keySet()) {
            if (!current.containsKey(path)) removed.add(path);
        }
        // Delete top-level removed folders once so we do not spawn commands per child.
        removed.sort(Comparator.comparingInt(MagiskCpioSync::depth)
                .thenComparing(Comparator.naturalOrder()));
        Set<String> removedDirs = new HashSet<>();
        for (String path : removed) {
            if (isUnderAny(path, removedDirs)) continue;
            NodeSnapshot old = baseline.get(path);
            if (!preserveSymlinks && old != null && old.kind == KIND_SYMLINK) continue;
            if (old != null && old.kind == KIND_DIR) {
                removedDirs.add(path);
                commands.add("rm -r " + quoteCpioArg(path));
            } else {
                commands.add("rm " + quoteCpioArg(path));
            }
        }

        List<String> changed = new ArrayList<>();
        for (Map.Entry<String, NodeSnapshot> entry : current.entrySet()) {
            String path = entry.getKey();
            NodeSnapshot now = entry.getValue();
            if (!preserveSymlinks && now.kind == KIND_SYMLINK) continue;
            NodeSnapshot prev = baseline.get(path);
            if (prev == null || !prev.sameAs(now)) changed.add(path);
        }
        // Create parent directories before child files and symlinks.
        changed.sort(Comparator.comparingInt(MagiskCpioSync::depth)
                .thenComparing(Comparator.naturalOrder()));
        for (String path : changed) {
            NodeSnapshot now = current.get(path);
            NodeSnapshot prev = baseline.get(path);
            if (prev != null && prev.kind != now.kind) {
                commands.add((prev.kind == KIND_DIR ? "rm -r " : "rm ") + quoteCpioArg(path));
            }
            if (now.kind == KIND_DIR) {
                if (prev == null || prev.kind != KIND_DIR) {
                    int mode = modes.containsKey(path) ? modes.get(path) : 0755;
                    commands.add("mkdir " + String.format(Locale.US, "%o", mode)
                            + " " + quoteCpioArg(path));
                }
            } else if (now.kind == KIND_SYMLINK) {
                commands.add("ln " + quoteCpioArg(now.linkTarget != null ? now.linkTarget : "")
                        + " " + quoteCpioArg(path));
            } else {
                File f = new File(extractDir, path);
                int mode = modes.containsKey(path) ? modes.get(path) : (f.canExecute() ? 0755 : 0644);
                commands.add("add " + String.format(Locale.US, "%o", mode)
                        + " " + quoteCpioArg(path)
                        + " " + quoteCpioArg(f.getAbsolutePath()));
            }
        }

        if (commands.isEmpty()) return;

        for (int offset = 0; offset < commands.size(); offset += CPIO_BATCH_SIZE) {
            MagiskBootRunner.checkInterrupted();
            int end = Math.min(commands.size(), offset + CPIO_BATCH_SIZE);
            List<String> argv = new ArrayList<>(3 + (end - offset));
            argv.add(magiskboot.getAbsolutePath());
            argv.add("cpio");
            argv.add(cpioFile.getAbsolutePath());
            argv.addAll(commands.subList(offset, end));
            MagiskBootRunner.ExecResult res = MagiskBootRunner.run(magiskboot, cwd, argv, cb);
            if (res.exitCode != MagiskBootRunner.EXIT_VALID) {
                throw new IOException("magiskboot cpio update failed (exit " + res.exitCode + "): "
                        + res.summary());
            }
        }
    }

    /** Reads exact octal permission bits from an uncompressed SVR4 070701/070702 CPIO. */
    static Map<String, Integer> readCpioModes(File cpioFile) {
        Map<String, Integer> modes = new HashMap<>();
        byte[] hdr = new byte[110];
        try (InputStream in = new FileInputStream(cpioFile)) {
            while (MagiskBootRunner.readFully(in, hdr, 0, 110) == 110) {
                String magic = new String(hdr, 0, 6, StandardCharsets.US_ASCII);
                if (!"070701".equals(magic) && !"070702".equals(magic)) break;
                int mode = (int) (Long.parseLong(new String(hdr, 14, 8, StandardCharsets.US_ASCII), 16) & 07777L);
                long fileSize = Long.parseLong(new String(hdr, 54, 8, StandardCharsets.US_ASCII), 16);
                int nameSize = (int) Long.parseLong(new String(hdr, 94, 8, StandardCharsets.US_ASCII), 16);
                if (nameSize <= 0 || nameSize > 4096) break;
                byte[] nameBytes = new byte[nameSize];
                if (MagiskBootRunner.readFully(in, nameBytes, 0, nameSize) < nameSize) break;
                int strLen = nameBytes[nameSize - 1] == 0 ? nameSize - 1 : nameSize;
                String name = new String(nameBytes, 0, strLen, StandardCharsets.UTF_8);
                skipFully(in, pad4(110 + nameSize));
                if ("TRAILER!!!".equals(name)) break;
                modes.put(normalizeEntry(name), mode);
                skipFully(in, fileSize + pad4(fileSize));
            }
        } catch (Exception ignored) {
        }
        return modes;
    }

    static Map<String, NodeSnapshot> scanDirectory(File root) throws IOException {
        try {
            if (!OsConstants.S_ISDIR(Os.lstat(root.getAbsolutePath()).st_mode)) {
                throw new IOException("Not a ramdisk directory: " + root);
            }
        } catch (ErrnoException e) {
            throw new IOException(e);
        }
        Map<String, NodeSnapshot> out = new HashMap<>();
        scanRecursive(root, "", out);
        return out;
    }

    /** Removes extracted symlink entries without following targets outside {@code root}. */
    static void stripExtractedSymlinks(File root, Map<String, NodeSnapshot> baseline) throws IOException {
        for (Map.Entry<String, NodeSnapshot> entry : baseline.entrySet()) {
            if (entry.getValue().kind != KIND_SYMLINK) continue;
            File link = new File(root, entry.getKey());
            if (!link.delete()) {
                throw new IOException("Cannot remove extracted link: " + link);
            }
        }
    }

    private static void scanRecursive(File dir, String prefix, Map<String, NodeSnapshot> out) throws IOException {
        File[] list = dir.listFiles();
        if (list == null) throw new IOException("Cannot list ramdisk directory: " + dir);
        for (File f : list) {
            MagiskBootRunner.checkInterrupted();
            String rel = prefix.isEmpty() ? f.getName() : prefix + "/" + f.getName();
            String path = f.getAbsolutePath();
            try {
                StructStat st = Os.lstat(path);
                if (OsConstants.S_ISLNK(st.st_mode)) {
                    out.put(rel, new NodeSnapshot(KIND_SYMLINK, st.st_size, st.st_mtime, Os.readlink(path), null));
                } else if (OsConstants.S_ISDIR(st.st_mode)) {
                    out.put(rel, new NodeSnapshot(KIND_DIR, 0, st.st_mtime, null, null));
                    scanRecursive(f, rel, out);
                } else if (OsConstants.S_ISREG(st.st_mode)) {
                    out.put(rel, new NodeSnapshot(KIND_FILE, st.st_size, st.st_mtime, null,
                            HashUtil.hashFile(f, "SHA-256")));
                } else {
                    throw new IOException("Unsupported ramdisk entry: " + f);
                }
            } catch (IOException e) {
                throw e;
            } catch (Exception e) {
                throw new IOException("Cannot scan ramdisk entry: " + f, e);
            }
        }
    }

    static JSONObject modesToJson(Map<String, Integer> modes) throws Exception {
        JSONObject obj = new JSONObject();
        for (Map.Entry<String, Integer> e : modes.entrySet()) obj.put(e.getKey(), e.getValue());
        return obj;
    }

    static Map<String, Integer> jsonToModes(JSONObject obj) {
        Map<String, Integer> out = new HashMap<>();
        if (obj == null) return out;
        Iterator<String> keys = obj.keys();
        while (keys.hasNext()) {
            String k = keys.next();
            out.put(k, obj.optInt(k, 0644));
        }
        return out;
    }

    static JSONObject snapshotToJson(Map<String, NodeSnapshot> snapshot) throws Exception {
        JSONObject obj = new JSONObject();
        for (Map.Entry<String, NodeSnapshot> e : snapshot.entrySet()) {
            NodeSnapshot n = e.getValue();
            JSONObject item = new JSONObject();
            item.put("k", n.kind);
            item.put("s", n.size);
            item.put("m", n.mtime);
            if (n.linkTarget != null) item.put("t", n.linkTarget);
            if (n.digest != null) item.put("sha256", n.digest);
            obj.put(e.getKey(), item);
        }
        return obj;
    }

    static Map<String, NodeSnapshot> jsonToSnapshot(JSONObject obj) {
        Map<String, NodeSnapshot> out = new HashMap<>();
        if (obj == null) return out;
        Iterator<String> keys = obj.keys();
        while (keys.hasNext()) {
            String k = keys.next();
            JSONObject item = obj.optJSONObject(k);
            if (item == null) continue;
            out.put(k, new NodeSnapshot(
                    item.optInt("k", KIND_FILE),
                    item.optLong("s", 0L),
                    item.optLong("m", 0L),
                    item.has("t") ? item.optString("t", "") : null,
                    item.optString("sha256", null)));
        }
        return out;
    }

    private static String normalizeEntry(String name) {
        String s = name;
        while (s.startsWith("./")) s = s.substring(2);
        while (s.startsWith("/")) s = s.substring(1);
        return s;
    }

    private static int depth(String path) {
        int count = 0;
        for (int i = 0; i < path.length(); i++) {
            if (path.charAt(i) == '/') count++;
        }
        return count;
    }

    private static boolean isUnderAny(String path, Set<String> dirs) {
        for (String dir : dirs) {
            if (path.startsWith(dir + "/")) return true;
        }
        return false;
    }

    private static String quoteCpioArg(String arg) {
        if (arg.isEmpty()) return "\"\"";
        boolean needsQuote = false;
        for (int i = 0; i < arg.length(); i++) {
            char c = arg.charAt(i);
            if (c == ' ' || c == '\t' || c == '"' || c == '\\' || c == '\'') {
                needsQuote = true;
                break;
            }
        }
        if (!needsQuote) return arg;
        StringBuilder sb = new StringBuilder(arg.length() + 4);
        sb.append('"');
        for (int i = 0; i < arg.length(); i++) {
            char c = arg.charAt(i);
            if (c == '"' || c == '\\') sb.append('\\');
            sb.append(c);
        }
        sb.append('"');
        return sb.toString();
    }

    private static int pad4(long len) {
        long rem = len % 4;
        return rem == 0 ? 0 : (int) (4 - rem);
    }

    private static void skipFully(InputStream in, long count) throws IOException {
        long rem = count;
        while (rem > 0) {
            long s = in.skip(rem);
            if (s <= 0) {
                if (in.read() == -1) break;
                rem--;
            } else {
                rem -= s;
            }
        }
    }
}
