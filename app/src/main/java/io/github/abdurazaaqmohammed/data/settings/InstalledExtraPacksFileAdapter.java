package io.github.abdurazaaqmohammed.data.settings;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;

import io.github.abdurazaaqmohammed.domain.settings.InstalledExtraPacks;
import io.github.abdurazaaqmohammed.util.io.FileUtils;

/** Stores removable engine packs without following symbolic links. */
public final class InstalledExtraPacksFileAdapter implements InstalledExtraPacks {
    private final Supplier<File> djvuDir;
    private final Supplier<File> nativeReDir;
    private final String coreLibraryName;
    private final String jniLibraryName;

    public InstalledExtraPacksFileAdapter(Supplier<File> djvuDir, Supplier<File> nativeReDir,
                                          String coreLibraryName, String jniLibraryName) {
        this.djvuDir = djvuDir;
        this.nativeReDir = nativeReDir;
        this.coreLibraryName = coreLibraryName;
        this.jniLibraryName = jniLibraryName;
    }

    @Override public List<Entry> installed() {
        List<Entry> entries = new ArrayList<>();
        File djvu = djvuDir.get();
        if (djvu != null && !FileUtils.isSymlink(djvu)
                && nonemptyFile(new File(djvu, coreLibraryName))
                && nonemptyFile(new File(djvu, jniLibraryName))) {
            entries.add(new Entry(Id.DJVU, size(djvu)));
        }
        File nativeRe = nativeReDir.get();
        if (hasRegularFile(nativeRe)) entries.add(new Entry(Id.NATIVE_RE, size(nativeRe)));
        return Collections.unmodifiableList(entries);
    }

    @Override public boolean delete(Id id) {
        if (id == null) return false;
        File directory = id == Id.DJVU ? djvuDir.get() : nativeReDir.get();
        return directory == null || FileUtils.deleteTree(directory, null);
    }

    private static boolean nonemptyFile(File file) {
        return !FileUtils.isSymlink(file) && file.isFile() && file.length() > 0L;
    }

    private static boolean hasRegularFile(File node) {
        if (node == null || FileUtils.isSymlink(node) || !node.exists()) return false;
        if (node.isFile()) return true;
        File[] children = node.listFiles();
        if (children != null) {
            for (File child : children) if (hasRegularFile(child)) return true;
        }
        return false;
    }

    private static long size(File node) {
        if (node == null || FileUtils.isSymlink(node) || !node.exists()) return 0L;
        if (node.isFile()) return Math.max(0L, node.length());
        File[] children = node.listFiles();
        long total = 0L;
        if (children != null) {
            for (File child : children) total += size(child);
        }
        return total;
    }
}
