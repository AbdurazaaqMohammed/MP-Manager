package io.github.abdurazaaqmohammed.ui.editor.core;

import androidx.annotation.NonNull;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.abdurazaaqmohammed.domain.editor.arsc.ArscResourceText;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.rosemoe.sora.lang.EmptyLanguage;
import io.github.rosemoe.sora.lang.analysis.StyleReceiver;
import io.github.rosemoe.sora.lang.styling.MappedSpans;
import io.github.rosemoe.sora.lang.styling.SpanFactory;
import io.github.rosemoe.sora.lang.styling.Styles;
import io.github.rosemoe.sora.lang.styling.TextStyle;
import io.github.rosemoe.sora.lang.util.BaseAnalyzeManager;
import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.text.ContentReference;
import io.github.rosemoe.sora.widget.CodeEditor;
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme;

/**
 * Highlighting for the ARSC resource text editor only. Deliberately not a
 * general XML language: MT Manager-style resource lines get yellow tags and
 * green attribute assignments while the resource name and text stay default.
 *
 * <p>The color IDs are outside the range used by ColorPreviewHelper's dynamic
 * colors (10k..260k) and below TextStyle's 19-bit limit.</p>
 */
public final class ArscResourceLanguage extends EmptyLanguage {

    static final int TAG_COLOR_ID = 500101;
    static final int ATTR_COLOR_ID = 500102;
    static final int MAX_TOKENIZE_LINE_LENGTH = 2048;

    private static final int TAG_LIGHT = 0xFF9A7B00;
    private static final int TAG_DARK = 0xFFFFD54F;
    private static final int ATTR_LIGHT = 0xFF2E7D32;
    private static final int ATTR_DARK = 0xFF81C784;

    private final ArscAnalyzeManager analyzeManager;

    public ArscResourceLanguage(@NonNull CodeEditor editor) {
        this.analyzeManager = new ArscAnalyzeManager(editor);
    }

    @NonNull
    @Override
    public io.github.rosemoe.sora.lang.analysis.AnalyzeManager getAnalyzeManager() {
        return analyzeManager;
    }

    @Override
    public void destroy() {
        analyzeManager.destroy();
    }

    /**
     * Registers the two custom foreground colors on the current scheme. Called
     * after every scheme replacement (theme or preference refresh), not just
     * during analysis, so a fresh scheme never drops the colors.
     */
    public static void applyColors(EditorColorScheme scheme) {
        if (scheme == null) return;
        boolean dark = scheme.isDark();
        scheme.setColor(TAG_COLOR_ID, dark ? TAG_DARK : TAG_LIGHT);
        scheme.setColor(ATTR_COLOR_ID, dark ? ATTR_DARK : ATTR_LIGHT);
    }

    /** Build spans in ascending line order; determine() finalizes the last line index. */
    static MappedSpans buildSpans(Content content) {
        return buildSpans(content, new AtomicInteger(), 0);
    }

    static MappedSpans buildSpans(Content content, @NonNull AtomicInteger generation, int myGen) {
        int lineCount = content.getLineCount();
        if (lineCount <= 0) return null;
        MappedSpans.Builder builder = new MappedSpans.Builder(lineCount);
        long tagStyle = TextStyle.makeStyle(TAG_COLOR_ID);
        long attrStyle = TextStyle.makeStyle(ATTR_COLOR_ID);
        long normal = TextStyle.makeStyle(EditorColorScheme.TEXT_NORMAL);

        for (int line = 0; line < lineCount; line++) {
            if ((line & 255) == 0 && generation.get() != myGen) return null;
            int colCount = content.getColumnCount(line);
            if (colCount <= 0 || colCount > MAX_TOKENIZE_LINE_LENGTH) {
                builder.add(line, SpanFactory.obtainNoExt(0, normal));
                continue;
            }
            String text = content.getLine(line).toString();
            List<ArscResourceText.Token> tokens = ArscResourceText.tokenize(text);
            if (tokens.isEmpty()) {
                builder.add(line, SpanFactory.obtainNoExt(0, normal));
                continue;
            }
            for (ArscResourceText.Token token : tokens) {
                long style = switch (token.kind) {
                    case TAG_OPEN, BRACKET, TAG_CLOSE -> tagStyle;
                    case ATTR_ASSIGN -> attrStyle;
                    default -> normal;
                };
                builder.add(line, SpanFactory.obtainNoExt(token.start, style));
            }
        }
        builder.determine(lineCount - 1);
        return builder.build();
    }

    private static final class ArscAnalyzeManager extends BaseAnalyzeManager {

        private static final long EDIT_DEBOUNCE_MS = 150L;
        private final CodeEditor editor;
        private final AtomicInteger generation = new AtomicInteger();
        private final Runnable debouncedAnalyze = this::dispatchAnalyze;
        private volatile boolean destroyed;

        ArscAnalyzeManager(CodeEditor editor) {
            this.editor = editor;
        }

        @Override
        public void insert(@NonNull io.github.rosemoe.sora.text.CharPosition start,
                           @NonNull io.github.rosemoe.sora.text.CharPosition end,
                           @NonNull CharSequence insertedContent) {
            scheduleDebounced();
        }

        @Override
        public void delete(@NonNull io.github.rosemoe.sora.text.CharPosition start,
                           @NonNull io.github.rosemoe.sora.text.CharPosition end,
                           @NonNull CharSequence deletedContent) {
            scheduleDebounced();
        }

        @Override
        public void rerun() {
            AppExecutors.mainHandler().removeCallbacks(debouncedAnalyze);
            dispatchAnalyze();
        }

        @Override
        public void destroy() {
            destroyed = true;
            generation.incrementAndGet();
            AppExecutors.mainHandler().removeCallbacks(debouncedAnalyze);
            super.destroy();
        }

        private void scheduleDebounced() {
            if (destroyed) return;
            generation.incrementAndGet();
            AppExecutors.mainHandler().removeCallbacks(debouncedAnalyze);
            AppExecutors.mainHandler().postDelayed(debouncedAnalyze, EDIT_DEBOUNCE_MS);
        }

        private void dispatchAnalyze() {
            if (destroyed) return;
            final StyleReceiver receiver = getReceiver();
            final ContentReference ref = getContentRef();
            if (receiver == null || ref == null) return;
            final Content content = ref.getReference();
            if (content == null) return;

            EditorColorScheme scheme = editor == null ? null : editor.getColorScheme();
            applyColors(scheme);
            final int myGen = generation.incrementAndGet();
            AppExecutors.io().execute(() -> {
                if (destroyed || generation.get() != myGen) return;
                MappedSpans spans;
                try {
                    spans = buildSpans(content, generation, myGen);
                } catch (IndexOutOfBoundsException | IllegalStateException ignored) {
                    // Concurrent edit resized the buffer; the follow-up edit schedules a fresh pass.
                    return;
                }
                if (spans == null || destroyed || generation.get() != myGen) return;
                receiver.setStyles(this, new Styles(spans));
            });
        }
    }
}
