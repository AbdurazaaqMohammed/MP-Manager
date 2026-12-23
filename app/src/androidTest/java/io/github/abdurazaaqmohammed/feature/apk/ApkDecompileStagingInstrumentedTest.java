package io.github.abdurazaaqmohammed.feature.apk;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.util.io.FileUtils;

/**
 * On-device check for the decompile staging publish step: a nested output
 * tree must arrive at the destination with every file intact.
 */
public class ApkDecompileStagingInstrumentedTest {

    private Context context;
    private File stageDir;
    private File destination;

    @Before
    public void setUp() throws Exception {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        stageDir = ApkDecompileStaging.create(context);
        File external = context.getExternalCacheDir();
        File parent = external != null ? external : context.getCacheDir();
        destination = new File(parent, "decompile-publish-" + System.nanoTime());
    }

    @After
    public void tearDown() {
        ApkDecompileStaging.cleanup(stageDir);
        if (destination != null) FileUtils.deleteTree(destination, null);
    }

    @Test
    public void publishMovesNestedTreeToDestination() throws Exception {
        File staged = new File(stageDir, "probe");
        List<String> relativePaths = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            String relative = "smali/classes" + (i % 4) + "/File" + i + ".smali";
            writeFile(new File(staged, relative), "content " + i);
            relativePaths.add(relative);
        }
        writeFile(new File(staged, "resources/res/values/strings.xml"), "<resources/>");

        ApkDecompileStaging.publish(context, staged, destination, null, null);

        for (String relative : relativePaths) {
            File published = new File(destination, relative);
            assertTrue("missing " + relative, published.isFile());
        }
        assertTrue(new File(destination, "resources/res/values/strings.xml").isFile());
        assertFalse("staged tree must be consumed", staged.exists());
    }

    private static void writeFile(File file, String text) throws Exception {
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs() && !parent.isDirectory()) {
            throw new IllegalStateException("Cannot create " + parent);
        }
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }
}
