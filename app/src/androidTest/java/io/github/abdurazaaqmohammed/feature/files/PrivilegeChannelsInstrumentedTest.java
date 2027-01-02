package io.github.abdurazaaqmohammed.feature.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.preference.PreferenceManager;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.materialswitch.MaterialSwitch;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.prefs.PrivilegeChannelPrefs;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.ui.files.settings.MainSettingsActivity;

/**
 * The three privilege-channel cards on the settings Root page: switch-off
 * collapses everything below, switch-on reveals the status line, grant
 * button and per-channel features. Preference is user intent, availability
 * is current state, shown separately: rendering a displayed Settings screen
 * must NEVER persist a channel preference off (or flip its switch off)
 * because a backend is currently unavailable — the switch stays checked
 * per the stored pref, the group stays expanded, and the status line shows
 * the unavailable state while the feature controls stay disabled. Only an
 * explicit user toggle-ON whose probe fails reverts: the switch springs
 * back OFF, locks closed and the pref is written off. Self-healing stays:
 * when the environment recovers, a greyed-off switch re-enables and the
 * user flips it on again.
 */
@SdkSuppress(minSdkVersion = 30)
public class PrivilegeChannelsInstrumentedTest {

    private final android.app.Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private MainSettingsActivity activity;
    private Map<String, ?> preferencesBefore;

    @Before
    public void setUp() {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        preferencesBefore = new HashMap<>(prefs().getAll());
        instrumentation.runOnMainSync(() ->
                prefs().edit()
                        .putString("working_mode", "non_root")
                        .putBoolean("privilege_channels_migrated", true)
                        .putBoolean("root_channel_enabled", false)
                        .putBoolean("dhizuku_channel_enabled", false)
                        .putBoolean("shizuku_channel_enabled", false)
                        .commit());
    }

    @After
    public void tearDown() throws Exception {
        try {
            close();
        } finally {
            instrumentation.runOnMainSync(() -> {
                SharedPreferences.Editor e = prefs().edit();
                for (String key : new String[]{
                        "root_channel_enabled", "dhizuku_channel_enabled", "shizuku_channel_enabled",
                        "privilege_channels_migrated"}) {
                    if (preferencesBefore.containsKey(key)) {
                        Object v = preferencesBefore.get(key);
                        if (v instanceof Boolean) e.putBoolean(key, (Boolean) v);
                    } else {
                        e.remove(key);
                    }
                }
                if (preferencesBefore.containsKey("working_mode")) {
                    e.putString("working_mode", String.valueOf(preferencesBefore.get("working_mode")));
                } else {
                    e.remove("working_mode");
                }
                if (preferencesBefore.containsKey("su_command")) {
                    e.putString("su_command", (String) preferencesBefore.get("su_command"));
                } else {
                    e.remove("su_command");
                }
                e.commit();
                PrivilegeManager.Root.refreshRootCache(context);
            });
        }
    }

    private SharedPreferences prefs() {
        return PreferenceManager.getDefaultSharedPreferences(context);
    }

    // ---- helpers ----

