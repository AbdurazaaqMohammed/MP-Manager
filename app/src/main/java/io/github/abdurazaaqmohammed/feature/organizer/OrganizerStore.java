package io.github.abdurazaaqmohammed.feature.organizer;

import android.content.Context;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import io.github.abdurazaaqmohammed.feature.api.FeaturePortsHolder;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Persists organizer rules to SharedPreferences as a JSON array, with first-run presets. */
public final class OrganizerStore {
    private static final String PREF = "file_organizer_rules";
    private static final String KEY_RULES = "rules_v1";
    private static final String KEY_BACKUP = "rules_v1_backup";

    private final UiStorePort.Store prefs;
    private final Gson gson = new Gson();
    private static final Type LIST_TYPE = new TypeToken<List<OrganizerRule>>() {}.getType();

    public OrganizerStore(Context context) {
        prefs = FeaturePortsHolder.get().uiStore().open(PREF);
    }

    public List<OrganizerRule> load() {
        String json = prefs.getString(KEY_RULES, null);
        if (json == null) {
            List<OrganizerRule> presets = buildPresets();
            save(presets);
            return presets;
        }
        try {
            List<OrganizerRule> list = gson.fromJson(json, LIST_TYPE);
            if (list == null) return new ArrayList<>();
            // A rule saved by an older build may point at an action that no
            // longer exists; Gson turns the unknown constant into null. Fall
            // back to MOVE so the card and the executor keep working. A null
            // element (damaged payload) is dropped: every consumer - adapter,
            // upsert, batch dialog - dereferences rules without a null check.
            List<OrganizerRule> clean = new ArrayList<>();
            for (OrganizerRule rule : list) {
                if (rule == null) continue;
                if (rule.action == null) rule.action = OrganizerRule.Action.MOVE;
                clean.add(rule);
            }
            return clean;
        } catch (Exception e) {
            // Returning an empty list alone would let the next save() overwrite
            // the readable-but-unparseable rules with nothing. Keep the raw text.
            backupUnreadable(json);
            return new ArrayList<>();
        }
    }

    /** Keeps the first unreadable payload; later reads must not clobber the only copy. */
    private void backupUnreadable(String raw) {
        if (prefs.contains(KEY_BACKUP)) return;
        prefs.edit().putString(KEY_BACKUP, raw).commit();
    }

    /** True when load() had to quarantine a payload it could not parse. */
    public boolean hasBackup() {
        return prefs.contains(KEY_BACKUP);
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
