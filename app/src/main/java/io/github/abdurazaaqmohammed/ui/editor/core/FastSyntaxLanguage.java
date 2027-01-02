package io.github.abdurazaaqmohammed.ui.editor.core;

import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.abdurazaaqmohammed.domain.editor.fastsyntax.FastIndentBlocks;
import io.github.abdurazaaqmohammed.domain.editor.fastsyntax.FastSyntaxScanner;
import io.github.abdurazaaqmohammed.domain.editor.fastsyntax.FastSyntaxSpec;
import io.github.abdurazaaqmohammed.domain.editor.fastsyntax.FastSyntaxStyle;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.rosemoe.sora.lang.EmptyLanguage;
import io.github.rosemoe.sora.lang.analysis.AnalyzeManager;
import io.github.rosemoe.sora.lang.analysis.SequenceUpdateRange;
import io.github.rosemoe.sora.lang.analysis.StyleReceiver;
import io.github.rosemoe.sora.lang.styling.CodeBlock;
import io.github.rosemoe.sora.lang.styling.MappedSpans;
import io.github.rosemoe.sora.lang.styling.Span;
import io.github.rosemoe.sora.lang.styling.SpanFactory;
import io.github.rosemoe.sora.lang.styling.Spans;
import io.github.rosemoe.sora.lang.styling.Styles;
import io.github.rosemoe.sora.lang.styling.TextStyle;
import io.github.rosemoe.sora.text.CharPosition;
import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.text.ContentLine;
import io.github.rosemoe.sora.text.ContentReference;
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme;

/**
 * Fast single-pass O(n) {@link io.github.rosemoe.sora.lang.Language} backed by
 * compact JSON specifications. Runs off the UI thread with generation cancellation
 * and applies incremental single-line edits without rescanning large documents.
 */
public final class FastSyntaxLanguage extends EmptyLanguage {

    /**
     * Ultra-long single lines cap span emissions so the editor renderer stays
     * responsive and avoids runaway span recycling allocations.
     */
    private static final int ULTRA_LONG_LINE_CHARS = 32_768;
    private static final int ULTRA_LONG_LINE_MAX_SPANS = 2_048;
    private static final int NORMAL_LINE_MAX_SPANS = 4_096;
    private static final int CUSTOM_COLOR_ID_BASE = 500200;

    private final FastSyntaxSpec spec;
    private final FastAnalyzeManager manager;
    private final boolean braceIndent;
    private final boolean colonIndent;

    public FastSyntaxLanguage(@NonNull FastSyntaxSpec spec) {
        this.spec = spec;
        this.braceIndent = spec.braceIndent;
        this.colonIndent = spec.colonIndent;
        this.manager = new FastAnalyzeManager(spec);
    }

    @NonNull
    public FastSyntaxSpec getSpec() {
        return spec;
    }

    /** Updates tab expansion width used when computing vertical indent guide columns. */
    public void setTabSize(int tabSize) {
        manager.setTabSize(tabSize);
    }

    /** Attaches indent-count {@link CodeBlock}s so vertical indent guides match in fast and MTSX languages. */
    static void applyIndentBlocks(@NonNull Styles styles, @NonNull List<FastIndentBlocks.Block> indentBlocks) {
        if (indentBlocks.isEmpty()) return;
        styles.setIndentCountMode(true);
        for (FastIndentBlocks.Block b : indentBlocks) {
            CodeBlock cb = new CodeBlock();
            cb.startLine = b.startLine;
            cb.startColumn = b.startColumn;
            cb.endLine = b.endLine;
            cb.endColumn = b.endColumn;
            cb.toBottomOfEndLine = b.toBottomOfEndLine;
            styles.addCodeBlock(cb);
        }
        styles.finishBuilding();
    }

    /** Applies any spec-level accent colors onto the active scheme without breaking themes. */
    public void applySpecColors(@Nullable EditorColorScheme scheme, boolean dark) {
        if (scheme == null || spec.styleOverrides.length == 0) return;
        for (FastSyntaxSpec.StyleOverride ov : spec.styleOverrides) {
            int colorId = CUSTOM_COLOR_ID_BASE + ov.styleId;
            int fg = dark ? ov.nightFg : ov.dayFg;
            if (fg != 0) {
                scheme.setColor(colorId, fg);
            }
        }
    }

