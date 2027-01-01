package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.net.Uri;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.view.View;

import org.junit.After;
import org.junit.Test;

import java.io.File;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.compare.elf.ElfDiff;
import io.github.abdurazaaqmohammed.domain.compare.elf.ElfFieldChange;

import static io.github.abdurazaaqmohammed.ui.viewer.elf.NativeReTestSupport.INSTRUMENTATION;
import static io.github.abdurazaaqmohammed.ui.viewer.elf.NativeReTestSupport.awaitMain;
import static io.github.abdurazaaqmohammed.ui.viewer.elf.NativeReTestSupport.delete;
import static io.github.abdurazaaqmohammed.ui.viewer.elf.NativeReTestSupport.elf;
import static io.github.abdurazaaqmohammed.ui.viewer.elf.NativeReTestSupport.field;
import static io.github.abdurazaaqmohammed.ui.viewer.elf.NativeReTestSupport.workspace;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import io.github.abdurazaaqmohammed.ui.common.components.NativeReRowAdapter;
import io.github.abdurazaaqmohammed.ui.viewer.elf.ElfCompareActivity;

/** Exercises copy + actual ELF analysis/comparison, including both worker progress updates. */
public class ElfCompareThreadInstrumentedTest {
    private File dir;
    private ElfCompareActivity activity;
    private File imported;

    @After public void cleanup() {
        if (activity != null) INSTRUMENTATION.runOnMainSync(activity::finish);
        INSTRUMENTATION.waitForIdleSync();
        if (imported != null) imported.delete();
        delete(dir);
    }

    @Test public void actualComparisonMutatesViewsOnlyOnMainThread() throws Exception {
        dir = workspace();
        File left = elf(dir, "left.elf", 0x1000);
        File right = elf(dir, "right.elf", 0x1004);
        Instrumentation.ActivityMonitor picker = new Instrumentation.ActivityMonitor() {
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent) {
                return Intent.ACTION_OPEN_DOCUMENT.equals(intent.getAction())
                        ? new Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null) : null;
            }
        };
        INSTRUMENTATION.addMonitor(picker);
        try {
            activity = (ElfCompareActivity) INSTRUMENTATION.startActivitySync(new Intent(
                    INSTRUMENTATION.getTargetContext(), ElfCompareActivity.class)
                    .putExtra(ElfCompareActivity.EXTRA_LEFT_PATH, left.getAbsolutePath())
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            INSTRUMENTATION.waitForIdleSync();
        } finally {
            INSTRUMENTATION.removeMonitor(picker);
        }
        List<String> updates = new CopyOnWriteArrayList<>();
        AtomicReference<Thread> wrongThread = new AtomicReference<>();
        String analyzing = activity.getString(R.string.elf_compare_analyzing);
        String comparing = activity.getString(R.string.elf_compare_comparing);
        INSTRUMENTATION.runOnMainSync(() -> {
            TextView status = (TextView) field(activity, "status");
            status.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    if (Looper.myLooper() != Looper.getMainLooper()) {
                        wrongThread.compareAndSet(null, Thread.currentThread());
                    }
                    updates.add(s.toString());
                }
                @Override public void afterTextChanged(Editable s) {}
            });
            activity.onActivityResult(12, Activity.RESULT_OK, new Intent().setData(Uri.fromFile(right)));
        });
        awaitMain("comparison finished", () -> updates.contains(analyzing)
                && !(Boolean) field(activity, "running"));
        INSTRUMENTATION.runOnMainSync(() -> {
            imported = (File) field(activity, "rightFile");
            assertNull("View mutation on worker: " + wrongThread.get(), wrongThread.get());
            assertTrue("Saw both analysis progress updates: " + updates,
                    updates.stream().filter(analyzing::equals).count() >= 2);
            assertTrue("Saw comparison progress: " + updates, updates.contains(comparing));
            ElfDiff diff = (ElfDiff) field(activity, "diff");
            assertNotNull("Comparison failed: " + updates, diff);
            assertTrue("Real fixture entry-point difference is reported",
                    diff.summary.stream().anyMatch(ElfFieldChange::changed));
            ProgressBar progress = (ProgressBar) field(activity, "progress");
            assertEquals(View.GONE, progress.getVisibility());
            NativeReRowAdapter adapter = (NativeReRowAdapter) field(activity, "adapter");
            assertTrue("Rendered comparison rows", adapter.getItemCount() > 0);
        });
    }
}
