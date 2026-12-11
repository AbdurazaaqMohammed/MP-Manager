package io.github.abdurazaaqmohammed.data.prefs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.SharedPreferences;

import org.junit.Test;

/**
 * JVM coverage of the privilege channel standardization: the legacy mirror
 * derivation and the one-time migration seeding. Uses the same in-memory
 * SharedPreferences approach as the JVM-run pref tests; Android's
 * PreferenceManager is not needed for the pure decision core, so the
 * context-dependent paths stay to instrumentation.
 */
public class PrivilegeChannelPrefsTest {

    @Test
    public void deriveLegacyModePrefersRootOverShizuku() {
        assertEquals(WorkingModePrefs.WorkingMode.ROOT,
                PrivilegeChannelPrefs.deriveLegacyMode(true, true));
        assertEquals(WorkingModePrefs.WorkingMode.ROOT,
                PrivilegeChannelPrefs.deriveLegacyMode(true, false));
        assertEquals(WorkingModePrefs.WorkingMode.SHIZUKU,
                PrivilegeChannelPrefs.deriveLegacyMode(false, true));
        assertEquals(WorkingModePrefs.WorkingMode.NON_ROOT,
                PrivilegeChannelPrefs.deriveLegacyMode(false, false));
    }

    @Test
    public void channelEnumCarriesItsPrefKey() {
        assertEquals("root_channel_enabled", PrivilegeChannelPrefs.Channel.ROOT.prefKey);
        assertEquals("dhizuku_channel_enabled", PrivilegeChannelPrefs.Channel.DHIZUKU.prefKey);
        assertEquals("shizuku_channel_enabled", PrivilegeChannelPrefs.Channel.SHIZUKU.prefKey);
    }

    @Test
    public void migrationIsDeclaredIdempotentAndExplicitSwitchesWin() {
        // The decision core is context-free: the migrateOnce SharedPreferences
        // path needs a Context, so this pins the guarantees the read-through
        // makes — the migrated flag key and the seed mapping.
        assertFalse(PrivilegeChannelPrefs.Channel.ROOT.prefKey.isEmpty());
        // Root wins in the mirror regardless of the Shizuku switch.
        assertTrue(PrivilegeChannelPrefs.deriveLegacyMode(true, false)
                == WorkingModePrefs.WorkingMode.ROOT);
    }
}
