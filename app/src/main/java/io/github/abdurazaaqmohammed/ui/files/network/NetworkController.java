package io.github.abdurazaaqmohammed.ui.files.network;

import io.github.abdurazaaqmohammed.feature.ftp.FTPFileWrapper;
import io.github.abdurazaaqmohammed.feature.files.network.NetworkProfile;
import io.github.abdurazaaqmohammed.domain.network.common.RemoteClient;
import io.github.abdurazaaqmohammed.domain.network.common.RemoteSpace;
import io.github.abdurazaaqmohammed.domain.network.common.NetworkProfileStorePort;
import io.github.abdurazaaqmohammed.feature.files.network.NetworkProfileMapper;
import io.github.abdurazaaqmohammed.domain.network.common.NetworkConnectionProfile;
import io.github.abdurazaaqmohammed.domain.network.common.RemoteEntry;
import io.github.abdurazaaqmohammed.feature.files.network.RemoteFile;
import io.github.abdurazaaqmohammed.domain.network.common.RemotePath;
import io.github.abdurazaaqmohammed.feature.files.network.RemoteTransfers;
import io.github.abdurazaaqmohammed.domain.network.common.FtpProfile;
import io.github.abdurazaaqmohammed.domain.network.common.NetworkAccess;
import io.github.abdurazaaqmohammed.ui.main.RemoteFilesArrayAdapter;
import io.github.abdurazaaqmohammed.ui.network.NetworkConnectionsDialog;

import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;

import androidx.activity.result.ActivityResultLauncher;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.files.MainFilesArrayAdapter;
import io.github.abdurazaaqmohammed.domain.settings.navigation.SidebarPinsPort;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.util.io.SafFile;
import io.github.abdurazaaqmohammed.util.io.SafFs;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.app.UiPortsNetPlayer;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;

public final class NetworkController {
    /** Host operations the network controller needs; MainActivity implements it. */
    public interface Host {
        Context hostContext();
        android.os.Handler mainHandler();
        boolean uiAlive();
        void feedback(CharSequence message);
        <T extends View> T findViewById(int id);
        void loadFolderInPane(File folder, boolean pane1, boolean addToHistory);
        List<String> getSidebarSectionOrder();
        void refreshSidebarAsync(List<String> sectionOrder);
        void refreshAllPanes();
        io.github.abdurazaaqmohammed.ui.files.FtpController getFtp();
        androidx.appcompat.app.AppCompatActivity hostActivity();
        MainFilesArrayAdapter paneFilesAdapter(boolean pane1);
        File pane1Folder();
        File pane2Folder();
        void showError(Exception error);
        NetworkConnectionsDialog createConnectionsDialog(NetworkController controller);
        ActivityResultLauncher<String> registerLocalNetworkPermission(java.util.function.Consumer<Boolean> onResult);
        ActivityResultLauncher<String[]> registerPrivateKeyPicker(java.util.function.Consumer<android.net.Uri> onResult);
    }

    private final Host host;
    private final ExecutorService workers = AppExecutors.io();
    private final Set<RemoteClient> clients = Collections.synchronizedSet(new HashSet<>());
    private volatile boolean closed;
    private Runnable pendingConnection;
    private NetworkConnectionsDialog connections;
    private final ConcurrentHashMap<String, RemoteSpace.Report> spaceReports = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Long> spaceCheckTimes = new ConcurrentHashMap<>();
    private final ActivityResultLauncher<String> localPermission;
    /** Registered here, before STARTED; a dialog cannot register it lazily on click. */
    private final ActivityResultLauncher<String[]> privateKeyPicker;
    private Consumer<PrivateKeyImporter.Result> keyImportCallback;

