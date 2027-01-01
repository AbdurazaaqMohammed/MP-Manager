package io.github.abdurazaaqmohammed.privilege.internal;

import android.content.Context;

import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.domain.files.ElevatedDirSizer;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;

/**
 * Moved from data/files/ElevatedDirSizerAdapter.java verbatim. Data must not
 * import privilege, so the adapter lives beside PrivilegeManager. Holds the
 * Context so the domain layer never sees it.
 */
public final class ElevatedDirSizerPrivImpl implements ElevatedDirSizer {
    private final Context context;

    public ElevatedDirSizerPrivImpl(Context context) { this.context = context; }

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