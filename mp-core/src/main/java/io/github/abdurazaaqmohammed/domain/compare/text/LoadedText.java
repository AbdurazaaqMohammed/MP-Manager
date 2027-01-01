package io.github.abdurazaaqmohammed.domain.compare.text;

import java.util.List;

/** Raw lines of one compared side plus whether the content ends with a line terminator. */
public final class LoadedText {
    public final List<String> lines;
    public final boolean endsWithNewline;

    public LoadedText(List<String> lines, boolean endsWithNewline) {
        this.lines = lines;
        this.endsWithNewline = endsWithNewline;
    }
}
