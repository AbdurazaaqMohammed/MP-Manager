package io.github.abdurazaaqmohammed.ui.editor.core;

import androidx.annotation.NonNull;

import java.util.concurrent.atomic.AtomicInteger;

import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.rosemoe.sora.lang.EmptyLanguage;
import io.github.rosemoe.sora.lang.analysis.AnalyzeManager;
import io.github.rosemoe.sora.lang.analysis.StyleReceiver;
import io.github.rosemoe.sora.lang.styling.MappedSpans;
import io.github.rosemoe.sora.lang.styling.SpanFactory;
import io.github.rosemoe.sora.lang.styling.Styles;
import io.github.rosemoe.sora.lang.styling.TextStyle;
import io.github.rosemoe.sora.lang.util.BaseAnalyzeManager;
import io.github.rosemoe.sora.text.CharPosition;
import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.text.ContentLine;
import io.github.rosemoe.sora.text.ContentReference;
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme;

/**
 * Single-pass O(n) off-thread JSON highlighter for large or single-line JSON files.
 * Zero regex backtracking — single-pass lightweight scanner so minified
 * files like 192 KB zh-rCN.json or 267 KB ar.json highlight in milliseconds.
 */
public final class LargeJsonLanguage extends EmptyLanguage {

    static final int MAX_TOKENIZE_CHARS = 4 * 1024 * 1024;
    private final JsonAnalyzeManager analyzeManager = new JsonAnalyzeManager();

    @NonNull
    @Override
    public AnalyzeManager getAnalyzeManager() {
        return analyzeManager;
    }

    @Override
    public void destroy() {
        analyzeManager.destroy();
    }

    static MappedSpans buildSpans(@NonNull Content content, @NonNull AtomicInteger generation, int myGen) {
        int lineCount = content.getLineCount();
        if (lineCount <= 0) return null;
        MappedSpans.Builder builder = new MappedSpans.Builder(lineCount);

        long normalStyle = TextStyle.makeStyle(EditorColorScheme.TEXT_NORMAL);
        long keyStyle = TextStyle.makeStyle(EditorColorScheme.IDENTIFIER_NAME);
        long stringStyle = TextStyle.makeStyle(EditorColorScheme.LITERAL);
        long keywordStyle = TextStyle.makeStyle(EditorColorScheme.KEYWORD);
        long numberStyle = TextStyle.makeStyle(EditorColorScheme.OPERATOR);
        long punctStyle = TextStyle.makeStyle(EditorColorScheme.FUNCTION_NAME);
        long commentStyle = TextStyle.makeStyle(EditorColorScheme.COMMENT);

        if (content.length() > MAX_TOKENIZE_CHARS) {
            for (int line = 0; line < lineCount; line++) {
                builder.add(line, SpanFactory.obtainNoExt(0, normalStyle));
            }
            builder.determine(lineCount - 1);
            return builder.build();
        }

        boolean inBlockComment = false;
        for (int line = 0; line < lineCount; line++) {
            if ((line & 255) == 0 && generation.get() != myGen) return null;
            ContentLine cl = content.getLine(line);
            int len = cl.length();
            if (len <= 0) {
                builder.add(line, SpanFactory.obtainNoExt(0, inBlockComment ? commentStyle : normalStyle));
                continue;
            }
            inBlockComment = tokenizeLine(builder, line, cl, len, inBlockComment,
                    normalStyle, keyStyle, stringStyle, keywordStyle, numberStyle, punctStyle, commentStyle,
                    generation, myGen);
            if (generation.get() != myGen) return null;
        }
        builder.determine(lineCount - 1);
        return builder.build();
    }

    private static boolean tokenizeLine(
            MappedSpans.Builder builder, int line, ContentLine text, int len, boolean inBlockComment,
            long normalStyle, long keyStyle, long stringStyle, long keywordStyle,
            long numberStyle, long punctStyle, long commentStyle,
            AtomicInteger generation, int myGen) {
        long lastStyle = -1L;
        int i = 0;
        if (inBlockComment) {
            int end = indexOfStarSlash(text, 0, len);
            lastStyle = emit(builder, line, 0, commentStyle, lastStyle);
            if (end < 0) return true;
            i = end;
        }

        while (i < len) {
            if ((i & 4095) == 0 && generation.get() != myGen) return false;
            char c = text.charAt(i);
            if (c == ' ' || c == '\t' || c == '\r') {
                i++;
                continue;
            }
            if (c == '"') {
                int end = scanStringEnd(text, i + 1, len);
                boolean isKey = isFollowedByColon(text, end, len);
                lastStyle = emit(builder, line, i, isKey ? keyStyle : stringStyle, lastStyle);
                i = end;
                continue;
            }
            if (c == '{' || c == '}' || c == '[' || c == ']' || c == ':' || c == ',') {
                lastStyle = emit(builder, line, i, punctStyle, lastStyle);
                i++;
                continue;
            }
            if (c == '/' && i + 1 < len) {
                char next = text.charAt(i + 1);
                if (next == '/') {
                    emit(builder, line, i, commentStyle, lastStyle);
                    return false;
                }
                if (next == '*') {
                    lastStyle = emit(builder, line, i, commentStyle, lastStyle);
                    int end = indexOfStarSlash(text, i + 2, len);
                    if (end < 0) return true;
                    i = end;
                    continue;
                }
            }
            if (c == '-' || (c >= '0' && c <= '9')) {
                int start = i;
                i = scanNumberEnd(text, i, len);
                lastStyle = emit(builder, line, start, numberStyle, lastStyle);
                continue;
            }
            if (isWordStart(c)) {
                int start = i;
                i++;
                while (i < len && isWordPart(text.charAt(i))) i++;
                boolean kw = matchesKeyword(text, start, i - start);
                lastStyle = emit(builder, line, start, kw ? keywordStyle : normalStyle, lastStyle);
                continue;
            }
            lastStyle = emit(builder, line, i, normalStyle, lastStyle);
            i++;
        }
        if (lastStyle == -1L) {
            builder.add(line, SpanFactory.obtainNoExt(0, normalStyle));
        }
        return false;
    }

