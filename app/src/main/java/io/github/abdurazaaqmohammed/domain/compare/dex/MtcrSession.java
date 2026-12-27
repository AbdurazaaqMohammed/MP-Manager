package io.github.abdurazaaqmohammed.domain.compare.dex;

import java.io.Closeable;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.compare.arsc.ArscCompareOptions;
import io.github.abdurazaaqmohammed.domain.compare.core.EntryTextSource;

/** Open handle over a saved comparison archive (.mtcr / .dexdiff). */
public interface MtcrSession extends EntryTextSource, Closeable {

    boolean isArscMode();

    String getLabel1();

    String getLabel2();

    /** Non-null only when the archive metadata switches options to ARSC mode. */
    ArscCompareOptions getArscOptions();

    List<ComparedClass> differences();

    @Override
    String leftText(String type);

    @Override
    String rightText(String type);

    @Override
    void close();
}
