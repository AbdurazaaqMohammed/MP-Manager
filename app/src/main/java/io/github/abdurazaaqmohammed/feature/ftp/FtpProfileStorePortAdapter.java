package io.github.abdurazaaqmohammed.feature.ftp;

import android.content.Context;

import java.util.List;

import io.github.abdurazaaqmohammed.domain.network.common.FtpProfile;
import io.github.abdurazaaqmohammed.domain.network.common.FtpProfileStorePort;

/** Stores FTP profiles through ProfileManager behind the domain port. */
public final class FtpProfileStorePortAdapter implements FtpProfileStorePort {
    private final Context appContext;

    public FtpProfileStorePortAdapter(Context context) {
        this.appContext = context.getApplicationContext();
    }

    @Override
    public List<FtpProfile> getProfiles() {
        return new ProfileManager(appContext).getProfiles();
    }

    @Override
    public void addProfile(FtpProfile profile) {
        new ProfileManager(appContext).addProfile(profile);
    }

    @Override
    public void updateProfile(int index, FtpProfile profile) {
        new ProfileManager(appContext).updateProfile(index, profile);
    }

    @Override
    public void deleteProfile(int index) {
        new ProfileManager(appContext).deleteProfile(index);
    }
}
