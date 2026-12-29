package io.github.abdurazaaqmohammed.ui.editor.core;

import androidx.annotation.NonNull;

import java.util.HashSet;
import java.util.Set;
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
import io.github.rosemoe.sora.text.ContentReference;
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme;

/**
 * Lightweight off-thread Python highlighter for large files.
 *
 * <p>Skips lines longer than {@link #MAX_TOKENIZE_LINE_LENGTH} in constant time so files with
 * embedded single-line HTML or base64 literals keep fast open and scroll times without dropping
 * back to Plain Text.</p>
 */
public final class LargePythonLanguage extends EmptyLanguage {

    static final int MAX_TOKENIZE_LINE_LENGTH = 2048;

    private static final Set<String> KEYWORDS = new HashSet<>();
    private static final Set<String> CONSTANTS = new HashSet<>();

    static {
        String[] kw = {
                "def", "class", "import", "from", "return", "if", "elif", "else",
                "for", "while", "try", "except", "finally", "with", "as", "pass",
                "break", "continue", "raise", "yield", "lambda", "and", "or", "not",
                "in", "is", "global", "nonlocal", "assert", "del", "async", "await",
                "match", "case"
        };
        for (String s : kw) KEYWORDS.add(s);
        CONSTANTS.add("True");
        CONSTANTS.add("False");
        CONSTANTS.add("None");
        CONSTANTS.add("self");
        CONSTANTS.add("cls");
    }

    private final PythonAnalyzeManager analyzeManager = new PythonAnalyzeManager();

    @NonNull
    @Override
    public AnalyzeManager getAnalyzeManager() {
        return analyzeManager;
    }

    @Override
    public void destroy() {
        analyzeManager.destroy();
    }

    /** Tokenizes Python content line-by-line into coalesced spans using theme color IDs. */
    static MappedSpans buildSpans(@NonNull Content content, @NonNull AtomicInteger generation, int myGen) {
        int lineCount = content.getLineCount();
        if (lineCount <= 0) return null;
        MappedSpans.Builder builder = new MappedSpans.Builder(lineCount);

        long normalStyle = TextStyle.makeStyle(EditorColorScheme.TEXT_NORMAL);
        long commentStyle = TextStyle.makeStyle(EditorColorScheme.COMMENT);
        long stringStyle = TextStyle.makeStyle(EditorColorScheme.LITERAL);
        long keywordStyle = TextStyle.makeStyle(EditorColorScheme.KEYWORD);
        long funcStyle = TextStyle.makeStyle(EditorColorScheme.FUNCTION_NAME);
        long identVarStyle = TextStyle.makeStyle(EditorColorScheme.IDENTIFIER_VAR);
        long operatorStyle = TextStyle.makeStyle(EditorColorScheme.OPERATOR);
        long annotationStyle = TextStyle.makeStyle(EditorColorScheme.IDENTIFIER_NAME);

        // 0 = none, 1 = triple single quote, 2 = triple double quote
        int tripleState = 0;
        for (int line = 0; line < lineCount; line++) {
            if ((line & 255) == 0 && generation.get() != myGen) return null;
            int len = content.getColumnCount(line);
            if (len <= 0) {
                builder.add(line, SpanFactory.obtainNoExt(0, normalStyle));
                continue;
            }
            if (len > MAX_TOKENIZE_LINE_LENGTH) {
                builder.add(line, SpanFactory.obtainNoExt(0, tripleState != 0 ? stringStyle : normalStyle));
                continue;
            }
            String text = content.getLineString(line);
            int actualLen = text.length();
            if (actualLen <= 0) {
                builder.add(line, SpanFactory.obtainNoExt(0, normalStyle));
                continue;
            }
            tripleState = tokenizeLine(
                    builder, line, text, actualLen, tripleState,
                    normalStyle, commentStyle, stringStyle, keywordStyle,
                    funcStyle, identVarStyle, operatorStyle, annotationStyle);
        }
        builder.determine(lineCount - 1);
        return builder.build();
    }

