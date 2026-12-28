package io.github.abdurazaaqmohammed.feature.reader;

import android.content.Context;
import android.os.Build;

import com.artifex.mupdf.fitz.Document;
import com.artifex.mupdf.fitz.LinkDestination;
import com.artifex.mupdf.fitz.Outline;
import com.artifex.mupdf.fitz.Page;
import com.artifex.mupdf.fitz.Rect;
import com.artifex.mupdf.fitz.StructuredText;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;

/**
 * Optional MuPDF engine pack (AGPL-3.0), following the Rive/Database pattern:
 * the fitz Java bindings (97 KiB) ship in the APK, but the roughly 8-11 MiB
 * per-ABI native library does not. On first DJVU open, or first PDF text
 * search/read-aloud, the user consents to downloading the pinned fitz AAR;
 * only {@code libmupdf_java.so} for the device ABI is kept, the AAR-level
 * SHA-256 pin transitively verifies it, and it is loaded by absolute path
 * before any fitz class is touched (their static loadLibrary then finds
 * the already-loaded library).
 */
public final class MupdfPack {

    public static final String VERSION = "1.28.5";
    public static final String URL = "https://maven.ghostscript.com/com/artifex/mupdf/fitz/"
            + VERSION + "/fitz-" + VERSION + ".aar";
    public static final long AAR_SIZE = 21_636_412L;
    public static final String AAR_SHA256 =
            "e6887a242882cdd2dce062430bb46b6727513e3eb94e222255cc1a37db7a7d8e";
    public static final String PACK_NAME = "mupdf-" + VERSION;
    public static final String LIB_NAME = "libmupdf_java.so";

    private static boolean nativeLoaded;

    private MupdfPack() {}

    public static String primaryAbi() {
        String[] abis = Build.SUPPORTED_ABIS;
        return abis != null && abis.length > 0 ? abis[0] : null;
    }

    public static File libraryFile(Context context) {
        return new File(new File(ReaderPackDownloader.packsDir(context), PACK_NAME), LIB_NAME);
    }

    public static boolean isInstalled(Context context) {
        File lib = libraryFile(context);
        return lib.isFile() && lib.length() > 0;
    }

