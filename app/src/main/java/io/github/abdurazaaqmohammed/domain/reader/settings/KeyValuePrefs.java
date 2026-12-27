package io.github.abdurazaaqmohammed.domain.reader.settings;

/** Domain key-value preference port keeping exact string/boolean/int values and apply semantics. */
public interface KeyValuePrefs {
    int getInt(String key, int defValue);

    boolean getBoolean(String key, boolean defValue);

    String getString(String key, String defValue);

    void putInt(String key, int value);

    void putBoolean(String key, boolean value);

    void putString(String key, String value);

    void remove(String key);
}
