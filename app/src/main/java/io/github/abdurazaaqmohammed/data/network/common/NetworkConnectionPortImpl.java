package io.github.abdurazaaqmohammed.data.network.common;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.content.ContextCompat;

import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.prefs.SidebarPins;
import io.github.abdurazaaqmohammed.domain.network.common.NetworkConnectionPort;
import io.github.abdurazaaqmohammed.domain.network.common.NetworkConnectionProfile;
import io.github.abdurazaaqmohammed.domain.network.common.NetworkDiscoveryListener;
import io.github.abdurazaaqmohammed.domain.network.common.NetworkDiscoverySession;
import io.github.abdurazaaqmohammed.domain.network.common.NetworkProtocolInfo;
import io.github.abdurazaaqmohammed.domain.network.common.ValidationResult;
import io.github.abdurazaaqmohammed.feature.files.network.NetworkAccess;
import io.github.abdurazaaqmohammed.feature.files.network.NetworkDiscovery;
import io.github.abdurazaaqmohammed.feature.files.network.NetworkProfile;
import io.github.abdurazaaqmohammed.feature.files.network.NetworkProfileStore;
import io.github.abdurazaaqmohammed.feature.files.network.NetworkProtocol;
import io.github.abdurazaaqmohammed.feature.files.network.NetworkProtocolRegistry;
import io.github.abdurazaaqmohammed.util.Exceptions;

/** Delegating adapter for saved connection records, validation, pins, and discovery. */
public final class NetworkConnectionPortImpl implements NetworkConnectionPort {
    private final Context appContext;

    public NetworkConnectionPortImpl(Context context) {
        this.appContext = NetworkHostSupport.appContext(context);
    }

    @Override
    public List<String> protocolIds() {
        return NetworkProtocolRegistry.ids();
    }

    @Override
    public NetworkProtocolInfo protocolInfo(String protocolId) {
        NetworkProtocol protocol = NetworkProtocolRegistry.get(protocolId);
        if (protocol == null) return null;
        String label = protocol.labelRes() == 0 ? "" : appContext.getString(protocol.labelRes());
        int hintRes = protocol.addressHintRes();
        String addressHint = appContext.getString(hintRes == 0
                ? R.string.network_webdav_address : hintRes);
        int helpRes = protocol.helpRes();
        String help = appContext.getString(helpRes == 0 ? R.string.network_webdav_help : helpRes);
        return new NetworkProtocolInfo(protocol.id(), label, addressHint, help,
                protocol.supportsHostKeyPin());
    }

    @Override
    public ValidationResult validateNetworkProfile(NetworkConnectionProfile profile) {
        if (profile == null) throw new IllegalArgumentException("profile is required");
        NetworkProfile backend = toFeature(profile);
        try {
            backend.validate();
            copyBack(backend, profile);
            return ValidationResult.ok();
        } catch (IllegalArgumentException e) {
            String message = Exceptions.briefMessage(e);
            String protocol = nz(profile.protocol);
            String field;
            if (protocol.equals("sftp") && message.contains("username")) field = "username";
            else if (protocol.equals("sftp") && message.contains("password")) field = "password";
            else if (message.contains("fingerprint") || message.contains("host key")) field = "hostKey";
            else if (protocol.equals("sftp") && message.contains("key")) field = "key";
            else field = "address";
            return ValidationResult.error(field, message);
        }
    }

    @Override
    public String canonicalAddress(NetworkConnectionProfile profile) {
        return toFeature(profile).canonicalAddress();
    }

    @Override
    public boolean sameEndpoint(NetworkConnectionProfile first, NetworkConnectionProfile second) {
        if (first == null || second == null) return false;
        return toFeature(first).sameEndpoint(toFeature(second));
    }

    @Override
    public String normalizeFingerprint(String rawFingerprint) {
        return NetworkProfile.fingerprintOf(rawFingerprint);
    }

    @Override
    public String pinnedFingerprintForDisplay(NetworkConnectionProfile profile) {
        if (profile == null) return "";
        try {
            return toFeature(profile).pinnedFingerprint();
        } catch (IllegalArgumentException corrupt) {
            return profile.hostKeyFingerprint == null ? "" : profile.hostKeyFingerprint.trim();
        }
    }

