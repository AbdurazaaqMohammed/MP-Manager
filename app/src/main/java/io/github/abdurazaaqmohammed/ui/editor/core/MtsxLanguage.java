package io.github.abdurazaaqmohammed.ui.editor.core;

import android.content.Context;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.abdurazaaqmohammed.domain.editor.fastsyntax.FastIndentBlocks;
import io.github.abdurazaaqmohammed.domain.editor.mtsx.MtsxEngine;
import io.github.abdurazaaqmohammed.feature.editor.ColorPreviewLanguageWrapper;
import io.github.abdurazaaqmohammed.feature.editor.CustomSyntaxManager;
import io.github.abdurazaaqmohammed.feature.editor.StructuredCodeFormatter;
import io.github.abdurazaaqmohammed.feature.editor.SyntaxApplyPolicy;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.CustomAutoComplete;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.rosemoe.sora.lang.EmptyLanguage;
import io.github.rosemoe.sora.lang.Language;
import io.github.rosemoe.sora.lang.analysis.AnalyzeManager;
import io.github.rosemoe.sora.lang.analysis.StyleReceiver;
import io.github.rosemoe.sora.lang.styling.CodeBlock;
import io.github.rosemoe.sora.lang.styling.MappedSpans;
import io.github.rosemoe.sora.lang.styling.Span;
import io.github.rosemoe.sora.lang.styling.SpanFactory;
import io.github.rosemoe.sora.lang.styling.Styles;
import io.github.rosemoe.sora.lang.styling.TextStyle;
import io.github.rosemoe.sora.text.CharPosition;
import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.text.ContentReference;
import io.github.rosemoe.sora.widget.CodeEditor;
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme;

/**
 * Sora {@link Language} backed by {@link MtsxEngine} for imported MT Manager {@code .mtsx}
 * syntax files. Supports {@code group: link}, {@code defines/include}, {@code start/end},
 * builtins, official MT default colors, and bold/italic/underline/strikethrough flags.
 */
public final class MtsxLanguage extends EmptyLanguage {

    private static final int CUSTOM_COLOR_ID_BASE = 500400;

    private final MtsxEngine.Grammar grammar;
    private final MtsxAnalyzeManager manager;

    public MtsxLanguage(@NonNull MtsxEngine.Grammar grammar, boolean useSyntaxColors) {
        this.grammar = grammar;
        this.manager = new MtsxAnalyzeManager(grammar, useSyntaxColors);
    }

    /** Loads and attaches an imported {@code .mtsx} syntax directly when present for {@code scope}. */
    public static boolean tryApply(@NonNull Context context,
                                   @NonNull CodeEditor editor,
                                   @NonNull SyntaxApplyPolicy policy,
                                   @Nullable String scope,
                                   @Nullable String[] smaliInstr,
                                   @NonNull Runnable applyScheme,
                                   @NonNull Runnable recordThemeSignature) {
        if (scope == null || scope.isEmpty()) return false;
        File mtsxFile = CustomSyntaxManager.findMtsxFile(context, scope);
        if (mtsxFile == null || !mtsxFile.isFile()) return false;

        boolean useSyntaxColors = EditorColorSchemes.useSyntaxColors(context);
        if (Objects.equals(scope, policy.requestedScope())) {
            MtsxLanguage active = unwrap(editor);
            if (active != null && policy.isAppliedToEditor(editor.getEditorLanguage())) {
                applyScheme.run();
                active.applyColors(editor.getColorScheme(), useSyntaxColors);
                return true;
            }
        }
        MtsxEngine.Grammar grammar = parseFileSafe(mtsxFile);
        if (grammar == null) return false;

        MtsxLanguage lang = new MtsxLanguage(grammar, useSyntaxColors);
        lang.setTabSize(editor.getTabWidth());
        boolean smaliScope = scope.contains("smali");
        Language inner = smaliScope && smaliInstr != null
                ? new CustomAutoComplete(editor, smaliInstr, lang) : lang;
        ColorPreviewLanguageWrapper wrapper = new ColorPreviewLanguageWrapper(
                inner, editor, StructuredCodeFormatter.forScope(scope));
        if (smaliScope) wrapper.setHighlightSmaliMethods(true);
        applyScheme.run();
        lang.applyColors(editor.getColorScheme(), useSyntaxColors);
        boolean wasEditable = editor.getEditable();
        editor.setEditorLanguage(wrapper);
        editor.setEditable(wasEditable);
        recordThemeSignature.run();
        policy.recordExternalApplied(scope, wrapper);
        return true;
    }

    /** Updates colors on the active {@link MtsxLanguage} after a theme or toggle change. */
    public static boolean refreshColors(@NonNull Context context, @NonNull CodeEditor editor) {
        MtsxLanguage lang = unwrap(editor);
        if (lang == null) return false;
        lang.applyColors(editor.getColorScheme(), EditorColorSchemes.useSyntaxColors(context));
        return true;
    }

    @Nullable
    public static MtsxLanguage unwrap(@Nullable CodeEditor editor) {
        if (editor == null) return null;
        return unwrap(editor.getEditorLanguage());
    }

