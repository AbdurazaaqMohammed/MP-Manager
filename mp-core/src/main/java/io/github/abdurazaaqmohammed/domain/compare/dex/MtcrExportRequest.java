package io.github.abdurazaaqmohammed.domain.compare.dex;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.compare.arsc.ArscCompareOptions;

/** Parameters for writing a saved comparison archive (.mtcr). */
public final class MtcrExportRequest {
    public final File outFile;
    public final boolean arscMode;
    public final List<ComparedClass> entries;
    public final DexCompareOptions dexOptions;
    public final ArscCompareOptions arscOptions;
    public final List<String> paths1;
    public final List<String> paths2;
    public final String name1;
    public final String name2;

    public MtcrExportRequest(File outFile, boolean arscMode, List<ComparedClass> entries,
                             DexCompareOptions dexOptions, ArscCompareOptions arscOptions,
                             List<String> paths1, List<String> paths2,
                             String name1, String name2) {
        this.outFile = outFile;
        this.arscMode = arscMode;
        this.entries = entries == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(entries));
        this.dexOptions = dexOptions == null ? new DexCompareOptions() : dexOptions;
        this.arscOptions = arscOptions == null ? new ArscCompareOptions() : arscOptions;
        this.paths1 = paths1 == null ? null : new ArrayList<>(paths1);
        this.paths2 = paths2 == null ? null : new ArrayList<>(paths2);
        this.name1 = name1 == null ? "" : name1;
        this.name2 = name2 == null ? "" : name2;
    }
}
