package io.github.abdurazaaqmohammed.domain.tools.appops;

/**
 * Elevated-channel routing rules.
 *
 * <p>Moved verbatim from
 * {@code feature/system/appops/AppOpsEngine.java:71-131} (bake row 40);
 * bodies and signatures are unchanged except that members are public so
 * the feature layer and tests can reach them across packages.
 */
public final class AppOpsChannelRules {

    private AppOpsChannelRules() {}

    /** Elevated channel chosen by {@link #resolveElevatedChannel} (routing priority ROOT &gt; DHIZUKU &gt; SHIZUKU). */
    public enum ElevatedChannel { NONE, ROOT, DHIZUKU, SHIZUKU }

    /**
     * Privilege kind one command needs. The channel must hold this kind or
     * it is never selected — matching capability, not priority order:
     * shell commands need a shell or root uid, root-only commands need root.
     */
    public enum CommandKind { SHELL, ROOT_ONLY }

    /**
     * Pure matching decision: a channel is a candidate only when it is
     * enabled, authorized, and its uid can actually run commands of the
     * requested kind. Dhizuku runs commands inside the Dhizuku app process
     * (an app uid, not shell 2000 or root), so {@code cmd}/{@code pm}/
     * {@code dumpsys}/{@code am} fail there with SecurityException and
     * Dhizuku is never a candidate for {@link CommandKind#SHELL}.
     * ROOT beats SHIZUKU when both qualify (fuller privilege, deterministic
     * tie-break, not a fallback trial). NONE leaves a reason via the out
     * string when the requested kind is unavailable on every channel.
     */
    public static ElevatedChannel resolveElevatedChannel(
            CommandKind kind,
            boolean rootEnabled, boolean rootAvailable,
            boolean dhizukuEnabled, boolean dhizukuGranted,
            boolean shizukuEnabled, boolean shizukuReady,
            StringBuilder reasonOut) {
        boolean rootOk = rootEnabled && rootAvailable;
        boolean shizukuOk = shizukuEnabled && shizukuReady;
        boolean dhizukuOk = dhizukuEnabled && dhizukuGranted;
        switch (kind) {
            case ROOT_ONLY:
                if (rootOk) return ElevatedChannel.ROOT;
                reasonOut.append("Root is not available");
                return ElevatedChannel.NONE;
            case SHELL:
            default:
                if (rootOk) return ElevatedChannel.ROOT;
                if (shizukuOk) return ElevatedChannel.SHIZUKU;
                if (dhizukuOk) {
                    // Last resort: the command will fail with a security
                    // exception; report why instead of pretending a chance.
                    reasonOut.append("Dhizuku holds device-owner powers only; "
                            + "it cannot run shell commands");
                    return ElevatedChannel.DHIZUKU;
                }
                reasonOut.append("Requires root or Shizuku");
                return ElevatedChannel.NONE;
        }
    }

    /** True when {@code kind} can run on any enabled channel on this device. */
    public static boolean channelSupportsKind(CommandKind kind,
            boolean rootEnabled, boolean rootAvailable,
            boolean dhizukuEnabled, boolean dhizukuGranted,
            boolean shizukuEnabled, boolean shizukuReady) {
        StringBuilder ignore = new StringBuilder();
        return resolveElevatedChannel(kind, rootEnabled, rootAvailable,
                dhizukuEnabled, dhizukuGranted, shizukuEnabled, shizukuReady,
                ignore) != ElevatedChannel.NONE;
    }
}