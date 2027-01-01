package io.github.abdurazaaqmohammed.ui.files;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.abdurazaaqmohammed.domain.network.common.NetworkConnectionProfile;
import io.github.abdurazaaqmohammed.feature.files.network.NetworkProfile;
import io.github.abdurazaaqmohammed.feature.files.network.NetworkProfileMapper;
import io.github.abdurazaaqmohammed.feature.files.network.NetworkProtocolRegistry;
import io.github.abdurazaaqmohammed.domain.network.common.RemoteClient;
import io.github.abdurazaaqmohammed.domain.network.common.RemoteEntry;
import io.github.abdurazaaqmohammed.util.misc.SettingsBackupHelper;
import io.github.abdurazaaqmohammed.app.UiPortsNetPlayer;

/**
 * Uploads and restores {@link SettingsBackupHelper} user-data archives (settings,
 * bookmarks, network profiles, default open methods) to any configured
 * {@link NetworkProfile} (WebDAV, S3, SFTP, SMB) via {@link RemoteClient}.
 */
public final class RemoteCloudBackupHelper {

    public static final String DEFAULT_REMOTE_FILENAME = "mp_manager_cloud_backup.mpb";

    private static final AtomicBoolean IN_FLIGHT = new AtomicBoolean(false);

    private RemoteCloudBackupHelper() {
    }

    @NonNull
    public static List<NetworkProfile> loadProfiles(@NonNull Context context) {
        try {
            List<NetworkProfile> profiles = new ArrayList<>();
            for (NetworkConnectionProfile dto : UiPortsNetPlayer.netProfileStorePort().load()) {
                profiles.add(NetworkProfileMapper.toFeature(dto));
            }
            return profiles;
        } catch (Exception ignored) {
            return Collections.emptyList();
        }
    }

    public static void backupToProfile(@NonNull Context context,
                                       @NonNull NetworkProfile profile,
                                       @Nullable String remotePath) throws Exception {
        if (!IN_FLIGHT.compareAndSet(false, true)) {
            throw new IOException("Cloud backup already in progress");
        }
        File tmp = File.createTempFile("mp_cloud_up_", ".mpb", context.getCacheDir());
        try {
            SettingsBackupHelper.exportToFile(context, tmp);
            try (RemoteClient client = NetworkProtocolRegistry.require(profile.protocol).connect(profile)) {
                uploadBackupFile(client, tmp, normalizeRemotePath(remotePath));
            }
        } finally {
            IN_FLIGHT.set(false);
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
        }
    }

    @Nullable
    public static String restoreFromProfile(@NonNull Context context,
                                            @NonNull NetworkProfile profile,
                                            @Nullable String remotePath) throws Exception {
        if (!IN_FLIGHT.compareAndSet(false, true)) {
            throw new IOException("Cloud backup already in progress");
        }
        File tmp = File.createTempFile("mp_cloud_dl_", ".mpb", context.getCacheDir());
        try {
            try (RemoteClient client = NetworkProtocolRegistry.require(profile.protocol).connect(profile)) {
                downloadBackupFile(client, normalizeRemotePath(remotePath), tmp);
            }
            return SettingsBackupHelper.importFromFileReturningLocales(context, tmp);
        } finally {
            IN_FLIGHT.set(false);
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
        }
    }

    /** Package-private for unit testing with mock {@link RemoteClient}. */
    public static void uploadBackupFile(@NonNull RemoteClient client,
                                        @NonNull File localFile,
                                        @NonNull String remotePath) throws IOException {
        // Upload to a temporary remote name first, then rename into place.
        // Deleting the existing backup up front (the old flow) destroyed
        // the last good cloud backup whenever the upload itself failed.
        String tmpPath = remotePath + ".uploading";
        try {
            RemoteEntry staleTmp = client.stat(tmpPath);
            if (staleTmp != null && !staleTmp.directory) {
                client.delete(tmpPath, false);
            }
            try (FileInputStream in = new FileInputStream(localFile)) {
                client.upload(tmpPath, in, localFile.length());
            }
        } catch (IOException | RuntimeException e) {
            try {
                RemoteEntry leftover = client.stat(tmpPath);
                if (leftover != null && !leftover.directory) {
                    client.delete(tmpPath, false);
                }
            } catch (Exception ignored) {
            }
            throw e;
        }
        try {
            client.rename(tmpPath, remotePath);
            return;
        } catch (IOException | RuntimeException renameFailure) {
            // Some protocols refuse to rename over an existing file.
            // Only now, with the new backup safely uploaded, replace it.
            RemoteEntry existing = client.stat(remotePath);
            if (existing != null && !existing.directory) {
                client.delete(remotePath, false);
            }
            client.rename(tmpPath, remotePath);
        }
    }

    /** Package-private for unit testing with mock {@link RemoteClient}. */
    public static void downloadBackupFile(@NonNull RemoteClient client,
                                          @NonNull String remotePath,
                                          @NonNull File localFile) throws IOException {
        RemoteEntry existing = client.stat(remotePath);
        if (existing == null || existing.directory) {
            throw new IOException("Cloud backup not found at " + remotePath);
        }
        try (FileOutputStream out = new FileOutputStream(localFile)) {
            client.download(remotePath, out);
        }
    }

    @NonNull
    public static String normalizeRemotePath(@Nullable String remotePath) {
        String p = remotePath == null ? "" : remotePath.trim();
        if (p.isEmpty()) return "/" + DEFAULT_REMOTE_FILENAME;
        return p.startsWith("/") ? p : "/" + p;
    }
}
