package io.github.abdurazaaqmohammed.data.prefs;

import android.content.Context;

import androidx.preference.PreferenceManager;

/**
 * The user's working mode — now a <b>derived mirror</b> of the privilege
 * channel switches ({@link PrivilegeChannelPrefs}), kept so the many
 * pre-existing readers keep working unchanged. The authoritative state is
 * the channel switches; {@code set()} turns only its own channel on (or
 * both root/Shizuku off for NON_ROOT) — channels coexist and a legacy-mode
 * write never flips a sibling channel the user enabled separately. Dhizuku's
 * switch is untouched here (no legacy slot).
 */
public final class WorkingModePrefs {

    private static final String PREF_KEY = "working_mode";

    public enum WorkingMode {
        NON_ROOT("non_root", "Non-root"),
        ROOT("root", "Root"),
        SHIZUKU("shizuku", "Shizuku");

        public final String key;
        public final String label;

        WorkingMode(String key, String label) {
            this.key = key;
            this.label = label;
        }
    }

    private WorkingModePrefs() {
    }

    public static WorkingMode get(Context context) {
        return PrivilegeChannelPrefs.deriveLegacyMode(context);
    }

    public static void set(Context context, WorkingMode mode) {
        Context app = context.getApplicationContext();
        // Channels coexist; a legacy-mode write only ever turns its own
        // channel on (or both off for NON_ROOT). It must never flip a
        // sibling channel the user enabled separately.
        switch (mode) {
            case ROOT:
                PrivilegeChannelPrefs.setEnabled(app, PrivilegeChannelPrefs.Channel.ROOT, true);
                break;
            case SHIZUKU:
                PrivilegeChannelPrefs.setEnabled(app, PrivilegeChannelPrefs.Channel.SHIZUKU, true);
                break;
            case NON_ROOT:
                PrivilegeChannelPrefs.setEnabled(app, PrivilegeChannelPrefs.Channel.ROOT, false);
                PrivilegeChannelPrefs.setEnabled(app, PrivilegeChannelPrefs.Channel.SHIZUKU, false);
                break;
        }
        PreferenceManager.getDefaultSharedPreferences(app)
                .edit()
                .putString(PREF_KEY, mode.key)
                .apply();
    }

    /**
     * Writes the legacy string mirror only — no channel-switch side effects.
     * Used after a channel revert, where the switches are already correct
     * and only the raw "working_mode" string needs to re-derive so legacy
     * string readers never see a stale mode.
     */
    public static void refreshMirror(Context context) {
        PreferenceManager.getDefaultSharedPreferences(context.getApplicationContext())
                .edit()
                .putString(PREF_KEY, get(context).key)
                .apply();
    }
}
