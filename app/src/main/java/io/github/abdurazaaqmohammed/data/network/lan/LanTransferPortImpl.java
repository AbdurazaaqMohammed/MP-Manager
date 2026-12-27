package io.github.abdurazaaqmohammed.data.network.lan;

import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.OpenableColumns;

import androidx.core.content.ContextCompat;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.network.common.NetworkHostSupport;
import io.github.abdurazaaqmohammed.domain.network.common.ValidationResult;
import io.github.abdurazaaqmohammed.domain.network.lan.LanDiscoveryListener;
import io.github.abdurazaaqmohammed.domain.network.lan.LanNsdRegistration;
import io.github.abdurazaaqmohammed.domain.network.lan.LanPeerInfo;
import io.github.abdurazaaqmohammed.domain.network.lan.LanProgressListener;
import io.github.abdurazaaqmohammed.domain.network.lan.LanReceiverListener;
import io.github.abdurazaaqmohammed.domain.network.lan.LanReceiverSession;
import io.github.abdurazaaqmohammed.domain.network.lan.LanShare;
import io.github.abdurazaaqmohammed.domain.network.lan.LanSharedFile;
import io.github.abdurazaaqmohammed.domain.network.lan.LanTarget;
import io.github.abdurazaaqmohammed.domain.network.lan.LanTransferControl;
import io.github.abdurazaaqmohammed.domain.network.lan.LanTransferPort;
import io.github.abdurazaaqmohammed.domain.network.lan.LanUploadResult;
import io.github.abdurazaaqmohammed.feature.lan.LanTransferClient;
import io.github.abdurazaaqmohammed.feature.lan.LanTransferNsd;
import io.github.abdurazaaqmohammed.feature.lan.LanTransferPermission;
import io.github.abdurazaaqmohammed.feature.lan.LanTransferProtocol;
import io.github.abdurazaaqmohammed.feature.lan.LanTransferServer;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

/** Delegating adapter for LAN transfer server, client, mDNS discovery, and staging. */
public final class LanTransferPortImpl implements LanTransferPort {
    private static final String SHARED_CACHE_DIR = "lan_shared";
    private static final String OUTGOING_CACHE_DIR = "lan_outgoing";

    private final Context appContext;
    private final LanTransferClient client = new LanTransferClient();
    private final NetworkHostSupport hosts = new NetworkHostSupport();
    private final SecureRandom random = new SecureRandom();

    public LanTransferPortImpl(Context context) {
        this.appContext = NetworkHostSupport.appContext(context);
    }

    @Override
    public int defaultPort() {
        return LanTransferProtocol.DEFAULT_PORT;
    }

    @Override
    public String localNetworkPermissionName() {
        return LanTransferPermission.NAME;
    }

    @Override
    public boolean hasLocalNetworkAccess() {
        boolean granted = ContextCompat.checkSelfPermission(appContext, LanTransferPermission.NAME)
                == PackageManager.PERMISSION_GRANTED;
        return LanTransferPermission.hasAccess(Build.VERSION.SDK_INT,
                appContext.getApplicationInfo().targetSdkVersion, granted);
    }

    @Override
    public String generateSessionPin() {
        return String.format(Locale.US, "%06d", random.nextInt(1_000_000));
    }

    @Override
    public String defaultDeviceName() {
        String model = Build.MODEL == null ? "Android" : Build.MODEL.trim();
        if (model.isEmpty()) model = "Android";
        return model + " (MP Manager)";
    }

    @Override
    public String defaultSharedRootPath() {
        return hosts.sharedRootPath(appContext);
    }

    @Override
    public String defaultIncomingDirPath() {
        return new File(defaultSharedRootPath(), "lan_received").getAbsolutePath();
    }

    @Override
    public String defaultDownloadsDirPath() {
        return new File(defaultSharedRootPath(), "lan_downloads").getAbsolutePath();
    }

