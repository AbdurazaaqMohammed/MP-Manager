package io.github.abdurazaaqmohammed.feature.apk;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProfile;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProfileBackendPort;

/**
 * Bridges AAPT2 profile persistence to Aapt2ProfileManager in the same package.
 * Each bridge instance owns one manager so in-memory ordering and preferences agree.
 */
public final class ApkOptProfileBackendBridge implements ApkOptProfileBackendPort {
    private final Aapt2ProfileManager manager;

    public ApkOptProfileBackendBridge() {
        try {
            this.manager = new Aapt2ProfileManager(ApkOptEngineBridge.bridgeContext());
        } catch (Exception e) {
            throw new IllegalStateException("Cannot initialize AAPT2 profile store", e);
        }
    }

    @Override
    public ApkOptProfile deviceProfile() {
        return toDomain(manager.deviceProfile());
    }

    @Override
    public List<ApkOptProfile> getProfiles() {
        List<ApkOptProfile> out = new ArrayList<>();
        for (Aapt2Profile item : manager.getProfiles()) {
            ApkOptProfile converted = toDomain(item);
            if (converted != null) out.add(converted);
        }
        return out;
    }

    @Override
    public ApkOptProfile getProfile(int index) {
        return toDomain(manager.getProfile(index));
    }

    @Override
    public void add(ApkOptProfile profile) {
        if (profile == null) return;
        manager.add(toLegacy(profile));
    }

    @Override
    public void update(int index, ApkOptProfile profile) {
        if (profile == null) return;
        manager.update(index, toLegacy(profile));
    }

    @Override
    public void delete(int index) {
        manager.delete(index);
    }

    @Override
    public ApkOptProfile getLastUsed() {
        return toDomain(manager.getLastUsed());
    }

    @Override
    public void setLastUsed(ApkOptProfile profile) {
        if (profile == null) return;
        manager.setLastUsed(toLegacy(profile));
    }

    @Override
    public int lastSelectedIndex() {
        return manager.lastSelectedIndex();
    }

    @Override
    public void setLastSelectedIndex(int index) {
        manager.setLastSelectedIndex(index);
    }

    @Override
    public String deviceLocaleQualifier() {
        try {
            String result = Aapt2ProfileManager.localeQualifier(Locale.getDefault());
            return result == null ? "" : String.valueOf(result);
        } catch (Exception e) {
            throw new IllegalStateException("localeQualifier failed", e);
        }
    }

    private static Aapt2Profile toLegacy(ApkOptProfile profile) {
        return new Aapt2Profile(profile.getName(), profile.getDensities(),
                profile.getConfigurations(), profile.getAbis(), profile.getMinSdk(),
                profile.getTargetSdk(), profile.isDeviceDefault());
    }

    private static ApkOptProfile toDomain(Aapt2Profile profile) {
        if (profile == null) return null;
        return new ApkOptProfile(
                profile.getName(),
                profile.getDensities(),
                profile.getConfigurations(),
                profile.getAbis(),
                profile.getMinSdk(),
                profile.getTargetSdk(),
                profile.isDeviceDefault());
    }
}
