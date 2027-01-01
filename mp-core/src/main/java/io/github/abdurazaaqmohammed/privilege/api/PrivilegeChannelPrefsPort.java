package io.github.abdurazaaqmohammed.privilege.api;

import android.content.Context;

/**
 * Domain port for the privilege channel switches.
 *
 * <p>The port hides the storage class. Callers get
 * the port from {@code ServiceLocator.privilegeChannelPrefs()}.</p>
 */
public interface PrivilegeChannelPrefsPort {

    /**
     * One privilege channel. The pref keys keep the original literal values
     * of the storage class.
     */
    enum Channel {
        ROOT("root_channel_enabled"),
        DHIZUKU("dhizuku_channel_enabled"),
        SHIZUKU("shizuku_channel_enabled");

        public final String prefKey;

        Channel(String prefKey) {
            this.prefKey = prefKey;
        }
    }

    /** True when the channel switch is on. */
    boolean enabled(Context context, Channel channel);
}