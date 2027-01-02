package io.github.abdu.feature.reader.pack;

import android.content.Context;

import java.io.File;
import java.util.List;
import java.util.Map;

import io.github.abdu.domain.reader.core.ReaderEngine;
import io.github.abdu.domain.reader.pack.ProgressListener;
import io.github.abdu.domain.reader.pack.ReaderPackPort;
import io.github.abdu.domain.reader.pack.WordHitInfo;
import io.github.abdu.feature.reader.DjvuEngine;
import io.github.abdu.feature.reader.DjvuPack;
import io.github.abdu.feature.reader.MupdfPack;
import io.github.abdu.feature.reader.ReaderPackDownloader;

/**
 * Delegates reader pack installation and PDF extraction to MupdfPack, DjvuPack,
 * and DjvuEngine without duplicating their algorithms.
 */
public final class ReaderPackPortImpl implements ReaderPackPort {

    private final Context context;

    public ReaderPackPortImpl(Context context) {
        Context app = context.getApplicationContext();
        this.context = app != null ? app : context;
    }

    @Override
    public boolean isMupdfInstalled() {
        return MupdfPack.isInstalled(context);
    }

    @Override
    public boolean isDjvuInstalled() {
        return DjvuEngine.isInstalled(context);
    }

    @Override
    public void ensureMupdfInstalled(ProgressListener listener) throws Exception {
        MupdfPack.ensureInstalled(context, bridge(listener));
    }

    @Override
    public void ensureDjvuInstalled(ProgressListener listener) throws Exception {
        DjvuPack.ensureInstalled(context, bridge(listener));
    }

    @Override
    public String[] extractPdfPageTexts(File pdf) throws Exception {
        return MupdfPack.extractPageTexts(context, pdf);
    }

    @Override
    public Map<Integer, List<float[]>> extractPdfSearchQuads(File pdf, String query) throws Exception {
        return MupdfPack.extractSearchQuads(context, pdf, query);
    }

    @Override
    public List<ReaderEngine.TocEntry> pdfOutline(File pdf) throws Exception {
        return MupdfPack.pdfOutline(context, pdf);
    }

    @Override
    public WordHitInfo wordAtPdfPoint(File pdf, int pageIndex, float px, float py) throws Exception {
        MupdfPack.WordHit hit = MupdfPack.wordAtPoint(context, pdf, pageIndex, px, py);
        return hit == null ? null : new WordHitInfo(hit.text, hit.rect);
    }

    private static ReaderPackDownloader.Progress bridge(ProgressListener listener) {
        return listener == null ? null : listener::onProgress;
    }
}
