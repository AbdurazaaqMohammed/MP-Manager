package io.github.abdurazaaqmohammed.domain.files;

import io.github.abdurazaaqmohammed.feature.files.network.RemoteFile;
import io.github.abdurazaaqmohammed.feature.ftp.FTPFileWrapper;
import io.github.abdurazaaqmohammed.privilege.internal.RootFile;
import io.github.abdurazaaqmohammed.privilege.internal.ShizukuFile;
import io.github.abdurazaaqmohammed.util.io.SafFs;

import java.io.File;

/**
 * Checks the file type for plain local file operations.
 * Returns true only for a plain local file.
 * Returns false for null.
 * Returns false for SAF, Shizuku, root, remote, and FTP files.
 */
public final class FileTypes {

    private FileTypes() {
    }

    public static boolean isPlainLocal(File file) {
        return file != null && !SafFs.isSaf(file)
                && !(file instanceof ShizukuFile)
                && !(file instanceof RootFile)
                && !(file instanceof RemoteFile)
                && !(file instanceof FTPFileWrapper);
    }
}
