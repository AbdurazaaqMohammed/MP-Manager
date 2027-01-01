package io.github.abdurazaaqmohammed.domain.compare.text;

import com.github.difflib.text.DiffRow;

/** Contiguous hunk mapping real 0-based line ranges between left and right sides. */
public final class TextDiffHunk {
    public final DiffRow.Tag tag;
    public final int leftStart;
    public final int leftEnd;
    public final int rightStart;
    public final int rightEnd;
    public final int firstDiffIndex;

    public TextDiffHunk(DiffRow.Tag tag, int leftStart, int leftEnd,
                        int rightStart, int rightEnd, int firstDiffIndex) {
        this.tag = tag;
        this.leftStart = leftStart;
        this.leftEnd = leftEnd;
        this.rightStart = rightStart;
        this.rightEnd = rightEnd;
        this.firstDiffIndex = firstDiffIndex;
    }
}
