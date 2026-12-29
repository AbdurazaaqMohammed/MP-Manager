package io.github.abdurazaaqmohammed.data.files;

import android.content.Context;

import io.github.abdurazaaqmohammed.domain.files.ElevatedDirSizer;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;

import java.util.List;
import java.util.Map;

/** Holds the Context so the domain layer never sees it. */
public final class ElevatedDirSizerAdapter implements ElevatedDirSizer {
    private final Context context;

    public ElevatedDirSizerAdapter(Context context) { this.context = context; }

    @Override public boolean hasNativeBinary() {
        return PrivilegeManager.Native.hasNativeBinary(context);
    }

    @Override public Map<String, Long> sizes(List<String> paths, int timeoutMs) {
        return PrivilegeManager.Native.sizes(context, paths, timeoutMs);
    }

    @Override public Map<String, Long> dirSizeTree(String parentPath) {
        return PrivilegeManager.Files.dirSizeTree(context, parentPath);
    }

    @Override public long dirSize(String path) {
        return PrivilegeManager.Files.dirSize(context, path);
    }
}