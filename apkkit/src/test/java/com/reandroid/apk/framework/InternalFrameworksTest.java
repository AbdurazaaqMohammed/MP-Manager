package com.reandroid.apk.framework;

import static org.junit.Assert.assertEquals;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;

public class InternalFrameworksTest {

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    private File frameworksDir;

    @Before
    public void setUp() throws Exception {
        frameworksDir = temp.newFolder("frameworks");
    }

    @After
    public void resetOverride() {
        InternalFrameworks.setAndroidResourceDirectory(null);
    }

    @Test
    public void nearestVersionFallsBackToAnExistingOlderFramework() throws Exception {
        new File(frameworksDir, "android_35.apk").createNewFile();
        InternalFrameworks.setAndroidResourceDirectory(frameworksDir.getPath());

        Integer nearest = InternalFrameworks.INSTANCE.getNearestVersion(36);

        assertEquals("must resolve to the closest version that actually exists on disk",
                Integer.valueOf(35), nearest);
    }

    @Test
    public void missingFrameworksLeaveNoPhantomVersions() throws Exception {
        InternalFrameworks.setAndroidResourceDirectory(frameworksDir.getPath());

        Integer nearest = InternalFrameworks.INSTANCE.getNearestVersion(36);

        assertEquals("no file on disk means nothing to resolve to (0 = none)",
                Integer.valueOf(0), nearest);
    }
}
