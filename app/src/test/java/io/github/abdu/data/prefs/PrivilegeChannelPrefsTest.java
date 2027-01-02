package io.github.abdu.data.prefs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.SharedPreferences;

import org.junit.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import io.github.abdu.data.prefs.PrivilegeChannelPrefs;
import io.github.abdu.data.prefs.WorkingModePrefs;

/**
 * JVM coverage of the privilege channel standardization: the legacy mirror
 * derivation and the one-time migration seeding. Migration runs against a
 * minimal in-memory {@link SharedPreferences} fake below, so the real
 * {@code migrateOnce} path (seed ordering, idempotency, explicit keys win)
 * is exercised without a Context.
 */
public class PrivilegeChannelPrefsTest {

    private static final String KEY_ROOT = "root_channel_enabled";
    private static final String KEY_DHIZUKU = "dhizuku_channel_enabled";
    private static final String KEY_SHIZUKU = "shizuku_channel_enabled";
    private static final String KEY_MIGRATED = "privilege_channels_migrated";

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
    public void migrationSeedsRootFromLegacyRootMode() {
        FakeSharedPreferences prefs = new FakeSharedPreferences();
        prefs.edit().putString("working_mode", "root").apply();

        PrivilegeChannelPrefs.migrateOnce(prefs);

        assertTrue(prefs.getBoolean(KEY_ROOT, false));
        assertFalse(prefs.getBoolean(KEY_SHIZUKU, false));
        assertFalse(prefs.getBoolean(KEY_DHIZUKU, false));
        assertTrue("migrated flag set together with the seeds",
                prefs.getBoolean(KEY_MIGRATED, false));
    }

    @Test
    public void migrationSeedsShizukuFromLegacyShizukuMode() {
        FakeSharedPreferences prefs = new FakeSharedPreferences();
        prefs.edit().putString("working_mode", "shizuku").apply();

        PrivilegeChannelPrefs.migrateOnce(prefs);

        assertTrue(prefs.getBoolean(KEY_SHIZUKU, false));
        assertFalse(prefs.getBoolean(KEY_ROOT, false));
        assertFalse(prefs.getBoolean(KEY_DHIZUKU, false));
        assertTrue(prefs.getBoolean(KEY_MIGRATED, false));
    }

    @Test
    public void migrationSeedsNothingForLegacyNonRootMode() {
        FakeSharedPreferences prefs = new FakeSharedPreferences();
        prefs.edit().putString("working_mode", "non_root").apply();

        PrivilegeChannelPrefs.migrateOnce(prefs);

        assertFalse(prefs.contains(KEY_ROOT));
        assertFalse(prefs.contains(KEY_SHIZUKU));
        assertFalse(prefs.contains(KEY_DHIZUKU));
        assertTrue(prefs.getBoolean(KEY_MIGRATED, false));
    }

    @Test
    public void migrationSeedsNothingWhenLegacyModeAbsent() {
        FakeSharedPreferences prefs = new FakeSharedPreferences();

        PrivilegeChannelPrefs.migrateOnce(prefs);

        assertFalse(prefs.contains(KEY_ROOT));
        assertFalse(prefs.contains(KEY_SHIZUKU));
        assertFalse(prefs.contains(KEY_DHIZUKU));
        assertTrue(prefs.getBoolean(KEY_MIGRATED, false));
    }

    @Test
    public void migrationIsIdempotentAndNeverOverwritesAfterFirstRun() {
        FakeSharedPreferences prefs = new FakeSharedPreferences();
        prefs.edit().putString("working_mode", "root").apply();
        PrivilegeChannelPrefs.migrateOnce(prefs);
        assertTrue(prefs.getBoolean(KEY_ROOT, false));

        // User turns root off and the legacy string changes afterwards;
        // a second run must not resurrect the seeded value.
        prefs.edit()
                .putBoolean(KEY_ROOT, false)
                .putString("working_mode", "shizuku")
                .apply();
        PrivilegeChannelPrefs.migrateOnce(prefs);

        assertFalse("second migration must not overwrite the user's choice",
                prefs.getBoolean(KEY_ROOT, true));
        assertFalse(prefs.contains(KEY_SHIZUKU));
        assertTrue(prefs.getBoolean(KEY_MIGRATED, false));
    }

