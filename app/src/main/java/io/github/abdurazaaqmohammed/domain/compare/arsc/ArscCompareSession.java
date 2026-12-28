package io.github.abdurazaaqmohammed.domain.compare.arsc;

import java.io.File;
import java.io.IOException;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.compare.core.CompareProgress;
import io.github.abdurazaaqmohammed.domain.compare.core.EntryTextSource;

/** Stateful handle over two loaded resource tables. */
public interface ArscCompareSession extends EntryTextSource {

    void setOptions(ArscCompareOptions options);

    void loadLeft(File file, CompareProgress progress) throws IOException;

    void loadRight(File file, CompareProgress progress) throws IOException;

    List<ArscComparedEntry> computeDifferences(CompareProgress progress) throws Exception;

    @Override
    String leftText(String path);

    @Override
    String rightText(String path);

    void release();

    void close();
}
