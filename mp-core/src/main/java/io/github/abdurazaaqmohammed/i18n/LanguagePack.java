package io.github.abdurazaaqmohammed.i18n;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Immutable parsed language pack. Packs are data only: string, plural and
 * string-array translations keyed by Android resource entry name.
 */
public final class LanguagePack {

    public static final int FORMAT = 1;
    private static final int MAX_ENTRIES = 20000;
    private static final int MAX_TEXT_LENGTH = 40000;

    private final String locale;
    private final int version;
    private final int appVersionCode;
    private final Map<String, String> strings;
    private final Map<String, Map<String, String>> plurals;
    private final Map<String, List<String>> arrays;

    private LanguagePack(String locale, int version, int appVersionCode,
                         Map<String, String> strings,
                         Map<String, Map<String, String>> plurals,
                         Map<String, List<String>> arrays) {
        this.locale = locale;
        this.version = version;
        this.appVersionCode = appVersionCode;
        this.strings = Collections.unmodifiableMap(strings);
        this.plurals = Collections.unmodifiableMap(plurals);
        this.arrays = Collections.unmodifiableMap(arrays);
    }

    public static LanguagePack parse(String json) {
        JsonElement rootElement = JsonParser.parseString(json);
        if (rootElement == null || !rootElement.isJsonObject()) {
            throw new IllegalArgumentException("Pack root is not an object");
        }
        JsonObject root = rootElement.getAsJsonObject();
        int format = intValue(root, "format", 0);
        if (format != FORMAT) {
            throw new IllegalArgumentException("Unsupported pack format " + format);
        }
        String locale = stringValue(root, "locale", "");
        if (locale.isEmpty() || locale.length() > 32) {
            throw new IllegalArgumentException("Pack locale is missing");
        }
        int version = intValue(root, "version", 0);
        int appVersionCode = intValue(root, "appVersionCode", 0);

        Map<String, String> strings = new LinkedHashMap<>();
        JsonObject stringsObj = objectValue(root, "strings");
        if (stringsObj != null) {
            for (Map.Entry<String, JsonElement> e : stringsObj.entrySet()) {
                if (strings.size() >= MAX_ENTRIES) break;
                String value = asString(e.getValue());
                if (value != null) strings.put(e.getKey(), value);
            }
        }

        Map<String, Map<String, String>> plurals = new LinkedHashMap<>();
        JsonObject pluralsObj = objectValue(root, "plurals");
        if (pluralsObj != null) {
            for (Map.Entry<String, JsonElement> e : pluralsObj.entrySet()) {
                if (!e.getValue().isJsonObject()) continue;
                Map<String, String> forms = new LinkedHashMap<>();
                for (Map.Entry<String, JsonElement> form : e.getValue().getAsJsonObject().entrySet()) {
                    String value = asString(form.getValue());
                    if (value != null) forms.put(form.getKey(), value);
                }
                if (!forms.isEmpty()) plurals.put(e.getKey(), Collections.unmodifiableMap(forms));
            }
        }

        Map<String, List<String>> arrays = new LinkedHashMap<>();
        JsonObject arraysObj = objectValue(root, "arrays");
        if (arraysObj != null) {
            for (Map.Entry<String, JsonElement> e : arraysObj.entrySet()) {
                if (!e.getValue().isJsonArray()) continue;
                JsonArray array = e.getValue().getAsJsonArray();
                if (array.size() > 1000) continue;
                List<String> items = new ArrayList<>(array.size());
                boolean valid = true;
                for (JsonElement item : array) {
                    String value = asString(item);
                    if (value == null) {
                        valid = false;
                        break;
                    }
                    items.add(value);
                }
                if (valid) arrays.put(e.getKey(), Collections.unmodifiableList(items));
            }
        }

        return new LanguagePack(locale, version, appVersionCode,
                strings, plurals, arrays);
    }

    private static JsonObject objectValue(JsonObject root, String key) {
        JsonElement el = root.get(key);
        return el != null && el.isJsonObject() ? el.getAsJsonObject() : null;
    }

    private static int intValue(JsonObject root, String key, int fallback) {
        try {
            JsonElement el = root.get(key);
            return el != null && el.isJsonPrimitive() ? el.getAsInt() : fallback;
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    private static String stringValue(JsonObject root, String key, String fallback) {
        try {
            JsonElement el = root.get(key);
            return el != null && el.isJsonPrimitive() ? el.getAsString() : fallback;
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    private static String asString(JsonElement el) {
        if (el == null || !el.isJsonPrimitive() || !el.getAsJsonPrimitive().isString()) return null;
        String value = el.getAsString();
        return value.length() > MAX_TEXT_LENGTH ? value.substring(0, MAX_TEXT_LENGTH) : value;
    }

    public String locale() {
        return locale;
    }

    public int version() {
        return version;
    }

    public int appVersionCode() {
        return appVersionCode;
    }

    public Map<String, String> strings() {
        return strings;
    }

    public String string(String key) {
        return strings.get(key);
    }

    public Map<String, String> pluralForms(String key) {
        return plurals.get(key);
    }

    public List<String> array(String key) {
        return arrays.get(key);
    }

    public int entryCount() {
        return strings.size() + plurals.size() + arrays.size();
    }
}
