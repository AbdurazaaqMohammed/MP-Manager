package io.github.abdurazaaqmohammed.ui.editor;

import android.os.Bundle;

import androidx.annotation.NonNull;

import io.github.abdurazaaqmohammed.feature.apk.ArscResourceText;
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

import java.util.List;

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

    private static final class ArscAnalyzeManager extends BaseAnalyzeManager {

        private final CodeEditor editor;

        ArscAnalyzeManager(CodeEditor editor) {
            this.editor = editor;
        }

        @Override
        public void reset(@NonNull ContentReference content, @NonNull Bundle extraArguments) {
            super.reset(content, extraArguments);
            analyze();
        }

        @Override
        public void insert(@NonNull io.github.rosemoe.sora.text.CharPosition start,
                           @NonNull io.github.rosemoe.sora.text.CharPosition end,
                           @NonNull CharSequence insertedContent) {
            analyze();
        }

        @Override
        public void delete(@NonNull io.github.rosemoe.sora.text.CharPosition start,
                           @NonNull io.github.rosemoe.sora.text.CharPosition end,
                           @NonNull CharSequence deletedContent) {
            analyze();
        }

        @Override
        public void rerun() {
            analyze();
        }

        private void analyze() {
            StyleReceiver receiver = getReceiver();
            ContentReference ref = getContentRef();
            if (receiver == null || ref == null) return;
            Content content = ref.getReference();
            if (content == null) return;

            int lineCount = content.getLineCount();
            MappedSpans.Builder builder = new MappedSpans.Builder(lineCount);
            builder.determine(lineCount);

            EditorColorScheme scheme = editor == null ? null : editor.getColorScheme();
            applyColors(scheme);

            long tagStyle = TextStyle.makeStyle(TAG_COLOR_ID);
            long attrStyle = TextStyle.makeStyle(ATTR_COLOR_ID);
            long normal = TextStyle.makeStyle(EditorColorScheme.TEXT_NORMAL);

            for (int line = 0; line < lineCount; line++) {
                CharSequence seq = content.getLine(line);
                String text = seq == null ? "" : seq.toString();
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
            receiver.setStyles(this, new Styles(builder.build()));
        }
    }
}
