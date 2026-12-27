package io.github.abdurazaaqmohammed.domain.apk.optimize;

import java.util.List;

/**
 * Persists AAPT2 filter profiles and last-used selection. Obtain one instance per
 * screen session and reuse it so in-memory ordering and stored preferences agree.
 */
public interface ApkOptProfileStore {
    ApkOptProfile deviceProfile();

    List<ApkOptProfile> getProfiles();

    ApkOptProfile getProfile(int index);

    void add(ApkOptProfile profile);

    void update(int index, ApkOptProfile profile);

    void delete(int index);

    ApkOptProfile getLastUsed();

    void setLastUsed(ApkOptProfile profile);

    int lastSelectedIndex();

    void setLastSelectedIndex(int index);

    String deviceLocaleQualifier();
}
