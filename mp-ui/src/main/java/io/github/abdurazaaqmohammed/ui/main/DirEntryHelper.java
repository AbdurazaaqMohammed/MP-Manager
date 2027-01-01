package io.github.abdurazaaqmohammed.ui.main;


import io.github.abdurazaaqmohammed.ui.files.MainFilesArrayAdapter;
import io.github.abdurazaaqmohammed.util.archive.ArchiveParent;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort;
import io.github.abdurazaaqmohammed.domain.settings.main.UiPrefsPort;
import io.github.abdurazaaqmohammed.feature.files.FileOpsPort;
import io.github.abdurazaaqmohammed.feature.files.network.RemoteFile;
import io.github.abdurazaaqmohammed.feature.ftp.FTPFileWrapper;
import io.github.abdurazaaqmohammed.privilege.api.DeadManProtectionManager;
import io.github.abdurazaaqmohammed.privilege.api.FileOpsSession.CopyOp;
import io.github.abdurazaaqmohammed.privilege.api.NativeCopyException;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellProgress;
import io.github.abdurazaaqmohammed.re.api.ApkSigningApi.SigningKey;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;
import io.github.abdurazaaqmohammed.ui.common.ArchivePasswordPrompt;
import io.github.abdurazaaqmohammed.ui.common.util.DeadManWarningDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.main.FtpFilesArrayAdapter;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import io.github.abdurazaaqmohammed.util.archive.ArchiveEntryCreation;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingSession;
import io.github.abdurazaaqmohammed.ui.common.util.CompressionLevelLabels;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingStore;
import io.github.abdurazaaqmohammed.util.archive.ZipCompat;
import io.github.abdurazaaqmohammed.util.io.DestSizePoller;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.RecycleBin;
import io.github.abdurazaaqmohammed.util.io.SafFile;
import io.github.abdurazaaqmohammed.util.io.SafFs;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.util.io.ZipTransferControl;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;

import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;

import com.reandroid.apkeditor.Util;

import java.util.Locale;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.model.ZipParameters;
import net.lingala.zip4j.model.enums.CompressionLevel;
import net.lingala.zip4j.model.enums.CompressionMethod;
import net.lingala.zip4j.model.enums.EncryptionMethod;

import org.apache.commons.io.FilenameUtils;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;

/** Directory listing cache and unused-destination helpers. */
final class DirEntryHelper {

    private final FileOperationsHelper host;
    private final Map<String, String[]> dirListingCache = new HashMap<>();

    DirEntryHelper(FileOperationsHelper host) {
        this.host = host;
    }

    File getUnusedDest(File destDir, String name, boolean useElevated) {
        File first = FileUtils.getUnusedFile(destDir, name);
        if (!useElevated) return first;
        try {
            if (!dirHasEntry(destDir, name)) return first;
            String base = FilenameUtils.getBaseName(name);
            String ext = FilenameUtils.getExtension(name);
            String unique = FileUtils.getUnusedName(name, host.conflictStyle(), candidate -> {
                try {
                    return dirHasEntry(destDir, candidate);
                } catch (Exception ignored) {
                    return new java.io.File(destDir, candidate).exists();
                }
            });
            return new File(destDir, unique);
        } catch (Exception ignored) {
        }
        return first;
    }

    /**
     * Existence test inside one folder, backed by a single directory listing.
     * Asking the elevated backend per name costs one shell round trip each, which
     * dominated the runtime of every multi-selection copy.
     */
    boolean dirHasEntry(File dir, String name) {
        if (dir == null || name == null) return false;
        try {
            if (new File(dir, name).exists()) return true;
        } catch (Exception ignored) {
        }
        // Shell copies of Android/data paths need the same answer as elevated
        // ones: with the file-ops toggle off the shell still does the copy, so
        // an existing directory destination must be detected before cp runs.
        final boolean elevated = PrivilegeManager.Files.fileOpsOn(host.context)
                || PrivilegeManager.Files.shellCopyOn(host.context);
        if (!elevated) return false;
        // When the app can list the folder itself, a missing name really is
        // missing: no su/Shizuku round trip needed. Only folders the uid
        // cannot read (/data/data, Android/data on 11+) go to the backend.
        try {
            String[] own = dir.list();
            if (own != null) {
                for (String n : own) if (n.equals(name)) return true;
                return false;
            }
        } catch (Exception ignored) {
        }
        String key = dir.getAbsolutePath();
        String[] names = dirListingCache.get(key);
        if (names == null) {
            try {
                File[] listed = PrivilegeManager.Files.listWithStat(host.context, key);
                if (listed != null) {
                    names = new String[listed.length];
                    for (int i = 0; i < listed.length; i++) names[i] = listed[i].getName();
                    dirListingCache.put(key, names);
                    for (String n : names) if (n.equals(name)) return true;
                    return false;
                }
            } catch (Exception ignored) {
            }
            return PrivilegeManager.Files.exists(host.context, new File(dir, name).getAbsolutePath());
        }
        for (String n : names) if (n.equals(name)) return true;
        return false;
    }


    void clearDirListingCache() {
        dirListingCache.clear();
    }
}
