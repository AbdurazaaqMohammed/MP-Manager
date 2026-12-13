package io.github.abdurazaaqmohammed.ui.editor;

import android.app.Instrumentation;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.function.Supplier;

import io.github.abdurazaaqmohammed.MPManager.R;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * Recreation must restore the structure-diff list scroll position. Both
 * modes of {@link CompareAxmlActivity} recompute their result
 * asynchronously from the intent extras, so the scroll position is saved
 * under explicit bundle keys and re-applied once the result is installed.
 */
public class CompareAxmlRecreationInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private CompareAxmlActivity activity;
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
    public void recreationRestoresScrollPosition() throws Exception {
        left = File.createTempFile("axml-cmp-left-", ".xml",
                instrumentation.getTargetContext().getCacheDir());
        right = File.createTempFile("axml-cmp-right-", ".xml",
                instrumentation.getTargetContext().getCacheDir());
        try {
            writeFixtures(left, right);

            activity = (CompareAxmlActivity) instrumentation.startActivitySync(new Intent(
                    instrumentation.getTargetContext(), CompareAxmlActivity.class)
                    .putExtra("file1", left.getAbsolutePath())
                    .putExtra("file2", right.getAbsolutePath())
                    .putExtra("mode", "structure")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));

            awaitOnMain("AXML comparison was not installed", 30000,
                    () -> progressGoneOnMain() && adapterItemCountOnMain() > 0);

            int[] capturedCount = {-1};
            instrumentation.runOnMainSync(() -> capturedCount[0] = adapterItemCountOnMain());
            int count = capturedCount[0];
            assertTrue("AXML comparison installed no rows", count > 0);

            int target = Math.min(40, count - 1);
            instrumentation.runOnMainSync(
                    () -> layoutManagerOnMain().scrollToPositionWithOffset(target, -10));
            instrumentation.waitForIdleSync();

            // The target row may clamp when it is too close to the end of
            // the short list for the viewport, so poll for the target but
            // capture the settled position (equal to the target whenever it
            // is reachable) and assert restore against that.
            int[] settled = {-1};
            long settleDeadline = System.currentTimeMillis() + 15000;
            int lastPos = -1;
            int stablePolls = 0;
            while (System.currentTimeMillis() < settleDeadline) {
                int[] currentPos = {-1};
                instrumentation.runOnMainSync(() -> currentPos[0] =
                        layoutManagerOnMain().findFirstVisibleItemPosition());
                settled[0] = currentPos[0];
                if (currentPos[0] == target) break;
                if (currentPos[0] >= 0 && currentPos[0] == lastPos) {
                    if (++stablePolls >= 5) break;
                } else {
                    stablePolls = 0;
                }
                lastPos = currentPos[0];
                Thread.sleep(100);
            }
            instrumentation.waitForIdleSync();
            assertTrue("scroll did not settle on a visible row", settled[0] > 0);

            // Capture the expected position/offset in the same main-thread
            // block that saves state, so no layout pass can intervene.
            Bundle bundle = new Bundle();
            int[] expectedPos = {-1};
            int[] expectedOffset = {0};
            instrumentation.runOnMainSync(() -> {
                LinearLayoutManager lm = layoutManagerOnMain();
                RecyclerView list = listOnMain();
                expectedPos[0] = lm.findFirstVisibleItemPosition();
                View firstChild = lm.getChildAt(0);
                expectedOffset[0] = firstChild == null ? 0
                        : firstChild.getTop() - list.getPaddingTop();
                activity.onSaveInstanceState(bundle);
            });
            assertEquals("saved bundle lost the settled scroll position",
                    expectedPos[0], bundle.getInt("axmlcmp_scroll_pos", -1));
            assertEquals("saved bundle scroll offset",
                    expectedOffset[0], bundle.getInt("axmlcmp_scroll_offset", Integer.MIN_VALUE));
            int expected = expectedPos[0];

            recreateActivity();

            awaitOnMain("recreated activity did not reinstall the comparison", 30000,
                    () -> adapterItemCountOnMain() == count);
            awaitOnMain("recreated activity did not restore the settled scroll row", 15000,
                    () -> layoutManagerOnMain().findFirstVisibleItemPosition() == expected);

            boolean[] progressGone = {false};
            instrumentation.runOnMainSync(() -> progressGone[0] = progressGoneOnMain());
            assertTrue("progress bar still visible after recreation", progressGone[0]);
        } finally {
            if (left != null) {
                //noinspection ResultOfMethodCallIgnored
                left.delete();
            }
            if (right != null) {
                //noinspection ResultOfMethodCallIgnored
                right.delete();
            }
        }
    }

    // decodeStream accepts plain text whose trimmed form starts with "<"
    // (and is not binary XML), so this well-formed text takes the plain-text
    // decode path. Every 12th item differs in text: 50 changes out of 600.
    private static void writeFixtures(File leftFile, File rightFile) throws Exception {
        StringBuilder leftContent = new StringBuilder();
        StringBuilder rightContent = new StringBuilder();
        leftContent.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n");
        leftContent.append("<manifest>\n<application>\n");
        rightContent.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n");
        rightContent.append("<manifest>\n<application>\n");
        for (int i = 1; i <= 600; i++) {
            leftContent.append("<item id=\"").append(i).append("\">value_")
                    .append(i).append("</item>\n");
            rightContent.append("<item id=\"").append(i).append("\">")
                    .append(i % 12 == 0 ? "changed_" + i : "value_" + i)
                    .append("</item>\n");
        }
        leftContent.append("</application>\n</manifest>\n");
        rightContent.append("</application>\n</manifest>\n");
        try (FileOutputStream out = new FileOutputStream(leftFile)) {
            out.write(leftContent.toString().getBytes(StandardCharsets.UTF_8));
        }
        try (FileOutputStream out = new FileOutputStream(rightFile)) {
            out.write(rightContent.toString().getBytes(StandardCharsets.UTF_8));
        }
    }

    // Must run on the main thread.
    private RecyclerView listOnMain() {
        return activity.findViewById(R.id.axml_change_list);
    }

    // Must run on the main thread.
    private LinearLayoutManager layoutManagerOnMain() {
        return (LinearLayoutManager) listOnMain().getLayoutManager();
    }

    // Must run on the main thread.
    private int adapterItemCountOnMain() {
        RecyclerView list = listOnMain();
        return list == null || list.getAdapter() == null ? -1 : list.getAdapter().getItemCount();
    }

    // Must run on the main thread.
    private boolean progressGoneOnMain() {
        View progress = activity.findViewById(R.id.axml_progress);
        return progress != null && progress.getVisibility() == View.GONE;
    }

    private void awaitOnMain(String message, long timeoutMs, Supplier<Boolean> condition)
            throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (true) {
            boolean[] result = {false};
            instrumentation.runOnMainSync(() -> result[0] = condition.get());
            if (result[0]) return;
            if (System.currentTimeMillis() >= deadline) fail(message);
            Thread.sleep(100);
        }
    }

    private void recreateActivity() {
        Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                CompareAxmlActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(() -> activity.recreate());
            CompareAxmlActivity recreated = (CompareAxmlActivity)
                    monitor.waitForActivityWithTimeout(15000);
            assertNotNull("recreated activity was not launched", recreated);
            activity = recreated;
            instrumentation.waitForIdleSync();
        } finally {
            instrumentation.removeMonitor(monitor);
        }
    }
}
