package io.github.abdurazaaqmohammed.feature.organizer;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Persists organizer rules to SharedPreferences as a JSON array, with first-run presets. */
public final class OrganizerStore {
    private static final String PREF = "file_organizer_rules";
    private static final String KEY_RULES = "rules_v1";
    private static final String KEY_SEEDED = "seeded_v1";

    private final SharedPreferences prefs;
    private final Gson gson = new Gson();
    private static final Type LIST_TYPE = new TypeToken<List<OrganizerRule>>() {}.getType();

    public OrganizerStore(Context context) {
        prefs = context.getApplicationContext()
                .getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public List<OrganizerRule> load() {
        String json = prefs.getString(KEY_RULES, null);
        if (json == null) {
            List<OrganizerRule> presets = buildPresets();
            save(presets);
            prefs.edit().putBoolean(KEY_SEEDED, true).apply();
            return presets;
        }
        try {
            List<OrganizerRule> list = gson.fromJson(json, LIST_TYPE);
            return list == null ? new ArrayList<>() : list;
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    public void save(List<OrganizerRule> rules) {
        prefs.edit().putString(KEY_RULES, gson.toJson(rules)).apply();
    }

    public void upsert(OrganizerRule rule) {
        List<OrganizerRule> rules = load();
        boolean found = false;
        for (int i = 0; i < rules.size(); i++) {
            if (rule.id != null && rule.id.equals(rules.get(i).id)) {
                rules.set(i, rule);
                found = true;
                break;
            }
        }
        if (!found) rules.add(rule);
        save(rules);
    }

    public void delete(String id) {
        List<OrganizerRule> rules = load();
        rules.removeIf(r -> id != null && id.equals(r.id));
        save(rules);
    }

    /** Serialize all rules to a portable JSON string (for export/share). */
    public String exportJson() {
        return gson.toJson(load());
    }

    /**
     * Import rules from JSON. Rules whose id already exists are replaced;
     * new ids are appended. Malformed/incomplete entries are skipped.
     *
     * @return number of rules imported (added + updated).
     */
    public int importJson(String json, boolean replaceAll) {
        if (json == null || json.trim().isEmpty()) return 0;
        List<OrganizerRule> incoming;
        try {
            incoming = gson.fromJson(json, LIST_TYPE);
        } catch (Exception e) {
            return 0;
        }
        if (incoming == null || incoming.isEmpty()) return 0;
        List<OrganizerRule> current = replaceAll ? new ArrayList<>() : load();
        int changed = 0;
        for (OrganizerRule r : incoming) {
            if (r == null || r.name == null || r.name.trim().isEmpty()
                    || r.sourceDir == null || r.sourceDir.trim().isEmpty()) continue;
            if (r.id == null || r.id.trim().isEmpty()) r.id = newId();
            if (r.action == null) r.action = OrganizerRule.Action.MOVE;
            if (r.conflict == null) r.conflict = OrganizerRule.Conflict.SKIP;
            if (r.category == null) r.category = OrganizerRule.Category.ALL;
            boolean found = false;
            for (int i = 0; i < current.size(); i++) {
                if (r.id.equals(current.get(i).id)) {
                    current.set(i, r);
                    found = true;
                    changed++;
                    break;
                }
            }
            if (!found) {
                current.add(r);
                changed++;
            }
        }
        save(current);
        return changed;
    }

    public static String newId() {
        return UUID.randomUUID().toString();
    }

    /** Three safe, obvious presets so the feature is useful the moment it opens. */
    private static List<OrganizerRule> buildPresets() {
        List<OrganizerRule> list = new ArrayList<>();

        OrganizerRule apks = new OrganizerRule(newId(), "Archive APKs", "/sdcard/Download");
        apks.pattern = "*.apk";
        apks.action = OrganizerRule.Action.MOVE;
        apks.targetDir = "/sdcard/Download/APK";
        apks.conflict = OrganizerRule.Conflict.AUTO_RENAME;
        list.add(apks);

        OrganizerRule images = new OrganizerRule(newId(), "Collect Screenshots", "/sdcard/DCIM");
        images.pattern = "*.png,*.jpg,*.jpeg";
        images.recursive = true;
        images.action = OrganizerRule.Action.COPY;
        images.targetDir = "/sdcard/Pictures/Screenshots_Collected";
        images.conflict = OrganizerRule.Conflict.SKIP;
        list.add(images);

        OrganizerRule docs = new OrganizerRule(newId(), "Collect Documents", "/sdcard/Download");
        docs.pattern = "*.pdf,*.doc,*.docx,*.txt,*.xls,*.xlsx,*.ppt,*.pptx";
        docs.action = OrganizerRule.Action.COPY;
        docs.targetDir = "/sdcard/Documents/Collected";
        docs.conflict = OrganizerRule.Conflict.SKIP;
        list.add(docs);

        return list;
    }
}
