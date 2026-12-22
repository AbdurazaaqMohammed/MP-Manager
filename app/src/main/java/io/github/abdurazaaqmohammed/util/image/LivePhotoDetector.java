package io.github.abdurazaaqmohammed.util.image;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure Java detector and extractor for Live Photos and Motion Photos:
 * <ul>
 *     <li>Android Motion Photo v1 ({@code GCamera:MicroVideo="1"} + {@code GCamera:MicroVideoOffset})</li>
 *     <li>Android Motion Photo v2 ({@code GCamera:MotionPhoto="1"} + {@code Container:Directory} {@code Item:Semantic="MotionPhoto"} / {@code Item:Length})</li>
 *     <li>Paired sidecar Live Photo video ({@code .MOV} / {@code .MP4} sharing the image base name in the same folder)</li>
 * </ul>
 */
public final class LivePhotoDetector {

    private static final int MAX_XMP_SCAN_BYTES = 512 * 1024;
    private static final String XMP_OPEN = "<x:xmpmeta";
    private static final String XMP_CLOSE = "</x:xmpmeta>";

    private static final Pattern MICRO_VIDEO_FLAG =
            Pattern.compile("GCamera:MicroVideo\\s*=\\s*\"1\"|GCamera:MotionPhoto\\s*=\\s*\"1\"");
    private static final Pattern MICRO_VIDEO_OFFSET =
            Pattern.compile("GCamera:MicroVideoOffset\\s*=\\s*\"(\\d+)\"");
    private static final Pattern ITEM_BLOCK =
            Pattern.compile("<Container:Item\\b([^>]*)/?>|<rdf:li\\b[^>]*>\\s*<Container:Item\\b([^>]*)/?>", Pattern.DOTALL);
    private static final Pattern ITEM_MIME =
            Pattern.compile("Item:Mime\\s*=\\s*\"([^\"]+)\"");
    private static final Pattern ITEM_SEMANTIC =
            Pattern.compile("Item:Semantic\\s*=\\s*\"([^\"]+)\"");
    private static final Pattern ITEM_LENGTH =
            Pattern.compile("Item:Length\\s*=\\s*\"(\\d+)\"");

    private static final String[] SIDECAR_VIDEO_EXTS = new String[]{".mov", ".mp4", ".m4v"};

    public static final class Info {
        public final long videoOffset;
        public final File sidecarFile;
        public final String mime;

        public Info(long videoOffset, File sidecarFile, String mime) {
            this.videoOffset = videoOffset;
            this.sidecarFile = sidecarFile;
            this.mime = mime;
        }

        public boolean isEmbedded() {
            return videoOffset >= 0 && sidecarFile == null;
        }

        public boolean isSidecar() {
            return sidecarFile != null;
        }
    }

    private LivePhotoDetector() {
    }

    /**
     * Inspects {@code imageFile} for either an embedded motion video or a paired
     * sidecar video in the same directory. Returns {@code null} when {@code imageFile}
     * is a plain still image.
     */
    public static Info detect(File imageFile) {
        if (imageFile == null || !imageFile.isFile() || !imageFile.canRead()) return null;

        Info embedded = detectEmbedded(imageFile);
        if (embedded != null) return embedded;

        return detectSidecar(imageFile);
    }

    static Info detectEmbedded(File imageFile) {
        long fileLen = imageFile.length();
        if (fileLen < 16) return null;

        String xmp = readXmpPacket(imageFile, fileLen);
        if (xmp == null || !MICRO_VIDEO_FLAG.matcher(xmp).find()) return null;

        long offsetFromEnd = parseMicroVideoOffset(xmp);
        String mime = "video/mp4";

        if (offsetFromEnd <= 0) {
            long[] dirMatch = parseContainerMotionPhoto(xmp);
            if (dirMatch != null) {
                offsetFromEnd = dirMatch[0];
                if (dirMatch[1] == 1) mime = "video/quicktime";
            }
        }

        if (offsetFromEnd <= 8 || offsetFromEnd >= fileLen) return null;
        long startOffset = fileLen - offsetFromEnd;
        if (!hasMp4FtypHeader(imageFile, startOffset)) return null;

        return new Info(startOffset, null, mime);
    }

