package io.github.abdurazaaqmohammed.domain.privilege;

/**
 * Elevated-mode state queries. The composition root binds the privilege-backed
 * implementation; the port hides Context and the privilege types.
 */
public interface RootStatePort {
    boolean rootModeActive();
    boolean rootAvailable();
    boolean rootAvailableCached();
    boolean rootExtractorEnabled();
    boolean shizukuModeActive();
    boolean shizukuReady();
    boolean rootShellReady();
    boolean usageAccessGranted();
}