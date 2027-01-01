package io.github.abdurazaaqmohammed.domain.compare.core;

/** Supplies the left and right text of one compared entry (smali, ARSC leaf, or archive member). */
public interface EntryTextSource {
    String leftText(String key) throws Exception;

    String rightText(String key) throws Exception;
}
