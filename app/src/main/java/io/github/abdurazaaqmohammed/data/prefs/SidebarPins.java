package io.github.abdurazaaqmohammed.data.prefs;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Sidebar pins: provider locations and saved network profiles shown among the
 * storage volumes in the main left drawer.
 *
 * <p>Each pin is one encoded string, the shape the rest of the sidebar uses
 * for its own ids ("bookmark\u0001…", "packtool:…"):</p>
 * <ul>
 *   <li>{@code saf:<treeUri>} — a granted DocumentsProvider tree;</li>
 *   <li>{@code ftp:<profileName>} — an FTP client profile by name.</li>
 *   <li>{@code sftp:<profileName>} / {@code webdav:<profileName>} / {@code smb:<profileName>} — encrypted network profiles.</li>
 * </ul>
 *
 * <p>A JSON string list (not a StringSet) keeps the pin order stable.</p>
 */
public final class SidebarPins {

    public static final String SAF_PREFIX = "saf:";
    public static final String FTP_PREFIX = "ftp:";
    public static final String SFTP_PREFIX = "sftp:";
    public static final String WEBDAV_PREFIX = "webdav:";
    public static final String SMB_PREFIX = "smb:";
    private static final String KEY = "sidebar_pinned";
    private static final String KEY_LABELS = "sidebar_pin_labels";

    private SidebarPins() {
    }

    private static SharedPreferences prefs(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context);
    }

    /** Pins in saved order; safe on any thread. */
    public static List<String> get(Context context) {
        List<String> out = new ArrayList<>();
        try {
            String raw = prefs(context).getString(KEY, "[]");
            JSONArray array = new JSONArray(raw == null ? "[]" : raw);
            for (int i = 0; i < array.length(); i++) {
                String pin = array.optString(i, null);
                if (pin != null && !pin.isEmpty() && !out.contains(pin)) out.add(pin);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public static synchronized void add(Context context, String pin) {
        if (pin == null || pin.isEmpty() || isPinned(context, pin)) return;
        List<String> pins = get(context);
        pins.add(pin);
        save(context, pins);
    }

    public static synchronized void remove(Context context, String pin) {
        List<String> pins = get(context);
        if (pins.remove(pin)) save(context, pins);
    }

    public static boolean isPinned(Context context, String pin) {
        return get(context).contains(pin);
    }

    /** Moves {@code pin} to the front of the pinned list. */
    public static synchronized boolean moveToTop(Context context, String pin) {
        if (pin == null || pin.isEmpty()) return false;
        List<String> pins = get(context);
        int idx = pins.indexOf(pin);
        if (idx <= 0) return false;
        pins.remove(idx);
        pins.add(0, pin);
        save(context, pins);
        return true;
    }

    /** Replaces the pin order using {@code orderedPins}, preserving any omitted existing pins. */
    public static synchronized void saveOrder(Context context, List<String> orderedPins) {
        List<String> out = new ArrayList<>();
        if (orderedPins != null) {
            for (String pin : orderedPins) {
                if (pin != null && !pin.isEmpty() && !out.contains(pin)) out.add(pin);
            }
        }
        for (String existing : get(context)) {
            if (!out.contains(existing)) out.add(existing);
        }
        save(context, out);
    }

    /** Preserve the pin's position and custom label when a saved configuration is renamed. */
    public static synchronized void replace(Context context, String oldPin, String newPin) {
        List<String> pins = get(context);
        int index = pins.indexOf(oldPin);
        if (index < 0 || oldPin.equals(newPin)) return;
        pins.set(index, newPin);
        List<String> unique = new ArrayList<>();
        for (String pin : pins) if (!unique.contains(pin)) unique.add(pin);
        save(context, unique);
        Map<String, String> labels = getLabels(context);
        String oldLabel = labels.remove(oldPin);
        if (oldLabel != null && !oldLabel.isEmpty()) {
            labels.put(newPin, oldLabel);
            saveLabels(context, labels);
        }
    }

    /** Returns custom display labels keyed by encoded pin id. */
    public static Map<String, String> getLabels(Context context) {
        Map<String, String> out = new LinkedHashMap<>();
        try {
            String raw = prefs(context).getString(KEY_LABELS, "{}");
            JSONObject obj = new JSONObject(raw == null ? "{}" : raw);
            Iterator<String> keys = obj.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                String v = obj.optString(k, "");
                if (!k.isEmpty() && !v.isEmpty()) out.put(k, v);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public static String getCustomLabel(Context context, String pin) {
        if (pin == null || pin.isEmpty()) return null;
        return getLabels(context).get(pin);
    }

    /** Sets or clears (when null/blank) a custom display label for a pinned entry. */
    public static synchronized void setCustomLabel(Context context, String pin, String label) {
        if (pin == null || pin.isEmpty()) return;
        Map<String, String> labels = getLabels(context);
        String trimmed = label == null ? "" : label.trim();
        if (trimmed.isEmpty()) labels.remove(pin);
        else labels.put(pin, trimmed);
        saveLabels(context, labels);
    }

    private static void saveLabels(Context context, Map<String, String> labels) {
        JSONObject obj = new JSONObject();
        try {
            for (Map.Entry<String, String> entry : labels.entrySet()) {
                obj.put(entry.getKey(), entry.getValue());
            }
        } catch (Exception ignored) {
        }
        prefs(context).edit().putString(KEY_LABELS, obj.toString()).apply();
    }

    private static void save(Context context, List<String> pins) {
        JSONArray array = new JSONArray();
        for (String pin : pins) array.put(pin);
        prefs(context).edit().putString(KEY, array.toString()).apply();
    }
}
