package io.github.abdurazaaqmohammed.domain.viewer.web;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.domain.editor.text.CodePreviewMapperRules;
import io.github.abdurazaaqmohammed.domain.viewer.web.CodePreviewMapping.MappingResult;
import io.github.abdurazaaqmohammed.domain.viewer.web.CodePreviewMapping.SourceKind;

import static io.github.abdurazaaqmohammed.domain.viewer.web.CodePreviewMapping.escapeCssIdent;

/**
 * JS cursor mapping for the live preview: DOM query detection with an honest non-visual fallback.
 *
 * <p>Origin: feature/webpreview/livecoding/CodePreviewMapper.java:96-99,671-735.
 */
public final class JsCursorMapper {

    /** Origin: CodePreviewMapper.java:96. */
    private static final Pattern JS_GET_BY_ID = Pattern.compile("getElementById\\s*\\(\\s*['\"]([A-Za-z0-9_:\\-]+)['\"]\\s*\\)");
    /** Origin: CodePreviewMapper.java:97. */
    private static final Pattern JS_QUERY_SELECTOR = Pattern.compile("querySelector(?:All)?\\s*\\(\\s*(['\"])((?:\\\\.|(?!\\1).)+)\\1\\s*\\)");
    /** Origin: CodePreviewMapper.java:98. */
    private static final Pattern JS_GET_BY_CLASS = Pattern.compile("getElementsByClassName\\s*\\(\\s*['\"]([^'\"]+)['\"]\\s*\\)");
    /** Origin: CodePreviewMapper.java:99. */
    private static final Pattern JS_FUNC_HEADER = Pattern.compile("(?:function\\s+([A-Za-z0-9_$]+)|(?:const|let|var)\\s+([A-Za-z0-9_$]+)\\s*=\\s*(?:async\\s*)?(?:\\([^)]*\\)|[A-Za-z0-9_$]+)\\s*=>|([A-Za-z0-9_$]+)\\s*\\([^)]*\\)\\s*\\{)");

    private JsCursorMapper() {}

    // --- JS mapping ---

    /** Origin: CodePreviewMapper.java:673-675. */
    static MappingResult mapJsCursor(String js, int offset, int line1Based) {
        return mapJsCursor(js, offset, line1Based, 0);
    }

    /** Origin: CodePreviewMapper.java:677-712. */
    static MappingResult mapJsCursor(String js, int offset, int localLine1Based, int baseLineOffset) {
        int absLine = baseLineOffset + localLine1Based;
        String currentLine = extractLineAtOffset(js, offset);

        Matcher mId = JS_GET_BY_ID.matcher(currentLine);
        if (mId.find()) {
            String sel = "#" + escapeCssIdent(mId.group(1));
            return new MappingResult(true, false, sel, sel, SourceKind.JS, absLine);
        }

        Matcher mQs = JS_QUERY_SELECTOR.matcher(currentLine);
        if (mQs.find()) {
            String rawSel = mQs.group(2).trim();
            if (!rawSel.isEmpty() && !rawSel.contains("${")) {
                boolean multi = currentLine.contains("querySelectorAll");
                return new MappingResult(true, multi, rawSel, rawSel, SourceKind.JS, absLine);
            }
        }

        Matcher mCls = JS_GET_BY_CLASS.matcher(currentLine);
        if (mCls.find()) {
            String[] cls = mCls.group(1).trim().split("\\s+");
            StringBuilder sel = new StringBuilder();
            for (String c : cls) {
                if (!c.isEmpty()) sel.append('.').append(escapeCssIdent(c));
            }
            if (sel.length() > 0) {
                return new MappingResult(true, true, sel.toString(), sel.toString(), SourceKind.JS, absLine);
            }
        }

        // Honest non-visual fallback: identify enclosing JS function name if present
        String funcName = findEnclosingJsFunctionName(js, offset);
        String label = funcName.isEmpty() ? "" : funcName + "()";
        return new MappingResult(false, false, "", label, SourceKind.JS, absLine);
    }

    /** Origin: CodePreviewMapper.java:714-716. */
    private static String extractLineAtOffset(String text, int offset) {
        return CodePreviewMapperRules.defaultInstance.extractLineAtOffset(text, offset);
    }

    /** Origin: CodePreviewMapper.java:718-735. */
    private static String findEnclosingJsFunctionName(String js, int offset) {
        int scanStart = Math.max(0, offset - 2000);
        String window = js.substring(scanStart, Math.min(js.length(), offset));
        Matcher m = JS_FUNC_HEADER.matcher(window);
        String last = "";
        while (m.find()) {
            for (int g = 1; g <= 3; g++) {
                String cand = m.group(g);
                if (cand != null && !cand.isEmpty()
                        && !"if".equals(cand) && !"for".equals(cand)
                        && !"while".equals(cand) && !"switch".equals(cand) && !"catch".equals(cand)) {
                    last = cand;
                    break;
                }
            }
        }
        return last;
    }
}
