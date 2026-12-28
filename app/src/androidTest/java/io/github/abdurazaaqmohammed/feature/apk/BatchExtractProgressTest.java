package io.github.abdurazaaqmohammed.feature.apk;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.view.View;

import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;


import java.io.File;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import io.github.abdurazaaqmohammed.ui.apk.APKExtractorActivity;
import io.github.abdurazaaqmohammed.ui.apk.AppRecyclerViewAdapter;
import io.github.abdurazaaqmohammed.ui.apk.APKExtractorActivity;

/**
 * Regression for the batch APK-extract redesign (performAction case 0). The
 * old code showed one shared indeterminate dialog that this branch never
 * dismissed — the orphaned-spinner leak — while every item flashed its own
 * dialog through a show/dismiss race on the main thread. The rewritten branch
 * shows ONE determinate dialog up front (0/N), advances once per finished APK
 * while a bounded pool (at most 4 workers) extracts in parallel, supports
 * cancel, and is always dismissed by the batch tail thread. This test drives
 * the all-success path, whose reporting is unchanged; a cancelled batch now
 * reports its cancelled count instead of claiming plain success.
 *
 * <p>The test drives {@link APKExtractorActivity#performAction} directly with
 * a real adapter selection (the multi-select UI only turns taps into
 * selectedPositions, which this reproduces), and asserts the user-visible
 * outcome: new complete APK files appear in the extract folder, and no
 * progress dialog outlives the batch (the leak regression).</p>
 */
@SdkSuppress(minSdkVersion = 30)
public class BatchExtractProgressTest {

    @Test
    public void batchExtractProducesFilesAndLeavesNoDialog() throws Exception {
        android.app.Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        Context context = instrumentation.getTargetContext();

        File outDir = APKExtractorActivity.getAppFolder(context);
        File[] before = outDir.listFiles();
        int beforeCount = before == null ? 0 : before.length;

        APKExtractorActivity activity = (APKExtractorActivity) instrumentation.startActivitySync(
                new Intent(context, APKExtractorActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));

        // The extract folder lives on shared storage (/sdcard/MP Manager),
        // which needs all-files-access on API 30+. The main package gets it
        // from the user; the test package must grant its own appop.
        instrumentation.getUiAutomation().executeShellCommand(
                "appops set " + context.getPackageName() + " MANAGE_EXTERNAL_STORAGE allow");
        for (int i = 0; i < 50 && !android.os.Environment.isExternalStorageManager(); i++) {
            Thread.sleep(100);
        }
        assertTrue("Test package lacks all-files access; extract writes would fail",
                android.os.Environment.isExternalStorageManager());
        // getAppFolder mkdirs on first use; the static variant is what the
        // UiPrefs fallback resolves to.
        assertTrue("Extract folder not available",
                APKExtractorActivity.getAppFolder().exists()
                        || APKExtractorActivity.getAppFolder().mkdirs());

        // Build an adapter over the real installed user apps (loading labels
        // via the activity's PM is what refreshApps does; constructing the
        // adapter directly avoids driving the async app-list refresh). Pick
        // the smallest APKs so the copies finish in seconds on the emulator.
        List<io.github.abdurazaaqmohammed.data.model.AppInfo> apps = new ArrayList<>();
        PackageManager pm = context.getPackageManager();
        List<PackageInfo> installed = pm.getInstalledPackages(0);
        for (PackageInfo pi : installed) {
            if (pi.applicationInfo == null || pi.applicationInfo.sourceDir == null) continue;
            io.github.abdurazaaqmohammed.data.model.AppInfo ai =
                    new io.github.abdurazaaqmohammed.data.model.AppInfo(
                            pi.applicationInfo.sourceDir,
                            pi.applicationInfo.loadLabel(pm).toString(),
                            (Drawable) null,
                            pi.packageName,
                            pi.applicationInfo.enabled,
                            pi.applicationInfo.splitSourceDirs != null,
                            "", "", 0,
                            pi.versionName == null ? "" : pi.versionName);
            apps.add(ai);
        }
        apps.sort((a, b) -> Long.compare(new File(a.filePath).length(), new File(b.filePath).length()));
        while (apps.size() > 3) apps.remove(apps.size() - 1);
        assertTrue("Need at least one installed app", !apps.isEmpty());

        AppRecyclerViewAdapter adapter = new AppRecyclerViewAdapter(activity, apps);
        for (int i = 0; i < apps.size(); i++) {
            adapter.selectedItems.add(apps.get(i).packageName);
        }

        CountDownLatch latch = new CountDownLatch(1);
        Exception[] thrown = new Exception[1];
        instrumentation.runOnMainSync(() -> {
            try {
                activity.performAction(0, adapter);
            } catch (Exception e) {
                thrown[0] = e;
            } finally {
                latch.countDown();
            }
        });
        assertTrue("performAction returned before posting batch (must not block)",
                latch.await(5, TimeUnit.SECONDS));
        if (thrown[0] != null) throw thrown[0];

        // The batch runs on IO workers and finishes via the tail thread.
        // Wait until EVERY new .apk file is structurally complete (EOCD
        // anchored at the tail with a matching comment length) — a poll that
        // stops at "some new file exists" would race the slower workers and
        // then get the process killed by the instrumentation, truncating
        // those very files.
        java.util.Set<String> beforeNames = new java.util.HashSet<>();
        for (File f : before == null ? new File[0] : before) beforeNames.add(f.getName());
        long deadline = System.currentTimeMillis() + 180_000;
        while (System.currentTimeMillis() < deadline) {
            File[] now = APKExtractorActivity.getAppFolder(context).listFiles();
            List<File> fresh = new ArrayList<>();
            if (now != null) {
                for (File f : now) {
                    if (f.isFile() && f.getName().endsWith(".apk") && !beforeNames.contains(f.getName())) {
                        fresh.add(f);
                    }
                }
            }
            boolean allComplete = !fresh.isEmpty();
            for (File f : fresh) {
                if (!hasValidEocd(f)) {
                    allComplete = false;
                    break;
                }
            }
            if (allComplete) break;
            Thread.sleep(1000);
        }
        assertTrue("Batch extraction did not complete within 180s", System.currentTimeMillis() < deadline);
        // The leak regression: after the batch tail dismissed the dialog, no
        // progress-dialog view container may remain attached to the window.
        Thread.sleep(1500);
        final boolean[] leaked = new boolean[1];
        instrumentation.runOnMainSync(() -> leaked[0] = hasProgressContainer(activity.getWindow().getDecorView()));
        assertTrue("A progress dialog outlived the batch (leak regression)", !leaked[0]);

        activity.finish();
    }

