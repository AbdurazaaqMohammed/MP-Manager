package io.github.abdurazaaqmohammed.domain.network.common;

import java.util.List;

/**
 * Repository and sidebar-pin port for FTP client and FTP server profiles.
 * Persistence is delegated to the existing FTP profile store.
 */
public interface FtpProfilePort {

    /** Profiles whose server flag matches {@code serverProfile}, in stored order. */
    List<FtpConnectionProfile> loadFtpProfiles(boolean serverProfile);

    /** Every stored FTP profile in raw store order (indices match index-based methods). */
    List<FtpConnectionProfile> loadAllFtpProfiles();

    /** First matching profile by name and server flag, or null when absent. */
    FtpConnectionProfile findFtpProfile(String name, boolean serverProfile);

    /**
     * Inserts or updates a profile matching {@code previousName} (preferred) or its own name
     * within the same server/client group. For client profiles also updates the sidebar pin
     * according to {@code pinSidebar}.
     */
    void saveFtpProfile(FtpConnectionProfile profile, String previousName, boolean pinSidebar);

    /** Deletes the first matching client or server profile by name using the store's guards. */
    void deleteFtpProfile(String name, boolean serverProfile);

    /** Replaces the entry at a raw-store index (see {@link #loadAllFtpProfiles()}). */
    void updateFtpProfileAtIndex(int index, FtpConnectionProfile profile);

    /** Deletes the entry at a raw-store index using the store's deletion guards. */
    void deleteFtpProfileAtIndex(int index);

    int lastSelectedFtpProfileIndex(boolean serverProfile);

    void setLastSelectedFtpProfileIndex(boolean serverProfile, int index);

    /** Saved selection clamped to {@code [0, count - 1]}, or 0 when {@code count <= 0}. */
    int initialFtpSelectionIndex(boolean serverProfile, int count);

    boolean isFtpProfilePinned(String profileName);

    void setFtpProfilePinned(String profileName, boolean pinned);
}
