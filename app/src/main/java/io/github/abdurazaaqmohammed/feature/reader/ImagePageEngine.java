package io.github.abdurazaaqmohammed.feature.reader;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat;
import io.github.abdurazaaqmohammed.util.image.ImageContainerNormalizer;

/** Fixed-page comic engine: CBZ (ZIP) and CBR (RAR via the bundled junrar). */
public final class ImagePageEngine implements ReaderEngine {

    private final ReaderFormat format;
    private final String title;
    private final File sessionDir;
    private final List<File> pages = new ArrayList<>();
    private final List<int[]> aspects = new ArrayList<>();

    private ImagePageEngine(ReaderFormat format, String title, File sessionDir) {
        this.format = format;
        this.title = title;
        this.sessionDir = sessionDir;
    }

    public static ImagePageEngine open(File book, File cacheRoot) throws Exception {
        if (!cacheRoot.isDirectory() && !cacheRoot.mkdirs() && !cacheRoot.isDirectory()) {
            throw new java.io.IOException("Cannot create reader cache");
        }
        File dir = new File(cacheRoot, "images-" + System.nanoTime());
        if (!dir.mkdir()) throw new java.io.IOException("Cannot create reader session");
        ReaderFormat format = ReaderFormat.detect(book);
        if (format == null) format = ReaderFormat.CBZ;
        ImagePageEngine engine = new ImagePageEngine(format, ReaderEngine.stripExtension(book.getName()), dir);
        boolean ok = false;
        try {
            if (format == ReaderFormat.CBR) engine.loadCbr(book);
            else engine.loadCbz(book);
            if (engine.pages.isEmpty()) throw new java.io.IOException("COMIC_BOOK_EMPTY");
            Collections.sort(engine.pages, Comparator.comparing(File::getName));
            engine.probeAspects();
            ok = true;
            return engine;
        } finally {
            if (!ok) ReaderStore.deleteTree(dir);
        }
    }

