package io.github.abdurazaaqmohammed.feature.organizer;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/**
 * Exported launcher trampoline for organizer rule shortcuts. The launcher
 * (external process) starts this activity, which forwards to the internal,
 * unexported {@link OrganizerActivity}. Keeps the real activity private while
 * still allowing desktop shortcuts to open a specific rule.
 */
public final class OrganizerShortcutActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        String ruleId = getIntent() != null
                ? getIntent().getStringExtra(OrganizerActivity.EXTRA_RULE_ID) : null;
        Intent target = new Intent(this, OrganizerActivity.class)
                .putExtra(OrganizerActivity.EXTRA_RULE_ID, ruleId)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        try {
            startActivity(target);
        } catch (Throwable ignored) {
            // A deleted rule or removed activity must not crash the launcher.
        } finally {
            finish();
        }
    }
}
