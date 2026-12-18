package io.github.abdurazaaqmohammed.privilege.internal;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class AccessibilityServiceListTest {

    private static final String TARGET =
            "io.github.abdurazaaqmohammed.MPManager/io.github.ratul.topactivity.services.AccessibilityMonitoringService";
    private static final String OTHER_A = "com.example.one/com.example.one.ScreenReader";
    private static final String OTHER_B = "com.example.two/.TalkBackService";

    @Test
    public void removesOnlyTargetAndKeepsOtherServicesInOrder() {
        String current = OTHER_A + ":" + TARGET + ":" + OTHER_B;
        assertEquals(OTHER_A + ":" + OTHER_B,
                RootPermissionHelper.removeServiceFromList(current, TARGET));
    }

    @Test
    public void removesDuplicateTargetEntries() {
        String current = TARGET + ":" + OTHER_A + ":" + TARGET;
        assertEquals(OTHER_A, RootPermissionHelper.removeServiceFromList(current, TARGET));
    }

    @Test
    public void returnsEmptyWhenTargetIsOnlyService() {
        assertEquals("", RootPermissionHelper.removeServiceFromList(TARGET, TARGET));
    }

    @Test
    public void ignoresBlankEntriesAndTrimsSurvivors() {
        String current = " " + OTHER_A + " : : " + TARGET + " : " + OTHER_B + " ";
        assertEquals(OTHER_A + ":" + OTHER_B,
                RootPermissionHelper.removeServiceFromList(current, TARGET));
    }

    @Test
    public void leavesListUntouchedWhenTargetIsAbsent() {
        String current = OTHER_A + ":" + OTHER_B;
        assertEquals(current, RootPermissionHelper.removeServiceFromList(current, TARGET));
        assertEquals("", RootPermissionHelper.removeServiceFromList(null, TARGET));
        assertEquals(current, RootPermissionHelper.removeServiceFromList(current, ""));
    }
}
