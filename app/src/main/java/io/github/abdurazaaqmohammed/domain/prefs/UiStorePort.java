package io.github.abdurazaaqmohammed.domain.prefs;

import java.util.Map;
import java.util.Set;

/**
 * Typed access to a named private preferences store. Implementations live in
 * data. UI code must not resolve stores by context; call this port instead.
 */
public interface UiStorePort {

    /** Open the named store. The name maps to one SharedPreferences file. */
    Store open(String name);

    /** Typed reader and writer for one store. */
    interface Store {

        String getString(String key, String defValue);

        boolean getBoolean(String key, boolean defValue);

        int getInt(String key, int defValue);

        long getLong(String key, long defValue);

        float getFloat(String key, float defValue);

        Set<String> getStringSet(String key, Set<String> defValue);

        boolean contains(String key);

        /** Reads every key-value pair of the store. The map is a snapshot. */
        Map<String, ?> getAll();

        Editor edit();

        /** Writer with the SharedPreferences editor semantics. */
        interface Editor {

            Editor putString(String key, String value);

            Editor putBoolean(String key, boolean value);

            Editor putInt(String key, int value);

            Editor putLong(String key, long value);

            Editor putFloat(String key, float value);

            Editor putStringSet(String key, Set<String> value);

            Editor remove(String key);

            Editor clear();

            void apply();

            boolean commit();
        }
    }
}
