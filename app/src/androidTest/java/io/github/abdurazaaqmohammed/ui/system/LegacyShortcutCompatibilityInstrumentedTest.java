package io.github.abdurazaaqmohammed.ui.system;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Before;
import org.junit.Test;

public class LegacyShortcutCompatibilityInstrumentedTest {
    private static final String PREFIX = "io.github.abdurazaaqmohammed.";
    private Context context;

    @Before
    public void requireIsolatedPackage() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertTrue("Use the isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
    }

    @Test
    public void legacyToolShortcutResolvesToMovedActivity() throws Exception {
        assertLegacyComponent("ToolShortcutActivity", true);
    }

    @Test
    public void legacyDnsShortcutResolvesToMovedActivity() throws Exception {
        assertLegacyComponent("WifiManagerActivity", true);
    }

    @Test
    public void legacyLogcatShortcutResolvesToMovedActivity() throws Exception {
        assertLegacyComponent("LogcatActivity", false);
    }

    private void assertLegacyComponent(String activity, boolean exported) throws Exception {
        PackageManager packages = context.getPackageManager();
        String legacyName = PREFIX + "feature.system." + activity;
        String targetName = PREFIX + "ui.system." + activity;
        ComponentName legacyComponent = new ComponentName(context.getPackageName(), legacyName);
        ActivityInfo alias = packages.getActivityInfo(legacyComponent, 0);
        assertEquals(legacyName, alias.name);
        assertEquals(targetName, alias.targetActivity);
        assertEquals(exported, alias.exported);
        assertTrue(alias.enabled);

        Intent shortcut = new Intent(Intent.ACTION_VIEW).setComponent(legacyComponent);
        ResolveInfo resolved = packages.resolveActivity(shortcut, 0);
        assertNotNull("Resolve the persisted explicit shortcut component", resolved);
        assertEquals(legacyName, resolved.activityInfo.name);
        assertEquals(targetName, resolved.activityInfo.targetActivity);
        assertEquals(exported, resolved.activityInfo.exported);

        ActivityInfo target = packages.getActivityInfo(
                new ComponentName(context.getPackageName(), targetName), 0);
        assertEquals(target.exported, alias.exported);
        assertEquals(target.flags, alias.flags);
        assertEquals(target.getThemeResource(), alias.getThemeResource());
        assertEquals(target.taskAffinity, alias.taskAffinity);
        assertEquals(target.permission, alias.permission);
    }
}
