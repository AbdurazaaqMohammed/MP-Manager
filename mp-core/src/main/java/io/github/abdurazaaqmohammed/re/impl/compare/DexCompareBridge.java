package io.github.abdurazaaqmohammed.re.impl.compare;

import android.content.Context;

import com.github.difflib.DiffUtils;
import com.github.difflib.patch.AbstractDelta;
import com.github.difflib.patch.Chunk;
import com.github.difflib.patch.DeltaType;
import com.github.difflib.patch.Patch;
import com.github.difflib.text.DiffRow;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.domain.compare.core.CompareProgress;
import io.github.abdurazaaqmohammed.domain.compare.core.LineDiff;
import io.github.abdurazaaqmohammed.domain.compare.core.LineIgnoreMode;
import io.github.abdurazaaqmohammed.domain.compare.dex.ComparedClass;
import io.github.abdurazaaqmohammed.domain.compare.dex.DexCompareOptions;
import io.github.abdurazaaqmohammed.domain.compare.dex.DexComparePort;
import io.github.abdurazaaqmohammed.domain.compare.dex.DexCompareSession;
import io.github.abdurazaaqmohammed.re.dex.DexCompareEngine;

/** Bridge from {@link DexComparePort} and {@link DexCompareSession} to {@link DexCompareEngine}. */
public class DexCompareBridge implements DexComparePort {

    public DexCompareBridge() {
    }

    public DexCompareBridge(Context context) {
    }

    @Override
    public DexCompareSession createSession() {
        return new DexSessionHandle(new DexCompareEngine());
    }

    @Override
    public DexCompareSession createSession(DexCompareOptions options) {
        DexCompareEngine engine = new DexCompareEngine();
        engine.setOptions(toEngineOptions(options));
        return new DexSessionHandle(engine);
    }

    @Override
    public String displayName(String type) {
        return DexCompareEngine.displayName(type);
    }

    @Override
    public String entryPathForClass(String type) {
        if (type == null) return "";
        return type.startsWith("L") && type.endsWith(";")
                ? type.substring(1, type.length() - 1)
                : type;
    }

    @Override
    public List<LineDiff> buildDiffLines(String left, String right, DexCompareOptions options,
                                         boolean arscMode, LineIgnoreMode ignoreMode,
                                         boolean matchCase) {
        final DexCompareEngine.Options engineOptions = toEngineOptions(options);
        final LineIgnoreMode mode = ignoreMode == null ? LineIgnoreMode.NONE : ignoreMode;
        List<String> oldLines = splitLines(left);
        List<String> newLines = splitLines(right);
        boolean dropBlanks = mode == LineIgnoreMode.WHITESPACE_EMPTY;
        int[] oldNumbers = new int[oldLines.size() + 1];
        int[] newNumbers = new int[newLines.size() + 1];
        List<String> oldForDiff = significantForDiff(oldLines, oldNumbers, dropBlanks, arscMode, engineOptions);
        List<String> newForDiff = significantForDiff(newLines, newNumbers, dropBlanks, arscMode, engineOptions);
        boolean applyDexOptions = !arscMode;
        List<String> oldKeys = normalizeKeys(oldForDiff, mode, matchCase, applyDexOptions, engineOptions);
        List<String> newKeys = normalizeKeys(newForDiff, mode, matchCase, applyDexOptions, engineOptions);

        // Pre-normalize once per line so Myers diff uses plain String.equals/hashCode.
        List<LineDiff> result = new ArrayList<>(Math.max(oldForDiff.size(), newForDiff.size()));
        if (oldKeys.equals(newKeys)) {
            for (int i = 0; i < oldForDiff.size(); i++) {
                result.add(new LineDiff(DiffRow.Tag.EQUAL, oldForDiff.get(i), newForDiff.get(i),
                        oldNumbers[i], newNumbers[i]));
            }
            return result;
        }
        Patch<String> patch = DiffUtils.diff(oldKeys, newKeys);
        int oldIndex = 0;
        int newIndex = 0;
        for (AbstractDelta<String> delta : patch.getDeltas()) {
            Chunk<String> src = delta.getSource();
            Chunk<String> tgt = delta.getTarget();
            int srcPos = src.getPosition();
            int tgtPos = tgt.getPosition();
            while (oldIndex < srcPos && newIndex < tgtPos) {
                result.add(new LineDiff(DiffRow.Tag.EQUAL, oldForDiff.get(oldIndex), newForDiff.get(newIndex),
                        oldNumbers[oldIndex], newNumbers[newIndex]));
                oldIndex++;
                newIndex++;
            }
            int oldCount = src.size();
            int newCount = tgt.size();
            int paired = delta.getType() == DeltaType.CHANGE ? Math.min(oldCount, newCount) : 0;
            for (int i = 0; i < paired; i++) {
                result.add(new LineDiff(DiffRow.Tag.CHANGE, oldForDiff.get(oldIndex), newForDiff.get(newIndex),
                        oldNumbers[oldIndex], newNumbers[newIndex]));
                oldIndex++;
                newIndex++;
            }
            for (int i = paired; i < oldCount; i++) {
                result.add(new LineDiff(DiffRow.Tag.DELETE, oldForDiff.get(oldIndex), "",
                        oldNumbers[oldIndex], 0));
                oldIndex++;
            }
            for (int i = paired; i < newCount; i++) {
                result.add(new LineDiff(DiffRow.Tag.INSERT, "", newForDiff.get(newIndex),
                        0, newNumbers[newIndex]));
                newIndex++;
            }
        }
        while (oldIndex < oldForDiff.size() && newIndex < newForDiff.size()) {
            result.add(new LineDiff(DiffRow.Tag.EQUAL, oldForDiff.get(oldIndex), newForDiff.get(newIndex),
                    oldNumbers[oldIndex], newNumbers[newIndex]));
            oldIndex++;
            newIndex++;
        }
        return result;
    }