    @NonNull
    @Override
    public AnalyzeManager getAnalyzeManager() {
        return manager;
    }

    @Override
    public void destroy() {
        manager.destroy();
    }

    @Override
    public int getIndentAdvance(@NonNull ContentReference content, int line, int column) {
        String cl = content.getLine(line);
        int end = Math.min(column, cl.length());
        while (end > 0 && (cl.charAt(end - 1) == ' ' || cl.charAt(end - 1) == '\t')) end--;
        if (end <= 0) return 0;
        char last = cl.charAt(end - 1);
        if (braceIndent && (last == '{' || last == '[' || last == '(')) return 4;
        if (colonIndent && last == ':') return 4;
        return 0;
    }

    private static int defaultColorId(int styleId) {
        switch (styleId) {
            case FastSyntaxStyle.STRING:
            case FastSyntaxStyle.PROP_VAL:
                return EditorColorScheme.LITERAL;
            case FastSyntaxStyle.STR_ESCAPE:
                return EditorColorScheme.OPERATOR;
            case FastSyntaxStyle.COMMENT:
                return EditorColorScheme.COMMENT;
            case FastSyntaxStyle.META:
            case FastSyntaxStyle.TAG_NAME:
            case FastSyntaxStyle.NAMESPACE:
                return EditorColorScheme.ANNOTATION;
            case FastSyntaxStyle.NUMBER:
            case FastSyntaxStyle.CONSTANT:
                return EditorColorScheme.LITERAL;
            case FastSyntaxStyle.KEYWORD:
            case FastSyntaxStyle.METHOD_START:
                return EditorColorScheme.KEYWORD;
            case FastSyntaxStyle.KEYWORD2:
            case FastSyntaxStyle.TYPE:
                return EditorColorScheme.IDENTIFIER_VAR;
            case FastSyntaxStyle.FUNC_NAME:
            case FastSyntaxStyle.PROP_KEY:
            case FastSyntaxStyle.ATTR_NAME:
                return EditorColorScheme.FUNCTION_NAME;
            case FastSyntaxStyle.LABEL:
            case FastSyntaxStyle.VARIABLE:
                return EditorColorScheme.IDENTIFIER_VAR;
            case FastSyntaxStyle.OPERATOR:
            case FastSyntaxStyle.TAG_BRACKET:
                return EditorColorScheme.OPERATOR;
            case FastSyntaxStyle.ERROR:
                return EditorColorScheme.PROBLEM_ERROR;
            default:
                return EditorColorScheme.TEXT_NORMAL;
        }
    }

    private static long makeStyle(int[] colorIds, int[] extraFlags, int styleId, int flags) {
        int id = styleId >= 0 && styleId < colorIds.length ? colorIds[styleId] : EditorColorScheme.TEXT_NORMAL;
        int combined = flags | (styleId >= 0 && styleId < extraFlags.length ? extraFlags[styleId] : 0);
        boolean bold = (combined & FastSyntaxStyle.FLAG_BOLD) != 0;
        boolean italic = (combined & FastSyntaxStyle.FLAG_ITALIC) != 0;
        if (bold || italic) {
            return TextStyle.makeStyle(id, 0, bold, italic, false);
        }
        return TextStyle.makeStyle(id);
    }

    private static final class FastAnalyzeManager implements AnalyzeManager {
        private static final long FULL_RESCAN_DEBOUNCE_MS = 40L;

        private final FastSyntaxSpec spec;
        private final int[] colorIds = new int[FastSyntaxStyle.COUNT];
        private final int[] extraFlags = new int[FastSyntaxStyle.COUNT];
        private final AtomicInteger generation = new AtomicInteger();
        private final Runnable debouncedScan = this::scheduleFullScanNow;
        private volatile StyleReceiver receiver;
        private volatile ContentReference contentRef;
        private volatile boolean destroyed;
        private volatile int[] lineStates = new int[0];
        private volatile int[] lineIndents = new int[0];
        private volatile int tabSize = 4;
        private volatile Styles currentStyles;
        private FastSyntaxScanner scanner;
        private volatile boolean pendingFullScan;
        private final AtomicInteger consecutiveFailures = new AtomicInteger();

