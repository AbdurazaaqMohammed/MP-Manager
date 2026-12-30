package io.github.abdurazaaqmohammed.data.network.common;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.content.ContextCompat;

import java.io.IOException;
import java.net.URI;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.prefs.SidebarPins;
import io.github.abdurazaaqmohammed.domain.network.common.NetworkAccess;
import io.github.abdurazaaqmohammed.domain.network.common.NetworkConnectionPort;
import io.github.abdurazaaqmohammed.domain.network.common.NetworkConnectionProfile;
import io.github.abdurazaaqmohammed.domain.network.common.NetworkDiscoveryListener;
import io.github.abdurazaaqmohammed.domain.network.common.NetworkDiscoveryPort;
import io.github.abdurazaaqmohammed.domain.network.common.NetworkDiscoverySession;
import io.github.abdurazaaqmohammed.domain.network.common.NetworkProfileLogicPort;
import io.github.abdurazaaqmohammed.domain.network.common.NetworkProfileStorePort;
import io.github.abdurazaaqmohammed.domain.network.common.NetworkProtocolCatalogPort;
import io.github.abdurazaaqmohammed.domain.network.common.NetworkProtocolInfo;
import io.github.abdurazaaqmohammed.domain.network.common.ValidationResult;
import io.github.abdurazaaqmohammed.util.Exceptions;

/** Delegating adapter for saved connection records, validation, pins, and discovery. */
public final class NetworkConnectionPortImpl implements NetworkConnectionPort {
    private final Context appContext;
    private final NetworkProtocolCatalogPort protocolCatalog;
    private final NetworkProfileLogicPort profileLogic;
    private final NetworkProfileStorePort profileStore;
    private final NetworkDiscoveryPort discovery;

    public NetworkConnectionPortImpl(Context context, NetworkProtocolCatalogPort protocolCatalog,
                                     NetworkProfileLogicPort profileLogic,
                                     NetworkProfileStorePort profileStore,
                                     NetworkDiscoveryPort discovery) {
        this.appContext = NetworkHostSupport.appContext(context);
        this.protocolCatalog = protocolCatalog;
        this.profileLogic = profileLogic;
        this.profileStore = profileStore;
        this.discovery = discovery;
    }

    @Override
    public List<String> protocolIds() {
        return protocolCatalog.ids();
    }

    @Override
    public NetworkProtocolInfo protocolInfo(String protocolId) {
        return protocolCatalog.info(protocolId);
    }

    @Override
    public ValidationResult validateNetworkProfile(NetworkConnectionProfile profile) {
        if (profile == null) throw new IllegalArgumentException("profile is required");
        try {
            profileLogic.validate(profile);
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
        return profileLogic.canonicalAddress(profile);
    }

    @Override
    public boolean sameEndpoint(NetworkConnectionProfile first, NetworkConnectionProfile second) {
        if (first == null || second == null) return false;
        return profileLogic.sameEndpoint(first, second);
    }

    @Override
    public String normalizeFingerprint(String rawFingerprint) {
        return profileLogic.fingerprintOf(rawFingerprint);
    }

    @Override
    public String pinnedFingerprintForDisplay(NetworkConnectionProfile profile) {
        if (profile == null) return "";
        try {
            return profileLogic.pinnedFingerprint(profile);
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
            return profileStore.load();
        } catch (Exception e) {
            throw asIOException(e);
        }
    }

    @Override
    public void saveNetworkProfile(NetworkConnectionProfile profile, boolean pinSidebar)
            throws IOException {
        if (profile == null) throw new IllegalArgumentException("profile is required");
        try {
            profileStore.put(profile, false);
            if (pinSidebar) SidebarPins.add(appContext, profileLogic.pinId(profile));
            else SidebarPins.remove(appContext, profileLogic.pinId(profile));
        } catch (Exception e) {
            throw asIOException(e);
        }
    }

    @Override
    public void deleteNetworkProfile(String protocol, String name) throws IOException {
        try {
            profileStore.remove(protocol, name);
        } catch (Exception e) {
            throw asIOException(e);
        }
    }

    @Override
    public void clearNetworkProfiles() throws IOException {
        try {
            profileStore.clear();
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
        return discovery.open(listener);
    }

    @Override
    public String discoveryEndpointKey(NetworkConnectionProfile profile) {
        return discovery.endpointKey(profile);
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
}
