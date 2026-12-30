package io.github.abdurazaaqmohammed.data.network.common;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.data.prefs.SidebarPins;
import io.github.abdurazaaqmohammed.domain.network.common.FtpConnectionProfile;
import io.github.abdurazaaqmohammed.domain.network.common.FtpProfile;
import io.github.abdurazaaqmohammed.domain.network.common.FtpProfilePort;
import io.github.abdurazaaqmohammed.domain.network.common.FtpProfileStorePort;

/** Adapts the existing FTP profile store and sidebar pins to the domain port. */
public final class FtpProfilePortImpl implements FtpProfilePort {
    private final Context appContext;
    private final FtpProfileStorePort ftpProfiles;

    public FtpProfilePortImpl(Context context, FtpProfileStorePort ftpProfiles) {
        this.appContext = NetworkHostSupport.appContext(context);
        this.ftpProfiles = ftpProfiles;
    }

    @Override
    public List<FtpConnectionProfile> loadFtpProfiles(boolean serverProfile) {
        List<FtpConnectionProfile> out = new ArrayList<>();
        for (FtpProfile profile : ftpProfiles.getProfiles()) {
            if (profile.isServerProfile() == serverProfile) out.add(toDto(profile));
        }
        return out;
    }

    @Override
    public List<FtpConnectionProfile> loadAllFtpProfiles() {
        List<FtpConnectionProfile> out = new ArrayList<>();
        for (FtpProfile profile : ftpProfiles.getProfiles()) {
            out.add(toDto(profile));
        }
        return out;
    }

    @Override
    public FtpConnectionProfile findFtpProfile(String name, boolean serverProfile) {
        for (FtpProfile profile : ftpProfiles.getProfiles()) {
            if (profile.isServerProfile() == serverProfile
                    && (name == null ? profile.getName() == null : name.equals(profile.getName()))) {
                return toDto(profile);
            }
        }
        return null;
    }

    @Override
    public void saveFtpProfile(FtpConnectionProfile profile, String previousName, boolean pinSidebar) {
        if (profile == null) throw new IllegalArgumentException("profile is required");
        List<FtpProfile> all = ftpProfiles.getProfiles();
        boolean serverFlag = profile.isServerProfile();
        String newName = profile.getName();
        int index = -1;
        for (int i = 0; i < all.size(); i++) {
            FtpProfile p = all.get(i);
            boolean nameMatches = (previousName != null && previousName.equals(p.getName()))
                    || (newName == null ? p.getName() == null : newName.equals(p.getName()));
            if (p.isServerProfile() == serverFlag && nameMatches) {
                index = i;
                if (previousName != null && previousName.equals(p.getName())) break;
            }
        }
        FtpProfile fp = toFeature(profile);
        if (index >= 0) ftpProfiles.updateProfile(index, fp);
        else ftpProfiles.addProfile(fp);
        if (!serverFlag) {
            String id = SidebarPins.FTP_PREFIX + fp.getName();
            if (pinSidebar) SidebarPins.add(appContext, id);
            else SidebarPins.remove(appContext, id);
        }
    }

    @Override
    public void deleteFtpProfile(String name, boolean serverProfile) {
        List<FtpProfile> all = ftpProfiles.getProfiles();
        for (int i = 0; i < all.size(); i++) {
            FtpProfile p = all.get(i);
            if (p.isServerProfile() == serverProfile
                    && (name == null ? p.getName() == null : name.equals(p.getName()))) {
                ftpProfiles.deleteProfile(i);
                break;
            }
        }
    }

    @Override
    public void updateFtpProfileAtIndex(int index, FtpConnectionProfile profile) {
        if (profile == null) throw new IllegalArgumentException("profile is required");
        ftpProfiles.updateProfile(index, toFeature(profile));
    }

    @Override
    public void deleteFtpProfileAtIndex(int index) {
        if (index < 0 || index >= ftpProfiles.getProfiles().size()) return;
        ftpProfiles.deleteProfile(index);
    }

    @Override
    public int lastSelectedFtpProfileIndex(boolean serverProfile) {
        return prefs().getInt(selectionKey(serverProfile), 0);
    }

    @Override
    public void setLastSelectedFtpProfileIndex(boolean serverProfile, int index) {
        prefs().edit().putInt(selectionKey(serverProfile), index).apply();
    }

    @Override
    public int initialFtpSelectionIndex(boolean serverProfile, int count) {
        if (count <= 0) return 0;
        return Math.max(0, Math.min(count - 1, lastSelectedFtpProfileIndex(serverProfile)));
    }

    @Override
    public boolean isFtpProfilePinned(String profileName) {
        return SidebarPins.isPinned(appContext, ftpPinId(profileName));
    }

    @Override
    public void setFtpProfilePinned(String profileName, boolean pinned) {
        String id = ftpPinId(profileName);
        if (pinned) SidebarPins.add(appContext, id);
        else SidebarPins.remove(appContext, id);
    }

    private static String selectionKey(boolean serverProfile) {
        return serverProfile ? "lastSelectedServerProfile" : "lastSelectedClientProfile";
    }

    private static String ftpPinId(String profileName) {
        return SidebarPins.FTP_PREFIX + (profileName == null ? "" : profileName);
    }

    private SharedPreferences prefs() {
        return PreferenceManager.getDefaultSharedPreferences(appContext);
    }

    private static FtpConnectionProfile toDto(FtpProfile profile) {
        return new FtpConnectionProfile(profile.getName(), profile.getIp(), profile.getPort(),
                profile.getUsername(), profile.getPassword(), profile.isServerProfile(),
                profile.getSecurityType());
    }

    private static FtpProfile toFeature(FtpConnectionProfile dto) {
        return new FtpProfile(dto.getName(), dto.getIp(), dto.getPort(), dto.getUsername(),
                dto.getPassword(), dto.isServerProfile(), dto.getSecurityType());
    }
}
