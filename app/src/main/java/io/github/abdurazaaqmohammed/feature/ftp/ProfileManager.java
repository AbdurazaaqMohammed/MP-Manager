package io.github.abdurazaaqmohammed.feature.ftp;

import android.content.Context;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;


import io.github.abdurazaaqmohammed.domain.network.common.FtpProfile;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.domain.settings.navigation.SidebarPinsPort;
import io.github.abdurazaaqmohammed.feature.api.FeaturePortsHolder;

public class ProfileManager {

    /** FTP profile texts; the composition root binds them via {@link #setTexts}. */
    private static volatile java.util.function.Supplier<io.github.abdurazaaqmohammed.domain.network.FtpProfileTexts> texts =
            () -> { throw new IllegalStateException("FtpProfileTexts not bound"); };

    /** Binds the FTP profile texts at the composition root. */
    public static void setTexts(java.util.function.Supplier<io.github.abdurazaaqmohammed.domain.network.FtpProfileTexts> supplier) { texts = supplier; }
    private static final String PREFS_NAME = "FtpProfiles";
    private static final String PROFILES_KEY = "profiles";
    private final String DEFAULT_SERVER_PROFILE;
    private final String DEFAULT_CLIENT_PROFILE;
    private final UiStorePort.Store prefs;
    private List<FtpProfile> profiles;
    private final Gson gson;
    private final Context context;

    public ProfileManager(Context context) {
        this.context = context.getApplicationContext();
        prefs = uiStore().open(PREFS_NAME);
        DEFAULT_SERVER_PROFILE = texts.get().defaultServer();
        DEFAULT_CLIENT_PROFILE = texts.get().defaultClient();
        gson = new Gson();
        loadProfiles();
        ensureDefaultProfiles();
    }

    private void loadProfiles() {
        String json = prefs.getString(PROFILES_KEY, null);
        Type type = new TypeToken<List<FtpProfile>>(){}.getType();
        profiles = json != null ? gson.fromJson(json, type) : new ArrayList<>();
    }

    private void saveProfiles() {
        String json = gson.toJson(profiles);
        prefs.edit().putString(PROFILES_KEY, json).apply();
    }

    private void ensureDefaultProfiles() {
        if (profiles.isEmpty()) {
            // Add default server profile
            profiles.add(new FtpProfile(
                    DEFAULT_SERVER_PROFILE,
                    "192.168.1.1",
                    2121,
                    "admin",
                    "admin",
                    true
            ));

            // Add default client profile
            profiles.add(new FtpProfile(
                    DEFAULT_CLIENT_PROFILE,
                    "192.168.1.1",
                    2121,
                    "admin",
                    "admin",
                    false
            ));

            saveProfiles();
        }
    }

    public void addProfile(FtpProfile profile) {
        profiles.add(profile);
        saveProfiles();
    }

    public void updateProfile(int index, FtpProfile profile) {
        if (index >= 0 && index < profiles.size()) {
            FtpProfile old = profiles.get(index);
            profiles.set(index, profile);
            saveProfiles();
            if (!old.isServerProfile() && !profile.isServerProfile())
                sidebarPins().replace(SidebarPinsPort.FTP_PREFIX + old.getName(), SidebarPinsPort.FTP_PREFIX + profile.getName());
        }
    }

    public void deleteProfile(int index) {
        if (profiles.size() > 1) { // Don't allow deleting the last profile
            FtpProfile old = profiles.remove(index);
            saveProfiles();
            if (!old.isServerProfile()) sidebarPins().remove(SidebarPinsPort.FTP_PREFIX + old.getName());
        }
    }

    public List<FtpProfile> getProfiles() {
        return new ArrayList<>(profiles); // Return a copy to prevent external modification
    }

    public FtpProfile getProfile(int index) {
        if (index >= 0 && index < profiles.size()) {
            return profiles.get(index);
        }
        return null;
    }

    private static SidebarPinsPort sidebarPins() {
        return io.github.abdurazaaqmohammed.feature.api.FeaturePortsHolder.get().sidebarPins();
    }

    private static UiStorePort uiStore() {
        return io.github.abdurazaaqmohammed.feature.api.FeaturePortsHolder.get().uiStore();
    }
}
