package io.github.abdurazaaqmohammed.re.impl.compare;

import android.content.Context;

import com.github.difflib.text.DiffRow;
import com.github.difflib.text.DiffRowGenerator;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.BiPredicate;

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
        BiPredicate<String, String> equalizer = lineEqualizer(mode, matchCase, arscMode, engineOptions);
        DiffRowGenerator generator = DiffRowGenerator.create()
                .showInlineDiffs(false)
                .reportLinesUnchanged(true)
                .equalizer(equalizer)
                .build();
        List<DiffRow> rows = generator.generateDiffRows(oldForDiff, newForDiff);

        List<LineDiff> result = new ArrayList<>(rows.size());
        int oldIndex = 0;
        int newIndex = 0;
        for (DiffRow row : rows) {
            DiffRow.Tag tag = row.getTag();
            int oldNum = 0;
            int newNum = 0;
            switch (tag) {
                case EQUAL, CHANGE -> {
                    oldNum = oldNumbers[oldIndex];
                    newNum = newNumbers[newIndex];
                    oldIndex++;
                    newIndex++;
                }
                case DELETE -> {
                    oldNum = oldNumbers[oldIndex];
                    oldIndex++;
                }
                case INSERT -> {
                    newNum = newNumbers[newIndex];
                    newIndex++;
                }
            }
            result.add(new LineDiff(tag, row.getOldLine(), row.getNewLine(), oldNum, newNum));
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

    private static BiPredicate<String, String> lineEqualizer(LineIgnoreMode ignoreMode,
                                                             boolean matchCase,
                                                             boolean arscMode,
                                                             DexCompareEngine.Options options) {
        final boolean applyDexOptions = !arscMode;
        return (a, b) -> {
            if (a.equals(b)) return true;
            if (applyDexOptions && options.any()) {
                boolean ignoredA = options.ignorable(a);
                boolean ignoredB = options.ignorable(b);
                if (ignoredA || ignoredB) return ignoredA && ignoredB;
                if (options.ignoreOptimizations
                        && options.canonicalize(a).equals(options.canonicalize(b))) {
                    return true;
                }
            }
            String x = a;
            String y = b;
            switch (ignoreMode) {
                case TRIM -> {
                    x = x.trim();
                    y = y.trim();
                }
                case WHITESPACE, WHITESPACE_EMPTY -> {
                    x = stripWhitespace(x);
                    y = stripWhitespace(y);
                }
                default -> {
                }
            }
            if (!matchCase) {
                x = x.toLowerCase(Locale.ROOT);
                y = y.toLowerCase(Locale.ROOT);
            }
            return x.equals(y);
        };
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