    @Override
    public String pinEndpointKey(String rawAddress, String portText, String username) {
        String raw = rawAddress == null ? "" : rawAddress.trim();
        String host = raw.toLowerCase(Locale.ROOT);
        String resolvedPort = portText == null ? "22" : portText.trim();
        String account = username == null ? "" : username;
        try {
            URI uri = new URI(raw);
            if (uri.getHost() != null) {
                host = uri.getHost().toLowerCase(Locale.ROOT);
                if (host.startsWith("[") && host.endsWith("]")) {
                    host = host.substring(1, host.length() - 1);
                }
                resolvedPort = String.valueOf(uri.getPort() == -1 ? 22 : uri.getPort());
            }
        } catch (Exception ignored) {
            // Validation reports the address problem; keep raw text for the pin key.
        }
        return host + "\n" + resolvedPort + "\n" + account;
    }

    @Override
    public ValidationResult validateFtpEndpoint(String host, int port) {
        if (port < 1 || port > 65535) {
            return ValidationResult.error("port",
                    appContext.getString(R.string.network_invalid_port));
        }
        String cleanHost = host == null ? "" : host.trim();
        try {
            new URI("ftp", null, cleanHost, port, "/", null, null);
        } catch (Exception e) {
            return invalidFtpHost();
        }
        if (cleanHost.isEmpty() || cleanHost.contains("/") || cleanHost.contains("\\")) {
            return invalidFtpHost();
        }
        return ValidationResult.ok();
    }

    @Override
    public String defaultFtpProfileName(String name, String host, int port) {
        String trimmed = name == null ? "" : name.trim();
        return trimmed.isEmpty() ? (host == null ? "" : host) + ":" + port : trimmed;
    }

    @Override
    public String ftpConnectionUri(String host, int port) {
        try {
            return new URI("ftp", null, host, port, "/", null, null).toString();
        } catch (Exception e) {
            throw new IllegalArgumentException(Exceptions.briefMessage(e), e);
        }
    }

    @Override
    public List<String> ftpSecurityOptions() {
        return Arrays.asList(appContext.getResources().getStringArray(R.array.ftp_security_options));
    }

    @Override
    public int ftpSecurityIndexOf(String label) {
        if (label == null) return 0;
        List<String> options = ftpSecurityOptions();
        for (int i = 0; i < options.size(); i++) {
            if (options.get(i).contentEquals(label)) return i;
        }
        return 0;
    }

    @Override
    public String ftpSecurityLabel(int securityType) {
        List<String> options = ftpSecurityOptions();
        if (options.isEmpty()) return "";
        return options.get(Math.max(0, Math.min(options.size() - 1, securityType)));
    }

    @Override
    public List<NetworkConnectionProfile> loadNetworkProfiles() throws IOException {
        try {
            List<NetworkProfile> stored = new NetworkProfileStore(appContext).load();
            List<NetworkConnectionProfile> out = new ArrayList<>(stored.size());
            for (NetworkProfile profile : stored) out.add(toDto(profile));
            return out;
        } catch (Exception e) {
            throw asIOException(e);
        }
    }

    @Override
    public void saveNetworkProfile(NetworkConnectionProfile profile, boolean pinSidebar)
            throws IOException {
        if (profile == null) throw new IllegalArgumentException("profile is required");
        NetworkProfile backend = toFeature(profile);
        try {
            new NetworkProfileStore(appContext).put(backend, false);
            if (pinSidebar) SidebarPins.add(appContext, backend.pinId());
            else SidebarPins.remove(appContext, backend.pinId());
        } catch (Exception e) {
            throw asIOException(e);
        }
    }

    @Override
    public void deleteNetworkProfile(String protocol, String name) throws IOException {
        NetworkProfile backend = new NetworkProfile();
        backend.protocol = nz(protocol);
        backend.name = nz(name);
        try {
            new NetworkProfileStore(appContext).remove(backend);
        } catch (Exception e) {
            throw asIOException(e);
        }
    }

