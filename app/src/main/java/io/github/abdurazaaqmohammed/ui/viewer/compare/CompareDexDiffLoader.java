package io.github.abdurazaaqmohammed.ui.viewer.compare;

import com.github.difflib.text.DiffRow;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.compare.core.LineDiff;

/**
 * Off-thread diff-metrics computation for {@link CompareDexActivity}.
 */
final class CompareDexDiffLoader {

    static final class DiffPayload {
        final String left;
        final String right;
        final List<LineDiff> lines;
        final int maxLen;
        final int maxNum;
        final List<Integer> diffPositions;
        final List<DiffRow.Tag> tags;

        DiffPayload(String left, String right, List<LineDiff> lines,
                    int maxLen, int maxNum, List<Integer> diffPositions, List<DiffRow.Tag> tags) {
            this.left = left;
            this.right = right;
            this.lines = lines;
            this.maxLen = maxLen;
            this.maxNum = maxNum;
            this.diffPositions = diffPositions;
            this.tags = tags;
        }
    }

    private CompareDexDiffLoader() {
    }

    static DiffPayload computeMetrics(String left, String right, List<LineDiff> built) {
        int maxLen = 0;
        int maxNum = 1;
        List<Integer> diffPositions = new ArrayList<>();
        List<DiffRow.Tag> tags = new ArrayList<>(built.size());
        for (int i = 0; i < built.size(); i++) {
            LineDiff l = built.get(i);
            if (l.oldLine != null && l.oldLine.length() > maxLen) maxLen = l.oldLine.length();
            if (l.newLine != null && l.newLine.length() > maxLen) maxLen = l.newLine.length();
            if (l.oldNumber > maxNum) maxNum = l.oldNumber;
            if (l.newNumber > maxNum) maxNum = l.newNumber;
            tags.add(l.tag);
            if (l.tag != DiffRow.Tag.EQUAL) diffPositions.add(i);
        }
        return new DiffPayload(left, right, built, maxLen, maxNum, diffPositions, tags);
    }
}
