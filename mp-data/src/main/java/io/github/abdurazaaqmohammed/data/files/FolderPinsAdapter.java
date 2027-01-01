package io.github.abdurazaaqmohammed.data.files;

import android.content.Context;

import io.github.abdurazaaqmohammed.data.prefs.FolderPins;
import io.github.abdurazaaqmohammed.domain.files.FolderPinsPort;

import java.io.File;
import java.util.Set;

/** Adapts the legacy static FolderPins to the domain port. */
public final class FolderPinsAdapter implements FolderPinsPort {
    private final Context context;

    public FolderPinsAdapter(Context context) {
        this.context = context.getApplicationContext();
    }

    @Override public String key(File file) { return FolderPins.key(file); }
    @Override public Set<String> load() { return FolderPins.load(context); }
    @Override public boolean isPinned(File file) { return FolderPins.isPinned(context, file); }
    @Override public void set(Iterable<? extends File> folders, boolean pinned) { FolderPins.set(context, folders, pinned); }
    @Override public void sort(File[] files, Set<String> pins) { FolderPins.sort(files, pins); }
}