    @Override
    public void clearNetworkProfiles() throws IOException {
        NetworkProfileStore store = new NetworkProfileStore(appContext);
        try {
            List<NetworkProfile> stored = new ArrayList<>(store.load());
            for (NetworkProfile profile : stored) store.remove(profile);
        } catch (Exception e) {
            throw asIOException(e);
        }
    }

    @Override
    public boolean isPinned(String pinId) {
        return pinId != null && SidebarPins.isPinned(appContext, pinId);
    }

    @Override
    public void setPinned(String pinId, boolean pinned) {
        if (pinId == null || pinId.isEmpty()) return;
        if (pinned) SidebarPins.add(appContext, pinId);
        else SidebarPins.remove(appContext, pinId);
    }

    @Override
    public String localNetworkPermissionName() {
        return NetworkAccess.PERMISSION;
    }

    @Override
    public boolean hasLocalNetworkPermission() {
        return Build.VERSION.SDK_INT < 37
                || ContextCompat.checkSelfPermission(appContext, NetworkAccess.PERMISSION)
                == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public boolean requiresLocalNetworkPermission(String address) throws IOException {
        return NetworkAccess.requiresPermission(address);
    }

    @Override
    public NetworkDiscoverySession createDiscovery(NetworkDiscoveryListener listener) {
        NetworkDiscovery session = new NetworkDiscovery(appContext, new NetworkDiscovery.Listener() {
            @Override public void found(NetworkProfile profile) {
                if (listener != null) listener.onFound(toDto(profile));
            }

            @Override public void status(String message) {
                if (listener != null) listener.onStatus(message);
            }
        });
        DiscoveryHandle handle = new DiscoveryHandle();
        handle.session = session;
        return handle;
    }

    @Override
    public String discoveryEndpointKey(NetworkConnectionProfile profile) {
        return NetworkDiscovery.endpointKey(toFeature(profile));
    }

    private ValidationResult invalidFtpHost() {
        return ValidationResult.error("address",
                appContext.getString(R.string.network_invalid_host));
    }

    private static String nz(String value) {
        return value == null ? "" : value;
    }

    private static IOException asIOException(Exception e) {
        return e instanceof IOException ? (IOException) e : new IOException(e);
    }

    private static NetworkProfile toFeature(NetworkConnectionProfile dto) {
        NetworkProfile p = new NetworkProfile();
        p.name = nz(dto.name);
        p.protocol = nz(dto.protocol);
        p.address = nz(dto.address);
        p.username = nz(dto.username);
        p.password = nz(dto.password);
        p.domain = nz(dto.domain);
        p.authentication = nz(dto.authentication);
        p.privateKey = nz(dto.privateKey);
        p.privateKeyPassphrase = nz(dto.privateKeyPassphrase);
        p.privateKeyName = nz(dto.privateKeyName);
        p.hostKeyFingerprint = nz(dto.hostKeyFingerprint);
        p.previousName = dto.previousName;
        return p;
    }

    private static NetworkConnectionProfile toDto(NetworkProfile p) {
        NetworkConnectionProfile dto = new NetworkConnectionProfile();
        copyBack(p, dto);
        return dto;
    }

    private static void copyBack(NetworkProfile p, NetworkConnectionProfile dto) {
        dto.name = nz(p.name);
        dto.protocol = nz(p.protocol);
        dto.address = nz(p.address);
        dto.username = nz(p.username);
        dto.password = nz(p.password);
        dto.domain = nz(p.domain);
        dto.authentication = nz(p.authentication);
        dto.privateKey = nz(p.privateKey);
        dto.privateKeyPassphrase = nz(p.privateKeyPassphrase);
        dto.privateKeyName = nz(p.privateKeyName);
        dto.hostKeyFingerprint = nz(p.hostKeyFingerprint);
        dto.previousName = p.previousName;
    }

    private static final class DiscoveryHandle implements NetworkDiscoverySession {
        private NetworkDiscovery session;

        DiscoveryHandle() {
        }

        @Override public void start() { session.start(); }
        @Override public void scanSmb() { session.scanSmb(); }
        @Override public void close() { session.close(); }
    }
}
