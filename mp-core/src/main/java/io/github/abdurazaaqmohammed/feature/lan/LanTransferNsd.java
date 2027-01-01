package io.github.abdurazaaqmohammed.feature.lan;

import android.content.Context;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;

import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.abdurazaaqmohammed.domain.network.lan.LanTransferProtocol;
import io.github.abdurazaaqmohammed.util.Exceptions;

/** mDNS advertisement and peer discovery for the LAN transfer screen. */
public final class LanTransferNsd {

    public interface DiscoveryListener {
        void onPeer(String name, String host, int port);

        void onError(String message);
    }

    public interface Registration {
        void stop();
    }

    private LanTransferNsd() {
    }

    /** Advertises this device while the receive server is running. */
    public static Registration register(Context context, String deviceName, int port) {
        NsdManager nsd = (NsdManager) context.getSystemService(Context.NSD_SERVICE);
        if (nsd == null) return () -> {
        };
        NsdServiceInfo info = new NsdServiceInfo();
        info.setServiceName(deviceName == null ? "MP Manager" : deviceName);
        info.setServiceType(LanTransferProtocol.SERVICE_TYPE);
        info.setPort(port);
        try {
            info.setAttribute("v", String.valueOf(LanTransferProtocol.VERSION));
        } catch (IllegalArgumentException ignored) {
            // Attribute support is best-effort; discovery still works without it.
        }
        NsdManager.RegistrationListener listener = new NsdManager.RegistrationListener() {
            @Override public void onServiceRegistered(NsdServiceInfo serviceInfo) {
            }

            @Override public void onRegistrationFailed(NsdServiceInfo serviceInfo, int errorCode) {
            }

            @Override public void onServiceUnregistered(NsdServiceInfo serviceInfo) {
            }

            @Override public void onUnregistrationFailed(NsdServiceInfo serviceInfo, int errorCode) {
            }
        };
        try {
            nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener);
        } catch (Exception e) {
            return () -> {
            };
        }
        return () -> {
            try {
                nsd.unregisterService(listener);
            } catch (Exception ignored) {
            }
        };
    }

    /** Browses for peers advertising the revision-1 service type. */
    public static Registration discover(Context context, DiscoveryListener listener) {
        NsdManager nsd = (NsdManager) context.getSystemService(Context.NSD_SERVICE);
        if (nsd == null) {
            listener.onError("Network service discovery unavailable");
            return () -> {
            };
        }
        AtomicBoolean active = new AtomicBoolean(true);
        NsdManager.DiscoveryListener discovery = new NsdManager.DiscoveryListener() {
            @Override public void onDiscoveryStarted(String serviceType) {
            }

            @Override public void onServiceFound(NsdServiceInfo serviceInfo) {
                if (!active.get()) return;
                if (!LanTransferProtocol.SERVICE_TYPE.equals(serviceInfo.getServiceType())) return;
                try {
                    nsd.resolveService(serviceInfo, new NsdManager.ResolveListener() {
                        @Override public void onResolveFailed(NsdServiceInfo info, int errorCode) {
                        }

                        @Override public void onServiceResolved(NsdServiceInfo info) {
                            if (!active.get()) return;
                            Map<String, byte[]> attributes = info.getAttributes();
                            byte[] revision = attributes == null ? null : attributes.get("v");
                            if (revision != null && !String.valueOf(LanTransferProtocol.VERSION)
                                    .equals(new String(revision, java.nio.charset.StandardCharsets.UTF_8))) {
                                return;
                            }
                            if (info.getHost() == null) return;
                            listener.onPeer(info.getServiceName(),
                                    info.getHost().getHostAddress(), info.getPort());
                        }
                    });
                } catch (Exception e) {
                    if (active.get()) listener.onError(Exceptions.briefMessage(e));
                }
            }

            @Override public void onServiceLost(NsdServiceInfo serviceInfo) {
            }

            @Override public void onDiscoveryStopped(String serviceType) {
            }

            @Override public void onStartDiscoveryFailed(String serviceType, int errorCode) {
                if (active.get()) listener.onError("Discovery failed (" + errorCode + ")");
            }

            @Override public void onStopDiscoveryFailed(String serviceType, int errorCode) {
            }
        };
        try {
            nsd.discoverServices(LanTransferProtocol.SERVICE_TYPE,
                    NsdManager.PROTOCOL_DNS_SD, discovery);
        } catch (Exception e) {
            active.set(false);
            listener.onError(Exceptions.briefMessage(e));
            return () -> {
            };
        }
        return () -> {
            if (!active.getAndSet(false)) return;
            try {
                nsd.stopServiceDiscovery(discovery);
            } catch (Exception ignored) {
            }
        };
    }
}