    @Override
    public boolean ensureDirectory(String path) {
        if (path == null) return false;
        File dir = new File(path);
        if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) return false;
        return true;
    }

    @Override
    public int parsePortOrDefault(String text, int fallback) {
        try {
            return Integer.parseInt(text == null ? "" : text.trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    @Override
    public boolean isValidPort(int port) {
        return port >= 1024 && port <= 65535;
    }

    @Override
    public ValidationResult validateTarget(String host, int port, String pin) {
        if (host == null || host.trim().isEmpty()) {
            return ValidationResult.error("host", appContext.getString(R.string.lan_bad_host));
        }
        if (!isValidPort(port)) {
            return ValidationResult.error("port", appContext.getString(R.string.lan_bad_port));
        }
        if (pin == null || pin.trim().length() < 4) {
            return ValidationResult.error("pin", appContext.getString(R.string.lan_bad_pin));
        }
        return ValidationResult.ok();
    }

    @Override
    public LanTarget parseManualTarget(String addressText, String pin, int defaultPort) {
        String address = addressText == null ? "" : addressText.trim();
        int port = defaultPort;
        String name = address;
        int colon = address.lastIndexOf(':');
        if (colon > 0 && address.indexOf(':') == colon) {
            try {
                port = Integer.parseInt(address.substring(colon + 1));
                name = address.substring(0, colon);
            } catch (NumberFormatException ignored) {
            }
        }
        return new LanTarget(name, port, pin);
    }

    @Override
    public String safeName(String rawName) {
        return LanTransferServer.safeName(rawName);
    }

    @Override
    public String safeDownloadPath(String downloadsDirPath, String shareName) {
        return new File(downloadsDirPath, LanTransferServer.safeName(shareName)).getAbsolutePath();
    }

    @Override
    public String localAddresses(int port) {
        StringBuilder builder = new StringBuilder();
        try {
            for (NetworkInterface network : Collections.list(
                    NetworkInterface.getNetworkInterfaces())) {
                if (!network.isUp() || network.isLoopback()) continue;
                for (InetAddress address : Collections.list(network.getInetAddresses())) {
                    if (!(address instanceof Inet4Address) || address.isLoopbackAddress()) {
                        continue;
                    }
                    if (builder.length() > 0) builder.append(", ");
                    builder.append("http://").append(address.getHostAddress())
                            .append(':').append(port);
                }
            }
        } catch (Exception ignored) {
        }
        if (builder.length() == 0) builder.append("http://127.0.0.1:").append(port);
        return builder.toString();
    }

    @Override
    public List<String> filterSendableFiles(List<String> paths) {
        List<String> out = new ArrayList<>();
        if (paths != null) {
            for (String path : paths) {
                if (path == null) continue;
                File file = new File(path);
                if (file.isFile() && file.canRead()) out.add(path);
            }
        }
        return Collections.unmodifiableList(out);
    }

    @Override
    public String displayName(String uriString) {
        if (uriString == null) return "payload.bin";
        Uri uri = Uri.parse(uriString);
        try (Cursor cursor = appContext.getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) {
                return cursor.getString(0);
            }
        } catch (Exception ignored) {
        }
        String last = uri.getLastPathSegment();
        return last == null ? "payload.bin" : last;
    }

    @Override
    public String stageSharedUri(String uriString) throws IOException {
        String name = displayName(uriString);
        return stageUriToCache(uriString, SHARED_CACHE_DIR, name);
    }

    @Override
    public String stageOutgoingUri(String uriString) throws IOException {
        String name = displayName(uriString);
        return stageUriToCache(uriString, OUTGOING_CACHE_DIR, name);
    }

    @Override
    public String stageUriToCache(String uriString, String cacheSubdirectory, String fallbackName)
            throws IOException {
        if (uriString == null || uriString.trim().isEmpty()) {
            throw new IOException("Cannot read the picked file");
        }
        String subDir = cacheSubdirectory == null || cacheSubdirectory.trim().isEmpty()
                ? OUTGOING_CACHE_DIR : cacheSubdirectory;
        File directory = new File(appContext.getCacheDir(), subDir);
        if (!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory()) {
            throw new IOException("Cannot create " + directory);
        }
        String name = LanTransferServer.safeName(fallbackName);
        File target = new File(directory, System.currentTimeMillis() + "-" + name);
        Uri uri = Uri.parse(uriString);
        ContentResolver resolver = appContext.getContentResolver();
        try (InputStream in = resolver.openInputStream(uri);
             FileOutputStream out = new FileOutputStream(target)) {
            if (in == null) throw new IOException("Cannot read the picked file");
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) > 0) out.write(buffer, 0, read);
        }
        return target.getAbsolutePath();
    }

    @Override
    public boolean deleteFile(String path) {
        return path != null && new File(path).delete();
    }

    @Override
    public LanPeerInfo info(String host, int port) throws IOException {
        return toInfo(client.info(host, port));
    }

    @Override
    public LanPeerInfo info(String host, int port, LanTransferControl control) throws IOException {
        return toInfo(client.info(host, port, unwrapControl(control)));
    }

    @Override
    public List<LanShare> shares(String host, int port, String pin) throws IOException {
        List<LanTransferClient.Share> found = client.shares(host, port, pin);
        List<LanShare> out = new ArrayList<>(found.size());
        for (LanTransferClient.Share share : found) {
            out.add(new LanShare(share.token(), share.name(), share.size()));
        }
        return Collections.unmodifiableList(out);
    }

    @Override
    public String download(String host, int port, String pin, LanShare share,
                           String destinationPath, LanProgressListener progress) throws IOException {
        if (share == null) throw new IllegalArgumentException("share is required");
        LanTransferClient.Share backendShare =
                new LanTransferClient.Share(share.token(), share.name(), share.size());
        File saved = client.download(host, port, pin, backendShare,
                new File(destinationPath), progressOf(progress));
        return saved.getAbsolutePath();
    }

    @Override
    public LanUploadResult upload(String host, int port, String pin,
                                  String filePath, LanProgressListener progress) throws IOException {
        return toUpload(client.upload(host, port, pin, new File(filePath), progressOf(progress)));
    }

    @Override
    public LanUploadResult upload(String host, int port, String pin, String filePath,
                                  LanProgressListener progress, LanTransferControl control)
            throws IOException {
        return toUpload(client.upload(host, port, pin, new File(filePath),
                progressOf(progress), unwrapControl(control)));
    }

    @Override
    public LanUploadResult uploadText(String host, int port, String pin, String name,
                                     String text, LanProgressListener progress) throws IOException {
        return toUpload(client.uploadText(host, port, pin, name, text, progressOf(progress)));
    }

    @Override
    public LanTransferControl newTransferControl() {
        ControlHandle handle = new ControlHandle();
        return handle;
    }

    @Override
    public boolean isTransferCancellation(Throwable error) {
        return TransferCancelledException.isCancellation(error);
    }

    @Override
    public LanReceiverSession createReceiver(String incomingDirPath, String deviceName,
                                             String pin, int port) {
        LanTransferServer server = new LanTransferServer(
                new File(incomingDirPath), deviceName, pin, port);
        ReceiverHandle handle = new ReceiverHandle();
        handle.server = server;
        return handle;
    }

    @Override
    public LanNsdRegistration advertise(String deviceName, int port) {
        LanTransferNsd.Registration registration = LanTransferNsd.register(appContext, deviceName, port);
        return registration::stop;
    }

    @Override
    public LanNsdRegistration discoverPeers(LanDiscoveryListener listener) {
        LanTransferNsd.Registration registration = LanTransferNsd.discover(
                appContext, new LanTransferNsd.DiscoveryListener() {
                    @Override public void onPeer(String name, String host, int port) {
                        if (listener != null) listener.onPeer(name, host, port);
                    }

                    @Override public void onError(String message) {
                        if (listener != null) listener.onError(message);
                    }
                });
        return registration::stop;
    }

    private static LanPeerInfo toInfo(LanTransferClient.Info info) {
        return new LanPeerInfo(info.name(), info.version());
    }

    private static LanUploadResult toUpload(LanTransferClient.UploadResult result) {
        return new LanUploadResult(result.name(), result.bytes());
    }

    private static LanTransferClient.Progress progressOf(LanProgressListener listener) {
        return listener == null ? null : listener::onProgress;
    }

    private static TransferControl unwrapControl(LanTransferControl control) {
        return control instanceof ControlHandle ? ((ControlHandle) control).delegate : null;
    }

    private static final class ControlHandle implements LanTransferControl {
        private final TransferControl delegate = new TransferControl();

        ControlHandle() {
        }

        @Override public void cancel() { delegate.cancel(); }
        @Override public void pause() { delegate.pause(); }
        @Override public void resume() { delegate.resume(); }
        @Override public boolean isCancelled() { return delegate.isCancelled(); }
        @Override public boolean isPaused() { return delegate.isPaused(); }
        @Override public void checkpoint() { delegate.checkpoint(); }
    }

    private static final class ReceiverHandle implements LanReceiverSession {
        private LanTransferServer server;

        ReceiverHandle() {
        }

        @Override public void setListener(LanReceiverListener listener) {
            server.setListener(listener == null ? null
                    : file -> listener.onUploadSaved(file.getName(), file.getAbsolutePath()));
        }

        @Override public void start() throws IOException { server.start(); }
        @Override public void requestStop() { server.requestStop(); }
        @Override public void close() { server.close(); }
        @Override public boolean isRunning() { return server.isRunning(); }
        @Override public int port() { return server.port(); }
        @Override public String pin() { return server.pin(); }
        @Override public String deviceName() { return server.deviceName(); }

        @Override public LanSharedFile share(String filePath) {
            LanTransferServer.Share added = server.share(new File(filePath));
            return new LanSharedFile(added.token(), added.file().getAbsolutePath(), added.file().getName());
        }

        @Override public void unshare(String token) { server.unshare(token); }

        @Override public List<LanSharedFile> shares() {
            List<LanTransferServer.Share> raw = server.shares();
            List<LanSharedFile> out = new ArrayList<>(raw.size());
            for (LanTransferServer.Share share : raw) {
                out.add(new LanSharedFile(share.token(), share.file().getAbsolutePath(),
                        share.file().getName()));
            }
            return Collections.unmodifiableList(out);
        }
    }
}
