package io.github.abdurazaaqmohammed.domain.compare.rules;

import java.io.File;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.compare.core.LineDiff;
import io.github.abdurazaaqmohammed.domain.compare.core.LineFilterMode;
import io.github.abdurazaaqmohammed.domain.compare.core.LineIgnoreMode;
import io.github.abdurazaaqmohammed.domain.compare.hex.HexRun;
import io.github.abdurazaaqmohammed.domain.compare.zip.ZipDiffItem;
import io.github.abdurazaaqmohammed.domain.compare.zip.ZipFilterMode;

/** Pure comparison formatting, filtering, navigation, and routing rules. */
public interface CompareRules {

    static CompareRules defaultInstance() {
        return new CompareRulesImpl();
    }

    String displayName(String type);

    String entryPathForClass(String type);

    String sanitizeFileName(String name);

    String suggestedTextDiffName(String name1, String name2);

    String suggestedMtcrName(boolean arscMode);

    String exportPreferenceKey(boolean arscMode);

    File exportCacheDir(File appCacheDir, boolean arscMode);

    String pendingExportFileName();

    LineIgnoreMode parseLineIgnoreMode(String name, LineIgnoreMode fallback);

    LineFilterMode parseLineFilterMode(String name, LineFilterMode fallback);

    long parseHexOffset(String raw);

    int hexOffsetWidth(long leftSize, long rightSize);

    long hexRowCount(HexRun run);

    /** Returns filtered row indices, or null when the count exceeds maxRows. */
    int[] buildHexFilteredRows(List<HexRun> runs, int maxRows);

    long hexRowForOffset(List<HexRun> runs, boolean leftSide, long offset);

    long nextHexDiffRow(List<HexRun> runs, long topRow);

    long prevHexDiffRow(List<HexRun> runs, long topRow);

    List<ZipDiffItem> filterZipItems(List<ZipDiffItem> all, ZipFilterMode mode, String query);

    ZipEntryTarget routeForZipEntry(String fileName);

    boolean looksBinaryBytes(byte[] buffer, int length);

    String buildDiffPlainText(List<LineDiff> lines);

    String joinNames(List<String> names);

    String joinFileNames(List<File> files);

    String shortText(String text);
}
