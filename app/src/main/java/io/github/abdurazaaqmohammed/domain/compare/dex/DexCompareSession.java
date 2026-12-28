package io.github.abdurazaaqmohammed.domain.compare.dex;

import java.io.File;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.compare.core.CompareProgress;
import io.github.abdurazaaqmohammed.domain.compare.core.EntryTextSource;

/** Stateful handle over two loaded sets of DEX classes. */
public interface DexCompareSession extends EntryTextSource {

    void setOptions(DexCompareOptions options);

    DexCompareOptions getOptions();

    void loadLeft(List<File> files, File cacheDir, CompareProgress progress) throws Exception;

    void loadRight(List<File> files, File cacheDir, CompareProgress progress) throws Exception;

    List<ComparedClass> computeDifferences(CompareProgress progress) throws Exception;

    String smaliLeft(String type) throws Exception;

    String smaliRight(String type) throws Exception;

    @Override
    String leftText(String type) throws Exception;

    @Override
    String rightText(String type) throws Exception;

    boolean hasType(String type, boolean leftSide);

    void close();
}