    private static int scanStringEnd(ContentLine text, int start, int len) {
        int i = start;
        while (i < len) {
            char c = text.charAt(i++);
            if (c == '\\') {
                if (i < len) i++;
            } else if (c == '"') {
                return i;
            }
        }
        return len;
    }

    private static boolean isFollowedByColon(ContentLine text, int from, int len) {
        int i = from;
        while (i < len) {
            char c = text.charAt(i);
            if (c == ' ' || c == '\t' || c == '\r') {
                i++;
                continue;
            }
            return c == ':';
        }
        return false;
    }

    private static int scanNumberEnd(ContentLine text, int start, int len) {
        int i = start;
        if (text.charAt(i) == '-') i++;
        while (i < len) {
            char c = text.charAt(i);
            if ((c >= '0' && c <= '9') || c == '.' || c == 'e' || c == 'E' || c == '+' || c == '-') {
                i++;
            } else {
                break;
            }
        }
        return Math.max(start + 1, i);
    }

    private static int indexOfStarSlash(ContentLine text, int start, int len) {
        for (int i = start; i + 1 < len; i++) {
            if (text.charAt(i) == '*' && text.charAt(i + 1) == '/') {
                return i + 2;
            }
        }
        return -1;
    }

    private static boolean isWordStart(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c == '_';
    }

    private static boolean isWordPart(char c) {
        return isWordStart(c) || (c >= '0' && c <= '9');
    }

    private static boolean matchesKeyword(ContentLine text, int start, int count) {
        if (count == 4) {
            return (text.charAt(start) == 't' && text.charAt(start + 1) == 'r'
                    && text.charAt(start + 2) == 'u' && text.charAt(start + 3) == 'e')
                    || (text.charAt(start) == 'n' && text.charAt(start + 1) == 'u'
                    && text.charAt(start + 2) == 'l' && text.charAt(start + 3) == 'l');
        }
        return count == 5 && text.charAt(start) == 'f' && text.charAt(start + 1) == 'a'
                && text.charAt(start + 2) == 'l' && text.charAt(start + 3) == 's'
                && text.charAt(start + 4) == 'e';
    }

    private static long emit(MappedSpans.Builder builder, int line, int col, long style, long lastStyle) {
        if (style != lastStyle) {
            builder.add(line, SpanFactory.obtainNoExt(col, style));
        }
        return style;
    }

    private static final class JsonAnalyzeManager extends BaseAnalyzeManager {
        private static final long EDIT_DEBOUNCE_MS = 180L;
        private final AtomicInteger generation = new AtomicInteger();
        private final Runnable debouncedAnalyze = this::dispatchAnalyze;
        private volatile boolean destroyed;

        @Override
        public void insert(@NonNull CharPosition start, @NonNull CharPosition end, @NonNull CharSequence s) {
            scheduleDebounced();
        }

        @Override
        public void delete(@NonNull CharPosition start, @NonNull CharPosition end, @NonNull CharSequence s) {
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
            final int myGen = generation.incrementAndGet();
            if (destroyed) return;
            AppExecutors.io().execute(() -> {
                if (destroyed || generation.get() != myGen) return;
                StyleReceiver receiver = getReceiver();
                ContentReference ref = getContentRef();
                if (receiver == null || ref == null) return;
                Content content = ref.getReference();
                if (content == null) return;
                try {
                    MappedSpans spans = buildSpans(content, generation, myGen);
                    if (spans == null || destroyed || generation.get() != myGen) return;
                    receiver.setStyles(this, new Styles(spans));
                } catch (IndexOutOfBoundsException | IllegalStateException ignored) {
                    // Concurrent edit resized the buffer; follow-up edit schedules a fresh pass.
                }
            });
        }
    }
}
