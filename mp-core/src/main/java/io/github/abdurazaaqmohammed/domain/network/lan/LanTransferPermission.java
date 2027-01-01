package io.github.abdurazaaqmohammed.domain.network.lan;

/** Android 17 local network enforcement; Android 16's opt-in used a different permission. */
public final class LanTransferPermission {
    public static final String NAME = "android.permission.ACCESS_LOCAL_NETWORK";

    private LanTransferPermission() {
    }

    public static boolean isRequired(int deviceSdk, int targetSdk) {
        return deviceSdk >= 37 && targetSdk >= 37;
    }

    public static boolean hasAccess(int deviceSdk, int targetSdk, boolean granted) {
        return !isRequired(deviceSdk, targetSdk) || granted;
    }
}