    @Override
    public boolean ignorable(DexCompareOptions options, String line) {
        return toEngineOptions(options).ignorable(line);
    }

    @Override
    public String canonicalize(DexCompareOptions options, String line) {
        return toEngineOptions(options).canonicalize(line);
    }

    @Override
    public boolean smaliEqual(DexCompareOptions options, String a, String b) {
        return toEngineOptions(options).smaliEqual(a, b);
    }

    @Override
    public List<String> significantLines(DexCompareOptions options, String smali) {
        return toEngineOptions(options).significantLines(smali);
    }

    static DexCompareEngine.Options toEngineOptions(DexCompareOptions options) {
        if (options == null) return new DexCompareEngine.Options();
        return new DexCompareEngine.Options(options.ignoreDebugInfo, options.ignoreOptimizations,
                options.ignoreRegisterCount, options.ignoreNopInstructions);
    }

    private static List<String> significantForDiff(List<String> lines, int[] numbers,
                                                   boolean dropBlanks, boolean arscMode,
                                                   DexCompareEngine.Options options) {
        List<String> out = new ArrayList<>(lines.size());
        boolean applyDexOptions = !arscMode;
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (applyDexOptions && options.ignorable(line)) continue;
            if (dropBlanks && line.trim().isEmpty()) continue;
            numbers[out.size()] = i + 1;
            out.add(line);
        }
        return out;
    }

    private static List<String> normalizeKeys(List<String> lines,
                                              LineIgnoreMode ignoreMode,
                                              boolean matchCase,
                                              boolean applyDexOptions,
                                              DexCompareEngine.Options options) {
        if (ignoreMode == LineIgnoreMode.NONE && matchCase
                && !(applyDexOptions && options.ignoreOptimizations)) {
            return lines;
        }
        boolean canonicalize = applyDexOptions && options.ignoreOptimizations;
        List<String> keys = new ArrayList<>(lines.size());
        for (int i = 0; i < lines.size(); i++) {
            String key = lines.get(i);
            if (canonicalize) key = options.canonicalize(key);
            switch (ignoreMode) {
                case TRIM -> key = key.trim();
                case WHITESPACE, WHITESPACE_EMPTY -> key = stripWhitespace(key);
                default -> {
                }
            }
            if (!matchCase) key = key.toLowerCase(Locale.ROOT);
            keys.add(key);
        }
        return keys;
    }

    private static String stripWhitespace(String value) {
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (!Character.isWhitespace(c)) sb.append(c);
        }
        return sb.toString();
    }

    private static List<String> splitLines(String text) {
        if (text == null) text = "";
        List<String> lines = new ArrayList<>(Arrays.asList(text.split("\n", -1)));
        if (!lines.isEmpty() && lines.get(lines.size() - 1).isEmpty()) {
            lines.remove(lines.size() - 1);
        }
        return lines;
    }

    private static final class DexSessionHandle implements DexCompareSession {
        private final DexCompareEngine engine;

        DexSessionHandle(DexCompareEngine engine) {
            this.engine = engine;
        }

        @Override
        public void setOptions(DexCompareOptions options) {
            engine.setOptions(toEngineOptions(options));
        }

        @Override
        public DexCompareOptions getOptions() {
            DexCompareEngine.Options o = engine.getOptions();
            return new DexCompareOptions(o.ignoreDebugInfo, o.ignoreOptimizations,
                    o.ignoreRegisterCount, o.ignoreNopInstructions);
        }

        @Override
        public void loadLeft(List<File> files, File cacheDir, CompareProgress progress) throws Exception {
            engine.loadLeft(files, cacheDir, progress == null ? null : progress::onProgress);
        }

        @Override
        public void loadRight(List<File> files, File cacheDir, CompareProgress progress) throws Exception {
            engine.loadRight(files, cacheDir, progress == null ? null : progress::onProgress);
        }

        @Override
        public List<ComparedClass> computeDifferences(CompareProgress progress) throws Exception {
            List<DexCompareEngine.ComparedClass> computed =
                    engine.computeDifferences(progress == null ? null : progress::onProgress);
            List<ComparedClass> out = new ArrayList<>(computed.size());
            for (DexCompareEngine.ComparedClass item : computed) {
                out.add(new ComparedClass(item.type, ComparedClass.Status.valueOf(item.status.name())));
            }
            return out;
        }

        @Override
        public String smaliLeft(String type) throws Exception {
            return engine.smaliLeft(type);
        }

        @Override
        public String smaliRight(String type) throws Exception {
            return engine.smaliRight(type);
        }

        @Override
        public String leftText(String type) throws Exception {
            return engine.smaliLeft(type);
        }

        @Override
        public String rightText(String type) throws Exception {
            return engine.smaliRight(type);
        }

        @Override
        public boolean hasType(String type, boolean leftSide) {
            return engine.hasType(type, leftSide);
        }

        @Override
        public void close() {
            // DexCompareEngine holds in-memory maps only; releasing the handle is sufficient.
        }
    }
}
