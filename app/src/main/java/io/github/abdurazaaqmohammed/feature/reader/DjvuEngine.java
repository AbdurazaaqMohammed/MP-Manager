package io.github.abdurazaaqmohammed.feature.reader;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;

import com.github.axet.djvulibre.DjvuLibre;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat;

/**
 * DJVU fixed-page rendering through the optional DjVuLibre pack.
 * The axet wrapper reads through the FileChannel callbacks on this object,
 * so the document stream stays open for the engine lifetime.
 */
public final class DjvuEngine implements ReaderEngine {

    private final File file;
    private final FileInputStream stream;
    private final DjvuLibre libre;
    private final Map<Integer, DjvuLibre.Page> pageInfoCache = new HashMap<>();
    private final Map<Integer, String> textCache = new HashMap<>();
    private volatile boolean closed;

    private DjvuEngine(File file, FileInputStream stream, DjvuLibre libre) {
        this.file = file;
        this.stream = stream;
        this.libre = libre;
    }

    public static boolean isInstalled(Context context) {
        return DjvuPack.isInstalled(context);
    }

    public static DjvuEngine open(Context context, File djvu) throws Exception {
        DjvuPack.loadNative(context);
        FileInputStream stream = new FileInputStream(djvu);
        DjvuLibre libre;
        try {
            libre = new DjvuLibre(stream.getFD());
        } catch (Throwable t) {
            try { stream.close(); } catch (Exception ignored) {}
            throw t;
        }
        DjvuEngine engine = new DjvuEngine(djvu, stream, libre);
        if (engine.unitCount() <= 0) {
            engine.close();
            throw new IOException("DJVU has no pages");
        }
        return engine;
    }

    @Override public ReaderFormat format() { return ReaderFormat.DJVU; }
    @Override public String title() { return ReaderEngine.stripExtension(file.getName()); }
    @Override public int unitCount() { return closed ? 0 : libre.getPagesCount(); }

    @Override
    public List<TocEntry> toc() {
        List<TocEntry> entries = new ArrayList<>();
        try {
            DjvuLibre.Bookmark[] bookmarks = libre.getBookmarks();
            if (bookmarks != null) {
                int count = unitCount();
                for (DjvuLibre.Bookmark bookmark : bookmarks) {
                    if (bookmark == null) continue;
                    int page = ReaderSettings.clamp(bookmark.page, 0, Math.max(0, count - 1));
                    String title = bookmark.title == null || bookmark.title.isEmpty()
                            ? ("Page " + (page + 1)) : bookmark.title;
                    entries.add(new TocEntry(title, page, 0f));
                }
            }
        } catch (Exception ignored) {
        }
        if (entries.isEmpty()) {
            for (int i = 0; i < unitCount(); i++) entries.add(new TocEntry("Page " + (i + 1), i, 0f));
        }
        return entries;
    }

    @Override public File chapterFile(int unit) { return null; }

    @Override
    public String unitText(int unit) {
        if (closed) return null;
        String cached = textCache.get(unit);
        if (cached != null) return cached;
        String text = "";
        try {
            DjvuLibre.Text zone = libre.getText(unit, DjvuLibre.ZONE_WORD);
            if (zone != null && zone.text != null) {
                StringBuilder out = new StringBuilder();
                int lastTop = Integer.MIN_VALUE;
                for (int i = 0; i < zone.text.length; i++) {
                    String word = zone.text[i];
                    if (word == null || word.isEmpty()) continue;
                    int top = zone.bounds != null && i < zone.bounds.length && zone.bounds[i] != null
                            ? zone.bounds[i].top : 0;
                    if (out.length() > 0) out.append(top != lastTop ? "\n" : " ");
                    out.append(word);
                    lastTop = top;
                }
                text = out.toString();
            }
        } catch (Exception ignored) {
        }
        textCache.put(unit, text);
        return text;
    }

    private DjvuLibre.Page pageInfo(int unit) {
        DjvuLibre.Page info = pageInfoCache.get(unit);
        if (info == null) {
            info = libre.getPageInfo(unit);
            pageInfoCache.put(unit, info);
        }
        return info;
    }

    @Override
    public Bitmap renderPage(int unit, int targetWidthPx) {
        if (closed) return null;
        DjvuLibre.Page info = pageInfo(unit);
        if (info == null || info.width <= 0 || info.height <= 0) return null;
        int width = targetWidthPx > 0 ? targetWidthPx : info.width;
        int height = Math.max(1, (int) ((long) width * info.height / info.width));
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(Color.WHITE);
        libre.renderPage(bitmap, unit, 0, 0, info.width, info.height, 0, 0, width, height);
        return bitmap;
    }

    @Override
    public int[] pageAspect(int unit) {
        if (closed) return null;
        DjvuLibre.Page info = pageInfo(unit);
        return info == null ? null : new int[]{Math.max(1, info.width), Math.max(1, info.height)};
    }

    @Override
    public void close() {
        closed = true;
        try {
            libre.close();
        } catch (Exception ignored) {
        }
        try {
            stream.close();
        } catch (Exception ignored) {
        }
    }
}
