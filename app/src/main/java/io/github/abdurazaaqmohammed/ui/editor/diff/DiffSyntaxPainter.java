package io.github.abdurazaaqmohammed.ui.editor.diff;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.editor.fastsyntax.FastSyntaxScanner;
import io.github.abdurazaaqmohammed.domain.editor.fastsyntax.FastSyntaxSpec;
import io.github.abdurazaaqmohammed.domain.editor.fastsyntax.FastSyntaxStyle;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemePackEditorColors;
import io.github.abdurazaaqmohammed.ui.editor.core.FastSyntaxLanguage;
import io.github.abdurazaaqmohammed.ui.editor.core.FastSyntaxRegistry;
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme;

/**
 * Draws one pane's diff text with the editor's syntax colors. Reuses the fast
 * single-pass scanner and the active editor color scheme, so DEX, ARSC and AXML
 * side-by-side diffs read like the code editor. Geometry stays with the canvas;
 * this class only owns style spans and colored text drawing.
 */
final class DiffSyntaxPainter {

    private static final int MAX_SPANS_PER_LINE = 2048;
    private static final int SNIFF_LINES = 40;

    private final FastSyntaxSpec spec;
    private final FastSyntaxScanner scanner = new FastSyntaxScanner();
    private final int[] colors = new int[FastSyntaxStyle.COUNT];
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final HashMap<Integer, int[]> spanCache = new HashMap<>();
    private final HashMap<Integer, Integer> stateCache = new HashMap<>();
    private List<DualDiffCanvasView.PaneLine> lines;

    private DiffSyntaxPainter(FastSyntaxSpec spec, EditorColorScheme scheme, boolean dark) {
        this.spec = spec;
        for (int i = 0; i < colors.length; i++) {
            colors[i] = scheme.getColor(FastSyntaxLanguage.defaultColorId(i));
        }
        for (FastSyntaxSpec.StyleOverride ov : spec.styleOverrides) {
            int fg = dark ? ov.nightFg : ov.dayFg;
            if (ov.styleId >= 0 && ov.styleId < colors.length && fg != 0) colors[ov.styleId] = fg;
        }
    }

    /** Builds a painter for one pane, or null when the language is not supported. */
    @Nullable
    static DiffSyntaxPainter create(Context context, List<DualDiffCanvasView.PaneLine> paneLines) {
        String scope = sniffScope(paneLines);
        if (scope == null || !FastSyntaxRegistry.supportsScope(scope)) return null;
        FastSyntaxSpec spec = FastSyntaxRegistry.getSpec(context, scope);
        if (spec == null) return null;
        EditorColorScheme scheme = io.github.abdurazaaqmohammed.ui.editor.core.EditorColorSchemes.createEffective(context);
        ThemePackEditorColors.applyToScheme(context, scheme);
        boolean dark = ThemePackEditorColors.isColorDark(scheme.getColor(EditorColorScheme.WHOLE_BACKGROUND));
        DiffSyntaxPainter painter = new DiffSyntaxPainter(spec, scheme, dark);
        painter.setLines(paneLines);
        return painter;
    }

    /** Chooses a TextMate scope from the first lines of a diff pane. */
    @Nullable
    static String sniffScope(List<DualDiffCanvasView.PaneLine> paneLines) {
        if (paneLines == null || paneLines.isEmpty()) return null;
        int smali = 0, xml = 0, java = 0, json = 0, prop = 0;
        int limit = Math.min(paneLines.size(), SNIFF_LINES);
        for (int i = 0; i < limit; i++) {
            String s = paneLines.get(i).text;
            if (s == null) continue;
            String t = s.trim();
            if (t.isEmpty()) continue;
            if (t.startsWith(".class") || t.startsWith(".method") || t.startsWith(".field")
                    || t.startsWith(".super") || t.startsWith(".implements") || t.startsWith(".end method")) smali += 3;
            if (t.startsWith("<?xml") || t.startsWith("<") || t.contains("xmlns:") || t.startsWith("</")) xml += 2;
            if (t.startsWith("package ") || t.startsWith("import ") || t.startsWith("public class")
                    || t.startsWith("private ") || t.contains("Lambda$")) java += 2;
            if (t.startsWith("{") || t.startsWith("}") || t.startsWith("[")) json++;
            if (t.contains("=") && !t.contains("<")) prop++;
        }
        if (smali >= 3) return "source.smali";
        if (xml >= 2) return "text.xml";
        if (java >= 2) return "source.java";
        if (json >= 2) return "source.json";
        if (prop >= 3) return "source.prop";
        return null;
    }

    void setLines(List<DualDiffCanvasView.PaneLine> paneLines) {
        lines = paneLines;
        spanCache.clear();
        stateCache.clear();
    }

    /** Draws the visible slice of a line, colored by cached syntax spans. */
    void drawText(Canvas canvas, String text, int sliceStart, int sliceEnd,
                  float drawX, float baselineY, Paint basePaint, float charW, int lineIndex) {
        if (spec == null || text == null || sliceEnd <= sliceStart) {
            canvas.drawText(text, sliceStart, sliceEnd, drawX, baselineY, basePaint);
            return;
        }
        paint.set(basePaint);
        int[] spans = spansFor(lineIndex);
        if (spans == null || spans.length == 0) {
            canvas.drawText(text, sliceStart, sliceEnd, drawX, baselineY, basePaint);
            return;
        }
        int pos = sliceStart;
        int style = styleAt(spans, pos);
        for (int i = 0; i < spans.length; i += 2) {
            int col = spans[i];
            if (col <= pos) { style = spans[i + 1]; continue; }
            int end = Math.min(col, sliceEnd);
            if (end > pos) {
                paint.setColor(colorOf(style));
                canvas.drawText(text, pos, end, drawX + (pos - sliceStart) * charW, baselineY, paint);
                pos = end;
            }
            if (col >= sliceEnd) break;
            style = spans[i + 1];
            pos = Math.max(pos, col);
        }
        if (sliceEnd > pos) {
            paint.setColor(colorOf(style));
            canvas.drawText(text, pos, sliceEnd, drawX + (pos - sliceStart) * charW, baselineY, paint);
        }
    }

    private int colorOf(int styleId) {
        return styleId >= 0 && styleId < colors.length ? colors[styleId] : colors[FastSyntaxStyle.DEFAULT];
    }

    private static int styleAt(int[] spans, int column) {
        int style = FastSyntaxStyle.DEFAULT;
        for (int i = 0; i < spans.length && spans[i] <= column; i += 2) style = spans[i + 1];
        return style;
    }

    /** Lazily scans one line. Uses the previous line's state when it is cached. */
    @Nullable
    private int[] spansFor(int lineIndex) {
        int[] cached = spanCache.get(lineIndex);
        if (cached != null) return cached;
        if (lines == null || lineIndex < 0 || lineIndex >= lines.size()) return null;
        String text = lines.get(lineIndex).text;
        if (text == null || text.isEmpty()) return null;
        Integer prev = stateCache.get(lineIndex - 1);
        int inState = prev != null ? prev : FastSyntaxScanner.STATE_NORMAL;
        final ArrayList<Integer> transitions = new ArrayList<>();
        int outState = scanner.scanLine(spec, text, inState, MAX_SPANS_PER_LINE,
                (column, styleId, flags) -> { transitions.add(column); transitions.add(styleId); });
        stateCache.put(lineIndex, outState);
        int[] spans = new int[transitions.size()];
        for (int i = 0; i < spans.length; i++) spans[i] = transitions.get(i);
        spanCache.put(lineIndex, spans);
        return spans;
    }
}