    private static int tokenizeLine(
            MappedSpans.Builder builder,
            int line,
            String text,
            int len,
            int tripleState,
            long normalStyle,
            long commentStyle,
            long stringStyle,
            long keywordStyle,
            long funcStyle,
            long identVarStyle,
            long operatorStyle,
            long annotationStyle) {
        long lastStyle = -1L;
        boolean expectName = false;
        int i = 0;

        if (tripleState != 0) {
            char quote = tripleState == 1 ? '\'' : '"';
            int end = findTripleClose(text, 0, len, quote);
            lastStyle = emit(builder, line, 0, stringStyle, lastStyle);
            if (end < 0) {
                return tripleState;
            }
            i = end;
            tripleState = 0;
        }

        while (i < len) {
            char c = text.charAt(i);
            if (c == ' ' || c == '\t') {
                i++;
                continue;
            }
            if (c == '#') {
                emit(builder, line, i, commentStyle, lastStyle);
                return 0;
            }
            if (c == '\'' || c == '"') {
                int end = scanString(text, i, len, c);
                lastStyle = emit(builder, line, i, stringStyle, lastStyle);
                expectName = false;
                if (end < 0) {
                    return c == '\'' ? 1 : 2;
                }
                i = end;
                continue;
            }
            if (c == '@' && i + 1 < len && isIdentStart(text.charAt(i + 1))) {
                int start = i++;
                while (i < len && (isIdentPart(text.charAt(i)) || text.charAt(i) == '.')) i++;
                lastStyle = emit(builder, line, start, annotationStyle, lastStyle);
                expectName = false;
                continue;
            }
            if (isIdentStart(c)) {
                int start = i;
                // Handle string prefixes such as r"...", f'...', b"""..."""
                if (isStringPrefixStart(c)) {
                    int p = i + 1;
                    if (p < len && isStringPrefixSecond(c, text.charAt(p))) p++;
                    if (p < len && (text.charAt(p) == '\'' || text.charAt(p) == '"')) {
                        char q = text.charAt(p);
                        int end = scanString(text, p, len, q);
                        lastStyle = emit(builder, line, start, stringStyle, lastStyle);
                        expectName = false;
                        if (end < 0) {
                            return q == '\'' ? 1 : 2;
                        }
                        i = end;
                        continue;
                    }
                }
                i++;
                while (i < len && isIdentPart(text.charAt(i))) i++;
                String word = text.substring(start, i);
                long style;
                if (expectName) {
                    style = funcStyle;
                    expectName = false;
                } else if (KEYWORDS.contains(word)) {
                    style = keywordStyle;
                    expectName = "def".equals(word) || "class".equals(word);
                } else if (CONSTANTS.contains(word)) {
                    style = identVarStyle;
                } else {
                    style = normalStyle;
                }
                lastStyle = emit(builder, line, start, style, lastStyle);
                continue;
            }
            if (c >= '0' && c <= '9') {
                int start = i++;
                while (i < len && (isHexOrNumChar(text.charAt(i)))) i++;
                lastStyle = emit(builder, line, start, stringStyle, lastStyle);
                expectName = false;
                continue;
            }
            if (isOperator(c)) {
                lastStyle = emit(builder, line, i, operatorStyle, lastStyle);
                expectName = false;
                i++;
                continue;
            }
            lastStyle = emit(builder, line, i, normalStyle, lastStyle);
            i++;
        }
        if (lastStyle == -1L) {
            builder.add(line, SpanFactory.obtainNoExt(0, normalStyle));
        }
        return tripleState;
    }

    private static long emit(MappedSpans.Builder builder, int line, int col, long style, long lastStyle) {
        if (lastStyle == -1L && col > 0) {
            builder.add(line, SpanFactory.obtainNoExt(0, TextStyle.makeStyle(EditorColorScheme.TEXT_NORMAL)));
        }
        if (style != lastStyle || lastStyle == -1L) {
            builder.add(line, SpanFactory.obtainNoExt(col, style));
        }
        return style;
    }

    private static int scanString(String text, int start, int len, char quote) {
        boolean isTriple = start + 2 < len
                && text.charAt(start + 1) == quote
                && text.charAt(start + 2) == quote;
        if (isTriple) {
            return findTripleClose(text, start + 3, len, quote);
        }
        int i = start + 1;
        while (i < len) {
            char c = text.charAt(i);
            if (c == '\\') {
                i += 2;
                continue;
            }
            if (c == quote) return i + 1;
            i++;
        }
        return len;
    }

    private static int findTripleClose(String text, int start, int len, char quote) {
        int i = start;
        while (i < len) {
            char c = text.charAt(i);
            if (c == '\\') {
                i += 2;
                continue;
            }
            if (c == quote && i + 2 < len
                    && text.charAt(i + 1) == quote
                    && text.charAt(i + 2) == quote) {
                return i + 3;
            }
            i++;
        }
        return -1;
    }

    private static boolean isIdentStart(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c == '_';
    }

    private static boolean isIdentPart(char c) {
        return isIdentStart(c) || (c >= '0' && c <= '9');
    }

    private static boolean isStringPrefixStart(char c) {
        return c == 'r' || c == 'R' || c == 'u' || c == 'U'
                || c == 'b' || c == 'B' || c == 'f' || c == 'F';
    }

    private static boolean isStringPrefixSecond(char first, char second) {
        char f = Character.toLowerCase(first);
        char s = Character.toLowerCase(second);
        return (f == 'r' && (s == 'b' || s == 'f'))
                || (f == 'b' && s == 'r')
                || (f == 'f' && s == 'r');
    }

    private static boolean isHexOrNumChar(char c) {
        return (c >= '0' && c <= '9')
                || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F')
                || c == '.' || c == '_' || c == 'x' || c == 'X'
                || c == 'o' || c == 'O' || c == 'b' || c == 'B' || c == 'j' || c == 'J';
    }

    private static boolean isOperator(char c) {
        return c == '+' || c == '-' || c == '*' || c == '/' || c == '%'
                || c == '=' || c == '!' || c == '<' || c == '>'
                || c == '&' || c == '|' || c == '^' || c == '~' || c == ':';
    }

    private static final class PythonAnalyzeManager extends BaseAnalyzeManager {

        private static final long EDIT_DEBOUNCE_MS = 150L;
        private final AtomicInteger generation = new AtomicInteger();
        private final Runnable debouncedAnalyze = this::dispatchAnalyze;
        private volatile boolean destroyed;

        @Override
        public void insert(@NonNull CharPosition start,
                           @NonNull CharPosition end,
                           @NonNull CharSequence insertedContent) {
            scheduleDebounced();
        }

        @Override
        public void delete(@NonNull CharPosition start,
                           @NonNull CharPosition end,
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
                    // Concurrent edit resized the buffer; the follow-up edit schedules a fresh pass.
                }
            });
        }
    }
}
