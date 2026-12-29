package io.github.abdurazaaqmohammed.data.prefs;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Set;

import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;

/** Default SharedPreferences-backed store port. Keys and files are unchanged. */
public final class UiStorePortImpl implements UiStorePort {

    private final Context context;

    public UiStorePortImpl(Context context) {
        this.context = context.getApplicationContext();
    }

    @Override
    public Store open(String name) {
        return new StoreImpl(context.getSharedPreferences(name, Context.MODE_PRIVATE));
    }

    static final class StoreImpl implements Store {

        private final SharedPreferences prefs;

        StoreImpl(SharedPreferences prefs) {
            this.prefs = prefs;
        }

        @Override
        public String getString(String key, String defValue) {
            return prefs.getString(key, defValue);
        }

        @Override
        public boolean getBoolean(String key, boolean defValue) {
            return prefs.getBoolean(key, defValue);
        }

        @Override
        public int getInt(String key, int defValue) {
            return prefs.getInt(key, defValue);
        }

        @Override
        public long getLong(String key, long defValue) {
            return prefs.getLong(key, defValue);
        }

        @Override
        public float getFloat(String key, float defValue) {
            return prefs.getFloat(key, defValue);
        }

        @Override
        public Set<String> getStringSet(String key, Set<String> defValue) {
            return prefs.getStringSet(key, defValue);
        }

        @Override
        public boolean contains(String key) {
            return prefs.contains(key);
        }

        @Override
        public java.util.Map<String, ?> getAll() {
            return prefs.getAll();
        }

        @Override
        public Editor edit() {
            return new EditorImpl(prefs.edit());
        }
    }

    static final class EditorImpl implements UiStorePort.Store.Editor {

        private final SharedPreferences.Editor editor;

        EditorImpl(SharedPreferences.Editor editor) {
            this.editor = editor;
        }

        @Override
        public UiStorePort.Store.Editor putString(String key, String value) {
            editor.putString(key, value);
            return this;
        }

        @Override
        public UiStorePort.Store.Editor putBoolean(String key, boolean value) {
            editor.putBoolean(key, value);
            return this;
        }

        @Override
        public UiStorePort.Store.Editor putInt(String key, int value) {
            editor.putInt(key, value);
            return this;
        }

        @Override
        public UiStorePort.Store.Editor putLong(String key, long value) {
            editor.putLong(key, value);
            return this;
        }

        @Override
        public UiStorePort.Store.Editor putFloat(String key, float value) {
            editor.putFloat(key, value);
            return this;
        }

        @Override
        public UiStorePort.Store.Editor putStringSet(String key, Set<String> value) {
            editor.putStringSet(key, value);
            return this;
        }

        @Override
        public UiStorePort.Store.Editor remove(String key) {
            editor.remove(key);
            return this;
        }

        @Override
        public UiStorePort.Store.Editor clear() {
            editor.clear();
            return this;
        }

        @Override
        public void apply() {
            editor.apply();
        }

        @Override
        public boolean commit() {
            return editor.commit();
        }
    }
}
