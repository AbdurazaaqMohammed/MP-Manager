package io.github.abdurazaaqmohammed.ui.system.appops;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.widget.EditText;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.chip.ChipGroup;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.system.appops.AppItem;
import io.github.abdurazaaqmohammed.feature.system.appops.AppOpsCache;

/**
 * AppOpsActivity recreation: the search query, chip filter and list
 * scroll the framework view state is expected to carry across plain
 * recreation — including when the recreated instance repopulates from
 * the asynchronous package scan (cache invalidated before recreate),
 * not just the synchronous cached-app-list path.
 */
@SdkSuppress(minSdkVersion = 29)
public class AppOpsActivityRecreationInstrumentedTest {

    private final android.app.Instrumentation instrumentation =
            InstrumentationRegistry.getInstrumentation();
    private Context context;
    private AppOpsActivity host;
    private List<AppItem> seededItems;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        List<AppItem> seeded = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            seeded.add(new AppItem("com.probe.app" + i, "ProbeApp" + i, false, true, false, 0L));
        }
        seededItems = seeded;
        instrumentation.runOnMainSync(() -> AppOpsCache.setCachedAppList(seeded));
        host = (AppOpsActivity) instrumentation.startActivitySync(
                new Intent(context, AppOpsActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
        pollUntil(() -> adapterCount() == 40, "Seeded apps shown");
    }

    @After public void tearDown() {
        if (host != null && !host.isDestroyed()) {
            instrumentation.runOnMainSync(host::finish);
            instrumentation.waitForIdleSync();
        }
        host = null;
        instrumentation.runOnMainSync(AppOpsCache::invalidateAppList);
    }

    @Test public void searchFilterAndScrollRestoredAcrossAsyncRecreation() throws Exception {
        instrumentation.runOnMainSync(() -> {
            ((EditText) host.findViewById(R.id.app_ops_search)).setText("com");
            ((ChipGroup) host.findViewById(R.id.chip_group_filters)).check(R.id.chip_user);
        });
        pollUntil(() -> adapterCount() == 40, "User filter + query applied to seeded apps");
        pollUntil(() -> recycler().getHeight() > 0, "App list laid out");
        instrumentation.runOnMainSync(() -> recycler().scrollBy(0, recycler().getHeight() / 3));
        int[] firstBefore = {-1};
        pollUntil(() -> {
            firstBefore[0] = firstVisible();
            return firstBefore[0] > 0;
        }, "App list scrolled");
        final int expectedFirst = firstBefore[0];

        // Force the recreated instance down the async package-scan path
        // instead of the synchronous cached-list path.
        instrumentation.runOnMainSync(AppOpsCache::invalidateAppList);
        android.app.Instrumentation.ActivityMonitor monitor = instrumentation.addMonitor(
                AppOpsActivity.class.getName(), null, false);
        try {
            instrumentation.runOnMainSync(host::recreate);
            AppOpsActivity restored = (AppOpsActivity)
                    instrumentation.waitForMonitorWithTimeout(monitor, 15_000);
            assertNotNull("AppOps recreated", restored);
            host = restored;
        } finally {
            instrumentation.removeMonitor(monitor);
        }
        instrumentation.waitForIdleSync();

        // The async scan has landed when the (framework-restored) query
        // and chip filter are being applied to real packages.
        int[] diag = {-1, -1, -1};
        String[] diagText = {null, null};
        pollUntil(() -> {
            try {
                diag[0] = adapterCount();
                diag[2] = fieldOf(host, "currentFilterId");
                diagText[0] = fieldOf(host, "currentQuery");
                CharSequence text = ((EditText) host.findViewById(R.id.app_ops_search))
                        .getText();
                diagText[1] = text == null ? null : text.toString();
                return diag[0] > 0 && diag[2] == R.id.chip_user
                        && "com".equals(diagText[0]) && "com".equals(diagText[1]);
            } catch (ReflectiveOperationException e) {
                return false;
            }
        }, "Async reload settled with query/filter restored (count=" + diag[0]
                + " filterId=" + diag[2] + " query=" + diagText[0] + ")");

        // The real user-package count on this device cannot reach the
        // saved position, so reseed the master list exactly as the scan
        // completion would populate it and re-run the filter pass.
        instrumentation.runOnMainSync(() -> {
            try {
                List<io.github.abdurazaaqmohammed.domain.tools.appops.AppOpsItemInfo> master = fieldOf(host, "masterList");
                master.clear();
                for (AppItem it : seededItems) { master.add(new io.github.abdurazaaqmohammed.domain.tools.appops.AppOpsItemInfo(it.packageName, it.label, it.isSystem, it.isEnabled, it.isHidden, it.lastUpdateTime)); }
                java.lang.reflect.Method filterList =
                        AppOpsActivity.class.getDeclaredMethod("filterList");
                filterList.setAccessible(true);
                filterList.invoke(host);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        long deadline = SystemClock.uptimeMillis() + 15_000;
        while (SystemClock.uptimeMillis() < deadline && diag[1] != expectedFirst) {
            instrumentation.runOnMainSync(() -> {
                diag[0] = adapterCount();
                diag[1] = firstVisible();
            });
            if (diag[1] != expectedFirst) Thread.sleep(200);
        }
        assertTrue("Scroll restored after reseed (count=" + diag[0]
                + " firstVisible=" + diag[1] + " expectedFirst=" + expectedFirst + ")",
                diag[1] == expectedFirst);
    }

    private int adapterCount() {
        try {
            Object adapter = fieldOf(host, "adapter");
            return ((RecyclerView.Adapter<?>) adapter).getItemCount();
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private RecyclerView recycler() {
        return host.findViewById(R.id.app_ops_recycler);
    }

    private int firstVisible() {
        return ((LinearLayoutManager) recycler().getLayoutManager())
                .findFirstVisibleItemPosition();
    }

    @SuppressWarnings("unchecked")
    private static <T> T fieldOf(Object target, String name) throws ReflectiveOperationException {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return (T) field.get(target);
    }

    private void pollUntil(java.util.function.BooleanSupplier condition, String what)
            throws Exception {
        long deadline = SystemClock.uptimeMillis() + 30_000;
        while (SystemClock.uptimeMillis() < deadline) {
            boolean[] ok = {false};
            instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
            if (ok[0]) return;
            Thread.sleep(150);
        }
        boolean[] ok = {false};
        instrumentation.runOnMainSync(() -> ok[0] = condition.getAsBoolean());
        assertTrue(what, ok[0]);
    }
}
