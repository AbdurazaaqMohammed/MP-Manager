package io.github.abdurazaaqmohammed.domain.apk.optimize;

import java.util.List;

/** Persists AAPT2 filter profiles through the owning feature profile store. */
public interface ApkOptProfileBackendPort {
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