    // ---- helpers ----

    /**
     * ZIP end-of-central-directory validation anchored to the file tail: the
     * EOCD record must sit exactly {@code 22 + commentLen} bytes from EOF.
     * A bare signature scan can hit a coincidental PK\x05\x06 inside the
     * data of a file that is still being written.
     */
    private static boolean hasValidEocd(File f) {
        try (RandomAccessFile raf = new RandomAccessFile(f, "r")) {
            long n = raf.length();
            if (n < 22) return false;
            // Max comment length is 65535; scan the widest possible window.
            int window = (int) Math.min(n, 22 + 65535);
            byte[] tail = new byte[window];
            raf.seek(n - window);
            raf.readFully(tail);
            for (int i = tail.length - 22; i >= 0; i--) {
                if ((tail[i] & 0xFF) == 0x50 && (tail[i + 1] & 0xFF) == 0x4B
                        && (tail[i + 2] & 0xFF) == 0x05 && (tail[i + 3] & 0xFF) == 0x06) {
                    long commentLen = (tail[i + 20] & 0xFF) | ((tail[i + 21] & 0xFF) << 8);
                    return i + 22 + commentLen == tail.length;
                }
            }
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean hasProgressContainer(android.view.View root) {
        if (root.getVisibility() != View.VISIBLE) return false;
        if (root.findViewById(io.github.abdurazaaqmohammed.MPManager.R.id.progressBar) != null
                && root.findViewById(io.github.abdurazaaqmohammed.MPManager.R.id.hideButton) != null) {
            return true;
        }
        if (root instanceof android.view.ViewGroup) {
            android.view.ViewGroup vg = (android.view.ViewGroup) root;
            for (int i = 0; i < vg.getChildCount(); i++) {
                if (hasProgressContainer(vg.getChildAt(i))) return true;
            }
        }
        return false;
    }
}