    public NetworkController(Host host) {
        this.host = host;
        localPermission = host.registerLocalNetworkPermission(granted -> {
            Runnable pending = pendingConnection;
            pendingConnection = null;
            if (closed || !host.uiAlive()) return;
            if (granted) { if (pending != null) pending.run(); }
            else feedback( R.string.network_permission_denied);
        });
        // "*/*" deliberately: OpenSSH private keys often have no suffix, so no extension filter.
        privateKeyPicker = host.registerPrivateKeyPicker(uri -> {
            Consumer<PrivateKeyImporter.Result> callback = keyImportCallback;
            keyImportCallback = null;
            if (uri == null || callback == null || closed || !host.uiAlive()) return;
            AppExecutors.io().execute(() -> {
                try {
                    PrivateKeyImporter.Result result = new PrivateKeyImporter(host.hostContext()).read(uri);
                    host.mainHandler().post(() -> {
                        if (!closed && host.uiAlive()) callback.accept(result);
                    });
                } catch (PrivateKeyImporter.TooLargeException e) {
                    host.mainHandler().post(() -> {
                        if (!closed && host.uiAlive())
                            feedback( R.string.network_sftp_key_import_too_large);
                    });
                } catch (Exception e) {
                    host.mainHandler().post(() -> {
                        if (!closed && host.uiAlive())
                            feedback( R.string.network_sftp_key_import_failed);
                    });
                }
            });
        });
    }

