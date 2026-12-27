package io.github.abdurazaaqmohammed.data.apk.tools;

import io.github.abdurazaaqmohammed.feature.apk.flutter.DartStringsExtractor;
import io.github.abdurazaaqmohammed.domain.apk.tools.DartStringEntry;
import io.github.abdurazaaqmohammed.domain.apk.extract.OperationProgress;
import io.github.abdurazaaqmohammed.domain.apk.tools.DartStringsTool;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Dart string extraction, export, and query filter adapter. */
public final class DartStringsToolImpl implements DartStringsTool {

    public DartStringsToolImpl() {
    }

    public DartStringsToolImpl(android.content.Context context) {
    }

    @Override
    public List<DartStringEntry> extractFromLibrary(File libFile, int minLength) throws IOException {
        List<DartStringsExtractor.DartStringItem> raw = DartStringsExtractor.extractFromLibrary(libFile, minLength);
        return toDomain(raw);
    }

    @Override
    public List<DartStringEntry> extractFromApk(File apkFile, int minLength) throws IOException {
        List<DartStringsExtractor.DartStringItem> raw = DartStringsExtractor.extractFromApk(apkFile, minLength);
        return toDomain(raw);
    }

    @Override
    public List<DartStringEntry> extractFromLibrary(File libFile, int minLength,
                                                    TransferControl control,
                                                    OperationProgress progress) throws IOException {
        DartStringsExtractor.ProgressCallback cb = progress == null ? null
                : (done, total) -> progress.update(done, total);
        List<DartStringsExtractor.DartStringItem> raw =
                DartStringsExtractor.extractFromLibrary(libFile, minLength, control, cb);
        return toDomain(raw);
    }

    @Override
    public List<DartStringEntry> extractFromApk(File apkFile, int minLength,
                                                TransferControl control,
                                                OperationProgress progress) throws IOException {
        DartStringsExtractor.ProgressCallback cb = progress == null ? null
                : (done, total) -> progress.update(done, total);
        List<DartStringsExtractor.DartStringItem> raw =
                DartStringsExtractor.extractFromApk(apkFile, minLength, control, cb);
        return toDomain(raw);
    }

    @Override
    public void exportToFile(List<DartStringEntry> items, File outputFile) throws IOException {
        List<DartStringsExtractor.DartStringItem> raw = new ArrayList<>();
        if (items != null) {
            for (DartStringEntry item : items) {
                if (item != null) {
                    raw.add(new DartStringsExtractor.DartStringItem(item.text(), item.category()));
                }
            }
        }
        DartStringsExtractor.exportToFile(raw, outputFile);
    }

    @Override
    public List<DartStringEntry> filterByQuery(List<DartStringEntry> items, String query) {
        if (items == null || items.isEmpty()) return Collections.emptyList();
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<DartStringEntry> out = new ArrayList<>();
        for (DartStringEntry item : items) {
            if (item == null) continue;
            if (q.isEmpty()
                    || item.text().toLowerCase(Locale.ROOT).contains(q)
                    || item.category().toLowerCase(Locale.ROOT).contains(q)) {
                out.add(item);
            }
        }
        return Collections.unmodifiableList(out);
    }

    private static List<DartStringEntry> toDomain(List<DartStringsExtractor.DartStringItem> raw) {
        List<DartStringEntry> out = new ArrayList<>();
        if (raw != null) {
            for (DartStringsExtractor.DartStringItem item : raw) {
                if (item != null) out.add(new DartStringEntry(item.text(), item.category()));
            }
        }
        return Collections.unmodifiableList(out);
    }
}
