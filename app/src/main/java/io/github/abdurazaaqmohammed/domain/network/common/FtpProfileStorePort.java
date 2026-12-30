package io.github.abdurazaaqmohammed.domain.network.common;

import java.util.List;

/** Storage operations for FTP connection profiles. */
public interface FtpProfileStorePort {

    /** Returns the stored profiles. Each call reads the current state. */
    List<FtpProfile> getProfiles();

    /** Adds a profile and persists the store. */
    void addProfile(FtpProfile profile);

    /** Replaces the profile at the given index. */
    void updateProfile(int index, FtpProfile profile);

    /** Deletes the profile at the given index. */
    void deleteProfile(int index);
}