    private void feedback(CharSequence message) {
        if (host == null || !host.uiAlive()) return;
        host.feedback(message);
    }

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(host.hostContext().getString(resId));
    }

    /** Opens the private key document picker and delivers the imported contents on the UI thread. */
    public void choosePrivateKey(Consumer<PrivateKeyImporter.Result> onPicked) {
        if (closed) return;
        keyImportCallback = onPicked;
        privateKeyPicker.launch(new String[]{"*/*"});
    }

    public void showConnections() { showConnectionDialog("ftp"); }

    public void showConnectionDialog(String protocol) {
        if (closed) return;
        if (connections == null || !connections.isShowing()) connections = host.createConnectionsDialog(this);
        connections.show(protocol);
    }

    /** Compatibility entry point: discovery is part of the SMB tab, not another dialog. */
    public void showDiscovery() { showConnectionDialog("smb"); }

    public void withLocalNetworkPermission(Runnable action) {
        if (closed) return;
        if (Build.VERSION.SDK_INT >= 37 && ContextCompat.checkSelfPermission(host.hostContext(),
                NetworkAccess.PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            boolean alreadyRequested = pendingConnection != null;
            pendingConnection = action;
            if (!alreadyRequested) localPermission.launch(NetworkAccess.PERMISSION);
            return;
        }
        action.run();
    }

    public void withPermissionForAddress(String address, Runnable action) {
        if (Build.VERSION.SDK_INT >= 37 && ContextCompat.checkSelfPermission(host.hostContext(),
                NetworkAccess.PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            boolean[] local = {false};
            runOperation(host.hostContext().getString(R.string.connect), () -> local[0] = NetworkAccess.requiresPermission(address),
                    () -> { if (local[0]) withLocalNetworkPermission(action); else action.run(); });
        } else if (!closed) action.run();
    }

    public void loadSaved(Consumer<List<NetworkProfile>> loaded) {
        if (closed) return;
        workers.execute(() -> {
            try {
                List<NetworkProfile> profiles = new ArrayList<>();
                for (NetworkConnectionProfile dto : profileStore().load()) profiles.add(NetworkProfileMapper.toFeature(dto));
                host.mainHandler().post(() -> {
                    if (!closed && host.uiAlive()) loaded.accept(profiles);
                });
            } catch (Exception e) { showError(e); }
        });
    }

    private void persist(NetworkProfile profile, boolean pin) throws Exception {
        persist(profile, pin, false);
    }

    private void persist(NetworkProfile profile, boolean pin, boolean learnedHostKey) throws Exception {
        profileStore().put(NetworkProfileMapper.toDto(profile), learnedHostKey);
        spaceReports.remove(profile.pinId());
        if (profile.previousName != null) spaceReports.remove(profile.protocol + ":" + profile.previousName);
        if (pin) sidebarPins().add(profile.pinId());
        else sidebarPins().remove(profile.pinId());
    }

    private static SidebarPinsPort sidebarPins() {
        return UiPortsPrefs.sidebarPins();
    }

    private static NetworkProfileStorePort profileStore() {
        return UiPortsNetPlayer.netProfileStorePort();
    }

    public void save(NetworkProfile profile, boolean pin, Runnable onSuccess) {
        runOperation(host.hostContext().getString(R.string.save), () -> persist(profile, pin), () -> {
            host.refreshSidebarAsync(host.getSidebarSectionOrder());
            if (onSuccess != null) onSuccess.run();
        });
    }

    public void deleteProfile(NetworkProfile profile, Runnable onSuccess) {
        runOperation(host.hostContext().getString(R.string.delete), () -> profileStore().remove(profile.protocol, profile.name), () -> {
            spaceReports.remove(profile.pinId());
            host.refreshSidebarAsync(host.getSidebarSectionOrder());
            if (onSuccess != null) onSuccess.run();
        });
    }

    public void connectProfile(String pinId, boolean pane1) {
        loadSaved(profiles -> {
            for (NetworkProfile profile : profiles) if (profile.pinId().equals(pinId)) {
                connect(profile, false, false, pane1);
                return;
            }
            feedback( R.string.network_saved_connection_missing);
        });
    }

    public void editProfile(String pinId) {
        loadSaved(profiles -> {
            for (NetworkProfile profile : profiles) if (profile.pinId().equals(pinId)) {
                showConnectionDialog(profile.protocol);
                connections.loadProfile(profile);
                return;
            }
            feedback( R.string.network_saved_connection_missing);
        });
    }

    public void editFtpProfile(String name) {
        for (FtpProfile profile : host.getFtp().clientProfiles()) {
            if (profile.getName().equals(name)) {
                showConnectionDialog("ftp");
                connections.loadFtpProfile(profile);
                return;
            }
        }
        feedback( R.string.network_saved_connection_missing);
    }

    public void connect(NetworkProfile profile, boolean remember, boolean pin, boolean pane1) {
        if (Build.VERSION.SDK_INT >= 37 && ContextCompat.checkSelfPermission(host.hostContext(),
                NetworkAccess.PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            boolean[] local = {false};
            runOperation(host.hostContext().getString(R.string.connecting_to, profile.name),
                    () -> local[0] = NetworkAccess.requiresPermission(profile.canonicalAddress()), () -> {
                        if (local[0]) {
                            withLocalNetworkPermission(() -> connectReady(profile, remember, pin, pane1));
                        } else connectReady(profile, remember, pin, pane1);
                    });
            return;
        }
        connectReady(profile, remember, pin, pane1);
    }

    private void connectReady(NetworkProfile profile, boolean remember, boolean pin, boolean pane1) {
        RemoteFile[] root = {null};
        String[] learned = {null};
        boolean[] repinSaved = {false};
        runOperation(host.hostContext().getString(R.string.connecting_to, profile.name), () -> {
            RemoteClient client = profile.connect();
            try {
                RemoteEntry entry = client.stat("");
                if (entry == null || !entry.directory) throw new IOException("Connection root is not a folder");
                checkpoint();
                // Record the pinned key before saving, so the stored profile can never
                // describe a key this profile has not actually verified.
                String adopted = adoptHostKey(profile, client);
                learned[0] = adopted;
                // Check a concurrently saved pin before either persistence path can replace it.
                // To deliberately reset a saved key, save the cleared field before connecting.
                if (remember) persist(profile, pin, adopted != null);
                else if (adopted != null) repinSaved[0] = persistFingerprint(profile);
                synchronized (clients) {
                    if (closed) throw new IOException("Connection closed");
                    clients.add(client);
                }
                root[0] = RemoteFile.root(new RemoteFile.Connection(client, profile.canonicalAddress(), profile.pinId(),
                        profile.storageIdentity(), profile));
            } catch (Exception e) { client.close(); throw e; }
        }, () -> {
            host.loadFolderInPane(root[0], pane1, true);
            if (remember || repinSaved[0]) host.refreshSidebarAsync(host.getSidebarSectionOrder());
            showLearnedHostKey(learned[0]);
        });
    }

    /**
     * Stores a newly learned host key on the already-saved profile with the same identity,
     * leaving the stored name, password and sidebar pin untouched.
     */
    private boolean persistFingerprint(NetworkProfile profile) throws Exception {
        return profileStore().pinHostKey(NetworkProfileMapper.toDto(profile));
    }

    /**
     * Copies a newly learned SFTP host key onto the profile and returns it, or null when
     * nothing was learned. Only a first-use connection reports a new key.
     */
    private static String adoptHostKey(NetworkProfile profile, RemoteClient client) {
        if (!client.learnedHostKey()) return null;
        String learned = client.hostKeyFingerprint();
        if (learned == null || learned.isEmpty()) return null;
        profile.hostKeyFingerprint = learned;
        return learned;
    }

    /** Shows the pinned key once, so the user can compare it with the server's records. */
    private void showLearnedHostKey(String fingerprint) {
        if (fingerprint == null || fingerprint.isEmpty()) return;
        host.mainHandler().post(() -> {
            if (!closed && host.uiAlive())
                feedback(
                        host.hostContext().getString(R.string.network_sftp_key_pinned, fingerprint));
        });
    }

    /** Reopens an SMB session whose share was closed while the app was backgrounded. */
    public RemoteFile reconnectClosedSmbShare(RemoteFile stale) throws IOException {
        NetworkProfile profile = stale.connection.profile;
        if (closed || profile == null || !"smb".equals(profile.protocol))
            throw new IOException("SMB connection cannot be restored");

        RemoteClient client = profile.connect();
        try {
            RemoteEntry root = client.stat("");
            if (root == null || !root.directory) throw new IOException("Connection root is not a folder");
            checkpoint();
            synchronized (clients) {
                if (closed) throw new IOException("Connection closed");
                clients.add(client);
                clients.remove(stale.connection.client);
            }
            RemoteFile.Connection connection = new RemoteFile.Connection(client, stale.connection.address,
                    stale.connection.storageId, stale.connection.storageIdentity, profile);
            try {
                AppExecutors.io().execute(() -> {
                    try { stale.connection.client.close(); } catch (Exception ignored) {}
                });
            } catch (RuntimeException rejected) {
                try { stale.connection.client.close(); } catch (Exception ignored) {}
            }
            return new RemoteFile(connection, stale.entry);
        } catch (Exception e) {
            synchronized (clients) { clients.remove(client); }
            client.close();
            if (e instanceof IOException) throw (IOException) e;
            throw new IOException("Could not reconnect to SMB share", e);
        }
    }

    public static boolean isClosedSmbShareFailure(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            String message = cause.getMessage();
            if (message != null && message.contains("DiskShare has already been closed")) return true;
        }
        return false;
    }

    public RemoteSpace spaceForProfile(NetworkProfile profile) {
        RemoteSpace.Report report = spaceReports.get(profile.pinId());
        return report != null && report.identity().equals(profile.storageIdentity()) ? report.space() : null;
    }
    public boolean hasCheckedSpace(NetworkProfile profile) {
        RemoteSpace.Report report = spaceReports.get(profile.pinId());
        return report != null && report.identity().equals(profile.storageIdentity());
    }

    /** Refresh only live sessions, off-main and at most once a minute per connection. */
    public void refreshSpace(RemoteFile.Connection connection) {
        if (closed || connection.storageId == null) return;
        long now = SystemClock.elapsedRealtime();
        Long previous = spaceCheckTimes.putIfAbsent(connection.id, now);
        if (previous != null && (now - previous < 60_000 || !spaceCheckTimes.replace(connection.id, previous, now))) return;
        workers.execute(() -> {
            try {
                RemoteSpace space = connection.client.space();
                if (closed) return;
                spaceReports.put(connection.storageId, new RemoteSpace.Report(connection.storageIdentity, space));
                host.mainHandler().post(() -> {
                    if (!closed && host.uiAlive()) host.refreshSidebarAsync(host.getSidebarSectionOrder());
                });
            } catch (Exception ignored) { /* Optional information must never break browsing. */ }
        });
    }

    @FunctionalInterface public interface Operation { void run() throws Exception; }

    public void runOperation(String title, Operation operation, Runnable onSuccess) {
        if (closed) return;
        final ProgressManager pm = new ProgressManager(host.hostActivity(), true)
                .setOperation(title)
                .setText(host.hostContext().getString(R.string.network_transfer_safety))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> task = workers.submit(() -> {
            Exception failure = null;
            try { checkpoint(); operation.run(); checkpoint(); }
            catch (Exception e) { failure = e; }
            final Exception error = failure;
            final boolean cancelled = pm.isCancelling() || Thread.currentThread().isInterrupted();
            pm.onFinished();
            pm.dismiss();
            host.mainHandler().post(() -> {
                if (closed || !host.uiAlive()) return;
                if (cancelled) return;
                if (error != null) showError(error);
                else if (onSuccess != null) onSuccess.run();
            });
        });
        pm.bindFuture(task);
    }

    private void showError(Exception error) {
        host.mainHandler().post(() -> {
            if (!closed && host.uiAlive()) host.showError(error);
        });
    }

    private static void checkpoint() throws InterruptedIOException {
        if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Transfer cancelled");
    }

    public void create(RemoteFile folder, String name, boolean directory, boolean pane1) {
        runOperation(host.hostContext().getString(R.string.create), () -> {
            String path = RemotePath.child(folder.entry.path, name);
            if (folder.connection.client.stat(path) != null) throw new IOException("Destination already exists");
            if (directory) folder.connection.client.mkdir(path);
            else folder.connection.client.upload(path, new ByteArrayInputStream(new byte[0]), 0);
        }, () -> host.loadFolderInPane(folder, pane1, false));
    }

    /** Called by the regular pane's existing copy/move worker, including SAF sources. */
    public void transferInto(List<Object> items, RemoteFile destination, boolean move,
                             FileUtils.TransferListener listener) throws IOException {
        try {
            for (Object item : items) {
                checkpoint();
                if (listener != null) listener.checkpoint();
                if (!(item instanceof File) || item instanceof FTPFileWrapper)
                    throw new IOException("Extract archive entries to a local folder before uploading");
                File source = (File) item;
                uploadSource(source, destination.connection.client, destination.entry.path, listener);
                checkpoint();
                if (listener != null) listener.checkpoint();
                if (move) deleteSource(source);
            }
        } finally { host.mainHandler().post(host::refreshAllPanes); }
    }

    private void uploadSource(File source, RemoteClient destination, String parent,
                              FileUtils.TransferListener listener) throws IOException {
        checkpoint();
        if (listener != null) listener.checkpoint();
        if (!(source instanceof SafFile) && Files.isSymbolicLink(source.toPath()))
            throw new IOException("Symbolic links cannot be uploaded");
        String path = RemotePath.child(parent, source.getName());
        if (destination.stat(path) != null) throw new IOException("Destination already exists: " + source.getName());
        if (source.isDirectory()) {
            List<? extends File> children;
            if (source instanceof SafFile) children = SafFs.children((SafFile) source);
            else {
                File[] listed = source.listFiles();
                children = listed == null ? null : Arrays.asList(listed);
            }
            if (children == null) throw new IOException("Cannot read source folder: " + source.getName());
            destination.mkdir(path);
            for (File child : children) uploadSource(child, destination, path, listener);
        } else {
            if (listener != null) listener.onFile(source, new File("/network/" + path));
            try (InputStream input = PrivilegeManager.Staging.openInputStream(host.hostContext(), source)) {
                InputStream monitored = new FilterInputStream(input) {
                    @Override public int read(byte[] buffer, int offset, int length) throws IOException {
                        if (listener != null) listener.checkpoint();
                        int count = super.read(buffer, offset, length);
                        if (count > 0 && listener != null) listener.onBytes(count);
                        return count;
                    }
                };
                // Provider metadata may not expose a reliable length: use chunked PUT.
                destination.upload(path, monitored, source instanceof SafFile ? -1 : source.length());
            }
        }
    }

    private void deleteSource(File source) throws IOException {
        if (source instanceof SafFile) {
            if (!SafFs.delete((SafFile) source)) throw new IOException("Uploaded, but could not delete source");
        } else if (!FileUtils.deleteTree(source, null)) throw new IOException("Uploaded, but could not delete source");
    }

    public void copyOut(RemoteFile source, boolean sourcePane1, boolean move) {
        File destination = sourcePane1 ? host.pane2Folder() : host.pane1Folder();
        MainFilesArrayAdapter other = host.paneFilesAdapter(!sourcePane1);
        RecyclerView opposite = host.findViewById(sourcePane1 ? R.id.listViewPane2 : R.id.listViewPane1);
        boolean supported = opposite.getAdapter() instanceof MainFilesArrayAdapter
                || opposite.getAdapter() instanceof RemoteFilesArrayAdapter;
        runOperation(host.hostContext().getString(move ? R.string.move : android.R.string.copy), () -> {
            if (!supported || destination == null || destination instanceof FTPFileWrapper
                    || (other != null && other.isInZip))
                throw new IOException("Choose a destination folder, not an archive");
            if (destination instanceof RemoteFile remote && remote.connection.address.equals(source.connection.address)
                    && (remote.entry.path.equals(source.entry.path) || remote.entry.path.startsWith(source.entry.path + "/")))
                throw new IOException("Cannot copy a folder into itself");
            if (destination instanceof RemoteFile || destination instanceof SafFile) {
                File staging = makeStagingFolder();
                try {
                    File local = new File(staging, source.getName());
                    RemoteTransfers.download(source.connection.client, source.entry, local);
                    checkpoint();
                    if (destination instanceof RemoteFile remote) {
                        RemoteTransfers.upload(remote.connection.client, remote.entry.path, local);
                    } else {
                        List<SafFile> children = SafFs.children((SafFile) destination);
                        if (children == null) throw new IOException("Cannot read destination folder");
                        for (SafFile child : children) if (child.getName().equals(source.getName()))
                            throw new IOException("Destination already exists");
                        SafFs.copyFromRecursive(local, (SafFile) destination, null);
                    }
                } finally { FileUtils.deleteTree(staging, null); }
            } else {
                RemoteTransfers.download(source.connection.client, source.entry, new File(destination, source.getName()));
            }
            checkpoint();
            if (move) source.connection.client.delete(source.entry.path, source.isDirectory());
        }, host::refreshAllPanes);
    }

    public boolean canCopyOut(RemoteFile source, boolean sourcePane1) {
        File destination = sourcePane1 ? host.pane2Folder() : host.pane1Folder();
        MainFilesArrayAdapter other = host.paneFilesAdapter(!sourcePane1);
        if (destination == null || destination instanceof FTPFileWrapper
                || (other != null && other.isInZip)) return false;
        if (destination instanceof RemoteFile remote) {
            return !remote.connection.address.equals(source.connection.address)
                    || (!remote.entry.path.equals(source.entry.path) && !remote.entry.path.startsWith(source.entry.path + "/"));
        }
        return other != null;
    }

    private File makeStagingFolder() throws IOException {
        File staging = new File(host.hostContext().getCacheDir(), "network_" + UUID.randomUUID());
        if (!staging.mkdir()) throw new IOException("Cannot create download cache");
        return staging;
    }

    /** A downloaded copy is intentionally local; edits require explicitly copying it back. */
    public void open(RemoteFile source, Consumer<File> opener) {
        File[] downloaded = {null};
        runOperation(host.hostContext().getString(R.string.network_downloading), () -> {
            File staging = makeStagingFolder();
            try {
                downloaded[0] = new File(staging, source.getName());
                RemoteTransfers.download(source.connection.client, source.entry, downloaded[0]);
            } catch (Exception e) { FileUtils.deleteTree(staging, null); throw e; }
        }, () -> opener.accept(downloaded[0]));
    }

    public void close() {
        closed = true;
        pendingConnection = null;
        keyImportCallback = null;
        if (connections != null) connections.close();
        // Socket/logoff teardown must not block Android's UI thread.
        AppExecutors.io().execute(() -> {
            synchronized (clients) {
                for (RemoteClient client : clients) try { client.close(); } catch (Exception ignored) {}
                clients.clear();
            }
        });
    }
}
