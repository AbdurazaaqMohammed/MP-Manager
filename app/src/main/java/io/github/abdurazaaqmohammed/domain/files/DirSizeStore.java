package io.github.abdurazaaqmohammed.domain.files;

import java.io.File;
import java.util.Map;

/** Persistent folder-size cache. Implementations live in the data layer. */
public interface DirSizeStore {
    Long peek(File dir);
    void record(File dir, long size);
    void recordBatch(Map<String, Long> batch);
    void scheduleSave();
}