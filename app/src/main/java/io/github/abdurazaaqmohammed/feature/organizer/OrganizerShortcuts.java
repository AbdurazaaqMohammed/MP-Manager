package io.github.abdurazaaqmohammed.feature.organizer;

import android.content.Context;
import android.content.Intent;

import androidx.core.content.pm.ShortcutInfoCompat;
import androidx.core.content.pm.ShortcutManagerCompat;

import io.github.abdurazaaqmohammed.MPManager.R;

import java.util.ArrayList;
import java.util.List;

/**
 * Publishes saved organizer rules as launcher dynamic shortcuts, so a long
 * press on the app icon shows the first few rules. Tapping one opens
 * {@link OrganizerActivity} with {@link OrganizerActivity#EXTRA_RULE_ID}, which
 * runs the rule's normal preview-then-confirm flow (no silent writes).
 *
 * <p>Dynamic shortcuts are a launcher courtesy: on API &lt; 25 or launchers
 * that ignore them, nothing shows — but this never throws. Uses AndroidX
 * {@link ShortcutManagerCompat}, matching BookmarkShortcuts.</p>
 */
public final class OrganizerShortcuts {
    /** Max shortcuts we publish; launchers typically surface only the first few. */
    private static final int MAX = 4;

    private OrganizerShortcuts() {}

    /** Id is stable per rule so later refreshes replace instead of duplicating. */
    static String idFor(String ruleId) {
        return "organizer_rule_" + (ruleId == null ? "none" : ruleId);
    }

    public static Intent intent(Context context, String ruleId) {
        // Launcher starts this exported trampoline; it forwards to the internal
        // (unexported) OrganizerActivity, matching ToolShortcutActivity's pattern.
        return new Intent(context, OrganizerShortcutActivity.class)
                .setAction(Intent.ACTION_VIEW)
                .putExtra(OrganizerActivity.EXTRA_RULE_ID, ruleId);
    }

    /**
     * Replace all organizer-rule shortcuts with the current rule list (up to
     * {@link #MAX}). Only removes our own ids so unrelated tool/bookmark/DNS
     * shortcuts are left untouched. Safe to call from any thread-facing code;
     * failures are swallowed because shortcuts are non-essential.
     */
    public static void refresh(Context context) {
        try {
            List<String> oldIds = new ArrayList<>();
            for (ShortcutInfoCompat s : ShortcutManagerCompat.getDynamicShortcuts(context)) {
                if (s.getId() != null && s.getId().startsWith("organizer_rule_")) {
                    oldIds.add(s.getId());
                }
            }
            if (!oldIds.isEmpty()) ShortcutManagerCompat.removeDynamicShortcuts(context, oldIds);

            List<OrganizerRule> rules = new OrganizerStore(context).load();
            if (rules == null || rules.isEmpty()) return;
            int count = Math.min(MAX, rules.size());
            List<ShortcutInfoCompat> infos = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                OrganizerRule rule = rules.get(i);
                String name = (rule.name == null || rule.name.trim().isEmpty())
                        ? OrganizerRule.actionLabel(rule.action) : rule.name;
                ShortcutInfoCompat info = new ShortcutInfoCompat.Builder(context, idFor(rule.id))
                        .setShortLabel(name)
                        .setLongLabel(name)
                        .setIcon(androidx.core.graphics.drawable.IconCompat.createWithResource(
                                context, R.drawable.baseline_sort_24))
                        .setIntent(intent(context, rule.id))
                        .build();
                infos.add(info);
            }
            if (!infos.isEmpty()) ShortcutManagerCompat.addDynamicShortcuts(context, infos);
        } catch (Throwable ignored) {
            // Shortcuts are optional; never let a launcher limitation break the app.
        }
    }
}
