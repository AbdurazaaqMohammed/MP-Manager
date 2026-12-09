package io.github.abdurazaaqmohammed.feature.files;

import androidx.annotation.NonNull;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.util.archive.SplitArchiveUtil;

/**
 * Natural numeric ordering helper for batch rename items so {@code file2.png}
 * precedes {@code file10.png} when numbering with {@code {0}} or {@code {z0}}.
 */
public final class BatchRenameNaturalSorter {

    private BatchRenameNaturalSorter() {
    }

    @NonNull
    public static <T> List<T> sortNaturally(@NonNull List<T> items) {
        List<T> copy = new ArrayList<>(items);
        Collections.sort(copy, Comparator.comparing(BatchRenameNaturalSorter::extractName,
                SplitArchiveUtil::naturalCompare));
        return copy;
    }

    @NonNull
    public static String extractName(Object item) {
        if (item instanceof File) {
            return ((File) item).getName();
        }
        if (item instanceof ZipEntryInfo) {
            ZipEntryInfo ze = (ZipEntryInfo) item;
            String name = ze.getName();
            if (name != null && !name.isEmpty()) return name;
            String full = ze.getFullPath();
            return full != null ? full : "";
        }
        return item != null ? item.toString() : "";
    }
}
