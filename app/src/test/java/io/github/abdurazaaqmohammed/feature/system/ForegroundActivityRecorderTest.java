package io.github.abdurazaaqmohammed.feature.system;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ForegroundActivityRecorderTest {

    @Test
    public void parsesAndroid14TopResumedActivityAndWindowFocus() {
        String dumpsys = "  topResumedActivity=ActivityRecord{a1b2c3d u0 com.example.app/.ui.MainActivity t42}\n";
        ForegroundActivityRecorder.ActivitySnapshot snap =
                ForegroundActivityRecorder.parseDumpsysOutput(dumpsys, 1_700_000_000_000L);
        assertNotNull(snap);
        assertEquals("com.example.app", snap.packageName);
        assertEquals(".ui.MainActivity", snap.activityName);
        assertEquals("com.example.app/com.example.app.ui.MainActivity", snap.getComponentString());

        String win = "  mCurrentFocus=Window{12345 u0 com.android.settings/com.android.settings.Settings}\n";
        ForegroundActivityRecorder.ActivitySnapshot winSnap =
                ForegroundActivityRecorder.parseDumpsysOutput(win, 1_700_000_001_000L);
        assertNotNull(winSnap);
        assertEquals("com.android.settings/com.android.settings.Settings", winSnap.getComponentString());

        assertNull(ForegroundActivityRecorder.parseDumpsysOutput("no focus", 0L));
    }

    @Test
    public void deduplicatesConsecutiveSnapshotsAndExportsLog() {
        ForegroundActivityRecorder recorder = new ForegroundActivityRecorder(10);
        ForegroundActivityRecorder.ActivitySnapshot s1 =
                new ForegroundActivityRecorder.ActivitySnapshot(1_700_000_000_000L, "com.a", ".Act1");
        ForegroundActivityRecorder.ActivitySnapshot s1Dup =
                new ForegroundActivityRecorder.ActivitySnapshot(1_700_000_002_000L, "com.a", "com.a.Act1");
        ForegroundActivityRecorder.ActivitySnapshot s2 =
                new ForegroundActivityRecorder.ActivitySnapshot(1_700_000_005_000L, "com.b", ".Act2");

        assertTrue(recorder.recordSnapshot(s1));
        assertFalse(recorder.recordSnapshot(s1Dup));
        assertTrue(recorder.recordSnapshot(s2));
        assertEquals(2, recorder.getHistory().size());

        String exported = recorder.exportLogText();
        assertTrue(exported.contains("com.a/com.a.Act1"));
        assertTrue(exported.contains("com.b/com.b.Act2"));
    }
}
