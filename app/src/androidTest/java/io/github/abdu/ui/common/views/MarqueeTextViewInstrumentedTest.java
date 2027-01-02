package io.github.abdu.ui.common.views;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.View;
import android.widget.ScrollView;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.ui.common.components.gallery.ComponentGalleryActivity;
import io.github.abdu.ui.common.views.MarqueeTextView;

/**
 * MarqueeTextView gallery samples (§8.58/§8.90): active long/RTL labels scroll
 * while preserving their full text, inactive stays static, and the system
 * animator-duration scale of 0 (reduced motion) suppresses scrolling.
 */
public class MarqueeTextViewInstrumentedTest {

    private static final String LONG_TEXT =
            "A deliberately long marquee label that keeps scrolling until the whole text has been shown";
    private static final String RTL_TEXT =
            "هذا نص عربي طويل جدًا للتمرير الأفقي لمراجعة اتجاه النص";

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private ComponentGalleryActivity activity;

    @Before public void setUp() {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
    }

    @After public void tearDown() {
        if (activity != null) {
            instrumentation.runOnMainSync(() -> activity.finish());
            instrumentation.waitForIdleSync();
            activity = null;
        }
    }

    @Test public void activeMarqueeScrollsAndPreservesFullText() throws Exception {
        launchGallery();
        MarqueeTextView longMarquee = findMarquee("gallery_marquee_long");
        assertNotNull("Active long marquee sample present", longMarquee);
        assertEquals("Full text preserved for accessibility", LONG_TEXT,
                longMarquee.getText().toString());
        assertEquals("Custom marquee never uses native MARQUEE ellipsize",
                TextUtils.TruncateAt.END, longMarquee.getEllipsize());

        MarqueeTextView rtlMarquee = findMarquee("gallery_marquee_rtl");
        assertNotNull("RTL marquee sample present", rtlMarquee);
        assertEquals(RTL_TEXT, rtlMarquee.getText().toString());

        MarqueeTextView inactive = findMarquee("gallery_marquee_inactive");
        assertNotNull("Inactive marquee sample present", inactive);
        assertEquals(0f, scrollOffset(inactive), 0f);

        scrollIntoView(longMarquee);
        assertTrue("Active marquee scrolls once visible",
                pollOffsetAboveZero(longMarquee, 15_000));
    }

    @Test public void reducedMotionSuppressesScrolling() throws Exception {
        String original = shell("settings get global animator_duration_scale");
        float originalScale = parseScale(original, 1f);
        try {
            shell("settings put global animator_duration_scale 0");
            launchGallery();
            MarqueeTextView longMarquee = findMarquee("gallery_marquee_long");
            assertNotNull("Active long marquee sample present", longMarquee);
            scrollIntoView(longMarquee);
            Thread.sleep(2_000);
            instrumentation.waitForIdleSync();
            assertEquals("No scrolling under reduced motion", 0f,
                    scrollOffset(longMarquee), 0f);
        } finally {
            shell("settings put global animator_duration_scale " + originalScale);
        }
    }

    private void launchGallery() {
        activity = (ComponentGalleryActivity) instrumentation.startActivitySync(
                new Intent(context, ComponentGalleryActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();
    }

    private MarqueeTextView findMarquee(String tag) {
        AtomicReference<MarqueeTextView> found = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            View view = activity.getWindow().getDecorView().findViewWithTag(tag);
            found.set(view instanceof MarqueeTextView marquee ? marquee : null);
        });
        return found.get();
    }

    private void scrollIntoView(View target) {
        instrumentation.runOnMainSync(() -> {
            int y = 0;
            View current = target;
            while (current.getParent() instanceof View parent) {
                y += current.getTop();
                if (parent instanceof ScrollView scroll) {
                    scroll.scrollTo(0, Math.max(0, y - 40));
                    return;
                }
                current = parent;
            }
        });
        instrumentation.waitForIdleSync();
    }

    private boolean pollOffsetAboveZero(MarqueeTextView view, long timeoutMs)
            throws InterruptedException {
        long deadline = SystemClock.uptimeMillis() + timeoutMs;
        while (SystemClock.uptimeMillis() < deadline) {
            if (scrollOffset(view) > 0f) return true;
            Thread.sleep(200);
        }
        return scrollOffset(view) > 0f;
    }

    private float scrollOffset(MarqueeTextView view) {
        try {
            Field field = MarqueeTextView.class.getDeclaredField("scrollOffsetPx");
            field.setAccessible(true);
            return field.getFloat(view);
        } catch (Exception e) {
            throw new AssertionError("Cannot read scrollOffsetPx", e);
        }
    }

    private String shell(String command) throws Exception {
        try (ParcelFileDescriptor descriptor =
                     instrumentation.getUiAutomation().executeShellCommand(command);
             InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(descriptor)) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = input.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            return out.toString(StandardCharsets.UTF_8.name()).trim();
        }
    }

    private static float parseScale(String raw, float fallback) {
        try {
            return Float.parseFloat(raw);
        } catch (Exception e) {
            return fallback;
        }
    }
}
