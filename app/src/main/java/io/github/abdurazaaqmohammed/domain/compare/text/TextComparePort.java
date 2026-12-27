package io.github.abdurazaaqmohammed.domain.compare.text;

import java.util.List;

import io.github.abdurazaaqmohammed.domain.compare.core.LineDiff;
import io.github.abdurazaaqmohammed.domain.compare.core.LineFilterMode;
import io.github.abdurazaaqmohammed.domain.compare.core.LineIgnoreMode;

/** Line-by-line text comparison port backed by the shared text diff engine. */
public interface TextComparePort {

    /** Loads plain text, ABX, or binary XML (file or archive entry) into lines. */
    LoadedText loadText(String path, boolean isZip, String zipPath) throws Exception;

    List<LineDiff> buildDiff(List<String> leftRaw, boolean leftEndsWithNewline,
                             List<String> rightRaw, boolean rightEndsWithNewline,
                             LineIgnoreMode ignoreMode, boolean matchCase);

    List<LineDiff> filter(List<LineDiff> lines, LineFilterMode mode);

    List<TextDiffHunk> buildHunks(List<LineDiff> diffLines);

    String toUnifiedDiff(List<LineDiff> lines, List<String> oldRaw, List<String> newRaw,
                         String oldName, String newName,
                         boolean oldEndsWithNewline, boolean newEndsWithNewline);
}