    @Nullable
    public static MtsxLanguage unwrap(@Nullable Language lang) {
        if (lang instanceof ColorPreviewLanguageWrapper w) lang = w.getDelegate();
        if (lang instanceof CustomAutoComplete c) lang = c.getWrappedLanguage();
        return lang instanceof MtsxLanguage m ? m : null;
    }

    public void setTabSize(int tabSize) {
        manager.setTabSize(tabSize);
    }

    public void applyColors(@Nullable EditorColorScheme scheme, boolean useSyntaxColors) {
        if (scheme == null) return;
        boolean dark = scheme.isDark();
        if (useSyntaxColors) {
            for (MtsxEngine.StyleDef s : grammar.styles) {
                int fg = dark ? s.nightColor : s.dayColor;
                if (fg != 0) scheme.setColor(CUSTOM_COLOR_ID_BASE + s.id, fg);
            }
        }
        manager.updateStyleMode(useSyntaxColors, dark, scheme.getColor(EditorColorScheme.TEXT_NORMAL));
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

    @Nullable
    private static MtsxEngine.Grammar parseFileSafe(@NonNull File file) {
        try (InputStreamReader r = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
            StringBuilder sb = new StringBuilder();
            char[] buf = new char[4096];
            int n;
            while ((n = r.read(buf)) >= 0) sb.append(buf, 0, n);
            return MtsxEngine.parse(sb.toString(), file.getName());
        } catch (Exception ignored) {
            return null;
        }
    }

    private static int themeColorSlot(String styleName) {
        if (styleName == null) return EditorColorScheme.TEXT_NORMAL;
        return switch (styleName.toLowerCase(Locale.ROOT)) {
            case "comment" -> EditorColorScheme.COMMENT;
            case "string", "propval", "number", "constant" -> EditorColorScheme.LITERAL;
            case "strescape", "operator" -> EditorColorScheme.OPERATOR;
            case "meta", "tagname", "namespace" -> EditorColorScheme.ANNOTATION;
            case "keyword" -> EditorColorScheme.KEYWORD;
            case "keyword2", "type", "variable", "label" -> EditorColorScheme.IDENTIFIER_VAR;
            case "propkey", "attrname" -> EditorColorScheme.FUNCTION_NAME;
            case "error" -> EditorColorScheme.PROBLEM_ERROR;
            default -> EditorColorScheme.TEXT_NORMAL;
        };
    }

    private static final class MtsxAnalyzeManager implements AnalyzeManager {
        private static final long DEBOUNCE_MS = 80L;

        private final MtsxEngine.Grammar grammar;
        private final AtomicInteger generation = new AtomicInteger();
        private final Runnable debouncedScan = this::scheduleFullScanNow;
        private volatile StyleReceiver receiver;
        private volatile ContentReference contentRef;
        private volatile boolean destroyed;
        private volatile boolean useSyntaxColors;
        private volatile boolean dark;
        private volatile int fallbackFg;
        private volatile int tabSize = 4;

        MtsxAnalyzeManager(MtsxEngine.Grammar grammar, boolean useSyntaxColors) {
            this.grammar = grammar;
            this.useSyntaxColors = useSyntaxColors;
        }

        void setTabSize(int tabSize) {
            int clamped = Math.max(1, tabSize);
            if (this.tabSize != clamped) {
                this.tabSize = clamped;
                if (contentRef != null && !destroyed) scheduleFullScanDebounced();
            }
        }

        void updateStyleMode(boolean useSyntaxColors, boolean dark, int fallbackFg) {
            boolean modeChanged = this.useSyntaxColors != useSyntaxColors;
            boolean darkChanged = this.dark != dark;
            this.useSyntaxColors = useSyntaxColors;
            this.dark = dark;
            this.fallbackFg = fallbackFg;
            if ((modeChanged || (useSyntaxColors && darkChanged)) && contentRef != null && !destroyed) {
                scheduleFullScanNow();
            }
        }

        @Override
        public void setReceiver(@Nullable StyleReceiver receiver) {
            this.receiver = receiver;
        }

        @Override
        public void reset(@NonNull ContentReference content, @NonNull Bundle extraArguments) {
            this.contentRef = content;
            AppExecutors.mainHandler().removeCallbacks(debouncedScan);
            scheduleFullScanNow();
        }

        @Override
        public void insert(@NonNull CharPosition start, @NonNull CharPosition end,
                           @NonNull CharSequence insertedContent) {
            scheduleFullScanDebounced();
        }

        @Override
        public void delete(@NonNull CharPosition start, @NonNull CharPosition end,
                           @NonNull CharSequence deletedContent) {
            scheduleFullScanDebounced();
        }

        @Override
        public void rerun() {
            AppExecutors.mainHandler().removeCallbacks(debouncedScan);
            scheduleFullScanNow();
        }

        @Override
        public void destroy() {
            destroyed = true;
            generation.incrementAndGet();
            AppExecutors.mainHandler().removeCallbacks(debouncedScan);
            receiver = null;
            contentRef = null;
        }

        private void scheduleFullScanDebounced() {
            if (destroyed) return;
            generation.incrementAndGet();
            AppExecutors.mainHandler().removeCallbacks(debouncedScan);
            AppExecutors.mainHandler().postDelayed(debouncedScan, DEBOUNCE_MS);
        }

        private void scheduleFullScanNow() {
            if (destroyed) return;
            final StyleReceiver recv = receiver;
            final ContentReference ref = contentRef;
            if (recv == null || ref == null) return;
            final int gen = generation.incrementAndGet();
            final boolean useOwn = useSyntaxColors;
            final boolean isDark = dark;
            final int normalFg = fallbackFg;
            final int tabs = tabSize;
            AppExecutors.cpu().execute(() -> {
                if (destroyed || gen != generation.get()) return;
                Content snapshot;
                try {
                    snapshot = ref.getReference().copyText(false);
                } catch (RuntimeException ignored) {
                    return;
                }
                int lineCount = snapshot.getLineCount();
                String fullText = snapshot.toString();
                List<MtsxEngine.SpanRun> runs = grammar.tokenize(fullText);
                if (destroyed || gen != generation.get()) return;

                int[] lineStarts = new int[lineCount];
                int[] lineEnds = new int[lineCount];
                int totalLen = fullText.length();
                for (int i = 0; i < lineCount; i++) {
                    lineStarts[i] = Math.min(totalLen, snapshot.getCharIndex(i, 0));
                    lineEnds[i] = Math.min(totalLen, lineStarts[i] + snapshot.getColumnCount(i));
                }

                long normalStyle = TextStyle.makeStyle(EditorColorScheme.TEXT_NORMAL);
                MappedSpans.Builder builder = new MappedSpans.Builder(lineCount);
                int runIdx = 0;
                int runCount = runs.size();
                List<MtsxEngine.StyleDef> styleDefs = grammar.styles;

                for (int line = 0; line < lineCount; line++) {
                    int ls = lineStarts[line];
                    int le = lineEnds[line];
                    while (runIdx < runCount && runs.get(runIdx).end <= ls) runIdx++;
                    int curCol = 0;
                    int scan = runIdx;
                    while (scan < runCount) {
                        MtsxEngine.SpanRun r = runs.get(scan);
                        if (r.start >= le) break;
                        int segStart = Math.max(ls, r.start) - ls;
                        int segEnd = Math.min(le, r.end) - ls;
                        if (segStart > curCol) {
                            builder.add(line, SpanFactory.obtainNoExt(curCol, normalStyle));
                        }
                        if (segEnd > segStart) {
                            MtsxEngine.StyleDef def = r.styleId >= 0 && r.styleId < styleDefs.size()
                                    ? styleDefs.get(r.styleId) : null;
                            builder.add(line, buildSpan(segStart, def, useOwn, isDark, normalFg));
                            curCol = segEnd;
                        }
                        if (r.end > le) break;
                        scan++;
                    }
                    int lineLen = le - ls;
                    if (curCol == 0) {
                        builder.add(line, SpanFactory.obtainNoExt(0, normalStyle));
                    } else if (curCol < lineLen) {
                        builder.add(line, SpanFactory.obtainNoExt(curCol, normalStyle));
                    }
                    runIdx = scan;
                }

                Styles styles = new Styles(builder.build());
                List<FastIndentBlocks.Block> indentBlocks = FastIndentBlocks.computeBlocks(
                        lineCount, snapshot::getLine, tabs, null);
                if (!indentBlocks.isEmpty()) {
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

                if (destroyed || gen != generation.get()) return;
                AppExecutors.mainHandler().post(() -> {
                    if (destroyed || gen != generation.get() || receiver != recv) return;
                    try {
                        recv.setStyles(this, styles);
                    } catch (IndexOutOfBoundsException | IllegalStateException ignored) {
                    }
                });
            });
        }

        private static Span buildSpan(int col, @Nullable MtsxEngine.StyleDef def,
                                      boolean useSyntaxColors, boolean dark, int fallbackFg) {
            if (def == null) {
                return SpanFactory.obtainNoExt(col, TextStyle.makeStyle(EditorColorScheme.TEXT_NORMAL));
            }
            if (!useSyntaxColors) {
                int slot = themeColorSlot(def.name);
                return SpanFactory.obtainNoExt(col, TextStyle.makeStyle(slot));
            }
            int colorId = CUSTOM_COLOR_ID_BASE + def.id;
            boolean bold = (def.flags & MtsxEngine.FLAG_BOLD) != 0;
            boolean italic = (def.flags & MtsxEngine.FLAG_ITALIC) != 0;
            boolean strike = (def.flags & MtsxEngine.FLAG_STRIKETHROUGH) != 0;
            boolean underline = (def.flags & MtsxEngine.FLAG_UNDERLINE) != 0;
            long style = (bold || italic || strike)
                    ? TextStyle.makeStyle(colorId, 0, bold, italic, strike)
                    : TextStyle.makeStyle(colorId);
            if (!underline) {
                return SpanFactory.obtainNoExt(col, style);
            }
            Span span = SpanFactory.obtain(col, style);
            int fg = dark ? def.nightColor : def.dayColor;
            span.setUnderlineColor(fg != 0 ? fg : fallbackFg);
            return span;
        }
    }
}
