package io.github.abdurazaaqmohammed.feature.system;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import io.github.abdu.feature.system.DumpsysActivityParser;
import io.github.abdu.ui.main.MainActivity;

public class DumpsysActivityParserTest {

    @Test
    public void parsesAndroid14TopResumedActivityAndWindowFocus() {
        String dumpsys = "  topResumedActivity=ActivityRecord{a1b2c3d u0 com.example.app/.ui.MainActivity t42}\n";
        DumpsysActivityParser.Component component = DumpsysActivityParser.parse(dumpsys);
        assertNotNull(component);
        assertEquals("com.example.app", component.packageName);
        assertEquals("com.example.app.ui.MainActivity", component.activityName);
        assertEquals("com.example.app/com.example.app.ui.MainActivity",
                component.getComponentString());

        String win = "  mCurrentFocus=Window{12345 u0 com.android.settings/com.android.settings.Settings}\n";
        DumpsysActivityParser.Component winComponent = DumpsysActivityParser.parse(win);
        assertNotNull(winComponent);
        assertEquals("com.android.settings/com.android.settings.Settings",
                winComponent.getComponentString());

        assertNull(DumpsysActivityParser.parse("no focus"));
        assertNull(DumpsysActivityParser.parse(null));
        assertNull(DumpsysActivityParser.parse(""));
    }

    @Test
    public void topResumedActivityWinsOverEarlierFocusLines() {
        // Priority is by keyword, not by position: an mCurrentFocus window
        // line appearing earlier in the dump must not shadow the
        // authoritative topResumedActivity below it.
        String dumpsys = "  mCurrentFocus=Window{999 u0 com.android.settings/com.android.settings.Settings}\n"
                + "  mFocusedApp=AppWindowToken{abc token=null}\n"
                + "  topResumedActivity=ActivityRecord{d4e5f6 u0 com.example.app/.ui.MainActivity t7}\n"
                + "  ResumedActivity: ActivityRecord{111 u0 com.example.other/.Other t9}\n";
        DumpsysActivityParser.Component component = DumpsysActivityParser.parse(dumpsys);
        assertNotNull(component);
        assertEquals("com.example.app/com.example.app.ui.MainActivity",
                component.getComponentString());
    }

    @Test
    public void resumedActivityWinsOverFocusLines() {
        String dumpsys = "  mCurrentFocus=Window{999 u0 com.android.settings/com.android.settings.Settings}\n"
                + "  mResumedActivity=ActivityRecord{a1 u0 com.example.app/com.example.app.Player t3}\n";
        DumpsysActivityParser.Component component = DumpsysActivityParser.parse(dumpsys);
        assertNotNull(component);
        assertEquals("com.example.app/com.example.app.Player", component.getComponentString());
    }
}
