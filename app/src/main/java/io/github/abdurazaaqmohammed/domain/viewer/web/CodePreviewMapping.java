package io.github.abdurazaaqmohammed.domain.viewer.web;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.domain.editor.text.CodePreviewMapperRules;

import static io.github.abdurazaaqmohammed.domain.viewer.web.CssCursorMapper.mapCssCursor;
import static io.github.abdurazaaqmohammed.domain.viewer.web.HtmlCursorMapper.mapHtmlCursor;
import static io.github.abdurazaaqmohammed.domain.viewer.web.JsCursorMapper.mapJsCursor;

/**
 * Pure, dependency-free mapper between source code positions (HTML, CSS, inline styles, JS DOM queries)
 * and DOM elements in the live WebView preview, plus reverse element-to-source line lookup.
 *
 * <p>Origin: feature/webpreview/livecoding/CodePreviewMapper.java:18-116,497-509,737-749.
 */
public final class CodePreviewMapping {

    /** Origin: CodePreviewMapper.java:24-29. */
    public enum SourceKind {
        HTML,
        CSS,
        JS,
        OTHER
    }

    /** Origin: CodePreviewMapper.java:31-52. */
    public static final class MappingResult {
        public final boolean visualMappable;
        public final boolean matchMultiple;
        public final String cssSelector;
        public final String displayLabel;
        public final SourceKind sourceKind;
        public final int sourceLine1Based;

        public MappingResult(boolean visualMappable,
                             boolean matchMultiple,
                             String cssSelector,
                             String displayLabel,
                             SourceKind sourceKind,
                             int sourceLine1Based) {
            this.visualMappable = visualMappable;
            this.matchMultiple = matchMultiple;
            this.cssSelector = cssSelector == null ? "" : cssSelector;
            this.displayLabel = displayLabel == null ? "" : displayLabel;
            this.sourceKind = sourceKind;
            this.sourceLine1Based = sourceLine1Based;
        }
    }

    /** Origin: CodePreviewMapper.java:54-72. */
    public static final class HtmlElementTarget {
        public final String tagName;
        public final String id;
        public final String className;
        public final String textSnippet;
        public final List<String> structuralPath; // e.g. ["body:1", "div:2", "button:1"]

        public HtmlElementTarget(String tagName,
                                 String id,
                                 String className,
                                 String textSnippet,
                                 List<String> structuralPath) {
            this.tagName = tagName == null ? "" : tagName.toLowerCase(Locale.ROOT);
            this.id = id == null ? "" : id;
            this.className = className == null ? "" : className;
            this.textSnippet = textSnippet == null ? "" : textSnippet.trim();
            this.structuralPath = structuralPath != null ? structuralPath : new ArrayList<>();
        }
    }

    /** Origin: CodePreviewMapper.java:74-84. */
    public static final class SourceLocation {
        public final int line1Based;
        public final int column0Based;
        public final String tagName;

        public SourceLocation(int line1Based, int column0Based, String tagName) {
            this.line1Based = Math.max(1, line1Based);
            this.column0Based = Math.max(0, column0Based);
            this.tagName = tagName;
        }
    }

    private CodePreviewMapping() {}

    /** Origin: CodePreviewMapper.java:104-116. */
    public static MappingResult mapCursorToPreview(String filePath, String content, int line1Based, int column0Based) {
        if (content == null || content.isEmpty()) {
            return new MappingResult(false, false, "", "", SourceKind.OTHER, Math.max(1, line1Based));
        }
        int offset = lineColumnToOffset(content, line1Based, column0Based);
        WorkspaceStateManager.LangType lang = WorkspaceStateManager.detectLanguage(filePath);
        return switch (lang) {
            case HTML, SVG -> mapHtmlCursor(content, offset, line1Based);
            case CSS -> mapCssCursor(content, offset, line1Based);
            case JS -> mapJsCursor(content, offset, line1Based);
            default -> new MappingResult(false, false, "", "", SourceKind.OTHER, line1Based);
        };
    }

    /** Origin: CodePreviewMapper.java:497-509. Shared with HtmlCursorMapper and JsCursorMapper. */
    static String escapeCssIdent(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '-' || c == '_') {
                sb.append(c);
            } else {
                sb.append('\\').append(c);
            }
        }
        return sb.toString();
    }

    /** Origin: CodePreviewMapper.java:737-746. */
    public static int lineColumnToOffset(String text, int line1Based, int column0Based) {
        int targetLine = Math.max(1, line1Based);
        int curLine = 1;
        int i = 0;
        while (i < text.length() && curLine < targetLine) {
            if (text.charAt(i) == '\n') curLine++;
            i++;
        }
        return Math.min(text.length(), i + Math.max(0, column0Based));
    }

    /** Origin: CodePreviewMapper.java:747-749. */
    static int offsetToLine1Based(String text, int offset) {
        return CodePreviewMapperRules.defaultInstance.offsetToLine1Based(text, offset);
    }
}
