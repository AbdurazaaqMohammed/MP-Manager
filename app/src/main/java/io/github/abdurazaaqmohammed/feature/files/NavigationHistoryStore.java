package io.github.abdurazaaqmohammed.feature.files;

import android.content.Context;
import androidx.preference.PreferenceManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Persists dual-pane navigation & opened-file history across app restarts.
 */
public final class NavigationHistoryStore {

    static final String PREF_KEY = "pane_navigation_history_v1";
    static final int MAX_ENTRIES_PER_PANE = 100;

    private NavigationHistoryStore() {}

    public static final class Snapshot {
        public final List<NavigationHistoryEntry> pane1;
        public final int pane1Index;
        public final List<NavigationHistoryEntry> pane2;
        public final int pane2Index;

        public Snapshot(List<NavigationHistoryEntry> pane1, int pane1Index,
                        List<NavigationHistoryEntry> pane2, int pane2Index) {
            this.pane1 = pane1;
            this.pane1Index = pane1Index;
            this.pane2 = pane2;
            this.pane2Index = pane2Index;
        }
    }

    public static void save(Context context,
                            List<NavigationHistoryEntry> pane1, int pane1Index,
                            List<NavigationHistoryEntry> pane2, int pane2Index) {
        if (context == null) return;
        try {
            String json = toJson(pane1, pane1Index, pane2, pane2Index);
            PreferenceManager.getDefaultSharedPreferences(context)
                    .edit()
                    .putString(PREF_KEY, json)
                    .apply();
        } catch (Exception ignored) {
        }
    }

    public static Snapshot load(Context context) {
        if (context == null) return null;
        try {
            String raw = PreferenceManager.getDefaultSharedPreferences(context)
                    .getString(PREF_KEY, null);
            if (raw == null || raw.isEmpty()) return null;
            return fromJson(raw);
        } catch (Exception ignored) {
            return null;
        }
    }

    static String toJson(List<NavigationHistoryEntry> pane1, int pane1Index,
                         List<NavigationHistoryEntry> pane2, int pane2Index) {
        JSONObject root = new JSONObject();
        try {
            int[] idx1 = {pane1Index};
            JSONArray a1 = encodeList(pane1, idx1);
            int[] idx2 = {pane2Index};
            JSONArray a2 = encodeList(pane2, idx2);
            root.put("p1", a1);
            root.put("i1", idx1[0]);
            root.put("p2", a2);
            root.put("i2", idx2[0]);
        } catch (Exception ignored) {
        }
        return root.toString();
    }

    static Snapshot fromJson(String raw) {
        if (raw == null || raw.isEmpty()) return null;
        try {
            JSONObject root = new JSONObject(raw);
            List<NavigationHistoryEntry> p1 = decodeList(root.optJSONArray("p1"));
            List<NavigationHistoryEntry> p2 = decodeList(root.optJSONArray("p2"));
            int i1 = clampIndex(root.optInt("i1", p1.size() - 1), p1.size());
            int i2 = clampIndex(root.optInt("i2", p2.size() - 1), p2.size());
            return new Snapshot(p1, i1, p2, i2);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static JSONArray encodeList(List<NavigationHistoryEntry> list, int[] indexHolder) {
        JSONArray arr = new JSONArray();
        if (list == null || list.isEmpty()) {
            indexHolder[0] = -1;
            return arr;
        }
        int start = Math.max(0, list.size() - MAX_ENTRIES_PER_PANE);
        int origIdx = indexHolder[0];
        int mappedIdx = origIdx < start ? (list.isEmpty() ? -1 : 0) : (origIdx - start);
        for (int i = start; i < list.size(); i++) {
            NavigationHistoryEntry e = list.get(i);
            if (e == null || e.file() == null) continue;
            String path = e.file().getAbsolutePath();
            if (path.isEmpty()) continue;
            try {
                JSONObject o = new JSONObject();
                o.put("path", path);
                if (e.isZip()) o.put("zip", true);
                if (e.zipPath() != null && !e.zipPath().isEmpty()) o.put("zp", e.zipPath());
                if (e.isOpenedFile()) o.put("file", true);
                arr.put(o);
            } catch (Exception ignored) {
            }
        }
        indexHolder[0] = clampIndex(mappedIdx, arr.length());
        return arr;
    }

    private static List<NavigationHistoryEntry> decodeList(JSONArray arr) {
        List<NavigationHistoryEntry> out = new ArrayList<>();
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            String path = o.optString("path", "");
            if (path.isEmpty()) continue;
            boolean isZip = o.optBoolean("zip", false);
            String zp = o.has("zp") ? o.optString("zp", null) : null;
            boolean isFile = o.optBoolean("file", false);
            out.add(new NavigationHistoryEntry(new File(path), isZip, zp, isFile));
        }
        return out;
    }

    private static int clampIndex(int idx, int size) {
        if (size <= 0) return -1;
        if (idx < 0) return -1;
        return Math.min(idx, size - 1);
    }
}
