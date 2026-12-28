package io.github.abdurazaaqmohammed.domain.compare.axml;

/** Decoded left and right XML texts for one archive entry. */
public final class AxmlDecodedTexts {
    public final String leftText;
    public final String rightText;

    public AxmlDecodedTexts(String leftText, String rightText) {
        this.leftText = leftText == null ? "" : leftText;
        this.rightText = rightText == null ? "" : rightText;
    }
}
