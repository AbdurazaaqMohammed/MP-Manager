package io.github.abdurazaaqmohammed.domain.compare.core;

import com.github.difflib.text.DiffRow;

/** One rendered line-diff row with original 1-based line numbers (0 = absent side). */
public final class LineDiff {
    public final DiffRow.Tag tag;
    public final String oldLine;
    public final String newLine;
    public final int oldNumber;
    public final int newNumber;

    public LineDiff(DiffRow.Tag tag, String oldLine, String newLine, int oldNumber, int newNumber) {
        this.tag = tag;
        this.oldLine = oldLine;
        this.newLine = newLine;
        this.oldNumber = oldNumber;
        this.newNumber = newNumber;
    }

    public boolean isEqual() {
        return tag == DiffRow.Tag.EQUAL;
    }
}