    static Info detectSidecar(File imageFile) {
        File parent = imageFile.getParentFile();
        if (parent == null || !parent.isDirectory()) return null;
        String name = imageFile.getName();
        int dot = name.lastIndexOf('.');
        if (dot <= 0) return null;
        String baseName = name.substring(0, dot);
        String ext = name.substring(dot).toLowerCase(Locale.ROOT);
        if (!".jpg".equals(ext) && !".jpeg".equals(ext)
                && !".heic".equals(ext) && !".heif".equals(ext)
                && !".avif".equals(ext)) {
            return null;
        }
        File[] siblings = parent.listFiles();
        if (siblings == null) return null;
        for (File sibling : siblings) {
            if (sibling == null || !sibling.isFile()) continue;
            String sibName = sibling.getName();
            int sDot = sibName.lastIndexOf('.');
            if (sDot <= 0) continue;
            String sibBase = sibName.substring(0, sDot);
            String sibExt = sibName.substring(sDot).toLowerCase(Locale.ROOT);
            if (!sibBase.equalsIgnoreCase(baseName)) continue;
            for (String candidateExt : SIDECAR_VIDEO_EXTS) {
                if (candidateExt.equals(sibExt)) {
                    String mime = ".mov".equals(sibExt) ? "video/quicktime" : "video/mp4";
                    return new Info(-1L, sibling, mime);
                }
            }
        }
        return null;
    }

    /**
     * Copies the embedded motion video from {@code imageFile} into {@code outFile}.
     */
    public static void extractEmbeddedVideo(File imageFile, Info info, File outFile) throws IOException {
        if (imageFile == null || info == null || !info.isEmbedded() || outFile == null) {
            throw new IOException("Invalid embedded Live Photo metadata");
        }
        File parent = outFile.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs() && !parent.isDirectory()) {
            throw new IOException("Cannot create Live Photo cache directory");
        }
        try (FileInputStream in = new FileInputStream(imageFile);
             FileOutputStream out = new FileOutputStream(outFile)) {
            long skipped = 0;
            while (skipped < info.videoOffset) {
                long n = in.skip(info.videoOffset - skipped);
                if (n <= 0) throw new IOException("Unexpected EOF seeking to embedded video");
                skipped += n;
            }
            byte[] buf = new byte[65536];
            int read;
            while ((read = in.read(buf)) != -1) {
                out.write(buf, 0, read);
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
            int start = text.indexOf(XMP_OPEN);
            if (start < 0) return null;
            int end = text.indexOf(XMP_CLOSE, start);
            if (end < 0) return text.substring(start);
            return text.substring(start, end + XMP_CLOSE.length());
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
        Matcher itemMatcher = ITEM_BLOCK.matcher(xmp);
        while (itemMatcher.find()) {
            String attrs = itemMatcher.group(1) != null ? itemMatcher.group(1) : itemMatcher.group(2);
            if (attrs == null) continue;
            Matcher sem = ITEM_SEMANTIC.matcher(attrs);
            Matcher mime = ITEM_MIME.matcher(attrs);
            Matcher len = ITEM_LENGTH.matcher(attrs);
            if (!sem.find() || !"MotionPhoto".equals(sem.group(1))) continue;
            if (!mime.find() || !len.find()) continue;
            String mimeStr = mime.group(1).toLowerCase(Locale.ROOT);
            if (!mimeStr.startsWith("video/")) continue;
            try {
                long length = Long.parseLong(len.group(1));
                long qt = mimeStr.contains("quicktime") ? 1L : 0L;
                return new long[]{length, qt};
            } catch (NumberFormatException ignored) {
            }
        }
        return null;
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
}
