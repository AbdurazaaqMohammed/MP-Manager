package io.github.abdurazaaqmohammed.util.io;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;

/**
 * The device filesystem is case-sensitive, so this checks the recovery that a
 * Windows or macOS host cannot exercise.
 */
public class PathCaseResolverInstrumentedTest {

    private File root;

    @Before
    public void setUp() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        root = new File(context.getCacheDir(), "case-resolve-" + System.nanoTime());
        assertTrue(new File(root, "Download/Sub Folder").mkdirs());
    }

    @After
    public void tearDown() {
        FileUtils.deleteTree(root, null);
    }

    @Test
    public void resolvesEverySegmentIgnoringCase() {
        File wrong = new File(root, "download/sub folder");
        assertEquals(new File(root, "Download/Sub Folder").getAbsolutePath(),
                PathCaseResolver.resolve(wrong).getAbsolutePath());
    }

    @Test
    public void manualPathWithWrongCaseStillOpens() {
        File wrong = new File(root, "DOWNLOAD/SUB FOLDER");
        assertTrue(PathCaseResolver.resolve(wrong).isDirectory());
    }
}
