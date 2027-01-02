package io.github.abdurazaaqmohammed.ui.editor.core;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;

import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.ViewConfiguration;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.List;

import io.github.abdurazaaqmohammed.domain.editor.HangingIndentWordwrapLayoutRules;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemePackEditorColors;
import io.github.rosemoe.sora.graphics.TextRow;
import io.github.rosemoe.sora.lang.styling.CodeBlock;
import io.github.rosemoe.sora.lang.styling.Styles;
import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.text.bidi.Directions;
import io.github.rosemoe.sora.util.IntPair;
import io.github.rosemoe.sora.widget.CodeEditor;
import io.github.rosemoe.sora.widget.EditorRenderer;
import io.github.rosemoe.sora.widget.layout.Layout;
import io.github.rosemoe.sora.widget.rendering.TextAdvancesCache;
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme;

/**
 * {@link CodeEditor} extension whose renderer draws vertical indentation guide lines
 * in both unwrapped and word-wrapped layouts, and supplies a proper vertical scrollbar
 * thumb drawable so the floating line-number indicator bubble is never occluded.
 *
 * <p>Stock Sora skips {@code drawBlockLines} completely when word wrap is enabled
 * (falling back only to {@code drawSideBlockLine} in the gutter). Drawing wrapped
 * block guides inside {@link IndentGuideRenderer#drawSideBlockLine(Canvas)} using
 * {@link Layout#getCharLayoutOffset(int, int, float[])} ensures nested blocks
 * remain clearly framed even when long lines wrap.
 */
public class IndentGuideCodeEditor extends CodeEditor {

    public IndentGuideCodeEditor(@NonNull Context context) {
        super(context);
        initEditorEnhancements();
    }

    public IndentGuideCodeEditor(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        initEditorEnhancements();
    }

    public IndentGuideCodeEditor(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        initEditorEnhancements();
    }

    public IndentGuideCodeEditor(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr, int defStyleRes) {
        super(context, attrs, defStyleAttr, defStyleRes);
        initEditorEnhancements();
    }

    @Nullable
    private static volatile java.lang.reflect.Field sLayoutField;
    @Nullable
    private static volatile java.lang.reflect.Method sSetCachedLineNumberWidthMethod;
    @Nullable
    private MotionEvent deferredFlingDown;
    private float flingDownX;
    private float flingDownY;
    private int touchSlop;

