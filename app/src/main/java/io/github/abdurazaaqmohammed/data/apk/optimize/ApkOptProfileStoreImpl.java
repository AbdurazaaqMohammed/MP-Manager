package io.github.abdurazaaqmohammed.data.apk.optimize;

import android.content.Context;

import java.util.List;

import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProfile;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProfileBackendPort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProfileStore;

/** Profile persistence adapter wrapping the AAPT2 profile manager and profile values. */
public final class ApkOptProfileStoreImpl implements ApkOptProfileStore {
    private final ApkOptProfileBackendPort backend;

    public ApkOptProfileStoreImpl(Context context) {
        this.backend = ApkOptProfileBackendPort.defaultInstance();
    }

    @Override
    public ApkOptProfile deviceProfile() {
        return backend.deviceProfile();
    }

    @Override
    public List<ApkOptProfile> getProfiles() {
        return backend.getProfiles();
    }

    @Override
    public ApkOptProfile getProfile(int index) {
        return backend.getProfile(index);
    }

    @Override
    public void add(ApkOptProfile profile) {
        backend.add(profile);
    }

    @Override
    public void update(int index, ApkOptProfile profile) {
        backend.update(index, profile);
    }

    @Override
    public void delete(int index) {
        backend.delete(index);
    }

    @Override
    public ApkOptProfile getLastUsed() {
        return backend.getLastUsed();
    }

    @Override
    public void setLastUsed(ApkOptProfile profile) {
        backend.setLastUsed(profile);
    }

    @Override
    public int lastSelectedIndex() {
        return backend.lastSelectedIndex();
    }

    @Override
    public void setLastSelectedIndex(int index) {
        backend.setLastSelectedIndex(index);
    }

    @Override
    public String deviceLocaleQualifier() {
        return backend.deviceLocaleQualifier();
    }
}
