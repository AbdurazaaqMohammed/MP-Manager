package io.github.abdurazaaqmohammed.util.image;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Pure Java detector and extractor for Live Photos and Motion Photos.
 * Supports Android Motion Photo v1/v2, Samsung and vendor appended MP4 data,
 * Apple LIVP archives, and sidecar video files.
 */
public final class LivePhotoDetector {

    private static final int MAX_XMP_SCAN_BYTES = 1024 * 1024;
    private static final String XMP_OPEN = "<x:xmpmeta";
    private static final String XMP_CLOSE = "</x:xmpmeta>";
    private static final int SCAN_CHUNK = 256 * 1024;

    private static final Pattern MICRO_VIDEO_FLAG =
            Pattern.compile("GCamera:MicroVideo\\s*=\\s*\"1\"|GCamera:MotionPhoto\\s*=\\s*\"1\"");
    private static final Pattern MICRO_VIDEO_OFFSET =
            Pattern.compile("GCamera:MicroVideoOffset\\s*=\\s*\"(\\d+)\"");
    private static final Pattern ITEM_TAG =
            Pattern.compile("<(?:[A-Za-z0-9_]+:)?Item\\b([^>]*)>", Pattern.DOTALL);
    private static final Pattern ITEM_MIME =
            Pattern.compile("(?:^|\\s)(?:[A-Za-z0-9_]+:)?Mime\\s*=\\s*\"([^\"]+)\"");
    private static final Pattern ITEM_SEMANTIC =
            Pattern.compile("(?:^|\\s)(?:[A-Za-z0-9_]+:)?Semantic\\s*=\\s*\"([^\"]+)\"");
    private static final Pattern ITEM_LENGTH =
            Pattern.compile("(?:^|\\s)(?:[A-Za-z0-9_]+:)?Length\\s*=\\s*\"(\\d+)\"");

    private static final String[] SIDECAR_VIDEO_EXTS = new String[]{".mov", ".mp4", ".m4v"};
    private static final String[] SIDECAR_IMAGE_EXTS = new String[]{
            ".jpg", ".jpeg", ".png", ".webp", ".heic", ".heif", ".avif", ".avifs",
            ".tif", ".tiff", ".dng"
    };
    private static final String[] STILL_EXTS = new String[]{
            ".heic", ".heif", ".jpg", ".jpeg", ".png", ".webp", ".avif", ".tif", ".tiff"
    };
    private static final Set<String> VIDEO_BRANDS = new HashSet<>(Arrays.asList(
            "isom", "iso2", "iso3", "iso4", "iso5", "iso6", "mp41", "mp42", "avc1",
            "M4V ", "M4VH", "M4VP", "qt  ", "3gp4", "3gp5", "3gp6", "3g2a", "dash",
            "msnv", "mmp4", "f4v ", "mp71", "av01", "hev1", "hvc1"
    ));
    private static final Set<String> IMAGE_BRANDS = new HashSet<>(Arrays.asList(
            "heic", "heix", "hevc", "hevx", "mif1", "msf1", "heim", "heis", "avif",
            "avis", "avic", "jpg ", "jpeg", "png ", "webp"
    ));
    private static final byte[][] TRAILER_MARKERS = {
            {'S', 'E', 'F', 'H'}, {'S', 'E', 'M', 'F'}, {'S', 'E', 'F', 'V'}, {'S', 'E', 'F', 'S'}
    };

    public static final class Info {
        public final long videoOffset;
        public final File sidecarFile;
        public final String mime;
        public final long videoLength;
        public final String containerEntry;

        public Info(long videoOffset, File sidecarFile, String mime) {
            this(videoOffset, sidecarFile, mime, -1L, null);
        }

        public Info(long videoOffset, File sidecarFile, String mime,
                    long videoLength, String containerEntry) {
            this.videoOffset = videoOffset;
            this.sidecarFile = sidecarFile;
            this.mime = mime;
            this.videoLength = videoLength;
            this.containerEntry = containerEntry;
        }

        public boolean isEmbedded() {
            return sidecarFile == null && (videoOffset >= 0 || containerEntry != null);
        }

        public boolean isSidecar() {
            return sidecarFile != null;
        }
    }

    private LivePhotoDetector() {
    }