        void setTabSize(int tabSize) {
            int clamped = Math.max(1, tabSize);
            if (this.tabSize != clamped) {
                this.tabSize = clamped;
                if (contentRef != null && !destroyed) scheduleFullScanDebounced();
            }
        }

        FastAnalyzeManager(FastSyntaxSpec spec) {
            this.spec = spec;
            for (int i = 0; i < FastSyntaxStyle.COUNT; i++) {
                colorIds[i] = defaultColorId(i);
            }
            for (FastSyntaxSpec.StyleOverride ov : spec.styleOverrides) {
                if (ov.styleId >= 0 && ov.styleId < FastSyntaxStyle.COUNT) {
                    if (ov.dayFg != 0 || ov.nightFg != 0) {
                        colorIds[ov.styleId] = CUSTOM_COLOR_ID_BASE + ov.styleId;
                    }
                    extraFlags[ov.styleId] = ov.flags;
                }
            }
        }

        @Override
        public void setReceiver(@Nullable StyleReceiver receiver) {
            this.receiver = receiver;
        }

        @Override
        public void reset(@NonNull ContentReference content, @NonNull Bundle extraArguments) {
            this.contentRef = content;
            this.currentStyles = null;
            AppExecutors.mainHandler().removeCallbacks(debouncedScan);
            pendingFullScan = true;
            scheduleFullScanNow();
        }

        @Override
        public void insert(@NonNull CharPosition start, @NonNull CharPosition end,
                           @NonNull CharSequence insertedContent) {
            if (start.line == end.line && tryIncrementalLine(start.line)) return;
            scheduleFullScanDebounced();
        }

        @Override
        public void delete(@NonNull CharPosition start, @NonNull CharPosition end,
                           @NonNull CharSequence deletedContent) {
            if (start.line == end.line && tryIncrementalLine(start.line)) return;
            scheduleFullScanDebounced();
        }

        @Override
        public void rerun() {
            AppExecutors.mainHandler().removeCallbacks(debouncedScan);
            pendingFullScan = true;
            scheduleFullScanNow();
        }

        @Override
        public void destroy() {
            destroyed = true;
            pendingFullScan = false;
            generation.incrementAndGet();
            AppExecutors.mainHandler().removeCallbacks(debouncedScan);
            receiver = null;
            contentRef = null;
            currentStyles = null;
            scanner = null;
            lineStates = new int[0];
            lineIndents = new int[0];
        }

        private boolean tryIncrementalLine(int line) {
            if (destroyed) return true;
            if (pendingFullScan) return false;
            StyleReceiver recv = receiver;
            ContentReference ref = contentRef;
            Styles styles = currentStyles;
            int[] states = lineStates;
            int[] indents = lineIndents;
            if (recv == null || ref == null || styles == null || line < 0
                    || line >= states.length || line >= indents.length) {
                return false;
            }
            ContentLine cl;
            try {
                Content doc = ref.getReference();
                if (doc.getLineCount() != states.length || line >= doc.getLineCount()) return false;
                cl = doc.getLine(line);
            } catch (RuntimeException ignored) {
                return false;
            }
            if (cl.length() >= ULTRA_LONG_LINE_CHARS) {
                return false;
            }
            if (FastIndentBlocks.leadingIndent(cl, tabSize) != indents[line]) {
                return false;
            }
            int inState = line > 0 ? states[line - 1] : FastSyntaxScanner.STATE_NORMAL;
            List<Span> lineSpans = new ArrayList<>();
            int outState = scanner.scanLine(spec, cl, inState, NORMAL_LINE_MAX_SPANS,
                    (col, styleId, flags) -> lineSpans.add(SpanFactory.obtainNoExt(
                            col, makeStyle(colorIds, extraFlags, styleId, flags))));
            if (outState != states[line]) {
                return false;
            }
            if (lineSpans.isEmpty()) {
                lineSpans.add(SpanFactory.obtainNoExt(
                        0, TextStyle.makeStyle(EditorColorScheme.TEXT_NORMAL)));
            }
            try {
                Spans.Modifier mod = styles.spans.modify();
                mod.setSpansOnLine(line, lineSpans);
                recv.updateStyles(this, styles, new SequenceUpdateRange(line, line));
                return true;
            } catch (RuntimeException ignored) {
                return false;
            }
        }