    /** Download + extract the ABI library. Runs the network on the caller thread. */
    public static void ensureInstalled(Context context, ReaderPackDownloader.Progress progress)
            throws Exception {
        String abi = primaryAbi();
        if (abi == null) throw new java.io.IOException("Unsupported ABI");
        File aar = ReaderPackDownloader.downloadAar(context, URL, AAR_SIZE, AAR_SHA256,
                PACK_NAME, progress);
        File dir = new File(ReaderPackDownloader.packsDir(context), PACK_NAME);
        if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) {
            aar.delete();
            throw new java.io.IOException("Cannot create MuPDF pack dir");
        }
        File lib = libraryFile(context);
        File tmp = new File(dir, LIB_NAME + ".part");
        tmp.delete();
        if (!ReaderPackDownloader.extractEntry(aar, "jni/" + abi + "/" + LIB_NAME, tmp)) {
            aar.delete();
            throw new java.io.IOException("MuPDF pack has no " + abi + " library");
        }
        lib.delete();
        if (!tmp.renameTo(lib)) {
            tmp.delete();
            aar.delete();
            throw new java.io.IOException("Cannot publish MuPDF library");
        }
        try {
            lib.setReadable(true, false);
            lib.setWritable(false, false);
        } catch (Exception ignored) {
        }
        aar.delete();
    }

    /** Load the downloaded library by absolute path exactly once per process. */
    public static synchronized void loadNative(Context context) {
        if (nativeLoaded) return;
        // Bundled, fast path first (same order as RiveRuntimeLibs).
        try {
            System.loadLibrary("c++_shared");
        } catch (Throwable ignored) {
        }
        File lib = libraryFile(context);
        System.load(lib.getAbsolutePath());
        nativeLoaded = true;
    }

    /** Per-page plain text of a PDF through MuPDF structured text. */
    public static String[] extractPageTexts(Context context, File pdf) throws Exception {
        loadNative(context);
        Document document = Document.openDocument(pdf.getAbsolutePath());
        try {
            int pages = document.countPages();
            String[] texts = new String[pages];
            for (int i = 0; i < pages; i++) {
                Page page = document.loadPage(i);
                try {
                    StructuredText structured = page.toStructuredText();
                    try {
                        texts[i] = structured.asText();
                    } finally {
                        structured.destroy();
                    }
                } finally {
                    page.destroy();
                }
            }
            return texts;
        } finally {
            document.destroy();
        }
    }

    /**
     * Search-match rectangles per page, in PDF points (page-local, top-left
     * origin). Pages without a match are absent from the map.
     *
     * <p>Implemented over structured-text char quads instead of the native
     * {@code StructuredText.search}: the fitz 1.28.5 JNI search aborts the
     * process on Android (invalid JNI transition-frame reference in its
     * CallObjectMethod while building Quad arrays, reproduced on device).
     * Char rects come from {@code getBlocks()}, matched here in Java.</p>
     */
    public static Map<Integer, List<float[]>> extractSearchQuads(Context context, File pdf, String query)
            throws Exception {
        Map<Integer, List<float[]>> result = new HashMap<>();
        String needle = query == null ? "" : query.trim().toLowerCase(java.util.Locale.ROOT);
        if (needle.isEmpty()) return result;
        loadNative(context);
        Document document = Document.openDocument(pdf.getAbsolutePath());
        try {
            int pages = document.countPages();
            for (int i = 0; i < pages; i++) {
                Page page = document.loadPage(i);
                try {
                    StructuredText structured = page.toStructuredText();
                    try {
                        List<float[]> rects = searchQuadsInBlocks(structured.getBlocks(), needle);
                        if (!rects.isEmpty()) result.put(i, rects);
                    } finally {
                        structured.destroy();
                    }
                } finally {
                    page.destroy();
                }
            }
            return result;
        } finally {
            document.destroy();
        }
    }

    private static List<float[]> searchQuadsInBlocks(StructuredText.TextBlock[] blocks, String needle) {
        List<float[]> result = new ArrayList<>();
        if (blocks == null) return result;
        StringBuilder text = new StringBuilder();
        // Per-char rects aligned with text; null entries are inserted separators.
        List<float[]> charRects = new ArrayList<>();
        List<Integer> charLine = new ArrayList<>();
        int lineIndex = 0;
        for (StructuredText.TextBlock block : blocks) {
            if (block == null || block.lines == null) continue;
            for (StructuredText.TextLine line : block.lines) {
                if (line == null || line.chars == null) continue;
                if (text.length() > 0) {
                    text.append('\n');
                    charRects.add(null);
                    charLine.add(-1);
                }
                float previousRight = Float.NaN;
                float previousTop = 0f;
                for (StructuredText.TextChar ch : line.chars) {
                    if (ch == null || ch.c <= 0) continue;
                    Rect rect = ch.quad == null ? null : ch.quad.toRect();
                    // Synthetic space for a visible word gap not present as a char.
                    if (!Float.isNaN(previousRight) && rect != null
                            && Math.abs(rect.y0 - previousTop) < 1f
                            && rect.x0 - previousRight > 2f
                            && text.length() > 0 && text.charAt(text.length() - 1) != ' ') {
                        text.append(' ');
                        charRects.add(new float[]{previousRight, rect.y0, rect.x0, rect.y1});
                        charLine.add(lineIndex);
                    }
                    text.appendCodePoint(ch.c);
                    charRects.add(rect == null ? null
                            : new float[]{rect.x0, rect.y0, rect.x1, rect.y1});
                    charLine.add(lineIndex);
                    if (rect != null) {
                        previousRight = rect.x1;
                        previousTop = rect.y0;
                    }
                }
                lineIndex++;
            }
        }
        String haystack = text.toString().toLowerCase(java.util.Locale.ROOT);
        int from = 0;
        while (true) {
            int match = haystack.indexOf(needle, from);
            if (match < 0) break;
            // One rect per line segment of the match.
            int segmentLine = Integer.MIN_VALUE;
            float minX = 0, minY = 0, maxX = 0, maxY = 0;
            boolean open = false;
            for (int i = match; i < match + needle.length() && i < charRects.size(); i++) {
                float[] rect = charRects.get(i);
                int line = charLine.get(i);
                if (rect == null || line < 0) {
                    if (open) {
                        result.add(new float[]{minX, minY, maxX, maxY});
                        open = false;
                    }
                    continue;
                }
                if (!open || line != segmentLine) {
                    if (open) result.add(new float[]{minX, minY, maxX, maxY});
                    segmentLine = line;
                    minX = rect[0];
                    minY = rect[1];
                    maxX = rect[2];
                    maxY = rect[3];
                    open = true;
                } else {
                    minX = Math.min(minX, rect[0]);
                    minY = Math.min(minY, rect[1]);
                    maxX = Math.max(maxX, rect[2]);
                    maxY = Math.max(maxY, rect[3]);
                }
            }
            if (open) result.add(new float[]{minX, minY, maxX, maxY});
            from = match + Math.max(1, needle.length());
        }
        return result;
    }

    /** One word hit by point: its text and page-point rect {x0,y0,x1,y1}. */
    public static final class WordHit {
        public final String text;
        public final float[] rect;

        WordHit(String text, float[] rect) {
            this.text = text;
            this.rect = rect;
        }
    }

    /**
     * Word at a page point (PDF points, top-left origin), from structured
     * text char quads. Returns the containing word, else the nearest word
     * within tolerance, else null.
     */
    public static WordHit wordAtPoint(Context context, File pdf, int pageIndex, float px, float py)
            throws Exception {
        loadNative(context);
        Document document = Document.openDocument(pdf.getAbsolutePath());
        try {
            if (pageIndex < 0 || pageIndex >= document.countPages()) return null;
            Page page = document.loadPage(pageIndex);
            try {
                StructuredText structured = page.toStructuredText();
                try {
                    return hitTestWord(structured.getBlocks(), px, py);
                } finally {
                    structured.destroy();
                }
            } finally {
                page.destroy();
            }
        } finally {
            document.destroy();
        }
    }

    private static WordHit hitTestWord(StructuredText.TextBlock[] blocks, float px, float py) {
        if (blocks == null) return null;
        WordHit nearest = null;
        float nearestDistance = Float.MAX_VALUE;
        for (StructuredText.TextBlock block : blocks) {
            if (block == null || block.lines == null) continue;
            for (StructuredText.TextLine line : block.lines) {
                if (line == null || line.chars == null) continue;
                StringBuilder word = new StringBuilder();
                float minX = 0, minY = 0, maxX = 0, maxY = 0;
                float previousRight = Float.NaN;
                float previousTop = 0f;
                java.util.List<WordHit> lineWords = new ArrayList<>();
                for (StructuredText.TextChar ch : line.chars) {
                    if (ch == null || ch.c <= 0) continue;
                    Rect rect = ch.quad == null ? null : ch.quad.toRect();
                    boolean whitespace = ch.isWhitespace()
                            || Character.isWhitespace(ch.c);
                    boolean gapSplit = word.length() > 0 && rect != null
                            && !Float.isNaN(previousRight)
                            && Math.abs(rect.y0 - previousTop) < 1f
                            && rect.x0 - previousRight > Math.max(2f, (rect.y1 - rect.y0) * 0.35f);
                    if (whitespace || gapSplit) {
                        if (word.length() > 0) {
                            lineWords.add(new WordHit(word.toString(),
                                    new float[]{minX, minY, maxX, maxY}));
                            word.setLength(0);
                        }
                        if (whitespace) {
                            previousRight = Float.NaN;
                            continue;
                        }
                    }
                    word.appendCodePoint(ch.c);
                    if (rect != null) {
                        if (word.length() == Character.charCount(ch.c)) {
                            minX = rect.x0;
                            minY = rect.y0;
                            maxX = rect.x1;
                            maxY = rect.y1;
                        } else {
                            minX = Math.min(minX, rect.x0);
                            minY = Math.min(minY, rect.y0);
                            maxX = Math.max(maxX, rect.x1);
                            maxY = Math.max(maxY, rect.y1);
                        }
                        previousRight = rect.x1;
                        previousTop = rect.y0;
                    }
                }
                if (word.length() > 0) {
                    lineWords.add(new WordHit(word.toString(),
                            new float[]{minX, minY, maxX, maxY}));
                }
                for (WordHit candidate : lineWords) {
                    float[] r = candidate.rect;
                    float tolY = Math.max(4f, (r[3] - r[1]) * 0.35f);
                    if (px >= r[0] - 3f && px <= r[2] + 3f
                            && py >= r[1] - tolY && py <= r[3] + tolY) {
                        return candidate;
                    }
                    float dx = px < r[0] ? r[0] - px : px > r[2] ? px - r[2] : 0f;
                    float dy = py < r[1] ? r[1] - py : py > r[3] ? py - r[3] : 0f;
                    float distance = (float) Math.hypot(dx, dy);
                    if (distance < nearestDistance) {
                        nearestDistance = distance;
                        nearest = candidate;
                    }
                }
            }
        }
        return nearestDistance <= 36f ? nearest : null;
    }

    /** Flattened PDF outline with resolved page numbers, for the contents dialog. */
    public static List<ReaderEngine.TocEntry> pdfOutline(Context context, File pdf) throws Exception {
        loadNative(context);
        Document document = Document.openDocument(pdf.getAbsolutePath());
        try {
            Outline[] outline = document.loadOutline();
            List<ReaderEngine.TocEntry> entries = new ArrayList<>();
            if (outline != null) flattenOutline(document, outline, entries, 0);
            return entries;
        } finally {
            document.destroy();
        }
    }

    private static void flattenOutline(Document document, Outline[] items,
                                       List<ReaderEngine.TocEntry> out, int depth) {
        if (items == null || depth > 8) return;
        for (Outline item : items) {
            if (item == null) continue;
            int page = -1;
            try {
                LinkDestination dest = document.resolveLinkDestination(item);
                if (dest != null) page = dest.page;
            } catch (Exception ignored) {
            }
            String title = item.title == null || item.title.isEmpty()
                    ? ("Page " + (page + 1)) : item.title;
            if (page >= 0) out.add(new ReaderEngine.TocEntry(title, page, 0f));
            flattenOutline(document, item.down, out, depth + 1);
        }
    }
}
