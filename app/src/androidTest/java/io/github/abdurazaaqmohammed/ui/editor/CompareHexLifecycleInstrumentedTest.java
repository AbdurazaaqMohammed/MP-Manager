package io.github.abdurazaaqmohammed.ui.editor;

import android.app.Instrumentation;
import android.content.Intent;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Test;

import java.io.File;
import java.io.RandomAccessFile;

import io.github.abdurazaaqmohammed.util.io.ProgressManager;

import static org.junit.Assert.assertTrue;

/**
 * Destroying the comparator while a large comparison is still running must
 * dismiss its progress controller: a surviving instance stays registered in
 * ProgressManager's static live-instance list (and its ticker keeps the
 * destroyed activity alive).
 */
public class CompareHexLifecycleInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private CompareHexActivity activity;
    private File left;
    private File right;

    @After
    public void cleanup() {
        if (activity != null) {
            try {
                instrumentation.runOnMainSync(() -> {
                    if (!activity.isFinishing()) activity.finish();
                });
            } catch (Exception ignored) {
            }
            activity = null;
        }
        if (left != null) {
            //noinspection ResultOfMethodCallIgnored
            left.delete();
            left = null;
        }
        if (right != null) {
            //noinspection ResultOfMethodCallIgnored
            right.delete();
            right = null;
        }
    }

    @Test
    public void destroyingActivityDismissesProgressController() throws Exception {
        // Sparse files: the comparison stays busy scanning hundreds of
        // megabytes while the test destroys the activity underneath it.
        long size = 512L * 1024 * 1024;
        left = File.createTempFile("hex-left-", ".bin", instrumentation.getTargetContext().getCacheDir());
        right = File.createTempFile("hex-right-", ".bin", instrumentation.getTargetContext().getCacheDir());
        try (RandomAccessFile a = new RandomAccessFile(left, "rw");
             RandomAccessFile b = new RandomAccessFile(right, "rw")) {
            a.setLength(size);
            b.setLength(size);
            b.seek(0);
            b.write(0xFF);
        }

        activity = (CompareHexActivity) instrumentation.startActivitySync(new Intent(
                instrumentation.getTargetContext(), CompareHexActivity.class)
                .putExtra("file1", left.getAbsolutePath())
                .putExtra("file2", right.getAbsolutePath())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));

        instrumentation.runOnMainSync(() -> {
            assertTrue("comparison completed before lifecycle check", !ProgressManager.getLiveTasks().isEmpty());
            activity.finish();
        });

        long deadline = System.currentTimeMillis() + 30000;
        boolean destroyed = false;
        boolean progressReleased = false;
        while (System.currentTimeMillis() < deadline) {
            destroyed = activity.isDestroyed();
            progressReleased = ProgressManager.getLiveTasks().isEmpty();
            if (destroyed && progressReleased) break;
            Thread.sleep(100);
        }
        assertTrue("activity was not destroyed", destroyed);
        assertTrue("progress controller survived activity destruction",
                ProgressManager.getLiveTasks().isEmpty());
    }
}
