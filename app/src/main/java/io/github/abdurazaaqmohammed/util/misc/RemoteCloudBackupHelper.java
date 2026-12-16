package io.github.abdurazaaqmohammed.util.misc;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Collections;
import java.util.List;

import io.github.abdurazaaqmohammed.feature.files.network.NetworkProfile;
import io.github.abdurazaaqmohammed.feature.files.network.NetworkProfileStore;
import io.github.abdurazaaqmohammed.feature.files.network.NetworkProtocolRegistry;
import io.github.abdurazaaqmohammed.feature.files.network.RemoteClient;
import io.github.abdurazaaqmohammed.feature.files.network.RemoteEntry;

/**
 * Uploads and restores {@link SettingsBackupHelper} user-data archives (settings,
 * bookmarks, network profiles, default open methods) to any configured
 * {@link NetworkProfile} (WebDAV, S3, SFTP, SMB) via {@link RemoteClient}.
 */
public final class RemoteCloudBackupHelper {

    public static final String DEFAULT_REMOTE_FILENAME = "mp_manager_cloud_backup.mpb";

    private RemoteCloudBackupHelper() {
    }

    @NonNull
    public static List<NetworkProfile> loadProfiles(@NonNull Context context) {
        try {
            return new NetworkProfileStore(context).load();
        } catch (Exception ignored) {
            return Collections.emptyList();
        }
    }

    public static void backupToProfile(@NonNull Context context,
                                       @NonNull NetworkProfile profile,
                                       @Nullable String remotePath) throws Exception {
        File tmp = File.createTempFile("mp_cloud_up_", ".mpb", context.getCacheDir());
        try {
            SettingsBackupHelper.exportToFile(context, tmp);
            try (RemoteClient client = NetworkProtocolRegistry.require(profile.protocol).connect(profile)) {
                uploadBackupFile(client, tmp, normalizeRemotePath(remotePath));
            }
        } finally {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
        }
    }

    @Nullable
    public static String restoreFromProfile(@NonNull Context context,
                                            @NonNull NetworkProfile profile,
                                            @Nullable String remotePath) throws Exception {
        File tmp = File.createTempFile("mp_cloud_dl_", ".mpb", context.getCacheDir());
        try {
            try (RemoteClient client = NetworkProtocolRegistry.require(profile.protocol).connect(profile)) {
                downloadBackupFile(client, normalizeRemotePath(remotePath), tmp);
            }
            return SettingsBackupHelper.importFromFileReturningLocales(context, tmp);
        } finally {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
        }
    }

    /** Package-private for unit testing with mock {@link RemoteClient}. */
    public static void uploadBackupFile(@NonNull RemoteClient client,
                                        @NonNull File localFile,
                                        @NonNull String remotePath) throws IOException {
        RemoteEntry existing = client.stat(remotePath);
        if (existing != null) {
            client.delete(remotePath, existing.directory);
        }
        try (FileInputStream in = new FileInputStream(localFile)) {
            client.upload(remotePath, in, localFile.length());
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