    private void initEditorEnhancements() {
        touchSlop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
        // Sora's EditorRenderer reuses `tmpRect` inside drawLineInfoPanel() and then
        // draws `tmpRect` instead of `verticalScrollBarRect` when no thumb drawable
        // is installed, painting a solid rectangle directly over the line indicator.
        if (getVerticalScrollbarThumbDrawable() == null) {
            setVerticalScrollbarThumbDrawable(new ThemeAwareScrollbarThumbDrawable());
        }
        // The theme is the base layer: the editor's first frame must never be
        // sora's bright default in dark mode. Plain text / JSON files load
        // their grammar and the refined per-editor scheme asynchronously
        // (UnifiedEditorFragment.applySyntax); that pass refines colors on
        // top of this base. The global TextMate registry is still EMPTY at
        // construction time (its theme model loads on first file open), so
        // the synchronous base here comes from the resolved night mode
        // instead: Darcula for dark, sora's default for light. Pack editor
        // tokens (editor_background etc.) layer on top when the active pack
        // ships them. Both calls are preference reads, no asset IO.
        if ("dark.json".equals(ThemePackEditorColors.baseThemeAssetName(getContext()))) {
            EditorColorScheme base = EditorColorSchemes.createEffective(getContext());
            ThemePackEditorColors.applyToScheme(getContext(), base);
            setColorScheme(base);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (isEnabled() && !event.isFromSource(InputDevice.SOURCE_MOUSE)) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                clearDeferredFlingDown();
                if (getScroller() != null && !getScroller().isFinished()) {
                    // Stop inertial scrolling immediately on first contact and hold back ACTION_DOWN
                    // until drag/pinch begins so a stop-fling tap never moves the cursor or opens IME.
                    getScroller().forceFinished(true);
                    releaseEdgeEffects();
                    invalidate();
                    deferredFlingDown = MotionEvent.obtain(event);
                    flingDownX = event.getX();
                    flingDownY = event.getY();
                    return true;
                }
            } else if (deferredFlingDown != null) {
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    clearDeferredFlingDown();
                    return true;
                }
                if (action == MotionEvent.ACTION_MOVE) {
                    float dx = event.getX() - flingDownX;
                    float dy = event.getY() - flingDownY;
                    if (dx * dx + dy * dy <= touchSlop * touchSlop) {
                        return true;
                    }
                    replayDeferredFlingDown();
                } else if (action == MotionEvent.ACTION_POINTER_DOWN) {
                    replayDeferredFlingDown();
                }
            }
        }
        if (event.getActionMasked() == MotionEvent.ACTION_MOVE && !isWordwrap()
                && (canScrollHorizontally(-1) || canScrollHorizontally(1))) {
            if (getParent() != null) {
                getParent().requestDisallowInterceptTouchEvent(true);
            }
        }
        return super.onTouchEvent(event);
    }

    private void replayDeferredFlingDown() {
        MotionEvent down = deferredFlingDown;
        deferredFlingDown = null;
        if (down != null) {
            try {
                super.onTouchEvent(down);
            } finally {
                down.recycle();
            }
        }
    }

    private void clearDeferredFlingDown() {
        if (deferredFlingDown != null) {
            deferredFlingDown.recycle();
            deferredFlingDown = null;
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        clearDeferredFlingDown();
        super.onDetachedFromWindow();
    }

    @Override
    protected void createLayout(boolean clearWordwrap) {
        if (!isWordwrap()) {
            Layout current = getLayout();
            if (current instanceof SafeLineBreakLayout) {
                ((SafeLineBreakLayout) current).reuse(getText());
                return;
            }
            SafeLineBreakLayout next = new SafeLineBreakLayout(this, getText());
            installCustomLayoutOrFallback(next, current, clearWordwrap);
            return;
        }
        Layout current = getLayout();
        HangingIndentWordwrapLayout prev = current instanceof HangingIndentWordwrapLayout
                ? (HangingIndentWordwrapLayout) current
                : null;
        int expectedWidth = HangingIndentWordwrapLayout.computeAvailableWidth(this);
        if (!clearWordwrap && prev != null && prev.canReuse(getText(), expectedWidth)) {
            return;
        }
        updateCachedLineNumberWidth();
        HangingIndentWordwrapLayout next = new HangingIndentWordwrapLayout(
                this, getText(), isAntiWordBreaking(), isWordwrapRtlDisplaySupport());
        installCustomLayoutOrFallback(next, current, clearWordwrap);
    }

    private void installCustomLayoutOrFallback(
            @NonNull Layout next, @Nullable Layout current, boolean clearWordwrap) {
        if (installLayoutField(next)) {
            if (current != null) {
                current.destroyLayout();
            }
            if (getEventHandler() != null) {
                getEventHandler().scrollBy(0f, 0f);
            }
        } else {
            next.destroyLayout();
            super.createLayout(clearWordwrap);
        }
    }

    private void updateCachedLineNumberWidth() {
        EditorRenderer renderer = getRenderer();
        if (renderer == null) return;
        try {
            java.lang.reflect.Method m = sSetCachedLineNumberWidthMethod;
            if (m == null) {
                m = EditorRenderer.class.getDeclaredMethod("setCachedLineNumberWidth", int.class);
                m.setAccessible(true);
                sSetCachedLineNumberWidthMethod = m;
            }
            m.invoke(renderer, (int) measureLineNumber());
        } catch (Throwable ignored) {
        }
    }

    private boolean installLayoutField(@NonNull Layout newLayout) {
        try {
            java.lang.reflect.Field f = sLayoutField;
            if (f == null) {
                f = CodeEditor.class.getDeclaredField("layout");
                f.setAccessible(true);
                sLayoutField = f;
            }
            f.set(this, newLayout);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    @NonNull
    @Override
    protected EditorRenderer onCreateRenderer() {
        return new IndentGuideRenderer(this);
    }

    /** Pill-shaped scrollbar thumb backed by the live EditorColorScheme thumb colors. */
    private final class ThemeAwareScrollbarThumbDrawable extends Drawable {

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rectF = new RectF();
        private boolean pressed;
        private int alpha = 255;

        @Override
        public boolean isStateful() {
            return true;
        }

        @Override
        protected boolean onStateChange(@NonNull int[] state) {
            boolean nextPressed = false;
            for (int s : state) {
                if (s == android.R.attr.state_pressed) {
                    nextPressed = true;
                    break;
                }
            }
            if (nextPressed != pressed) {
                pressed = nextPressed;
                invalidateSelf();
                return true;
            }
            return false;
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            Rect bounds = getBounds();
            if (bounds.isEmpty()) return;
            EditorColorScheme scheme = getColorScheme();
            int color = pressed ? 0xCC9E9E9E : 0x809E9E9E;
            if (scheme != null) {
                color = scheme.getColor(pressed
                        ? EditorColorScheme.SCROLL_BAR_THUMB_PRESSED
                        : EditorColorScheme.SCROLL_BAR_THUMB);
                if ((color >>> 24) == 0) {
                    color = pressed ? 0xCC9E9E9E : 0x809E9E9E;
                }
            }
            paint.setColor(color);
            if (alpha < 255) {
                int baseAlpha = color >>> 24;
                paint.setAlpha((baseAlpha * alpha) / 255);
            }
            rectF.set(bounds);
            float radius = Math.min(rectF.width(), rectF.height()) * 0.5f;
            canvas.drawRoundRect(rectF, radius, radius, paint);
        }

        @Override
        public void setAlpha(int alpha) {
            if (this.alpha != alpha) {
                this.alpha = alpha;
                invalidateSelf();
            }
        }

        @Override
        public void setColorFilter(@Nullable ColorFilter colorFilter) {
            paint.setColorFilter(colorFilter);
            invalidateSelf();
        }

        @SuppressWarnings("deprecation")
        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    /** Renderer subclass adding full vertical block guides in word-wrap mode. */
    private static final class IndentGuideRenderer extends EditorRenderer {

        private final IndentGuideCodeEditor owner;
        private final RectF guideRect = new RectF();
        private final float[] charOffsetBuf = new float[2];

        IndentGuideRenderer(@NonNull IndentGuideCodeEditor editor) {
            super(editor);
            this.owner = editor;
        }

        // Sora 0.24.7 reorders all line runs for every wrapped row during cache construction.
        @Override
        protected void buildMeasureCacheForLines(int start, int end, long timestamp, boolean useCachedContent) {
            var layout = owner.getLayout();
            var cache = owner.getRenderContext().getCache();
            int first = start;
            int last = Math.min(end, content.getLineCount() - 1);
            for (int line = start; line <= last; line++) {
                var text = useCachedContent ? getLine(line) : content.getLine(line);
                Directions directions = text.length() >= HangingIndentWordwrapLayoutRules.ROW_DIRECTION_MIN_COLUMNS
                        && text.mayNeedBidi() && owner.isWordwrap() ? getLineDirections(line) : null;
                if (layout instanceof HangingIndentWordwrapLayout wrapped && directions != null
                        && directions.getLength() == text.length()
                        && HangingIndentWordwrapLayoutRules.defaultInstance.needsRowDirections(
                                text.length(), directions.getRunCount())) {
                    if (first < line) super.buildMeasureCacheForLines(first, line - 1, timestamp, useCachedContent);
                    first = line + 1;
                    var item = cache.getOrCreateMeasureCache(line);
                    if (item.getWidths() instanceof WrappedWidths widths && widths.key == wrapped.measurementKey()
                            && item.getUpdateTimestamp() == timestamp) continue;
                    var measured = measureWrappedLine(wrapped, line, directions);
                    item.setWidths(measured);
                    item.setUpdateTimestamp(measured == null ? 0L : timestamp);
                } else {
                    var entry = cache.queryMeasureCache(line);
                    if (entry == null || !(entry.getWidths() instanceof WrappedWidths)) continue;
                    // Force a fresh stock measurement after a wrap or threshold change.
                    entry.setWidths(null);
                    entry.setUpdateTimestamp(0L);
                }
            }
            if (first <= last) super.buildMeasureCacheForLines(first, last, timestamp, useCachedContent);
        }

        private static final class WrappedWidths extends TextAdvancesCache {
            final Object key;

            WrappedWidths(Object key, int length) {
                super(length + 10);
                this.key = key;
            }
        }

        @Nullable
        private WrappedWidths measureWrappedLine(HangingIndentWordwrapLayout layout, int line, Directions directions) {
            if (layout.getRowCountForLine(line) < 2) return null;
            var text = content.getLine(line);
            int first = layout.getRowIndexForPosition(content.getCharIndex(line, 0));
            var rows = layout.obtainRowIterator(first);
            var spans = owner.getSpansForLine(line);
            var params = createTextRowParams();
            var tr = new TextRow();
            var widths = new WrappedWidths(layout.measurementKey(), text.length());
            int run = 0;
            int column = 0;
            while (rows.hasNext() && column < text.length()) {
                var row = rows.next();
                if (row.lineIndex != line || row.startColumn != column || row.endColumn <= column
                        || row.endColumn > text.length()) return null;
                // Keep absolute columns and the embedding levels of the full paragraph.
                while (directions.getRunEnd(run) <= column) run++;
                int from = run;
                while (directions.getRunEnd(run) < row.endColumn) run++;
                long[] runs = new long[run - from + 1];
                for (int i = from; i <= run; i++) {
                    runs[i - from] = IntPair.pack(Math.max(column, directions.getRunStart(i)), directions.getRunLevel(i));
                }
                tr.set(text, column, row.endColumn, spans, row.inlayHints, new Directions(runs, row.endColumn),
                        paintGeneral, null, params);
                tr.buildMeasureCacheStep(widths);
                column = row.endColumn;
            }
            // The temporary layout can expose only the first 512 columns.
            if (column != text.length()) return null;
            tr.buildMeasureCacheTailor(widths);
            return widths;
        }

        @Override
        protected void drawLineInfoPanel(@NonNull Canvas canvas, float top, float height, float right) {
            ensureLineInfoPanelContrast();
            super.drawLineInfoPanel(canvas, top, height, right);
        }

        private void ensureLineInfoPanelContrast() {
            EditorColorScheme scheme = owner.getColorScheme();
            if (scheme == null) return;
            int panelBg = scheme.getColor(EditorColorScheme.LINE_NUMBER_PANEL);
            if ((panelBg >>> 24) < 0x40) {
                panelBg = 0xDD1E1E1E;
                scheme.setColor(EditorColorScheme.LINE_NUMBER_PANEL, panelBg);
            }
            int panelText = scheme.getColor(EditorColorScheme.LINE_NUMBER_PANEL_TEXT);
            if ((panelText >>> 24) < 0x80 || !hasSufficientLuminanceContrast(panelBg, panelText)) {
                int crispText = isDarkArgb(panelBg) ? 0xFFFFFFFF : 0xFF1F1F1F;
                scheme.setColor(EditorColorScheme.LINE_NUMBER_PANEL_TEXT, crispText);
            }
        }

        private static boolean isDarkArgb(int color) {
            int r = (color >>> 16) & 0xFF;
            int g = (color >>> 8) & 0xFF;
            int b = color & 0xFF;
            return (0.299 * r + 0.587 * g + 0.114 * b) < 140.0;
        }

        private static boolean hasSufficientLuminanceContrast(int bg, int fg) {
            double bgLum = 0.299 * ((bg >>> 16) & 0xFF) + 0.587 * ((bg >>> 8) & 0xFF) + 0.114 * (bg & 0xFF);
            double fgLum = 0.299 * ((fg >>> 16) & 0xFF) + 0.587 * ((fg >>> 8) & 0xFF) + 0.114 * (fg & 0xFF);
            return Math.abs(bgLum - fgLum) >= 70.0;
        }

        @Override
        protected void drawSideBlockLine(@NonNull Canvas canvas) {
            drawWrappedBlockLines(canvas);
        }

        private void drawWrappedBlockLines(@NonNull Canvas canvas) {
            Styles styles = owner.getStyles();
            List<CodeBlock> blocks = styles == null ? null : styles.blocks;
            if (blocks == null || blocks.isEmpty()) {
                return;
            }

            Content text = owner.getText();
            Layout layout = owner.getLayout();
            EditorColorScheme scheme = owner.getColorScheme();
            if (text == null || layout == null || scheme == null) {
                return;
            }

            int lineCount = text.getLineCount();
            if (lineCount <= 0) {
                return;
            }

            int firstRow = Math.max(0, owner.getFirstVisibleRow());
            int lastRow = Math.max(firstRow, owner.getLastVisibleRow());
            int firstLine = IndentGuideGeometry.clampIndex(layout.getLineNumberForRow(firstRow), 0, lineCount - 1);
            int lastLine = IndentGuideGeometry.clampIndex(layout.getLineNumberForRow(lastRow), firstLine, lineCount - 1);

            int startIdx = CodeBlock.binarySearchEndBlock(firstLine, blocks);
            if (startIdx < 0) {
                startIdx = 0;
            }

            boolean indentCountMode = styles.isIndentCountMode();
            float spaceWidth = paintGeneral.getSpaceWidth();
            int rowHeight = owner.getRowHeight();
            int offsetY = owner.getOffsetY();
            int viewHeight = owner.getHeight();
            int viewWidth = owner.getWidth();
            int suppressSwitch = styles.getSuppressSwitch();
            int currentBlock = owner.getCurrentCursorBlock();

            float halfStroke = Math.max(1f, owner.getDpUnit() * owner.getBlockLineWidth()) * 0.5f;
            float textStartX = owner.measureTextRegionOffset() - owner.getOffsetX();
            float clipLeft = Math.max(0f, textStartX - halfStroke - owner.getDpUnit());

            canvas.save();
            canvas.clipRect(clipLeft, 0f, viewWidth, viewHeight);
            try {
                boolean drawn = false;
                int skipped = 0;
                for (int i = startIdx; i < blocks.size(); i++) {
                    CodeBlock block = blocks.get(i);
                    if (block == null) {
                        continue;
                    }
                    int startLine = block.startLine;
                    int endLine = block.endLine;
                    if (startLine < 0 || endLine >= lineCount || endLine < startLine) {
                        continue;
                    }

                    if (IndentGuideGeometry.isBlockVisible(startLine, endLine, firstLine, lastLine)) {
                        try {
                            float localX = resolveBlockLocalX(
                                    block, text, layout, indentCountMode, spaceWidth, charOffsetBuf);
                            float guideX = textStartX + localX;

                            int startLineLen = Math.max(0, text.getColumnCount(startLine));
                            float startBottomY = layout.getCharLayoutOffset(startLine, startLineLen, charOffsetBuf)[0];
                            float top = IndentGuideGeometry.resolveGuideTop(startBottomY, offsetY);

                            float endTargetY;
                            if (block.toBottomOfEndLine) {
                                int endLineLen = Math.max(0, text.getColumnCount(endLine));
                                endTargetY = layout.getCharLayoutOffset(endLine, endLineLen, charOffsetBuf)[0];
                            } else {
                                float endTopRowBottom = layout.getCharLayoutOffset(endLine, 0, charOffsetBuf)[0];
                                endTargetY = endTopRowBottom - rowHeight;
                            }
                            float bottom = IndentGuideGeometry.resolveGuideBottom(endTargetY, offsetY, viewHeight);

                            if (bottom > top && guideX + halfStroke >= clipLeft && guideX - halfStroke <= viewWidth) {
                                int colorId = (i == currentBlock)
                                        ? EditorColorScheme.BLOCK_LINE_CURRENT
                                        : EditorColorScheme.BLOCK_LINE;
                                int color = IndentGuideGeometry.softenWrappedGuideColor(scheme.getColor(colorId));
                                if ((color >>> 24) != 0) {
                                    guideRect.set(guideX - halfStroke, top, guideX + halfStroke, bottom);
                                    drawColor(canvas, color, guideRect);
                                }
                            }
                        } catch (IndexOutOfBoundsException ignored) {
                        }
                        drawn = true;
                    } else if (drawn) {
                        if (skipped >= suppressSwitch) {
                            break;
                        }
                        skipped++;
                    }
                }
            } finally {
                canvas.restore();
            }
        }

        private static float resolveBlockLocalX(
                @NonNull CodeBlock block,
                @NonNull Content text,
                @NonNull Layout layout,
                boolean indentCountMode,
                float spaceWidth,
                @NonNull float[] posBuf) {
            if (indentCountMode) {
                int col = Math.min(Math.max(0, block.startColumn), Math.max(0, block.endColumn));
                return spaceWidth * col;
            }
            int startLen = Math.max(0, text.getColumnCount(block.startLine));
            int endLen = Math.max(0, text.getColumnCount(block.endLine));
            int startCol = IndentGuideGeometry.clampIndex(block.startColumn, 0, startLen);
            int endCol = IndentGuideGeometry.clampIndex(block.endColumn, 0, endLen);
            float startX = layout.getCharLayoutOffset(block.startLine, startCol, posBuf)[1];
            float endX = layout.getCharLayoutOffset(block.endLine, endCol, posBuf)[1];
            return Math.min(startX, endX);
        }
    }
}
