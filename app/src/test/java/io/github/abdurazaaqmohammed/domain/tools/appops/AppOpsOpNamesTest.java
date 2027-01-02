package io.github.abdurazaaqmohammed.domain.tools.appops;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import io.github.abdu.domain.tools.appops.AppOpsOpNames;

/**
 * JVM coverage of the op-name helpers moved from
 * {@code feature/system/appops/AppOpsEngine.java:844-862} (bake rows 48-49;
 * test cases 29-30).
 */
public class AppOpsOpNamesTest {

    @Test
    public void humanizeOpKeySplitsUnderscoreIdentifier() {
        // Bake case 29: unknown-op inputs from addGranularAppOps.
        assertEquals("Run any in background", AppOpsOpNames.humanizeOpKey("RUN_ANY_IN_BACKGROUND"));
        assertEquals("Access restricted settings", AppOpsOpNames.humanizeOpKey("ACCESS_RESTRICTED_SETTINGS"));
        assertEquals("", AppOpsOpNames.humanizeOpKey(""));
    }

    @Test
    public void mapPermToOpMatchesPlatformOpNames() {
        // Bake case 30: runtime-permission inputs from addRuntimePermissions.
        assertEquals("POST_NOTIFICATION", AppOpsOpNames.mapPermToOp("POST_NOTIFICATIONS"));
        assertEquals("COARSE_LOCATION", AppOpsOpNames.mapPermToOp("ACCESS_COARSE_LOCATION"));
        assertEquals("FINE_LOCATION", AppOpsOpNames.mapPermToOp("ACCESS_FINE_LOCATION"));
        assertEquals("CAMERA", AppOpsOpNames.mapPermToOp("CAMERA"));
    }
}