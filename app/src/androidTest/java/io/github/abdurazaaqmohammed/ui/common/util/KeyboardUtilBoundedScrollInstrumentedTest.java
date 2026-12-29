package io.github.abdurazaaqmohammed.ui.common.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
import android.view.View;
import android.widget.Button;

import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;

/** Verifies real bounded dialog scroll measurement on the Android runtime. */
@SdkSuppress(minSdkVersion = 29)
public class KeyboardUtilBoundedScrollInstrumentedTest {
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private MainActivity host;

    @Before
    public void setUp() {
        Context context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        host = (MainActivity) instrumentation.startActivitySync(
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    @After
    public void tearDown() {
        if (host != null && !host.isFinishing()) {
            instrumentation.runOnMainSync(() -> host.finish());
            instrumentation.waitForIdleSync();
        }
    }

    @Test
    public void boundedScrollCapsTallContentAndKeepsMinimumViewport() {
        instrumentation.runOnMainSync(() -> {
            NestedScrollView scroll = KeyboardUtil.boundedScroll(host, tallView());
            int density = Math.round(host.getResources().getDisplayMetrics().density * 48f);
            int cap55 = Math.round(host.getResources().getDisplayMetrics().heightPixels * 0.55f);
            int minViewport = Math.min(density, Math.max(1, cap55));

            assertEquals(false, scroll.isFillViewport());
            assertEquals(1, scroll.getChildCount());

            scroll.measure(
                    View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.AT_MOST));
            assertTrue("Measured height stays below tall content: " + scroll.getMeasuredHeight(),
                    scroll.getMeasuredHeight() < 4000);
            assertTrue("Measured height respects 48dp floor: " + scroll.getMeasuredHeight(),
                    scroll.getMeasuredHeight() >= minViewport);

            scroll.measure(
                    View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.AT_MOST));
            assertTrue("Tiny window spec cannot collapse below 48dp viewport",
                    scroll.getMeasuredHeight() >= minViewport);
            assertTrue("Tiny window spec still respects 55% cap",
                    scroll.getMeasuredHeight() <= cap55);

            int measureSpec = KeyboardUtil.boundedHeightSpec(scroll,
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.AT_MOST), 0.55f);
            int specSize = View.MeasureSpec.getSize(measureSpec);
            assertEquals(View.MeasureSpec.AT_MOST, View.MeasureSpec.getMode(measureSpec));
            assertTrue(specSize >= minViewport);
            assertTrue(specSize <= cap55);
        });
    }

    @Test
    public void attachedDialogScrollKeepsActionButtonsVisible() throws Exception {
        AlertDialog[] holder = {null};
        NestedScrollView[] scrollRef = {null};
        instrumentation.runOnMainSync(() -> {
            NestedScrollView scroll = KeyboardUtil.boundedScroll(host, tallView());
            scrollRef[0] = scroll;
            holder[0] = DialogUtil.showHorizontal(BaseDialog.builder(host)
                    .setTitle("Bounded scroll")
                    .setView(scroll)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(android.R.string.ok, null));
        });
        AlertDialog dialog = holder[0];
        assertNotNull(dialog);
        try {
            long deadline = System.currentTimeMillis() + 10_000L;
            while (System.currentTimeMillis() < deadline) {
                final boolean[] ready = {false};
                instrumentation.runOnMainSync(() -> {
                    NestedScrollView scroll = scrollRef[0];
                    Button ok = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
                    ready[0] = scroll != null && scroll.getHeight() > 0
                            && ok != null && ok.getHeight() > 0;
                });
                if (ready[0]) break;
                Thread.sleep(100L);
            }
            instrumentation.runOnMainSync(() -> {
                int cap55 = Math.round(host.getResources().getDisplayMetrics().heightPixels * 0.55f);
                NestedScrollView scroll = scrollRef[0];
                assertNotNull("Dialog scroll attached", scroll);
                assertTrue("Attached scroll honors 55% cap", scroll.getHeight() <= cap55);
                Button ok = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
                assertNotNull(ok);
                Rect visible = new Rect();
                assertTrue("Positive button is on screen", ok.getGlobalVisibleRect(visible));
                assertEquals("Positive button fits vertically", ok.getHeight(), visible.height());
            });
        } finally {
            instrumentation.runOnMainSync(dialog::dismiss);
            instrumentation.waitForIdleSync();
        }
    }

    private View tallView() {
        return new View(host) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                setMeasuredDimension(View.MeasureSpec.getSize(widthMeasureSpec), 4000);
            }
        };
    }
}
