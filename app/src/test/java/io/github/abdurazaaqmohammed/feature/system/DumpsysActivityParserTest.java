package io.github.abdurazaaqmohammed.feature.system;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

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
}
