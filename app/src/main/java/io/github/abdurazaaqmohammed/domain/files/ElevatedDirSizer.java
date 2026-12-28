package io.github.abdurazaaqmohammed.domain.files;

import java.util.List;
import java.util.Map;

/** Privileged folder measurement. Implementations hold the platform Context. */
public interface ElevatedDirSizer {
    boolean hasNativeBinary();
    Map<String, Long> sizes(List<String> paths, int timeoutMs);
    Map<String, Long> dirSizeTree(String parentPath);
    long dirSize(String path);
}