        private void scheduleFullScanDebounced() {
            if (destroyed) return;
            generation.incrementAndGet();
            pendingFullScan = true;
            AppExecutors.mainHandler().removeCallbacks(debouncedScan);
            AppExecutors.mainHandler().postDelayed(debouncedScan, FULL_RESCAN_DEBOUNCE_MS);
        }

        private void scheduleFullScanNow() {
            if (destroyed) return;
            final StyleReceiver recv = receiver;
            final ContentReference ref = contentRef;
            if (recv == null || ref == null) {
                pendingFullScan = false;
                return;
            }
            pendingFullScan = true;
            final int gen = generation.incrementAndGet();
            AppExecutors.cpu().execute(() -> {
                if (destroyed || gen != generation.get()) return;
                Content snapshot;
                try {
                    snapshot = ref.getReference().copyText(false);
                } catch (RuntimeException ignored) {
                    AppExecutors.mainHandler().post(() -> retryScan(gen));
                    return;
                }
                int lineCount = snapshot.getLineCount();
                int[] nextStates = new int[lineCount];
                FastSyntaxScanner nextScanner = new FastSyntaxScanner();
                MappedSpans.Builder builder = new MappedSpans.Builder(lineCount);
                int state = FastSyntaxScanner.STATE_NORMAL;
                for (int line = 0; line < lineCount; line++) {
                    if (destroyed || gen != generation.get()) return;
                    ContentLine cl = snapshot.getLine(line);
                    int len = cl.length();
                    int maxSpans = len >= ULTRA_LONG_LINE_CHARS
                            ? ULTRA_LONG_LINE_MAX_SPANS : NORMAL_LINE_MAX_SPANS;
                    final int lineIdx = line;
                    final int[] emitted = new int[1];
                    state = nextScanner.scanLine(spec, cl, state, maxSpans,
                            (col, styleId, flags) -> {
                                builder.add(lineIdx, SpanFactory.obtainNoExt(
                                        col, makeStyle(colorIds, extraFlags, styleId, flags)));
                                emitted[0]++;
                            });
                    if (emitted[0] == 0) {
                        builder.add(line, SpanFactory.obtainNoExt(
                                0, TextStyle.makeStyle(EditorColorScheme.TEXT_NORMAL)));
                    }
                    nextStates[line] = state;
                }
                if (destroyed || gen != generation.get()) return;
                int[] nextIndents = new int[lineCount];
                List<FastIndentBlocks.Block> indentBlocks = FastIndentBlocks.computeBlocks(
                        lineCount, snapshot::getLine, tabSize, nextIndents);
                if (destroyed || gen != generation.get()) return;
                Styles styles = new Styles(builder.build());
                applyIndentBlocks(styles, indentBlocks);
                AppExecutors.mainHandler().post(() -> {
                    if (destroyed || gen != generation.get() || receiver != recv) return;
                    try {
                        recv.setStyles(this, styles);
                    } catch (IndexOutOfBoundsException | IllegalStateException ignored) {
                        retryScan(gen);
                        return;
                    }
                    if (destroyed || gen != generation.get()) return;
                    scanner = nextScanner;
                    lineStates = nextStates;
                    lineIndents = nextIndents;
                    currentStyles = styles;
                    pendingFullScan = false;
                    consecutiveFailures.set(0);
                });
            });
        }

        private void retryScan(int gen) {
            if (destroyed || gen != generation.get()) return;
            currentStyles = null;
            pendingFullScan = false;
            if (consecutiveFailures.incrementAndGet() <= 2) scheduleFullScanDebounced();
        }
    }
}