    @Test
    public void explicitChannelKeysWinOverMigration() {
        // Explicit root=false beats a legacy root mode that would seed true.
        FakeSharedPreferences rootOff = new FakeSharedPreferences();
        rootOff.edit()
                .putString("working_mode", "root")
                .putBoolean(KEY_ROOT, false)
                .apply();
        PrivilegeChannelPrefs.migrateOnce(rootOff);
        assertFalse(rootOff.getBoolean(KEY_ROOT, true));
        assertTrue(rootOff.getBoolean(KEY_MIGRATED, false));

        // Any one explicit channel key blocks seeding of the others.
        FakeSharedPreferences shizukuOn = new FakeSharedPreferences();
        shizukuOn.edit()
                .putString("working_mode", "root")
                .putBoolean(KEY_SHIZUKU, true)
                .apply();
        PrivilegeChannelPrefs.migrateOnce(shizukuOn);
        assertTrue(shizukuOn.getBoolean(KEY_SHIZUKU, false));
        assertFalse(shizukuOn.contains(KEY_ROOT));
        assertTrue(shizukuOn.getBoolean(KEY_MIGRATED, false));
    }

    /** Minimal in-memory {@link SharedPreferences} for the migration path. */
    static final class FakeSharedPreferences implements SharedPreferences {
        private final Map<String, Object> values = new HashMap<>();

        @Override public Map<String, ?> getAll() {
            return new HashMap<>(values);
        }

        @Override public String getString(String key, String defValue) {
            Object v = values.get(key);
            return v instanceof String ? (String) v : defValue;
        }

        @Override public Set<String> getStringSet(String key, Set<String> defValues) {
            Object v = values.get(key);
            return v instanceof Set ? new HashSet<>((Set<String>) v) : defValues;
        }

        @Override public int getInt(String key, int defValue) {
            Object v = values.get(key);
            return v instanceof Integer ? (Integer) v : defValue;
        }

        @Override public long getLong(String key, long defValue) {
            Object v = values.get(key);
            return v instanceof Long ? (Long) v : defValue;
        }

        @Override public float getFloat(String key, float defValue) {
            Object v = values.get(key);
            return v instanceof Float ? (Float) v : defValue;
        }

        @Override public boolean getBoolean(String key, boolean defValue) {
            Object v = values.get(key);
            return v instanceof Boolean ? (Boolean) v : defValue;
        }

        @Override public boolean contains(String key) {
            return values.containsKey(key);
        }

        @Override public Editor edit() {
            return new FakeEditor();
        }

        @Override public void registerOnSharedPreferenceChangeListener(
                OnSharedPreferenceChangeListener listener) {
        }

        @Override public void unregisterOnSharedPreferenceChangeListener(
                OnSharedPreferenceChangeListener listener) {
        }

        private final class FakeEditor implements Editor {
            private final Map<String, Object> puts = new HashMap<>();
            private final Set<String> removals = new HashSet<>();
            private boolean clear;

            @Override public Editor putString(String key, String value) {
                puts.put(key, value);
                removals.remove(key);
                return this;
            }

            @Override public Editor putStringSet(String key, Set<String> value) {
                puts.put(key, value == null ? null : new HashSet<>(value));
                removals.remove(key);
                return this;
            }

            @Override public Editor putInt(String key, int value) {
                puts.put(key, value);
                removals.remove(key);
                return this;
            }

            @Override public Editor putLong(String key, long value) {
                puts.put(key, value);
                removals.remove(key);
                return this;
            }

            @Override public Editor putFloat(String key, float value) {
                puts.put(key, value);
                removals.remove(key);
                return this;
            }

            @Override public Editor putBoolean(String key, boolean value) {
                puts.put(key, value);
                removals.remove(key);
                return this;
            }

            @Override public Editor remove(String key) {
                puts.remove(key);
                removals.add(key);
                return this;
            }

            @Override public Editor clear() {
                clear = true;
                return this;
            }

            @Override public boolean commit() {
                apply();
                return true;
            }

            @Override public void apply() {
                if (clear) values.clear();
                for (String key : removals) values.remove(key);
                values.putAll(puts);
            }
        }
    }
}