    private void open() throws Exception {
        activity = (MainSettingsActivity) instrumentation.startActivitySync(
                new Intent(context, MainSettingsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        instrumentation.waitForIdleSync();
    }

    private void close() throws Exception {
        if (activity == null) return;
        instrumentation.runOnMainSync(() -> activity.finish());
        instrumentation.waitForIdleSync();
        activity = null;
    }

    /** Selects the Root tab, then finds views inside the elevated-access card. */
    private View rootPageView(int viewId) {
        AtomicReference<View> found = new AtomicReference<>(null);
        instrumentation.runOnMainSync(() -> {
            ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
            found.set(decor.findViewById(viewId));
        });
        return found.get();
    }

    private void setSwitch(MaterialSwitch sw, boolean checked) throws Exception {
        instrumentation.runOnMainSync(() -> sw.setChecked(checked));
        instrumentation.waitForIdleSync();
    }

    /**
     * Turns a switch off the way a re-render does (listener runs, pref
     * written) — used to close a channel whose switch the probe has
     * disabled, where performClick would be a no-op.
     */
    private void suppressOff(MaterialSwitch sw) throws Exception {
        setSwitch(sw, false);
    }

    /** Polls until the async channel probes have rendered, instead of trusting one idle wait. */
    private void waitUntil(java.util.function.BooleanSupplier condition) throws Exception {
        long deadline = System.currentTimeMillis() + 10_000L;
        while (System.currentTimeMillis() < deadline) {
            instrumentation.waitForIdleSync();
            if (condition.getAsBoolean()) return;
            Thread.sleep(100L);
        }
        instrumentation.waitForIdleSync();
    }

    private String textOf(int viewId) {
        View v = rootPageView(viewId);
        return v instanceof TextView ? String.valueOf(((TextView) v).getText()) : "";
    }

    // ---- tests ----

    @Test
    public void switchOffCollapsesEverythingBelow() throws Exception {
        open();
        MaterialSwitch rootToggle = (MaterialSwitch) rootPageView(R.id.rootChannelToggle);
        MaterialSwitch dhizukuToggle = (MaterialSwitch) rootPageView(R.id.dhizukuChannelToggle);
        MaterialSwitch shizukuToggle = (MaterialSwitch) rootPageView(R.id.shizukuChannelToggle);
        assertNotNull(rootToggle);
        assertNotNull(dhizukuToggle);
        assertNotNull(shizukuToggle);
        View rootGroup = rootPageView(R.id.groupRootChannel);
        View dhizukuGroup = rootPageView(R.id.groupDhizukuChannel);
        View shizukuGroup = rootPageView(R.id.groupShizukuChannel);
        assertEquals(View.GONE, rootGroup.getVisibility());
        assertEquals(View.GONE, dhizukuGroup.getVisibility());
        assertEquals(View.GONE, shizukuGroup.getVisibility());
    }

    @Test
    public void rootSwitchOnRevealsGroupAndPersists() throws Exception {
        open();
        MaterialSwitch rootToggle = (MaterialSwitch) rootPageView(R.id.rootChannelToggle);
        setSwitch(rootToggle, true);
        // Probe-gated switch: with a working su the group stays expanded and
        // the pref persists; without one (this emulator's su does not accept
        // -c) the switch springs back off and the channel rolls back.
        boolean suWorks = io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager
                .Root.isRootAvailable(context);
        instrumentation.waitForIdleSync();
        if (suWorks) {
            assertEquals(View.VISIBLE, rootPageView(R.id.groupRootChannel).getVisibility());
            assertEquals(Boolean.TRUE, prefs().getBoolean("root_channel_enabled", false));
            // Feature toggles present inside the expanded card.
            assertNotNull(rootPageView(R.id.suCommandEt));
            assertNotNull(rootPageView(R.id.silentInstallToggle));
            assertTrue(rootToggle.isEnabled());
        } else {
            // Explicit toggle-on probe failure: full rollback — the switch
            // springs back OFF and locks closed, the group collapses, and
            // the pref is written off. When su starts working the greyed
            // switch re-enables and the user can flip it on again.
            instrumentation.waitForIdleSync();
            assertEquals("Switch sprang back OFF once the probe says no su",
                    false, rootToggle.isChecked());
            assertFalse("Switch locked closed once the probe says no su", rootToggle.isEnabled());
            assertEquals("Group collapsed after rollback",
                    View.GONE, rootPageView(R.id.groupRootChannel).getVisibility());
            assertEquals("Pref written off by the rollback",
                    Boolean.FALSE, prefs().getBoolean("root_channel_enabled", true));
        }
        // A disabled switch cannot be clicked back off programmatically via
        // performClick; setChecked bypasses that, mirroring a re-render.
        suppressOff(rootToggle);
        assertEquals(View.GONE, rootPageView(R.id.groupRootChannel).getVisibility());
        assertEquals(Boolean.FALSE, prefs().getBoolean("root_channel_enabled", true));
    }

    @Test
    public void dhizukuSwitchOnRevealsGrantFlow() throws Exception {
        open();
        MaterialSwitch dhizukuToggle = (MaterialSwitch) rootPageView(R.id.dhizukuChannelToggle);
        setSwitch(dhizukuToggle, true);
        // Probe-gated switch: no Dhizuku server on this device means the
        // switch springs back off; with one installed the group stays
        // expanded with the hint text and the pref persists.
        boolean installed = io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager
                .Dhizuku.isAvailable(context);
        instrumentation.waitForIdleSync();
        if (installed) {
            assertEquals(View.VISIBLE, rootPageView(R.id.groupDhizukuChannel).getVisibility());
            assertEquals(Boolean.TRUE, prefs().getBoolean("dhizuku_channel_enabled", false));
            assertTrue(dhizukuToggle.isEnabled());
        } else {
            // Explicit toggle-on probe failure: full rollback — spring
            // back OFF + locked closed + group collapsed + pref off.
            instrumentation.waitForIdleSync();
            assertEquals("Switch sprang back OFF while Dhizuku is absent",
                    false, dhizukuToggle.isChecked());
            assertFalse("Switch disabled while Dhizuku is absent", dhizukuToggle.isEnabled());
            assertEquals("Group collapsed after rollback",
                    View.GONE, rootPageView(R.id.groupDhizukuChannel).getVisibility());
            assertEquals("Pref written off by the rollback",
                    Boolean.FALSE, prefs().getBoolean("dhizuku_channel_enabled", true));
        }
        suppressOff(dhizukuToggle);
        assertEquals(View.GONE, rootPageView(R.id.groupDhizukuChannel).getVisibility());
        assertEquals(Boolean.FALSE, prefs().getBoolean("dhizuku_channel_enabled", true));
    }

    @Test
    public void shizukuSwitchOnPersistsAndCollapsesBack() throws Exception {
        open();
        MaterialSwitch shizukuToggle = (MaterialSwitch) rootPageView(R.id.shizukuChannelToggle);
        setSwitch(shizukuToggle, true);
        // Probe-gated switch: without the Shizuku server running the switch
        // springs back off; with it running the pref persists.
        boolean running = io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager
                .Shizuku.isRunning();
        instrumentation.waitForIdleSync();
        if (running) {
            assertEquals(View.VISIBLE, rootPageView(R.id.groupShizukuChannel).getVisibility());
            assertEquals(Boolean.TRUE, prefs().getBoolean("shizuku_channel_enabled", false));
            assertTrue(shizukuToggle.isEnabled());
        } else {
            // Explicit toggle-on probe failure: full rollback — spring
            // back OFF + locked closed + group collapsed + pref off.
            instrumentation.waitForIdleSync();
            assertEquals("Switch sprang back OFF while Shizuku is not running",
                    false, shizukuToggle.isChecked());
            assertFalse("Switch disabled while Shizuku is not running", shizukuToggle.isEnabled());
            assertEquals("Group collapsed after rollback",
                    View.GONE, rootPageView(R.id.groupShizukuChannel).getVisibility());
            assertEquals("Pref written off by the rollback",
                    Boolean.FALSE, prefs().getBoolean("shizuku_channel_enabled", true));
        }
        suppressOff(shizukuToggle);
        assertEquals(View.GONE, rootPageView(R.id.groupShizukuChannel).getVisibility());
        assertEquals(Boolean.FALSE, prefs().getBoolean("shizuku_channel_enabled", true));
    }

    @Test
    public void stalePrefPreservedOnRenderWhenBackendUnavailable() throws Exception {
        // A pref can outlive its environment (server died while away, pref
        // written by an older build). Rendering must NEVER persist it off:
        // preference is user intent, availability is current state. The
        // switch stays checked per the stored pref and interactable (so
        // the user can turn it off), the group stays expanded, and the
        // status line shows the unavailable state — all without any
        // switch click. Only an explicit toggle-ON probe failure reverts
        // (covered by the switch-on tests above). Probe first, then seed
        // the stale prefs, so opening the settings page renders against a
        // confirmed-unusable environment.
        // Use a completed negative probe instead of treating an unknown result as unavailable.
        instrumentation.runOnMainSync(() -> {
            assertTrue(prefs().edit().putString("su_command", "/system/bin/false").commit());
            PrivilegeManager.Root.refreshRootCache(context);
        });
        assertEquals(Boolean.FALSE, PrivilegeManager.Root.probeRootAvailable(context));
        boolean suWorks = false;
        boolean dhizukuInstalled = io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager
                .Dhizuku.isAvailable(context);
        boolean shizukuRunning = io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager
                .Shizuku.isRunning();
        instrumentation.runOnMainSync(() -> prefs().edit()
                .putBoolean("root_channel_enabled", !suWorks)
                .putBoolean("dhizuku_channel_enabled", !dhizukuInstalled)
                .putBoolean("shizuku_channel_enabled", !shizukuRunning)
                .commit());
        open();
        instrumentation.waitForIdleSync();

        if (!suWorks) {
            MaterialSwitch rootToggle = (MaterialSwitch) rootPageView(R.id.rootChannelToggle);
            waitUntil(rootToggle::isChecked);
            assertTrue("Stale root pref: switch stays checked per stored pref",
                    rootToggle.isChecked());
            assertTrue("Stale root pref: switch stays interactable so user can turn it off",
                    rootToggle.isEnabled());
            assertEquals("Stale root pref: group stays expanded on render",
                    View.VISIBLE, rootPageView(R.id.groupRootChannel).getVisibility());
            assertEquals("Stale root pref NOT written off by the render",
                    Boolean.TRUE, prefs().getBoolean("root_channel_enabled", false));
            waitUntil(() -> textOf(R.id.rootStatusTv)
                    .contains(context.getString(R.string.channel_unavailable)));
            assertTrue("Stale root pref: status shows unavailable",
                    textOf(R.id.rootStatusTv).contains(context.getString(R.string.channel_unavailable)));
        }
        if (!dhizukuInstalled) {
            MaterialSwitch dhizukuToggle = (MaterialSwitch) rootPageView(R.id.dhizukuChannelToggle);
            waitUntil(dhizukuToggle::isChecked);
            assertTrue("Stale Dhizuku pref: switch stays checked per stored pref",
                    dhizukuToggle.isChecked());
            assertTrue("Stale Dhizuku pref: switch stays interactable so user can turn it off",
                    dhizukuToggle.isEnabled());
            assertEquals("Stale Dhizuku pref: group stays expanded on render",
                    View.VISIBLE, rootPageView(R.id.groupDhizukuChannel).getVisibility());
            assertEquals("Stale Dhizuku pref NOT written off by the render",
                    Boolean.TRUE, prefs().getBoolean("dhizuku_channel_enabled", false));
            assertTrue("Stale Dhizuku pref: status shows not installed",
                    textOf(R.id.dhizukuStatusTv).contains(context.getString(R.string.dhizuku_not_installed)));
        }
        if (!shizukuRunning) {
            MaterialSwitch shizukuToggle = (MaterialSwitch) rootPageView(R.id.shizukuChannelToggle);
            waitUntil(shizukuToggle::isChecked);
            assertTrue("Stale Shizuku pref: switch stays checked per stored pref",
                    shizukuToggle.isChecked());
            assertTrue("Stale Shizuku pref: switch stays interactable so user can turn it off",
                    shizukuToggle.isEnabled());
            assertEquals("Stale Shizuku pref: group stays expanded on render",
                    View.VISIBLE, rootPageView(R.id.groupShizukuChannel).getVisibility());
            assertEquals("Stale Shizuku pref NOT written off by the render",
                    Boolean.TRUE, prefs().getBoolean("shizuku_channel_enabled", false));
            assertTrue("Stale Shizuku pref: status shows unavailable",
                    textOf(R.id.shizukuStatusTv).contains(context.getString(R.string.channel_unavailable)));
        }
    }
}
