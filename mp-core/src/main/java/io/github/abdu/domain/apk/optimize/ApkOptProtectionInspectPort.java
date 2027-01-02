package io.github.abdu.domain.apk.optimize;

import java.io.File;
import java.util.List;

/** Inspects APK files or split containers for known protection/packer signatures. */
public interface ApkOptProtectionInspectPort {
    ApkOptProtectionInfo inspect(File apk);

    ApkOptProtectionInfo inspectAll(List<File> apks);
}
