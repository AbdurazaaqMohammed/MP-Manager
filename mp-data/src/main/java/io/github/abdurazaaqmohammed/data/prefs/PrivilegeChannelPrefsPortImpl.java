package io.github.abdurazaaqmohammed.data.prefs;

import android.content.Context;

import io.github.abdurazaaqmohammed.privilege.api.PrivilegeChannelPrefsPort;

/** Pure delegation adapter for the privilege channel switches. */
public final class PrivilegeChannelPrefsPortImpl implements PrivilegeChannelPrefsPort {

    private final Context context;

    public PrivilegeChannelPrefsPortImpl(Context context) {
        this.context = context;
    }

    @Override
    public boolean enabled(Context context, Channel channel) {
        return PrivilegeChannelPrefs.enabled(context, toStorageChannel(channel));
    }

    /** Maps a port channel to the storage channel; the constant names match 1:1. */
    private static PrivilegeChannelPrefs.Channel toStorageChannel(Channel channel) {
        switch (channel) {
            case ROOT:
                return PrivilegeChannelPrefs.Channel.ROOT;
            case DHIZUKU:
                return PrivilegeChannelPrefs.Channel.DHIZUKU;
            case SHIZUKU:
                return PrivilegeChannelPrefs.Channel.SHIZUKU;
            default:
                throw new IllegalArgumentException("Unknown channel: " + channel);
        }
    }
}