package io.github.abdu.domain.recyclebin;

import java.util.List;

import io.github.abdu.domain.privilege.PrivilegeBackend;
import io.github.abdu.util.io.DirectoryStats;
import io.github.abdu.util.io.RecycleBin;
import io.github.abdu.util.io.TransferControl;

/** Elevated recycle-bin operations. The composition root binds the privilege-backed impl. */
public interface RecycleBinElevatedPort {
    PrivilegeBackend fileBackend();
    boolean shizukuNativeReady();
    List<DirectoryStats> nativeStats(List<String> paths, TransferControl control, long timeoutMs);
    int deleteBinEntries(List<RecycleBin.Entry> entries, RecycleBinDeleteProgress progress,
                         TransferControl control);
}