    /** Inspects an image file for embedded or sidecar Live Photo video. */
    public static Info detect(File imageFile) {
        if (imageFile == null || !imageFile.isFile() || !imageFile.canRead()) return null;

        Info container = detectContainer(imageFile);
        if (container != null) return container;

        Info embedded = detectEmbedded(imageFile);
        if (embedded != null) return embedded;

        return detectSidecar(imageFile);
    }

    static Info detectContainer(File imageFile) {
        boolean livp = imageFile.getName().toLowerCase(Locale.ROOT).endsWith(".livp");
        if (!livp && !isZipMagic(imageFile)) return null;
        try (ZipFile zip = new ZipFile(imageFile)) {
            String video = null;
            boolean image = false;
            String vMime = "video/mp4";
            long size = -1L;
            java.util.Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                if (e == null || e.isDirectory()) continue;
                String name = e.getName();
                if (isIgnoredZipEntry(name)) continue;
                String lower = baseName(name).toLowerCase(Locale.ROOT);
                if (video == null) {
                    for (String ext : SIDECAR_VIDEO_EXTS) {
                        if (lower.endsWith(ext)) {
                            video = name;
                            vMime = ".mov".equals(ext) ? "video/quicktime" : "video/mp4";
                            size = e.getSize();
                            break;
                        }
                    }
                }
                if (!image) {
                    for (String ext : STILL_EXTS) {
                        if (lower.endsWith(ext)) {
                            image = true;
                            break;
                        }
                    }
                }
            }
            if (video != null && (image || livp)) {
                return new Info(-2L, null, vMime, size, video);
            }
        } catch (Exception ignored) {
            return null;
        }
        return null;
    }

    static Info detectEmbedded(File imageFile) {
        long fileLen = imageFile.length();
        if (fileLen < 16) return null;

        String xmp = readXmpPacket(imageFile, fileLen);
        if (xmp != null && MICRO_VIDEO_FLAG.matcher(xmp).find()) {
            long offsetFromEnd = parseMicroVideoOffset(xmp);
            String mime = "video/mp4";
            if (offsetFromEnd <= 0) {
                long[] dirMatch = parseContainerMotionPhoto(xmp);
                if (dirMatch != null) {
                    offsetFromEnd = dirMatch[0];
                    if (dirMatch[1] == 1) mime = "video/quicktime";
                }
            }
            if (offsetFromEnd > 8 && offsetFromEnd < fileLen) {
                long startOffset = fileLen - offsetFromEnd;
                if (hasMp4FtypHeader(imageFile, startOffset)) {
                    long trailer = findTrailerStart(imageFile, startOffset, fileLen);
                    long length = trailer > startOffset
                            ? trailer - startOffset : -1L;
                    return new Info(startOffset, null, mime, length, null);
                }
            }
        }

        long[] found = findEmbeddedMp4(imageFile, fileLen);
        if (found == null) return null;
        long start = found[0];
        long trailer = findTrailerStart(imageFile, start, fileLen);
        long length = trailer > start ? trailer - start : -1L;
        return new Info(start, null, "video/mp4", length, null);
    }

    static Info detectSidecar(File imageFile) {
        File parent = imageFile.getParentFile();
        if (parent == null || !parent.isDirectory()) return null;
        String name = imageFile.getName();
        int dot = name.lastIndexOf('.');
        if (dot <= 0) return null;
        String baseName = name.substring(0, dot);
        String ext = name.substring(dot).toLowerCase(Locale.ROOT);
        boolean supported = false;
        for (String imageExt : SIDECAR_IMAGE_EXTS) {
            if (imageExt.equals(ext)) {
                supported = true;
                break;
            }
        }
        if (!supported) return null;
        File[] siblings = parent.listFiles();
        if (siblings == null) return null;
        for (File sibling : siblings) {
            if (sibling == null || !sibling.isFile()) continue;
            String sibName = sibling.getName();
            int sDot = sibName.lastIndexOf('.');
            if (sDot <= 0) continue;
            if (!sibName.substring(0, sDot).equalsIgnoreCase(baseName)) continue;
            String sibExt = sibName.substring(sDot).toLowerCase(Locale.ROOT);
            for (String candidateExt : SIDECAR_VIDEO_EXTS) {
                if (candidateExt.equals(sibExt)) {
                    String mime = ".mov".equals(sibExt) ? "video/quicktime" : "video/mp4";
                    return new Info(-1L, sibling, mime);
                }
            }
        }
        return null;
    }

    /** Copies the embedded or archived motion video into {@code outFile}. */
    public static void extractEmbeddedVideo(File imageFile, Info info, File outFile)
            throws IOException {
        if (imageFile == null || info == null || !info.isEmbedded() || outFile == null) {
            throw new IOException("Invalid embedded Live Photo metadata");
        }
        File parent = outFile.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs() && !parent.isDirectory()) {
            throw new IOException("Cannot create Live Photo cache directory");
        }
        if (info.containerEntry != null) {
            extractZipEntry(imageFile, info.containerEntry, outFile);
            return;
        }
        if (info.videoOffset < 0 || info.videoOffset >= imageFile.length()) {
            throw new IOException("Embedded video offset is past the end of the image");
        }
        long remaining = imageFile.length() - info.videoOffset;
        long toCopy = info.videoLength > 0 ? Math.min(info.videoLength, remaining) : remaining;
        try (FileInputStream in = new FileInputStream(imageFile);
             FileOutputStream out = new FileOutputStream(outFile)) {
            in.getChannel().position(info.videoOffset);
            byte[] buf = new byte[65536];
            long left = toCopy;
            while (left > 0) {
                int want = (int) Math.min(buf.length, left);
                int read = in.read(buf, 0, want);
                if (read <= 0) break;
                out.write(buf, 0, read);
                left -= read;
            }
        }
        if (toCopy <= 0) throw new IOException("Empty Live Photo video");
    }

    /**
     * Extracts the still image from an archive container such as {@code .livp}.
     * The returned file is a cached sibling inside {@code outDir}.
     */
    public static File extractStillImage(File container, File outDir) throws IOException {
        if (container == null || outDir == null) throw new IOException("Missing LIVE container");
        try (ZipFile zip = new ZipFile(container)) {
            ZipEntry chosen = null;
            java.util.Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                if (e == null || e.isDirectory() || isIgnoredZipEntry(e.getName())) continue;
                String base = baseName(e.getName()).toLowerCase(Locale.ROOT);
                for (String ext : STILL_EXTS) {
                    if (base.endsWith(ext)) {
                        chosen = e;
                        break;
                    }
                }
                if (chosen != null) break;
            }
            if (chosen == null) throw new IOException("No still image found in LIVE container");
            String base = baseName(chosen.getName());
            int dot = base.lastIndexOf('.');
            String ext = dot > 0 ? base.substring(dot) : ".img";
            if (!outDir.isDirectory() && !outDir.mkdirs() && !outDir.isDirectory()) {
                throw new IOException("Cannot create LIVE cache directory");
            }
            String key = Integer.toHexString(container.getAbsolutePath().hashCode())
                    + "_" + container.length() + "_" + container.lastModified()
                    + "_" + safeCacheToken(chosen.getName())
                    + "_" + Long.toHexString(chosen.getCrc())
                    + "_" + Long.toHexString(chosen.getSize());
            File out = new File(outDir, "still_" + key + ext.toLowerCase(Locale.ROOT));
            if (out.isFile() && out.length() > 0) return out;
            File temp = File.createTempFile("still_", ".tmp", outDir);
            try {
                extractZipEntry(container, chosen.getName(), temp);
                if (!temp.renameTo(out)) {
                    if (out.isFile() && out.length() > 0) return out;
                    if (out.exists() && !out.delete()) {
                        throw new IOException("Cannot replace LIVE cache still image");
                    }
                    if (!temp.renameTo(out)) {
                        throw new IOException("Cannot publish LIVE cache still image");
                    }
                }
                return out;
            } finally {
                if (temp.exists()) temp.delete();
            }
        } catch (java.util.zip.ZipException e) {
            throw new IOException("Invalid LIVE container", e);
        }
    }

    private static void extractZipEntry(File zipFile, String entryName, File outFile)
            throws IOException {
        try (ZipFile zip = new ZipFile(zipFile)) {
            ZipEntry entry = zip.getEntry(entryName);
            if (entry == null || entry.isDirectory()) {
                throw new IOException("LIVE entry is missing: " + entryName);
            }
            try (InputStream in = zip.getInputStream(entry);
                 FileOutputStream out = new FileOutputStream(outFile)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            }
        }
    }

    private static String readXmpPacket(File file, long fileLen) {
        int toRead = (int) Math.min(fileLen, MAX_XMP_SCAN_BYTES);
        byte[] head = new byte[toRead];
        try (FileInputStream in = new FileInputStream(file)) {
            int offset = 0;
            while (offset < toRead) {
                int n = in.read(head, offset, toRead - offset);
                if (n <= 0) break;
                offset += n;
            }
            String text = new String(head, 0, offset, StandardCharsets.ISO_8859_1);
            int from = 0;
            while (true) {
                int start = text.indexOf(XMP_OPEN, from);
                if (start < 0) break;
                int end = text.indexOf(XMP_CLOSE, start);
                int blockEnd = end < 0 ? text.length() : end + XMP_CLOSE.length();
                String block = text.substring(start, blockEnd);
                if (block.contains("GCamera:MicroVideo")
                        || block.contains("GCamera:MotionPhoto")) {
                    return block;
                }
                if (end < 0) break;
                from = blockEnd;
            }
            if (text.contains("GCamera:MicroVideo") || text.contains("GCamera:MotionPhoto")) {
                return text;
            }
            return null;
        } catch (IOException ignored) {
            return null;
        }
    }

    private static long parseMicroVideoOffset(String xmp) {
        Matcher m = MICRO_VIDEO_OFFSET.matcher(xmp);
        if (!m.find()) return -1L;
        try {
            return Long.parseLong(m.group(1));
        } catch (NumberFormatException ignored) {
            return -1L;
        }
    }

    /** Returns {lengthFromEnd, isQuickTime(0/1)} or null. */
    private static long[] parseContainerMotionPhoto(String xmp) {
        Matcher itemMatcher = ITEM_TAG.matcher(xmp);
        List<String> attrs = new ArrayList<>();
        while (itemMatcher.find()) attrs.add(itemMatcher.group(1));
        for (int i = 0; i < attrs.size(); i++) {
            String block = attrs.get(i);
            Matcher sem = ITEM_SEMANTIC.matcher(block);
            if (!sem.find() || !"MotionPhoto".equals(sem.group(1))) continue;
            Matcher mime = ITEM_MIME.matcher(block);
            if (!mime.find()) continue;
            String mimeStr = mime.group(1).toLowerCase(Locale.ROOT);
            if (!mimeStr.startsWith("video/")) continue;
            long total = 0;
            boolean valid = false;
            for (int j = i; j < attrs.size(); j++) {
                Matcher len = ITEM_LENGTH.matcher(attrs.get(j));
                if (len.find()) {
                    try {
                        total += Long.parseLong(len.group(1));
                        valid = true;
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
            if (valid && total > 0) {
                return new long[]{total, mimeStr.contains("quicktime") ? 1L : 0L};
            }
        }
        return null;
    }

    private static long[] findEmbeddedMp4(File file, long fileLen) {
        byte[] buf = new byte[SCAN_CHUNK + 16];
        long chunkStart = 0;
        long lastChecked = -1;
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            while (chunkStart < fileLen) {
                int toRead = (int) Math.min(SCAN_CHUNK + 16L, fileLen - chunkStart);
                raf.seek(chunkStart);
                raf.readFully(buf, 0, toRead);
                int maxI = toRead - 8;
                for (int i = 4; i <= maxI; i++) {
                    if (buf[i] != 'f' || buf[i + 1] != 't' || buf[i + 2] != 'y'
                            || buf[i + 3] != 'p') continue;
                    int boxStartInBuf = i - 4;
                    long boxStart = chunkStart + boxStartInBuf;
                    if (boxStart <= lastChecked || boxStart < 8) continue;
                    lastChecked = boxStart;
                    long boxSize = readBe32(buf, boxStartInBuf);
                    if (boxSize < 12 || boxSize > fileLen - boxStart) continue;
                    String brand = new String(buf, i + 4, 4, StandardCharsets.US_ASCII);
                    if (!isVideoBrand(brand)) continue;
                    return new long[]{boxStart, boxSize};
                }
                if (toRead <= 16) break;
                chunkStart += toRead - 16L;
            }
        } catch (IOException ignored) {
            return null;
        }
        return null;
    }

    private static boolean isVideoBrand(String brand) {
        if (VIDEO_BRANDS.contains(brand)) return true;
        if (IMAGE_BRANDS.contains(brand)) return false;
        for (int i = 0; i < brand.length(); i++) {
            char c = brand.charAt(i);
            if (c < 0x20 || c > 0x7E) return false;
        }
        return true;
    }

    private static long findTrailerStart(File file, long videoStart, long fileLen) {
        if (fileLen - videoStart < 16) return -1L;
        int tail = (int) Math.min(65536L, fileLen - videoStart);
        long tailStart = fileLen - tail;
        byte[] buf = new byte[tail];
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            raf.seek(tailStart);
            raf.readFully(buf);
        } catch (IOException ignored) {
            return -1L;
        }
        long earliest = -1L;
        for (byte[] marker : TRAILER_MARKERS) {
            for (int i = 0; i <= buf.length - marker.length - 4; i++) {
                boolean match = true;
                for (int j = 0; j < marker.length; j++) {
                    if (buf[i + j] != marker[j]) {
                        match = false;
                        break;
                    }
                }
                if (!match) continue;
                long pos = tailStart + i;
                if (pos <= videoStart + 8 || (earliest >= 0 && pos >= earliest)) continue;
                if (isInsideMp4Box(file, videoStart, pos, fileLen)) continue;
                earliest = pos;
            }
        }
        return earliest;
    }

    private static boolean isInsideMp4Box(File file, long videoStart, long target, long fileLen) {
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            byte[] head = new byte[16];
            long pos = videoStart;
            int boxes = 0;
            while (pos + 8 <= fileLen && pos < target && boxes++ < 100000) {
                raf.seek(pos);
                raf.readFully(head, 0, 8);
                long size = readBe32(head, 0);
                int header = 8;
                if (size == 1) {
                    if (pos + 16 > fileLen) break;
                    raf.readFully(head, 8, 8);
                    size = 0;
                    for (int i = 0; i < 8; i++) size = (size << 8) | (head[8 + i] & 0xFFL);
                    header = 16;
                } else if (size == 0) {
                    size = fileLen - pos;
                }
                if (size < header || size > fileLen - pos) break;
                if (target < pos + size) return target > pos;
                pos += size;
            }
        } catch (IOException ignored) {
        }
        return false;
    }

    private static boolean hasMp4FtypHeader(File file, long startOffset) {
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            if (startOffset + 12 > raf.length()) return false;
            raf.seek(startOffset + 4);
            byte[] box = new byte[4];
            raf.readFully(box);
            return box[0] == 'f' && box[1] == 't' && box[2] == 'y' && box[3] == 'p';
        } catch (IOException ignored) {
            return false;
        }
    }

    private static boolean isZipMagic(File file) {
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] b = new byte[4];
            int n = in.read(b);
            return n == 4 && b[0] == 'P' && b[1] == 'K' && b[2] == 3 && b[3] == 4;
        } catch (IOException ignored) {
            return false;
        }
    }

    private static String baseName(String path) {
        if (path == null) return "";
        int slash = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        return slash >= 0 ? path.substring(slash + 1) : path;
    }

    private static boolean isIgnoredZipEntry(String name) {
        if (name == null || name.isEmpty()) return true;
        String normalized = name.replace('\\', '/');
        if (normalized.startsWith("__MACOSX/") || normalized.contains("/__MACOSX/")) {
            return true;
        }
        return baseName(normalized).startsWith("._");
    }

    private static String safeCacheToken(String text) {
        String value = text == null ? "" : text;
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < value.length() && out.length() < 48; i++) {
            char c = value.charAt(i);
            boolean safe = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '.' || c == '_' || c == '-';
            out.append(safe ? c : '_');
        }
        return out + "_" + Integer.toHexString(value.hashCode());
    }

    private static long readBe32(byte[] data, int offset) {
        return ((data[offset] & 0xFFL) << 24)
                | ((data[offset + 1] & 0xFFL) << 16)
                | ((data[offset + 2] & 0xFFL) << 8)
                | (data[offset + 3] & 0xFFL);
    }
}
