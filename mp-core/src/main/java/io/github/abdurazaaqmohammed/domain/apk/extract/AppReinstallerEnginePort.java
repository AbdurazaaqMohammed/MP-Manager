package io.github.abdurazaaqmohammed.domain.apk.extract;

import java.io.IOException;

/** App data backup and restore entries of the reinstall engine. */
public interface AppReinstallerEnginePort {
    boolean canSaveData();

    String backupDataOrThrow(String packageName) throws IOException;

    String readDataOwner(String packageName);

    void restoreDataOrThrow(String packageName, String archive, String owner) throws IOException;

    void deleteBackup(String archive);
}