    private void loadCbz(File book) throws Exception {
        ZipFile zip = new ZipFile(book);
        try {
            List<ZipEntry> images = new ArrayList<>();
            java.util.Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (!entry.isDirectory() && isImageName(entry.getName())) images.add(entry);
            }
            images.sort(Comparator.comparing(ZipEntry::getName, ImagePageEngine::naturalCompare));
            int index = 0;
            for (ZipEntry entry : images) {
                String ext = extensionOf(entry.getName());
                File out = new File(sessionDir, String.format(Locale.ROOT, "page-%04d.%s", index++, ext));
                try (InputStream in = zip.getInputStream(entry); OutputStream os = new FileOutputStream(out)) {
                    copy(in, os);
                }
                pages.add(out);
            }
        } finally {
            zip.close();
        }
    }

    /** Numeric-aware name compare so page2 sorts before page10. */
    static int naturalCompare(String a, String b) {
        // Compare digit runs in order when both names have the same run count.
        java.util.List<String> ra = digitRuns(a);
        java.util.List<String> rb = digitRuns(b);
        if (ra.size() == rb.size() && !ra.isEmpty()) {
            for (int i = 0; i < ra.size(); i++) {
                int cmp = compareDigits(ra.get(i), rb.get(i));
                if (cmp != 0) return cmp;
            }
        }
        return a.compareTo(b);
    }

    private static List<String> digitRuns(String value) {
        List<String> runs = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isDigit(c)) current.append(c);
            else if (current.length() > 0) { runs.add(current.toString()); current.setLength(0); }
        }
        if (current.length() > 0) runs.add(current.toString());
        return runs;
    }

    private static int compareDigits(String a, String b) {
        String ta = a.replaceFirst("^0+", "");
        String tb = b.replaceFirst("^0+", "");
        if (ta.length() != tb.length()) return Integer.compare(ta.length(), tb.length());
        return ta.compareTo(tb);
    }

    private void loadCbr(File book) throws Exception {
        com.github.junrar.Archive rar = new com.github.junrar.Archive(
                new com.github.junrar.volume.FileVolumeManager(book), null, null);
        try {
            List<com.github.junrar.rarfile.FileHeader> images = new ArrayList<>();
            for (com.github.junrar.rarfile.FileHeader header : rar.getFileHeaders()) {
                if (!header.isDirectory() && isImageName(header.getFileName())) images.add(header);
            }
            images.sort(Comparator.comparing(com.github.junrar.rarfile.FileHeader::getFileName,
                    ImagePageEngine::naturalCompare));
            int index = 0;
            for (com.github.junrar.rarfile.FileHeader header : images) {
                String ext = extensionOf(header.getFileName());
                File out = new File(sessionDir, String.format(Locale.ROOT, "page-%04d.%s", index++, ext));
                try (OutputStream os = new FileOutputStream(out)) {
                    rar.extractFile(header, os);
                }
                pages.add(out);
            }
        } finally {
            try { rar.close(); } catch (Exception ignored) {}
        }
    }

    private void probeAspects() {
        for (File page : pages) {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(page.getAbsolutePath(), options);
            if (options.outWidth <= 0 || options.outHeight <= 0) {
                byte[] repaired = readRepairedBytes(page);
                if (repaired != null) {
                    BitmapFactory.decodeByteArray(repaired, 0, repaired.length, options);
                }
            }
            int w = options.outWidth > 0 ? options.outWidth : 1;
            int h = options.outHeight > 0 ? options.outHeight : 1;
            aspects.add(new int[]{w, h});
        }
    }

    private static byte[] readRepairedBytes(File file) {
        if (file == null || !file.isFile() || file.length() <= 0
                || file.length() > 64L * 1024 * 1024) return null;
        byte[] data = new byte[(int) file.length()];
        try (java.io.FileInputStream in = new java.io.FileInputStream(file)) {
            int offset = 0;
            while (offset < data.length) {
                int n = in.read(data, offset, data.length - offset);
                if (n <= 0) break;
                offset += n;
            }
            if (offset != data.length) return null;
        } catch (java.io.IOException e) {
            return null;
        }
        if (!ImageContainerNormalizer.isWebP(data)) return null;
        byte[] normalized = ImageContainerNormalizer.normalize(data);
        byte[] stripped = ImageContainerNormalizer.stripMetadata(normalized);
        return stripped != normalized ? stripped : normalized;
    }

    private static void copy(InputStream in, OutputStream out) throws java.io.IOException {
        byte[] buffer = new byte[16 * 1024];
        int read;
        while ((read = in.read(buffer)) > 0) out.write(buffer, 0, read);
    }

    private static String extensionOf(String name) {
        int dot = name.lastIndexOf('.');
        String ext = dot >= 0 ? name.substring(dot + 1).toLowerCase(Locale.ROOT) : "jpg";
        return ext.isEmpty() ? "jpg" : ext;
    }

    private static boolean isImageName(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png")
                || lower.endsWith(".gif") || lower.endsWith(".webp") || lower.endsWith(".bmp")
                || lower.endsWith(".avif");
    }

    @Override public ReaderFormat format() { return format; }
    @Override public String title() { return title; }
    @Override public int unitCount() { return pages.size(); }

    @Override
    public List<TocEntry> toc() {
        List<TocEntry> entries = new ArrayList<>();
        for (int i = 0; i < pages.size(); i++) entries.add(new TocEntry("Page " + (i + 1), i, 0f));
        return entries;
    }

    @Override public File chapterFile(int unit) { return null; }
    @Override public String unitText(int unit) { return null; }

    @Override
    public Bitmap renderPage(int unit, int targetWidthPx) {
        if (unit < 0 || unit >= pages.size()) return null;
        File file = pages.get(unit);
        BitmapFactory.Options options = new BitmapFactory.Options();
        if (targetWidthPx > 0) {
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), options);
            if (options.outWidth <= 0) {
                byte[] repaired = readRepairedBytes(file);
                if (repaired != null) {
                    BitmapFactory.decodeByteArray(repaired, 0, repaired.length, options);
                }
            }
            int sample = 1;
            int width = options.outWidth;
            while (width / (sample * 2) >= targetWidthPx && sample < 32) sample *= 2;
            options.inSampleSize = sample;
            options.inJustDecodeBounds = false;
        }
        Bitmap decoded = BitmapFactory.decodeFile(file.getAbsolutePath(), options);
        if (decoded != null) return decoded;
        byte[] repaired = readRepairedBytes(file);
        return repaired == null ? null
                : BitmapFactory.decodeByteArray(repaired, 0, repaired.length, options);
    }

    @Override
    public int[] pageAspect(int unit) {
        return unit >= 0 && unit < aspects.size() ? aspects.get(unit) : null;
    }

    @Override
    public void close() {
        ReaderStore.deleteTree(sessionDir);
    }
}
